package io.github.codeexplorer430.sinyal.domain;

/** SMS character encoding a text needs. */
public enum Encoding {
    GSM7("GSM-7", 160, 153),
    UNICODE("Unicode", 70, 67);

    private final String label;
    private final int singleCapacity;
    private final int multipartCapacity;

    Encoding(String label, int singleCapacity, int multipartCapacity) {
        this.label = label;
        this.singleCapacity = singleCapacity;
        this.multipartCapacity = multipartCapacity;
    }

    public String label() {
        return label;
    }

    /** Units (septets or UTF-16 units) in one single-part message. */
    public int singleCapacity() {
        return singleCapacity;
    }

    /** Units per part when a message is split (header takes the rest). */
    public int multipartCapacity() {
        return multipartCapacity;
    }
}
