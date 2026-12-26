package io.github.codeexplorer430.sinyal.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** UI-22: what leaves History for the clipboard or a file. */
class HistoryTextTest {

    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    private static HistoryEntry entry(String alias, String to, ProviderType type) {
        return new HistoryEntry("h-1", Instant.parse("2026-12-23T20:00:05Z"), alias, type, to, 2, DeliveryStatus.REJECTED, null);
    }

    @Test
    void csvQuotesEveryCellAndEndsEveryLine() {
        assertEquals("\uFEFF\"When (Asia/Manila)\",\"Provider\",\"To (masked, without +)\",\"Parts\",\"Result\",\"Reason\"\r\n"
                + "\"2026-12-24 04:00:05\",\"My \"\"old\"\" phone, blue\",\"63•••••••567\",\"2\",\"Rejected\",\"\"\r\n"
                + "\"2026-12-24 04:00:05\",\"Local simulator\",\"63•••••••567\",\"2\",\"Simulated: rejected\",\"\"\r\n",
                HistoryText.csv(List.of(entry("My \"old\" phone, blue", "+63•••••••567", ProviderType.TWILIO),
                        entry("Local simulator", "+63•••••••567", ProviderType.SIMULATOR)), MANILA));
    }

    @Test
    void theClipboardGetsTabsAndAHeader() {
        assertEquals("When (Asia/Manila)\tProvider\tTo (masked, without +)\tParts\tResult\tReason\n"
                + "2026-12-24 04:00:05\tMine\t63•••••••567\t2\tRejected\t",
                HistoryText.tabbed(List.of(entry("Mine", "+63•••••••567", ProviderType.TWILIO)), MANILA));
    }

    /** OWN-1: "Not confirmed" alone does not help whoever reads the file. */
    @Test
    void anUnconfirmedEntryCarriesItsReason() {
        HistoryEntry e = new HistoryEntry("h-1", Instant.parse("2026-12-23T20:00:05Z"), "Mine", ProviderType.TWILIO,
                "+63•••••••567", 1, DeliveryStatus.UNKNOWN, Unconfirmed.CLOSED_EARLY);
        assertTrue(HistoryText.csv(List.of(e), MANILA).endsWith("\"Not confirmed\",\"closed-early\"\r\n"));
        assertTrue(HistoryText.tabbed(List.of(e), MANILA).endsWith("\tNot confirmed\tclosed-early"));
    }

    /** The name of a provider is free text, and a history file can be changed by others. */
    @ParameterizedTest
    @ValueSource(strings = {"=1+1", "+1", "-1", "@SUM(1)", "\t=1", "\r=1"})
    void noCellIsAFormula(String text) {
        for (String out : List.of(HistoryText.csv(List.of(entry(text, "+" + text, ProviderType.TWILIO)), MANILA),
                HistoryText.tabbed(List.of(entry(text, "+" + text, ProviderType.TWILIO)), MANILA))) {
            assertEquals(3, out.split("'", -1).length, "the name and the number: " + out);
        }
        assertTrue(HistoryText.csv(List.of(entry(text, text, ProviderType.TWILIO)), MANILA).contains("\"'" + text + "\""));
    }
}
