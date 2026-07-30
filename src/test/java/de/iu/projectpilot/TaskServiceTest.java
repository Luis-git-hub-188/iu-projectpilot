package de.iu.projectpilot;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.repository.ProjectRepository;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.AccessControlService;
import de.iu.projectpilot.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock private TaskRepository taskRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private CurrentUserService currentUserService;
    @Mock private AccessControlService accessControlService;

    private TaskService taskService;

    private Tenant tenant;
    private AppUser employee;
    private Project activeProject;
    private Project archivedProject;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(taskRepository, projectRepository, currentUserService, accessControlService);

        tenant = new Tenant("Muster GmbH");
        tenant.setId(1L);

        Role empRole = new Role(RoleType.EMPLOYEE);
        empRole.setId(3L);

        employee = new AppUser();
        employee.setId(2L);
        employee.setTenant(tenant);
        employee.setEmail("emp@test.com");
        employee.setFirstName("Max");
        employee.setLastName("Muster");
        employee.setPasswordHash("hash");
        employee.setEnabled(true);
        employee.setRoles(Set.of(empRole));

        activeProject = new Project();
        activeProject.setId(10L);
        activeProject.setTenant(tenant);
        activeProject.setName("Aktives Projekt");
        activeProject.setStatus(ProjectStatus.ACTIVE);
        activeProject.setMembers(Set.of(employee));

        archivedProject = new Project();
        archivedProject.setId(20L);
        archivedProject.setTenant(tenant);
        archivedProject.setName("Archiviertes Projekt");
        archivedProject.setStatus(ProjectStatus.ARCHIVED);
        archivedProject.setMembers(Set.of(employee));
    }

    @Test
    void aufgabe_in_aktivem_projekt_kann_erstellt_werden() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(projectRepository.findById(10L)).thenReturn(Optional.of(activeProject));
        when(accessControlService.canCreateTask(employee, activeProject)).thenReturn(true);

        Task saved = new Task();
        saved.setId(1L);
        saved.setTitle("Test");
        saved.setProject(activeProject);
        saved.setStatus(TaskStatus.OPEN);
        when(taskRepository.save(any(Task.class))).thenReturn(saved);

        Task result = taskService.createTask(10L, "Test", "Beschreibung", TaskStatus.OPEN, employee, null);

        assertThat(result).isNotNull();
        assertThat(result.getTitle()).isEqualTo("Test");
    }

    @Test
    void aufgabe_in_archiviertem_projekt_wirft_exception() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(projectRepository.findById(20L)).thenReturn(Optional.of(archivedProject));

        assertThatThrownBy(() -> taskService.createTask(20L, "Test", null, TaskStatus.OPEN, employee, null))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("archiviert");
    }

    @Test
    void statuswechsel_in_aktivem_projekt_funktioniert() {
        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);

        Task task = new Task();
        task.setId(5L);
        task.setProject(activeProject);
        task.setStatus(TaskStatus.OPEN);
        task.setTitle("Aufgabe");

        when(accessControlService.canEditTask(employee, activeProject, task)).thenReturn(true);
        when(taskRepository.findById(5L)).thenReturn(Optional.of(task));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        Task result = taskService.changeStatus(5L, TaskStatus.DONE);

        assertThat(result.getStatus()).isEqualTo(TaskStatus.DONE);
    }

    @Test
    void aufgabe_loeschen_ohne_berechtigung_wirft_security_exception() {
        Task task = new Task();
        task.setId(7L);
        task.setProject(activeProject);
        task.setTitle("Aufgabe");

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(taskRepository.findById(7L)).thenReturn(Optional.of(task));
        when(accessControlService.canDeleteTask(employee, activeProject)).thenReturn(false);

        assertThatThrownBy(() -> taskService.deleteTask(7L))
            .isInstanceOf(SecurityException.class);
    }

    @Test
    void aufgabe_in_archiviertem_projekt_kann_nicht_geloescht_werden() {
        Task task = new Task();
        task.setId(8L);
        task.setProject(archivedProject);
        task.setTitle("Alte Aufgabe");

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(taskRepository.findById(8L)).thenReturn(Optional.of(task));

        assertThatThrownBy(() -> taskService.deleteTask(8L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("archiviert");
    }

    @Test
    void aufgabe_mit_berechtigung_kann_geloescht_werden() {
        Task task = new Task();
        task.setId(9L);
        task.setProject(activeProject);
        task.setTitle("Aufgabe");

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(taskRepository.findById(9L)).thenReturn(Optional.of(task));
        when(accessControlService.canDeleteTask(employee, activeProject)).thenReturn(true);

        taskService.deleteTask(9L);

        verify(taskRepository).delete(task);
    }

    /**
     * Diese Tests nutzen bewusst die ECHTE AccessControlService-Implementierung (statt Mock), um
     * end-to-end über TaskService abzusichern, dass Admin und Projektleiter (in ihren eigenen
     * Projekten) Aufgaben wieder erstellen und bearbeiten können - genau das war laut Fehlerbericht
     * zuletzt nicht mehr der Fall.
     */
    @Test
    void admin_kann_aufgabe_erstellen_und_bearbeiten() {
        TaskService serviceWithRealAccessControl = new TaskService(
            taskRepository, projectRepository, currentUserService, new AccessControlService()
        );

        AppUser admin = buildUserWithRole(1L, tenant, RoleType.ADMIN);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(admin);
        when(projectRepository.findById(10L)).thenReturn(Optional.of(activeProject));
        // save() gibt (wie das echte Repository) das übergebene, ggf. veränderte Objekt zurück,
        // statt eines fest verdrahteten Rückgabewerts - sonst würde der zweite save()-Aufruf
        // (im updateTask) fälschlich wieder den alten Zustand liefern.
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        Task created = serviceWithRealAccessControl.createTask(
            10L, "Admin-Aufgabe", "Beschreibung", TaskStatus.OPEN, null, null
        );
        assertThat(created.getTitle()).isEqualTo("Admin-Aufgabe");
        created.setId(100L);

        when(taskRepository.findById(100L)).thenReturn(Optional.of(created));

        Task updated = serviceWithRealAccessControl.updateTask(
            100L, "Geänderter Titel", "Neue Beschreibung", TaskStatus.IN_PROGRESS, null, null
        );
        assertThat(updated.getTitle()).isEqualTo("Geänderter Titel");
    }

    @Test
    void projektleiter_kann_aufgabe_im_eigenen_projekt_erstellen_und_bearbeiten() {
        TaskService serviceWithRealAccessControl = new TaskService(
            taskRepository, projectRepository, currentUserService, new AccessControlService()
        );

        AppUser pmOwner = buildUserWithRole(20L, tenant, RoleType.PROJECT_MANAGER);
        Project ownedProject = new Project();
        ownedProject.setId(30L);
        ownedProject.setTenant(tenant);
        ownedProject.setName("Geleitetes Projekt");
        ownedProject.setStatus(ProjectStatus.ACTIVE);
        ownedProject.setProjectManager(pmOwner);
        ownedProject.setMembers(Set.of(employee));

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(pmOwner);
        when(projectRepository.findById(30L)).thenReturn(Optional.of(ownedProject));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        Task created = serviceWithRealAccessControl.createTask(
            30L, "PM-Aufgabe", null, TaskStatus.OPEN, employee, null
        );
        assertThat(created.getTitle()).isEqualTo("PM-Aufgabe");
        created.setId(200L);

        when(taskRepository.findById(200L)).thenReturn(Optional.of(created));

        Task updated = serviceWithRealAccessControl.updateTask(
            200L, "PM-Aufgabe bearbeitet", "Beschreibung ergänzt", TaskStatus.DONE, employee, null
        );
        assertThat(updated.getTitle()).isEqualTo("PM-Aufgabe bearbeitet");
    }

    @Test
    void projektleiter_darf_in_fremdem_projekt_keine_aufgabe_erstellen() {
        TaskService serviceWithRealAccessControl = new TaskService(
            taskRepository, projectRepository, currentUserService, new AccessControlService()
        );

        AppUser pmOther = buildUserWithRole(21L, tenant, RoleType.PROJECT_MANAGER);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(pmOther);
        when(projectRepository.findById(10L)).thenReturn(Optional.of(activeProject));

        assertThatThrownBy(() -> serviceWithRealAccessControl.createTask(
            10L, "Sollte scheitern", null, TaskStatus.OPEN, null, null
        )).isInstanceOf(SecurityException.class);
    }

    /**
     * Neue Regel: Mitarbeitende dürfen NUR ihre eigene, ihnen zugewiesene Aufgabe bearbeiten -
     * nicht beliebige andere Aufgaben desselben Projekts, auch wenn sie dort Mitglied sind.
     */
    @Test
    void mitarbeiter_darf_eigene_zugewiesene_aufgabe_bearbeiten() {
        TaskService serviceWithRealAccessControl = new TaskService(
            taskRepository, projectRepository, currentUserService, new AccessControlService()
        );

        Task ownTask = new Task();
        ownTask.setId(50L);
        ownTask.setProject(activeProject);
        ownTask.setTitle("Eigene Aufgabe");
        ownTask.setStatus(TaskStatus.OPEN);
        ownTask.setAssignee(employee);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(taskRepository.findById(50L)).thenReturn(Optional.of(ownTask));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));

        Task updated = serviceWithRealAccessControl.updateTask(
            50L, "Eigene Aufgabe bearbeitet", "Text", TaskStatus.IN_PROGRESS, employee, null
        );

        assertThat(updated.getTitle()).isEqualTo("Eigene Aufgabe bearbeitet");
    }

    @Test
    void mitarbeiter_darf_fremde_aufgabe_im_selben_projekt_nicht_bearbeiten() {
        TaskService serviceWithRealAccessControl = new TaskService(
            taskRepository, projectRepository, currentUserService, new AccessControlService()
        );

        AppUser colleague = buildUserWithRole(6L, tenant, RoleType.EMPLOYEE);

        Task colleagueTask = new Task();
        colleagueTask.setId(51L);
        colleagueTask.setProject(activeProject);
        colleagueTask.setTitle("Fremde Aufgabe");
        colleagueTask.setStatus(TaskStatus.OPEN);
        colleagueTask.setAssignee(colleague);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(taskRepository.findById(51L)).thenReturn(Optional.of(colleagueTask));

        assertThatThrownBy(() -> serviceWithRealAccessControl.updateTask(
            51L, "Sollte scheitern", null, TaskStatus.DONE, colleague, null
        )).isInstanceOf(SecurityException.class);
    }

    @Test
    void mitarbeiter_darf_status_einer_nicht_zugewiesenen_aufgabe_nicht_aendern() {
        TaskService serviceWithRealAccessControl = new TaskService(
            taskRepository, projectRepository, currentUserService, new AccessControlService()
        );

        AppUser colleague = buildUserWithRole(7L, tenant, RoleType.EMPLOYEE);

        Task colleagueTask = new Task();
        colleagueTask.setId(52L);
        colleagueTask.setProject(activeProject);
        colleagueTask.setTitle("Fremde Aufgabe");
        colleagueTask.setStatus(TaskStatus.OPEN);
        colleagueTask.setAssignee(colleague);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(taskRepository.findById(52L)).thenReturn(Optional.of(colleagueTask));

        assertThatThrownBy(() -> serviceWithRealAccessControl.changeStatus(52L, TaskStatus.DONE))
            .isInstanceOf(SecurityException.class);
    }

    private AppUser buildUserWithRole(Long id, Tenant tenant, RoleType roleType) {
        Role role = new Role(roleType);
        role.setId((long) roleType.ordinal() + 1);

        AppUser user = new AppUser();
        user.setId(id);
        user.setTenant(tenant);
        user.setEmail("user" + id + "@test.com");
        user.setFirstName("User");
        user.setLastName("" + id);
        user.setPasswordHash("hash");
        user.setEnabled(true);
        user.setRoles(Set.of(role));
        return user;
    }
}
