package io.github.codeexplorer430.sinyal.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** ProcessBuilder with merged, bounded output, a hard timeout and forced cleanup. */
public final class SystemProcessRunner implements ProcessRunner {

    private static final int MAX_OUTPUT = 16 * 1024;

    public SystemProcessRunner() {
        // stateless
    }

    @Override
    public ProcessResult run(List<String> command, Map<String, String> environment, byte[] stdin, Duration timeout)
            throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().clear(); // the child gets only what the caller names, never our credentials
        builder.environment().putAll(environment);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            throw new NotStarted();
        }
        try {
            byte[][] holder = new byte[1][];
            Thread reader = new Thread(() -> holder[0] = readBounded(process.getInputStream()), "sinyal-proc-out");
            reader.setDaemon(true);
            reader.start();
            boolean delivered = true;
            try (OutputStream out = process.getOutputStream()) {
                out.write(stdin);
            } catch (IOException e) {
                delivered = false; // it closed stdin early, so it may have worked with a cut message
            }
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new TimedOut();
            }
            reader.join(2000);
            byte[] data = holder[0] == null ? new byte[0] : holder[0];
            return new ProcessResult(process.exitValue(), new String(data, StandardCharsets.UTF_8), delivered);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted.");
        } finally {
            process.destroyForcibly();
        }
    }

    private static byte[] readBounded(InputStream in) {
        try (in) {
            byte[] data = in.readNBytes(MAX_OUTPUT);
            in.transferTo(java.io.OutputStream.nullOutputStream()); // drain so the child never blocks
            return data;
        } catch (IOException e) {
            return new byte[0];
        }
    }
}
