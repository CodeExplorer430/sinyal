package io.github.codeexplorer430.sinyal.provider;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UnresolvedSendsTest {

    @Test
    void remembersEachNumberAndTextAndNothingElse() {
        UnresolvedSends sends = new UnresolvedSends();
        sends.add("+639171234567", "Hello");
        sends.add("+639281234567", "Bye");
        assertTrue(sends.mayRepeat("+639171234567", "Hello"));
        assertTrue(sends.mayRepeat("+639281234567", "Bye"));
        assertFalse(sends.mayRepeat("+639171234567", "Bye"));
        assertFalse(sends.mayRepeat("+639171234567", "Hello!"), "a reworded text is another message");
        assertFalse(sends.toString().contains("639"), sends.toString());
    }

    @Test
    void warnsAboutEverythingOnceAnEntryDoesNotFit() {
        UnresolvedSends sends = new UnresolvedSends();
        for (int i = 0; i < UnresolvedSends.MAX; i++) {
            sends.add("+639171234567", "text " + i);
        }
        assertFalse(sends.isFull());
        assertFalse(sends.mayRepeat("+639171234567", "new"));
        sends.add("+639171234567", "text 0");
        assertFalse(sends.isFull(), "a send that is already remembered needs no room");
        sends.add("+639171234567", "one too many");
        assertTrue(sends.isFull());
        assertTrue(sends.mayRepeat("+639171234567", "one too many"));
        assertTrue(sends.mayRepeat("+639171234567", "new"), "it cannot tell any more, so it warns");
    }
}
