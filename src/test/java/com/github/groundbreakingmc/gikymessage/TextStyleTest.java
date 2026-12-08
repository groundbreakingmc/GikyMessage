package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@code style} sets what the segment's text leaves unset; {@code force-style} sets it throughout.
 */
class TextStyleTest extends TextTestBase {

    private static final Component MENTION = Component.text("hi ")
            .append(Component.text("@Steve", NamedTextColor.YELLOW));

    @Test
    void aStyleTakesColorsAndDecorationsInEveryForm() {
        for (final String value : new String[]{"a", "&a", "§a", "#55ff55", "&#55ff55", "§#55ff55",
                "&x&5&5&f&f&5&5", "§x§5§5§f§f§5§5", "green", "GREEN"}) {
            assertEquals(Component.text("Hello", NamedTextColor.GREEN), Text.of("[Hello](style:" + value + ")").render(), value);
        }
        final Text<TestValues> text = bound("[Hello](style:{format})");
        for (final String value : new String[]{"&c&l", "§c§l", "red bold", "RED BOLD", "#ff5555 bold",
                "&#ff5555&l", "§#ff5555§l", "&x&f&f&5&5&5&5&l", "§x§f§f§5§5§5§5§l"}) {
            assertEquals(Component.text("Hello", NamedTextColor.RED, TextDecoration.BOLD),
                    text.render(values("format", value)), value);
        }
    }

    @Test
    void aStaticStyleIsRenderedOnce() {
        final Text<Void> text = Text.of("[Hello](style:\"red bold italic\")");
        final Component first = text.render();
        assertEquals(Component.text("Hello", NamedTextColor.RED, TextDecoration.BOLD, TextDecoration.ITALIC), first);
        assertSame(first, text.render());
    }

    @Test
    void aStyleReplacesWhatItNamesInTheLookBeforeTheSegment() {
        assertEquals(Component.text("Text", NamedTextColor.RED), Text.of("&a[Text](style:red)").render().compact());
        assertEquals(Component.text("Text", NamedTextColor.GOLD, TextDecoration.BOLD, TextDecoration.ITALIC),
                Text.of("&7&o[Text](style:\"gold bold\")").render().compact());
        assertEquals(Text.of("[AB](style:\"c-e bold\")").render(), Text.of("&l[AB](style:c-e)").render());
    }

    @Test
    void aStyleKeepsTheLookInsideTheSegment() {
        assertEquals(Component.text("Text", NamedTextColor.AQUA), Text.of("&a[&bText](style:red)").render().compact());
        assertEquals(Component.text("hi ", NamedTextColor.GOLD).append(Component.text("@Steve", NamedTextColor.YELLOW)),
                bound("&7[{name}](style:{format})").render(values("name", MENTION, "format", "gold")).compact());
        assertEquals(ShadowColor.shadowColor(0xFFFF0000),
                Text.of("[$#ff0000Text](style:$#0000ff)").render().compact().shadowColor());
    }

    @Test
    void forceStyleSetsWhatItNamesThroughout() {
        assertEquals(Component.text("Text", NamedTextColor.RED), Text.of("&a[&bText](force-style:red)").render().compact());
        assertEquals(Component.text("Text", NamedTextColor.BLUE),
                Text.of("[Text](style:red, force-style:blue)").render().compact());
        assertEquals(Component.text("Text", Style.style().shadowColor(ShadowColor.shadowColor(0xFF0000FF)).build()),
                Text.of("[$#ff0000Text](force-style:$#0000ff)").render().compact());
        assertEquals(Component.text("hi @Steve", NamedTextColor.GOLD),
                bound("[{name}](force-style:gold)").render(values("name", MENTION)).compact());
        // What it does not name stays, down to the events and font of a value.
        final Component name = Component.text("Team", NamedTextColor.BLUE)
                .decorate(TextDecoration.ITALIC)
                .clickEvent(ClickEvent.runCommand("/team"))
                .hoverEvent(Component.text("Info"))
                .insertion("insert")
                .font(Key.key("minecraft:uniform"))
                .shadowColor(ShadowColor.shadowColor(0xff112233))
                .append(Component.text("!", NamedTextColor.GREEN));
        assertEquals(name.color(NamedTextColor.RED).decorate(TextDecoration.BOLD)
                        .children(List.of(Component.text("!", NamedTextColor.RED, TextDecoration.BOLD))).compact(),
                bound("[{name}](force-style:{format})").render(values("name", name, "format", "&c&l")).compact());
    }

