package de.iu.projectpilot;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.repository.*;
import de.iu.projectpilot.service.AccessControlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Diese Integrationstests bilden GENAU das Szenario ab, das in den Views (z. B.
 * ProjectDetailView, ProjectListView) auftritt: Der aktuelle Benutzer und das Projekt werden
 * jeweils über eigene, bereits abgeschlossene Repository-Aufrufe geladen (jeder Aufruf öffnet und
 * schließt seine eigene Transaktion/Hibernate-Session, weil "spring.jpa.open-in-view=false"
 * gesetzt ist). Erst danach wird in der UI-Schicht (außerhalb jeder Transaktion) die Berechtigung
 * über AccessControlService geprüft.
 *
 * Hintergrund/Fehler, der hiermit abgesichert wird: AppUser.tenant und Project.tenant waren als
 * FetchType.LAZY deklariert. Dadurch warf AccessControlService.hasSameTenant() (Zugriff auf
 * user.getTenant()/project.getTenant()) eine LazyInitializationException, sobald die geprüften
 * Objekte aus getrennten, bereits geschlossenen Transaktionen stammten - genau das war der Grund,
 * warum Admin und Projektleiter in der Oberfläche plötzlich keine Aufgaben mehr erstellen/bearbeiten
 * konnten (der Fehler passierte beim Aufbau der Seite, nicht in einem Unit-Test mit Mocks).
 */
@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:taskpermtestdb;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class TaskPermissionIntegrationTest {

    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AccessControlService accessControlService;

    private Long adminId;
    private Long pmId;
    private Long employeeId;
    private Long projectId;

    @BeforeEach
    void setUp() {
        // Jeder Testmandant bekommt einen eigenen, eindeutigen Namen, aber die drei RoleType-Werte
        // sind global eindeutig (unique constraint) - deshalb Rollen wiederverwenden statt pro
        // Testmethode neu anzulegen (der Spring-Kontext inkl. In-Memory-DB wird für alle Tests
        // dieser Klasse wiederverwendet).
        Tenant tenant = tenantRepository.save(new Tenant("Testmandant " + System.nanoTime()));

        Role adminRole = roleRepository.findByType(RoleType.ADMIN)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.ADMIN)));
        Role pmRole = roleRepository.findByType(RoleType.PROJECT_MANAGER)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.PROJECT_MANAGER)));
        Role empRole = roleRepository.findByType(RoleType.EMPLOYEE)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.EMPLOYEE)));

        String suffix = System.nanoTime() + "@testmandant.de";

        AppUser admin = new AppUser();
        admin.setTenant(tenant);
        admin.setEmail("admin" + suffix);
        admin.setFirstName("Admin");
        admin.setLastName("Test");
        admin.setPasswordHash(passwordEncoder.encode("pw"));
        admin.setEnabled(true);
        admin.setRoles(Set.of(adminRole));
        adminId = userRepository.save(admin).getId();

        AppUser pm = new AppUser();
        pm.setTenant(tenant);
        pm.setEmail("pm" + suffix);
        pm.setFirstName("Projekt");
        pm.setLastName("Leiterin");
        pm.setPasswordHash(passwordEncoder.encode("pw"));
        pm.setEnabled(true);
        pm.setRoles(Set.of(pmRole));
        pmId = userRepository.save(pm).getId();

        AppUser employee = new AppUser();
        employee.setTenant(tenant);
        employee.setEmail("mitarbeiter" + suffix);
        employee.setFirstName("Mit");
        employee.setLastName("Arbeiter");
        employee.setPasswordHash(passwordEncoder.encode("pw"));
        employee.setEnabled(true);
        employee.setRoles(Set.of(empRole));
        employeeId = userRepository.save(employee).getId();

        Project project = new Project();
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setCustomerName("Testkunde");
        project.setStatus(ProjectStatus.ACTIVE);
        project.setStartDate(LocalDate.now());
        project.setDueDate(LocalDate.now().plusMonths(1));
        project.setProjectManager(userRepository.findById(pmId).orElseThrow());
        project.setMembers(Set.of(userRepository.findById(employeeId).orElseThrow()));
        projectId = projectRepository.save(project).getId();
    }

    @Test
    void admin_darf_aufgabe_im_projekt_des_eigenen_mandanten_erstellen_ohne_lazy_exception() {
        // Frisch getrennt geladen, wie es beforeEnter()/buildContent() in den Views tut.
        AppUser freshAdmin = userRepository.findById(adminId).orElseThrow();
        Project freshProject = projectRepository.findById(projectId).orElseThrow();

        assertThatCode(() -> accessControlService.canCreateTask(freshAdmin, freshProject))
            .doesNotThrowAnyException();
        assertThat(accessControlService.canCreateTask(freshAdmin, freshProject)).isTrue();
        assertThat(accessControlService.canEditTask(freshAdmin, freshProject)).isTrue();
    }

    @Test
    void projektleiter_darf_aufgabe_im_eigenen_projekt_erstellen_ohne_lazy_exception() {
        AppUser freshPm = userRepository.findById(pmId).orElseThrow();
        Project freshProject = projectRepository.findById(projectId).orElseThrow();

        assertThatCode(() -> accessControlService.canCreateTask(freshPm, freshProject))
            .doesNotThrowAnyException();
        assertThat(accessControlService.canCreateTask(freshPm, freshProject)).isTrue();
        assertThat(accessControlService.canEditTask(freshPm, freshProject)).isTrue();
    }

    @Test
    void mitarbeiter_im_projekt_darf_aufgabe_erstellen_ohne_lazy_exception() {
        AppUser freshEmployee = userRepository.findById(employeeId).orElseThrow();
        Project freshProject = projectRepository.findById(projectId).orElseThrow();

        assertThatCode(() -> accessControlService.canCreateTask(freshEmployee, freshProject))
            .doesNotThrowAnyException();
        assertThat(accessControlService.canCreateTask(freshEmployee, freshProject)).isTrue();
    }

    @Test
    void mandantenfremder_benutzer_darf_trotz_getrennter_ladung_keine_aufgabe_erstellen() {
        Tenant otherTenant = tenantRepository.save(new Tenant("Anderer Mandant " + System.nanoTime()));
        Role otherAdminRole = roleRepository.findByType(RoleType.ADMIN)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.ADMIN)));
        AppUser otherAdmin = new AppUser();
        otherAdmin.setTenant(otherTenant);
        otherAdmin.setEmail("admin" + System.nanoTime() + "@anderer-mandant.de");
        otherAdmin.setFirstName("Fremd");
        otherAdmin.setLastName("Admin");
        otherAdmin.setPasswordHash(passwordEncoder.encode("pw"));
        otherAdmin.setEnabled(true);
        otherAdmin.setRoles(Set.of(otherAdminRole));
        Long otherAdminId = userRepository.save(otherAdmin).getId();

        AppUser freshOtherAdmin = userRepository.findById(otherAdminId).orElseThrow();
        Project freshProject = projectRepository.findById(projectId).orElseThrow();

        assertThatCode(() -> accessControlService.canCreateTask(freshOtherAdmin, freshProject))
            .doesNotThrowAnyException();
        assertThat(accessControlService.canCreateTask(freshOtherAdmin, freshProject)).isFalse();
    }
}
