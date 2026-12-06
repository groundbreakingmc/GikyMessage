package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@code style} sets what the segment's text leaves unset; {@code force-style} sets it throughout.
 */
class TextLookTest extends TextTestBase {

    private static final Component MENTION = Component.text("hi ")
            .append(Component.text("@Steve", NamedTextColor.YELLOW));

    @Test
    void replacesTheLookOfTheTextBefore() {
        assertEquals(Component.text("Text", NamedTextColor.RED), Text.of("&a[Text](style:red)").render().compact());
        assertEquals(Component.text("Text", NamedTextColor.GOLD, TextDecoration.BOLD),
                Text.of("&7&o[Text](style:\"gold bold\")").render().compact()
                        .decoration(TextDecoration.ITALIC, TextDecoration.State.NOT_SET));
    }

    @Test
    void keepsTheCodesInsideTheSegment() {
        assertEquals(Component.text("Text", NamedTextColor.AQUA), Text.of("&a[&bText](style:red)").render().compact());
    }

    @Test
    void keepsTheColorsOfAPlaceholderComponent() {
        final Component rendered = bound("&7[{name}](style:{format})").render((key, value) -> {
            if (key.equals("name")) value.component(MENTION);
            else value.text("gold");
        });
        assertEquals(Component.text("hi ", NamedTextColor.GOLD)
                .append(Component.text("@Steve", NamedTextColor.YELLOW)), rendered.compact());
    }

    @Test
    void anEmptyValueKeepsTheLookOfTheTextBefore() {
        assertEquals(Component.text("Text", NamedTextColor.GREEN),
                bound("&a[Text](style:{format})").render((key, value) -> value.text("")).compact());
    }

    @Test
    void theLastColorOfAStyleWins() {
        assertEquals(Component.text("Text", NamedTextColor.RED, TextDecoration.BOLD),
                Text.of("[Text](style:\"gold bold red\")").render().compact());
    }

    @Test
    void forcedLooksOverrideEverything() {
        assertEquals(Component.text("Text", NamedTextColor.RED), Text.of("&a[&bText](force-style:red)").render().compact());
        assertEquals(Component.text("hi @Steve", NamedTextColor.GOLD),
                bound("[{name}](force-style:gold)").render((key, value) -> value.component(MENTION)).compact());
        assertEquals(Component.text("Text", NamedTextColor.BLUE),
                Text.of("[Text](style:red, force-style:blue)").render().compact());
    }

    @Test
    void forcedShadowOverridesTheShadowInside() {
        final Style shadowed = Style.style().shadowColor(ShadowColor.shadowColor(0xFF0000FF)).build();
        assertEquals(Component.text("Text", shadowed), Text.of("[$#ff0000Text](force-style:$#0000ff)").render().compact());
        assertEquals(ShadowColor.shadowColor(0xFFFF0000),
                Text.of("[$#ff0000Text](style:$#0000ff)").render().compact().style().shadowColor());
    }
}
