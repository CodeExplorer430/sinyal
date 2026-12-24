package io.github.codeexplorer430.sinyal.provider;

/**
 * Proof that the operator confirmed one exact send in this live session. Single use: {@link LiveMode}
 * accepts it once, and only for a request whose fingerprint matches the one it was issued for.
 */
public record SendAuthorization(String token) {

    @Override
    public String toString() {
        return "SendAuthorization[redacted]";
    }
}
