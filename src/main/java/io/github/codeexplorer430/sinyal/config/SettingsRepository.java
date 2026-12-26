package io.github.codeexplorer430.sinyal.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.codeexplorer430.sinyal.provider.ProviderProfile;
import io.github.codeexplorer430.sinyal.provider.ProviderSchema;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.provider.SendSummary;
import io.github.codeexplorer430.sinyal.storage.FileNotice;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.LoadResult;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.beans.property.ReadOnlyStringProperty;

/**
 * Reads and writes settings.json: theme, motion, window, history opt-in, named non-secret profiles and the id of the one
 * last used, which is only a suggestion. Secrets, the selected profile and live mode are never written: every launch
 * starts on the simulator.
 */
public final class SettingsRepository {

    private final JsonFileStore file;
    private static final String SAVE_FAILED = "Settings could not be saved to disk. They will apply for this session only.";
    private final FileNotice notice = new FileNotice();

    public SettingsRepository(JsonFileStore file) {
        this.file = file;
    }

    /** Recovery note from the last load, or that saving failed; empty when all is well. */
    public String notice() {
        return noticeProperty().get();
    }

    public ReadOnlyStringProperty noticeProperty() {
        return notice.textProperty();
    }

    public void dismissNotice() {
        notice.dismiss();
    }

    public void load(Preferences prefs, ProfileBook book) {
        LoadResult result = file.load();
        notice.found(result.note());
        if (result.status() == LoadResult.Status.MISSING) {
            return;
        }
        StringBuilder text = new StringBuilder();
        if (result.status() != LoadResult.Status.OK) {
            useLongestLimit(prefs, text);
            notice.found(result.note() + (result.status() == LoadResult.Status.RECOVERED ? " Settings were reset to defaults. " : " ")
                    + text.toString().strip());
            return;
        }
        JsonObject root = result.data();
        prefs.themeProperty().set(Theme.parse(string(root, "theme"), Theme.LIGHT));
        prefs.motionProperty().set(MotionPreference.parse(string(root, "motion"), MotionPreference.AUTO));
        JsonElement history = root.get("history");
        JsonObject h = history != null && history.isJsonObject() ? history.getAsJsonObject() : new JsonObject();
        prefs.persistHistoryProperty().set(isTrue(h, "persist"));
        int days = wholeDays(h.get("retentionDays"));
        if (days > 0) {
            prefs.setRetentionDays(days);
        } else {
            useLongestLimit(prefs, text);
        }
        prefs.largeTextProperty().set(isTrue(root, "largeText"));
        restoreWindow(root.get("window"), prefs);
        JsonElement list = root.get("profiles");
        int skipped = 0;
        if (list != null && list.isJsonArray()) {
            for (JsonElement e : list.getAsJsonArray()) {
                if (!e.isJsonObject() || !restoreProfile(e.getAsJsonObject(), book)) {
                    skipped++;
                }
            }
        } else if (list != null) {
            skipped = 1;
        }
        book.markUsed(string(root, "lastUsed")); // an unknown id is dropped
        if (book.profiles().stream().anyMatch(p -> book.needsReconfiguration(p.id()))) {
            text.append("Some providers used a credential setting from an older version. It was dropped and never "
                    + "read. Open Settings, SMS providers, and set up their credentials again. ");
        }
        if (book.profiles().stream().map(ProviderProfile::settings)
                .anyMatch(s -> !SendSummary.origins(s).isEmpty() && ProviderSchema.addressProblem(s) != null)) {
            text.append("Some providers use a server address that is no longer allowed, such as http:// on your network. "
                    + "They are kept but cannot be used. Open Settings, SMS providers, and switch them to https. ");
        }
        if (skipped > 0) {
            text.append("Some saved providers are not valid. ").append(file.leftOut(skipped));
        }
        notice.found(text.toString().strip());
    }

    /** An unknown limit must not delete anything, and a guess that is too short would. */
    private static void useLongestLimit(Preferences prefs, StringBuilder text) {
        prefs.setRetentionDays(Preferences.MAX_RETENTION_DAYS);
        text.append("The saved age limit for history could not be used. It is ").append(Preferences.MAX_RETENTION_DAYS)
                .append(" days until you choose another. ");
    }

