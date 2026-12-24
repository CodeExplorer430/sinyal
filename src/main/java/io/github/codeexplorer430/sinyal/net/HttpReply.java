package io.github.codeexplorer430.sinyal.net;

/** Status and (bounded) body of a response. {@code truncated} means the body exceeded the cap. */
public record HttpReply(int status, String body, boolean truncated) {

    @Override
    public String toString() {
        return "HttpReply[" + status + "]";
    }
}
