package io.github.codeexplorer430.sinyal.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;

/**
 * One versioned JSON file. Reads are strict: oversized, malformed, wrong-schema or non-object
 * files are moved aside (never deleted) and reported as RECOVERED so the app starts on defaults.
 */
public final class JsonFileStore {

    public static final int MAX_BYTES = 1024 * 1024;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;
    private final FileOps ops;
    private final Clock clock;
    private final int schema;
    private final OrderedWriter writer;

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
        if (!Files.exists(file)) {
            return LoadResult.missing();
        }
        try {
            String text = decode(ops.read(file, MAX_BYTES));
            JsonElement root = JsonParser.parseString(text);
            if (!root.isJsonObject()) {
                return setAside("the file is not a JSON object");
            }
            JsonObject object = root.getAsJsonObject();
            JsonElement version = object.get("schema");
            if (version == null || !version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber()
                    || !version.getAsString().equals(String.valueOf(schema))) { // as written: 1.9 is not version 1
                return setAside("unsupported or missing schema version");
            }
            return LoadResult.ok(object);
        } catch (IOException | JsonParseException | IllegalStateException | NumberFormatException e) {
            return setAside("the file could not be read as valid JSON");
        }
    }

    public void save(JsonObject data) throws IOException {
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
        ops.writeAtomically(file, bytes);
    }

    public void delete() throws IOException {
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

    /** Queues removal of the file; it replaces any write still waiting for this file. */
    public void deleteLater(Runnable onSuccess, Consumer<IOException> onFailure) {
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
        Path aside = file.resolveSibling(file.getFileName() + ".corrupt-" + clock.millis());
        try {
            ops.moveAside(file, aside);
            return LoadResult.recovered("Ignored a damaged " + file.getFileName() + " (" + reason
                    + "). It was kept as " + aside.getFileName() + ".");
        } catch (IOException e) {
            return LoadResult.recovered("Ignored a damaged " + file.getFileName() + " (" + reason
                    + ") and could not move it aside.");
        }
    }

    private static String decode(byte[] data) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString();
    }
}
