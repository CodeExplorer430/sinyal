package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.config.BuildInfo;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** About: what this is, what it is not. */
public final class AboutPane extends VBox {

    public AboutPane() {
        super(10);
        Label name = new Label("Sinyal");
        name.getStyleClass().add("section-title");
        BuildInfo build = BuildInfo.load();
        Label info = new Label("Version " + build.version() + (build.version().endsWith("-SNAPSHOT") ? " (development build)" : "")
                + "\nBuild: " + (build.live() ? "can send through providers you set up" : "simulation only")
                + " (" + build.lane() + " dependencies)\nA personal, educational JavaFX SMS client. Java 17 and OpenJFX.");
        info.setId("aboutFacts");
        info.setWrapText(true);
        getChildren().addAll(name, info,
                new Banner(Banner.Tone.WARN, "Not production software",
                        "Sinyal is a learning project. It has not been security audited, and live provider behaviour has "
                                + "only been tested against local fixtures. Do not rely on it for important messages."),
                new Banner(Banner.Tone.INFO, "Honest status",
                        "Sinyal reports what a provider told it: simulated, accepted, queued, rejected, unavailable or unknown. "
                                + "It cannot confirm that a message reached a phone."));
    }
}
