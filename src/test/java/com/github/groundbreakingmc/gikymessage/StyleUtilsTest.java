package com.github.groundbreakingmc.gikymessage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StyleUtilsTest {

    @Test
    void readsExactlySixHexDigits() {
        assertEquals(0xABCDEF, StyleUtils.parseHex("x#AbCdEf0".toCharArray(), 2));
        assertEquals(0, StyleUtils.parseHex("000000".toCharArray(), 0));
        for (final String invalid : new String[]{"", "a", "abc", "abcde", "abcdeg", "#abcde"}) {
            assertEquals(-1, StyleUtils.parseHex(invalid.toCharArray(), 0), invalid);
        }
    }

    @Test
    void readsAlphaAfterAColon() {
        assertEquals(0x80, StyleUtils.parseAlpha("x:80y".toCharArray(), 1));
        assertEquals(0xFF, StyleUtils.parseAlpha(":fF".toCharArray(), 0));
        for (final String invalid : new String[]{"", ":", ":8", ":8g", "80", "::80"}) {
            assertEquals(-1, StyleUtils.parseAlpha(invalid.toCharArray(), 0), invalid);
        }
    }

    @Test
    void colorValuesHaveNoShortForm() {
        assertEquals(0xFF5555, Look.parse("#ff5555", 0f).style.color().value());
        assertEquals(0xFF5555, Look.parse("&#FF5555", 0f).style.color().value());
        for (final String invalid : new String[]{"#f55", "&#f55", "#ff55", "#ff555", "#ff55555"}) {
            assertNull(Look.parse(invalid, 0f), invalid);
        }
    }
}
