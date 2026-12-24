package io.github.codeexplorer430.sinyal.storage;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** Per-user data folder for Sinyal's non-secret files. */
public final class AppDataDir {

    /** System property that overrides the folder (tests and portable use). */
    public static final String OVERRIDE_PROPERTY = "sinyal.data.dir";

    private AppDataDir() {
    }

    /** @param live false for simulation-only builds, which keep their files away from the maintained application's */
    public static Path defaultDir(boolean live) {
        return resolve(System.getenv(), System.getProperties(), live ? "" : "-replay");
    }

    static Path resolve(Map<String, String> env, Properties props, String suffix) {
        String override = props.getProperty(OVERRIDE_PROPERTY);
        if (override != null && !override.isBlank()) {
            return Path.of(override);
        }
        String os = props.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Path home = Path.of(props.getProperty("user.home", "."));
        if (os.contains("win")) {
            String appData = env.get("APPDATA");
            return (appData == null || appData.isBlank() ? home.resolve("AppData").resolve("Roaming") : Path.of(appData))
                    .resolve("Sinyal" + suffix);
        }
        if (os.contains("mac")) {
            return home.resolve("Library").resolve("Application Support").resolve("Sinyal" + suffix);
        }
        String xdg = env.get("XDG_DATA_HOME");
        return (xdg == null || xdg.isBlank() ? home.resolve(".local").resolve("share") : Path.of(xdg)).resolve("sinyal" + suffix);
    }
}
