package io.github.codeexplorer430.sinyal.ui;

import java.net.URL;
import java.util.Objects;

/** Looks up bundled resources by path under the module's resource root. */
final class Resources {

    private static final String ROOT = "/io/github/codeexplorer430/sinyal/";

    private Resources() {
    }

    static URL url(String path) {
        return Objects.requireNonNull(Resources.class.getResource(ROOT + path), "Missing resource " + path);
    }

    static String external(String path) {
        return url(path).toExternalForm();
    }
}
