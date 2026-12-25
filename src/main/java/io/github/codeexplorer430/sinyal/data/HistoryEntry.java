package io.github.codeexplorer430.sinyal.data;

import io.github.codeexplorer430.sinyal.domain.DeliveryStatus;
import io.github.codeexplorer430.sinyal.domain.Unconfirmed;
import io.github.codeexplorer430.sinyal.provider.ProviderType;
import java.time.Instant;

/**
 * What Sinyal remembers about a send. Deliberately minimal: no message text, no full number, no
 * credentials and no raw provider response. {@code simulated} separates "nothing was sent" from real submissions.
 *
 * @param why the reason of an UNKNOWN entry, or null: other results have none, and older files did not keep it
 */
public record HistoryEntry(String id, Instant at, String providerAlias, ProviderType providerType,
                           String maskedRecipient, int segments, DeliveryStatus status, Unconfirmed why) {

    public boolean simulated() {
        return providerType.isSimulated();
    }
}
