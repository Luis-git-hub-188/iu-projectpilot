package de.iu.projectpilot.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.*;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.*;
import de.iu.projectpilot.domain.*;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.AccessControlService;
import de.iu.projectpilot.service.ProjectService;
import de.iu.projectpilot.service.TaskService;
import jakarta.annotation.security.PermitAll;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Route(value = "projects/:projectId", layout = MainLayout.class)
@PageTitle("Projektdetail – ProjectPilot")
@PermitAll
public class ProjectDetailView extends VerticalLayout implements BeforeEnterObserver {

    private static final Logger log = LoggerFactory.getLogger(ProjectDetailView.class);

    private final ProjectService projectService;
    private final TaskService taskService;
    private final CurrentUserService currentUserService;
    private final AccessControlService accessControlService;

    private Long projectId;
    private Project project;

    private final VerticalLayout contentArea = new VerticalLayout();

    public ProjectDetailView(ProjectService projectService, TaskService taskService,
                             CurrentUserService currentUserService,
                             AccessControlService accessControlService) {
        this.projectService = projectService;
        this.taskService = taskService;
        this.currentUserService = currentUserService;
        this.accessControlService = accessControlService;
        setPadding(true);
        setSpacing(true);
        setWidthFull();
        setMaxWidth("100%");
        getStyle().set("box-sizing", "border-box").set("overflow-x", "hidden");
        addClassName("pp-view");
        add(contentArea);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String idParam = event.getRouteParameters().get("projectId").orElse(null);
        if (idParam == null) {
            event.rerouteTo(ProjectListView.class);
            return;
        }
        try {
            projectId = Long.parseLong(idParam);
        } catch (NumberFormatException ex) {
            event.rerouteTo(ProjectListView.class);
            return;
        }
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();
        project = projectService.findById(projectId).orElse(null);
        if (project == null) {
            event.rerouteTo(AccessDeniedView.class);
            return;
        }
        buildContent(currentUser);
    }

    private void buildContent(AppUser currentUser) {
        contentArea.removeAll();
        contentArea.setPadding(false);
        contentArea.setSpacing(true);

        Button backBtn = new Button("← Zurück zur Projektliste", e ->
            backBtn_click());
        backBtn.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Div header = new Div();
        header.getStyle().set("background", "white");
        header.getStyle().set("border", "1px solid #e2e8f0");
        header.getStyle().set("border-radius", "10px");
        header.getStyle().set("padding", "20px");
        header.getStyle().set("box-sizing", "border-box");
        header.getStyle().set("max-width", "100%");
        header.setWidthFull();

        H2 projectName = new H2(project.getName());
        projectName.getStyle().set("margin", "0 0 8px 0");
        projectName.getStyle().set("overflow-wrap", "anywhere");

        Span customer = new Span("Kunde: " + (project.getCustomerName() != null ? project.getCustomerName() : "–"));
        customer.getStyle().set("color", "var(--lumo-secondary-text-color)");

        Span statusBadge = new Span(project.getStatus() == ProjectStatus.ACTIVE ? "Aktiv" : "Archiviert");
        statusBadge.getStyle().set("background", project.getStatus() == ProjectStatus.ACTIVE ? "#c6f6d5" : "#e2e8f0");
        statusBadge.getStyle().set("color", project.getStatus() == ProjectStatus.ACTIVE ? "#276749" : "#4a5568");
        statusBadge.getStyle().set("border-radius", "12px");
        statusBadge.getStyle().set("padding", "2px 10px");
        statusBadge.getStyle().set("margin-left", "12px");

        Span pm = new Span("Projektleiter: " + (project.getProjectManager() != null
            ? project.getProjectManager().getFullName() : "–"));
        pm.getStyle().set("display", "block");
        pm.getStyle().set("margin-top", "4px");

        Span dueDate = new Span();
        if (project.getDueDate() != null) {
            dueDate.setText("Fällig: " + project.getDueDate());
            dueDate.getStyle().set("display", "block");
            dueDate.getStyle().set("margin-top", "4px");
            dueDate.getStyle().set("color", "var(--lumo-secondary-text-color)");
        }

        if (project.getDescription() != null && !project.getDescription().isBlank()) {
            Paragraph desc = new Paragraph(project.getDescription());
            desc.getStyle().set("margin-top", "8px");
            desc.getStyle().set("color", "var(--lumo-secondary-text-color)");
            header.add(projectName, new HorizontalLayout(customer, statusBadge), pm, dueDate, desc);
        } else {
            header.add(projectName, new HorizontalLayout(customer, statusBadge), pm, dueDate);
        }

        int progress = projectService.calculateProgress(project);
        Span progressLabel = new Span("Fortschritt: " + progress + "%");
        progressLabel.getStyle().set("font-weight", "bold");
        ProgressBar progressBar = new ProgressBar(0.0, 1.0, progress / 100.0);
        progressBar.setWidth("100%");
        progressBar.getStyle().set("max-width", "300px");

        VerticalLayout progressBox = new VerticalLayout(progressLabel, progressBar);
        progressBox.getStyle().set("min-width", "220px").set("flex", "1 1 220px");
        progressBox.setPadding(false);

        Div membersDiv = new Div();
        membersDiv.getStyle().set("background", "white");
        membersDiv.getStyle().set("border", "1px solid #e2e8f0");
        membersDiv.getStyle().set("border-radius", "10px");
        membersDiv.getStyle().set("padding", "16px");
        membersDiv.getStyle().set("box-sizing", "border-box");
        membersDiv.getStyle().set("flex", "1 1 260px");
        membersDiv.getStyle().set("min-width", "0");
        membersDiv.getStyle().set("max-width", "100%");
        H3 membersTitle = new H3("Projektmitglieder");
        membersTitle.getStyle().set("margin", "0 0 8px 0");
        membersDiv.add(membersTitle);
        if (project.getMembers().isEmpty()) {
            membersDiv.add(new Paragraph("Keine Mitglieder zugeordnet."));
        } else {
            for (AppUser m : project.getMembers()) {
                Paragraph memberLine = new Paragraph("• " + m.getFullName() + " (" + m.getEmail() + ")");
                memberLine.getStyle().set("margin", "2px 0");
                memberLine.getStyle().set("overflow-wrap", "anywhere");
                membersDiv.add(memberLine);
            }
        }

        HorizontalLayout middleRow = new HorizontalLayout(progressBox, membersDiv);
        middleRow.setWidthFull();
        middleRow.getStyle().set("flex-wrap", "wrap").set("max-width", "100%").set("box-sizing", "border-box");
        middleRow.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.START);

