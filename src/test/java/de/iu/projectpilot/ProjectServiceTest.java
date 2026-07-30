package de.iu.projectpilot;

import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.AccessControlService;
import de.iu.projectpilot.service.ProjectService;
import de.iu.projectpilot.repository.ProjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private AccessControlService accessControlService;

    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(projectRepository, taskRepository,
            currentUserService, accessControlService);
    }

    @Test
    void fortschritt_bei_null_aufgaben_ist_null_prozent() {
        Project project = new Project();
        project.setName("Test");
        when(taskRepository.countByProject(project)).thenReturn(0L);

        int progress = projectService.calculateProgress(project);

        assertThat(progress).isEqualTo(0);
    }

    @Test
    void fortschritt_bei_haelfte_erledigt_ist_fuenfzig_prozent() {
        Project project = new Project();
        project.setName("Test");
        when(taskRepository.countByProject(project)).thenReturn(4L);
        when(taskRepository.countByProjectAndStatus(project, TaskStatus.DONE)).thenReturn(2L);

        int progress = projectService.calculateProgress(project);

        assertThat(progress).isEqualTo(50);
    }

    @Test
    void fortschritt_bei_allen_erledigt_ist_hundert_prozent() {
        Project project = new Project();
        project.setName("Test");
        when(taskRepository.countByProject(project)).thenReturn(3L);
        when(taskRepository.countByProjectAndStatus(project, TaskStatus.DONE)).thenReturn(3L);

        int progress = projectService.calculateProgress(project);

        assertThat(progress).isEqualTo(100);
    }

    @Test
    void projekt_loeschen_ohne_berechtigung_wirft_security_exception() {
        Tenant tenant = new Tenant("Test GmbH");
        tenant.setId(1L);

        AppUser employee = new AppUser();
        employee.setId(2L);
        employee.setTenant(tenant);

        Project project = new Project();
        project.setId(5L);
        project.setTenant(tenant);
        project.setName("Testprojekt");

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));
        when(accessControlService.canDeleteProject(employee, project)).thenReturn(false);

        assertThatThrownBy(() -> projectService.deleteProject(5L))
            .isInstanceOf(SecurityException.class);
    }

    @Test
    void projekt_loeschen_mit_berechtigung_loescht_projekt_und_aufgaben() {
        Tenant tenant = new Tenant("Test GmbH");
        tenant.setId(1L);

        AppUser admin = new AppUser();
        admin.setId(1L);
        admin.setTenant(tenant);

        Project project = new Project();
        project.setId(5L);
        project.setTenant(tenant);
        project.setName("Testprojekt");

        Task task = new Task();
        task.setId(10L);
        task.setProject(project);
        task.setTitle("Alte Aufgabe");

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(admin);
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));
        when(accessControlService.canDeleteProject(admin, project)).thenReturn(true);
        when(taskRepository.findByProject(project)).thenReturn(List.of(task));
        when(projectRepository.save(project)).thenReturn(project);

        projectService.deleteProject(5L);

        verify(taskRepository).deleteAll(List.of(task));
        verify(projectRepository).delete(project);
    }

    /**
     * Diese drei Tests nutzen bewusst die ECHTE AccessControlService-Implementierung (nicht
     * gemockt), um die vom Anwender geforderte Löschregel end-to-end über ProjectService
     * abzusichern: Admin darf jedes Projekt seines Mandanten löschen, ein Projektleiter nur seine
     * eigenen geleiteten Projekte, ein Mitarbeiter gar keine Projekte.
     */
    @Test
    void admin_darf_projekt_loeschen() {
        ProjectService serviceWithRealAccessControl = new ProjectService(
            projectRepository, taskRepository, currentUserService, new AccessControlService()
        );

        Tenant tenant = new Tenant("Test GmbH");
        tenant.setId(1L);
        AppUser admin = buildUserWithRole(1L, tenant, RoleType.ADMIN);
        AppUser pm = buildUserWithRole(2L, tenant, RoleType.PROJECT_MANAGER);

        Project project = new Project();
        project.setId(5L);
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pm);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(admin);
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));
        when(taskRepository.findByProject(project)).thenReturn(List.of());
        when(projectRepository.save(project)).thenReturn(project);

        serviceWithRealAccessControl.deleteProject(5L);

        verify(projectRepository).delete(project);
    }

    @Test
    void projektleiter_darf_eigenes_projekt_loeschen_aber_nicht_fremdes() {
        ProjectService serviceWithRealAccessControl = new ProjectService(
            projectRepository, taskRepository, currentUserService, new AccessControlService()
        );

        Tenant tenant = new Tenant("Test GmbH");
        tenant.setId(1L);
        AppUser pmOwner = buildUserWithRole(2L, tenant, RoleType.PROJECT_MANAGER);
        AppUser pmOther = buildUserWithRole(3L, tenant, RoleType.PROJECT_MANAGER);

        Project ownProject = new Project();
        ownProject.setId(5L);
        ownProject.setTenant(tenant);
        ownProject.setName("Eigenes Projekt");
        ownProject.setProjectManager(pmOwner);

        Project foreignProject = new Project();
        foreignProject.setId(6L);
        foreignProject.setTenant(tenant);
        foreignProject.setName("Fremdes Projekt");
        foreignProject.setProjectManager(pmOther);

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(pmOwner);
        when(projectRepository.findById(5L)).thenReturn(Optional.of(ownProject));
        when(projectRepository.findById(6L)).thenReturn(Optional.of(foreignProject));
        when(taskRepository.findByProject(ownProject)).thenReturn(List.of());
        when(projectRepository.save(ownProject)).thenReturn(ownProject);

        serviceWithRealAccessControl.deleteProject(5L);
        verify(projectRepository).delete(ownProject);

        assertThatThrownBy(() -> serviceWithRealAccessControl.deleteProject(6L))
            .isInstanceOf(SecurityException.class);
    }

    @Test
    void mitarbeiter_darf_kein_projekt_loeschen() {
        ProjectService serviceWithRealAccessControl = new ProjectService(
            projectRepository, taskRepository, currentUserService, new AccessControlService()
        );

        Tenant tenant = new Tenant("Test GmbH");
        tenant.setId(1L);
        AppUser employee = buildUserWithRole(4L, tenant, RoleType.EMPLOYEE);
        AppUser pm = buildUserWithRole(2L, tenant, RoleType.PROJECT_MANAGER);

        Project project = new Project();
        project.setId(5L);
        project.setTenant(tenant);
        project.setName("Testprojekt");
        project.setProjectManager(pm);
        project.setMembers(Set.of(employee));

        when(currentUserService.getCurrentUserOrThrow()).thenReturn(employee);
        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> serviceWithRealAccessControl.deleteProject(5L))
            .isInstanceOf(SecurityException.class);

        verify(projectRepository, org.mockito.Mockito.never()).delete(project);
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
