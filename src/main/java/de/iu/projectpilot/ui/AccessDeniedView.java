package de.iu.projectpilot.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

@Route(value = "access-denied", layout = MainLayout.class)
@PageTitle("Zugriff verweigert – ProjectPilot")
@PermitAll
public class AccessDeniedView extends VerticalLayout {

    public AccessDeniedView() {
        setSizeFull();
        setAlignItems(Alignment.CENTER);
        setJustifyContentMode(JustifyContentMode.CENTER);

        H2 title = new H2("Zugriff verweigert");
        title.getStyle().set("color", "#c53030");

        Paragraph msg = new Paragraph(
            "Sie haben keine Berechtigung, auf diese Seite oder diese Ressource zuzugreifen. " +
            "Falls Sie der Meinung sind, dass Sie Zugriff haben sollten, wenden Sie sich an Ihren Administrator.");
        msg.getStyle().set("max-width", "480px");
        msg.getStyle().set("text-align", "center");
        msg.getStyle().set("color", "var(--lumo-secondary-text-color)");

        Button backButton = new Button("Zum Dashboard", VaadinIcon.HOME.create(),
            e -> getUI().ifPresent(ui -> ui.navigate(DashboardView.class)));
        backButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        add(title, msg, backButton);
    }
}
