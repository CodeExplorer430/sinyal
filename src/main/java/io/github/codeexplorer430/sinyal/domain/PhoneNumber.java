package io.github.codeexplorer430.sinyal.domain;

/**
 * One validated recipient. Digits are kept as text so leading zeros survive.
 * Accepts PH mobile numbers (09XXXXXXXXX, +639XXXXXXXXX and the six 08 prefixes of ADR 0017) and explicit international
 * "+" numbers of 8–15 digits. Spaces and hyphens are the only separators.
 */
public record PhoneNumber(String e164, boolean philippine) {

    private static final String PH_HINT =
            "Philippine mobile numbers look like 09171234567 or +639171234567. Of 08, only 0813, 0817 and 0895 to 0898 are mobile.";
    /** The part after 0 or +63. */
    private static final String PH_MOBILE = "(9\\d{9}|8(1[37]|9[5-8])\\d{7})";

    public static ValidationResult<PhoneNumber> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return ValidationResult.fail("Enter a recipient number.");
        }
        String text = raw.replaceAll("^ +| +$", ""); // spaces only: a trimmed line break would hide a bad paste
        StringBuilder compact = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ',' || c == ';') {
                return ValidationResult.fail("Enter one recipient only.");
            }
            if (c == ' ' || c == '-') {
                continue;
            }
            if (c >= '0' && c <= '9' || c == '+' && i == 0) {
                compact.append(c);
            } else if (Character.isISOControl(c) || Character.isWhitespace(c)) {
                return ValidationResult.fail("The number contains control or hidden characters.");
            } else {
                return ValidationResult.fail("Use digits with optional spaces or hyphens.");
            }
        }
        String digits = compact.toString();
        if (digits.startsWith("+63") || digits.startsWith("09") || digits.startsWith("08")) {
            return parsePhilippine(digits);
        }
        if (digits.startsWith("+")) {
            return parseInternational(digits);
        }
        return ValidationResult.fail("Use 09XXXXXXXXX, +639XXXXXXXXX or an international +number.");
    }

    private static ValidationResult<PhoneNumber> parsePhilippine(String digits) {
        if (digits.matches("\\+63" + PH_MOBILE)) {
            return ValidationResult.ok(new PhoneNumber(digits, true));
        }
        if (digits.matches("0" + PH_MOBILE)) {
            return ValidationResult.ok(new PhoneNumber("+63" + digits.substring(1), true));
        }
        return ValidationResult.fail(PH_HINT);
    }

    private static ValidationResult<PhoneNumber> parseInternational(String digits) {
        if (digits.matches("\\+[1-9]\\d{7,14}")) {
            return ValidationResult.ok(new PhoneNumber(digits, false));
        }
        return ValidationResult.fail("International numbers need + and 8–15 digits, not starting with 0.");
    }

    /** Middle digits hidden, for history and confirmations: +63•••••••567. */
    public String masked() {
        return mask(e164);
    }

    public static String mask(String e164) {
        int n = e164.length();
        return e164.substring(0, 3) + "•".repeat(n - 6) + e164.substring(n - 3);
    }
}
