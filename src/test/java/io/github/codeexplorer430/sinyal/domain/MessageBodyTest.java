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

    /** PROV-04: a hint only, so ordinary text with dots must stay quiet. */
    @Test
    void findsLinksButNotOrdinaryDots() {
        for (String link : new String[] {"See http://a.example", "https://x.y/z", "WWW.sinyal.example", "go to sinyal.com now", "Sinyal.COM.",
            "shop.example.com.ph", "bit.ly/3xyz", "t.me/abc", "(gma.ph)", "mail me@sinyal.org", "bit.ly", "gcash.app",
            "m.me/sinyal", "wa.me/1"}) {
            assertTrue(MessageBody.hasLink(link), link);
        }
        for (String plain : new String[] {"", "3.5", "ok.thanks", "Php 1,250.00", "Mr.Cruz", "sige.po", "ok.compare", "6 p.m.", "11.30-12.15",
            "24/7", "wait...what", "www", "Sana.Online na ako", "J.Co donuts", "http is a word",
            "node.js/express", "Sat.at/or", "ka.sa/bukas", "text.me", "Text.me/call.me", "ok.apple"}) {
            assertFalse(MessageBody.hasLink(plain), plain);
        }
        assertFalse(MessageBody.hasLink("a".repeat(200_000) + "."), "stays quick for a huge paste");
    }

    @Test
    void allowsNewlinesAndTabs() {
        assertTrue(MessageBody.validate("line one\nline two\tend").isValid());
    }
}
