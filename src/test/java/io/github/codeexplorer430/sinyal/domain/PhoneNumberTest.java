package io.github.codeexplorer430.sinyal.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumberTest {

    /** ADR 0017: six 08 prefixes are mobile numbers; the rest of 08 is not. */
    @Test
    void acceptsExactlyTheMobileNumbersThatStartWith08() {
        for (int n = 0; n < 100; n++) {
            String two = String.format("%02d", n);
            boolean mobile = java.util.List.of("13", "17", "95", "96", "97", "98").contains(two);
            for (String raw : new String[] {"08" + two + "1234567", "+638" + two + "1234567", "08" + two + " 123-4567"}) {
                var result = PhoneNumber.parse(raw);
                assertEquals(mobile, result.isValid(), raw);
                if (mobile) {
                    assertEquals("+638" + two + "1234567", result.value().e164(), raw);
                    assertTrue(result.value().philippine());
                    assertEquals("+63•••••••567", result.value().masked());
                } else {
                    assertTrue(result.error().contains("0813"), "says which 08 numbers are mobile: " + result.error());
                }
            }
        }
        for (String raw : new String[] {"0813123456", "081312345678", "+63813123456", "+6381312345678", "+630813123456", "8131234567", "638131234567"}) {
            assertFalse(PhoneNumber.parse(raw).isValid(), raw);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"09171234567", "+639171234567", "0917 123 4567", "0917-123-4567", "+63 917 123 4567",
            "  09171234567  "})
    void acceptsPhilippineMobileForms(String raw) {
        var result = PhoneNumber.parse(raw);
        assertTrue(result.isValid(), raw);
        assertEquals("+639171234567", result.value().e164());
        assertTrue(result.value().philippine());
    }

    @ParameterizedTest
    @ValueSource(strings = {"+14155552671", "+442071838750", "+81 3 1234 5678", "+12345678"})
    void acceptsPlausibleInternationalNumbers(String raw) {
        var result = PhoneNumber.parse(raw);
        assertTrue(result.isValid(), raw);
        assertFalse(result.value().philippine());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "0917123456", "091712345678", "+63917123456", "+6391712345678",
            "+6321234567", "63917123456", "9171234567", "+1234567", "+1234567890123456", "+0123456789",
            "0917123456a", "09171234567,09181234567", "09171234567;09181234567", "0917(123)4567",
            "０９１７１２３４５６７", "0917\n1234567", "0917\u00001234567", "0917\u200B1234567", "0917\t1234567",
            "++639171234567", "0917+1234567", "02 8123 4567"})
    void rejectsMalformedNumbers(String raw) {
        var result = PhoneNumber.parse(raw);
        assertFalse(result.isValid(), raw);
        assertTrue(result.error() != null && !result.error().isBlank());
    }

    /** SIN-08: a control character is refused wherever it is, not trimmed away. */
    @ParameterizedTest
    @ValueSource(strings = {"09171234567\n", "09171234567\r", "09171234567\r\n", "\t09171234567", "\n09171234567",
            "09171234567\t", " \u000009171234567", "09171234567\u007F", "\u008509171234567", "09171234567\u2028",
            "+639171234567 \n"})
    void refusesControlCharactersAtTheEndsToo(String raw) {
        assertEquals("The number contains control or hidden characters.", PhoneNumber.parse(raw).error());
    }

    @Test
    void rejectsNull() {
        assertFalse(PhoneNumber.parse(null).isValid());
    }

    @Test
    void multipleRecipientsGetATargetedMessage() {
        assertEquals("Enter one recipient only.", PhoneNumber.parse("09171234567, 09181234567").error());
    }

    @Test
    void keepsLeadingZerosAsText() {
        assertEquals("+639001234567", PhoneNumber.parse("09001234567").value().e164());
    }

    @Test
    void masksTheMiddleDigits() {
        assertEquals("+63•••••••567", PhoneNumber.parse("+639171234567").value().masked());
    }
}
