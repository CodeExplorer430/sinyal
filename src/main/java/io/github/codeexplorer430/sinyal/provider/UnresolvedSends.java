package io.github.codeexplorer430.sinyal.provider;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Live sends that ended UNKNOWN, so the same number and text can be flagged for as long as Sinyal runs.
 * Nothing settles an entry: Sinyal cannot learn what became of it. Kept in memory as hashes under a key
 * made at start, never as number or text. The provider is left out on purpose: a second one can deliver
 * the same message again.
 */
public final class UnresolvedSends {

    static final int MAX = 1000;

    private final Set<String> seen = new HashSet<>();
    private final SecretKeySpec key;
    private boolean full;

    public UnresolvedSends() {
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        key = new SecretKeySpec(random, "HmacSHA256");
    }

    public void add(String e164, String text) {
        String entry = hash(e164, text);
        if (seen.size() < MAX) {
            seen.add(entry);
        } else if (!seen.contains(entry)) {
            full = true;
        }
    }

    /** True for a remembered number and text, and for everything once an entry did not fit. */
    public boolean mayRepeat(String e164, String text) {
        return full || seen.contains(hash(e164, text));
    }

    /** An entry did not fit, so a warning may concern a send that never happened before. */
    public boolean isFull() {
        return full;
    }

    private String hash(String e164, String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal((e164 + "\n" + text).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is required.", e);
        }
    }

    @Override
    public String toString() {
        return "UnresolvedSends[" + seen.size() + "]";
    }
}
