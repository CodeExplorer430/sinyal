package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.config.BuildInfo;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.PhoneNumber;
import io.github.codeexplorer430.sinyal.domain.SegmentEstimator;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** SIN-05: production wiring of a build without the live capability, with a complete and valid provider profile. */
@Tag("display")
class SimulationOnlyBuildTest {

    @TempDir Path data;
    private final List<String> lookups = new CopyOnWriteArrayList<>();

    private AppContext create(boolean live) throws Exception {
        FxSupport.requireDisplay();
        return FxSupport.onFx(() -> AppContext.create(new BuildInfo(live, live ? "maintained" : "simulation", "test"), data, name -> {
            lookups.add(name);
            return "synthetic";
        }, new UiFixture.ScriptedDialogs(), new UnexpectedErrors()));
    }

    @Test
    void aValidProfileCannotBeArmedOrSentAndNoCredentialIsLookedUp() throws Exception {
        try (AppContext context = create(false)) {
            FxSupport.runFx(() -> {
                for (ProviderType type : ProviderType.values()) {
                    assertEquals(type.isSimulated(), context.registry().gateway(type).isPresent(), type + ": no transport exists");
                    assertTrue(context.registry().connectionTest().isEmpty(), "and nothing to test a connection with");
                }
                var added = context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
                ProviderProfile twilio = new ProviderProfile(added.id(), added.alias(), added.type(),
                        Map.of("accountSid", "AC" + "0".repeat(32), "from", "+15005550006", "authToken.useEnv", "true"));
                context.profiles().replace(twilio);
                context.selectProfile(twilio.id());
                assertThrows(IllegalStateException.class, () -> context.liveMode().arm(twilio));
                assertFalse(context.liveMode().isArmedFor(twilio));
                PhoneNumber to = PhoneNumber.parse("09171234567").value();
                context.liveMode().allowDestination(twilio, to.e164());
                SendRequest request = new SendRequest(to, "Hi", SegmentEstimator.estimate("Hi"), twilio, Instant.EPOCH);
                assertThrows(IllegalStateException.class, () -> context.liveMode().authorize(request));
                assertEquals(DeliveryStatus.UNAVAILABLE, context.sendService().sendNow(request).status());
                for (ProviderField field : ProviderSchema.fields(ProviderType.TWILIO)) {
                    assertTrue(!field.secret() || !context.secrets().isPresent(twilio, field));
                }
                assertTrue(context.notices().shown().containsKey("Simulation-only build"), "the operator is told");
            });
        }
        assertEquals(List.of(), lookups, "the environment is never read for credentials");
    }

    @Test
    void theMaintainedBuildHasEveryGatewayAndStillStartsDisarmed() throws Exception {
        try (AppContext context = create(true)) {
            FxSupport.runFx(() -> {
                for (ProviderType type : ProviderType.values()) {
                    assertTrue(context.registry().gateway(type).isPresent(), type.name());
                }
                assertTrue(context.liveMode().armedProfileIdProperty().get().isEmpty());
                assertTrue(context.profiles().selected().type().isSimulated());
            });
        }
    }

    @Test
    void theEnableButtonExplainsInsteadOfArming() throws Exception {
        UiFixture.ScriptedDialogs dialogs = new UiFixture.ScriptedDialogs();
        FxSupport.requireDisplay();
        AppContext context = FxSupport.onFx(() -> AppContext.create(new BuildInfo(false, "simulation", "test"), data, n -> null, dialogs, new UnexpectedErrors()));
        try (context) {
            FxSupport.runFx(() -> {
                var p = context.profiles().add(ProviderType.TWILIO, "Twilio test").value();
                context.selectProfile(p.id());
                assertFalse(LiveGate.arm(context, new javafx.scene.control.Label()));
                assertTrue(dialogs.asked.get(0).startsWith("INFO") && dialogs.asked.get(0).contains("simulation-only"), dialogs.asked.toString());
            });
        }
    }
}
