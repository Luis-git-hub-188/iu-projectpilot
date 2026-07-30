package de.iu.projectpilot.ui;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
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
import de.iu.projectpilot.domain.Task;
import de.iu.projectpilot.domain.TaskStatus;
import de.iu.projectpilot.service.TaskService;

import java.util.List;

public class TaskFormDialog extends Dialog {

    private final TaskService taskService;
    private final Task existingTask;
    private final Long projectId;
    private final Runnable onSave;

    private final TextField titleField = new TextField("Titel");
    private final TextArea descriptionField = new TextArea("Beschreibung");
    private final Select<TaskStatus> statusSelect = new Select<>();
    private final Select<AppUser> assigneeSelect = new Select<>();
    private final DatePicker dueDatePicker = new DatePicker("Fälligkeitsdatum");

    public TaskFormDialog(Task task, Long projectId, TaskService taskService,
                          Runnable onSave) {
        this.existingTask = task;
        this.projectId = projectId;
        this.taskService = taskService;
        this.onSave = onSave;

        setHeaderTitle(task == null ? "Neue Aufgabe erstellen" : "Aufgabe bearbeiten");
        setWidth("520px");
        setMaxWidth("95vw");

        // Nur Projektleiter und Projektmitglieder dürfen als Verantwortliche ausgewählt werden.
        List<AppUser> assignableUsers = taskService.findAssignableUsersForProject(projectId);
        assigneeSelect.setLabel("Verantwortlich");
        assigneeSelect.setItems(assignableUsers);
        // WICHTIG: Der ItemLabelGenerator muss null-sicher sein. Vaadin erzeugt beim Aktivieren von
        // setEmptySelectionAllowed(true) intern ein "leeres" Platzhalter-Element (null) und ruft für
        // dessen Anzeigetext ebenfalls diesen Generator auf. Ein reines "AppUser::getFullName" wirft
        // dabei eine NullPointerException (null.getFullName()) - genau das hat bisher JEDES Öffnen
        // des Aufgaben-Dialogs zum Erstellen/Bearbeiten für ALLE Rollen zum Absturz gebracht, noch vor
        // jeder Berechtigungsprüfung.
        assigneeSelect.setItemLabelGenerator(user -> user != null ? user.getFullName() : "Nicht zugewiesen");
        assigneeSelect.setEmptySelectionAllowed(true);
        assigneeSelect.setEmptySelectionCaption("Nicht zugewiesen");

        statusSelect.setLabel("Status");
        statusSelect.setItems(TaskStatus.values());
        statusSelect.setValue(TaskStatus.OPEN);

        titleField.setRequired(true);
        titleField.setWidthFull();
        descriptionField.setWidthFull();
        assigneeSelect.setWidthFull();
        statusSelect.setWidthFull();

        if (task != null) {
            titleField.setValue(task.getTitle() != null ? task.getTitle() : "");
            descriptionField.setValue(task.getDescription() != null ? task.getDescription() : "");
            statusSelect.setValue(task.getStatus());
            dueDatePicker.setValue(task.getDueDate());

            // Nur setzen, wenn der bisherige Verantwortliche noch in der zulässigen Auswahl ist
            // (z. B. falls er inzwischen aus dem Projekt entfernt wurde) – sonst bleibt "Nicht zugewiesen".
            AppUser previousAssignee = task.getAssignee();
            if (previousAssignee != null) {
                boolean stillAssignable = assignableUsers.stream()
                    .anyMatch(u -> u.getId().equals(previousAssignee.getId()));
                if (stillAssignable) {
                    assigneeSelect.setValue(previousAssignee);
                }
            }
        }

        FormLayout form = new FormLayout(titleField, descriptionField, statusSelect, assigneeSelect, dueDatePicker);
        form.setColspan(titleField, 2);
        form.setColspan(descriptionField, 2);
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
        if (titleField.getValue().isBlank()) {
            Notification.show("Titel darf nicht leer sein.", 3000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
            return;
        }
        try {
            if (existingTask == null) {
                taskService.createTask(
                    projectId,
                    titleField.getValue().trim(),
                    descriptionField.getValue().trim(),
                    statusSelect.getValue(),
                    assigneeSelect.getValue(),
                    dueDatePicker.getValue()
                );
            } else {
                taskService.updateTask(
                    existingTask.getId(),
                    titleField.getValue().trim(),
                    descriptionField.getValue().trim(),
                    statusSelect.getValue(),
                    assigneeSelect.getValue(),
                    dueDatePicker.getValue()
                );
            }
            Notification.show("Aufgabe gespeichert.", 2000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_SUCCESS);
            close();
            onSave.run();
        } catch (Exception e) {
            Notification.show("Fehler: " + e.getMessage(), 4000, Notification.Position.BOTTOM_START)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
        }
    }
}
