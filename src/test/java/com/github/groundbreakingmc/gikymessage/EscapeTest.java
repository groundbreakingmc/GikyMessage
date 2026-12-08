package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A backslash before a sign that the format reads stands for that sign, in text and in action
 * values alike; any other backslash is shown.
 */
class EscapeTest extends TextTestBase {

    private static void assertCopies(String expected, String template) {
        assertEquals(ClickEvent.copyToClipboard(expected), Text.of(template).render().clickEvent(), template);
    }

    @Test
    void everySignOfTextHasAnEscape() {
        assertEquals("[a] {b} \\ | &a #ff0000 $100000 (c)", plain(Text.of(
                "\\[a\\] \\{b\\} \\\\ \\| \\&a \\#ff0000 \\$100000 \\(c\\)").render()));
        assertEquals("a\nb\nc", plain(Text.of("a\\nb\\nc").render()));
    }

    @Test
    void anEscapedSignStartsNothing() {
        assertRenders(Component.text("R&D"), "R\\&D");
        assertNull(Text.of("\\&aText").render().color());
        assertRenders(Component.text("Red &r still red", NamedTextColor.RED), "&cRed \\&r still red");
        assertRenders(Component.text("$#ff5555 costs $5"), "\\$\\#ff5555 costs \\$5");
        final Text<Void> braces = Text.of("\\{name} and \\{ alone");
        assertEquals(List.of(), braces.keys());
        assertEquals("{name} and { alone", plain(braces.render()));
        assertEquals("[Shop](url:x.org)", plain(Text.of("[Shop]\\(url:x.org)").render()));
        assertRenders(Component.text("[")
                        .append(Component.text("Run").clickEvent(ClickEvent.runCommand("/spawn")))
                        .append(Component.text("]")),
                "\\[[Run](run:/spawn)\\]");
    }

    @Test
    void anyOtherBackslashIsShown() {
        assertEquals("C:\\Users \\q \\", plain(Text.of("C:\\Users \\q \\").render()));
    }

    @Test
    void everySignOfAnActionValueHasAnEscape() {
        assertCopies("[a] {b} \\ | & # $ = ! < > , (c) \" '",
                "[x](copy:\\[a\\] \\{b\\} \\\\ \\| \\& \\# \\$ \\= \\! \\< \\> \\, \\(c\\) \\\" \\')");
        assertCopies("a\nb", "[x](copy:a\\nb)");
        assertCopies("C:\\Users", "[x](copy:C:\\Users)");
        // Values with placeholders resolve the same escapes around them.
        assertEquals(ClickEvent.copyToClipboard("a=b, 1"),
                bound("[x](copy:a\\=b\\, {n})").render(values("n", "1")).clickEvent());
    }

    @Test
    void escapesInQuotedValuesWorkAsWithoutQuotes() {
        assertRenders(Component.text("x").hoverEvent(Component.text("[1], [2]\nnext")),
                "[x](show:\"\\[1\\], \\[2\\]\\nnext\")");
        assertRenders(Component.text("x").hoverEvent(Component.text("a, b\\nc")), "[x](show:\"a, b\\\\nc\")");
        assertRenders(Component.text("x").hoverEvent(Component.text("{player}, Steve")),
                "[x](show:'\\{player\\}, {player}')", "player", "Steve");
        assertRenders(Component.text("x").clickEvent(ClickEvent.suggestCommand("/say \"Hi, 'all'\" C:\\")),
                "[x](suggest:\"/say \\\"Hi, \\'all\\'\\\" C:\\\\\")");
        assertRenders(Component.text("x").clickEvent(ClickEvent.runCommand("/say a\\qb, c")),
                "[x](run:\"/say a\\qb, c\")");
    }

    @Test
    void escapedSignsOfConditionsAreText() {
        final Text<TestValues> text = bound("[x](if:{v}==a\\=b\\|c || {v}==\\<\\!\\>)");
        assertEquals("x", plain(text.render(values("v", "a=b|c"))));
        assertEquals("x", plain(text.render(values("v", "<!>"))));
        assertEquals("", plain(text.render(values("v", "a"))));
    }
}
