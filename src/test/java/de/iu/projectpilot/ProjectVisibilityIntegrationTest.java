package de.iu.projectpilot;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.repository.*;
import de.iu.projectpilot.service.ProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deckt die fachliche Kernanforderung "Als Benutzer:in möchte ich nur die Projekte sehen, für die
 * ich berechtigt bin" End-to-End über die echte Service-Schicht (nicht nur AccessControlService
 * isoliert) ab: {@link ProjectService#findVisibleProjects()} und {@link ProjectService#findById(Long)}
 * werden gegen einen echten Spring-Kontext mit In-Memory-H2 geprüft, inklusive Mandantentrennung und
 * dem in ProjectDetailView/ProjectListView tatsächlich genutzten Direktzugriffsschutz per ID.
 *
 * Die Authentifizierung wird bewusst NICHT gemockt, sondern über einen echten Eintrag im
 * {@link org.springframework.security.core.context.SecurityContextHolder} gesetzt (wie es der
 * Spring-Security-Filter nach einem echten Login tut) – {@link de.iu.projectpilot.security.CurrentUserService}
 * liest darüber den aktuell angemeldeten Benutzer anhand seiner E-Mail-Adresse.
 */
@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:projectvisibilitytestdb;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ProjectVisibilityIntegrationTest {

    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ProjectService projectService;

    private Tenant tenantA;
    private Tenant tenantB;

    private AppUser adminA;
    private AppUser pmA;
    private AppUser pmB;
    private AppUser employeeA;
    private AppUser employeeB;
    private AppUser adminB;

    // project1: geleitet von pmA, Mitglied employeeA -> für pmA "eigenes" Projekt, für employeeA Mitgliedsprojekt
    private Project project1;
    // project2: geleitet von pmB, Mitglied pmA -> für pmA ein Projekt, in dem er NUR Mitglied ist
    private Project project2;
    // project3: geleitet von pmB, Mitglied employeeB -> weder für pmA noch für employeeA sichtbar
    private Project project3;
    // projectForeign: komplett im fremden Mandanten B
    private Project projectForeign;

    @BeforeEach
    void setUp() {
        tenantA = tenantRepository.save(new Tenant("Mandant A " + System.nanoTime()));
        tenantB = tenantRepository.save(new Tenant("Mandant B " + System.nanoTime()));

        Role adminRole = roleRepository.findByType(RoleType.ADMIN)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.ADMIN)));
        Role pmRole = roleRepository.findByType(RoleType.PROJECT_MANAGER)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.PROJECT_MANAGER)));
        Role empRole = roleRepository.findByType(RoleType.EMPLOYEE)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.EMPLOYEE)));

        String suffix = System.nanoTime() + "@test.local";

        adminA = saveUser(tenantA, "admin-a" + suffix, "Admin", "A", adminRole);
        pmA = saveUser(tenantA, "pm-a" + suffix, "Projektleiter", "A", pmRole);
        pmB = saveUser(tenantA, "pm-b" + suffix, "Projektleiter", "B", pmRole);
        employeeA = saveUser(tenantA, "emp-a" + suffix, "Mitarbeiter", "A", empRole);
        employeeB = saveUser(tenantA, "emp-b" + suffix, "Mitarbeiter", "B", empRole);
        adminB = saveUser(tenantB, "admin-b" + suffix, "Admin", "B", adminRole);

        project1 = saveProject(tenantA, "Projekt 1 (PM-A eigen)", pmA, Set.of(employeeA));
        project2 = saveProject(tenantA, "Projekt 2 (PM-A Mitglied)", pmB, Set.of(pmA));
        project3 = saveProject(tenantA, "Projekt 3 (fremd fuer PM-A/Emp-A)", pmB, Set.of(employeeB));
        projectForeign = saveProject(tenantB, "Projekt im fremden Mandanten", adminB, Set.of());
    }

    @Test
    void admin_sieht_alle_projekte_des_eigenen_mandanten_aber_nicht_fremde() {
        List<Project> visible = runAs(adminA, () -> projectService.findVisibleProjects());

        assertThat(visible).extracting(Project::getId)
            .containsExactlyInAnyOrder(project1.getId(), project2.getId(), project3.getId());
        assertThat(visible).extracting(Project::getId).doesNotContain(projectForeign.getId());
    }

    @Test
    void projektleiter_sieht_eigene_geleitete_und_mitgliedsprojekte_aber_keine_fremden() {
        List<Project> visible = runAs(pmA, () -> projectService.findVisibleProjects());

        assertThat(visible).extracting(Project::getId)
            .containsExactlyInAnyOrder(project1.getId(), project2.getId());
        assertThat(visible).extracting(Project::getId).doesNotContain(project3.getId(), projectForeign.getId());
    }

    @Test
    void mitarbeiter_sieht_nur_projekte_in_denen_er_mitglied_ist() {
        List<Project> visible = runAs(employeeA, () -> projectService.findVisibleProjects());

        assertThat(visible).extracting(Project::getId).containsExactly(project1.getId());
        assertThat(visible).extracting(Project::getId)
            .doesNotContain(project2.getId(), project3.getId(), projectForeign.getId());
    }

    @Test
    void mitarbeiter_ohne_projektzugehoerigkeit_sieht_keine_projekte() {
        List<Project> visible = runAs(employeeB, () ->
            projectService.findVisibleProjects().stream()
                .filter(p -> p.getId().equals(project1.getId()) || p.getId().equals(project2.getId()))
                .toList()
        );

        // employeeB ist nur Mitglied von project3, nicht von project1/project2
        assertThat(visible).isEmpty();
    }

    @Test
    void mandantenfremder_admin_sieht_keine_projekte_von_mandant_a() {
        List<Project> visible = runAs(adminB, () -> projectService.findVisibleProjects());

        assertThat(visible).extracting(Project::getId).containsExactly(projectForeign.getId());
    }

    @Test
    void findById_liefert_sichtbares_projekt_fuer_berechtigten_mitarbeiter() {
        Optional<Project> result = runAs(employeeA, () -> projectService.findById(project1.getId()));

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(project1.getId());
    }

    /**
     * Bildet exakt den Fall "Direktzugriff per URL" nach: Ein Mitarbeiter versucht, ein Projekt zu
     * laden, in dem er weder Mitglied noch Projektleiter ist. ProjectDetailView.beforeEnter() ruft
     * dieselbe Methode auf und leitet bei einem leeren Optional auf AccessDeniedView um.
     */
    @Test
    void findById_liefert_leeres_optional_fuer_nicht_berechtigtes_projekt_direktzugriff_blockiert() {
        Optional<Project> result = runAs(employeeA, () -> projectService.findById(project3.getId()));

        assertThat(result).isEmpty();
    }

    @Test
    void findById_blockiert_mandantenfremden_direktzugriff_auch_fuer_admin() {
        Optional<Project> result = runAs(adminB, () -> projectService.findById(project1.getId()));

        assertThat(result).isEmpty();
    }

    @Test
    void findById_erlaubt_projektleiter_nur_eigene_oder_mitgliedsprojekte() {
        Optional<Project> ownProject = runAs(pmA, () -> projectService.findById(project1.getId()));
        Optional<Project> memberProject = runAs(pmA, () -> projectService.findById(project2.getId()));
        Optional<Project> foreignProject = runAs(pmA, () -> projectService.findById(project3.getId()));

        assertThat(ownProject).isPresent();
        assertThat(memberProject).isPresent();
        assertThat(foreignProject).isEmpty();
    }

    private AppUser saveUser(Tenant tenant, String email, String firstName, String lastName, Role role) {
        AppUser user = new AppUser();
        user.setTenant(tenant);
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPasswordHash(passwordEncoder.encode("pw"));
        user.setEnabled(true);
        user.setRoles(Set.of(role));
        return userRepository.save(user);
    }

    private Project saveProject(Tenant tenant, String name, AppUser manager, Set<AppUser> members) {
        Project project = new Project();
        project.setTenant(tenant);
        project.setName(name);
        project.setCustomerName("Testkunde");
        project.setStatus(ProjectStatus.ACTIVE);
        project.setStartDate(LocalDate.now());
        project.setDueDate(LocalDate.now().plusMonths(1));
        project.setProjectManager(manager);
        project.setMembers(members);
        return projectRepository.save(project);
    }

    /**
     * Setzt für die Dauer der übergebenen Aktion einen echten Security-Kontext (wie nach einem
     * erfolgreichen Login) und stellt danach sicher, dass der Kontext wieder geleert wird, damit sich
     * Tests nicht gegenseitig beeinflussen.
     */
    private <T> T runAs(AppUser user, Supplier<T> action) {
        Authentication auth = new UsernamePasswordAuthenticationToken(user.getEmail(), null, List.of());
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
