package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.ui.components.Banner;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Messaging: the fixed rules Sinyal applies to message text. Read-only because none of them is a preference. */
public final class MessagingPane extends VBox {

    public MessagingPane() {
        super(12);
        setId("messagingRules");
        Label title = new Label("How Sinyal counts and checks messages");
        title.getStyleClass().add("section-title");
        getChildren().addAll(title,
                new Banner(Banner.Tone.INFO, "One recipient, up to 160 characters",
                        "Sinyal sends one message to one person at a time. The 160 is Sinyal's own limit and counts characters, "
                                + "so a letter, a ^ and a simple emoji are one each. It never shortens or edits your text; "
                                + "if it is too long you are told, and nothing is sent."),
                new Banner(Banner.Tone.INFO, "Parts are counted in units, not characters",
                        "Plain text uses GSM-7: one part holds 160 units, or 153 per part when split. Most characters are one unit; "
                                + "^ { } [ ] ~ \\ | and € are two. So 81 of them are 162 units: two parts, although 81 characters are "
                                + "well under the limit.\n\nAny other character (emoji, many accents) switches the whole message to Unicode: "
                                + "70 units in one part, 67 per part when split. Most emoji are two units, so 36 of them are 72 units: two "
                                + "parts."),
                new Banner(Banner.Tone.WARN, "Part counts are estimates",
                        "Carriers and providers can count differently, and long messages may be billed as several SMS."),
                new Banner(Banner.Tone.INFO, "Numbers",
                        "Philippine mobile numbers (09171234567 or +639171234567) and international +numbers are accepted. Of the "
                                + "numbers that start with 08, only 0813, 0817 and 0895 to 0898 are mobile. An accepted number is not "
                                + "proof that it exists or can be reached. "
                                + "Spaces and hyphens are ignored."));
    }
}
