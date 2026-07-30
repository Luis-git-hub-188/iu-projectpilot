package de.iu.projectpilot.config;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.repository.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;

@Component
public class DataInitializer implements ApplicationRunner {

    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final AppUserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(TenantRepository tenantRepository, RoleRepository roleRepository,
                           AppUserRepository userRepository, ProjectRepository projectRepository,
                           TaskRepository taskRepository, PasswordEncoder passwordEncoder) {
        this.tenantRepository = tenantRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (tenantRepository.count() > 0) {
            return;
        }

        Tenant tenant = new Tenant("Muster IT-Dienstleister GmbH");
        tenantRepository.save(tenant);

        Role roleAdmin = new Role(RoleType.ADMIN);
        Role rolePm = new Role(RoleType.PROJECT_MANAGER);
        Role roleEmp = new Role(RoleType.EMPLOYEE);
        roleRepository.saveAll(Set.of(roleAdmin, rolePm, roleEmp));

        AppUser admin = createUser(tenant, "admin@example.com", "Admin", "Mustermann",
                "admin123", true, Set.of(roleAdmin));
        AppUser pm = createUser(tenant, "pm@example.com", "Paula", "Projektleiterin",
                "pm123", true, Set.of(rolePm));
        AppUser max = createUser(tenant, "max@example.com", "Max", "Mustermann",
                "max123", true, Set.of(roleEmp));
        AppUser anna = createUser(tenant, "anna@example.com", "Anna", "Musterfrau",
                "anna123", true, Set.of(roleEmp));
        userRepository.saveAll(Set.of(admin, pm, max, anna));

        Project portalProjekt = new Project();
        portalProjekt.setTenant(tenant);
        portalProjekt.setName("Kundenportal Relaunch");
        portalProjekt.setCustomerName("Musterkunde AG");
        portalProjekt.setDescription("Vollständige Überarbeitung des Kundenportals mit modernem UI und REST-Backend.");
        portalProjekt.setStatus(ProjectStatus.ACTIVE);
        portalProjekt.setStartDate(LocalDate.now().minusMonths(2));
        portalProjekt.setDueDate(LocalDate.now().plusMonths(1));
        portalProjekt.setProjectManager(pm);
        portalProjekt.setMembers(Set.of(max, anna));
        projectRepository.save(portalProjekt);

        Project shopProjekt = new Project();
        shopProjekt.setTenant(tenant);
        shopProjekt.setName("Shop-System Wartung");
        shopProjekt.setCustomerName("Beispielhandel GmbH");
        shopProjekt.setDescription("Laufende Wartung und Weiterentwicklung des Online-Shops.");
        shopProjekt.setStatus(ProjectStatus.ACTIVE);
        shopProjekt.setStartDate(LocalDate.now().minusMonths(1));
        shopProjekt.setDueDate(LocalDate.now().plusMonths(3));
        shopProjekt.setProjectManager(pm);
        shopProjekt.setMembers(Set.of(max));
        projectRepository.save(shopProjekt);

        Project altProjekt = new Project();
        altProjekt.setTenant(tenant);
        altProjekt.setName("Archiviertes Altprojekt");
        altProjekt.setCustomerName("Altkunde GmbH");
        altProjekt.setDescription("Abgeschlossenes Migrationsprojekt, jetzt archiviert.");
        altProjekt.setStatus(ProjectStatus.ARCHIVED);
        altProjekt.setStartDate(LocalDate.now().minusYears(1));
        altProjekt.setDueDate(LocalDate.now().minusMonths(3));
        altProjekt.setProjectManager(pm);
        altProjekt.setMembers(Set.of(anna));
        projectRepository.save(altProjekt);

        createTask(portalProjekt, "Anforderungsanalyse", "Stakeholder-Interviews und Lastenheft erstellen.",
                TaskStatus.DONE, max, admin, LocalDate.now().minusWeeks(6));
        createTask(portalProjekt, "UI-Mockups", "Wireframes und Designvorlagen erstellen.",
                TaskStatus.DONE, anna, pm, LocalDate.now().minusWeeks(4));
        createTask(portalProjekt, "Backend-API implementieren", "REST-Endpunkte für Kundendaten.",
                TaskStatus.IN_PROGRESS, max, pm, LocalDate.now().plusWeeks(1));
        createTask(portalProjekt, "Frontend-Integration", "Vaadin-Views mit Backend verbinden.",
                TaskStatus.IN_PROGRESS, anna, pm, LocalDate.now().plusWeeks(2));
        createTask(portalProjekt, "Abnahmetests", "Integrationstests mit Kunde durchführen.",
                TaskStatus.OPEN, max, pm, LocalDate.now().plusMonths(1));

        createTask(shopProjekt, "Dependency-Updates", "Maven-Abhängigkeiten auf aktuelle Versionen heben.",
                TaskStatus.DONE, max, pm, LocalDate.now().minusWeeks(2));
        createTask(shopProjekt, "Performance-Optimierung", "Datenbankabfragen analysieren und optimieren.",
                TaskStatus.OPEN, max, pm, LocalDate.now().plusWeeks(3));
    }

    private AppUser createUser(Tenant tenant, String email, String firstName, String lastName,
                               String rawPassword, boolean enabled, Set<Role> roles) {
        AppUser user = new AppUser();
        user.setTenant(tenant);
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setEnabled(enabled);
        user.setRoles(roles);
        return user;
    }

    private void createTask(Project project, String title, String description,
                            TaskStatus status, AppUser assignee, AppUser createdBy, LocalDate dueDate) {
        Task task = new Task();
        task.setProject(project);
        task.setTitle(title);
        task.setDescription(description);
        task.setStatus(status);
        task.setAssignee(assignee);
        task.setCreatedBy(createdBy);
        task.setDueDate(dueDate);
        taskRepository.save(task);
    }
}
