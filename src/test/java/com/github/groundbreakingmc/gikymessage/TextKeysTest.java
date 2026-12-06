package com.github.groundbreakingmc.gikymessage;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextKeysTest extends TextTestBase {

    @Test
    void staticTextsHaveNoKeys() {
        assertTrue(Text.EMPTY.keys().isEmpty());
        assertTrue(Text.of((String) null).keys().isEmpty());
        assertTrue(Text.of("Plain text").keys().isEmpty());
        assertTrue(Text.of("&aStyled [group](run:\"/spawn\")").keys().isEmpty());
        assertTrue(Text.of("\\{escaped\\} and {unclosed").keys().isEmpty());
    }

    @Test
    void keysAreUniqueCaseSensitiveAndInTheOrderOfTheTemplate() {
        assertEquals(List.of("b", "a", "A", "c", "d"),
                Text.of("{b} &c{a} {b} {A} [{c}](show:\"{d} {a}\")").keys());
        assertEquals(List.of("", "owner:name", "papi_some_key"),
                Text.of("{} {owner:name} {papi_some_key}").keys());
    }

    @Test
    void actionsBindTheirKeysInTheOrderTheyAreWritten() {
        assertEquals(List.of("name", "clan", "target", "hidden", "rank"),
                Text.of("[{name}](if:{clan}, run:/msg {target}, unless:{hidden}) {rank}").keys());
        assertEquals(List.of("hidden", "clan"), Text.of("[x](unless:{hidden}, if:{clan})").keys());
        assertEquals(List.of("hover", "inner", "command", "copied"),
                Text.of("[x](show:'{hover} [{inner}](run:/{command})', copy:{copied})").keys());
    }

    @Test
    void keysOfContentReplacedByAnActionAreIncluded() {
        assertEquals(List.of("inner", "name"), Text.of("[{inner}](head:{name})").keys());
    }

    @Test
    void orderMatchesBindingAndKeysWithoutHandlerRemain() {
        final List<String> requested = new ArrayList<>();
        final Text<TestValues> text = Text.cacheableOf("{first} [{second}](style:{third}) {first}", key -> {
            requested.add(key);
            return key.equals("second") ? null : (context, value) -> value.text(key);
        });
        assertEquals(requested, text.keys());
        assertEquals(List.of("first", "second", "third"), text.keys());
    }

    @Test
    void keysCannotBeModified() {
        final Text<TestValues> text = bound("{a} {b} {c}");
        final List<String> keys = text.keys();
        assertThrows(UnsupportedOperationException.class, () -> keys.set(0, "changed"));
        assertThrows(UnsupportedOperationException.class, () -> keys.add("added"));
        assertEquals(List.of("a", "b", "c"), text.keys());
    }
}
