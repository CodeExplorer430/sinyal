package io.github.codeexplorer430.sinyal.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MessageBodyTest {

    @Test
    void rejectsBlankAndNull() {
        assertFalse(MessageBody.validate(null).isValid());
        assertFalse(MessageBody.validate("").isValid());
        assertFalse(MessageBody.validate(" \n\t ").isValid());
    }

    @Test
    void acceptsExactlyTheLimitAndRejectsOneMore() {
        assertTrue(MessageBody.validate("a".repeat(160)).isValid());
        assertFalse(MessageBody.validate("a".repeat(161)).isValid());
    }

    @Test
    void limitCountsCodePointsNotUtf16Units() {
        assertTrue(MessageBody.validate("😀".repeat(160)).isValid());
        assertFalse(MessageBody.validate("😀".repeat(161)).isValid());
    }

    @Test
    void neverChangesTheText() {
        String text = "  Kumusta!\n  ";
        assertEquals(text, MessageBody.validate(text).value());
    }

    @Test
    void rejectsControlCharactersAndBrokenSurrogates() {
        assertFalse(MessageBody.validate("hi\u0000").isValid());
        assertFalse(MessageBody.validate("hi\u001B[0m").isValid());
        assertFalse(MessageBody.validate("hi\uD83D").isValid());
        assertFalse(MessageBody.validate("\uDE00hi").isValid());
    }

    @Test
    void allowsNewlinesAndTabs() {
        assertTrue(MessageBody.validate("line one\nline two\tend").isValid());
    }
}
