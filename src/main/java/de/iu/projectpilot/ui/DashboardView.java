package de.iu.projectpilot.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.domain.ProjectStatus;
import de.iu.projectpilot.domain.TaskStatus;
import de.iu.projectpilot.repository.TaskRepository;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.ProjectService;
import jakarta.annotation.security.PermitAll;

import java.util.List;

@Route(value = "", layout = MainLayout.class)
@PageTitle("Dashboard – ProjectPilot")
@PermitAll
public class DashboardView extends VerticalLayout {

    private final ProjectService projectService;
    private final TaskRepository taskRepository;
    private final CurrentUserService currentUserService;

    public DashboardView(ProjectService projectService, TaskRepository taskRepository,
                         CurrentUserService currentUserService) {
        this.projectService = projectService;
        this.taskRepository = taskRepository;
        this.currentUserService = currentUserService;

        setPadding(true);
        setSpacing(true);
        setWidthFull();
        setMaxWidth("100%");
        getStyle().set("box-sizing", "border-box");
        getStyle().set("overflow-x", "hidden");
        addClassName("pp-view");

        AppUser currentUser = currentUserService.getCurrentUserOrThrow();

        H2 greeting = new H2("Willkommen, " + currentUser.getFirstName() + "!");
        Paragraph roleInfo = new Paragraph("Angemeldet als: " + currentUser.getEmail()
            + " · " + getRoleLabel(currentUser));
        roleInfo.getStyle().set("color", "var(--lumo-secondary-text-color)");

        add(greeting, roleInfo);

        List<Project> projects = projectService.findVisibleProjects();
        buildKpiSection(projects);
        buildProjectCards(projects);
    }

    private void buildKpiSection(List<Project> projects) {
        long activeProjects = projects.stream().filter(p -> p.getStatus() == ProjectStatus.ACTIVE).count();
        long openTasks = projects.stream()
            .flatMap(p -> taskRepository.findByProject(p).stream())
            .filter(t -> t.getStatus() == TaskStatus.OPEN || t.getStatus() == TaskStatus.IN_PROGRESS)
            .count();
        long doneTasks = projects.stream()
            .flatMap(p -> taskRepository.findByProject(p).stream())
            .filter(t -> t.getStatus() == TaskStatus.DONE)
            .count();

        HorizontalLayout kpiRow = new HorizontalLayout(
            buildKpiCard("Aktive Projekte", String.valueOf(activeProjects), "#4299e1"),
            buildKpiCard("Offene Aufgaben", String.valueOf(openTasks), "#ed8936"),
            buildKpiCard("Erledigte Aufgaben", String.valueOf(doneTasks), "#48bb78")
        );
        kpiRow.setWidthFull();
        kpiRow.getStyle().set("flex-wrap", "wrap").set("max-width", "100%").set("box-sizing", "border-box");
        add(kpiRow);
    }

    private Div buildKpiCard(String label, String value, String color) {
        Div card = new Div();
        card.getStyle().set("background", "white");
        card.getStyle().set("border", "1px solid #e2e8f0");
        card.getStyle().set("border-radius", "12px");
        card.getStyle().set("padding", "20px 24px");
        card.getStyle().set("flex", "1 1 200px");
        card.getStyle().set("min-width", "0");
        card.getStyle().set("box-sizing", "border-box");
        card.getStyle().set("box-shadow", "0 1px 3px rgba(0,0,0,0.08)");

        Span valueSpan = new Span(value);
        valueSpan.getStyle().set("font-size", "2.2rem");
        valueSpan.getStyle().set("font-weight", "bold");
        valueSpan.getStyle().set("color", color);
        valueSpan.getStyle().set("display", "block");

        Span labelSpan = new Span(label);
        labelSpan.getStyle().set("color", "var(--lumo-secondary-text-color)");
        labelSpan.getStyle().set("font-size", "0.9rem");
        labelSpan.getStyle().set("display", "block");
        labelSpan.getStyle().set("margin-top", "4px");

        card.add(valueSpan, labelSpan);
        return card;
    }

