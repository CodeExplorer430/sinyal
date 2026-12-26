package io.github.codeexplorer430.sinyal.domain;

/** Why nobody can say whether a message went out. The code never changes: it stands in history files and in problem reports. */
public enum Unconfirmed {
    NO_ANSWER("no-answer", "No answer came back after the message was handed over."),
    UNCLEAR_ANSWER("unclear-answer", "An answer came back, but it does not say whether the message was taken."),
    PARTLY_TAKEN("partly-taken", "Some parts of the message were taken and others were not."),
    CLOSED_EARLY("closed-early", "Sinyal was closed before the answer came."),
    ENDED_EARLY("ended-early", "The send broke off before there was a result.");

    private final String code;
    private final String explanation;

    Unconfirmed(String code, String explanation) {
        this.code = code;
        this.explanation = explanation;
    }

    public String code() {
        return code;
    }

    public String explanation() {
        return explanation;
    }

    /** Null for a code that this version does not know. */
    public static Unconfirmed of(String code) {
        for (Unconfirmed why : values()) {
            if (why.code.equals(code)) {
                return why;
            }
        }
        return null;
    }
}
