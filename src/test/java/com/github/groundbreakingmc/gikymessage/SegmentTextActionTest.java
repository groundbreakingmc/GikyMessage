package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Actions written without a value take the text of their segment as a player reads it, and if
 * without a value checks the placeholders in it.
 */
class SegmentTextActionTest extends TextTestBase {

    private static TestValues values(Map<String, String> values) {
        return (key, out) -> out.text(values.getOrDefault(key, ""));
    }

    @Test
    void clickActionsTakeTheTextWithoutCodes() {
        assertEquals(ClickEvent.copyToClipboard("play.example.com"),
                Text.of("[&e&nplay.example.com](copy)").render().clickEvent());
        assertEquals(ClickEvent.suggestCommand("/spawn"),
                Text.of("[&e/spawn](suggest, show:&7Teleport)").render().clickEvent());
        assertEquals(ClickEvent.runCommand("/say R&D [1]"),
                Text.of("[&a/say R\\&D [1]](run)").render().clickEvent());
        assertEquals(ClickEvent.copyToClipboard("x y z"),
                Text.of("[x [&cy](run:/a) z](copy)").render().clickEvent());
    }

    @Test
    void placeholdersInTheTextAreRead() {
        final Component rendered = bound("[&b{player}](suggest)").render(values(Map.of("player", "Steve")));
        assertEquals(ClickEvent.suggestCommand("Steve"), rendered.clickEvent());
    }

    @Test
    void headTakesTheNameInTheText() {
        assertInstanceOf(ObjectComponent.class, Text.of("[Steve](head)").render());
        assertInstanceOf(ObjectComponent.class, bound("[{player}](head)").render(values(Map.of("player", "Steve"))));
    }

    @Test
    void insertTakesTheTextAndItsPlaceholders() {
        assertEquals("120 64 -35", Text.of("[&f120 64 -35](insert)").render().insertion());
        final TestValues coords = values(Map.of("coords", "1 2 3"));
        assertEquals("1 2 3", bound("[{coords}](insert)").render(coords).insertion());
        assertEquals("/tp 1 2 3", bound("[x](insert:/tp {coords}, run:/a)").render(coords).insertion());
    }

    @Test
    void aSegmentWithoutTextHasNothingToTake() {
        assertThrows(TextFormatException.class, () -> Text.of("[&a](copy)"));
    }

    @Test
    void ifAloneNeedsEveryPlaceholderInTheSegment() {
        final Text<TestValues> tag = bound("[&8[&6{clan}&8] ](if)&f{player}");
        assertEquals("[Knights] Steve", plain(tag.render(values(Map.of("clan", "Knights", "player", "Steve")))));
        assertEquals("Steve", plain(tag.render(values(Map.of("player", "Steve")))));

        final Text<TestValues> both = bound("[{a}/{b}](if)");
        assertEquals("1/2", plain(both.render(values(Map.of("a", "1", "b", "2")))));
        assertEquals("", plain(both.render(values(Map.of("a", "1")))));

        assertThrows(TextFormatException.class, () -> Text.of("[VIP](if)"));
    }

    @Test
    void ifAloneChecksThePlaceholdersOfItsBranchOrSegment() {
        final Text<TestValues> clan = bound("[&6{clan}|&7no clan](if)");
        assertEquals("Knights", plain(clan.render(values(Map.of("clan", "Knights")))));
        assertEquals("no clan", plain(clan.render(values(Map.of()))));

        final Text<TestValues> first = bound("[{a}](if)[{b}](else-if)[none](else)");
        assertEquals("1", plain(first.render(values(Map.of("a", "1", "b", "2")))));
        assertEquals("2", plain(first.render(values(Map.of("b", "2")))));
        assertEquals("none", plain(first.render(values(Map.of()))));
    }

    private static String plain(Component component) {
        final StringBuilder builder = new StringBuilder();
        append(builder, component);
        return builder.toString();
    }

    private static void append(StringBuilder builder, Component component) {
        if (component instanceof TextComponent text) builder.append(text.content());
        for (final Component child : component.children()) append(builder, child);
    }
}
