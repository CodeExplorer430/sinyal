package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.StatusChip;

/** The tone and the words for one result. A simulated one never speaks of a provider: nothing was contacted. */
record OutcomeText(Banner.Tone tone, String title, String body) {

    static OutcomeText of(SendOutcome outcome, boolean simulated) {
        Banner.Tone tone = switch (outcome.status()) {
            case ACCEPTED, QUEUED -> Banner.Tone.OK;
            case REJECTED -> Banner.Tone.DANGER;
            case UNAVAILABLE, UNKNOWN -> Banner.Tone.WARN;
            case SIMULATED, SUBMITTING -> Banner.Tone.INFO;
        };
        String advice = switch (outcome.status()) {
            case UNKNOWN -> " Check your provider before sending again; Sinyal will not retry for you.";
            case UNAVAILABLE -> " Check the provider settings or connection.";
            case REJECTED -> " Check the number, the message and your provider settings.";
            default -> "";
        };
        return new OutcomeText(tone, StatusChip.text(outcome.status(), simulated), outcome.refusedHere() ? outcome.detail()
                : simulated ? "Nothing left this device." : outcome.detail() + advice);
    }
}
