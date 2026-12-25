package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.Template;
import io.github.codeexplorer430.sinyal.domain.MessageBody;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.ui.components.EmptyState;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

/** Templates: list with search, an editor with inline validation, delete with Undo, use in Compose. */
public final class TemplatesController {

    private final AppContext context;
    private String editingId;
    /** What the editor was filled with, so that taking an edit back leaves nothing to save. */
    private String loadedName = "";
    private String loadedBody = "";
    private boolean loadingEditor;

    @FXML private TextField searchField;
    @FXML private Button newButton;
    @FXML private ListView<Template> list;
    @FXML private Label editorTitle;
    @FXML private Label nameLabel;
    @FXML private TextField nameField;
    @FXML private Label nameError;
    @FXML private Label bodyLabel;
    @FXML private TextArea bodyArea;
    @FXML private Label counter;
    @FXML private Label bodyError;
    @FXML private Button deleteButton;
    @FXML private Button useButton;
    @FXML private Label actionHint;
    @FXML private Button saveButton;

    public TemplatesController(AppContext context) {
        this.context = context;
    }

    @FXML
    private void initialize() {
        nameLabel.setLabelFor(nameField); // here, because labelFor in FXML cannot point at a field further down
        bodyLabel.setLabelFor(bodyArea);
        TabKey.leaves(bodyArea);
        bodyArea.setAccessibleHelp("Up to 160 characters. Press Tab to leave the field.");
        actionHint.visibleProperty().bind(useButton.disableProperty());
        actionHint.managedProperty().bind(actionHint.visibleProperty());
        FilteredList<Template> filtered = new FilteredList<>(context.templates().items());
        searchField.textProperty().addListener((o, a, q) -> filtered.setPredicate(t -> context.templates().search(q).contains(t)));
        list.setItems(filtered);
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(Template t, boolean empty) {
                super.updateItem(t, empty);
                setText(empty || t == null ? null : t.name());
            }
        });
        Button first = new Button("Create a template");
        first.getStyleClass().add("primary");
        first.setOnAction(e -> newTemplate());
        list.setPlaceholder(new EmptyState(Icons.TEMPLATES, "No templates",
                "Save the messages you reuse so you can insert them in one step.", first));
        list.getSelectionModel().selectedItemProperty().addListener((o, old, now) -> {
            if (now != null && !loadingEditor && !now.id().equals(editingId)) {
                if (isDirty() && !context.dialogs().confirm(list, "Discard your edits?",
                        "The template you were editing has unsaved changes.", "Discard changes")) {
                    select(editingId);
                    return;
                }
                edit(now);
            }
        });
        bodyArea.textProperty().addListener((o, a, b) -> {
            var est = SegmentEstimator.estimate(b);
            counter.setText(est.codePoints() + " / " + MessageBody.MAX_CODE_POINTS + " characters • " + est.encoding().label()
                    + " • about " + est.segments() + (est.segments() == 1 ? " part" : " parts"));
        });
        context.setUnsavedEdits("templates", () -> !isDirty() ? "" : editingId == null ? "a new template"
                : "the template \"" + context.templates().find(editingId).map(Template::name).orElse(loadedName) + "\"");
        newTemplate();
    }

    private boolean isDirty() {
        return !nameField.getText().equals(loadedName) || !bodyArea.getText().equals(loadedBody);
    }

    private void fill(String name, String body) {
        nameField.setText(name);
        bodyArea.setText(body);
        loadedName = nameField.getText(); // a field may leave out a character it cannot show
        loadedBody = bodyArea.getText();
    }

    private void select(String id) {
        loadingEditor = true;
        try {
            context.templates().find(id).ifPresentOrElse(t -> list.getSelectionModel().select(t),
                    () -> list.getSelectionModel().clearSelection());
        } finally {
            loadingEditor = false;
        }
    }

    @FXML
    private void newTemplate() {
        if (isDirty() && !context.dialogs().confirm(newButton, "Discard your edits?",
                "The template you were editing has unsaved changes.", "Discard changes")) {
            return;
        }
        loadingEditor = true;
        list.getSelectionModel().clearSelection();
        editingId = null;
        editorTitle.setText("New template");
        fill("", "");
        clearErrors();
        deleteButton.setDisable(true);
        useButton.setDisable(true);
        loadingEditor = false;
    }

    private void edit(Template t) {
        loadingEditor = true;
        editingId = t.id();
        editorTitle.setText("Edit template");
        fill(t.name(), t.body());
        clearErrors();
        deleteButton.setDisable(false);
        useButton.setDisable(false);
        loadingEditor = false;
    }

    @FXML
    private void save() {
        clearErrors();
        String name = nameField.getText();
        String body = bodyArea.getText();
        Runnable saved = () -> context.toastSaved("Template saved");
        var result = editingId == null ? context.templates().add(name, body, saved)
                : context.templates().update(editingId, name, body, saved);
        if (!result.isValid()) {
            boolean aboutName = context.templates().check(name, "ok", editingId) != null;
            show(aboutName ? nameField : bodyArea, aboutName ? nameError : bodyError, result.error());
            return;
        }
        edit(result.value());
        select(result.value().id());
    }

    @FXML
    private void deleteTemplate() {
        if (editingId == null) {
            return;
        }
        Template t = context.templates().find(editingId).orElse(null);
        if (t == null || isDirty() && !context.dialogs().confirm(deleteButton, "Delete \"" + t.name() + "\"?",
                "It has changes that are not saved. They are lost with it: Undo brings back only the saved template.", "Delete template")) {
            return;
        }
        int place = context.templates().items().indexOf(t);
        fill("", ""); // before the list changes, which would ask about these edits again
        newTemplate();
        context.templates().delete(t.id(), () -> context.toastSaved("Template deleted", "Undo", () -> putBack(t, place)));
    }

    private void putBack(Template t, int place) {
        var back = context.templates().putBack(t, place, () -> context.toastSaved("Template restored"));
        if (!back.isValid()) {
            context.toast("Not restored. " + back.error(), "Try again", () -> putBack(t, place)); // or its text would be gone
            return;
        }
        if (editingId == null && !isDirty()) {
            edit(t);
            select(t.id());
        }
        list.requestFocus(); // the button that had it is gone
    }

    @FXML
    private void useInCompose() {
        clearErrors();
        var body = MessageBody.validate(bodyArea.getText()); // what is on screen, saved or not
        if (!body.isValid()) {
            show(bodyArea, bodyError, body.error());
            return;
        }
        String draft = context.bodyProperty().get();
        if (!draft.isEmpty() && !draft.equals(body.value()) && !context.dialogs().confirm(useButton, "Replace your draft?",
                "The message in Compose will be replaced with this template.", "Replace draft")) {
            return;
        }
        context.bodyProperty().set(body.value());
        context.destinationProperty().set(Destination.COMPOSE);
    }

    private void clearErrors() {
        hide(nameField, nameError);
        hide(bodyArea, bodyError);
    }

    private static void hide(javafx.scene.control.Control field, Label label) {
        field.getStyleClass().remove("invalid");
        label.setVisible(false);
        label.setManaged(false);
    }

    private static void show(javafx.scene.control.Control field, Label label, String message) {
        if (!field.getStyleClass().contains("invalid")) {
            field.getStyleClass().add("invalid");
        }
        label.setText(message);
        label.setVisible(true);
        label.setManaged(true);
        field.requestFocus();
    }
}