    /** The number as written, or 0 when it is not a whole number in range. */
    private static int wholeDays(JsonElement e) {
        String text = e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsString() : "";
        int days = text.matches("\\d{1,3}") ? Integer.parseInt(text) : 0;
        return days >= Preferences.MIN_RETENTION_DAYS && days <= Preferences.MAX_RETENTION_DAYS ? days : 0;
    }

    /** Optional, and nothing is lost without it: what cannot be used is left out without a notice. */
    private static void restoreWindow(JsonElement e, Preferences prefs) {
        JsonObject o = e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        WindowState place = new WindowState(number(o, "x"), number(o, "y"), number(o, "width"), number(o, "height"), isTrue(o, "maximized"));
        prefs.windowProperty().set(place.isPossible() ? place : null);
        prefs.menuCollapsedProperty().set(isTrue(o, "menuCollapsed"));
    }

    private static double number(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : Double.NaN;
    }

    private static boolean isTrue(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static boolean restoreProfile(JsonObject o, ProfileBook book) {
        try {
            ProviderType type = ProviderType.valueOf(string(o, "type"));
            Map<String, String> settings = new HashMap<>();
            JsonElement raw = o.get("settings");
            if (raw != null && raw.isJsonObject()) {
                raw.getAsJsonObject().entrySet().forEach(en -> {
                    if (en.getValue().isJsonPrimitive() && en.getValue().getAsJsonPrimitive().isString()) {
                        settings.put(en.getKey(), en.getValue().getAsString());
                    }
                });
            }
            return book.restore(string(o, "id"), string(o, "alias"), type, settings);
        } catch (IllegalArgumentException e) {
            return false; // unknown provider type or invalid profile: skipped
        }
    }

    public void save(Preferences prefs, ProfileBook book) throws IOException {
        file.save(snapshot(prefs, book));
    }

    /** Takes the snapshot now and writes it later. The notice says when that fails. */
    public void saveLater(Preferences prefs, ProfileBook book) {
        saveLater(prefs, book, () -> { });
    }

    /** @param onSaved runs once this is on disk; a failed write sets the notice instead */
    public void saveLater(Preferences prefs, ProfileBook book, Runnable onSaved) {
        file.saveLater(snapshot(prefs, book), List.of(notice::saved, onSaved),
                e -> notice.failed(file.protection().isEmpty() ? SAVE_FAILED : file.protection()));
    }

    private static JsonObject snapshot(Preferences prefs, ProfileBook book) {
        JsonObject root = new JsonObject();
        root.addProperty("theme", prefs.themeProperty().get().name());
        root.addProperty("motion", prefs.motionProperty().get().name());
        root.addProperty("largeText", prefs.largeTextProperty().get());
        JsonObject window = new JsonObject();
        WindowState place = prefs.windowProperty().get();
        if (place != null) {
            window.addProperty("x", place.x());
            window.addProperty("y", place.y());
            window.addProperty("width", place.width());
            window.addProperty("height", place.height());
            window.addProperty("maximized", place.maximized());
        }
        window.addProperty("menuCollapsed", prefs.menuCollapsedProperty().get());
        root.add("window", window);
        JsonObject history = new JsonObject();
        history.addProperty("persist", prefs.persistHistoryProperty().get());
        history.addProperty("retentionDays", prefs.retentionDaysProperty().get());
        root.add("history", history);
        JsonArray profiles = new JsonArray();
        for (ProviderProfile p : book.profiles()) {
            if (p.type().isSimulated()) {
                continue;
            }
            JsonObject o = new JsonObject();
            o.addProperty("id", p.id());
            o.addProperty("alias", p.alias());
            o.addProperty("type", p.type().name());
            JsonObject settings = new JsonObject();
            p.settings().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(en -> settings.addProperty(en.getKey(), en.getValue()));
            o.add("settings", settings);
            profiles.add(o);
        }
        root.add("profiles", profiles);
        if (!book.lastUsedProperty().get().isEmpty()) {
            root.addProperty("lastUsed", book.lastUsedProperty().get());
        }
        return root;
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "";
    }
}
