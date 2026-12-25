package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.ValidationResult;
import io.github.codeexplorer430.sinyal.provider.DestinationLimits;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Review and edit the numbers live sending may go to, for the provider in use. Session only: the list
 * is never saved, and it empties when live sending is turned off or the provider changes or is edited.
 */
final class AllowListPanel extends VBox {

    private final AppContext context;
    private final ListView<String> list = new ListView<>(FXCollections.observableArrayList());
    private final TextField field = new TextField();
    private final Label error = new Label();
    private final Label title = new Label();
    private final Label intro = new Label();
    private final Button add = new Button("Allow number");
    private final Button remove = new Button("Remove selected");
    private final Button clear = new Button("Clear all");

    AllowListPanel(AppContext context) {
        super(8);
        this.context = context;
        getStyleClass().add("panel");
        setId("allowListPanel");
        title.setId("allowListTitle");
        title.setWrapText(true);
        title.getStyleClass().add("section-title");
        intro.setWrapText(true);
        intro.getStyleClass().add("hint");
        Label name = new Label("Number to allow");
        name.getStyleClass().add("field-label");
        name.setLabelFor(field);
        field.setId("allowNumberField");
        field.setAccessibleText("Number to allow");
        field.setPromptText("09XXXXXXXXX or +639XXXXXXXXX");
        field.setOnAction(e -> addNumber());
        HBox.setHgrow(field, Priority.ALWAYS);
        error.setId("allowNumberError");
        error.getStyleClass().add("field-error");
        error.setWrapText(true);
        error.setManaged(false);
        error.setVisible(false);
        add.setId("allowAddButton");
        remove.setId("allowRemoveButton");
        clear.setId("allowClearButton");
        for (Button b : new Button[] {add, remove, clear}) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        remove.getStyleClass().add("danger");
        clear.getStyleClass().add("danger");
        add.setOnAction(e -> addNumber());
        remove.setOnAction(e -> removeSelected());
        clear.setOnAction(e -> clearAll());
        list.setId("allowList");
        list.setAccessibleText("Allowed destinations");
        list.setPrefHeight(120);
        list.setMinHeight(80);
        getChildren().addAll(title, intro, name, new HBox(8, field, add), error, list, new FlowPane(8, 8, remove, clear));
        list.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> buttons());
        context.profiles().selectedProperty().addListener((o, a, b) -> refresh());
        context.liveMode().allowListVersionProperty().addListener((o, a, b) -> refresh());
        refresh();
    }

    TextField field() {
        return field;
    }

    private ProviderProfile active() {
        return context.profiles().selected();
    }

    private void refresh() {
        ProviderProfile p = active();
        boolean sim = p.type().isSimulated();
        // This list belongs to the provider in use, which may not be the one being edited above.
        title.setText("Allowed destinations for " + p.alias());
        intro.setText(sim
                ? "Live sending needs a real provider. The simulator never sends anything, so it has no list."
                : "Live sending through \"" + p.alias() + "\" goes only to these numbers, and only after you confirm each "
                        + "send. The list lives in memory: it is emptied when live sending turns off or this provider "
                        + "changes. An empty list blocks live sending.");
        list.setItems(FXCollections.observableArrayList(context.liveMode().allowedDestinations(p)));
        field.setDisable(sim);
        buttons();
    }

    private void buttons() {
        boolean sim = active().type().isSimulated();
        add.setDisable(sim);
        remove.setDisable(sim || list.getSelectionModel().getSelectedItem() == null);
        clear.setDisable(sim || list.getItems().isEmpty());
    }

    private void addNumber() {
        ValidationResult<PhoneNumber> parsed = PhoneNumber.parse(field.getText());
        if (!parsed.isValid()) {
            showError(parsed.error());
            return;
        }
        if (!context.liveMode().allowDestination(active(), parsed.value().e164())) {
            showError("The list is full (" + DestinationLimits.ALLOW_LIST_MAX + " numbers). Remove one first.");
            return;
        }
        showError(null);
        field.clear();
        context.toast("Number allowed for this session");
    }

    private void removeSelected() {
        String selected = list.getSelectionModel().getSelectedItem();
        if (selected != null) {
            context.liveMode().removeDestination(active(), selected);
        }
    }

    private void clearAll() {
        if (context.dialogs().confirm(clear, "Clear allowed destinations?",
                "Live sending stays blocked until you allow a number again.", "Clear list")) {
            context.liveMode().clearDestinations();
        }
    }

    private void showError(String text) {
        error.setText(text == null ? "" : text);
        error.setVisible(text != null);
        error.setManaged(text != null);
    }
}
