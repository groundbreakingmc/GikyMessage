package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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


    /**
     * Asserts that the template renders as {@code expected} when each key that follows gets its
     * value as a text component; other keys stay as written. Both are compared as MiniMessage.
     */
    static void assertRenders(Component expected, String template, String... keysAndValues) {
        final Map<String, String> values = new HashMap<>();
        for (int index = 0; index < keysAndValues.length; index += 2) {
            values.put(keysAndValues[index], keysAndValues[index + 1]);
        }
        final Component rendered = bound(template).render((key, value) -> {
            final String text = values.get(key);
            value.component(text != null ? Component.text(text) : null);
        });
        assertEquals(MM.serialize(expected), MM.serialize(rendered), "format: " + template);
    }

    /**
     * Values for a {@link #bound} text: each key followed by its value. A string is text, a long
     * a number and a component is used as it is; a key that is not listed stays as written.
     */
    static TestValues values(Object... keysAndValues) {
        final Map<String, Object> values = new HashMap<>();
        for (int index = 0; index < keysAndValues.length; index += 2) {
            values.put((String) keysAndValues[index], keysAndValues[index + 1]);
        }
        return (key, value) -> {
            final Object current = values.get(key);
            if (current instanceof String text) value.text(text);
            else if (current instanceof Long number) value.number(number);
            else if (current instanceof Component component) value.component(component);
        };
    }

    /** The text of every text component, in reading order, without styles. */
    static String plain(Component component) {
        final StringBuilder builder = new StringBuilder();
        appendPlain(builder, component);
        return builder.toString();
    }

    private static void appendPlain(StringBuilder builder, Component component) {
        if (component instanceof TextComponent text) builder.append(text.content());
        for (final Component child : component.children()) appendPlain(builder, child);
    }

    /** The first text component with exactly this content, searched depth first. */
    static Component find(Component component, String content) {
        if (component instanceof TextComponent text && text.content().equals(content)) return component;
        for (final Component child : component.children()) {
            final Component found = find(child, content);
            if (found != null) return found;
        }
        return null;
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
