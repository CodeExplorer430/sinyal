package io.github.codeexplorer430.sinyal.config;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;

/** Non-secret user preferences. History is session-only until the user opts in. */
public final class Preferences {

    public static final int MIN_RETENTION_DAYS = 1;
    public static final int MAX_RETENTION_DAYS = 365;
    public static final int DEFAULT_RETENTION_DAYS = 30;

    private final ObjectProperty<Theme> theme = new SimpleObjectProperty<>(Theme.LIGHT);
    private final ObjectProperty<MotionPreference> motion = new SimpleObjectProperty<>(MotionPreference.AUTO);
    private final BooleanProperty persistHistory = new SimpleBooleanProperty(false);
    private final IntegerProperty retentionDays = new SimpleIntegerProperty(DEFAULT_RETENTION_DAYS);
    private final BooleanProperty largeText = new SimpleBooleanProperty(false);
    private final ObjectProperty<WindowState> window = new SimpleObjectProperty<>();
    private final BooleanProperty menuCollapsed = new SimpleBooleanProperty(false);

    public ObjectProperty<Theme> themeProperty() {
        return theme;
    }

    public ObjectProperty<MotionPreference> motionProperty() {
        return motion;
    }

    /** Opt-in: minimized history records are kept on disk between sessions. */
    public BooleanProperty persistHistoryProperty() {
        return persistHistory;
    }

    public IntegerProperty retentionDaysProperty() {
        return retentionDays;
    }

    public BooleanProperty largeTextProperty() {
        return largeText;
    }

    /** Null until the window was open once. This and the menu are written when Sinyal ends, not with every change. */
    public ObjectProperty<WindowState> windowProperty() {
        return window;
    }

    public BooleanProperty menuCollapsedProperty() {
        return menuCollapsed;
    }

    public void setRetentionDays(int days) {
        retentionDays.set(Math.max(MIN_RETENTION_DAYS, Math.min(MAX_RETENTION_DAYS, days)));
    }

    /** Appearance only. What happens to saved history is decided on the Privacy tab, never by a reset. */
    public void resetAppearance() {
        theme.set(Theme.LIGHT);
        motion.set(MotionPreference.AUTO);
        largeText.set(false);
    }
}
