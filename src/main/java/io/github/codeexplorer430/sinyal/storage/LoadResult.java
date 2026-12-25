package io.github.codeexplorer430.sinyal.storage;

import com.google.gson.JsonObject;

/** Outcome of reading a store file. {@code data} is null unless {@code status} is OK. */
public record LoadResult(Status status, JsonObject data, String note) {

    /** How the file looked. RECOVERED: damaged and set aside. PROTECTED: left as it is and not written in this session. */
    public enum Status { MISSING, OK, RECOVERED, PROTECTED }

    static LoadResult missing() {
        return new LoadResult(Status.MISSING, null, "");
    }

    static LoadResult ok(JsonObject data) {
        return new LoadResult(Status.OK, data, "");
    }

    static LoadResult recovered(String note) {
        return new LoadResult(Status.RECOVERED, null, note);
    }

    static LoadResult protectedFile(String note) {
        return new LoadResult(Status.PROTECTED, null, note);
    }
}
