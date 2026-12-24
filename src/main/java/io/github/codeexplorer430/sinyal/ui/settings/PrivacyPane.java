package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.config.Preferences;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Privacy: opt-in history, retention, what is kept and how to erase it. */
public final class PrivacyPane extends VBox {

    private static final int[] RETENTION = {1, 7, 30, 90, 180, 365};

    public PrivacyPane(AppContext context) {
        super(10);
        Label title = new Label("History on this device");
        title.getStyleClass().add("section-title");
        CheckBox keep = new CheckBox("Keep history between sessions");
        keep.setId("keepHistoryCheck");
        keep.setSelected(context.prefs().persistHistoryProperty().get());
        keep.setOnAction(e -> {
            if (keep.isSelected()) {
                context.prefs().persistHistoryProperty().set(true);
            } else if (context.dialogs().confirm(keep, "Stop keeping history?",
                    "Saved history is deleted from this device. This session's entries stay until you close Sinyal.",
                    "Delete saved history")) {
                context.prefs().persistHistoryProperty().set(false);
            } else {
                keep.setSelected(true);
            }
        });
        Label keepHint = new Label("Off by default. When on, sends from then on are saved: time, provider name, masked number, part "
                + "count and result. Earlier sends of this session are not added. Message text, full numbers, credentials and "
                + "raw provider replies are never saved.");
        keepHint.setWrapText(true);
        keepHint.getStyleClass().add("hint");
        ComboBox<Integer> days = new ComboBox<>();
        days.setId("retentionCombo");
        for (int d : RETENTION) {
            days.getItems().add(d);
        }
        days.setValue(nearest(context.prefs().retentionDaysProperty().get()));
        days.setConverter(new io.github.codeexplorer430.sinyal.ui.LabelConverter<>(d -> d + (d == 1 ? " day" : " days")));
        days.setOnAction(e -> context.prefs().setRetentionDays(days.getValue()));
        days.disableProperty().bind(context.prefs().persistHistoryProperty().not());
        days.setAccessibleText("Keep history for");
        Label leftovers = new Label("If a file was ever damaged, Sinyal put it aside in the data folder with \".corrupt-\" in its "
                + "name. Turning history off, clearing it and the age limit do not touch those copies. Delete them by hand.");
        leftovers.setWrapText(true);
        leftovers.getStyleClass().add("hint");
        HBox retention = new HBox(10, new Label("Delete entries older than"), days);
        retention.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        Label data = new Label("Data folder: " + context.dataLocation());
        data.setWrapText(true);
        data.getStyleClass().add("muted");
        Button forget = new Button("Forget credentials held in memory");
        forget.setId("forgetButton");
        forget.setOnAction(e -> {
            context.forgetCredentials();
            context.toast("Credentials forgotten");
        });
        getChildren().addAll(title, keep, keepHint, retention, data, leftovers,
                new Banner(Banner.Tone.INFO, "Credentials",
                        "Passwords and tokens you type are kept in memory for this session only and are never written to disk, "
                                + "logs or history. You can also point a field at an environment variable instead. Forgetting drops "
                                + "what you typed, saved or not, trusted servers and approvals, and turns live sending off. It cannot "
                                + "remove an environment variable: the system keeps it readable until you unset it."),
                forget);
    }

    private static int nearest(int value) {
        int best = RETENTION[0];
        for (int d : RETENTION) {
            if (Math.abs(d - value) < Math.abs(best - value)) {
                best = d;
            }
        }
        return Math.min(best, Preferences.MAX_RETENTION_DAYS);
    }
}
