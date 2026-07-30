package de.iu.projectpilot.service;

import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.RoleType;
import de.iu.projectpilot.domain.Task;
import org.springframework.stereotype.Service;

@Service
public class AccessControlService {

    public boolean canViewProject(AppUser user, Project project) {
        if (!hasSameTenant(user, project)) {
            return false;
        }

        if (user.hasRole(RoleType.ADMIN)) {
            return true;
        }

        if (user.hasRole(RoleType.PROJECT_MANAGER)) {
            return isProjectManager(user, project) || isProjectMember(user, project);
        }

        return isProjectMember(user, project);
    }

    public boolean canEditProject(AppUser user, Project project) {
        if (!hasSameTenant(user, project)) {
            return false;
        }

        if (user.hasRole(RoleType.ADMIN)) {
            return true;
        }

        if (user.hasRole(RoleType.PROJECT_MANAGER)) {
            return isProjectManager(user, project);
        }

        return false;
    }

    public boolean canCreateProject(AppUser user) {
        if (user == null) {
            return false;
        }

        return user.hasRole(RoleType.ADMIN) || user.hasRole(RoleType.PROJECT_MANAGER);
    }

    public boolean canManageUsers(AppUser user) {
        if (user == null) {
            return false;
        }

        return user.hasRole(RoleType.ADMIN);
    }

    /**
     * Aufgaben erstellen: Admin darf es in jedem Projekt des eigenen Mandanten, ein Projektleiter
     * nur in "eigenen" Projekten (bei denen er als Projektleiter eingetragen ist) und Mitarbeitende
     * nur in Projekten, in denen sie Mitglied sind. Bewusst NICHT über canViewProject() delegiert,
     * da ein Projektleiter Projekte auch nur als Mitglied SEHEN kann, dort aber laut Vorgabe keine
     * Aufgaben erstellen/bearbeiten darf, wenn er nicht selbst der Projektleiter ist.
     */
    public boolean canCreateTask(AppUser user, Project project) {
        if (!hasSameTenant(user, project)) {
            return false;
        }

        if (user.hasRole(RoleType.ADMIN)) {
            return true;
        }

        if (user.hasRole(RoleType.PROJECT_MANAGER)) {
            return isProjectManager(user, project);
        }

        return isProjectMember(user, project);
    }

    /**
     * Grobe Prüfung, ob ein Benutzer GRUNDSÄTZLICH (mindestens eine) Aufgabe in diesem Projekt
     * bearbeiten könnte – folgt derselben Regel wie das Erstellen, siehe
     * {@link #canCreateTask(AppUser, Project)}. Wird in der UI genutzt, um zu entscheiden, ob die
     * Aktionsspalte in der Aufgabentabelle überhaupt angezeigt wird. Für die konkrete Berechtigung
     * auf EINE bestimmte Aufgabe (v. a. relevant für Mitarbeitende) siehe
     * {@link #canEditTask(AppUser, Project, Task)}.
     */
    public boolean canEditTask(AppUser user, Project project) {
        return canCreateTask(user, project);
    }

    /**
     * Aufgabe bearbeiten (inkl. Statuswechsel), bezogen auf EINE konkrete Aufgabe: Admin darf jede
     * Aufgabe in jedem Projekt des eigenen Mandanten bearbeiten. Ein Projektleiter darf jede
     * Aufgabe in seinen EIGENEN (geleiteten) Projekten bearbeiten – ausdrücklich auch Aufgaben, die
     * einem Mitarbeitenden zugewiesen sind. Ein Mitarbeitender darf dagegen NUR seine EIGENE, ihm
     * zugewiesene Aufgabe bearbeiten, nicht die Aufgaben anderer Projektmitglieder.
     */
    public boolean canEditTask(AppUser user, Project project, Task task) {
        if (!hasSameTenant(user, project)) {
            return false;
        }

        if (user.hasRole(RoleType.ADMIN)) {
            return true;
        }

        if (user.hasRole(RoleType.PROJECT_MANAGER)) {
            return isProjectManager(user, project);
        }

        return task != null
            && task.getAssignee() != null
            && task.getAssignee().getId() != null
            && task.getAssignee().getId().equals(user.getId());
    }

    /**
     * Projekt löschen: Admin darf jedes Projekt des eigenen Mandanten löschen. Ein Projektleiter
     * darf zusätzlich seine EIGENEN geleiteten Projekte löschen (inkl. aller zugehörigen Aufgaben) –
     * für fremde Projekte bleibt ihm nur die weniger destruktive "Archivieren"-Funktion.
     * Mitarbeitende dürfen in keinem Fall Projekte löschen.
     */
    public boolean canDeleteProject(AppUser user, Project project) {
        if (!hasSameTenant(user, project)) {
            return false;
        }

        if (user.hasRole(RoleType.ADMIN)) {
            return true;
        }

        if (user.hasRole(RoleType.PROJECT_MANAGER)) {
            return isProjectManager(user, project);
        }

        return false;
    }

    /**
     * Aufgaben löschen dürfen nur der Admin oder der Projektleiter des jeweiligen Projekts
     * (analog zu canEditProject) – normale Mitarbeitende dürfen Aufgaben nur bearbeiten/Status ändern,
     * nicht endgültig löschen.
     */
    public boolean canDeleteTask(AppUser user, Project project) {
        if (!hasSameTenant(user, project)) {
            return false;
        }

        if (user.hasRole(RoleType.ADMIN)) {
            return true;
        }

        if (user.hasRole(RoleType.PROJECT_MANAGER)) {
            return isProjectManager(user, project);
        }

        return false;
    }

    /**
     * Benutzer löschen dürfen ausschließlich Admins desselben Mandanten.
     * Der Schutz gegen Selbstlöschung erfolgt zusätzlich im UserService.
     */
    public boolean canDeleteUser(AppUser currentUser, AppUser targetUser) {
        if (currentUser == null || targetUser == null) {
            return false;
        }

        if (currentUser.getTenant() == null || targetUser.getTenant() == null) {
            return false;
        }

        if (!currentUser.getTenant().getId().equals(targetUser.getTenant().getId())) {
            return false;
        }

        return currentUser.hasRole(RoleType.ADMIN);
    }

    private boolean hasSameTenant(AppUser user, Project project) {
        if (user == null || project == null) {
            return false;
        }

        if (user.getTenant() == null || project.getTenant() == null) {
            return false;
        }

        return user.getTenant().getId().equals(project.getTenant().getId());
    }

    private boolean isProjectManager(AppUser user, Project project) {
        return project.getProjectManager() != null
            && project.getProjectManager().getId().equals(user.getId());
    }

    private boolean isProjectMember(AppUser user, Project project) {
        return project.getMembers() != null
            && project.getMembers().stream()
                .anyMatch(member -> member.getId().equals(user.getId()));
    }
}