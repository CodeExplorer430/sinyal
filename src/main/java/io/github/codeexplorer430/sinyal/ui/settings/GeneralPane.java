package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** General: what is in use now (provider, live state), what Sinyal does at start, and a separate start-over area. */
public final class GeneralPane extends VBox {

    public GeneralPane(AppContext context) {
        super(12);
        Label now = new Label();
        now.setId("generalSelected");
        now.getStyleClass().add("section-title");
        now.setWrapText(true);
        Label live = new Label();
        live.setId("generalLiveState");
        Runnable refresh = () -> {
            var selected = context.profiles().selected();
            now.setText("Selected provider: " + selected.alias());
            boolean armed = context.liveMode().isArmedFor(selected);
            live.setText(armed
                    ? "Live sending is ON for this session. " + context.liveMode().allowedDestinations(selected).size()
                            + " allowed destination(s). It turns off when you switch providers, edit the one in use, remove any, forget credentials, "
                            + "or close Sinyal."
                    : "Live sending is off. Messages go to the simulator or are blocked until you enable it.");
        };
        context.profiles().selectedProperty().addListener((o, a, b) -> refresh.run());
        context.liveMode().armedProfileIdProperty().addListener((o, a, b) -> refresh.run());
        context.liveMode().allowListVersionProperty().addListener((o, a, b) -> refresh.run());
        refresh.run();
        live.setWrapText(true);
        VBox current = new VBox(6, now, live);
        current.getStyleClass().add("panel");
        Button reset = new Button("Reset appearance and providers");
        reset.setId("resetAllButton");
        reset.getStyleClass().add("danger");
        reset.disableProperty().bind(context.sendingProperty());
        reset.setOnAction(e -> {
            if (context.dialogs().confirm(reset, "Reset appearance and providers?",
                    "Theme, motion and text size go back to their defaults and your provider profiles are removed. Unsaved provider "
                            + "edits, credentials, approvals and allowed destinations are forgotten.\n\nTemplates, history and your "
                            + "history settings stay.", "Reset")) {
                context.profiles().reset(); // first: refused while a send runs, and then nothing else may change either
                context.forgetCredentials();
                context.prefs().resetAppearance();
                context.persistSettings();
                context.toast("Appearance and providers reset");
            }
        });
        Label dangerTitle = new Label("Start over");
        dangerTitle.getStyleClass().add("section-title");
        Label dangerText = new Label("Puts theme, motion and text size back to their defaults and removes your provider profiles. "
                + "Templates, history and your history settings stay.");
        dangerText.setWrapText(true);
        dangerText.getStyleClass().add("hint");
        VBox danger = new VBox(8, dangerTitle, dangerText, reset);
        danger.getStyleClass().add("panel");
        getChildren().addAll(current,
                new Banner(Banner.Tone.INFO, "Every launch starts on the local simulator",
                        "Saving a provider never turns live sending on. You enable it yourself, for this session only."),
                new Banner(Banner.Tone.INFO, "No account, no sync",
                        "Sinyal keeps its settings, templates and (if you choose) history in your user data folder. Nothing is uploaded."),
                danger);
    }
}
