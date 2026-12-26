package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.config.MotionPreference;
import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Appearance: theme, motion and text size. Changes apply at once and are saved. */
public final class AppearancePane extends VBox {

    public AppearancePane(AppContext context) {
        super(10);
        Label themeTitle = new Label("Theme");
        themeTitle.getStyleClass().add("section-title");
        ToggleGroup group = new ToggleGroup();
        HBox themes = new HBox(18);
        for (Theme theme : Theme.values()) {
            RadioButton radio = new RadioButton(theme.label());
            radio.setId("theme-" + theme.name().toLowerCase(java.util.Locale.ROOT));
            radio.setToggleGroup(group);
            radio.setSelected(context.prefs().themeProperty().get() == theme);
            radio.setOnAction(e -> context.prefs().themeProperty().set(theme));
            themes.getChildren().add(radio);
        }
        context.prefs().themeProperty().addListener((o, a, b) -> group.getToggles().forEach(t -> t.setSelected(
                ((RadioButton) t).getText().equals(b.label()))));
        Label themeHint = new Label("Classic is flat and high contrast, with square corners and no gradients.");
        themeHint.getStyleClass().add("hint");

        Label motionTitle = new Label("Motion");
        motionTitle.getStyleClass().add("section-title");
        ComboBox<MotionPreference> motion = new ComboBox<>();
        motion.setId("motionCombo");
        motion.getItems().setAll(MotionPreference.values());
        motion.setConverter(new io.github.codeexplorer430.sinyal.ui.LabelConverter<>(MotionPreference::label));
        motion.valueProperty().bindBidirectional(context.prefs().motionProperty());
        motion.setAccessibleText("Motion");
        motionTitle.setLabelFor(motion);
        Label motionHint = new Label("Reduced turns off page and menu animations. \"Environment variable\" shows them unless "
                + "SINYAL_REDUCED_MOTION=1 was set before Sinyal started. Sinyal cannot read the setting of your system.");
        motionHint.setWrapText(true);
        motionHint.getStyleClass().add("hint");

        Label textTitle = new Label("Text size");
        textTitle.getStyleClass().add("section-title");
        CheckBox large = new CheckBox("Larger text");
        large.setId("largeTextCheck");
        large.selectedProperty().bindBidirectional(context.prefs().largeTextProperty());
        getChildren().addAll(themeTitle, themes, themeHint, motionTitle, motion, motionHint, textTitle, large);
    }
}
