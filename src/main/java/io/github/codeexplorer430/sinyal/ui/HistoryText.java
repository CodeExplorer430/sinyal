package io.github.codeexplorer430.sinyal.ui;

import io.github.codeexplorer430.sinyal.data.HistoryEntry;
import io.github.codeexplorer430.sinyal.ui.components.StatusChip;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** History entries for other programs: tab-separated for the clipboard, CSV for a file. Numbers stay masked. */
final class HistoryText {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", java.util.Locale.ROOT);

    private HistoryText() {
    }

    static String tabbed(List<HistoryEntry> entries, ZoneId zone) {
        return rows(entries, zone).map(row -> String.join("\t", row)).collect(Collectors.joining("\n"));
    }

    /** RFC 4180, with every cell quoted. The mark at the start tells Excel that this is UTF-8, or the dots of the numbers are garbled. */
    static String csv(List<HistoryEntry> entries, ZoneId zone) {
        return rows(entries, zone).map(row -> row.stream().map(cell -> '"' + cell.replace("\"", "\"\"") + '"')
                .collect(Collectors.joining(",")) + "\r\n").collect(Collectors.joining("", "\uFEFF", ""));
    }

    private static Stream<List<String>> rows(List<HistoryEntry> entries, ZoneId zone) {
        return Stream.concat(Stream.of(List.of("When (" + zone + ")", "Provider", "To (masked, without +)", "Parts", "Result", "Reason")),
                entries.stream().map(e -> List.of(TIME.format(e.at().atZone(zone)), harmless(e.providerAlias()),
                        harmless(withoutPlus(e.maskedRecipient())), String.valueOf(e.segments()),
                        harmless(StatusChip.text(e.status(), e.simulated())), e.why() == null ? "" : e.why().code())));
    }

    /** Every number starts with one, and an apostrophe in front of all of them would be the uglier protection. */
    private static String withoutPlus(String masked) {
        return masked.startsWith("+") ? masked.substring(1) : masked;
    }

    /** A spreadsheet takes a cell that starts like this for a formula, also one from a file. */
    private static String harmless(String cell) {
        return !cell.isEmpty() && "=+-@\t\r".indexOf(cell.charAt(0)) >= 0 ? "'" + cell : cell;
    }
}
