package io.github.codeexplorer430.sinyal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** SIN-05: a build can send only when it says so in exactly one way. */
class BuildInfoTest {

    private static BuildInfo of(String text) {
        return BuildInfo.load(new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void onlyAnExplicitTrueIsLive() {
        assertTrue(of("live=true\nlane=maintained").live());
        for (String text : new String[] {"", "live=false", "live=TRUE", "live=yes", "live=${sinyal.live}", "lane=maintained", "live=\\u00zz",
                "live=true", "live=true\nlane=", "live=true\nlane=historical", "live=true\nlane=unknown", "live=true\nlane=Maintained",
                "live=true\nlane=${sinyal.lane}", "live=false\nlane=maintained", "live=true\nlane=maintained\nlive=false"}) {
            assertFalse(of(text).live(), text);
        }
        assertFalse(BuildInfo.load(null).live(), "a missing file is not live");
    }

    @Test
    void thisBuildWasFilteredAndOnlyTheMaintainedLaneIsLive() {
        BuildInfo build = BuildInfo.load();
        assertTrue(build.lane().equals("historical") || build.lane().equals("maintained"), build.lane());
        assertEquals(build.lane().equals("maintained"), build.live());
    }
}
