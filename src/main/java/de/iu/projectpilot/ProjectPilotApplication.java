package de.iu.projectpilot;

import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.theme.Theme;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Anwendungseinstiegspunkt. Das {@code @Theme} bindet das globale Layout-Stylesheet
 * (frontend/themes/projectpilot/styles.css) ein, das u.a. abgeschnittene Inhalte
 * (z. B. Aktionsspalten in Tabellen, zu breite Dialoge) global verhindert.
 */
@SpringBootApplication
@Theme("projectpilot")
public class ProjectPilotApplication implements AppShellConfigurator {

    public static void main(String[] args) {
        SpringApplication.run(ProjectPilotApplication.class, args);
    }
}
