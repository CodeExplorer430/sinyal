package io.github.codeexplorer430.sinyal.net;

/** Exit code and bounded output of a finished command. {@code inputDelivered} is false when it closed stdin early. */
public record ProcessResult(int exitCode, String output, boolean inputDelivered) {

    @Override
    public String toString() {
        return "ProcessResult[exit " + exitCode + "]";
    }
}
