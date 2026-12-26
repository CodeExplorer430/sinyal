package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.github.codeexplorer430.sinyal.config.Theme;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.net.HttpTransport;
import io.github.codeexplorer430.sinyal.provider.AndroidGateway;
import io.github.codeexplorer430.sinyal.provider.ConnectionTest;
import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderRegistry;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.provider.SecretStore;
import io.github.codeexplorer430.sinyal.provider.SimulatorGateway;
import io.github.codeexplorer430.sinyal.provider.SmsGateway;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;

/** A real window's worth of UI (scene only) with answerable dialogs and a counting simulator, for display-lane tests. */
final class UiFixture implements AutoCloseable {

    static final Instant NOW = Instant.parse("2026-12-23T04:00:00Z");

    /** Dialogs that answer from a script and remember what was asked. */
    static final class ScriptedDialogs implements Dialogs {
        final List<String> asked = new ArrayList<>();
        /** Full numbers a masked dialog could show on request. */
        final List<String> revealable = new ArrayList<>();
        boolean answer = true;
        /** What the file dialog answers; null: cancelled. */
        Path chosenFile;
        /** Runs while a question is open, after it was noted and before it is answered. */
        Runnable whileOpen = () -> { };

        @Override
        public boolean confirm(Node anchor, String title, String message, String actionLabel) {
            asked.add(title + " | " + actionLabel + " | " + message);
            whileOpen.run();
            return answer;
        }

        /** The label of the action to choose where there are several; the last one when it is not offered. */
        String pick = "";

        @Override
        public int choose(Node anchor, String title, String message, String... actions) {
            asked.add(title + " | " + String.join(" / ", actions) + " | " + message);
            whileOpen.run();
            int wanted = List.of(actions).indexOf(pick);
            return !answer ? -1 : wanted < 0 ? actions.length - 1 : wanted;
        }

        @Override
        public boolean confirmMasked(Node anchor, String title, String message, String actionLabel, String masked, String full) {
            revealable.add(full);
            return confirm(anchor, title, message, actionLabel);
        }

        @Override
        public void inform(Node anchor, String title, String message) {
            asked.add("INFO " + title + " | " + message);
        }

        @Override
        public java.util.Optional<Path> saveFile(Node anchor, String title, String suggestedName) {
            asked.add("FILE " + title + " | " + suggestedName);
            return java.util.Optional.ofNullable(chosenFile);
        }

        @Override
        public void openFolder(Path folder, Runnable onFailure) {
            asked.add("OPEN " + folder);
            if (!answer) {
                onFailure.run();
            }
        }
    }

    final AtomicInteger simulatorCalls = new AtomicInteger();
    /** Calls that reached the (fake) Twilio gateway; only counted after a test sets {@code allowLive}. */
    final AtomicInteger liveCalls = new AtomicInteger();
    volatile boolean allowLive;
    /** What the simulator does; tests may hold it. */
    volatile SmsGateway simulator = new SimulatorGateway();
    final ScriptedDialogs dialogs = new ScriptedDialogs();
    /** Every environment variable name the app asked for. */
    final List<String> envLookups = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Synthetic environment variables; empty unless a test fills it. */
    final Map<String, String> environment = new java.util.concurrent.ConcurrentHashMap<>();
    final SecretStore secrets = new SecretStore(n -> {
        envLookups.add(n);
        return environment.get(n);
    });
    /** What the fake providers answer once a test sets {@code allowLive}. */
    volatile SmsGateway live = request -> new io.github.codeexplorer430.sinyal.domain.SendOutcome(DeliveryStatus.ACCEPTED, "fake");
    /** The app's clock; tests may move it. */
    volatile Instant now = NOW;
    final AppContext context;
    Scene scene;

    UiFixture(Path dataDir) throws Exception {
        this(dataDir, false);
    }

    /** {@code realDialogs}: use the production {@link FxDialogs} (JavaFX Alert) instead of the scripted answers. */
    UiFixture(Path dataDir, boolean realDialogs) throws Exception {
        this(dataDir, realDialogs, null);
    }

    /** {@code http}: also offer the production Android gateway and connection test over this double or loopback transport; null: neither. */
    UiFixture(Path dataDir, boolean realDialogs, HttpTransport http) throws Exception {
        // Providers other than the simulator are fakes that refuse any call unless a test allows it: no provider is ever reached.
        SmsGateway fake = request -> {
            if (!allowLive) {
                throw new AssertionError("a provider gateway was reached from a UI test");
            }
            liveCalls.incrementAndGet();
            return live.send(request);
        };
        Map<ProviderType, SmsGateway> gateways = new HashMap<>(Map.of(
                ProviderType.SIMULATOR, request -> {
                    simulatorCalls.incrementAndGet();
                    return simulator.send(request);
                },
                ProviderType.TWILIO, fake, ProviderType.VONAGE, fake));
        if (http != null) {
            gateways.put(ProviderType.ANDROID_GATEWAY, new AndroidGateway(http, secrets));
        }
        ProviderRegistry registry = new ProviderRegistry(gateways, http == null ? null : new ConnectionTest(http, secrets));
        FxSupport.requireDisplay();
        context = FxSupport.onFx(() -> new AppContext(dataDir, clock(), registry, secrets,
                realDialogs ? new FxDialogs() : dialogs));
    }

