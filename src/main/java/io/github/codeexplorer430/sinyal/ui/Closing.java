package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.domain.SendOutcome;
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

    private static final String WAIT = "Close after the answer";
    private static final String NOW = "Close now";
    private static final String NOTICE = "Closing soon";

    private final Dialogs dialogs;
    private final Notices notices;
    private final Runnable showResult;
    private final CurrentSend send;
    private final BooleanSupplier savesHistory;
    private final OrderedWriter writer;
    private final Map<String, Supplier<String>> edits = new LinkedHashMap<>();
    private final Set<String> onlyInMemory = new TreeSet<>();
    private boolean asking;

    /**
     * @param writer null in a window that keeps everything in memory only
     * @param showResult brings the result of the last send into view
     */
    Closing(Dialogs dialogs, Notices notices, CurrentSend send, BooleanSupplier savesHistory, OrderedWriter writer, Runnable showResult) {
        this.dialogs = dialogs;
        this.notices = notices;
        this.showResult = showResult;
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

    /**
     * @param close asks for closing again, once a send that is waited for has ended well
     * @return true when the window may close; false also while one of these questions is still on screen
     */
    boolean ready(Node anchor, Runnable close) {
        if (asking) {
            return false;
        }
        asking = true;
        try {
            return mayLeaveSend(anchor, close) && mayLoseChanges(anchor);
        } finally {
            asking = false;
        }
    }

    /** The send goes on behind the question; when it ends there, its result counts. */
    private boolean mayLeaveSend(Node anchor, Runnable close) {
        if (!send.isLive()) {
            return true;
        }
        int choice = dialogs.choose(anchor, "A message is being sent",
                "It may already be on its way and cannot be recalled.\n\n\"" + WAIT + "\" waits for the provider, usually a few seconds "
                        + "and at most about a minute. If the provider takes the message, Sinyal then closes by itself. If not, Sinyal "
                        + "stays open and shows you why.\n\n\"" + NOW + "\" does not wait. "
                        + (savesHistory.getAsBoolean() ? "History tries to keep the message as \"Not confirmed\", and you look up at your "
                                + "provider whether it was sent." : "History is not saved right now, so after a restart Sinyal may know "
                                + "nothing about this message.") + "\n\nCancel keeps Sinyal open.", WAIT, NOW);
        notices.set(NOTICE, ""); // the newest answer counts, also after an earlier "wait"
        if (choice == 0 && send.isLive()) {
            notices.set(NOTICE, "Sinyal waits for the provider and closes by itself when the message was taken. Dismiss this notice to "
                    + "keep Sinyal open.");
            send.whenDone(outcome -> ended(outcome, close));
            return false;
        }
        return choice == 1 || choice == 0 && endedWell(send.last());
    }

    private void ended(SendOutcome outcome, Runnable close) {
        boolean waiting = notices.shown().containsKey(NOTICE); // dismissing it means "stay"
        notices.set(NOTICE, "");
        if (waiting && endedWell(outcome)) {
            close.run();
        }
    }

    private boolean endedWell(SendOutcome outcome) {
        if (!outcome.isTaken()) {
            showResult.run();
        }
        return outcome.isTaken();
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
