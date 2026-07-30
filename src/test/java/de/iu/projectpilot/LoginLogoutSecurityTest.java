package de.iu.projectpilot;

import com.vaadin.flow.spring.security.AuthenticationContext;
import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Role;
import de.iu.projectpilot.domain.RoleType;
import de.iu.projectpilot.domain.Tenant;
import de.iu.projectpilot.repository.AppUserRepository;
import de.iu.projectpilot.repository.RoleRepository;
import de.iu.projectpilot.repository.TenantRepository;
import de.iu.projectpilot.ui.MainLayout;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.lang.reflect.Constructor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Deckt die fachliche Anforderung "Als Benutzer:in möchte ich mich am System anmelden und abmelden
 * können" End-to-End über die ECHTE Spring-Security-Filterchain ab (kein Mock der Security-Schicht) –
 * über {@code MockMvc} werden reale HTTP-Requests gegen die in {@code SecurityConfig} konfigurierte
 * Kette geschickt:
 *
 * <ul>
 *   <li>Nicht angemeldete Benutzer:innen werden bei geschützten Seiten zur Login-Seite umgeleitet.</li>
 *   <li>Login mit gültigen Zugangsdaten funktioniert und erzeugt eine authentifizierte Session.</li>
 *   <li>Login mit ungültigen Zugangsdaten schlägt fehl (Redirect mit Fehlerparameter).</li>
 *   <li>Nach dem Logout ist die Session ungültig und geschützte Seiten sind wieder nur nach erneutem
 *       Login erreichbar.</li>
 *   <li>Ein GET auf "/logout" meldet nicht ab - daher muss die UI den Logout über den
 *       {@code AuthenticationContext} auslösen statt auf "/logout" zu navigieren.</li>
 * </ul>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:loginlogouttestdb;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class LoginLogoutSecurityTest {

    private static final String RAW_PASSWORD = "geheim123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationContext applicationContext;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private String userEmail;

    @BeforeEach
    void setUp() {
        Tenant tenant = tenantRepository.save(new Tenant("Login-Test-Mandant " + System.nanoTime()));
        Role employeeRole = roleRepository.findByType(RoleType.EMPLOYEE)
            .orElseGet(() -> roleRepository.save(new Role(RoleType.EMPLOYEE)));

        userEmail = "login-test-" + System.nanoTime() + "@test.local";

        AppUser user = new AppUser();
        user.setTenant(tenant);
        user.setEmail(userEmail);
        user.setFirstName("Login");
        user.setLastName("Test");
        user.setPasswordHash(passwordEncoder.encode(RAW_PASSWORD));
        user.setEnabled(true);
        user.setRoles(java.util.Set.of(employeeRole));
        userRepository.save(user);
    }

    @Test
    void nicht_angemeldeter_zugriff_auf_dashboard_wird_zur_login_seite_umgeleitet() throws Exception {
        mockMvc.perform(get("/"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void nicht_angemeldeter_zugriff_auf_projektliste_wird_zur_login_seite_umgeleitet() throws Exception {
        mockMvc.perform(get("/projects"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void login_mit_gueltigen_zugangsdaten_ist_erfolgreich_und_erzeugt_authentifizierte_session() throws Exception {
        MvcResult result = performLogin(userEmail, RAW_PASSWORD)
            .andExpect(status().is3xxRedirection())
            .andReturn();

        String redirectUrl = result.getResponse().getRedirectedUrl();
        assertThat(redirectUrl).doesNotContain("/login?error");

        // Der Beweis für einen erfolgreichen Login ist eine Session mit authentifiziertem
        // SecurityContext für genau den angemeldeten Benutzer (dasselbe, was CurrentUserService
        // über den SecurityContextHolder ausliest) - ein direkter Aufruf einer Vaadin-Route ist im
        // MockMvc-Testkontext nicht sinnvoll möglich, da Vaadin einen eigenen Servlet-Mechanismus
        // verwendet, der hier nicht als vollständige Anwendung hochgefahren wird.
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(isAuthenticatedAs(session, userEmail)).isTrue();
    }

    @Test
    void login_mit_ungueltigem_passwort_schlaegt_mit_verstaendlichem_redirect_fehl() throws Exception {
        MvcResult result = performLogin(userEmail, "falsches-passwort")
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?error"))
            .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(isAuthenticatedAs(session, userEmail)).isFalse();
    }

    @Test
    void login_mit_unbekannter_email_schlaegt_fehl() throws Exception {
        performLogin("unbekannt@test.local", RAW_PASSWORD)
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void logout_beendet_session_und_geschuetzte_seiten_sind_danach_nicht_mehr_erreichbar() throws Exception {
        MvcResult loginResult = performLogin(userEmail, RAW_PASSWORD)
            .andExpect(status().is3xxRedirection())
            .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(isAuthenticatedAs(session, userEmail)).isTrue();

        MvcResult logoutResult = mockMvc.perform(post("/logout").session(session).with(csrf()))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/login"))
            .andReturn();

        MockHttpSession sessionAfterLogout = (MockHttpSession) logoutResult.getRequest().getSession(false);
        assertThat(sessionAfterLogout == null || sessionAfterLogout.isInvalid()).isTrue();

        // Nach dem Logout führt ein erneuter Zugriff auf eine geschützte Seite (mit der jetzt
        // ungültigen/invalidierten Session) wieder zur Login-Seite - genau wie bei einem nicht
        // angemeldeten Benutzer. Ohne erneute Anmeldung ist die Seite nicht mehr erreichbar.
        mockMvc.perform(get("/").session(session))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrlPattern("**/login"));
    }

    /**
     * Dokumentiert die Ursache des behobenen Logout-Fehlers: Bei aktivem CSRF-Schutz ist ein GET auf
     * "/logout" kein Logout-Endpunkt (der LogoutFilter von Spring Security matcht ausschließlich
     * POST). Die Session bleibt daher angemeldet und der Request landet beim Vaadin-Servlet, das
     * "logout" als Route zu auflösen versucht ("Could not navigate to 'logout'").
     *
     * <p>Deshalb darf die UI NICHT auf "/logout" navigieren, sondern muss
     * {@code AuthenticationContext.logout()} verwenden (siehe {@code MainLayout#logout()}).
     */
    @Test
    void get_auf_logout_meldet_nicht_ab_daher_darf_die_ui_nicht_auf_logout_navigieren() throws Exception {
        MvcResult loginResult = performLogin(userEmail, RAW_PASSWORD)
            .andExpect(status().is3xxRedirection())
            .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(isAuthenticatedAs(session, userEmail)).isTrue();

        // Der GET-Request wird von der Security-Filterchain nicht als Logout erkannt und deshalb an
        // das Vaadin-Servlet weitergegeben, das "logout" als Route auflösen will. Im MockMvc-Kontext
        // existiert dieses Servlet nicht, wodurch hier eine Exception entsteht - genau derselbe
        // Durchlauf, der in der laufenden Anwendung zur Meldung "Could not navigate to 'logout'"
        // führte. Entscheidend für diesen Test ist, dass die Session dabei angemeldet bleibt.
        catchThrowable(() -> mockMvc.perform(get("/logout").session(session)));

        assertThat(session.isInvalid()).isFalse();
        assertThat(isAuthenticatedAs(session, userEmail))
            .as("GET /logout beendet die Session nicht - ein UI-Redirect auf /logout wäre wirkungslos")
            .isTrue();
    }

    /**
     * Sichert ab, dass der vom "Abmelden"-Button benötigte {@code AuthenticationContext} tatsächlich
     * als Bean bereitsteht und alle Konstruktor-Abhängigkeiten von {@code MainLayout} aus dem
     * Spring-Kontext auflösbar sind. Ohne diese Bean würde der Logout-Button zur Laufzeit beim
     * Aufbau des Layouts fehlschlagen.
     */
    @Test
    void mainlayout_kann_alle_konstruktor_abhaengigkeiten_inklusive_authentication_context_beziehen() {
        assertThat(applicationContext.getBeanNamesForType(AuthenticationContext.class))
            .as("AuthenticationContext-Bean für den Abmelden-Button")
            .isNotEmpty();

        Constructor<?>[] constructors = MainLayout.class.getConstructors();
        assertThat(constructors).hasSize(1);

        for (Class<?> parameterType : constructors[0].getParameterTypes()) {
            assertThat(applicationContext.getBeanNamesForType(parameterType))
                .as("Bean für MainLayout-Konstruktorparameter %s", parameterType.getSimpleName())
                .isNotEmpty();
        }
    }

    private org.springframework.test.web.servlet.ResultActions performLogin(String username, String password) throws Exception {
        return mockMvc.perform(post("/login")
            .param("username", username)
            .param("password", password)
            .with(csrf()));
    }

    private boolean isAuthenticatedAs(MockHttpSession session, String expectedEmail) {
        if (session == null) {
            return false;
        }
        Object attr = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (!(attr instanceof SecurityContext securityContext)) {
            return false;
        }
        return securityContext.getAuthentication() != null
            && securityContext.getAuthentication().isAuthenticated()
            && expectedEmail.equals(securityContext.getAuthentication().getName());
    }
}