        contentArea.add(backBtn, header, middleRow);

        buildTaskSection(currentUser);
    }

    private void backBtn_click() {
        getUI().ifPresent(ui -> ui.navigate(ProjectListView.class));
    }

    /**
     * Führt eine Berechtigungsprüfung defensiv aus: Falls beim Prüfen selbst unerwartet eine
     * Exception auftritt (z. B. durch inkonsistente Daten), wird das im Server-Log festgehalten,
     * aber der Anwender sieht keinen Stacktrace – die Aktion wird im Zweifel einfach nicht
     * angeboten (fail-safe: lieber einen Button zu wenig anzeigen als einen technischen Fehler).
     */
    private boolean safePermissionCheck(java.util.function.BooleanSupplier check) {
        try {
            return check.getAsBoolean();
        } catch (Exception e) {
            log.warn("Berechtigungsprüfung fehlgeschlagen, Aktion wird sicherheitshalber ausgeblendet.", e);
            return false;
        }
    }

    private void buildTaskSection(AppUser currentUser) {
        H3 taskTitle = new H3("Aufgaben");

        HorizontalLayout taskHeader = new HorizontalLayout(taskTitle);
        taskHeader.setWidthFull();
        taskHeader.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
        taskHeader.getStyle().set("flex-wrap", "wrap").set("max-width", "100%").set("box-sizing", "border-box");
        taskHeader.expand(taskTitle);

        boolean canCreate = project.getStatus() == ProjectStatus.ACTIVE
            && safePermissionCheck(() -> accessControlService.canCreateTask(currentUser, project));

        if (canCreate) {
            Button addTask = new Button("Aufgabe erstellen", VaadinIcon.PLUS.create());
            addTask.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            addTask.addClickListener(e -> openCreateTaskDialog());
            taskHeader.add(addTask);
        }

        Grid<Task> taskGrid = new Grid<>(Task.class, false);
        taskGrid.addComponentColumn(this::buildTitleCell)
            .setHeader("Titel")
            .setAutoWidth(true)
            .setFlexGrow(2)
            .setResizable(true);
        taskGrid.addComponentColumn(task -> statusBadge(task.getStatus()))
            .setHeader("Status")
            .setAutoWidth(true)
            .setFlexGrow(0);
        taskGrid.addColumn(t -> t.getAssignee() != null ? t.getAssignee().getFullName() : "–")
            .setHeader("Verantwortlich")
            .setAutoWidth(true)
            .setFlexGrow(1);
        taskGrid.addColumn(t -> t.getDueDate() != null ? t.getDueDate().toString() : "–")
            .setHeader("Fälligkeit")
            .setAutoWidth(true)
            .setFlexGrow(0);

        // Grobe Prüfung nur dafür, ob die Aktionsspalte ÜBERHAUPT angezeigt wird (Admin, eigener
        // Projektleiter oder irgendein Projektmitglied). Ob eine EINZELNE Zeile tatsächlich
        // bearbeitet werden darf, wird weiter unten pro Aufgabe separat geprüft - Mitarbeitende
        // dürfen nämlich nur ihre eigenen, ihnen zugewiesenen Aufgaben bearbeiten, nicht beliebige
        // Aufgaben anderer Projektmitglieder.
        boolean showActionsColumn = project.getStatus() == ProjectStatus.ACTIVE
            && safePermissionCheck(() -> accessControlService.canEditTask(currentUser, project));

        if (showActionsColumn) {
            taskGrid.addComponentColumn(task -> {
                HorizontalLayout actions = new HorizontalLayout();
                actions.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
                actions.getStyle().set("gap", "8px").set("flex-wrap", "wrap");

                boolean canEditThisTask =
                    safePermissionCheck(() -> accessControlService.canEditTask(currentUser, project, task));

                if (canEditThisTask) {
                    Select<TaskStatus> statusSelect = new Select<>();
                    statusSelect.setItems(TaskStatus.values());
                    statusSelect.setValue(task.getStatus());
                    statusSelect.setWidth("150px");
                    statusSelect.addValueChangeListener(e -> {
                        if (e.isFromClient()) {
                            changeTaskStatus(task, e.getValue());
                            buildContent(currentUser);
                        }
                    });

                    Button editBtn = new Button("Bearbeiten", VaadinIcon.EDIT.create());
                    editBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
                    editBtn.addClickListener(e -> openEditTaskDialog(task, currentUser));

                    actions.add(statusSelect, editBtn);
                }

                if (safePermissionCheck(() -> accessControlService.canDeleteTask(currentUser, project))) {
                    Button deleteBtn = new Button("Löschen", VaadinIcon.TRASH.create());
                    deleteBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
                    deleteBtn.addClickListener(e -> deleteTask(task, currentUser));
                    actions.add(deleteBtn);
                }

                if (actions.getComponentCount() == 0) {
                    Span noAction = new Span("–");
                    noAction.getStyle().set("color", "var(--lumo-secondary-text-color)");
                    actions.add(noAction);
                }

                return actions;
            })
                .setHeader("Aktionen")
                .setAutoWidth(true)
                .setFlexGrow(0);
        }

        taskGrid.setWidthFull();
        taskGrid.getStyle().set("min-width", "0");

        Div taskGridWrapper = new Div(taskGrid);
        taskGridWrapper.setWidthFull();
        taskGridWrapper.getStyle()
            .set("overflow-x", "auto")
            .set("min-width", "0")
            .set("max-width", "100%")
            .set("box-sizing", "border-box");

        try {
            List<Task> tasks = taskService.findTasksForProject(projectId);
            taskGrid.setItems(tasks);
        } catch (Exception e) {
            Notification.show("Fehler beim Laden der Aufgaben.", 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }

        contentArea.add(taskHeader, taskGridWrapper);
    }

    /**
     * Zeigt den Aufgabentitel an. Falls eine Beschreibung vorhanden ist, wird zusätzlich ein
     * kleines Info-Symbol angezeigt, das per Maus-Hover (natives Browser-Tooltip über das
     * "title"-Attribut) die vollständige Beschreibung anzeigt. So bleibt die Tabelle auch bei
     * langen Beschreibungen übersichtlich (Aufgabe 4), ohne dass die Beschreibung fehlt.
     */
    private HorizontalLayout buildTitleCell(Task task) {
        Span titleSpan = new Span(task.getTitle());
        titleSpan.getStyle().set("overflow", "hidden");
        titleSpan.getStyle().set("text-overflow", "ellipsis");
        titleSpan.getStyle().set("white-space", "nowrap");

        HorizontalLayout cell = new HorizontalLayout(titleSpan);
        cell.setSpacing(false);
        cell.getStyle().set("gap", "6px").set("min-width", "0").set("max-width", "100%");
        cell.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);

        String description = task.getDescription();
        if (description != null && !description.isBlank()) {
            com.vaadin.flow.component.icon.Icon infoIcon = VaadinIcon.INFO_CIRCLE_O.create();
            infoIcon.setSize("16px");
            infoIcon.getStyle().set("color", "var(--lumo-primary-color)");
            infoIcon.getStyle().set("cursor", "help");
            infoIcon.getStyle().set("flex-shrink", "0");
            infoIcon.getElement().setAttribute("title", "Beschreibung: " + description);
            cell.add(infoIcon);
        }

        return cell;
    }

    private Span statusBadge(TaskStatus status) {
        Span badge = new Span();
        switch (status) {
            case OPEN -> {
                badge.setText("Offen");
                badge.getStyle().set("background", "#e2e8f0");
                badge.getStyle().set("color", "#4a5568");
            }
            case IN_PROGRESS -> {
                badge.setText("In Bearbeitung");
                badge.getStyle().set("background", "#fef3c7");
                badge.getStyle().set("color", "#92400e");
            }
            case DONE -> {
                badge.setText("Erledigt");
                badge.getStyle().set("background", "#c6f6d5");
                badge.getStyle().set("color", "#276749");
            }
        }
        badge.getStyle().set("border-radius", "12px");
        badge.getStyle().set("padding", "2px 10px");
        badge.getStyle().set("font-size", "0.8rem");
        return badge;
    }

    private void changeTaskStatus(Task task, TaskStatus newStatus) {
        try {
            taskService.changeStatus(task.getId(), newStatus);
            Notification.show("Status geändert.", 2000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void openCreateTaskDialog() {
        AppUser currentUser = currentUserService.getCurrentUserOrThrow();
        try {
            TaskFormDialog dialog = new TaskFormDialog(null, projectId, taskService, () -> {
                project = projectService.findById(projectId).orElse(project);
                buildContent(currentUser);
            });
            dialog.open();
        } catch (Exception e) {
            log.warn("Aufgabe-erstellen-Dialog konnte nicht geöffnet werden.", e);
            Notification.show(
                "Die Aufgabe konnte nicht erstellt werden. Bitte lade die Seite neu und versuche es erneut.",
                4000, Notification.Position.BOTTOM_START
            ).addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void openEditTaskDialog(Task task, AppUser currentUser) {
        try {
            TaskFormDialog dialog = new TaskFormDialog(task, projectId, taskService, () -> {
                project = projectService.findById(projectId).orElse(project);
                buildContent(currentUser);
            });
            dialog.open();
        } catch (Exception e) {
            log.warn("Aufgabe-bearbeiten-Dialog konnte nicht geöffnet werden.", e);
            Notification.show(
                "Die Aufgabe konnte nicht bearbeitet werden. Bitte lade die Seite neu und versuche es erneut.",
                4000, Notification.Position.BOTTOM_START
            ).addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void deleteTask(Task task, AppUser currentUser) {
        com.vaadin.flow.component.confirmdialog.ConfirmDialog confirmDialog =
            new com.vaadin.flow.component.confirmdialog.ConfirmDialog();
        confirmDialog.setHeader("Aufgabe löschen");
        confirmDialog.setText("Soll die Aufgabe \"" + task.getTitle() + "\" wirklich endgültig gelöscht werden?");
        confirmDialog.setCancelable(true);
        confirmDialog.setConfirmText("Löschen");
        confirmDialog.setConfirmButtonTheme("error primary");
        confirmDialog.addConfirmListener(e -> {
            try {
                taskService.deleteTask(task.getId());
                Notification.show("Aufgabe wurde gelöscht.", 2000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
                project = projectService.findById(projectId).orElse(project);
                buildContent(currentUser);
            } catch (Exception ex) {
                Notification.show("Fehler: " + ex.getMessage(), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        });
        confirmDialog.open();
    }
}
