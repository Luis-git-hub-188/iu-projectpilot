package de.iu.projectpilot.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import de.iu.projectpilot.domain.AppUser;
import de.iu.projectpilot.domain.Project;
import de.iu.projectpilot.service.ProjectService;
import de.iu.projectpilot.service.UserService;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ProjectFormDialog extends Dialog {

    private final ProjectService projectService;
    private final Runnable onSave;
    private final Project existingProject;

    private final TextField nameField = new TextField("Projektname");
    private final TextField customerField = new TextField("Kunde");
    private final TextArea descriptionField = new TextArea("Beschreibung");
    private final DatePicker startDatePicker = new DatePicker("Startdatum");
    private final DatePicker dueDatePicker = new DatePicker("Fälligkeitsdatum");
    private final Select<AppUser> projectManagerSelect = new Select<>();
    private final MultiSelectComboBox<AppUser> membersCombo = new MultiSelectComboBox<>("Mitglieder");

    public ProjectFormDialog(
        Project project,
        ProjectService projectService,
        UserService userService,
        Runnable onSave
    ) {
        this.existingProject = project;
        this.projectService = projectService;
        this.onSave = onSave;

        setHeaderTitle(project == null ? "Neues Projekt anlegen" : "Projekt bearbeiten");
        setWidth("600px");
        setMaxWidth("95vw");
        setMaxHeight("90vh");

        List<AppUser> allUsers = userService.findAllUsersInTenantForAssignment();

        projectManagerSelect.setLabel("Projektleiter");
        projectManagerSelect.setItems(allUsers);
        projectManagerSelect.setItemLabelGenerator(AppUser::getFullName);
        projectManagerSelect.setWidthFull();

        membersCombo.setItems(allUsers);
        membersCombo.setItemLabelGenerator(AppUser::getFullName);
        membersCombo.setWidthFull();

        nameField.setRequiredIndicatorVisible(true);
        nameField.setWidthFull();

        customerField.setRequiredIndicatorVisible(true);
        customerField.setWidthFull();

        descriptionField.setWidthFull();

        startDatePicker.setWidthFull();
        dueDatePicker.setWidthFull();

        if (project != null) {
            nameField.setValue(project.getName() != null ? project.getName() : "");
            customerField.setValue(project.getCustomerName() != null ? project.getCustomerName() : "");
            descriptionField.setValue(project.getDescription() != null ? project.getDescription() : "");
            startDatePicker.setValue(project.getStartDate());
            dueDatePicker.setValue(project.getDueDate());

            if (project.getProjectManager() != null) {
                projectManagerSelect.setValue(project.getProjectManager());
            }

            if (project.getMembers() != null) {
                membersCombo.setValue(project.getMembers());
            }
        }

        FormLayout form = new FormLayout(
            nameField,
            customerField,
            descriptionField,
            startDatePicker,
            dueDatePicker,
            projectManagerSelect,
            membersCombo
        );

        form.setColspan(nameField, 2);
        form.setColspan(customerField, 2);
        form.setColspan(descriptionField, 2);
        form.setColspan(projectManagerSelect, 2);
        form.setColspan(membersCombo, 2);

        form.setResponsiveSteps(
            new FormLayout.ResponsiveStep("0", 1),
            new FormLayout.ResponsiveStep("400px", 2)
        );

        Button saveBtn = new Button("Speichern", e -> save());
        saveBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Button cancelBtn = new Button("Abbrechen", e -> close());

        add(form, new HorizontalLayout(saveBtn, cancelBtn));
    }

    private void save() {
        if (!validateForm()) {
            Notification.show("Bitte korrigiere die markierten Eingaben.", 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
            return;
        }

        try {
            if (existingProject == null) {
                projectService.createProject(
                    getTrimmedValue(nameField),
                    getTrimmedValue(customerField),
                    getTrimmedValue(descriptionField),
                    startDatePicker.getValue(),
                    dueDatePicker.getValue(),
                    projectManagerSelect.getValue(),
                    getSelectedMembers()
                );
            } else {
                projectService.updateProject(
                    existingProject.getId(),
                    getTrimmedValue(nameField),
                    getTrimmedValue(customerField),
                    getTrimmedValue(descriptionField),
                    startDatePicker.getValue(),
                    dueDatePicker.getValue(),
                    projectManagerSelect.getValue(),
                    getSelectedMembers()
                );
            }

            Notification.show("Projekt gespeichert.", 2000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);

            close();
            onSave.run();
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 4000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }

    private boolean validateForm() {
        clearValidation();

        boolean valid = true;

        if (getTrimmedValue(nameField).isBlank()) {
            nameField.setInvalid(true);
            nameField.setErrorMessage("Projektname darf nicht leer sein.");
            valid = false;
        }

        if (getTrimmedValue(customerField).isBlank()) {
            customerField.setInvalid(true);
            customerField.setErrorMessage("Kunde darf nicht leer sein.");
            valid = false;
        }

        if (projectManagerSelect.getValue() == null) {
            projectManagerSelect.setInvalid(true);
            projectManagerSelect.setErrorMessage("Es muss ein Projektleiter ausgewählt werden.");
            valid = false;
        }

        LocalDate startDate = startDatePicker.getValue();
        LocalDate dueDate = dueDatePicker.getValue();

        if (startDate != null && dueDate != null && dueDate.isBefore(startDate)) {
            dueDatePicker.setInvalid(true);
            dueDatePicker.setErrorMessage("Das Fälligkeitsdatum darf nicht vor dem Startdatum liegen.");
            valid = false;
        }

        return valid;
    }

    private void clearValidation() {
        nameField.setInvalid(false);
        customerField.setInvalid(false);
        projectManagerSelect.setInvalid(false);
        dueDatePicker.setInvalid(false);
    }

    private String getTrimmedValue(TextField field) {
        if (field.getValue() == null) {
            return "";
        }

        return field.getValue().trim();
    }

    private String getTrimmedValue(TextArea field) {
        if (field.getValue() == null) {
            return "";
        }

        return field.getValue().trim();
    }

    private Set<AppUser> getSelectedMembers() {
        if (membersCombo.getValue() == null) {
            return new HashSet<>();
        }

        return new HashSet<>(membersCombo.getValue());
    }
}