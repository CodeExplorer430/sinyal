package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.storage.OrderedWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.scene.Node;

/** The questions before the window closes: one about a live send, then one that names everything that would be lost. */
final class Closing {

    private final Dialogs dialogs;
    private final CurrentSend send;
    private final BooleanSupplier savesHistory;
    private final OrderedWriter writer;
    private final Map<String, Supplier<String>> edits = new LinkedHashMap<>();
    private final Set<String> onlyInMemory = new TreeSet<>();
    private boolean asking;

    /** @param writer null in a window that keeps everything in memory only */
    Closing(Dialogs dialogs, CurrentSend send, BooleanSupplier savesHistory, OrderedWriter writer) {
        this.dialogs = dialogs;
        this.send = send;
        this.savesHistory = savesHistory;
        this.writer = writer;
    }

    /** @param what names the edits that were not saved, or says "" when there are none */
    void setUnsavedEdits(String page, Supplier<String> what) {
        edits.put(page, what);
    }

    /** Something was changed that this window cannot save. */
    void changedInMemory(String what) {
        onlyInMemory.add(what);
    }

    /** @return true when the window may close; false also while one of these questions is still on screen */
    boolean ready(Node anchor) {
        if (asking) {
            return false;
        }
        asking = true;
        try {
            return mayLeaveSend(anchor) && mayLoseChanges(anchor);
        } finally {
            asking = false;
        }
    }

    /** The send goes on behind the question; when it ends there, its result counts. */
    private boolean mayLeaveSend(Node anchor) {
        return !send.isLive() || dialogs.confirm(anchor, "A message is being sent",
                "It may already be on its way and cannot be recalled. If you quit now, Sinyal does not wait for the result. "
                        + (savesHistory.getAsBoolean() ? "History tries to keep it as \"Unknown outcome\"."
                                : "History is not saved right now, so after a restart Sinyal may know nothing about this send.")
                        + " Check your provider before you send it again. Cancel keeps Sinyal open.", "Quit anyway");
    }

    private boolean mayLoseChanges(Node anchor) {
        List<String> lost = new ArrayList<>();
        String open = edits.values().stream().map(Supplier::get).filter(s -> !s.isEmpty()).collect(Collectors.joining(" and "));
        if (!open.isEmpty()) {
            lost.add("You are still editing " + open + ". If you quit now, these edits are lost.");
        }
        // Gives waiting writes two seconds; failed ones get another try.
        List<String> unwritten = writer == null ? List.of() : writer.unsaved(Duration.ofSeconds(2));
        if (!unwritten.isEmpty()) {
            lost.add("Sinyal could not write " + String.join(", ", unwritten) + " to the data folder. If you quit now, the "
                    + "latest change to it is lost and the version saved before stays as it was.");
        }
        if (!onlyInMemory.isEmpty()) {
            lost.add("This window saves nothing. If you quit now, what you changed in " + String.join(" and ", onlyInMemory)
                    + " is lost.");
        }
        return lost.isEmpty() || dialogs.confirm(anchor, "Your latest changes are not saved",
                String.join("\n\n", lost) + "\n\nCancel keeps Sinyal open.", "Quit without saving");
    }
}
