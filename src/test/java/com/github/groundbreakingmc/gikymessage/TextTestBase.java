package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Shared helpers for all {@link Text} / {@link Compiler} test classes.
 */
abstract class TextTestBase {

    static final MiniMessage MM = MiniMessage.miniMessage();

    // Existing rendering fixtures use a functional context; production has no key-based adapter.
    @FunctionalInterface
    interface TestValues {
        void resolve(String key, ValueResolver.Value value);
    }

    static Text<TestValues> bound(String raw) {
        return Text.of(raw, key -> (context, value) -> context.resolve(key, value));
    }

    static Text<TestValues> cached(String raw) {
        return Text.cacheableOf(raw, key -> (context, value) -> context.resolve(key, value));
    }


    static void assertRenders(Component expected, String input) {
        assertEquals(
                MM.serialize(expected),
                MM.serialize(bound(input).render()),
                "format: " + input
        );
    }

    static void assertRenders(Component expected, String input,
                              String k0, String v0) {
        assertEquals(
                MM.serialize(expected),
                MM.serialize(bound(input).render((slotKey, slotValue) -> slotValue.component(slotKey.equals(k0) ? Component.text(v0) : null))),
                "format: " + input
        );
    }

    static void assertRenders(Component expected, String input,
                              String k0, String v0,
                              String k1, String v1) {
        assertEquals(
                MM.serialize(expected),
                MM.serialize(bound(input).render((slotKey, slotValue) -> slotValue.component(
                        slotKey.equals(k0) ? Component.text(v0) : slotKey.equals(k1) ? Component.text(v1) : null))),
                "format: " + input
        );
    }

    static void assertRenders(Component expected, String input,
                              String k0, String v0,
                              String k1, String v1,
                              String k2, String v2) {
        assertEquals(
                MM.serialize(expected),
                MM.serialize(bound(input).render((slotKey, slotValue) -> slotValue.component(
                        slotKey.equals(k0) ? Component.text(v0) : slotKey.equals(k1) ? Component.text(v1) : slotKey.equals(k2) ? Component.text(v2) : null))),
                "format: " + input
        );
    }

    static void assertRenders(Component expected, String input,
                              String k0, String v0,
                              String k1, String v1,
                              String k2, String v2,
                              String k3, String v3) {
        assertEquals(
                MM.serialize(expected),
                MM.serialize(bound(input).render((slotKey, slotValue) -> slotValue.component(
                        slotKey.equals(k0) ? Component.text(v0) : slotKey.equals(k1) ? Component.text(v1) : slotKey.equals(k2) ? Component.text(v2) : slotKey.equals(k3) ? Component.text(v3) : null))),
                "format: " + input
        );
    }

    /**
     * What a player sees: each character, or each piece of other content, with the style it
     * ends up with. A decoration switched off and a transparent shadow read as not set, so trees
     * of different shapes that look the same compare equal.
     */
    static List<String> looks(Component component) {
        final List<String> looks = new ArrayList<>();
        collectLooks(component, Style.empty(), looks);
        return looks;
    }

    /** The style the first text component with exactly this content ends up with. */
    static Style styleOf(Component component, String content) {
        return styleOf(component, content, Style.empty());
    }

    private static Style styleOf(Component component, String content, Style inherited) {
        final Style style = inherited.merge(component.style());
        if (component instanceof TextComponent text && text.content().equals(content)) return style;
        for (final Component child : component.children()) {
            final Style found = styleOf(child, content, style);
            if (found != null) return found;
        }
        return null;
    }

    private static void collectLooks(Component component, Style inherited, List<String> looks) {
        final Style style = inherited.merge(component.style());
        Style seen = style;
        for (final TextDecoration decoration : TextDecoration.values()) {
            if (seen.decoration(decoration) == TextDecoration.State.FALSE) {
                seen = seen.decoration(decoration, TextDecoration.State.NOT_SET);
            }
        }
        if (seen.shadowColor() != null && seen.shadowColor().alpha() == 0) seen = seen.shadowColor(null);
        if (component instanceof TextComponent text) {
            for (final char character : text.content().toCharArray()) looks.add(character + " " + seen);
        } else if (component instanceof TranslatableComponent translatable) {
            // Clients without the key show the fallback, or the key itself when there is none.
            final String fallback = translatable.fallback() != null ? translatable.fallback() : translatable.key();
            looks.add("lang " + translatable.key() + " " + fallback + " " + seen);
        } else {
            looks.add(component.children(List.of()).style(Style.empty()) + " " + seen);
        }
        for (final Component child : component.children()) collectLooks(child, style, looks);
    }
}
