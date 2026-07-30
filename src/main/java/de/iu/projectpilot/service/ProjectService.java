package de.iu.projectpilot.service;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.ProjectStatus;
import de.iu.projectpilot.domain.RoleType;
import de.iu.projectpilot.domain.Task;
import de.iu.projectpilot.domain.TaskStatus;
import de.iu.projectpilot.repository.ProjectRepository;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final CurrentUserService currentUserService;
    private final AccessControlService accessControlService;

    public ProjectService(
        ProjectRepository projectRepository,
        TaskRepository taskRepository,
        CurrentUserService currentUserService,
        AccessControlService accessControlService
    ) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.currentUserService = currentUserService;
        this.accessControlService = accessControlService;
    }

    @Transactional(readOnly = true)
    public List<Project> findVisibleProjects() {
        AppUser user = currentUserService.getCurrentUserOrThrow();

        if (user.hasRole(RoleType.ADMIN)) {
            return projectRepository.findByTenant(user.getTenant());
        }

        return projectRepository.findByTenantAndUserIsMemberOrManager(user.getTenant(), user);
    }

    @Transactional(readOnly = true)
    public Optional<Project> findById(Long id) {
        AppUser user = currentUserService.getCurrentUserOrThrow();

        return projectRepository.findById(id)
            .filter(project -> accessControlService.canViewProject(user, project));
    }

    @Transactional
    public Project createProject(
        String name,
        String customerName,
        String description,
        LocalDate startDate,
        LocalDate dueDate,
        AppUser projectManager,
        Set<AppUser> members
    ) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        if (!accessControlService.canCreateProject(currentUser)) {
            throw new SecurityException("Keine Berechtigung zum Anlegen von Projekten.");
        }

        validateProjectInput(
            name,
            customerName,
            startDate,
            dueDate,
            projectManager,
            members,
            currentUser
        );

        Project project = new Project();
        project.setTenant(currentUser.getTenant());
        project.setName(name.trim());
        project.setCustomerName(customerName.trim());
        project.setDescription(description != null ? description.trim() : "");
        project.setStatus(ProjectStatus.ACTIVE);
        project.setStartDate(startDate);
        project.setDueDate(dueDate);
        project.setProjectManager(projectManager);
        project.setMembers(members != null ? new HashSet<>(members) : new HashSet<>());

        return projectRepository.save(project);
    }

    @Transactional
    public Project updateProject(
        Long projectId,
        String name,
        String customerName,
        String description,
        LocalDate startDate,
        LocalDate dueDate,
        AppUser projectManager,
        Set<AppUser> members
    ) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden: " + projectId));

        if (!accessControlService.canEditProject(currentUser, project)) {
            throw new SecurityException("Keine Berechtigung zum Bearbeiten dieses Projekts.");
        }

        validateProjectInput(
            name,
            customerName,
            startDate,
            dueDate,
            projectManager,
            members,
            currentUser
        );

        project.setName(name.trim());
        project.setCustomerName(customerName.trim());
        project.setDescription(description != null ? description.trim() : "");
        project.setStartDate(startDate);
        project.setDueDate(dueDate);
        project.setProjectManager(projectManager);
        project.setMembers(members != null ? new HashSet<>(members) : new HashSet<>());

        return projectRepository.save(project);
    }

    @Transactional
    public Project archiveProject(Long projectId) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden: " + projectId));

        if (!accessControlService.canEditProject(currentUser, project)) {
            throw new SecurityException("Keine Berechtigung zum Archivieren.");
        }

        project.setStatus(ProjectStatus.ARCHIVED);

        return projectRepository.save(project);
    }

    /**
     * Löscht ein Projekt endgültig inklusive aller zugehörigen Aufgaben.
     * Admins dürfen jedes Projekt des eigenen Mandanten löschen, Projektleiter nur ihre eigenen
     * geleiteten Projekte (siehe AccessControlService.canDeleteProject). Für fremde Projekte bleibt
     * einem Projektleiter nur die weniger destruktive "Archivieren"-Funktion.
     */
    @Transactional
    public void deleteProject(Long projectId) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden: " + projectId));

        if (!accessControlService.canDeleteProject(currentUser, project)) {
            throw new SecurityException("Keine Berechtigung zum Löschen dieses Projekts.");
        }

        List<Task> tasks = taskRepository.findByProject(project);
        taskRepository.deleteAll(tasks);

        // Mitgliedschaften (Join-Tabelle project_members) explizit lösen, bevor das Projekt entfernt wird.
        project.getMembers().clear();
        projectRepository.save(project);

        projectRepository.delete(project);
    }

    @Transactional(readOnly = true)
    public int calculateProgress(Project project) {
        long total = taskRepository.countByProject(project);

        if (total == 0) {
            return 0;
        }

        long done = taskRepository.countByProjectAndStatus(project, TaskStatus.DONE);

        return (int) Math.round((double) done / total * 100);
    }

    private void validateProjectInput(
        String name,
        String customerName,
        LocalDate startDate,
        LocalDate dueDate,
        AppUser projectManager,
        Set<AppUser> members,
        AppUser currentUser
    ) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Der Projektname darf nicht leer sein.");
        }

        if (customerName == null || customerName.isBlank()) {
            throw new IllegalArgumentException("Der Kunde darf nicht leer sein.");
        }

        if (projectManager == null) {
            throw new IllegalArgumentException("Es muss ein Projektleiter ausgewählt werden.");
        }

        if (startDate != null && dueDate != null && dueDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Das Fälligkeitsdatum darf nicht vor dem Startdatum liegen.");
        }

        if (!isSameTenant(currentUser, projectManager)) {
            throw new SecurityException("Der Projektleiter gehört nicht zum aktuellen Mandanten.");
        }

        if (members != null) {
            for (AppUser member : members) {
                if (!isSameTenant(currentUser, member)) {
                    throw new SecurityException("Ein ausgewähltes Projektmitglied gehört nicht zum aktuellen Mandanten.");
                }
            }
        }
    }

    private boolean isSameTenant(AppUser currentUser, AppUser otherUser) {
        if (currentUser == null || otherUser == null) {
            return false;
        }

        if (currentUser.getTenant() == null || otherUser.getTenant() == null) {
            return false;
        }

        return currentUser.getTenant().getId().equals(otherUser.getTenant().getId());
    }
}