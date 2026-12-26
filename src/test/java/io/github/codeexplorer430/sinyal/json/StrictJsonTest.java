package io.github.codeexplorer430.sinyal.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** REQ-08: what Gson's own parser would let through. */
class StrictJsonTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "", " ", "{", "{\"a\":1", "{\"a\":1,}", "[1,]", "[1,,2]", // not whole
            "{\"a\":1} // secret", "/* secret */ {}", "# secret\n{}", // comments
            "{'a':1}", "{\"a\":'secret'}", "{a:1}", "{\"a\":secret}", // quotes
            "{\"a\"=1}", "{\"a\":1;\"b\":2}", "{\"a\":TRUE}", "{\"a\":NaN}", "{\"a\":01}", "{\"a\":+1}",
            "{\"a\":\"line\nbreak\"}", "{\"a\":\"\\'\"}", ")]}'\n{}",
            "{} {}", "{}secret", "{}]", "1 2", // more than one document
            "{\"a\":1,\"a\":1}", "{\"a\":1,\"\\u0061\":2}", "{\"x\":{\"a\":1,\"b\":2,\"a\":null}}", "{\"x\":[[{\"a\":1,\"a\":2}]]}"})
    void refusesWhatIsNotJsonAndEveryRepeatedName(String text) {
        JsonParseException e = assertThrows(JsonParseException.class, () -> StrictJson.parse(text));
        assertFalse((e.getMessage() + e.getCause()).contains("secret"), "the text never reaches the message");
    }

    @Test
    void refusesEndlessDepthWithoutBreaking() {
        assertThrows(JsonParseException.class, () -> StrictJson.parse("[".repeat(100_000)));
        assertThrows(JsonParseException.class, () -> StrictJson.parse("{\"a\":".repeat(100_000)));
    }

    @Test
    void readsJsonAndKeepsNumbersAsWritten() {
        String text = " {\"a\":[1.90,-2e0,true,null,\"\\u0007 ñ 😀 \\\"\"],\"b\":{\"a\":{}},\"c\":[]}\r\n";
        assertEquals("{\"a\":[1.90,-2e0,true,null,\"\\u0007 ñ 😀 \\\"\"],\"b\":{\"a\":{}},\"c\":[]}", StrictJson.parse(text).toString());
        assertEquals("1.90", StrictJson.parse(text).getAsJsonObject().getAsJsonArray("a").get(0).getAsString());
    }

    /** The way JsonFileStore writes, with every character that a text can hold. */
    @Test
    void readsBackWhatSinyalWrites() {
        StringBuilder all = new StringBuilder();
        for (char c = 0; c < 0xD800; c++) {
            all.append(c);
        }
        JsonObject o = new JsonObject();
        o.addProperty(all.toString(), all.toString());
        o.addProperty("schema", 1);
        String written = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o);
        assertEquals(o, StrictJson.parse(written));
    }
}
