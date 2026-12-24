package io.github.codeexplorer430.sinyal.config;

/** A profile changed after a draft was started, so saving the draft would overwrite someone else's edit. */
public final class StaleDraftException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public StaleDraftException() {
        super("This profile changed after you started editing. Reload it and try again.");
    }
}
