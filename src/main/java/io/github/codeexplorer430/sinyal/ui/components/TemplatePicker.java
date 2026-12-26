package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.data.Template;
import io.github.codeexplorer430.sinyal.data.TemplateBook;
import java.util.function.Consumer;
import javafx.collections.transformation.FilteredList;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

/** Searchable template list in a small popup. Choosing one hands it to the caller; nothing is changed here. */
public final class TemplatePicker {

    private final TemplateBook book;
    private final Popup popup = new Popup();
    private final VBox box = new VBox(8);
    private final TextField search = new TextField();
    private final ListView<Template> list = new ListView<>();
    private final FilteredList<Template> filtered;
    private final Consumer<Template> onChoose;
    private final Label noMatch = new Label("No templates match.");
    private final Button create = new Button("Create a template");
    private final EmptyState noTemplates = new EmptyState(Icons.TEMPLATES, "No templates",
            "Save the messages you reuse so you can insert them in one step.", create);

    /** @param onCreate runs when there are no templates and the user wants to write the first one */
    public TemplatePicker(TemplateBook book, Consumer<Template> onChoose, Runnable onCreate) {
        this.book = book;
        this.onChoose = onChoose;
        this.filtered = new FilteredList<>(book.items());
        search.setPromptText("Search templates");
        search.setAccessibleText("Search templates");
        search.textProperty().addListener((o, a, q) -> filtered.setPredicate(t -> book.search(q).contains(t)));
        list.setItems(filtered);
        list.setPrefHeight(260);
        create.setId("createTemplate");
        create.getStyleClass().add("primary");
        create.setOnAction(e -> {
            popup.hide();
            onCreate.run();
        });
        list.setCellFactory(v -> new ListCell<>() {
            {
                setOnMouseClicked(e -> { // on the row, so that a click on the scroll bar or below the last one chooses nothing
                    if (e.getButton() == MouseButton.PRIMARY && !isEmpty()) {
                        choose(getItem());
                    }
                });
            }

            @Override
            protected void updateItem(Template t, boolean isEmpty) {
                super.updateItem(t, isEmpty);
                setText(isEmpty || t == null ? null : t.name() + "  —  " + preview(t.body()));
            }
        });
        box.getChildren().addAll(search, list);
        box.setPrefWidth(380);
        box.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 16, 0, 0, 4);");
        popup.getContent().add(box);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                choose(list.getSelectionModel().getSelectedItem());
            }
        });
        search.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                list.requestFocus();
                list.getSelectionModel().selectFirst();
            } else if (e.getCode() == KeyCode.ENTER && !filtered.isEmpty()) {
                choose(filtered.get(0));
            }
        });
    }

    private static String preview(String body) {
        String one = body.replace('\n', ' ');
        return one.length() > 40 ? one.substring(0, 40) + "…" : one;
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public void show(Node anchor) {
        box.getStyleClass().setAll(anchor.getScene().getRoot().getStyleClass()); // theme and text size
        box.getStyleClass().remove("shell");
        box.getStyleClass().add("panel");
        box.getStylesheets().setAll(anchor.getScene().getStylesheets());
        var bounds = anchor.localToScreen(anchor.getBoundsInLocal());
        search.clear();
        boolean none = book.items().isEmpty();
        list.setPlaceholder(none ? noTemplates : noMatch);
        popup.show(anchor, bounds.getMinX(), bounds.getMaxY() + 4);
        if (none) {
            box.applyCss(); // the button is part of the scene only once the list is drawn
            box.layout();
            create.requestFocus();
        } else {
            search.requestFocus();
        }
    }

    public void hide() {
        popup.hide();
    }

    private void choose(Template picked) {
        if (picked != null) {
            popup.hide();
            onChoose.accept(picked);
        }
    }
}
