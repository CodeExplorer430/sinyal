package io.github.codeexplorer430.sinyal.ui.components;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Inline message with icon, bold title and body. Tone is also spelled out in the icon, not only the colour. */
public final class Banner extends HBox {

    /** What the banner is telling you. */
    public enum Tone {
        INFO("info", Icons.INFO, "muted"),
        OK("ok", Icons.CHECK, "ok"),
        WARN("warn", Icons.ALERT, "warn"),
        DANGER("danger", Icons.ALERT, "danger");

        private final String style;
        private final Icons icon;
        private final String iconStyle;

        Tone(String style, Icons icon, String iconStyle) {
            this.style = style;
            this.icon = icon;
            this.iconStyle = iconStyle;
        }

        public Node icon() {
            return icon.node(18, iconStyle);
        }
    }

    private final VBox text = new VBox(2);
    private final Label title = new Label();
    private final Label body = new Label();

    public Banner(Tone tone, String titleText, String bodyText) {
        getStyleClass().addAll("banner", tone.style);
        title.getStyleClass().add("banner-title");
        title.setWrapText(true);
        body.setWrapText(true);
        text.getChildren().add(title);
        HBox.setHgrow(text, Priority.ALWAYS);
        getChildren().addAll(tone.icon(), text);
        set(titleText, bodyText);
    }

    /** Adds a button that copies title and text, so that they can be passed on. */
    public Banner copyable() {
        Button copy = new Button("Copy");
        copy.setId("copyBannerButton");
        copy.setMinWidth(USE_PREF_SIZE);
        copy.setOnAction(e -> {
            Copying.text((title.getText() + "\n" + body.getText()).strip());
            copy.setText("Copied");
        });
        getChildren().add(copy);
        return this;
    }

    public void set(String titleText, String bodyText) {
        title.setText(titleText);
        title.setVisible(!titleText.isEmpty());
        title.setManaged(!titleText.isEmpty());
        body.setText(bodyText);
        text.getChildren().remove(body);
        if (!bodyText.isEmpty()) {
            text.getChildren().add(body);
        }
        setAccessibleText((titleText + ". " + bodyText).strip());
    }
}
