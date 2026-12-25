package io.github.codeexplorer430.sinyal.domain;

import java.util.regex.Pattern;

/** Validation for message text. The text is never trimmed, normalised or truncated. */
public final class MessageBody {

    /** Sinyal's own limit, in Unicode code points. */
    public static final int MAX_CODE_POINTS = 160;

    /** Only endings that are rarely words after a full stop. Others, such as shop.online, are missed on purpose. */
    private static final Pattern LINK = Pattern.compile("https?://|\\bwww\\.\\w|\\b(?:t|m|wa)\\.me/"
            + "|[a-z0-9]\\.(?:com|net|org|edu|gov|ph|io|biz|xyz|app|ly)\\b", Pattern.CASE_INSENSITIVE);

    private MessageBody() {
    }

    /** For a hint, never to refuse a text: a web address, or a common domain name. */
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
