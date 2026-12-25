package io.github.codeexplorer430.sinyal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.provider.ProviderField;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.provider.SecretStore;
import io.github.codeexplorer430.sinyal.provider.SimulatorScenario;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.NioFileOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {

    private static ProfileBook book() {
        AtomicInteger n = new AtomicInteger();
        return new ProfileBook(() -> "p" + n.incrementAndGet());
    }


    // ---------------------------------------------------------- profile book
    @Test
    void simulatorAlwaysExistsIsSelectedAndCannotBeRemovedOrDuplicated() {
        ProfileBook b = book();
        assertEquals(1, b.profiles().size());
        assertTrue(b.selected().type().isSimulated());
        assertFalse(b.remove(ProviderProfile.SIMULATOR_ID).isValid());
        assertFalse(b.duplicate(ProviderProfile.SIMULATOR_ID).isValid());
        assertFalse(b.add(ProviderType.SIMULATOR, "Another").isValid());
    }

    @Test
    void aliasesAreUniqueIgnoringCaseAndBounded() {
        ProfileBook b = book();
        assertTrue(b.add(ProviderType.TWILIO, "Work").isValid());
        assertFalse(b.add(ProviderType.VONAGE, "work").isValid());
        assertFalse(b.add(ProviderType.VONAGE, "").isValid());
        assertFalse(b.add(ProviderType.VONAGE, "x".repeat(41)).isValid());
        assertFalse(b.add(ProviderType.VONAGE, "Local simulator").isValid());
    }

    @Test
    void duplicateCopiesSettingsButNeverEnvironmentReferences() {
        ProfileBook b = book();
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        b.replace(new ProviderProfile(p.id(), "Phone", p.type(), Map.of("baseUrl", "https://10.0.0.2:8080", "username", "me",
                "password.useEnv", "true")));
        var copy = b.duplicate(p.id()).value();
        assertEquals("Phone copy", copy.alias());
        assertEquals("me", copy.settings().get("username"));
        assertFalse(copy.settings().containsKey("password.useEnv"));
        assertEquals("Phone copy 2", b.duplicate(p.id()).value().alias());
    }

    @Test
    void removingTheSelectedProfileFallsBackToTheSimulator() {
        ProfileBook b = book();
        var p = b.add(ProviderType.TWILIO, "Work").value();
        b.select(p.id());
        assertEquals(p, b.selected());
        b.remove(p.id());
        assertTrue(b.selected().type().isSimulated());
        assertThrows(IllegalArgumentException.class, () -> b.select("nope"));
    }

    @Test
    void restoreKeepsOnlySchemaFieldsAndDropsSecretsAndJunk() {
        ProfileBook b = book();
        assertTrue(b.restore("x1", "Phone", ProviderType.ANDROID_GATEWAY, Map.of("baseUrl", "https://10.0.0.2:8080",
                "username", "me", "password", "PLAINTEXT-SECRET", "password.env", "SINYAL_X", "evil", "1", "executable", "rm")));
        Map<String, String> s = b.find("x1").orElseThrow().settings();
        assertEquals(2, s.size(), s.toString());
        assertFalse(s.containsKey("password.env"), "legacy free-text reference is dropped");
        assertTrue(b.needsReconfiguration("x1"), "and the profile is flagged");
        assertFalse(s.containsKey("password"));
        assertFalse(s.containsKey("evil"));
        assertFalse(b.restore("x1", "Dup id", ProviderType.TWILIO, Map.of()), "duplicate id");
        assertFalse(b.restore("x2", "phone", ProviderType.TWILIO, Map.of()), "duplicate alias");
        assertFalse(b.restore("x3", "Sim", ProviderType.SIMULATOR, Map.of()));
        assertFalse(b.restore("", "No id", ProviderType.TWILIO, Map.of()));
        assertFalse(b.restore("../x", "Path id", ProviderType.TWILIO, Map.of()), "ids are not free text");
        assertFalse(b.restore("UPPER", "Upper id", ProviderType.TWILIO, Map.of()));
    }

    // --------------------------------------------------------- profile draft
    @Test
    void draftChangesNothingUntilSavedAndDiscardForgetsSecrets() {
        ProfileBook b = book();
        SecretStore secrets = new SecretStore(n -> null);
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        ProfileDraft d = new ProfileDraft(p, b.revision());
        assertFalse(d.isDirty());
        d.setAlias("Renamed");
        d.set("baseUrl", "https://10.0.0.2:8080");
        d.set("username", "me");
        d.setSecret("password", "pw".toCharArray());
        assertTrue(d.isDirty());
        assertEquals("Phone", b.find(p.id()).orElseThrow().alias());
        assertFalse(secrets.hasStored(p.id(), "password"));
        d.discard();
        assertFalse(secrets.hasStored(p.id(), "password"));
        assertFalse(d.hasTypedSecret("password"));
    }

    @Test
    void saveStoresSecretsOnlyInTheSessionStoreNotInTheProfile() {
        ProfileBook b = book();
        SecretStore secrets = new SecretStore(n -> null);
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        ProfileDraft d = new ProfileDraft(p, b.revision());
        d.set("baseUrl", "https://10.0.0.2:8080");
        d.set("username", "me");
        d.setSecret("password", "hunter2".toCharArray());
        assertTrue(d.validate(b, secrets).isEmpty(), d.validate(b, secrets).toString());
        ProviderProfile saved = d.save(b, secrets);
        assertTrue(secrets.hasStored(p.id(), "password"));
        assertFalse(saved.settings().toString().contains("hunter2"));
        assertEquals("Phone", saved.alias());
    }

    @Test
    void validateReportsMissingFieldsBadUrlsAndMissingSecrets() {
        ProfileBook b = book();
        SecretStore secrets = new SecretStore(n -> null);
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        ProfileDraft d = new ProfileDraft(p, b.revision());
        assertTrue(d.validate(b, secrets).size() >= 3);
        d.set("baseUrl", "http://example.com");
        d.set("username", "me");
        assertTrue(d.validate(b, secrets).stream().anyMatch(s -> s.contains("Plain http")));
        d.set("baseUrl", "https://10.0.0.2:8080");
        d.set("password.useEnv", "yes");
        assertTrue(d.validate(b, secrets).stream().anyMatch(s -> s.contains("environment")));
        d.set("password.useEnv", "true");
        assertTrue(d.validate(b, secrets).stream().anyMatch(s -> s.contains(f(p.id()) + " is not set")), "names the variable to set");
        assertTrue(d.validate(b, new SecretStore(n -> "set")).isEmpty());
    }

    private static String f(String profileId) {
        return ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2).envName(profileId);
    }

    @Test
    void saveRefusesBadInputAndStaleDrafts() {
        ProfileBook b = book();
        SecretStore secrets = new SecretStore(n -> null);
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        ProfileDraft first = new ProfileDraft(p, b.revision());
        ProfileDraft second = new ProfileDraft(p, b.revision());
        first.set("baseUrl", "ftp://x");
        assertThrows(IllegalArgumentException.class, () -> first.save(b, secrets));
        second.set("baseUrl", "https://10.0.0.3:8080");
        second.set("username", "a");
        second.save(b, secrets);
        ProfileDraft third = new ProfileDraft(p, b.revision() - 1);
        third.set("username", "b");
        assertThrows(StaleDraftException.class, () -> third.save(b, secrets));
        ProfileDraft clash = new ProfileDraft(b.find(p.id()).orElseThrow(), b.revision());
        b.add(ProviderType.TWILIO, "Other");
        clash.setAlias("other");
        assertThrows(IllegalArgumentException.class, () -> clash.save(b, secrets));
    }

    // ---------------------------------------------------------------- schema
    @Test
    void everyProviderHasFieldsAndSecretsAreNeverPlainSettings() {
        for (ProviderType type : ProviderType.values()) {
            if (type.isSimulated()) {
                assertTrue(ProviderSchema.fields(type).isEmpty());
                continue;
            }
            assertFalse(ProviderSchema.fields(type).isEmpty(), type.name());
            assertFalse(ProviderSchema.validate(type, Map.of()).isEmpty(), type.name() + " is invalid when empty");
        }
        assertTrue(ProviderSchema.validate(ProviderType.GAMMU, Map.of("executable", "gammu-smsd-inject", "timeoutSeconds", "20")).isEmpty());
        assertFalse(ProviderSchema.validate(ProviderType.GAMMU, Map.of("executable", "x", "timeoutSeconds", "999")).isEmpty());
        assertTrue(ProviderSchema.validate(ProviderType.TWILIO, Map.of("accountSid", "AC" + "a".repeat(32), "from", "+15005550006")).isEmpty());
        assertFalse(ProviderSchema.validate(ProviderType.TWILIO, Map.of("accountSid", "AC123", "from", "12")).isEmpty());
        assertTrue(ProviderSchema.validate(ProviderType.VONAGE, Map.of("apiKey", "abcd1234", "from", "Sinyal")).isEmpty());
        assertTrue(ProviderSchema.validate(ProviderType.JASMIN, Map.of("baseUrl", "http://127.0.0.1:1401", "username", "foo")).isEmpty());
    }

    /** UI-12: a saved profile is not ready before its server is trusted; an edit that still has to be saved is not asked for that. */
    @Test
    void checkSettingsNamesAServerThatIsNotTrustedYet() {
        ProfileBook b = book();
        SecretStore secrets = new SecretStore(n -> null);
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        ProviderProfile saved = new ProviderProfile(p.id(), p.alias(), p.type(), Map.of("baseUrl", "https://10.0.0.2:8080", "username", "me"));
        b.replace(saved);
        secrets.put(p.id(), "password", "synthetic".toCharArray());
        List<String> problems = new ProfileDraft(saved, b.revision()).validate(b, secrets);
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).contains("not trusted"), problems.toString());
        secrets.trustOrigin(saved);
        assertEquals(List.of(), new ProfileDraft(saved, b.revision()).validate(b, secrets));
    }

    /** PROV-03: the characters, the length and the number of digits come from Twilio's own pages (docs/providers.md). */
    @Test
    void twilioSendersMayBeNumbersNamesShortCodesOrAServiceSid() {
        for (String ok : List.of("+15005550006", "MG" + "0".repeat(32), "Sinyal", "My Shop 24", "A+B-C_D&E", "7Eleven", "123", "1234567",
                "elevenchars")) {
            assertEquals(List.of(), twilioSender(ok), ok);
        }
        for (String bad : List.of("", "twelve chars", "12", "12345678", "1 2 3", "+ - _ &", "Tindahan ñ", "a.b", "a@b", "+0123456789",
                "MG123456789012", "<script>")) {
            assertFalse(twilioSender(bad).isEmpty(), bad);
        }
    }

    private static List<String> twilioSender(String from) {
        return ProviderSchema.validate(ProviderType.TWILIO, Map.of("accountSid", "AC" + "a".repeat(32), "from", from));
    }

    /** PROV-04: nothing suggests a sender name that nobody registered; a saved one stays valid. */
    @Test
    void theVonageSenderStartsEmptyAndHasNoSampleName() {
        ProviderField from = ProviderSchema.fields(ProviderType.VONAGE).get(1);
        assertEquals("from", from.key());
        assertEquals("", from.example());
        assertFalse(book().add(ProviderType.VONAGE, "Vonage").value().settings().containsKey("from"));
        assertTrue(ProviderSchema.validate(ProviderType.VONAGE, Map.of("apiKey", "abcd1234", "from", "Sinyal")).isEmpty());
    }

    @Test
    void secretStoreUsesOnlyTheChosenSourceAndForgets() {
        List<String> lookups = new java.util.ArrayList<>();
        ProviderField f = ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2);
        String derived = f.envName("p-1a2b3c4d");
        assertEquals("SINYAL_P_1A2B3C4D_PASSWORD", derived);
        SecretStore store = new SecretStore(n -> {
            lookups.add(n);
            return n.equals(derived) ? "from-env" : null;
        });
        ProviderProfile p = new ProviderProfile("p-1a2b3c4d", "P", ProviderType.ANDROID_GATEWAY,
                Map.of("baseUrl", "https://10.0.0.2:8080", "password.useEnv", "true"));
        assertTrue(store.resolve(p, f).isEmpty(), "origin not trusted yet: nothing is released, nothing looked up");
        assertTrue(lookups.isEmpty());
        store.trustOrigin(p);
        assertEquals("from-env", store.resolve(p, f).orElseThrow());
        store.put(p.id(), "password", "typed".toCharArray());
        assertEquals("from-env", store.resolve(p, f).orElseThrow(), "a typed value does not replace the chosen source");
        ProviderProfile typed = new ProviderProfile(p.id(), "P", p.type(), Map.of("baseUrl", "https://10.0.0.2:8080"));
        assertEquals("typed", store.resolve(typed, f).orElseThrow());
        store.clearProfile(p.id());
        assertTrue(store.resolve(p, f).isEmpty(), "clearing a profile also forgets its origin trust");
        assertEquals(java.util.Set.of(derived), java.util.Set.copyOf(lookups), "only the derived name was ever asked for");
    }

    @Test
    void environmentLookupsNeverUseNamesFromProfileData() {
        List<String> lookups = new java.util.ArrayList<>();
        SecretStore store = new SecretStore(n -> {
            lookups.add(n);
            return "leak";
        });
        ProviderField f = ProviderSchema.fields(ProviderType.TWILIO).get(2);
        for (String hostile : new String[] {"HOME", "AWS_SECRET_ACCESS_KEY", "../../etc", "SINYAL_OTHER_AUTH_TOKEN"}) {
            ProviderProfile p = new ProviderProfile("p-aaaa0001", "P", ProviderType.TWILIO,
                    Map.of("authToken.env", hostile, "authToken", hostile));
            assertTrue(store.resolve(p, f).isEmpty(), hostile);
        }
        assertTrue(lookups.isEmpty(), lookups.toString());
        assertNull(f.envName("../x"), "unsafe ids derive no name");
        assertNull(f.envName("UPPER"));
        assertNotEquals(f.envName("p-aaaa0001"), f.envName("p-aaaa0002"), "duplicates cannot share a variable");
        assertNotEquals(ProviderSchema.fields(ProviderType.VONAGE).get(2).envName("p-aaaa0001"), f.envName("p-aaaa0001"));
    }

    @Test
    void changedOriginNeedsFreshTrustBeforeAnyCredentialIsReleased() {
        List<String> lookups = new java.util.ArrayList<>();
        SecretStore store = new SecretStore(n -> {
            lookups.add(n);
            return "pw";
        });
        ProviderField f = ProviderSchema.fields(ProviderType.JASMIN).get(2);
        ProviderProfile home = new ProviderProfile("p-aaaa0003", "J", ProviderType.JASMIN,
                Map.of("baseUrl", "https://10.0.0.2:1401", "password.useEnv", "true"));
        store.trustOrigin(home);
        assertTrue(store.resolve(home, f).isPresent());
        lookups.clear();
        ProviderProfile moved = new ProviderProfile(home.id(), "J", ProviderType.JASMIN,
                Map.of("baseUrl", "http://evil.example:1401", "password.useEnv", "true"));
        assertTrue(store.resolve(moved, f).isEmpty());
        ProviderProfile otherPort = new ProviderProfile(home.id(), "J", ProviderType.JASMIN,
                Map.of("baseUrl", "https://10.0.0.2:9999", "password.useEnv", "true"));
        assertTrue(store.resolve(otherPort, f).isEmpty(), "port is part of the origin");
        ProviderProfile otherPath = new ProviderProfile(home.id(), "J", ProviderType.JASMIN,
                Map.of("baseUrl", "https://10.0.0.2:1401/other", "password.useEnv", "true"));
        assertTrue(lookups.isEmpty(), "untrusted origins trigger no lookup");
        assertTrue(store.resolve(otherPath, f).isPresent(), "a path change keeps the same origin");
    }

    // ---------------------------------------------------------- repository
    private static SettingsRepository repo(Path dir) {
        return new SettingsRepository(new JsonFileStore(dir.resolve("settings.json"), new NioFileOps(),
                Clock.fixed(Instant.parse("2026-12-23T00:00:00Z"), ZoneOffset.UTC), 1));
    }

    @Test
    void settingsRoundTripButNeverWriteSecretsSelectionOrLiveMode(@TempDir Path dir) throws IOException {
        Preferences prefs = new Preferences();
        ProfileBook b = book();
        prefs.themeProperty().set(Theme.CLASSIC);
        prefs.motionProperty().set(MotionPreference.REDUCED);
        prefs.largeTextProperty().set(true);
        prefs.persistHistoryProperty().set(true);
        prefs.setRetentionDays(90);
        var p = b.add(ProviderType.ANDROID_GATEWAY, "Phone").value();
        b.replace(new ProviderProfile(p.id(), "Phone", p.type(), Map.of("baseUrl", "https://10.0.0.2:8080", "username", "me")));
        b.select(p.id());
        SecretStore secrets = new SecretStore(n -> null);
        secrets.put(p.id(), "password", "TOPSECRET-123".toCharArray());
        repo(dir).save(prefs, b);
        String disk = Files.readString(dir.resolve("settings.json"));
        assertFalse(disk.contains("TOPSECRET"));
        assertFalse(disk.toLowerCase().contains("selected"));
        assertFalse(disk.toLowerCase().contains("live"));
        assertFalse(disk.contains("lastUsed"), "choosing a provider is not using it");

        Preferences prefs2 = new Preferences();
        ProfileBook b2 = book();
        repo(dir).load(prefs2, b2);
        assertEquals(Theme.CLASSIC, prefs2.themeProperty().get());
        assertEquals(MotionPreference.REDUCED, prefs2.motionProperty().get());
        assertTrue(prefs2.largeTextProperty().get());
        assertTrue(prefs2.persistHistoryProperty().get());
        assertEquals(90, prefs2.retentionDaysProperty().get());
        assertEquals(2, b2.profiles().size());
        assertTrue(b2.selected().type().isSimulated(), "every launch selects the simulator");
    }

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

    /** R7: a wrong age limit must not quietly become one day, because that deletes history. */
    @Test
    void anUnknownHistoryAgeLimitIsTheLongestOneAndSaysSo(@TempDir Path dir) throws IOException {
        for (String days : new String[] {"0", "-5", "366", "30.7", "99999999999", "\"90\"", "true", "9e1", "null"}) {
            Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"history\":{\"persist\":true,\"retentionDays\":" + days + "}}");
            Preferences prefs = new Preferences();
            SettingsRepository r = repo(dir);
            r.load(prefs, book());
            assertEquals(Preferences.MAX_RETENTION_DAYS, prefs.retentionDaysProperty().get(), days);
            assertTrue(prefs.persistHistoryProperty().get(), days);
            assertTrue(r.notice().contains("365 days"), days + ": " + r.notice());
        }
        for (String unusable : new String[] {"{\"schema\":2}", "{ oops", "{\"schema\":1}", "{\"schema\":1,\"history\":7}"}) {
            Files.writeString(dir.resolve("settings.json"), unusable);
            Preferences prefs = new Preferences();
            SettingsRepository r = repo(dir);
            r.load(prefs, book());
            assertEquals(Preferences.MAX_RETENTION_DAYS, prefs.retentionDaysProperty().get(), unusable);
            assertTrue(r.notice().contains("365 days"), unusable + ": " + r.notice());
        }
        Files.deleteIfExists(dir.resolve("settings.json"));
        Preferences first = new Preferences();
        repo(dir).load(first, book());
        assertEquals(Preferences.DEFAULT_RETENTION_DAYS, first.retentionDaysProperty().get(), "a first start");
        Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"history\":{\"persist\":true,\"retentionDays\":365}}");
        Preferences prefs = new Preferences();
        repo(dir).load(prefs, book());
        assertEquals(365, prefs.retentionDaysProperty().get());
    }

    @Test
    void corruptOrHostileSettingsFallBackToDefaultsWithANotice(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{ oops");
        SettingsRepository r = repo(dir);
        Preferences prefs = new Preferences();
        r.load(prefs, book());
        assertEquals(Theme.LIGHT, prefs.themeProperty().get());
        assertTrue(r.notice().contains("reset to defaults"));
        Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"theme\":\"NEON\",\"motion\":7,\"history\":\"yes\","
                + "\"profiles\":[{\"id\":\"a\",\"alias\":\"Evil\",\"type\":\"GAMMU\",\"settings\":{\"executable\":\"sh\",\"password\":\"x\","
                + "\"timeoutSeconds\":99999}},{\"type\":\"BOGUS\"},5]}");
        ProfileBook b = book();
        repo(dir).load(new Preferences(), b);
        assertEquals(Theme.LIGHT, new Preferences().themeProperty().get());
        // The value is kept as data; it is validated when the profile is checked or used.
        assertEquals(2, b.profiles().size());
        assertFalse(b.profiles().get(1).settings().containsKey("password"));
        assertFalse(ProviderSchema.validate(ProviderType.GAMMU, b.profiles().get(1).settings()).isEmpty());
    }

    /** CODE-03 */
    @Test
    void settingsOfANewerSinyalAreLeftAloneAndNamed(@TempDir Path dir) throws IOException {
        String newer = "{\"schema\":2,\"theme\":\"DARK\"}";
        Files.writeString(dir.resolve("settings.json"), newer);
        SettingsRepository r = repo(dir);
        Preferences prefs = new Preferences();
        r.load(prefs, book());
        assertEquals(Theme.LIGHT, prefs.themeProperty().get());
        assertTrue(r.notice().contains("settings.json was written by a newer Sinyal"), r.notice());
        assertThrows(IOException.class, () -> r.save(prefs, book()));
        assertEquals(newer, Files.readString(dir.resolve("settings.json")));
    }

    /** SIN-01: upgrading keeps a LAN profile that used plain http, says so, and never uses it. */
    @Test
    void aSavedInsecureAddressIsKeptFlaggedAndUnusable(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"profiles\":[{\"id\":\"p-0000cccc\",\"alias\":\"Phone\","
                + "\"type\":\"ANDROID_GATEWAY\",\"settings\":{\"baseUrl\":\"http://192.168.1.20:8080\",\"username\":\"me\","
                + "\"password.useEnv\":\"true\"}}]}");
        SettingsRepository r = repo(dir);
        ProfileBook b = book();
        r.load(new Preferences(), b);
        ProviderProfile phone = b.find("p-0000cccc").orElseThrow();
        assertEquals("http://192.168.1.20:8080", phone.settings().get("baseUrl"), "nothing the operator typed is lost");
        assertTrue(r.notice().contains("no longer allowed"), r.notice());
        assertFalse(r.notice().contains("192.168"), "the address is not repeated");
        assertThrows(IllegalStateException.class, () -> new io.github.codeexplorer430.sinyal.provider.LiveMode().arm(phone));
        List<String> lookups = new java.util.ArrayList<>();
        SecretStore store = new SecretStore(n -> {
            lookups.add(n);
            return "x";
        });
        store.trustOrigin(phone);
        assertFalse(store.isPresent(phone, ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2)));
        assertTrue(lookups.isEmpty());
        ProfileDraft draft = new ProfileDraft(phone, b.revision());
        draft.setAlias("Phone 2");
        assertThrows(IllegalArgumentException.class, () -> draft.save(b, store), "cannot be saved again as it is");
    }

    @Test
    void legacyCredentialReferencesAreDroppedFlaggedAndNeverLookedUp(@TempDir Path dir) throws IOException {
        Files.writeString(dir.resolve("settings.json"), "{\"schema\":1,\"profiles\":["
                + "{\"id\":\"p-0000aaaa\",\"alias\":\"Old\",\"type\":\"ANDROID_GATEWAY\",\"settings\":{"
                + "\"baseUrl\":\"https://10.0.0.2:8080\",\"username\":\"me\",\"password.env\":\"AWS_SECRET_ACCESS_KEY\"}},"
                + "{\"id\":\"../../x\",\"alias\":\"Tampered id\",\"type\":\"TWILIO\",\"settings\":{}},"
                + "{\"id\":\"p-0000bbbb\",\"alias\":\"Opted in\",\"type\":\"TWILIO\",\"settings\":{\"authToken.useEnv\":\"true\"}}"
                + "]}");
        SettingsRepository r = repo(dir);
        ProfileBook b = book();
        r.load(new Preferences(), b);
        assertEquals(3, b.profiles().size(), "simulator plus the two valid profiles");
        ProviderProfile old = b.find("p-0000aaaa").orElseThrow();
        assertFalse(old.settings().containsKey("password.env"));
        assertTrue(b.needsReconfiguration("p-0000aaaa"));
        assertFalse(b.needsReconfiguration("p-0000bbbb"));
        assertTrue(r.notice().contains("older version") && r.notice().contains("not valid"), r.notice());
        assertFalse(r.notice().contains("AWS_SECRET"), "the dropped name is not repeated anywhere");
        List<String> lookups = new java.util.ArrayList<>();
        SecretStore store = new SecretStore(n -> {
            lookups.add(n);
            return "x";
        });
        ProviderField password = ProviderSchema.fields(ProviderType.ANDROID_GATEWAY).get(2);
        store.trustOrigin(old);
        assertTrue(store.resolve(old, password).isEmpty());
        assertTrue(lookups.isEmpty(), "the old name was never looked up: " + lookups);
        b.replace(new ProviderProfile(old.id(), old.alias(), old.type(), old.settings()));
        assertFalse(b.needsReconfiguration(old.id()), "saving it again clears the flag");
    }

    @Test
    void preferencesClampRetentionAndAResetLeavesHistoryAlone() {
        Preferences p = new Preferences();
        p.setRetentionDays(0);
        assertEquals(Preferences.MIN_RETENTION_DAYS, p.retentionDaysProperty().get());
        p.setRetentionDays(10_000);
        assertEquals(Preferences.MAX_RETENTION_DAYS, p.retentionDaysProperty().get());
        p.themeProperty().set(Theme.DARK);
        p.persistHistoryProperty().set(true);
        p.resetAppearance();
        assertEquals(Theme.LIGHT, p.themeProperty().get());
        assertTrue(p.persistHistoryProperty().get());
        assertEquals(Preferences.MAX_RETENTION_DAYS, p.retentionDaysProperty().get());
        assertEquals(SimulatorScenario.SUCCESS, ProviderProfile.simulator(SimulatorScenario.SUCCESS).scenario());
    }
}
