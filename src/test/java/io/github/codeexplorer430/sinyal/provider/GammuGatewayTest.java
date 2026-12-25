package io.github.codeexplorer430.sinyal.provider;

import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.BODY;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.profile;
import static io.github.codeexplorer430.sinyal.provider.GatewayFixtures.request;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.net.ProcessResult;
import io.github.codeexplorer430.sinyal.net.ProcessRunner;
import io.github.codeexplorer430.sinyal.net.ProcessTrust;
import io.github.codeexplorer430.sinyal.net.TestPermissions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Gammu is driven through a fake process runner: no modem, no SMSD, no process is ever started. */
class GammuGatewayTest {

    private static final class FakeRunner implements ProcessRunner {
        final List<List<String>> commands = new ArrayList<>();
        byte[] stdin;
        Duration timeout;
        Map<String, String> env;
        private final ProcessResult result;
        private final IOException failure;

        FakeRunner(ProcessResult result) {
            this.result = result;
            this.failure = null;
        }

        FakeRunner(IOException failure) {
            this.result = null;
            this.failure = failure;
        }

        @Override
        public ProcessResult run(List<String> command, Map<String, String> environment, byte[] in, Duration timeout)
                throws IOException {
            commands.add(command);
            stdin = in;
            this.timeout = timeout;
            env = environment;
            if (failure != null) {
                throw failure;
            }
            return result;
        }
    }

    @TempDir Path dir;
    private Path exe;
    private Path cfg;
    private ProviderProfile profile;
    private SecretStore secrets;

    @BeforeEach
    void files() throws IOException {
        exe = dir.resolve("gammu-smsd-inject");
        Files.writeString(exe, "#!/bin/sh\n");
        TestPermissions.set(exe, "rwx------");
        cfg = dir.resolve("smsdrc");
        Files.writeString(cfg, "[smsd]\n");
        TestPermissions.set(cfg, "rw-------");
        TestPermissions.set(dir, "rwx------");
        profile = profile(ProviderType.GAMMU, Map.of("executable", exe.toString(), "config", cfg.toString(), "timeoutSeconds", "5"));
        secrets = new SecretStore(n -> null);
    }

    private GammuGateway gateway(ProcessRunner runner, boolean approved) throws Exception {
        if (approved) {
            secrets.processTrust().approve(profile.id(), exe.toString(), cfg.toString());
        }
        return new GammuGateway(runner, secrets.processTrust());
    }

