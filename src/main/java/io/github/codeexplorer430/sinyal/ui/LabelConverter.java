package io.github.codeexplorer430.sinyal.ui;

import java.util.function.Function;
import javafx.util.StringConverter;

/** Shows enum values by their label in combo boxes. */
public final class LabelConverter<T> extends StringConverter<T> {

    private final Function<T, String> label;

    public LabelConverter(Function<T, String> label) {
        this.label = label;
    }

    @Override
    public String toString(T value) {
        return value == null ? "" : label.apply(value);
    }

    @Override
    public T fromString(String text) {
        throw new UnsupportedOperationException("Choice lists are not editable");
    }
}
