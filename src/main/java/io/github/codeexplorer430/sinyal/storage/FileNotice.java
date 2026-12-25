package io.github.codeexplorer430.sinyal.storage;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;

/**
 * What the user should know about one file. What was found when it was read stays until it is dismissed. That the last
 * save failed goes when a later one works, and comes back with the next failure even if it was dismissed.
 */
public final class FileNotice {

    private final ReadOnlyStringWrapper text = new ReadOnlyStringWrapper("");
    private String found = "";
    private String failure = "";

    public ReadOnlyStringProperty textProperty() {
        return text.getReadOnlyProperty();
    }

    public void found(String what) {
        found = what;
        show();
    }

    public void failed(String what) {
        failure = what;
        show();
    }

    public void saved() {
        failed("");
    }

    public void dismiss() {
        found = "";
        failed("");
    }

    private void show() {
        text.set(found.contains(failure) ? found : (failure + " " + found).strip()); // a protected file may have said it already
    }
}
