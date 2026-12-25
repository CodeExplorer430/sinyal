package io.github.codeexplorer430.sinyal.domain;

import java.util.regex.Pattern;

/** Validation for message text. The text is never trimmed, normalised or truncated. */
public final class MessageBody {

    /** Sinyal's own limit, in Unicode code points. */
    public static final int MAX_CODE_POINTS = 160;

    /** Endings that are also ordinary words ("me", "online") count only with a path behind them, as in t.me/abc. */
    private static final Pattern LINK = Pattern.compile("https?://|\\bwww\\.\\w|[a-z0-9]\\.(?:(?:com|net|org|edu|gov|ph|io|biz|xyz)\\b"
            + "|(?:[a-z]{2}|app|link|info|shop|site|online|store|top|club|page|dev)/\\w)", Pattern.CASE_INSENSITIVE);

    private MessageBody() {
    }

    /** For a hint, never to refuse a text: a web address, or a clear domain name. */
    public static boolean hasLink(String text) {
        return LINK.matcher(text).find();
    }

    public static ValidationResult<String> validate(String text) {
        if (text == null || text.isBlank()) {
            return ValidationResult.fail("Enter a message.");
        }
        int count = text.codePointCount(0, text.length());
        if (count > MAX_CODE_POINTS) {
            return ValidationResult.fail("The message has " + count + " characters. Sinyal allows "
                    + MAX_CODE_POINTS + " and does not shorten text for you.");
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t') {
                return ValidationResult.fail("The message contains a control character.");
            }
            if (Character.isHighSurrogate(c) && !(i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1)))
                    || Character.isLowSurrogate(c) && !(i > 0 && Character.isHighSurrogate(text.charAt(i - 1)))) {
                return ValidationResult.fail("The message contains a broken character.");
            }
        }
        return ValidationResult.ok(text);
    }
}