    private void buildProjectCards(List<Project> projects) {
        H3 title = new H3("Meine Projekte");
        add(title);

        if (projects.isEmpty()) {
            add(new Paragraph("Keine Projekte vorhanden."));
            return;
        }

        for (Project p : projects) {
            int progress = projectService.calculateProgress(p);
            Div card = new Div();
            card.getStyle().set("background", "white");
            card.getStyle().set("border", "1px solid #e2e8f0");
            card.getStyle().set("border-radius", "10px");
            card.getStyle().set("padding", "16px 20px");
            card.getStyle().set("margin-bottom", "12px");
            card.getStyle().set("box-shadow", "0 1px 3px rgba(0,0,0,0.06)");
            card.getStyle().set("box-sizing", "border-box");
            card.getStyle().set("max-width", "100%");
            card.setWidthFull();

            // Die gesamte Karte ist klickbar und öffnet die Projektdetailseite (Route
            // "projects/{id}") - zusätzlich zum Kartenklick gibt es den Projektnamen selbst als
            // klar erkennbaren Link (Unterstreichung + Hover-Effekt), damit für Nutzende sichtbar
            // ist, dass die Karte anklickbar ist. Nur Projekte, die ohnehin über
            // findVisibleProjects() geladen wurden (also für den aktuellen Benutzer sichtbar
            // sind), werden hier überhaupt angezeigt.
            card.getStyle().set("cursor", "pointer");
            card.getStyle().set("transition", "box-shadow 0.15s ease, border-color 0.15s ease");
            card.getElement().setAttribute("tabindex", "0");
            card.getElement().setAttribute("role", "button");
            card.getElement().setAttribute("title", "Projekt \"" + p.getName() + "\" öffnen");
            card.getElement().executeJs(
                "this.addEventListener('mouseenter', () => this.style.borderColor = 'var(--lumo-primary-color)');"
                + "this.addEventListener('mouseleave', () => this.style.borderColor = '#e2e8f0');"
            );
            card.getElement().addEventListener("click", e ->
                card.getUI().ifPresent(ui -> ui.navigate("projects/" + p.getId()))
            );
            // Enter/Leertaste sollen die Karte ebenfalls öffnen können (Tastaturbedienbarkeit).
            card.getElement().addEventListener("keydown", e ->
                card.getUI().ifPresent(ui -> ui.navigate("projects/" + p.getId()))
            ).setFilter("event.key === 'Enter' || event.key === ' '");

            Span name = new Span(p.getName());
            name.getStyle().set("font-weight", "bold");
            name.getStyle().set("font-size", "1rem");
            name.getStyle().set("overflow-wrap", "anywhere");
            name.getStyle().set("color", "var(--lumo-primary-text-color)");
            name.getStyle().set("text-decoration", "underline");

            Span customer = new Span(" · " + (p.getCustomerName() != null ? p.getCustomerName() : "–"));
            customer.getStyle().set("color", "var(--lumo-secondary-text-color)");

            Span status = new Span(p.getStatus() == ProjectStatus.ACTIVE ? "Aktiv" : "Archiviert");
            status.getStyle().set("background", p.getStatus() == ProjectStatus.ACTIVE ? "#c6f6d5" : "#e2e8f0");
            status.getStyle().set("color", p.getStatus() == ProjectStatus.ACTIVE ? "#276749" : "#4a5568");
            status.getStyle().set("border-radius", "12px");
            status.getStyle().set("padding", "2px 10px");
            status.getStyle().set("font-size", "0.78rem");
            status.getStyle().set("margin-left", "8px");

            Span fälligkeit = new Span();
            if (p.getDueDate() != null) {
                fälligkeit.setText("Fällig: " + p.getDueDate());
                fälligkeit.getStyle().set("color", "var(--lumo-secondary-text-color)");
                fälligkeit.getStyle().set("font-size", "0.85rem");
            }

            Span progressLabel = new Span("Fortschritt: " + progress + "%");
            progressLabel.getStyle().set("font-size", "0.85rem");
            progressLabel.getStyle().set("color", "var(--lumo-secondary-text-color)");
            progressLabel.getStyle().set("display", "block");
            progressLabel.getStyle().set("margin-top", "8px");

            ProgressBar bar = new ProgressBar(0.0, 1.0, progress / 100.0);
            bar.setWidthFull();

            HorizontalLayout header = new HorizontalLayout(name, customer, status, fälligkeit);
            header.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
            header.setWidthFull();
            header.getStyle().set("flex-wrap", "wrap").set("max-width", "100%").set("box-sizing", "border-box");

            card.add(header, progressLabel, bar);
            add(card);
        }
    }

    private String getRoleLabel(AppUser user) {
        if (user.hasRole(de.iu.projectpilot.domain.RoleType.ADMIN)) return "Administrator";
        if (user.hasRole(de.iu.projectpilot.domain.RoleType.PROJECT_MANAGER)) return "Projektleiter";
        return "Mitarbeiter";
    }
}
