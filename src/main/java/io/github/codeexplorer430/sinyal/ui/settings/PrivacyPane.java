package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.LabelConverter;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Privacy: opt-in history, retention, what is kept and how to erase it. */
public final class PrivacyPane extends VBox {

    private static final int[] RETENTION = {1, 7, 30, 90, 180, 365};
    private boolean asking;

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
                    "Saved history is deleted from this device." + context.history().hiddenEntriesWarning()
                            + " This session's entries stay until you close Sinyal.",
                    "Delete saved history")) {
                context.prefs().persistHistoryProperty().set(false);
            } else {
                keep.setSelected(true);
            }
        });
        Label keepHint = new Label("Off by default. When on, each send from then on is saved with an internal id, the time, "
                + "provider name and type, masked number, number of parts, result and, if it was not confirmed, why. Earlier "
                + "sends of this session are not added. Message text, full numbers, credentials and raw provider replies are never saved.");
        keepHint.setWrapText(true);
        keepHint.getStyleClass().add("hint");
        ComboBox<Integer> days = new ComboBox<>();
        days.setId("retentionCombo");
        for (int d : RETENTION) {
            days.getItems().add(d);
        }
        Integer limit = context.prefs().retentionDaysProperty().get();
        if (!days.getItems().contains(limit)) {
            days.getItems().add(limit);
            FXCollections.sort(days.getItems());
        }
        days.setValue(limit);
        days.setConverter(new LabelConverter<>(PrivacyPane::dayCount));
        // Later, because a question must not interrupt the box while it is still changing its value. An open list
        // follows the arrow keys, so the choice counts when it closes.
        days.setOnAction(e -> Platform.runLater(() -> applyLimit(context, days)));
        days.setOnHidden(e -> Platform.runLater(() -> applyLimit(context, days)));
        days.setAccessibleText("Delete entries older than");
        Label leftovers = new Label("If a file or an entry in it was ever damaged, Sinyal kept a copy in the data folder with "
                + "\".corrupt-\" in its name. Turning history off, clearing it and the age limit do not touch "
                + "those copies. \"Delete leftover files\" does, and it also deletes a history.json from before while history is not kept.");
        leftovers.setWrapText(true);
        leftovers.getStyleClass().add("hint");
        Label errors = new Label("If Sinyal runs into an unexpected error, it notes the time and the place in the program in the file "
                + "error.log in the data folder: never numbers, texts, names of providers, addresses or credentials. It keeps three "
                + "small files and sends them nowhere. You can delete them at any time.");
        errors.setId("errorLogHint");
        errors.setWrapText(true);
        errors.getStyleClass().add("hint");
        Label retentionLabel = new Label("Delete entries older than");
        retentionLabel.setLabelFor(days);
        HBox retention = new HBox(10, retentionLabel, days);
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
        getChildren().addAll(title, keep, keepHint, retention, data);
        context.dataFolder().ifPresent(folder -> getChildren().add(new DataFolderRow(context, folder)));
        getChildren().addAll(leftovers, errors,
                new Banner(Banner.Tone.INFO, "Credentials",
                        "Passwords and tokens you type are kept in memory for this session only and are never written to disk, "
                                + "logs or history. You can also point a field at an environment variable instead. Forgetting drops "
                                + "what you typed, saved or not, trusted servers and approvals, and turns live sending off. It cannot "
                                + "remove an environment variable: the system keeps it readable until you unset it."),
                forget);
    }

    /** A shorter limit deletes at once, so it asks when saved entries would go. */
    private void applyLimit(AppContext context, ComboBox<Integer> days) {
        int current = context.prefs().retentionDaysProperty().get();
        int wanted = days.getValue();
        if (asking || days.isShowing() || wanted == current) {
            return;
        }
        long gone = wanted < current ? context.history().savedOlderThan(wanted) : 0;
        asking = true; // the open question still runs what was queued behind it, such as a second key press
        if (gone == 0 || context.dialogs().confirm(days, "Delete older history?",
                gone + (gone == 1 ? " saved entry is" : " saved entries are") + " older than " + dayCount(wanted)
                        + " and will be deleted from this device. This cannot be undone.", "Delete older entries")) {
            context.prefs().setRetentionDays(wanted);
        }
        asking = false;
        days.setValue(context.prefs().retentionDaysProperty().get());
    }

    private static String dayCount(int days) {
        return days + (days == 1 ? " day" : " days");
    }
}
