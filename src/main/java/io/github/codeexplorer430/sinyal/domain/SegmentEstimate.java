package io.github.codeexplorer430.sinyal.domain;

import java.util.List;

/**
 * Estimated SMS parts. Carriers and providers may count differently.
 *
 * @param units of the whole text
 * @param parts the units each part uses, in order; empty for an empty text
 */
public record SegmentEstimate(Encoding encoding, int codePoints, int units, List<Integer> parts) {

    public SegmentEstimate {
        parts = List.copyOf(parts);
    }

    public int segments() {
        return parts.size();
    }

    public boolean isMultipart() {
        return segments() > 1;
    }
}
