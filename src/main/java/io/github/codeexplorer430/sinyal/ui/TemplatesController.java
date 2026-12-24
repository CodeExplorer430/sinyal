package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.Template;
import io.github.codeexplorer430.sinyal.domain.MessageBody;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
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
import javafx.scene.layout.VBox;

/** Templates: list with search, an editor with inline validation, delete confirmation, use in Compose. */
public final class TemplatesController {

    private final AppContext context;
    private String editingId;
    private boolean dirty;
    private boolean loadingEditor;

    @FXML private VBox noticeBox;
    @FXML private TextField searchField;
    @FXML private Button newButton;
    @FXML private ListView<Template> list;
    @FXML private Label editorTitle;
    @FXML private TextField nameField;
    @FXML private Label nameError;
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
                if (dirty && !context.dialogs().confirm(list, "Discard your edits?",
                        "The template you were editing has unsaved changes.", "Discard changes")) {
                    select(editingId);
                    return;
                }
                edit(now);
            }
        });
        nameField.textProperty().addListener((o, a, b) -> markDirty());
        bodyArea.textProperty().addListener((o, a, b) -> {
            markDirty();
            var est = SegmentEstimator.estimate(b);
            counter.setText(est.codePoints() + " / " + MessageBody.MAX_CODE_POINTS + " characters • " + est.encoding().label()
                    + " • about " + est.segments() + (est.segments() == 1 ? " part" : " parts"));
        });
        context.templates().noticeProperty().addListener((o, a, b) -> notice());
        notice();
        newTemplate();
    }

    private void notice() {
        noticeBox.getChildren().clear();
        String note = context.templates().noticeProperty().get();
        if (!note.isEmpty()) {
            noticeBox.getChildren().add(new Banner(Banner.Tone.WARN, "Templates", note));
        }
    }

    private void markDirty() {
        if (!loadingEditor) {
            dirty = true;
        }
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
        if (dirty && !context.dialogs().confirm(newButton, "Discard your edits?",
                "The template you were editing has unsaved changes.", "Discard changes")) {
            return;
        }
        loadingEditor = true;
        list.getSelectionModel().clearSelection();
        editingId = null;
        editorTitle.setText("New template");
        nameField.clear();
        bodyArea.clear();
        clearErrors();
        deleteButton.setDisable(true);
        useButton.setDisable(true);
        loadingEditor = false;
        dirty = false;
    }

    private void edit(Template t) {
        loadingEditor = true;
        editingId = t.id();
        editorTitle.setText("Edit template");
        nameField.setText(t.name());
        bodyArea.setText(t.body());
        clearErrors();
        deleteButton.setDisable(false);
        useButton.setDisable(false);
        loadingEditor = false;
        dirty = false;
    }

    @FXML
    private void save() {
        clearErrors();
        String name = nameField.getText();
        String body = bodyArea.getText();
        var result = editingId == null ? context.templates().add(name, body) : context.templates().update(editingId, name, body);
        if (!result.isValid()) {
            boolean aboutName = context.templates().check(name, "ok", editingId) != null;
            show(aboutName ? nameField : bodyArea, aboutName ? nameError : bodyError, result.error());
            return;
        }
        dirty = false;
        context.toast("Template saved");
        edit(result.value());
        select(result.value().id());
    }

    @FXML
    private void deleteTemplate() {
        if (editingId == null) {
            return;
        }
        Template t = context.templates().find(editingId).orElse(null);
        if (t != null && context.dialogs().confirm(deleteButton, "Delete \"" + t.name() + "\"?",
                "This template is removed from this device. This cannot be undone.", "Delete template")) {
            context.templates().delete(editingId, () -> context.toast("Template deleted"));
            dirty = false;
            newTemplate();
        }
    }

    @FXML
    private void useInCompose() {
        Template t = editingId == null ? null : context.templates().find(editingId).orElse(null);
        if (t == null) {
            return;
        }
        String draft = context.bodyProperty().get();
        if (!draft.isEmpty() && !draft.equals(t.body()) && !context.dialogs().confirm(useButton, "Replace your draft?",
                "The message in Compose will be replaced with this template.", "Replace draft")) {
            return;
        }
        context.bodyProperty().set(t.body());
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
