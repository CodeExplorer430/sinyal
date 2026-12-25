package io.github.codeexplorer430.sinyal.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class SegmentEstimatorTest {

    private static SegmentEstimate of(String text) {
        return SegmentEstimator.estimate(text);
    }

    @Test
    void emptyTextIsZeroSegments() {
        assertEquals(0, of("").segments());
    }

    @Test
    void gsmBoundaryAt160And161() {
        assertEquals(1, of("a".repeat(160)).segments());
        assertEquals(Encoding.GSM7, of("a".repeat(160)).encoding());
        assertEquals(2, of("a".repeat(161)).segments());
    }

    @Test
    void extensionCharactersCostTwoSeptets() {
        assertEquals(160, of("€".repeat(80)).units());
        assertEquals(1, of("€".repeat(80)).segments());
        assertEquals(2, of("€".repeat(81)).segments());
    }

    @Test
    void escapePairIsNeverSplitAcrossParts() {
        // 152 + 2 + 152 = 306 septets would fit two parts of 153 if pairs could be cut.
        assertEquals(3, of("a".repeat(152) + "€" + "a".repeat(152)).segments());
    }

    @Test
    void unicodeBoundaryAt70And71() {
        assertEquals(Encoding.UNICODE, of("漢".repeat(70)).encoding());
        assertEquals(1, of("漢".repeat(70)).segments());
        assertEquals(2, of("漢".repeat(71)).segments());
    }

    @Test
    void emojiCountsAsTwoUtf16UnitsButOneCodePoint() {
        SegmentEstimate one = of("😀");
        assertEquals(1, one.codePoints());
        assertEquals(2, one.units());
        assertEquals(1, of("😀".repeat(35)).segments());
        assertEquals(2, of("😀".repeat(36)).segments());
    }

    @Test
    void surrogatePairIsNeverSplitAcrossParts() {
        assertEquals(3, of("漢".repeat(66) + "😀" + "漢".repeat(66)).segments());
    }

    @Test
    void maxLengthEmojiMessage() {
        SegmentEstimate estimate = of("😀".repeat(160));
        assertEquals(160, estimate.codePoints());
        assertEquals(320, estimate.units());
        assertEquals(5, estimate.segments());
    }

    /** REQ-07: what each part really holds. A character of two units moves to the next part when only one unit is left. */
    @Test
    void eachPartKnowsItsOwnFill() {
        assertEquals(List.of(), of("").parts());
        assertEquals(List.of(160), of("a".repeat(160)).parts());
        assertEquals(List.of(153, 8), of("a".repeat(161)).parts());
        assertEquals(List.of(152, 152, 2), of("€".repeat(153)).parts());
        assertEquals(List.of(70), of("漢".repeat(70)).parts());
        assertEquals(List.of(67, 4), of("漢".repeat(71)).parts());
        assertEquals(List.of(66, 66, 2), of("😀".repeat(67)).parts());
    }

    @Test
    void combiningMarkForcesUnicodeAndCountsEachCodePoint() {
        SegmentEstimate estimate = of("e\u0301");
        assertEquals(Encoding.UNICODE, estimate.encoding());
        assertEquals(2, estimate.codePoints());
        assertEquals(2, estimate.units());
    }

    @Test
    void oneNonGsmCharacterSwitchesTheWholeText() {
        assertEquals(Encoding.UNICODE, of("hello 😀").encoding());
        assertEquals(Encoding.GSM7, of("Kumusta! Tapos na ang first Java lab ko.").encoding());
    }

    @Test
    void newlineAndAccentedGsmLettersStayGsm() {
        assertEquals(Encoding.GSM7, of("Café\nñandù £5 @ _").encoding());
    }
}
