package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Advanced: read-only facts for support and for learning, plus the environment hooks Sinyal understands. */
public final class AdvancedPane extends VBox {

    public AdvancedPane(AppContext context) {
        super(10);
        Label title = new Label("Environment");
        title.getStyleClass().add("section-title");
        Label facts = new Label();
        Runnable refresh = () -> facts.setText("Data folder: " + context.dataLocation() + "\nJava: " + System.getProperty("java.version")
                + "\nJavaFX: " + System.getProperty("javafx.runtime.version", "unknown")
                + "\nProfiles: " + context.profiles().profiles().size()
                + "\nLive sending: " + (context.profiles().selected().type().isSimulated() ? "not applicable (simulator)"
                : context.liveMode().isArmedFor(context.profiles().selected()) ? "ON for this session" : "off"));
        context.profiles().profiles().addListener((javafx.collections.ListChangeListener<ProviderProfile>) c -> refresh.run());
        context.profiles().selectedProperty().addListener((o, a, b) -> refresh.run());
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> refresh.run());
        refresh.run();
        facts.setId("advancedFacts");
        facts.setWrapText(true);
        getChildren().addAll(title, facts,
                new Banner(Banner.Tone.INFO, "Environment variables Sinyal reads",
                        "SINYAL_REDUCED_MOTION=1 turns animations off while Motion is set to \"Environment variable\". Each provider "
                                + "form shows the one variable it can read its secret from; Sinyal fixes those names. If you start "
                                + "Sinyal from its source folder, the start script takes --data-dir and another data folder."),
                new Banner(Banner.Tone.WARN, "Rules Sinyal never bends",
                        "No automatic retry, no failover to another provider, no live sending after a restart, "
                                + "and no sending while a previous send is still running."));
    }
}
