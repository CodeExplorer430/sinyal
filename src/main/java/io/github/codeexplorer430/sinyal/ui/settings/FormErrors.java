package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.provider.FieldProblem;
import io.github.codeexplorer430.sinyal.ui.components.Motion;
import io.github.codeexplorer430.sinyal.ui.components.Scrolling;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;

/** The {@link FieldError}s of one form, by field and in the order of the form. */
final class FormErrors {

    private final Map<String, Supplier<FieldError>> byKey = new LinkedHashMap<>();
    private final Motion motion;

    FormErrors(Motion motion) {
        this.motion = motion;
    }

    /** Forgets the fields: the form is built again. */
    void clear() {
        byKey.clear();
    }

    void put(String key, Supplier<FieldError> error) {
        byKey.put(key, error);
    }

    /** Marks the fields these problems belong to and clears all others. @return the first one, from the top */
    Optional<Control> mark(List<FieldProblem> problems) {
        Control first = null;
        for (var entry : byKey.entrySet()) {
            List<String> reasons = problems.stream().filter(p -> p.key().equals(entry.getKey())).map(FieldProblem::text).toList();
            FieldError error = entry.getValue().get();
            error.clear();
            if (!reasons.isEmpty()) {
                error.show(String.join(" ", reasons));
                first = first == null ? error.field() : first;
            }
        }
        return Optional.ofNullable(first);
    }

    /** Opens, scrolls and focuses, whatever the field is hidden behind. */
    void goTo(Control field) {
        var row = field.getParent().getChildrenUnmodifiable();
        for (Parent p = field.getParent(); p != null; p = p.getParent()) {
            if (p instanceof TitledPane pane) {
                pane.setAnimated(false); // the place of the field must be known now
                pane.setExpanded(true);
                pane.setAnimated(!motion.isReduced());
            } else if (p instanceof ScrollPane pane) {
                Scrolling.toTop(pane, row.get(row.indexOf(field) - 1)); // its name, or the hint above it
            }
        }
        field.requestFocus();
    }
}
