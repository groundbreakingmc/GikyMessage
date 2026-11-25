package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Brackets start a segment only when an action list follows the closing one at once; every
 * other bracket is text, so codes inside it go on as in any text.
 */
class LiteralBracketTest extends TextTestBase {

    @Test
    void bracketsWithoutActionsAreText() {
        assertEquals(Text.of("&8\\[&6VIP&8\\] &fSteve").render(), Text.of("&8[&6VIP&8] &fSteve").render());
        assertEquals(Component.text("[x] (y)"), Text.of("[x] (y)").render());
        assertEquals(Component.text("a ] b [ c"), Text.of("a ] b [ c").render());
    }

    @Test
    void textBracketsCanSitInsideAndAroundSegments() {
        final Component button = Text.of("[&a[Join]](run:/join)").render();
        assertEquals(Component.text("[Join]", NamedTextColor.GREEN).clickEvent(ClickEvent.runCommand("/join")), button);

        final Component outer = Text.of("[a [b](run:/b) c]").render();
        assertEquals("[a b c]", plain(outer));
        assertEquals(ClickEvent.runCommand("/b"), find(outer, "b").clickEvent());
        assertNull(find(outer, "[a ").clickEvent());
    }

    @Test
    void emptyActionsKeepTheLookInside() {
        assertEquals(Component.empty().append(Component.text("A", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                        .append(Component.text(" B", NamedTextColor.GREEN)),
                Text.of("&a[&lA]() B").render().compact());
        assertEquals(Text.of("[&lA]()").render(), Text.of("[&lA](  )").render());
    }

    @Test
    void anActionListMustBeClosed() {
        assertThrows(TextFormatException.class, () -> Text.of("[Discord](url:https://example.com"));
        assertThrows(TextFormatException.class, () -> Text.of("[VIP](admin)"));
    }

    @Test
    void aPipeInsideTextBracketsSeparatesBranches() {
        final Text<TestValues> text = bound("[A [x|y] B](if:{c})");
        assertEquals("A [x", plain(text.render((key, out) -> out.text("1"))));
        assertEquals("y] B", plain(text.render((key, out) -> out.text(""))));
    }

    private static String plain(Component component) {
        final StringBuilder builder = new StringBuilder();
        append(builder, component);
        return builder.toString();
    }

    private static void append(StringBuilder builder, Component component) {
        if (component instanceof net.kyori.adventure.text.TextComponent text) builder.append(text.content());
        for (final Component child : component.children()) append(builder, child);
    }

    private static Component find(Component component, String content) {
        if (component instanceof net.kyori.adventure.text.TextComponent text && text.content().equals(content)) {
            return component;
        }
        for (final Component child : component.children()) {
            final Component found = find(child, content);
            if (found != null) return found;
        }
        return null;
    }
}
