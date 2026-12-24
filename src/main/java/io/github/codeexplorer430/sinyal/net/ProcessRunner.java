package io.github.codeexplorer430.sinyal.net;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Runs one fixed command without a shell. Tests inject a fake. */
public interface ProcessRunner {

    /**
     * @throws NotStarted when the command never ran
     * @throws IOException on anything after it started, including interruption: its effect is unknown
     */
    ProcessResult run(List<String> command, Map<String, String> environment, byte[] stdin, Duration timeout)
            throws IOException;

    /** The command never ran: safe to report as "unavailable", not "unknown". */
    final class NotStarted extends IOException {
        private static final long serialVersionUID = 1L;

        public NotStarted() {
            super("The command could not be started.");
        }
    }

    /** The command started but did not finish in time: its effect is unknown. */
    final class TimedOut extends IOException {
        private static final long serialVersionUID = 1L;

        public TimedOut() {
            super("The command did not finish in time.");
        }
    }
}
