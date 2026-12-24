package io.github.codeexplorer430.sinyal.data;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Counts computed only from the local history list. Simulated and live attempts are counted
 * separately, and an attempt is not a submission: only ACCEPTED and QUEUED mean a provider took the
 * message. Nothing here ever produces a "delivered" number: Sinyal does not know that.
 */
public final class HistoryStats {

    private final Map<DeliveryStatus, Integer> simulated = new EnumMap<>(DeliveryStatus.class);
    private final Map<DeliveryStatus, Integer> live = new EnumMap<>(DeliveryStatus.class);
    private final Map<LocalDate, Integer> perDay = new TreeMap<>();
    private int simulatedTotal;
    private int liveTotal;
    private int liveSegments;

    public HistoryStats(List<HistoryEntry> entries, Clock clock, int days) {
        ZoneId zone = clock.getZone();
        LocalDate today = LocalDate.now(clock);
        for (int i = days - 1; i >= 0; i--) {
            perDay.put(today.minusDays(i), 0);
        }
        for (HistoryEntry e : entries) {
            (e.simulated() ? simulated : live).merge(e.status(), 1, Integer::sum);
            if (e.simulated()) {
                simulatedTotal++;
            } else {
                liveTotal++;
                if (e.status() == DeliveryStatus.ACCEPTED || e.status() == DeliveryStatus.QUEUED) {
                    liveSegments += e.segments();
                }
            }
            LocalDate day = e.at().atZone(zone).toLocalDate();
            perDay.computeIfPresent(day, (d, n) -> n + 1);
        }
    }

    public int simulatedTotal() {
        return simulatedTotal;
    }

    /** Every live send the operator confirmed, whatever came of it. */
    public int liveTotal() {
        return liveTotal;
    }

    public int simulated(DeliveryStatus status) {
        return simulated.getOrDefault(status, 0);
    }

    public int live(DeliveryStatus status) {
        return live.getOrDefault(status, 0);
    }

    /** Estimated parts of the messages a provider accepted or queued. */
    public int liveSegments() {
        return liveSegments;
    }

    /** Attempts per day for the requested window, oldest first, zero-filled. */
    public Map<LocalDate, Integer> perDay() {
        return perDay;
    }

    public boolean isEmpty() {
        return simulatedTotal + liveTotal == 0;
    }
}
