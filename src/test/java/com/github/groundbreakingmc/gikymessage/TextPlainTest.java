package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Plain text and the codes in it: the 16 colors, hex colors, decorations and &r.
 */
class TextPlainTest extends TextTestBase {

    @Test
    void plainTextStaysAsItIs() {
        assertRenders(Component.empty(), "");
        assertRenders(Component.text("   "), "   ");
        final String value = "Привет 😀 世界 ] } )\n".repeat(64);
        assertRenders(Component.text(value), value);
        // Codes and escapes still work after a long plain start.
        final String prefix = "plain ".repeat(64);
        assertRenders(Component.text(prefix).append(Component.text("red", NamedTextColor.RED)), prefix + "&cred");
        assertRenders(Component.text(prefix + "{key}"), prefix + "\\{key}");
    }

    @Test
    void everyColorCodeGivesItsColor() {
        final NamedTextColor[] colors = {NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN,
                NamedTextColor.DARK_AQUA, NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD,
                NamedTextColor.GRAY, NamedTextColor.DARK_GRAY, NamedTextColor.BLUE, NamedTextColor.GREEN,
                NamedTextColor.AQUA, NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW,
                NamedTextColor.WHITE};
        for (int code = 0; code < colors.length; code++) {
            final char digit = Character.forDigit(code, 16);
            assertRenders(Component.text("x", colors[code]), "&" + digit + "x");
            assertRenders(Component.text("x", colors[code]), "&" + Character.toUpperCase(digit) + "x");
        }
    }

    @Test
    void decorationCodesAddTheirDecorations() {
        final TextDecoration[] decorations = {TextDecoration.OBFUSCATED, TextDecoration.BOLD,
                TextDecoration.STRIKETHROUGH, TextDecoration.UNDERLINED, TextDecoration.ITALIC};
        final String codes = "klmno";
        for (int i = 0; i < decorations.length; i++) {
            final char code = codes.charAt(i);
            assertRenders(Component.text("x", Style.style(decorations[i])), "&" + code + "x");
            assertRenders(Component.text("x", Style.style(decorations[i])), "&" + Character.toUpperCase(code) + "x");
        }
        assertRenders(Component.text("x", Style.style(TextDecoration.BOLD, TextDecoration.ITALIC,
                TextDecoration.UNDERLINED, TextDecoration.STRIKETHROUGH)), "&l&o&n&mx");
        // After a color, a decoration adds to it.
        assertRenders(Component.text("x", NamedTextColor.RED, TextDecoration.BOLD), "&c&lx");
        assertRenders(Component.text("x", TextColor.color(0x123456), TextDecoration.BOLD, TextDecoration.ITALIC),
                "&#123456&l&ox");
    }

    @Test
    void aColorEndsTheDecorationsBeforeIt() {
        assertRenders(Component.text("x", NamedTextColor.RED), "&l&o&cx");
        assertRenders(Component.text("x", TextColor.color(0x55ff55)), "&l&o&#55ff55x");
    }

    @Test
    void aColorReplacesTheColorBeforeIt() {
        assertRenders(Component.text("x", NamedTextColor.RED), "&a&cx");
        assertRenders(Component.text("Red", NamedTextColor.RED)
                        .append(Component.text("Hex", TextColor.color(0xff5500)))
                        .append(Component.text("Green", NamedTextColor.GREEN)),
                "&cRed&#ff5500Hex&aGreen");
    }

    @Test
    void resetEndsEveryCodeBeforeIt() {
        assertRenders(Component.empty()
                        .append(Component.text("Red", NamedTextColor.RED))
                        .append(Component.text(" Normal")),
                "&cRed&r Normal");
        assertRenders(Component.empty()
                        .append(Component.text("Bold", Style.style(TextDecoration.BOLD)))
                        .append(Component.text(" Normal"))
                        .append(Component.text(" Italic", Style.style(TextDecoration.ITALIC))),
                "&lBold&r Normal&o Italic");
    }

    @Test
    void aCodeThatChangesNothingKeepsTheTextInOnePiece() {
        assertRenders(Component.text("Gray text", NamedTextColor.GRAY), "&7Gray &7text");
        assertRenders(Component.text("Bold", Style.style(NamedTextColor.RED, TextDecoration.BOLD)), "&c&l&lBold");
        assertRenders(Component.text("Plain"), "&r&rPlain");
        assertRenders(Component.text("AB").shadowColor(ShadowColor.shadowColor(0xFF000000)),
                "$#000000A$000000B");
        // Adventure gives the hex code of a named color that named color.
        assertRenders(Component.text("AB", TextColor.color(0xFF5555)), "&cA&#ff5555B");
        // After a group the outer color is back, so repeating it changes nothing.
        assertEquals(Text.of("&7[&eA]() B").render(), Text.of("&7[&eA]() &7B").render());
    }

    @Test
    void hexColorsTakeExactlySixDigits() {
        final TextColor orange = TextColor.color(0xff8800);
        assertRenders(Component.text("x", orange), "&#ff8800x");
        assertRenders(Component.text("x", orange), "#FF8800x");
        assertRenders(Component.text("Gray ", NamedTextColor.GRAY).append(Component.text("orange", orange)),
                "&7Gray #ff8800orange");
        assertRenders(Component.text("&#f55Short &#ff555 x"), "&#f55Short &#ff555 x");
        assertRenders(Component.text("#1 of #12345, #abcxyz and #"), "#1 of #12345, #abcxyz and #");
        assertRenders(Component.text("&#12 #{id}"), "&#12 #{id}", "none", "");
    }
}