    /** A Twilio profile with valid, synthetic settings. {@link #arm} adds the credential. FX thread. */
    ProviderProfile twilio(String alias) {
        var added = context.profiles().add(ProviderType.TWILIO, alias).value();
        var p = new ProviderProfile(added.id(), added.alias(), added.type(),
                Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006"));
        context.profiles().replace(p);
        return p;
    }

    /** Turns live sending on for the profile in use, after filling in synthetic credentials it still lacks. FX thread. */
    void arm(ProviderProfile p) {
        for (ProviderField field : ProviderSchema.fields(p.type())) {
            if (field.secret() && !secrets.isPresent(p, field)) {
                secrets.put(p.id(), field.key(), "synthetic".toCharArray());
            }
        }
        context.liveMode().arm(p);
    }

    private Clock clock() {
        return new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
    }

    /** Opens Settings on one tab, by title. */
    void settings(String tab) throws Exception {
        go(Destination.SETTINGS);
        FxSupport.runFx(() -> {
            var tabs = ((javafx.scene.control.TabPane) scene.getRoot().lookup(".tab-pane"));
            tabs.getSelectionModel().select(tabs.getTabs().stream().filter(t -> t.getText().equals(tab)).findFirst().orElseThrow());
        });
    }

    UiFixture show(int width, int height) throws Exception {
        FxSupport.runFx(() -> {
            context.prefs().motionProperty().set(io.github.codeexplorer430.sinyal.config.MotionPreference.REDUCED); // no mid-fade frames
            Parent root = MainView.load(context);
            scene = new Scene(root, width, height);
            context.theme().install(scene);
        });
        return this;
    }

    void go(Destination destination) throws Exception {
        FxSupport.runFx(() -> {
            context.destinationProperty().set(destination);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
    }

    void theme(Theme theme) throws Exception {
        FxSupport.runFx(() -> {
            context.prefs().themeProperty().set(theme);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });
    }

    @SuppressWarnings("unchecked")
    <T extends Node> T node(String id) throws Exception {
        return FxSupport.onFx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            Node found = scene.getRoot().lookup("#" + id);
            assertNotNull(found, "no node with id " + id);
            return (T) found;
        });
    }

    /** Like {@link #node} but reads on the FX thread's behalf without waiting, for use inside runLater. */
    Node node0(String id) {
        return scene.getRoot().lookup("#" + id);
    }

    boolean has(String id) throws Exception {
        return FxSupport.onFx(() -> scene.getRoot().lookup("#" + id) != null);
    }

    void click(String id) throws Exception {
        FxSupport.runFx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            ((ButtonBase) scene.getRoot().lookup("#" + id)).fire();
        });
    }

    /** Synthetic profiles and history for screenshots. */
    void seed() throws Exception {
        FxSupport.runFx(() -> {
            context.templates().add("Running late", "Medyo male-late ako, 15 minutes pa. Sorry!");
            context.templates().add("Lab done", "Kumusta! Tapos na ang first Java lab ko.");
            context.templates().add("Pickup", "I'll pick you up at 6 PM at the gate.");
            var twilio = context.profiles().add(ProviderType.TWILIO, "Twilio (trial)").value();
            context.profiles().replace(new ProviderProfile(twilio.id(), twilio.alias(), twilio.type(),
                    Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006")));
            var phone = context.profiles().add(ProviderType.ANDROID_GATEWAY, "My phone (LAN)").value();
            context.profiles().replace(new ProviderProfile(phone.id(), phone.alias(), phone.type(),
                    Map.of("baseUrl", "https://192.168.1.20:8080", "username", "sinyal")));
            DeliveryStatus[] sim = {DeliveryStatus.SIMULATED, DeliveryStatus.SIMULATED, DeliveryStatus.REJECTED,
                DeliveryStatus.SIMULATED, DeliveryStatus.UNKNOWN};
            for (int i = 0; i < sim.length; i++) {
                context.history().record(NOW.minusSeconds(3600L * (i * 9 + 1)), "Local simulator", ProviderType.SIMULATOR,
                        "+63•••••••567", 1, sim[i]);
            }
            context.history().record(NOW.minusSeconds(86400L * 2), "My phone (LAN)", ProviderType.ANDROID_GATEWAY, "+63•••••••890", 1,
                    DeliveryStatus.ACCEPTED);
            context.history().record(NOW.minusSeconds(86400L * 3), "Twilio (trial)", ProviderType.TWILIO, "+1•••••••006", 2,
                    DeliveryStatus.REJECTED);
            context.history().record(NOW.minusSeconds(86400L * 5), "Twilio (trial)", ProviderType.TWILIO, "+63•••••••222", 1,
                    DeliveryStatus.UNKNOWN);
        });
    }

    @Override
    public void close() {
        if (context != null) {
            try {
                FxSupport.runFx(context::close); // where the app closes it, so a send that ends just now cannot interfere
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
