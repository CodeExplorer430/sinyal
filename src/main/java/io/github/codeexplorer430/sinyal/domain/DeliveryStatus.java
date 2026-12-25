package io.github.codeexplorer430.sinyal.domain;

/** What Sinyal can honestly say about a send. None of these means "delivered". */
public enum DeliveryStatus {
    SIMULATED("Simulated", "✓"),
    SUBMITTING("Submitting", "…"),
    ACCEPTED("Accepted by provider", "✓"),
    QUEUED("Queued", "✓"),
    REJECTED("Rejected", "×"),
    UNAVAILABLE("Unavailable", "!"),
    /** Nobody can say whether the message went out; {@link SendOutcome#why()} says why not. */
    UNKNOWN("Not confirmed", "?");

    private final String label;
    private final String symbol;

    DeliveryStatus(String label, String symbol) {
        this.label = label;
        this.symbol = symbol;
    }

    public String label() {
        return label;
    }

    /** Text symbol so status never depends on colour alone. */
    public String symbol() {
        return symbol;
    }
}
