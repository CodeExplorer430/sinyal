package io.github.codeexplorer430.sinyal.ui.settings;

import io.github.codeexplorer430.sinyal.provider.ConnectionTest;
import io.github.codeexplorer430.sinyal.provider.ProfileCheck;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.ui.AppContext;
import io.github.codeexplorer430.sinyal.ui.components.Banner;
import java.util.List;
import javafx.concurrent.Task;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * "Test connection" for one saved profile (ADR 0021): asks first, contacts the provider once, and shows what came
 * back. It never arms live sending and keeps nothing. Providers without such a request show the reason instead.
 */
final class ConnectionTestRow extends VBox {

    private final AppContext context;
    private final ProviderProfile profile;
    private final Runnable onAnswer;
    private final Label status = new Label();
    private final Button test = new Button("Test connection…");
    private final VBox result = new VBox();
    private final String whyNot;
    private Task<ConnectionTest.Answer> running;
    private ConnectionTest.Answer answer;

    ConnectionTestRow(AppContext context, ProviderProfile profile, Runnable onAnswer) {
        super(6);
        this.context = context;
        this.profile = profile;
        this.onAnswer = onAnswer;
        String reason = ConnectionTest.whyNot(profile.type());
        whyNot = reason == null && context.registry().connectionTest().isEmpty()
                ? "This is a simulation-only build. It contacts no provider." : reason;
        Label title = new Label("Connection test");
        title.getStyleClass().add("field-label");
        status.setId("connectionTestStatus");
        status.getStyleClass().add("hint");
        status.setWrapText(true);
        getChildren().addAll(title, status);
        if (whyNot == null) {
            test.setId("testConnectionButton");
            test.setMinWidth(Region.USE_PREF_SIZE);
            test.setOnAction(e -> test());
            getChildren().addAll(test, result);
        }
        refresh(false);
    }

    void refresh(boolean dirty) {
        boolean sending = context.sendingProperty().get();
        status.setText(whyNot != null ? whyNot
                : running != null ? "Testing. The answer comes within 15 seconds or not at all."
                : dirty ? "Save or discard your changes first. The test uses the saved settings."
                : sending ? "Wait until the send is finished."
                : "Asks the provider once whether it accepts the credentials. Sends no message.");
        test.setDisable(dirty || sending); // not while testing: that would move the focus away
    }

    /** The last answer for these settings and credentials, or null. */
    ConnectionTest.Answer answer() {
        return answer;
    }

    /** The credentials are gone, so an answer about them, also one still on its way, means nothing. */
    void forget() {
        running = null;
        answer = null;
        result.getChildren().clear();
    }

    private void test() {
        if (running != null) {
            return;
        }
        int revision = context.profiles().revisionOf(profile.id());
        List<String> problems = ProfileCheck.problems(profile, context.secrets());
        if (!problems.isEmpty()) {
            show(Banner.Tone.WARN, "Fix these first", String.join("\n", problems));
            return;
        }
        if (!context.dialogs().confirm(test, "Contact the provider?", ConnectionTest.question(profile), "Test connection")) {
            return;
        }
        Task<ConnectionTest.Answer> started;
        try {
            started = context.sendService().testConnection(profile);
        } catch (IllegalStateException e) {
            show(Banner.Tone.WARN, "Not now", e.getMessage());
            return;
        }
        forget();
        running = started;
        started.setOnSucceeded(e -> finish(started, revision));
        started.setOnFailed(e -> finish(started, revision));
        refresh(false);
    }

    private void finish(Task<ConnectionTest.Answer> ended, int revision) {
        if (running != ended) {
            return;
        }
        running = null;
        ConnectionTest.Answer value = ended.getValue();
        if (context.profiles().revisionOf(profile.id()) != revision) {
            context.toast(Banner.Tone.WARN, "\"" + profile.alias() + "\" changed during the connection test, so the result was dropped.");
        } else if (value != null) {
            answer = value;
            Banner.Tone tone = value.accepted() ? Banner.Tone.OK : Banner.Tone.WARN;
            show(tone, value.title(), value.detail());
            context.toast(tone, "Connection test of " + profile.alias() + ": " + value.title());
        } else {
            show(Banner.Tone.WARN, "No usable answer", "The test did not end normally. This says nothing about the credentials.");
        }
        onAnswer.run();
    }

    private void show(Banner.Tone tone, String title, String text) {
        Banner banner = new Banner(tone, title, text);
        banner.setId("connectionTestBanner");
        result.getChildren().setAll(banner);
    }
}
