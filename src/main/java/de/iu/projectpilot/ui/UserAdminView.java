package de.iu.projectpilot.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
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
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Role;
import de.iu.projectpilot.domain.RoleType;
import de.iu.projectpilot.security.CurrentUserService;
import de.iu.projectpilot.service.UserService;
import jakarta.annotation.security.RolesAllowed;

import java.util.Set;
import java.util.stream.Collectors;

@Route(value = "admin/users", layout = MainLayout.class)
@PageTitle("Benutzerverwaltung – ProjectPilot")
@RolesAllowed("ADMIN")
public class UserAdminView extends VerticalLayout {

    private final UserService userService;
    private final CurrentUserService currentUserService;
    private final Grid<AppUser> grid = new Grid<>(AppUser.class, false);

    public UserAdminView(UserService userService, CurrentUserService currentUserService) {
        this.userService = userService;
        this.currentUserService = currentUserService;

        setPadding(true);
        setSpacing(true);
        setWidthFull();
        setMaxWidth("100%");
        getStyle().set("box-sizing", "border-box");
        getStyle().set("overflow-x", "hidden");
        addClassName("pp-view");

        HorizontalLayout header = new HorizontalLayout();
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.getStyle().set("flex-wrap", "wrap");

        H2 title = new H2("Benutzerverwaltung");
        Button addBtn = new Button("Benutzer anlegen", VaadinIcon.PLUS.create());
        addBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        addBtn.addClickListener(e -> openCreateDialog());

        header.add(title);
        header.expand(title);
        header.add(addBtn);

        configureGrid();

        // Grid in scrollbaren Container packen, damit die Aktionsspalte bei Bedarf
        // per horizontalem Scrollen erreichbar ist, ohne die ganze Seite zu verbreitern.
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

    private void configureGrid() {
        grid.addColumn(AppUser::getFullName)
            .setHeader("Name")
            .setSortable(true)
            .setAutoWidth(false)
            .setWidth("160px")
            .setFlexGrow(1);
        grid.addColumn(AppUser::getEmail)
            .setHeader("E-Mail")
            .setSortable(true)
            .setAutoWidth(false)
            .setWidth("220px")
            .setFlexGrow(2);
        grid.addComponentColumn(user -> {
            String roleStr = user.getRoles().stream()
                .map(r -> r.getType().name())
                .collect(Collectors.joining(", "));
            Span roleSpan = new Span(roleStr);
            roleSpan.getStyle().set("white-space", "nowrap");
            return roleSpan;
        })
            .setHeader("Rollen")
            .setAutoWidth(false)
            .setWidth("180px")
            .setFlexGrow(1);
        grid.addComponentColumn(user -> {
            Span badge = new Span(user.isEnabled() ? "Aktiv" : "Deaktiviert");
            badge.getStyle().set("background", user.isEnabled() ? "#c6f6d5" : "#fed7d7");
            badge.getStyle().set("color", user.isEnabled() ? "#276749" : "#9b2c2c");
            badge.getStyle().set("border-radius", "12px");
            badge.getStyle().set("padding", "2px 10px");
            badge.getStyle().set("font-size", "0.8rem");
            badge.getStyle().set("white-space", "nowrap");
            return badge;
        })
            .setHeader("Status")
            .setAutoWidth(false)
            .setWidth("115px")
            .setFlexGrow(0);
        grid.addComponentColumn(this::buildActionsCell)
            .setHeader("Aktionen")
            .setAutoWidth(true)
            .setFlexGrow(0)
            .setResizable(true);

        grid.setWidthFull();
        grid.setHeight("500px");
        grid.getStyle().set("min-width", "0");
    }

    /**
     * Bearbeiten und (De-)Aktivieren stehen jedem Admin zur Verfügung.
     * Löschen wird nur angeboten, wenn der Zielbenutzer nicht der aktuell angemeldete
     * Benutzer selbst ist (Selbstlöschung ist serverseitig ohnehin verboten, hier aber
     * schon in der UI ausgeblendet, um unnötige Fehlermeldungen zu vermeiden).
     */
    private HorizontalLayout buildActionsCell(AppUser user) {
        HorizontalLayout actions = new HorizontalLayout();
        actions.setAlignItems(FlexComponent.Alignment.CENTER);
        actions.getStyle().set("gap", "6px");
        actions.getStyle().set("flex-wrap", "wrap");
        actions.addClassName("pp-actions");

        Button editBtn = new Button("Bearbeiten", VaadinIcon.EDIT.create());
        editBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_TERTIARY);
        editBtn.addClickListener(e -> openEditDialog(user));
        actions.add(editBtn);

        boolean isSelf = currentUserService.getCurrentUser()
            .map(current -> current.getId().equals(user.getId()))
            .orElse(false);

        if (!isSelf) {
            Button toggleBtn = new Button(user.isEnabled() ? "Deaktivieren" : "Aktivieren");
            toggleBtn.addThemeVariants(ButtonVariant.LUMO_SMALL,
                user.isEnabled() ? ButtonVariant.LUMO_ERROR : ButtonVariant.LUMO_SUCCESS,
                ButtonVariant.LUMO_TERTIARY);
            toggleBtn.addClickListener(e -> toggleUser(user));
            actions.add(toggleBtn);

            Button deleteBtn = new Button("Löschen", VaadinIcon.TRASH.create());
            deleteBtn.addThemeVariants(ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
            deleteBtn.addClickListener(e -> confirmAndDeleteUser(user));
            actions.add(deleteBtn);
        }

        return actions;
    }

    private void confirmAndDeleteUser(AppUser user) {
        ConfirmDialog confirmDialog = new ConfirmDialog();
        confirmDialog.setHeader("Benutzer löschen");
        confirmDialog.setText("Soll der Benutzer \"" + user.getFullName() + "\" wirklich endgültig gelöscht werden? " +
            "Das ist nur möglich, wenn er nicht mehr als Projektleiter, Projektmitglied oder in Aufgaben " +
            "referenziert ist.");
        confirmDialog.setCancelable(true);
        confirmDialog.setConfirmText("Löschen");
        confirmDialog.setConfirmButtonTheme("error primary");
        confirmDialog.addConfirmListener(e -> deleteUser(user));
        confirmDialog.open();
    }

    private void deleteUser(AppUser user) {
        try {
            userService.deleteUser(user.getId());
            Notification.show("Benutzer wurde gelöscht.", 2000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
            refreshGrid();
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 4000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void refreshGrid() {
        try {
            grid.setItems(userService.findAllUsersInTenant());
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void toggleUser(AppUser user) {
        try {
            userService.setUserEnabled(user.getId(), !user.isEnabled());
            Notification.show(user.isEnabled() ? "Benutzer deaktiviert." : "Benutzer aktiviert.",
                2000, Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.LUMO_SUCCESS);
            refreshGrid();
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private void openCreateDialog() {
        Dialog dialog = buildUserDialog(null);
        dialog.open();
    }

    private void openEditDialog(AppUser user) {
        Dialog dialog = buildUserDialog(user);
        dialog.open();
    }

    private Dialog buildUserDialog(AppUser existingUser) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(existingUser == null ? "Neuen Benutzer anlegen" : "Benutzer bearbeiten");
        dialog.setWidth("480px");
        dialog.setMaxWidth("95vw");
        dialog.setMaxHeight("90vh");

        TextField firstNameField = new TextField("Vorname");
        TextField lastNameField = new TextField("Nachname");
        EmailField emailField = new EmailField("E-Mail");
        PasswordField passwordField = new PasswordField("Passwort");
        Checkbox enabledCheckbox = new Checkbox("Aktiv");
        CheckboxGroup<RoleType> rolesGroup = new CheckboxGroup<>("Rollen");
        rolesGroup.setItems(RoleType.values());
        rolesGroup.setItemLabelGenerator(rt -> switch (rt) {
            case ADMIN -> "Administrator";
            case PROJECT_MANAGER -> "Projektleiter";
            case EMPLOYEE -> "Mitarbeiter";
        });

        if (existingUser != null) {
            firstNameField.setValue(existingUser.getFirstName());
            lastNameField.setValue(existingUser.getLastName());
            emailField.setValue(existingUser.getEmail());
            emailField.setReadOnly(true);
            enabledCheckbox.setValue(existingUser.isEnabled());
            Set<RoleType> existingRoles = existingUser.getRoles().stream()
                .map(Role::getType).collect(Collectors.toSet());
            rolesGroup.setValue(existingRoles);
            passwordField.setHelperText("Leer lassen um Passwort unverändert zu lassen.");
        } else {
            enabledCheckbox.setValue(true);
            rolesGroup.setValue(Set.of(RoleType.EMPLOYEE));
            passwordField.setRequired(true);
        }

        FormLayout form = new FormLayout(firstNameField, lastNameField, emailField, passwordField,
            rolesGroup, enabledCheckbox);
        form.setColspan(emailField, 2);
        form.setColspan(rolesGroup, 2);
        form.setResponsiveSteps(
            new FormLayout.ResponsiveStep("0", 1),
            new FormLayout.ResponsiveStep("380px", 2)
        );

        Button saveBtn = new Button("Speichern", e -> {
            if (firstNameField.getValue().isBlank() || lastNameField.getValue().isBlank()) {
                Notification.show("Vor- und Nachname sind Pflichtfelder.", 3000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.LUMO_ERROR);
                return;
            }
            try {
                Set<RoleType> selectedRoles = rolesGroup.getValue().isEmpty()
                    ? Set.of(RoleType.EMPLOYEE) : rolesGroup.getValue();
                if (existingUser == null) {
                    if (emailField.getValue().isBlank() || passwordField.getValue().isBlank()) {
                        Notification.show("E-Mail und Passwort sind Pflichtfelder.", 3000,
                            Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.LUMO_ERROR);
                        return;
                    }
                    userService.createUser(emailField.getValue().trim(),
                        firstNameField.getValue().trim(), lastNameField.getValue().trim(),
                        passwordField.getValue(), selectedRoles, enabledCheckbox.getValue());
                } else {
                    userService.updateUser(existingUser.getId(),
                        firstNameField.getValue().trim(), lastNameField.getValue().trim(),
                        passwordField.getValue().isBlank() ? null : passwordField.getValue(),
                        selectedRoles, enabledCheckbox.getValue());
                }
                Notification.show("Benutzer gespeichert.", 2000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
                dialog.close();
                refreshGrid();
            } catch (Exception ex) {
                Notification.show("Fehler: " + ex.getMessage(), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.LUMO_ERROR);
            }
        });
        saveBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button cancelBtn = new Button("Abbrechen", e -> dialog.close());

        dialog.add(form, new HorizontalLayout(saveBtn, cancelBtn));
        return dialog;
    }
}
