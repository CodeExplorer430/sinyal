package io.github.codeexplorer430.sinyal.ui;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableMap;

/** What was not saved, not loaded or not possible in this session: one text per subject, so a newer one replaces the older. */
final class Notices {

    private final ObservableMap<String, String> shown = FXCollections.observableMap(new LinkedHashMap<>());
    private final Map<String, Runnable> sources = new HashMap<>();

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

    /** @param dismiss empties the source, so that the same words can come again */
    void follow(String subject, ReadOnlyStringProperty source, Runnable dismiss) {
        sources.put(subject, dismiss);
        source.addListener((o, a, text) -> set(subject, text));
        set(subject, source.get());
    }

    void dismissNaming(String word) {
        List.copyOf(shown.keySet()).stream().filter(subject -> shown.get(subject).contains(word)).forEach(this::dismiss);
    }

    void dismiss(String subject) {
        sources.getOrDefault(subject, () -> shown.remove(subject)).run();
    }
}
