package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.components.Icons;
import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/**
 * One line on Compose after a start: the provider last used, and a button that selects it and does nothing else.
 * It goes away for the session once it was used or dismissed, or another provider was chosen.
 */
final class LastUsedOffer extends HBox {

    private final AppContext context;
    private final String id;
    private final Label text = new Label();
    private boolean done;

    LastUsedOffer(AppContext context) {
        super(8);
        this.context = context;
        this.id = context.profiles().lastUsedProperty().get();
        setId("lastUsedOffer");
        setAlignment(Pos.CENTER_LEFT);
        text.setId("lastUsedText");
        text.getStyleClass().add("hint");
        text.setWrapText(true);
        Button use = new Button("Use this provider");
        use.setId("lastUsedButton");
        use.setMinWidth(Region.USE_PREF_SIZE);
        use.accessibleHelpProperty().bind(text.textProperty());
        use.disableProperty().bind(context.sendingProperty());
        use.setOnAction(e -> {
            context.selectProfile(id);
            context.toast("Using " + context.profiles().selected().alias() + " (live sending is off)");
        });
        Button dismiss = new Button(null, Icons.CLOSE.node(16, "muted"));
        dismiss.setId("lastUsedDismiss");
        dismiss.getStyleClass().addAll("quiet", "icon-button");
        dismiss.setAccessibleText("Dismiss: last used provider");
        dismiss.setTooltip(new Tooltip("Dismiss"));
        dismiss.setOnAction(e -> {
            done = true;
            refresh();
        });
        getChildren().addAll(text, use, dismiss);
        managedProperty().bind(visibleProperty());
        context.profiles().selectedProperty().addListener((o, a, b) -> refresh());
        context.profiles().profiles().addListener((ListChangeListener<ProviderProfile>) c -> refresh());
        refresh();
    }

    private void refresh() {
        var profile = context.profiles().find(id);
        done |= profile.isEmpty() || !context.profiles().selected().type().isSimulated();
        profile.ifPresent(p -> text.setText("Last used: " + p.alias() + ". Use it?"));
        setVisible(!done);
    }
}
