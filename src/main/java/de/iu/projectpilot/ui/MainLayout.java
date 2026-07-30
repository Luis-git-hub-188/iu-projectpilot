package de.iu.projectpilot.ui;

import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.spring.security.AuthenticationContext;
import de.iu.projectpilot.domain.RoleType;
import de.iu.projectpilot.security.CurrentUserService;
import jakarta.annotation.security.PermitAll;

@PermitAll
public class MainLayout extends AppLayout {

    private final CurrentUserService currentUserService;
    private final AuthenticationContext authenticationContext;

    public MainLayout(CurrentUserService currentUserService, AuthenticationContext authenticationContext) {
        this.currentUserService = currentUserService;
        this.authenticationContext = authenticationContext;
        createHeader();
        createDrawer();
    }

    private void createHeader() {
        DrawerToggle toggle = new DrawerToggle();

        H2 logo = new H2("ProjectPilot");
        logo.getStyle().set("font-size", "1.1rem");
        logo.getStyle().set("margin", "0");
        logo.getStyle().set("white-space", "nowrap");

        HorizontalLayout leftSection = new HorizontalLayout(toggle, logo);
        leftSection.setAlignItems(FlexComponent.Alignment.CENTER);
        leftSection.getStyle().set("min-width", "0");
        leftSection.getStyle().set("flex-shrink", "0");

        HorizontalLayout navbar = new HorizontalLayout(leftSection);
        navbar.setWidthFull();
        navbar.setAlignItems(FlexComponent.Alignment.CENTER);
        navbar.expand(leftSection);
        navbar.getStyle().set("padding", "0 1rem");
        navbar.getStyle().set("box-sizing", "border-box");
        navbar.getStyle().set("max-width", "100%");
        navbar.getStyle().set("overflow", "hidden");
        navbar.getStyle().set("flex-wrap", "wrap");

        currentUserService.getCurrentUser().ifPresent(user -> {
            Span userInfo = new Span(user.getFullName() + " · " + getRoleLabel(user));
            userInfo.getStyle().set("font-size", "0.85rem");
            userInfo.getStyle().set("color", "var(--lumo-secondary-text-color)");
            userInfo.getStyle().set("overflow", "hidden");
            userInfo.getStyle().set("text-overflow", "ellipsis");
            userInfo.getStyle().set("white-space", "nowrap");
            userInfo.getStyle().set("max-width", "220px");
            userInfo.getElement().setAttribute("title", user.getFullName() + " · " + getRoleLabel(user));

            Button logoutBtn = new Button("Abmelden", VaadinIcon.SIGN_OUT.create(), e -> logout());
            logoutBtn.addClassName("logout-btn");
            logoutBtn.addThemeVariants(com.vaadin.flow.component.button.ButtonVariant.LUMO_SMALL);

            HorizontalLayout userSection = new HorizontalLayout(userInfo, logoutBtn);
            userSection.setAlignItems(FlexComponent.Alignment.CENTER);
            userSection.setSpacing(true);
            userSection.getStyle().set("min-width", "0");
            userSection.getStyle().set("flex-shrink", "1");
            navbar.add(userSection);
        });

        addToNavbar(navbar);
    }

    private void createDrawer() {
        SideNav nav = new SideNav();

        SideNavItem dashboardItem = new SideNavItem("Dashboard", DashboardView.class, VaadinIcon.HOME.create());
        SideNavItem projectsItem = new SideNavItem("Projekte", ProjectListView.class, VaadinIcon.FOLDER_OPEN.create());
        nav.addItem(dashboardItem, projectsItem);

        currentUserService.getCurrentUser().ifPresent(user -> {
            if (user.hasRole(RoleType.ADMIN)) {
                nav.addItem(new SideNavItem("Benutzerverwaltung", UserAdminView.class, VaadinIcon.USERS.create()));
            }
        });

        addToDrawer(nav);
    }

    private String getRoleLabel(de.iu.projectpilot.domain.AppUser user) {
        if (user.hasRole(RoleType.ADMIN)) return "Admin";
        if (user.hasRole(RoleType.PROJECT_MANAGER)) return "Projektleiter";
        return "Mitarbeiter";
    }

    /**
     * Meldet den Benutzer über die Vaadin-Spring-Security-Integration ab.
     *
     * <p>Nicht durch eine Navigation auf "/logout" ersetzen: Da CSRF-Schutz aktiv ist, reagiert der
     * {@code LogoutFilter} von Spring Security ausschließlich auf POST /logout. Ein browserseitiger
     * GET-Aufruf von "/logout" durchläuft die Filterchain daher ungenutzt und landet beim
     * Vaadin-Servlet, das "logout" als Route aufzulösen versucht - Ergebnis war die Fehlermeldung
     * "Could not navigate to 'logout'" ohne tatsächliche Abmeldung.
     *
     * <p>{@link AuthenticationContext#logout()} führt stattdessen serverseitig die in
     * {@code SecurityConfig} konfigurierten LogoutHandler aus (Session invalidieren, Authentication
     * löschen, Session-Cookie entfernen) und leitet anschließend über den von
     * {@code setLoginView(http, LoginView.class, "/login")} registrierten LogoutSuccessHandler auf
     * "/login" weiter.
     */
    private void logout() {
        authenticationContext.logout();
    }
}
