package io.github.codeexplorer430.sinyal.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Estimates SMS parts. GSM-7 costs one septet per basic character and two for the
 * extension table (^ { } \ [ ~ ] | €). Anything else switches the whole text to
 * UTF-16 units. When splitting, an escape pair or a surrogate pair never straddles
 * two parts.
 */
public final class SegmentEstimator {

    private static final String GSM_BASIC =
            "@\u00A3$\u00A5\u00E8\u00E9\u00F9\u00EC\u00F2\u00C7\n\u00D8\u00F8\r\u00C5\u00E5"
                    + "\u0394_\u03A6\u0393\u039B\u03A9\u03A0\u03A8\u03A3\u0398\u039E"
                    + "\u00C6\u00E6\u00DF\u00C9 !\"#\u00A4%&'()*+,-./0123456789:;<=>?\u00A1"
                    + "ABCDEFGHIJKLMNOPQRSTUVWXYZ\u00C4\u00D6\u00D1\u00DC\u00A7\u00BF"
                    + "abcdefghijklmnopqrstuvwxyz\u00E4\u00F6\u00F1\u00FC\u00E0";
    private static final String GSM_EXTENSION = "^{}\\[~]|\u20AC";

    private SegmentEstimator() {
    }

    public static SegmentEstimate estimate(String text) {
        int[] points = text.codePoints().toArray();
        boolean gsm = true;
        for (int cp : points) {
            if (gsmCost(cp) == 0) {
                gsm = false;
                break;
            }
        }
        Encoding encoding = gsm ? Encoding.GSM7 : Encoding.UNICODE;
        int total = 0;
        for (int cp : points) {
            total += cost(encoding, cp);
        }
        return new SegmentEstimate(encoding, points.length, total, parts(encoding, points, total));
    }

    /** Units per part. A character of two units is never cut in two, so a part may end with one unit free. */
    private static List<Integer> parts(Encoding encoding, int[] points, int total) {
        if (total == 0) {
            return List.of();
        }
        if (total <= encoding.singleCapacity()) {
            return List.of(total);
        }
        List<Integer> parts = new ArrayList<>();
        int used = 0;
        for (int cp : points) {
            int cost = cost(encoding, cp);
            if (used + cost > encoding.multipartCapacity()) {
                parts.add(used);
                used = 0;
            }
            used += cost;
        }
        parts.add(used);
        return parts;
    }

    private static int cost(Encoding encoding, int cp) {
        return encoding == Encoding.GSM7 ? gsmCost(cp) : Character.charCount(cp);
    }

    /** Septets needed in GSM-7, or 0 when the character is not representable. */
    private static int gsmCost(int cp) {
        if (cp > 0xFFFF) {
            return 0;
        }
        if (GSM_BASIC.indexOf(cp) >= 0) {
            return 1;
        }
        return GSM_EXTENSION.indexOf(cp) >= 0 ? 2 : 0;
    }
}
