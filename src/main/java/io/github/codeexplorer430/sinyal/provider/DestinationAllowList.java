package io.github.codeexplorer430.sinyal.provider;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Full canonical numbers the operator allows live sending to, for one profile at one revision.
 * Memory only: never written, logged or hashed. Any change of profile or revision empties it.
 */
final class DestinationAllowList {

    static final int MAX = 50;

    private String profileId = "";
    private int revision;
    private final Set<String> numbers = new LinkedHashSet<>();

    /** @return false when the list is full */
    synchronized boolean add(String id, int rev, String e164) {
        rebind(id, rev);
        return numbers.contains(e164) || numbers.size() < MAX && numbers.add(e164);
    }

    synchronized boolean contains(String id, int rev, String e164) {
        return matches(id, rev) && numbers.contains(e164);
    }

    synchronized boolean remove(String id, int rev, String e164) {
        return matches(id, rev) && numbers.remove(e164);
    }

    synchronized List<String> snapshot(String id, int rev) {
        return matches(id, rev) ? new ArrayList<>(numbers) : List.of();
    }

    synchronized void clear() {
        numbers.clear();
        profileId = "";
    }

    private boolean matches(String id, int rev) {
        return profileId.equals(id) && revision == rev;
    }

    private void rebind(String id, int rev) {
        if (!matches(id, rev)) {
            numbers.clear();
            profileId = id;
            revision = rev;
        }
    }

    @Override
    public String toString() {
        return "DestinationAllowList[redacted]";
    }
}
