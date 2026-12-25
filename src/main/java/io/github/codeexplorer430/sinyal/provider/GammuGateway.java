package io.github.codeexplorer430.sinyal.provider;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.Encoding;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.SendRequest;
import io.github.codeexplorer430.sinyal.net.ProcessResult;
import io.github.codeexplorer430.sinyal.net.ProcessTrust;
import io.github.codeexplorer430.sinyal.net.ProcessRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gammu SMSD: runs {@code gammu-smsd-inject [-c config] TEXT <number> -len 400 [-unicode]} with the
 * message on stdin (never on the command line, never through a shell). The executable and config must be the
 * ones the operator approved this session ({@link ProcessTrust}), re-checked on every send. Success only means the message
 * was written to the SMSD outbox; the daemon sends it later, or not.
 */
public final class GammuGateway implements SmsGateway {

    private final ProcessRunner runner;
    private final ProcessTrust trust;

    public GammuGateway(ProcessRunner runner, ProcessTrust trust) {
        this.runner = runner;
        this.trust = trust;
    }

    @Override
    public SendOutcome send(SendRequest request) {
        var settings = request.profile().settings();
        String executable = settings.getOrDefault("executable", "").strip();
        String config = settings.getOrDefault("config", "").strip();
        if (executable.isEmpty() || executable.chars().anyMatch(Character::isISOControl)) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, "The command is not set. Nothing was sent.");
        }
        ProcessTrust.Resolved resolved;
        try {
            resolved = trust.verify(request.profile().id(), executable, config);
        } catch (ProcessTrust.Untrusted e) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, e.getMessage()
                    + " Open Settings, SMS providers, and approve it again. Nothing was sent.");
        }
        Duration timeout = Duration.ofSeconds(parseSeconds(settings.get("timeoutSeconds")));
        List<String> command = new ArrayList<>();
        command.add(resolved.executable().toString());
        if (resolved.config() != null) {
            command.add("-c");
            command.add(resolved.config().toString());
        }
        command.add("TEXT");
        command.add(request.recipient().e164());
        command.add("-len"); // without it Gammu before 1.45.0 cuts a long text to one part and still reports success
        command.add("400");
        if (request.estimate().encoding() == Encoding.UNICODE) {
            command.add("-unicode");
        }
        try {
            ProcessResult result = runner.run(command, Map.of("LC_ALL", "C.UTF-8"),
                    request.body().getBytes(StandardCharsets.UTF_8), timeout);
            return judge(result);
        } catch (ProcessRunner.NotStarted e) {
            return new SendOutcome(DeliveryStatus.UNAVAILABLE, "The command could not be started. Nothing was sent.");
        } catch (ProcessRunner.TimedOut e) {
            return new SendOutcome(DeliveryStatus.UNKNOWN,
                    "The inject command timed out. The message may or may not be in the outbox.");
        } catch (IOException e) {
            return new SendOutcome(DeliveryStatus.UNKNOWN,
                    "The inject command was interrupted. The message may or may not be in the outbox.");
        }
    }

    /** The exit code and Gammu's own words must agree. Exit 3 can leave some parts in a file-based outbox. */
    private static SendOutcome judge(ProcessResult result) {
        String output = result.output();
        boolean written = output.contains("Written message");
        boolean failed = output.contains("Failed to ");
        if (result.exitCode() == 0 && output.contains("Written message with ID") && !failed && result.inputDelivered()) {
            return new SendOutcome(DeliveryStatus.QUEUED,
                    "Written to the Gammu outbox. The modem has not been confirmed to send it.");
        }
        if (!written && (result.exitCode() == 1 && output.contains("Failed to create message:")
                || result.exitCode() == 2 && output.contains("Failed to read config:"))) {
            return new SendOutcome(DeliveryStatus.REJECTED,
                    "Gammu refused the message or its config file (exit " + result.exitCode() + "). Nothing was queued.");
        }
        return new SendOutcome(DeliveryStatus.UNKNOWN, "The inject command ended without proving what it did (exit "
                + result.exitCode() + "). Check the Gammu outbox before you send again.");
    }

    private static long parseSeconds(String value) {
        try {
            return Math.max(1, Math.min(60, Long.parseLong(value == null ? "20" : value.strip())));
        } catch (NumberFormatException e) {
            return 20;
        }
    }
}
