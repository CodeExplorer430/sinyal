package io.github.codeexplorer430.sinyal.json;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;

/**
 * Reads JSON from outside, local files and provider replies, by the letter of RFC 8259: no comments, single quotes or
 * unquoted names, one document and nothing after it. A repeated name is refused at any depth, because readers disagree
 * about which one counts (ADR 0003). Gson's own {@code JsonParser} is lenient and lets the last one win.
 */
public final class StrictJson {

    private StrictJson() {
    }

    /** @throws JsonParseException without any of the text in its message */
    public static JsonElement parse(String text) {
        try (JsonReader in = new JsonReader(new StringReader(text))) {
            in.setStrictness(Strictness.STRICT);
            JsonElement root = read(in);
            if (in.peek() != JsonToken.END_DOCUMENT) {
                throw new JsonParseException("More than one document.");
            }
            return root;
        } catch (IOException | IllegalStateException | NumberFormatException e) {
            throw new JsonParseException("Not valid JSON.");
        }
    }

    /** The reader limits the depth, so this recursion ends. */
    private static JsonElement read(JsonReader in) throws IOException {
        switch (in.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject();
                in.beginObject();
                while (in.hasNext()) {
                    String name = in.nextName();
                    if (object.has(name)) {
                        throw new JsonParseException("A name is repeated.");
                    }
                    object.add(name, read(in));
                }
                in.endObject();
                return object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray();
                in.beginArray();
                while (in.hasNext()) {
                    array.add(read(in));
                }
                in.endArray();
                return array;
            }
            default -> {
                return JsonParser.parseReader(in); // one value, a number as it was written
            }
        }
    }
}
