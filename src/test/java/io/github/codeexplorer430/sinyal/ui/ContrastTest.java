package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** WCAG contrast of the colour tokens, per theme. Pure arithmetic on the stylesheet text: no display needed. */
class ContrastTest {

    private static final Pattern TOKEN = Pattern.compile("(-sy-[a-z0-9-]+):\\s*(#[0-9a-fA-F]{6})\\s*;");

    private static Map<String, String> tokens(String theme) throws IOException {
        try (InputStream in = ContrastTest.class.getResourceAsStream("/io/github/codeexplorer430/sinyal/css/theme-" + theme + ".css")) {
            String css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> map = new HashMap<>();
            Matcher m = TOKEN.matcher(css);
            while (m.find()) {
                map.put(m.group(1), m.group(2));
            }
            return map;
        }
    }

    private static double lum(String hex) {
        double[] c = new double[3];
        for (int i = 0; i < 3; i++) {
            double v = Integer.parseInt(hex.substring(1 + 2 * i, 3 + 2 * i), 16) / 255.0;
            c[i] = v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    static double ratio(String a, String b) {
        double x = lum(a);
        double y = lum(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static void check(Map<String, String> t, String theme, String fg, String bg, double min) {
        String f = t.get(fg);
        String b = t.get(bg);
        assertTrue(f != null && b != null, theme + ": missing token " + fg + " or " + bg);
        double r = ratio(f, b);
        assertTrue(r >= min, String.format("%s: %s on %s is %.2f:1, needs %.1f", theme, fg, bg, r, min));
    }

    @Test
    void textAndControlsMeetWcagAaInEveryTheme() throws IOException {
        for (String theme : new String[] {"light", "dark", "classic"}) {
            Map<String, String> t = tokens(theme);
            for (String bg : new String[] {"-sy-bg", "-sy-surface", "-sy-surface-2"}) {
                check(t, theme, "-sy-text", bg, 4.5);
                check(t, theme, "-sy-muted", bg, 4.5);
                check(t, theme, "-sy-accent-text", bg, 4.5);
                check(t, theme, "-sy-line-strong", bg, 3.0);
                check(t, theme, "-sy-focus", bg, 3.0);
            }
            check(t, theme, "-sy-on-accent", "-sy-accent", 4.5);
            check(t, theme, "-sy-on-live", "-sy-live", 4.5);
            check(t, theme, "-sy-ok", "-sy-ok-bg", 4.5);
            check(t, theme, "-sy-warn", "-sy-warn-bg", 4.5);
            check(t, theme, "-sy-danger", "-sy-danger-bg", 4.5);
            check(t, theme, "-sy-unsure", "-sy-unsure-bg", 4.5);
            check(t, theme, "-sy-unsure", "-sy-surface", 4.5);
            check(t, theme, "-sy-rail-text", "-sy-rail", 4.5);
        }
    }
}
