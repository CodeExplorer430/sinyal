package io.github.codeexplorer430.sinyal.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * What this build may do, decided when it was built (ADR 0014). Real transports need live=true and
 * lane=maintained in the jar; a missing, damaged, unfiltered or contradictory file means simulation only.
 */
public record BuildInfo(boolean live, String lane, String version) {

    private static final String RESOURCE = "/io/github/codeexplorer430/sinyal/build.properties";

    public static BuildInfo load() {
        return load(BuildInfo.class.getResourceAsStream(RESOURCE));
    }

    static BuildInfo load(InputStream source) {
        Properties props = new Properties();
        if (source != null) {
            try (source) {
                props.load(source);
            } catch (IOException | IllegalArgumentException e) {
                props.clear();
            }
        }
        String lane = props.getProperty("lane", "unknown");
        String version = props.getProperty("version", "");
        return new BuildInfo("true".equals(props.getProperty("live")) && "maintained".equals(lane), lane,
                version.isBlank() || version.startsWith("${") ? "unknown" : version);
    }
}
