package de.iu.projectpilot.config;

import com.vaadin.flow.spring.security.VaadinWebSecurity;
import de.iu.projectpilot.ui.LoginView;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@EnableWebSecurity
public class SecurityConfig extends VaadinWebSecurity {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        super.configure(http);

        // Wichtig: Die Logout-Ziel-URL MUSS über diesen setLoginView(..., logoutSuccessUrl)-Overload
        // gesetzt werden, nicht über einen zusätzlichen, separaten http.logout().logoutSuccessUrl(...)
        // Aufruf danach. Grund (siehe AENDERUNGSPROTOKOLL_NACHARBEITEN.txt, Runde 4): VaadinWebSecurity
        // registriert beim einfachen setLoginView(http, LoginView.class) intern bereits einen eigenen
        // Logout-Erfolgs-Handler auf "/", der mit höherer Priorität ausgewertet wird als ein danach per
        // logoutSuccessUrl() gesetzter Wert - ein nachträglicher eigener Aufruf wurde dadurch faktisch
        // ignoriert und führte real zu einem Redirect auf "/" statt "/login" nach dem Abmelden. Mit
        // dieser dedizierten Overload wird "/login" direkt als korrekte, alleinige Logout-Ziel-URL
        // registriert und über einen Login-Logout-Security-Integrationstest abgesichert.
        setLoginView(http, LoginView.class, "/login");

        // Zusätzliche Logout-Absicherung (Session vollständig beenden, Authentication löschen,
        // Session-Cookie entfernen) - ergänzt die von setLoginView bereits korrekt konfigurierte
        // logoutSuccessUrl, ohne sie zu überschreiben.
        //
        // Diese Konfiguration wird von Vaadin am Ende der Filterchain-Erstellung in den
        // AuthenticationContext übernommen (AuthenticationContext.applySecurityConfiguration). Der
        // "Abmelden"-Button im MainLayout ruft daher AuthenticationContext.logout() auf und nutzt
        // exakt dieselben LogoutHandler und dieselbe Logout-Ziel-URL wie ein POST auf /logout.
        // Wichtig: Ein GET auf /logout ist bei aktivem CSRF-Schutz KEIN Logout-Endpunkt (der
        // LogoutFilter matcht nur POST) - deshalb darf die UI nicht auf "/logout" navigieren.
        http.logout(logout -> logout
            .invalidateHttpSession(true)
            .clearAuthentication(true)
            .deleteCookies("JSESSIONID"));
    }
}
