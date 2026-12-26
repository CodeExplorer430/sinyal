package io.github.codeexplorer430.sinyal.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import io.github.codeexplorer430.sinyal.storage.JsonFileStore;
import io.github.codeexplorer430.sinyal.storage.NioFileOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** UI-23: taking back a deletion, in memory and on disk. */
class HistoryUndoTest {

    private static final Instant NOW = Instant.parse("2026-12-23T04:00:00Z");

    @TempDir Path dir;
    private Instant now = NOW;
    private HistoryBook book;
    private Runnable undo;

    @BeforeEach
    void open() {
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        AtomicInteger next = new AtomicInteger();
        book = new HistoryBook(new JsonFileStore(dir.resolve("h.json"), new NioFileOps(), clock, 1), clock, () -> "id" + next.incrementAndGet());
        book.start(true, 30);
    }

    private void add(int daysAgo) {
        book.record(NOW.minusSeconds(86400L * daysAgo), "P", ProviderType.TWILIO, "+63•••••••567", 1, DeliveryStatus.ACCEPTED);
    }

    private void delete(String... ids) {
        book.delete(List.of(ids), back -> undo = back);
    }

    private List<String> shown() {
        return book.entries().stream().map(HistoryEntry::id).toList();
    }

    private List<String> saved() throws IOException {
        List<String> ids = new ArrayList<>();
        JsonParser.parseString(Files.readString(dir.resolve("h.json"))).getAsJsonObject().getAsJsonArray("entries")
                .forEach(e -> ids.add(e.getAsJsonObject().get("id").getAsString()));
        return ids;
    }

    @Test
    void theEntriesComeBackToTheirPlacesWithTheirIds() throws IOException {
        for (int days = 4; days > 0; days--) {
            add(days); // id1 is the oldest
        }
        delete("id1", "id3");
        assertEquals(List.of("id4", "id2"), saved());
        undo.run();
        assertEquals(List.of("id4", "id3", "id2", "id1"), shown());
        assertEquals(shown(), saved());
        undo.run();
        assertEquals(4, book.entries().size(), "once is enough");
    }

    @Test
    void theAgeLimitStillCounts() throws IOException {
        add(29);
        add(1);
        delete("id1", "id2");
        now = NOW.plusSeconds(86400L * 2);
        undo.run();
        assertEquals(List.of("id2"), shown());
        assertEquals(List.of("id2"), saved());
    }

    /** What was never to be written is not written now either. */
    @Test
    void anEntryOfTheSessionStaysOne() throws IOException {
        book.configure(false, 30);
        add(1);
        book.configure(true, 30);
        add(0);
        delete("id1", "id2");
        undo.run();
        assertEquals(List.of("id2", "id1"), shown());
        assertEquals(List.of("id2"), saved());
    }

    /** The user had the saved history deleted after this entry: it must not find its way back into a file. */
    @Test
    void whatWasErasedInTheMeantimeComesBackForTheSessionOnly() throws IOException {
        add(1);
        delete("id1");
        book.configure(false, 30);
        book.configure(true, 30);
        undo.run();
        assertEquals(List.of("id1"), shown());
        assertEquals(List.of(), saved());

        add(0);
        delete("id2");
        book.clear(() -> { });
        undo.run();
        assertEquals(List.of("id2"), shown());
        assertEquals(List.of(), saved());
    }

    @Test
    void theMaximumHolds() {
        add(20);
        delete("id1");
        for (int i = 0; i < HistoryBook.MAX_ENTRIES; i++) {
            book.entries().add(new HistoryEntry("x" + i, NOW, "P", ProviderType.TWILIO, "+63•••••••567", 1, DeliveryStatus.ACCEPTED, null));
        }
        undo.run();
        assertEquals(HistoryBook.MAX_ENTRIES, book.entries().size(), "the oldest does not fit");
    }
}
