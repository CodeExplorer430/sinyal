package io.github.codeexplorer430.sinyal.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.SendOutcome;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.storage.FileNotice;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.LoadResult;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * Send history, newest first. Lives in memory. Only records made while saving is on are written to
 * disk: turning it on never reaches back to earlier ones. Entries older than the retention window are
 * dropped on load, on every change and whenever {@link #expire} is called.
 */
public final class HistoryBook {

    public static final int MAX_ENTRIES = 1000;
    private static final String SAVE_FAILED = "History could not be saved to disk. Until that works, new entries last for this session "
            + "only and an entry you deleted may come back. Sinyal tries again with the next change and when you close it.";

    private final ObservableList<HistoryEntry> entries = FXCollections.observableArrayList();
    private final FileNotice notice = new FileNotice();
    private final JsonFileStore file;
    private final Clock clock;
    private final Supplier<String> ids;
    /** Records made while saving was off, or kept after it was turned off. Never written. */
    private final Set<String> sessionOnly = new HashSet<>();
    private boolean persistent;
    private boolean fileRemoved;
    /** How often the user had the saved history deleted. What was deleted before that is not written again. */
    private int erased;
    /** The notice is about a copy that was set aside, so it holds even when the file itself is deleted. */
    private boolean copyKept;
    /** Until a write works again; a retry that is still waiting changes nothing. */
    private boolean saveFailed;
    private int retentionDays = 30;

    public HistoryBook(JsonFileStore file, Clock clock) {
        this(file, clock, () -> "h-" + UUID.randomUUID().toString().substring(0, 8));
    }

    public HistoryBook(JsonFileStore file, Clock clock, Supplier<String> ids) {
        this.file = file;
        this.clock = clock;
        this.ids = ids;
    }

    public ObservableList<HistoryEntry> entries() {
        return entries;
    }

    public ReadOnlyStringProperty noticeProperty() {
        return notice.textProperty();
    }

    public void dismissNotice() {
        notice.dismiss();
    }

    public boolean isPersistent() {
        return persistent;
    }

    /** Whether a new entry can be expected on disk: saving is on, Sinyal may write the file, and the last write that ended worked. */
    public boolean isSaving() {
        return persistent && file != null && file.protection().isEmpty() && !saveFailed;
    }

    public int retentionDays() {
        return retentionDays;
    }

    /** The one read at startup. Writes nothing unless entries expired. */
    public void start(boolean persist, int days) {
        persistent = persist;
        retentionDays = days;
        load();
        if (hasLeftoverFile()) {
            notice.found("A saved history file is still in the data folder although saving is off. Turn saving on to use it "
                    + "again: entries older than the age limit beside it, now " + days + " days, are then deleted. Or delete history.json: "
                    + "Settings, Privacy, \"Delete leftover files\".");
        }
    }

    /** A saved file from before, while saving is off. Sinyal leaves it alone. */
    public boolean hasLeftoverFile() {
        return !persistent && file != null && file.file().toFile().exists();
    }

    /** Opting out deletes the file at once. Opting in saves what is recorded from now on. */
    public void configure(boolean persist, int days) {
        boolean wasPersistent = persistent;
        persistent = persist;
        retentionDays = days;
        expire();
        if (persist) {
            if (!wasPersistent && !fileRemoved) {
                load();
            }
            save(List.of());
        } else if (wasPersistent) {
            entries.forEach(e -> sessionOnly.add(e.id()));
            deleteFile(() -> { });
        }
    }

    public HistoryEntry record(Instant at, String alias, ProviderType type, String maskedRecipient, int segments,
                               DeliveryStatus status) {
        return record(at, alias, type, maskedRecipient, segments, new SendOutcome(status, ""));
    }

    public HistoryEntry record(Instant at, String alias, ProviderType type, String maskedRecipient, int segments,
                               SendOutcome outcome) {
        HistoryEntry entry = new HistoryEntry(ids.get(), at, alias, type, maskedRecipient, segments, outcome.status(), outcome.why());
        if (!persistent) {
            sessionOnly.add(entry.id());
        }
        entries.add(0, entry);
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(entries.size() - 1);
        }
        expire();
        forgetRemoved();
        save(List.of());
        return entry;
    }

    /**
     * @param onDeleted runs once the entries are gone, on disk either, and gets what puts them back; a failed write sets
     *     the notice instead
     */
    public boolean delete(Collection<String> ids, Consumer<Runnable> onDeleted) {
        List<HistoryEntry> gone = entries.stream().filter(e -> ids.contains(e.id())).toList();
        if (gone.isEmpty()) {
            return false;
        }
        Set<String> unsaved = new HashSet<>(sessionOnly);
        int before = erased;
        entries.removeAll(gone);
        forgetRemoved();
        Runnable done = () -> onDeleted.accept(() -> putBack(gone, e -> unsaved.contains(e.id()) || erased != before));
        if (persistent && gone.stream().anyMatch(e -> !unsaved.contains(e.id()))) {
            save(List.of(done));
        } else {
            done.run();
        }
        return true;
    }

    /** @param unsaved which of them must not be written */
    private void putBack(List<HistoryEntry> deleted, Predicate<HistoryEntry> unsaved) {
        List<HistoryEntry> all = new ArrayList<>(entries);
        for (HistoryEntry back : deleted) {
            if (all.stream().noneMatch(e -> e.id().equals(back.id()))) {
                int place = 0;
                while (place < all.size() && !all.get(place).at().isBefore(back.at())) {
                    place++;
                }
                all.add(place, back);
                if (unsaved.test(back)) {
                    sessionOnly.add(back.id());
                }
            }
        }
        all.removeIf(olderThan(retentionDays));
        entries.setAll(all.subList(0, Math.min(all.size(), MAX_ENTRIES))); // one change: the pages rebuild on each
        forgetRemoved();
        save(List.of());
    }

    /** @param onCleared runs once nothing is left, on disk either; a failed delete sets the notice instead */
    public void clear(Runnable onCleared) {
        entries.clear();
        sessionOnly.clear();
        if (persistent) {
            deleteFile(onCleared);
        } else {
            onCleared.run();
        }
    }

    /** Drops entries older than the retention window. */
    public void expire() {
        if (entries.removeIf(olderThan(retentionDays))) {
            forgetRemoved();
            save(List.of());
        }
    }

    /** How many saved entries an age limit of so many days would delete now. */
    public long savedOlderThan(int days) {
        return entries.stream().filter(olderThan(days)).filter(e -> !sessionOnly.contains(e.id())).count();
    }

    private Predicate<HistoryEntry> olderThan(int days) {
        Instant cutoff = clock.instant().minus(Duration.ofDays(days));
        return e -> e.at().isBefore(cutoff);
    }

    /** For a question before deleting: the file holds entries that are not on the screen. Empty when it does not. */
    public String hiddenEntriesWarning() {
        return !persistent || file == null || !file.holdsMore() ? ""
                : " This also deletes what " + file.file().getFileName() + " holds and Sinyal cannot show.";
    }

    private void forgetRemoved() {
        sessionOnly.retainAll(entries.stream().map(HistoryEntry::id).collect(Collectors.toSet()));
    }

    private void load() {
        notice.found("");
        if (file == null || !persistent) {
            return;
        }
        LoadResult result = file.load();
        copyKept = result.status() == LoadResult.Status.RECOVERED;
        if (copyKept) {
            notice.found(result.note() + " History starts empty.");
            return;
        }
        if (result.status() != LoadResult.Status.OK) {
            notice.found(result.note());
            return;
        }
        JsonElement list = result.data().get("entries");
        int damaged = 0;
        List<HistoryEntry> all = new ArrayList<>(entries);
        Set<String> known = all.stream().map(HistoryEntry::id).collect(Collectors.toCollection(HashSet::new));
        if (list != null && list.isJsonArray()) {
            for (JsonElement e : list.getAsJsonArray()) {
                HistoryEntry entry = e.isJsonObject() ? restore(e.getAsJsonObject()) : null;
                if (entry == null || known.contains(entry.id())) {
                    damaged++;
                } else if (all.size() < MAX_ENTRIES) {
                    all.add(entry);
                    known.add(entry.id());
                }
            }
        } else if (list != null) {
            damaged = 1;
        }
        all.sort(Comparator.comparing(HistoryEntry::at).reversed());
        boolean aged = all.removeIf(olderThan(retentionDays));
        entries.setAll(all); // one change: the pages rebuild on each
        notice.found(file.leftOut(damaged)); // before the save
        if (aged) {
            forgetRemoved();
            save(List.of());
        }
    }

    /** Null when it cannot be used. */
    private static HistoryEntry restore(JsonObject o) {
        try {
            String id = text(o, "id");
            ProviderType type = ProviderType.valueOf(text(o, "type"));
            DeliveryStatus status = DeliveryStatus.valueOf(text(o, "status"));
            String masked = text(o, "to");
            String alias = text(o, "provider");
            JsonPrimitive parts = o.getAsJsonPrimitive("segments");
            int segments = parts.isNumber() ? Integer.parseInt(parts.getAsString()) : 0; // as written: 1.9 is not 1
            Instant at = Instant.parse(text(o, "at"));
            // Anything that does not look like a masked number is dropped rather than shown.
            if (!masked.matches("[+0-9•]{6,20}") || masked.chars().filter(Character::isDigit).count() > 6
                    || alias.length() > 40
                    || alias.chars().anyMatch(Character::isISOControl) || segments < 1 || segments > 10 || id.isBlank()) {
                return null;
            }
            Unconfirmed why = status == DeliveryStatus.UNKNOWN && o.has("why") ? Unconfirmed.of(text(o, "why")) : null;
            return new HistoryEntry(id, at, alias, type, masked, segments, status, why);
        } catch (RuntimeException e) {
            return null; // damaged record
        }
    }

    /** Text only: a number or a list in its place is a damaged record, not something to convert. */
    private static String text(JsonObject o, String key) {
        JsonPrimitive value = o.getAsJsonPrimitive(key);
        if (!value.isString()) {
            throw new IllegalArgumentException(key);
        }
        return value.getAsString();
    }

    private void save(List<Runnable> onSaved) {
        if (file == null || !persistent) {
            onSaved.forEach(Runnable::run);
            return;
        }
        JsonArray array = new JsonArray();
        for (HistoryEntry e : entries) {
            if (sessionOnly.contains(e.id())) {
                continue;
            }
            JsonObject o = new JsonObject();
            o.addProperty("id", e.id());
            o.addProperty("at", e.at().toString());
            o.addProperty("provider", e.providerAlias());
            o.addProperty("type", e.providerType().name());
            o.addProperty("to", e.maskedRecipient());
            o.addProperty("segments", e.segments());
            o.addProperty("status", e.status().name());
            if (e.why() != null) {
                o.addProperty("why", e.why().code());
            }
            array.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("entries", array);
        fileRemoved = false;
        List<Runnable> done = new ArrayList<>(onSaved);
        done.add(() -> {
            saveFailed = false;
            notice.saved();
        });
        file.saveLater(root, done, e -> {
            saveFailed = true;
            notice.failed(file.protection().isEmpty() ? SAVE_FAILED : file.protection());
        });
    }

    private void deleteFile(Runnable onDeleted) {
        erased++;
        fileRemoved = true; // a delete may still be queued: never read the old file back in the meantime
        if (file == null) {
            onDeleted.run();
            return;
        }
        file.deleteLater(() -> {
            notice.saved();
            if (!copyKept) {
                notice.found("");
            }
            onDeleted.run();
        }, e -> notice.failed("The saved history file could not be deleted. Settings, Privacy opens the data folder, so that you can delete it there."));
    }
}
