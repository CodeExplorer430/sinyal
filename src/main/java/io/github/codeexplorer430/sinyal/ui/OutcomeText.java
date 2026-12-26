package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import io.github.codeexplorer430.sinyal.ui.components.StatusChip;

/** The tone and the words for one result. A simulated one never speaks of a provider: nothing was contacted. */
record OutcomeText(Banner.Tone tone, String title, String body) {

    private static final String MAYBE = "The message may have been sent. ";

    static OutcomeText of(SendOutcome outcome, ProviderType provider) {
        boolean simulated = provider.isSimulated();
        Banner.Tone tone = switch (outcome.status()) {
            case ACCEPTED, QUEUED -> Banner.Tone.OK;
            case REJECTED -> Banner.Tone.DANGER;
            case UNAVAILABLE, UNKNOWN -> Banner.Tone.WARN;
            case SIMULATED, SUBMITTING -> Banner.Tone.INFO;
        };
        String advice = switch (outcome.status()) {
            case UNKNOWN -> " " + whereToLook(provider) + " Sinyal does not send it again by itself. Code: " + outcome.why().code();
            case UNAVAILABLE -> " Check the provider settings or connection.";
            case REJECTED -> " Check the number, the message and your provider settings.";
            default -> "";
        };
        return new OutcomeText(tone, StatusChip.text(outcome.status(), simulated), outcome.refusedHere() ? outcome.detail()
                : simulated ? "Nothing left this device." : (outcome.status() == DeliveryStatus.UNKNOWN ? MAYBE : "") + outcome.detail() + advice);
    }

    /** What to know and do about an entry in History, or "" when its result says enough. */
    static String followUp(HistoryEntry entry) {
        if (entry.status() != DeliveryStatus.UNKNOWN) {
            return "";
        }
        if (entry.simulated()) {
            return "A simulated timeout. Nothing left this device.";
        }
        return MAYBE + (entry.why() == null ? "" : entry.why().explanation() + " ") + whereToLook(entry.providerType())
                + (entry.why() == null ? "" : " Code: " + entry.why().code());
    }

    private static String whereToLook(ProviderType provider) {
        return "Before you send it again, look for it in " + switch (provider) {
            case TWILIO -> "the Twilio Console, under Monitor, Logs, Messaging.";
            case VONAGE -> "the Vonage API Dashboard, under Monitor, Logs, SMS API Logs.";
            case JASMIN -> "messages.log on your Jasmin server.";
            case ANDROID_GATEWAY -> "the message list of the SMS Gateway app on the phone.";
            case GAMMU -> "the outbox and sent folders of Gammu SMSD.";
            case SIMULATOR -> "History.";
        };
    }
}
