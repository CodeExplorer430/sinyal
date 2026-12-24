package io.github.codeexplorer430.sinyal.net;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalNotFoundException;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Session approval of one executable and one config file per profile. A settings file is input, not
 * permission to run a program: the operator approves what the paths resolve to, and every later use
 * must resolve to exactly the same files with the same content, or nothing runs.
 *
 * <p>Limits: this narrows what a same-user attacker can swap in. It is not a sandbox, it cannot close
 * the gap between the check and the process start, and it cannot judge the program itself. Write access
 * checks need POSIX attributes. An explicit config always requires a verified file owner.
 */
public final class ProcessTrust {

    /** Why a path was refused. The text names no path, so it is safe to show or log. */
    public static final class Untrusted extends Exception {
        private static final long serialVersionUID = 1L;

        Untrusted(String message) {
            super(message);
        }
    }

    /** What an approved profile resolves to. */
    public record Resolved(Path executable, Path config) {
    }

    private record Approval(String executableSetting, String configSetting, Resolved resolved, String identity) {
    }

    private static final long MAX_EXECUTABLE_BYTES = 128L * 1024 * 1024;
    private static final long MAX_CONFIG_BYTES = 1024L * 1024;
    private static final Set<PosixFilePermission> OTHERS_WRITE =
            Set.of(PosixFilePermission.GROUP_WRITE, PosixFilePermission.OTHERS_WRITE);

    private final Supplier<String> searchPath;
    private final Map<String, Approval> approvals = new HashMap<>();

    public ProcessTrust(Supplier<String> searchPath) {
        this.searchPath = searchPath;
    }

    public ProcessTrust() {
        this(() -> System.getenv("PATH"));
    }

    /** Resolves and checks the settings, and remembers the result as approved for this profile. */
    public synchronized Resolved approve(String profileId, String executableSetting, String configSetting)
            throws Untrusted {
        Resolved resolved = resolve(executableSetting.strip(), configSetting.strip());
        approvals.put(profileId, new Approval(executableSetting.strip(), configSetting.strip(), resolved, identity(resolved)));
        return resolved;
    }

    /** Resolves without approving, so the operator can be shown what they are about to trust. */
    public synchronized Resolved preview(String executableSetting, String configSetting) throws Untrusted {
        return resolve(executableSetting.strip(), configSetting.strip());
    }

    public synchronized boolean isApproved(String profileId, String executableSetting, String configSetting) {
        try {
            verify(profileId, executableSetting, configSetting);
            return true;
        } catch (Untrusted e) {
            return false;
        }
    }

    /** Re-checks everything. Throws unless the settings match the approval and the files are unchanged. */
    public synchronized Resolved verify(String profileId, String executableSetting, String configSetting)
            throws Untrusted {
        Approval approval = approvals.get(profileId);
        if (approval == null) {
            throw new Untrusted("The command has not been approved for this session.");
        }
        if (!approval.executableSetting().equals(executableSetting.strip())
                || !approval.configSetting().equals(configSetting.strip())) {
            throw new Untrusted("The command settings changed after they were approved.");
        }
        Resolved now = resolve(approval.executableSetting(), approval.configSetting());
        if (!now.equals(approval.resolved()) || !identity(now).equals(approval.identity())) {
            throw new Untrusted("The command or its config changed or moved after it was approved.");
        }
        return now;
    }

    public synchronized void revoke(String profileId) {
        approvals.remove(profileId);
    }

    public synchronized void revokeAll() {
        approvals.clear();
    }

    // ------------------------------------------------------------------ resolution

    private Resolved resolve(String executableSetting, String configSetting) throws Untrusted {
        Path executable = canonicalExecutable(executableSetting);
        Path config = configSetting.isEmpty() ? null : canonicalConfig(configSetting);
        return new Resolved(executable, config);
    }