    @Test
    void inAStyleTheLastColorWinsAndKeepsTheDecorations() {
        // Unlike in text, a color in a style ends no decoration.
        assertEquals(Component.text("Text", NamedTextColor.RED, TextDecoration.BOLD), Text.of("[Text](style:&l&c)").render());
        assertEquals(Component.text("Text", NamedTextColor.GREEN, TextDecoration.BOLD),
                Text.of("[Text](style:\"bold red green\")").render());
        assertEquals(Component.text("Text", NamedTextColor.RED, TextDecoration.BOLD),
                Text.of("[Text](style:\"gold bold red\")").render());
    }

    @Test
    void resetInAStyleSwitchesOffWhatCameBefore() {
        final Component reset = Text.of("&a&l&o[Text](style:&r&n, run:/test)").render();
        assertEquals(NamedTextColor.WHITE, reset.color());
        assertEquals(TextDecoration.State.FALSE, reset.decoration(TextDecoration.BOLD));
        assertEquals(TextDecoration.State.FALSE, reset.decoration(TextDecoration.ITALIC));
        assertEquals(TextDecoration.State.TRUE, reset.decoration(TextDecoration.UNDERLINED));
        assertEquals(ClickEvent.runCommand("/test"), reset.clickEvent());
        assertEquals(reset, Text.of("&a&l&o[Text](style:\"reset underlined\", run:/test)").render());
        // What follows a reset in the same style still applies.
        final Component later = Text.of("[Text](style:&l&c&r&a&o)").render();
        assertEquals(TextDecoration.State.FALSE, later.decoration(TextDecoration.BOLD));
        assertEquals(TextDecoration.State.TRUE, later.decoration(TextDecoration.ITALIC));
        assertEquals(NamedTextColor.GREEN, later.color());
    }

    @Test
    void anInvalidOrEmptyValueChangesNothing() {
        final Text<TestValues> text = bound("&a[{name}](style:{format})");
        for (final String value : new String[]{"", "invalid", "red unknown", "&c&z", "&c&", "#abcxyz", "#12345", "#5f5",
                "&x&1&2&3", "&x&f&f"}) {
            assertEquals(Component.text("Text", NamedTextColor.GREEN),
                    text.render(values("name", "Text", "format", value)).compact(), value);
        }
        assertEquals(Component.text("Team", NamedTextColor.RED),
                text.render(values("name", Component.text("Team", NamedTextColor.RED), "format", "invalid")).compact());
        // A key without a value is shown as written, which is no style either.
        assertEquals(Component.text("Text"), bound("[Text](style:{missing})").render().compact());
    }

    @Test
    void aStyleFromPlaceholdersFollowsTheirValues() {
        assertEquals(Component.text("Text", NamedTextColor.RED, TextDecoration.BOLD),
                bound("[Text](style:{color} {decoration})").render(values("color", "red", "decoration", "bold")));
        // A cached text renders again only when a value changes.
        final Text<TestValues> text = cached("[{name}](style:{format}, run:/{command}, show:{hover})");
        final Component red = text.render(values("name", "Team", "format", "&c&l", "command", "team", "hover", "Info"));
        assertEquals(Component.text("Team", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/team"))
                .hoverEvent(HoverEvent.showText(Component.text("Info"))), red.compact());
        assertSame(red, text.render(values("name", "Team", "format", "&c&l", "command", "team", "hover", "Info")));
        assertEquals(TextColor.color(0x123456), text.render(
                values("name", "Team", "format", "#123456", "command", "team", "hover", "Info")).compact().color());
        // Inside another segment the style is not frozen either.
        final Text<TestValues> nested = cached("[[Team](style:{format})](run:/team)");
        assertEquals(NamedTextColor.GREEN, nested.render(values("format", "&a")).compact().color());
        final Component recolored = nested.render(values("format", "§c"));
        assertEquals(NamedTextColor.RED, recolored.compact().color());
        assertEquals(ClickEvent.runCommand("/team"), recolored.clickEvent());
    }

    @Test
    void aStyleIsGivenOnceAndStaysInItsSegment() {
        assertThrows(TextFormatException.class, () -> Text.of("[A](style:red bold, style:green)"));
        assertEquals(Component.empty()
                        .append(Component.text("A", NamedTextColor.RED, TextDecoration.BOLD))
                        .append(Component.text("B")),
                Text.of("[A](style:red bold)B").render().compact());
    }
}
