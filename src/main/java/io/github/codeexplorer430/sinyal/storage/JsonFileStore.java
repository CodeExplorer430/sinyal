package io.github.codeexplorer430.sinyal.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import io.github.codeexplorer430.sinyal.json.StrictJson;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;

/**
 * One versioned JSON file. Reads are strict: oversized, malformed, wrong-schema or non-object
 * files are moved aside (never deleted) and reported as RECOVERED so the app starts on defaults.
 * A file that a newer Sinyal wrote, that cannot be read or that cannot be moved aside is PROTECTED:
 * every save of it fails until it is loaded again or the user deletes it.
 */
public final class JsonFileStore {

    public static final int MAX_BYTES = 1024 * 1024;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;
    private final FileOps ops;
    private final Clock clock;
    private final int schema;
    private final OrderedWriter writer;
    // The next two are used by the caller's thread and the writer's, always under this object's lock, never during a file access.
    /** Why this file must not be written in this session; empty when it may be. */
    private String protection = "";
    /** The file holds entries that the next save would drop. */
    private boolean copyFirst;

    public JsonFileStore(Path file, FileOps ops, Clock clock, int schema) {
        this(file, ops, clock, schema, null);
    }

    /** @param writer when set, {@link #saveLater} and {@link #deleteLater} run on its thread; otherwise they run inline */
    public JsonFileStore(Path file, FileOps ops, Clock clock, int schema, OrderedWriter writer) {
        this.file = file;
        this.ops = ops;
        this.clock = clock;
        this.schema = schema;
        this.writer = writer;
    }

    public Path file() {
        return file;
    }

    public LoadResult load() {
        lift();
        if (Files.notExists(file)) { // not "!exists": that is also the answer when nobody can tell
            return LoadResult.missing();
        }
        byte[] bytes;
        try {
            bytes = ops.read(file, MAX_BYTES);
        } catch (FileOps.TooLargeException e) {
            return setAside("it is larger than any file Sinyal writes");
        } catch (IOException e) {
            return protect(file.getFileName() + " could not be read.");
        }
        try {
            JsonElement root = StrictJson.parse(decode(bytes));
            if (!root.isJsonObject()) {
                return setAside("the file is not a JSON object");
            }
            JsonObject object = root.getAsJsonObject();
            String version = numberAsWritten(object.get("schema")); // 1.9 is not version 1
            if (version.matches("[1-9]\\d*") && (version.length() > 9 || Integer.parseInt(version) > schema)) {
                return protect(file.getFileName() + " was written by a newer Sinyal, and this version cannot use it.");
            }
            if (!version.equals(String.valueOf(schema))) {
                return setAside("unsupported or missing schema version");
            }
            return LoadResult.ok(object);
        } catch (CharacterCodingException | JsonParseException | IllegalStateException | NumberFormatException e) {
            return setAside("the file could not be read as valid JSON");
        }
    }

    private static String numberAsWritten(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsString() : "";
    }

    /** Why nothing is written to this file in this session, for the user; empty when it is written as usual. */
    public synchronized String protection() {
        return protection;
    }

    /** The file holds something the user cannot see here and has no copy of. */
    public synchronized boolean holdsMore() {
        return copyFirst || !protection.isEmpty();
    }

    /**
     * Tells the store how many entries of the loaded file could not be used. The next save would drop them, so it
     * first copies the file.
     *
     * @return what to tell the user; empty when every entry was used
     */
    public synchronized String leftOut(int count) {
        copyFirst = count > 0;
        return count == 0 ? "" : count + (count == 1 ? " entry in " : " entries in ") + file.getFileName()
                + " could not be used and " + (count == 1 ? "is" : "are") + " not shown. Before Sinyal writes this file again, it "
                + "keeps a copy of it, named " + file.getFileName() + ".corrupt-<time>.";
    }

    public void save(JsonObject data) throws IOException {
        boolean copy;
        synchronized (this) {
            if (!protection.isEmpty()) {
                throw new IOException(protection);
            }
            copy = copyFirst;
        }
        JsonObject out = new JsonObject();
        out.addProperty("schema", schema);
        data.entrySet().forEach(e -> {
            if (!"schema".equals(e.getKey())) {
                out.add(e.getKey(), e.getValue());
            }
        });
        byte[] bytes = GSON.toJson(out).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) {
            throw new IOException("Too large to be read back, so it was not written.");
        }
        if (copy) {
            copyAside();
        }
        ops.writeAtomically(file, bytes);
    }

    private void copyAside() throws IOException {
        try {
            ops.writeAtomically(aside(), ops.read(file, MAX_BYTES));
        } catch (IOException e) {
            synchronized (this) {
                if (copyFirst) { // otherwise the user has asked for the file to go in the meantime
                    protect("Some entries in " + file.getFileName() + " could not be used, and the file could not be copied "
                            + "before saving.");
                }
            }
            throw e;
        }
        synchronized (this) {
            copyFirst = false;
        }
    }

    void delete() throws IOException {
        ops.deleteIfExists(file);
    }

    /** Queues a write of this snapshot (or writes now without a writer). Failure is reported to the callback. */
    public void saveLater(JsonObject snapshot, Consumer<IOException> onFailure) {
        saveLater(snapshot, List.of(), onFailure);
    }

    /** @param onSuccess run once this snapshot, or a newer one that replaced it, is on disk */
    public void saveLater(JsonObject snapshot, List<Runnable> onSuccess, Consumer<IOException> onFailure) {
        if (writer != null) {
            writer.save(this, snapshot, onSuccess, onFailure);
            return;
        }
        try {
            save(snapshot);
            onSuccess.forEach(Runnable::run);
        } catch (IOException e) {
            onFailure.accept(e);
        }
    }

    /**
     * Queues removal of the file; it replaces any write still waiting for this file. Only for a deletion the user
     * asked for: it also removes a protected file.
     */
    public void deleteLater(Runnable onSuccess, Consumer<IOException> onFailure) {
        lift(); // now, not when it runs: a save may replace it in the queue and must then be allowed to overwrite the file
        if (writer != null) {
            writer.delete(this, onSuccess, onFailure);
            return;
        }
        try {
            delete();
            onSuccess.run();
        } catch (IOException e) {
            onFailure.accept(e);
        }
    }

    private LoadResult setAside(String reason) {
        Path aside = aside();
        try {
            ops.moveAside(file, aside);
            return LoadResult.recovered("Ignored a damaged " + file.getFileName() + " (" + reason
                    + "). It was kept as " + aside.getFileName() + ".");
        } catch (IOException e) {
            return protect(file.getFileName() + " is damaged (" + reason + ") and could not be moved aside.");
        }
    }

    /** A name that is free: an earlier copy is never replaced. */
    private Path aside() {
        String name = file.getFileName() + ".corrupt-" + clock.millis();
        Path aside = file.resolveSibling(name);
        for (int i = 1; Files.exists(aside, LinkOption.NOFOLLOW_LINKS); i++) {
            aside = file.resolveSibling(name + "-" + i);
        }
        return aside;
    }

    private synchronized LoadResult protect(String why) {
        protection = why + " Sinyal leaves it as it is and writes nothing to it in this session. What you change now lasts only "
                + "until you close Sinyal.";
        return LoadResult.protectedFile(protection);
    }

    private synchronized void lift() {
        protection = "";
        copyFirst = false;
    }

    private static String decode(byte[] data) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString();
    }
}