    private Path canonicalExecutable(String setting) throws Untrusted {
        if (setting.isEmpty() || setting.chars().anyMatch(Character::isISOControl)) {
            throw new Untrusted("The command is not set.");
        }
        Path candidate;
        if (setting.contains("/") || setting.contains("\\")) {
            candidate = parse(setting);
            if (!candidate.isAbsolute()) {
                throw new Untrusted("Use a full path, or a bare command name that is found on PATH.");
            }
        } else {
            candidate = findOnPath(setting);
        }
        Path real = real(candidate);
        if (!Files.isRegularFile(real) || !Files.isExecutable(real)) {
            throw new Untrusted("The command is not an executable file.");
        }
        requireNotWritableByOthers(real, "command");
        requireNotWritableByOthers(real.getParent(), "command folder");
        return real;
    }

    private Path canonicalConfig(String setting) throws Untrusted {
        Path candidate = parse(setting);
        if (!candidate.isAbsolute() || setting.chars().anyMatch(Character::isISOControl)) {
            throw new Untrusted("Use a full path for the config file.");
        }
        Path real = real(candidate);
        if (!Files.isRegularFile(real)) {
            throw new Untrusted("The config is not a regular file.");
        }
        requireNotWritableByOthers(real, "config");
        requireOwner(real);
        return real;
    }

    private Path findOnPath(String name) throws Untrusted {
        String path = searchPath.get();
        if (path != null) {
            for (String dir : path.split(java.io.File.pathSeparator)) {
                if (dir.isBlank()) {
                    continue;
                }
                Path file = parse(dir).resolve(name);
                if (file.isAbsolute() && Files.isRegularFile(file) && Files.isExecutable(file)) {
                    return file;
                }
            }
        }
        throw new Untrusted("The command was not found on PATH.");
    }

    private static Path parse(String text) throws Untrusted {
        try {
            return Path.of(text);
        } catch (java.nio.file.InvalidPathException e) {
            throw new Untrusted("A path is not valid.");
        }
    }

    private static Path real(Path path) throws Untrusted {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            throw new Untrusted("A file could not be found.");
        }
    }

    private static void requireNotWritableByOthers(Path path, String what) throws Untrusted {
        try {
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(path);
            if (permissions.stream().anyMatch(OTHERS_WRITE::contains)) {
                throw new Untrusted("The " + what + " can be changed by other users.");
            }
        } catch (UnsupportedOperationException e) {
            // shortcut: no POSIX permissions here (Windows), identity and content are still checked
        } catch (IOException e) {
            throw new Untrusted("The " + what + " permissions could not be read.");
        }
    }

    static void requireOwner(Path path) throws Untrusted {
        try {
            UserPrincipal owner = Files.getOwner(path);
            // shortcut: an Administrators group with a translated name is refused, compare its SID if that ever matters
            boolean trusted = owner.getName().equals("root") || owner.getName().equals("BUILTIN\\Administrators")
                    || owner.equals(path.getFileSystem().getUserPrincipalLookupService()
                            .lookupPrincipalByName(System.getProperty("user.name"))); // Windows puts the machine name in front
            if (!trusted) {
                throw new Untrusted("The config belongs to another user.");
            }
        } catch (UserPrincipalNotFoundException e) {
            throw new Untrusted("The config belongs to another user.");
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            throw new Untrusted("The config owner could not be verified.");
        }
    }

    // ------------------------------------------------------------------ identity

    private static String identity(Resolved resolved) throws Untrusted {
        StringBuilder text = new StringBuilder(describe(resolved.executable(), MAX_EXECUTABLE_BYTES));
        if (resolved.config() != null) {
            text.append('|').append(describe(resolved.config(), MAX_CONFIG_BYTES));
        }
        return text.toString();
    }

    private static String describe(Path file, long maxBytes) throws Untrusted {
        try {
            var attributes = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class);
            if (attributes.size() > maxBytes) {
                throw new Untrusted("A file is larger than Sinyal is willing to trust.");
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(Files.newInputStream(file), digest)) {
                in.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return file + ":" + attributes.fileKey() + ":" + attributes.size() + ":" + attributes.lastModifiedTime().toMillis()
                    + ":" + HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new Untrusted("A file could not be read.");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required.", e);
        }
    }

    @Override
    public String toString() {
        return "ProcessTrust[redacted]";
    }
}
