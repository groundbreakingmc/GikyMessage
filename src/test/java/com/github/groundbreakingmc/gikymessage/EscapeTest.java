package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A backslash before a sign that the format reads stands for that sign, in text and in action
 * values alike; any other backslash is shown.
 */
class EscapeTest extends TextTestBase {

    private static String plain(Component component) {
        final StringBuilder builder = new StringBuilder();
        append(builder, component);
        return builder.toString();
    }

    private static void append(StringBuilder builder, Component component) {
        if (component instanceof TextComponent text) builder.append(text.content());
        for (final Component child : component.children()) append(builder, child);
    }

    private static void assertCopies(String expected, String template) {
        assertEquals(ClickEvent.copyToClipboard(expected), Text.of(template).render().clickEvent(), template);
    }

    @Test
    void everySignOfTextHasAnEscape() {
        assertEquals("[a] {b} \\ | &a #ff0000 $100000 (c)", plain(Text.of(
                "\\[a\\] \\{b\\} \\\\ \\| \\&a \\#ff0000 \\$100000 \\(c\\)").render()));
        assertEquals("a\nb", plain(Text.of("a\\nb").render()));
        // Escaped signs start nothing: no code, placeholder or segment.
        assertNull(Text.of("\\&aText").render().color());
        assertEquals(java.util.List.of(), Text.of("\\{name}").keys());
        assertEquals("[Shop](url:x.org)", plain(Text.of("[Shop]\\(url:x.org)").render()));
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
        assertEquals(ClickEvent.copyToClipboard("a=b, 1"), bound("[x](copy:a\\=b\\, {n})")
                .render((key, value) -> value.text("1")).clickEvent());
    }

    @Test
    void escapedSignsOfConditionsAreText() {
        final Text<TestValues> text = bound("[x](if:{v}==a\\=b\\|c || {v}==\\<\\!\\>)");
        for (final String shown : new String[]{"a=b|c", "<!>"}) {
            assertEquals("x", plain(text.render((key, value) -> value.text(shown))), shown);
        }
        assertEquals("", plain(text.render((key, value) -> value.text("a"))));
    }
}
