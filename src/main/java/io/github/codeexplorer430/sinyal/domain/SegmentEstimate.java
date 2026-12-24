package io.github.codeexplorer430.sinyal.domain;

/** Estimated SMS parts. Carriers and providers may count differently. */
public record SegmentEstimate(Encoding encoding, int codePoints, int units, int segments) {

    public boolean isMultipart() {
        return segments > 1;
    }
}