    @Test
    void buildsAFixedArgumentListAndSendsTheBodyOnStdin() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 42\n", true));
        var out = gateway(runner, true).send(request(profile));
        assertEquals(DeliveryStatus.QUEUED, out.status());
        assertEquals(List.of(exe.toRealPath().toString(), "-c", cfg.toRealPath().toString(), "TEXT", "+639171234567",
                "-len", "400"), runner.commands.get(0), "PROV-01: without -len Gammu before 1.45.0 cuts a long text to one part");
        assertEquals(BODY, new String(runner.stdin, java.nio.charset.StandardCharsets.UTF_8));
        assertFalse(String.join(" ", runner.commands.get(0)).contains(BODY), "body must not be on the command line");
        assertEquals(Map.of("LC_ALL", "C.UTF-8"), runner.env, "the child gets one fixed variable and nothing else");
        assertFalse(out.summary().contains("42"));
    }

    @Test
    void unicodeAddsTheUnicodeFlag() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        gateway(runner, true).send(request(profile, "Kumusta 😀"));
        List<String> command = runner.commands.get(0);
        assertEquals(List.of("-len", "400", "-unicode"), command.subList(command.size() - 3, command.size()));
    }

    @Test
    void nothingRunsUntilTheOperatorApprovedTheCommand() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        var out = gateway(runner, false).send(request(profile));
        assertEquals(DeliveryStatus.UNAVAILABLE, out.status());
        assertTrue(out.detail().contains("approve"), out.detail());
        assertTrue(runner.commands.isEmpty());
    }

    @Test
    void aSwappedOrEditedCommandFailsClosed() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        GammuGateway gateway = gateway(runner, true);
        Files.writeString(exe, "#!/bin/sh\necho swapped\n");
        assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(profile)).status(), "content changed");
        assertTrue(runner.commands.isEmpty());
        ProviderProfile other = profile(ProviderType.GAMMU, Map.of("executable", exe.toString(), "config", dir.resolve("other").toString()));
        assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(other)).status(), "another profile has no approval");
    }

    /** TEST-05: "Forget credentials" ends the approval as well. */
    @Test
    void forgettingTheCredentialsAlsoForgetsTheApproval() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        GammuGateway gateway = gateway(runner, true);
        secrets.clearAll();
        assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(profile)).status());
        assertTrue(runner.commands.isEmpty());
    }

    @Test
    void removingTheProfileAlsoForgetsTheApproval() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        GammuGateway gateway = gateway(runner, true);
        secrets.clearProfile(profile.id());
        assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(profile)).status());
        assertTrue(runner.commands.isEmpty());
    }

    /** TEST-06: exit 0 and "Written message" prove nothing when Gammu stopped reading before the end of the text. */
    @Test
    void aTextThatWasOnlyPartlyHandedOverIsUnknown() throws Exception {
        assertEquals(DeliveryStatus.UNKNOWN, status(new FakeRunner(new ProcessResult(0, "Written message with ID 1", false))));
    }

    /** TEST-06: a settings file can hold any number; the only send slot is never blocked for longer than a minute. */
    @Test
    void theTimeLimitIsNeverAboveOneMinute() throws Exception {
        profile = profile(ProviderType.GAMMU, Map.of("executable", exe.toString(), "config", cfg.toString(), "timeoutSeconds", "6000"));
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        gateway(runner, true).send(request(profile));
        assertEquals(Duration.ofSeconds(60), runner.timeout);
    }

    /** B2-10: approval is refused, and an approval given earlier does not help either. */
    @Test
    void nothingRunsWhenTheConfigOwnerIsNotTheVerifiedAccount() throws Exception {
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        GammuGateway gateway = gateway(runner, true);
        String account = System.getProperty("user.name");
        try {
            System.setProperty("user.name", "sinyal-no-such-account");
            assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(profile)).status(), "approved earlier");
            secrets.processTrust().revokeAll();
            assertThrows(ProcessTrust.Untrusted.class, () -> gateway(runner, true), "approval");
            assertEquals(DeliveryStatus.UNAVAILABLE, gateway.send(request(profile)).status(), "not approved");
        } finally {
            System.setProperty("user.name", account);
        }
        assertTrue(runner.commands.isEmpty());
    }

    @Test
    void shellMetacharactersInPathsAreRefusedAsPathsNotInterpreted() throws Exception {
        Path odd = dir.resolve("x; rm -rf ~");
        Files.writeString(odd, "[smsd]\n");
        TestPermissions.set(odd, "rw-------");
        profile = profile(ProviderType.GAMMU, Map.of("executable", exe.toString(), "config", odd.toString(), "timeoutSeconds", "5"));
        var runner = new FakeRunner(new ProcessResult(0, "Written message with ID 1", true));
        secrets.processTrust().approve(profile.id(), exe.toString(), odd.toString());
        new GammuGateway(runner, secrets.processTrust()).send(request(profile));
        assertEquals(odd.toRealPath().toString(), runner.commands.get(0).get(2)); // one argv element, never interpreted
    }

    private DeliveryStatus status(ProcessRunner runner) throws Exception {
        return gateway(runner, true).send(request(profile)).status();
    }

    /** SIN-04: "nothing was queued" needs both the exit code and Gammu's own text. */
    @Test
    void onlyAProvenRefusalIsRejected() throws Exception {
        assertEquals(DeliveryStatus.REJECTED, status(new FakeRunner(new ProcessResult(1, "Failed to create message: bad\n", true))));
        assertEquals(DeliveryStatus.REJECTED, status(new FakeRunner(new ProcessResult(2, "Failed to read config: x\n", true))));
    }

    @Test
    void everythingUnprovenAfterTheStartIsUnknown() throws Exception {
        Map<String, ProcessResult> unproven = Map.of(
                "zero without confirmation", new ProcessResult(0, "something else", true),
                "zero with a failure line", new ProcessResult(0, "Written message with ID 1\nFailed to inject message: x", true),
                "unexplained exit 1", new ProcessResult(1, "Cannot connect to database", true),
                "unexplained exit 2", new ProcessResult(2, "Cannot connect to database", true),
                "refusal text with a written line", new ProcessResult(1, "Written message with ID 1\nFailed to create message: x", true),
                "part of a multipart may be queued", new ProcessResult(3, "Failed to inject message: x", true),
                "killed", new ProcessResult(137, "", true));
        for (var e : unproven.entrySet()) {
            var out = gateway(new FakeRunner(e.getValue()), true).send(request(profile));
            assertEquals(DeliveryStatus.UNKNOWN, out.status(), e.getKey());
            assertEquals(Unconfirmed.UNCLEAR_ANSWER, out.why(), e.getKey());
            assertFalse(out.detail().contains("Nothing"), out.detail());
        }
    }

    @Test
    void aTimeoutOrInterruptionAfterTheStartIsUnknown() throws Exception {
        assertEquals(DeliveryStatus.UNKNOWN, status(new FakeRunner(new ProcessRunner.TimedOut())));
        assertEquals(DeliveryStatus.UNKNOWN, status(new FakeRunner(new IOException("Interrupted."))));
        assertEquals(Unconfirmed.NO_ANSWER, gateway(new FakeRunner(new ProcessRunner.TimedOut()), true).send(request(profile)).why());
    }

    @Test
    void outputIsNeverEchoedIntoTheOutcome() throws Exception {
        var out = gateway(new FakeRunner(new ProcessResult(1, "secret-modem-path +639171234567 " + BODY, true)), true)
                .send(request(profile));
        assertFalse(out.summary().contains("secret-modem-path") || out.summary().contains("0917") || out.summary().contains(BODY));
    }
}
