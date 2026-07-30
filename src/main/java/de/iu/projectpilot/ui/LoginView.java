package de.iu.projectpilot.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;

@Route("login")
@PageTitle("Anmeldung – ProjectPilot")
@AnonymousAllowed
public class LoginView extends VerticalLayout implements BeforeEnterObserver {

    private final LoginForm loginForm = new LoginForm();

    public LoginView() {
        setSizeFull();
        setAlignItems(Alignment.CENTER);
        setJustifyContentMode(JustifyContentMode.CENTER);

        loginForm.setAction("login");

        LoginI18n i18n = LoginI18n.createDefault();
        i18n.getForm().setTitle("ProjectPilot – Anmeldung");
        i18n.getForm().setUsername("E-Mail-Adresse");
        i18n.getForm().setPassword("Passwort");
        i18n.getForm().setSubmit("Anmelden");
        i18n.getErrorMessage().setTitle("Anmeldung fehlgeschlagen");
        i18n.getErrorMessage().setMessage("Ungültige E-Mail-Adresse oder Passwort. Bitte prüfen Sie Ihre Eingaben.");
        loginForm.setI18n(i18n);

        Div hint = new Div();
        hint.getStyle().set("background", "#f0f4f8");
        hint.getStyle().set("border", "1px solid #cbd5e0");
        hint.getStyle().set("border-radius", "8px");
        hint.getStyle().set("padding", "12px 16px");
        hint.getStyle().set("margin-top", "12px");
        hint.getStyle().set("font-size", "0.85rem");
        hint.getStyle().set("color", "#4a5568");
        hint.getStyle().set("max-width", "400px");

        hint.add(new Paragraph("Demo-Zugänge:"));
        hint.add(new Paragraph("admin@example.com / admin123 (Admin)"));
        hint.add(new Paragraph("pm@example.com / pm123 (Projektleiter)"));
        hint.add(new Paragraph("max@example.com / max123 (Mitarbeiter)"));
        hint.add(new Paragraph("anna@example.com / anna123 (Mitarbeiterin)"));

        add(loginForm, hint);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (event.getLocation().getQueryParameters().getParameters().containsKey("error")) {
            loginForm.setError(true);
        }
    }
}
