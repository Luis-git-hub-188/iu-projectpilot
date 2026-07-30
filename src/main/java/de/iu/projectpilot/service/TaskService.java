package de.iu.projectpilot.service;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.ProjectStatus;
import de.iu.projectpilot.domain.Task;
import de.iu.projectpilot.domain.TaskStatus;
import de.iu.projectpilot.repository.ProjectRepository;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final CurrentUserService currentUserService;
    private final AccessControlService accessControlService;

    public TaskService(
        TaskRepository taskRepository,
        ProjectRepository projectRepository,
        CurrentUserService currentUserService,
        AccessControlService accessControlService
    ) {
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.currentUserService = currentUserService;
        this.accessControlService = accessControlService;
    }

    @Transactional(readOnly = true)
    public List<Task> findTasksForProject(Long projectId) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden."));

        if (!accessControlService.canViewProject(currentUser, project)) {
            throw new SecurityException("Keine Berechtigung zum Anzeigen der Aufgaben.");
        }

        return taskRepository.findByProject(project);
    }

    @Transactional(readOnly = true)
    public List<AppUser> findAssignableUsersForProject(Long projectId) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden."));

        if (!accessControlService.canViewProject(currentUser, project)) {
            throw new SecurityException("Keine Berechtigung zum Anzeigen der zuweisbaren Benutzer.");
        }

        List<AppUser> assignableUsers = new ArrayList<>();

        addUserIfMissing(assignableUsers, project.getProjectManager());

        if (project.getMembers() != null) {
            for (AppUser member : project.getMembers()) {
                addUserIfMissing(assignableUsers, member);
            }
        }

        return assignableUsers;
    }

    @Transactional
    public Task createTask(
        Long projectId,
        String title,
        String description,
        TaskStatus status,
        AppUser assignee,
        LocalDate dueDate
    ) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new IllegalArgumentException("Projekt nicht gefunden."));

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new IllegalStateException("Aufgaben können in archivierten Projekten nicht erstellt werden.");
        }

        if (!accessControlService.canCreateTask(currentUser, project)) {
            log.warn("Aufgabe erstellen abgelehnt: Benutzer {} (Rollen {}) darf in Projekt {} ({}) keine "
                    + "Aufgaben erstellen.",
                currentUser.getEmail(), currentUser.getRoles(), project.getId(), project.getName());
            throw new SecurityException("Keine Berechtigung zum Erstellen von Aufgaben.");
        }

        validateTitle(title);

        AppUser managedAssignee = findManagedAssignableUser(project, assignee);

        Task task = new Task();
        task.setProject(project);
        task.setTitle(title.trim());
        task.setDescription(description != null ? description.trim() : "");
        task.setStatus(status != null ? status : TaskStatus.OPEN);
        task.setAssignee(managedAssignee);
        task.setCreatedBy(currentUser);
        task.setDueDate(dueDate);

        return taskRepository.save(task);
    }

    @Transactional
    public Task updateTask(
        Long taskId,
        String title,
        String description,
        TaskStatus status,
        AppUser assignee,
        LocalDate dueDate
    ) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new IllegalArgumentException("Aufgabe nicht gefunden."));

        Project project = task.getProject();

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new IllegalStateException("Aufgaben in archivierten Projekten können nicht bearbeitet werden.");
        }

        if (!accessControlService.canEditTask(currentUser, project, task)) {
            log.warn("Aufgabe bearbeiten abgelehnt: Benutzer {} (Rollen {}) darf Aufgabe {} in Projekt {} ({}) "
                    + "nicht bearbeiten (zugewiesen an: {}).",
                currentUser.getEmail(), currentUser.getRoles(), taskId, project.getId(), project.getName(),
                task.getAssignee() != null ? task.getAssignee().getEmail() : "niemand");
            throw new SecurityException(
                "Keine Berechtigung zum Bearbeiten dieser Aufgabe. Mitarbeitende dürfen nur ihre eigenen, "
                    + "ihnen zugewiesenen Aufgaben bearbeiten.");
        }

        validateTitle(title);

        AppUser managedAssignee = findManagedAssignableUser(project, assignee);

        task.setTitle(title.trim());
        task.setDescription(description != null ? description.trim() : "");
        task.setStatus(status != null ? status : TaskStatus.OPEN);
        task.setAssignee(managedAssignee);
        task.setDueDate(dueDate);

        return taskRepository.save(task);
    }

    @Transactional
    public Task changeStatus(Long taskId, TaskStatus newStatus) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new IllegalArgumentException("Aufgabe nicht gefunden."));

        Project project = task.getProject();

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new IllegalStateException("Statuswechsel in archivierten Projekten nicht möglich.");
        }

        if (!accessControlService.canEditTask(currentUser, project, task)) {
            throw new SecurityException(
                "Keine Berechtigung zum Ändern des Aufgabenstatus. Mitarbeitende dürfen nur den Status "
                    + "ihrer eigenen, ihnen zugewiesenen Aufgaben ändern.");
        }

        if (newStatus == null) {
            throw new IllegalArgumentException("Es muss ein gültiger Aufgabenstatus ausgewählt werden.");
        }

        task.setStatus(newStatus);

        return taskRepository.save(task);
    }

    /**
     * Löscht eine Aufgabe endgültig. Nur zulässig in aktiven Projekten und nur für Admin
     * bzw. den Projektleiter des Projekts (siehe AccessControlService.canDeleteTask).
     */
    @Transactional
    public void deleteTask(Long taskId) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new IllegalArgumentException("Aufgabe nicht gefunden."));

        Project project = task.getProject();

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new IllegalStateException("Aufgaben in archivierten Projekten können nicht gelöscht werden.");
        }

        if (!accessControlService.canDeleteTask(currentUser, project)) {
            throw new SecurityException("Keine Berechtigung zum Löschen dieser Aufgabe.");
        }

        taskRepository.delete(task);
    }

    @Transactional(readOnly = true)
    public Optional<Task> findById(Long id) {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        return taskRepository.findById(id)
            .filter(task -> accessControlService.canViewProject(currentUser, task.getProject()));
    }

    private void validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Der Aufgabentitel darf nicht leer sein.");
        }
    }

    private AppUser findManagedAssignableUser(Project project, AppUser assignee) {
        if (assignee == null || assignee.getId() == null) {
            return null;
        }

        if (project.getProjectManager() != null
            && project.getProjectManager().getId().equals(assignee.getId())) {
            return project.getProjectManager();
        }

        if (project.getMembers() != null) {
            for (AppUser member : project.getMembers()) {
                if (member.getId().equals(assignee.getId())) {
                    return member;
                }
            }
        }

        throw new SecurityException("Die Aufgabe darf nur Projektmitgliedern oder dem Projektleiter zugewiesen werden.");
    }

    private void addUserIfMissing(List<AppUser> users, AppUser user) {
        if (user == null || user.getId() == null) {
            return;
        }

        boolean alreadyExists = users.stream()
            .anyMatch(existingUser -> existingUser.getId().equals(user.getId()));

        if (!alreadyExists) {
            users.add(user);
        }
    }
}