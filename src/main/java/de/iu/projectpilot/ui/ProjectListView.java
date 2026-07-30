package de.iu.projectpilot.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.ProjectStatus;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.AccessControlService;
import de.iu.projectpilot.service.ProjectService;
import de.iu.projectpilot.service.UserService;
import jakarta.annotation.security.PermitAll;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

@Route(value = "projects", layout = MainLayout.class)
@PageTitle("Projekte – ProjectPilot")
@PermitAll
public class ProjectListView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(ProjectListView.class);

    private final ProjectService projectService;
    private final UserService userService;
    private final CurrentUserService currentUserService;
    private final AccessControlService accessControlService;

    private final Grid<Project> grid = new Grid<>(Project.class, false);

    public ProjectListView(
        ProjectService projectService,
        UserService userService,
        CurrentUserService currentUserService,
        AccessControlService accessControlService
    ) {
        this.projectService = projectService;
        this.userService = userService;
        this.currentUserService = currentUserService;
        this.accessControlService = accessControlService;

        setPadding(true);
        setSpacing(true);
        setWidthFull();
        setMaxWidth("100%");
        getStyle().set("box-sizing", "border-box");
        getStyle().set("overflow-x", "hidden");
        addClassName("pp-view");

        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        HorizontalLayout header = new HorizontalLayout();
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.getStyle().set("flex-wrap", "wrap");

        H2 title = new H2("Projekte");
        header.add(title);
        header.expand(title);

        if (safePermissionCheck(() -> accessControlService.canCreateProject(currentUser))) {
            Button addButton = new Button("Projekt anlegen", VaadinIcon.PLUS.create());
            addButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            addButton.addClickListener(e -> openCreateDialog());
            header.add(addButton);
        }

        configureGrid(currentUser);

        // Grid in einen eigenen, horizontal scrollbaren Container packen:
        // So kann die Aktionsspalte bei Bedarf per Scrollbar erreicht werden,
        // ohne dass die ganze Seite einen horizontalen Scrollbalken bekommt oder Inhalte abgeschnitten werden.
        Div gridWrapper = new Div(grid);
        gridWrapper.setWidthFull();
        gridWrapper.getStyle()
            .set("overflow-x", "auto")
            .set("min-width", "0")
            .set("max-width", "100%")
            .set("box-sizing", "border-box");

        add(header, gridWrapper);
        refreshGrid();
    }

    private void configureGrid(AppUser currentUser) {
        grid.setWidthFull();
        grid.setHeight("500px");
        grid.getStyle().set("min-width", "0");

        grid.addColumn(project -> project.getName())
            .setHeader("Projektname")
            .setSortable(true)
            .setAutoWidth(false)
            .setWidth("220px")
            .setFlexGrow(2)
            .setResizable(true);

        grid.addColumn(Project::getCustomerName)
            .setHeader("Kunde")
            .setSortable(true)
            .setAutoWidth(false)
            .setWidth("160px")
            .setFlexGrow(1)
            .setResizable(true);

        grid.addColumn(project -> project.getProjectManager() != null
                ? project.getProjectManager().getFullName()
                : "–")
            .setHeader("Projektleiter")
            .setAutoWidth(false)
            .setWidth("160px")
            .setFlexGrow(1)
            .setResizable(true);

        grid.addComponentColumn(project -> {
            Span badge = new Span(project.getStatus() == ProjectStatus.ACTIVE ? "Aktiv" : "Archiviert");

            badge.getStyle().set("background", project.getStatus() == ProjectStatus.ACTIVE ? "#c6f6d5" : "#e2e8f0");
            badge.getStyle().set("color", project.getStatus() == ProjectStatus.ACTIVE ? "#276749" : "#4a5568");
            badge.getStyle().set("border-radius", "12px");
            badge.getStyle().set("padding", "2px 10px");
            badge.getStyle().set("font-size", "0.8rem");
            badge.getStyle().set("white-space", "nowrap");

            return badge;
        })
            .setHeader("Status")
            .setAutoWidth(false)
            .setWidth("110px")
            .setFlexGrow(0);

        grid.addComponentColumn(project -> {
            int pct = projectService.calculateProgress(project);

            ProgressBar bar = new ProgressBar(0.0, 1.0, pct / 100.0);
            bar.setWidth("80px");

            Span label = new Span(pct + "%");
            label.getStyle().set("margin-left", "8px");
            label.getStyle().set("min-width", "36px");

            HorizontalLayout layout = new HorizontalLayout(bar, label);
            layout.setSpacing(false);
            layout.setPadding(false);
            layout.setAlignItems(FlexComponent.Alignment.CENTER);

            return layout;
        })
            .setHeader("Fortschritt")
            .setAutoWidth(false)
            .setWidth("150px")
            .setFlexGrow(0);

        grid.addColumn(project -> project.getDueDate() != null
                ? project.getDueDate().toString()
                : "–")
            .setHeader("Fälligkeit")
            .setAutoWidth(false)
            .setWidth("110px")
            .setFlexGrow(0);

        grid.addComponentColumn(project -> buildActionsCell(currentUser, project))
            .setHeader("Aktionen")
            .setAutoWidth(true)
            .setFlexGrow(0)
            .setResizable(true);
    }

    /**
     * Aktionsspalte: Öffnen (immer), Bearbeiten/Archivieren (nur mit Bearbeitungsrecht)
     * und Löschen (nur Admin). Buttons bleiben klein ("LUMO_SMALL"), zeigen aber weiterhin
     * Icon + Text, damit sie auch für Prüfer eindeutig verständlich sind.
     */
    private HorizontalLayout buildActionsCell(AppUser currentUser, Project project) {
        HorizontalLayout actions = new HorizontalLayout();
        actions.setSpacing(false);
        actions.setPadding(false);
        actions.setAlignItems(FlexComponent.Alignment.CENTER);
        actions.getStyle().set("gap", "6px");
        actions.getStyle().set("flex-wrap", "wrap");
        actions.addClassName("pp-actions");

        Button openBtn = new Button("Öffnen", VaadinIcon.FOLDER_OPEN.create());
        openBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        openBtn.addClickListener(e ->
            openBtn.getUI().ifPresent(ui -> ui.navigate("projects/" + project.getId()))
        );
        actions.add(openBtn);

        if (safePermissionCheck(() -> accessControlService.canEditProject(currentUser, project))) {
            Button editBtn = new Button("Bearbeiten", VaadinIcon.EDIT.create());
            editBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
            editBtn.addClickListener(e -> openEditDialog(project));
            actions.add(editBtn);

            if (project.getStatus() == ProjectStatus.ACTIVE) {
                Button archiveBtn = new Button("Archivieren", VaadinIcon.ARCHIVE.create());
                archiveBtn.addThemeVariants(
                    ButtonVariant.LUMO_SMALL,
                    ButtonVariant.LUMO_ERROR,
                    ButtonVariant.LUMO_TERTIARY
                );
                archiveBtn.addClickListener(e -> archiveProject(project));
                actions.add(archiveBtn);
            }
        }

        if (safePermissionCheck(() -> accessControlService.canDeleteProject(currentUser, project))) {
            Button deleteBtn = new Button("Löschen", VaadinIcon.TRASH.create());
            deleteBtn.addThemeVariants(
                ButtonVariant.LUMO_SMALL,
                ButtonVariant.LUMO_ERROR,
                ButtonVariant.LUMO_TERTIARY
            );
            deleteBtn.addClickListener(e -> confirmAndDeleteProject(project));
            actions.add(deleteBtn);
        }

        return actions;
    }

    /**
     * Führt eine Berechtigungsprüfung defensiv aus: Falls beim Prüfen selbst unerwartet eine
     * Exception auftritt, wird das im Server-Log festgehalten, aber der Anwender sieht keinen
     * Stacktrace – die betroffene Aktion wird im Zweifel einfach nicht angeboten.
     */
    private boolean safePermissionCheck(java.util.function.BooleanSupplier check) {
        try {
            return check.getAsBoolean();
        } catch (Exception e) {
            log.warn("Berechtigungsprüfung fehlgeschlagen, Aktion wird sicherheitshalber ausgeblendet.", e);
            return false;
        }
    }

    private void confirmAndDeleteProject(Project project) {
        ConfirmDialog confirmDialog = new ConfirmDialog();
        confirmDialog.setHeader("Projekt löschen");
        confirmDialog.setText("Soll das Projekt \"" + project.getName() + "\" wirklich endgültig gelöscht werden? " +
            "Alle zugehörigen Aufgaben werden dabei ebenfalls unwiderruflich gelöscht.");
        confirmDialog.setCancelable(true);
        confirmDialog.setConfirmText("Löschen");
        confirmDialog.setConfirmButtonTheme("error primary");
        confirmDialog.addConfirmListener(e -> deleteProject(project));
        confirmDialog.open();
    }

    private void deleteProject(Project project) {
        try {
            projectService.deleteProject(project.getId());

            Notification.show("Projekt wurde gelöscht.", 2000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);

            refreshGrid();
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 4000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void refreshGrid() {
        try {
            List<Project> projects = projectService.findVisibleProjects();
            grid.setItems(projects);
        } catch (Exception e) {
            Notification.show(
                    "Fehler beim Laden der Projekte: " + e.getMessage(),
                    3000,
                    Notification.Position.BOTTOM_START
                )
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void openCreateDialog() {
        ProjectFormDialog dialog = new ProjectFormDialog(
            null,
            projectService,
            userService,
            this::refreshGrid
        );

        dialog.open();
    }

    private void openEditDialog(Project project) {
        ProjectFormDialog dialog = new ProjectFormDialog(
            project,
            projectService,
            userService,
            this::refreshGrid
        );

        dialog.open();
    }

    private void archiveProject(Project project) {
        try {
            projectService.archiveProject(project.getId());

            Notification.show("Projekt wurde archiviert.", 2000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);

            refreshGrid();
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }
}
