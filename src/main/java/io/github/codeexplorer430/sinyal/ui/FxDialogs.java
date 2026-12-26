package io.github.codeexplorer430.sinyal.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** Real dialogs: themed like the owner window, Cancel focused, focus restored afterwards. */
final class FxDialogs implements Dialogs {

    @Override
    public boolean confirm(Node anchor, String title, String message, String actionLabel) {
        return ask(anchor, title, message, null, actionLabel) == 0;
    }

    @Override
    public boolean confirmMasked(Node anchor, String title, String message, String actionLabel, String masked, String full) {
        Label text = new Label(message);
        text.setId("confirmText");
        text.setWrapText(true);
        text.setMinHeight(Region.USE_PREF_SIZE);
        CheckBox reveal = new CheckBox("Show full number");
        reveal.setId("revealNumber");
        reveal.setOnAction(e -> text.setText(reveal.isSelected() ? message.replace(masked, full) : message));
        VBox content = new VBox(12, text, reveal);
        content.setPrefWidth(480); // as wide as the other dialogs; the text wraps
        return ask(anchor, title, message, content, actionLabel) == 0;
    }

    @Override
    public int choose(Node anchor, String title, String message, String... actions) {
        return ask(anchor, title, message, null, actions);
    }

    private static int ask(Node anchor, String title, String message, Node content, String... labels) {
        List<ButtonType> actions = Stream.of(labels).map(label -> new ButtonType(label, ButtonData.OK_DONE)).toList();
        ButtonType cancel = new ButtonType("Cancel", ButtonData.CANCEL_CLOSE);
        Alert alert = build(anchor, Alert.AlertType.CONFIRMATION, title, message,
                Stream.concat(actions.stream(), Stream.of(cancel)).toArray(ButtonType[]::new));
        if (content != null) {
            alert.getDialogPane().setContent(content);
        }
        // Enter must never confirm a live or destructive action: Cancel is the default and the focused button.
        Button cancelButton = (Button) alert.getDialogPane().lookupButton(cancel);
        actions.forEach(action -> ((Button) alert.getDialogPane().lookupButton(action)).setDefaultButton(false));
        cancelButton.setDefaultButton(true);
        alert.setOnShown(e -> cancelButton.requestFocus());
        return show(anchor, alert).map(actions::indexOf).orElse(-1);
    }

    @Override
    public void inform(Node anchor, String title, String message) {
        show(anchor, build(anchor, Alert.AlertType.INFORMATION, title, message, ButtonType.OK));
    }

    @Override
    public Optional<Path> saveFile(Node anchor, String title, String suggestedName) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialFileName(suggestedName);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        return Optional.ofNullable(chooser.showSaveDialog(anchor.getScene().getWindow())).map(File::toPath);
    }

    @Override
    public void openFolder(Path folder, Runnable onFailure) {
        String os = System.getProperty("os.name");
        boolean windows = os.startsWith("Windows");
        // Not HostServices: it opens a folder in the same way, but tells nobody when that fails.
        start(List.of(windows ? "explorer.exe" : os.startsWith("Mac") ? "open" : "xdg-open", folder.toString()),
                !windows, onFailure); // Explorer always ends with 1
    }

    static void start(List<String> command, boolean endMatters, Runnable onFailure) {
        ProcessBuilder builder = new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().keySet().removeIf(name -> name.startsWith("SINYAL_")); // credentials are nobody else's business
        try {
            builder.start().onExit().thenAccept(ended -> {
                if (endMatters && ended.exitValue() != 0) {
                    Platform.runLater(onFailure);
                }
            });
        } catch (IOException e) {
            onFailure.run();
        }
    }

    private static Alert build(Node anchor, Alert.AlertType type, String title, String message, ButtonType... buttons) {
        Alert alert = new Alert(type, message, buttons);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setGraphic(null);
        alert.getDialogPane().setMinWidth(480);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        alert.getDialogPane().getButtonTypes().forEach(t -> {
            Node button = alert.getDialogPane().lookupButton(t);
            if (button instanceof Region region) {
                region.setMinWidth(Region.USE_PREF_SIZE);
                javafx.scene.control.ButtonBar.setButtonUniformSize(button, false); // long labels like "Send for real" stay whole
            }
        });
        if (anchor.getScene() != null) {
            alert.initOwner(anchor.getScene().getWindow());
            alert.getDialogPane().getStylesheets().setAll(anchor.getScene().getStylesheets());
            alert.getDialogPane().getStyleClass().addAll(anchor.getScene().getRoot().getStyleClass());
        }
        return alert;
    }

    private static Optional<ButtonType> show(Node anchor, Alert alert) {
        Node focused = anchor.getScene() == null ? null : anchor.getScene().getFocusOwner();
        var result = alert.showAndWait();
        if (focused != null) {
            focused.requestFocus();
        }
        return result;
    }
}
