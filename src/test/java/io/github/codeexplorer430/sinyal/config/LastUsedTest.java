package io.github.codeexplorer430.sinyal.config;

import static io.github.codeexplorer430.sinyal.config.ConfigTest.book;
import static io.github.codeexplorer430.sinyal.config.ConfigTest.repo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The provider last used, as the settings file keeps it. */
class LastUsedTest {

    /** REQ-04: only the id is kept, for a suggestion. What is selected at the start stays the simulator. */
    @Test
    void theProviderLastUsedIsKeptAsAnIdAndNeverSelected(@TempDir Path dir) throws IOException {
        ProfileBook b = book();
        var p = b.add(ProviderType.TWILIO, "Mine").value();
        b.markUsed(ProviderProfile.SIMULATOR_ID);
        assertEquals("", b.lastUsedProperty().get(), "the simulator needs no suggestion");
        b.markUsed(p.id());
        repo(dir).save(new Preferences(), b);
        assertTrue(Files.readString(dir.resolve("settings.json")).replace(" ", "").contains("\"lastUsed\":\"" + p.id() + "\""));
        ProfileBook again = book();
        repo(dir).load(new Preferences(), again);
        assertEquals(p.id(), again.lastUsedProperty().get());
        assertTrue(again.selected().type().isSimulated());
        again.remove(p.id());
        assertEquals("", again.lastUsedProperty().get(), "removed with its profile");
        b.reset();
        assertEquals("", b.lastUsedProperty().get(), "a reset forgets it");
    }

    @Test
    void aLastUsedIdThatFitsNoProviderIsDroppedWithoutANotice(@TempDir Path dir) throws IOException {
        for (String value : new String[] {"\"p-gone\"", "7", "null", "\"" + ProviderProfile.SIMULATOR_ID + "\"", "{}"}) {
            Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"history\":{\"persist\":false,\"retentionDays\":30},"
                    + "\"lastUsed\":" + value + ",\"profiles\":[{\"id\":\"p-1\",\"alias\":\"A\",\"type\":\"TWILIO\"}]}");
            ProfileBook b = book();
            SettingsRepository r = repo(dir);
            r.load(new Preferences(), b);
            assertEquals("", b.lastUsedProperty().get(), value);
            assertEquals(2, b.profiles().size(), value);
            assertEquals("", r.notice(), value);
        }
    }
}
