package io.github.codeexplorer430.sinyal.ui;

import java.util.LinkedHashMap;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableMap;

/** What was not saved, not loaded or not possible in this session: one text per subject, so a newer one replaces the older. */
final class Notices {

    private final ObservableMap<String, String> shown = FXCollections.observableMap(new LinkedHashMap<>());

    /** Subject to text, oldest first. */
    ObservableMap<String, String> shown() {
        return shown;
    }

    void set(String subject, String text) {
        if (text.isEmpty()) {
            shown.remove(subject);
        } else {
            shown.put(subject, text);
        }
    }

    /** Shows this text whenever it changes. A dismissed one stays away until there is something else to say. */
    void follow(String subject, ReadOnlyStringProperty source) {
        source.addListener((o, a, text) -> set(subject, text));
        set(subject, source.get());
    }

    void dismiss(String subject) {
        shown.remove(subject);
    }
}
