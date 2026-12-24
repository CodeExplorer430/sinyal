package io.github.codeexplorer430.sinyal.ui.components;

import io.github.codeexplorer430.sinyal.data.Template;
import io.github.codeexplorer430.sinyal.data.TemplateBook;
import java.util.function.Consumer;
import javafx.collections.transformation.FilteredList;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

/** Searchable template list in a small popup. Choosing one hands it to the caller; nothing is changed here. */
public final class TemplatePicker {

    private final TemplateBook book;
    private final Popup popup = new Popup();
    private final TextField search = new TextField();
    private final ListView<Template> list = new ListView<>();
    private final FilteredList<Template> filtered;
    private Consumer<Template> onChoose = t -> { };
    private final Label empty = new Label("No templates match.");

    public TemplatePicker(TemplateBook book) {
        this.book = book;
        this.filtered = new FilteredList<>(book.items());
        search.setPromptText("Search templates");
        search.setAccessibleText("Search templates");
        search.textProperty().addListener((o, a, q) -> filtered.setPredicate(t -> book.search(q).contains(t)));
        list.setItems(filtered);
        list.setPrefHeight(220);
        list.setPlaceholder(empty);
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(Template t, boolean isEmpty) {
                super.updateItem(t, isEmpty);
                setText(isEmpty || t == null ? null : t.name() + "  —  " + preview(t.body()));
            }
        });
        VBox box = new VBox(8, search, list);
        box.getStyleClass().addAll("panel");
        box.setPrefWidth(380);
        box.setStyle("-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 16, 0, 0, 4);");
        popup.getContent().add(box);
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        list.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                choose();
            }
        });
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                choose();
            }
        });
        search.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                list.requestFocus();
                list.getSelectionModel().selectFirst();
            } else if (e.getCode() == KeyCode.ENTER && !filtered.isEmpty()) {
                list.getSelectionModel().selectFirst();
                choose();
            }
        });
    }

    private static String preview(String body) {
        String one = body.replace('\n', ' ');
        return one.length() > 40 ? one.substring(0, 40) + "…" : one;
    }

    public void onChoose(Consumer<Template> handler) {
        this.onChoose = handler;
    }

    public boolean isShowing() {
        return popup.isShowing();
    }

    public void show(Node anchor) {
        popup.getContent().get(0).getStyleClass().addAll(anchor.getScene().getRoot().getStyleClass());
        popup.getContent().get(0).getStyleClass().removeIf(c -> c.equals("shell"));
        ((VBox) popup.getContent().get(0)).getStylesheets().setAll(anchor.getScene().getStylesheets());
        var bounds = anchor.localToScreen(anchor.getBoundsInLocal());
        search.clear();
        popup.show(anchor, bounds.getMinX(), bounds.getMaxY() + 4);
        search.requestFocus();
    }

    public void hide() {
        popup.hide();
    }

    private void choose() {
        Template picked = list.getSelectionModel().getSelectedItem();
        if (picked != null) {
            popup.hide();
            onChoose.accept(picked);
        }
    }

    TemplateBook book() {
        return book;
    }
}
