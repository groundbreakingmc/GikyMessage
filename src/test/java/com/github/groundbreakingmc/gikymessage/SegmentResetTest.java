package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A color code or {@code &r} ends only the look of codes: the look of a segment's actions, and of
 * anything around the rendered text, reaches the text after it.
 */
class SegmentResetTest extends TextTestBase {

    private static final ShadowColor RED_SHADOW = ShadowColor.shadowColor(0xFFFF0000);
    private static final ShadowColor GREEN_SHADOW = ShadowColor.shadowColor(0xFF00FF00);

    @Test
    void aColorCodeKeepsTheStyleOfTheSegment() {
        final Component rendered = Text.of("&l[A &cB](style:bold)").render();
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "B").decoration(TextDecoration.BOLD));
        assertEquals(NamedTextColor.RED, styleOf(rendered, "B").color());
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "A ").decoration(TextDecoration.BOLD));
    }

    @Test
    void aColorCodeInANestedSegmentKeepsTheStyleOfTheOuterOne() {
        final Component rendered = Text.of("[&lA [&cB]()](style:bold)").render();
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "B").decoration(TextDecoration.BOLD));
        assertEquals(NamedTextColor.RED, styleOf(rendered, "B").color());
    }

    @Test
    void aColorCodeEndsCodesBeforeTheSegment() {
        final Component rendered = Text.of("&l[A &cB](style:italic)").render();
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "A ").decoration(TextDecoration.BOLD));
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "A ").decoration(TextDecoration.ITALIC));
        assertTrue(styleOf(rendered, "B").decoration(TextDecoration.BOLD) != TextDecoration.State.TRUE);
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "B").decoration(TextDecoration.ITALIC));
    }

    @Test
    void aColorCodeKeepsTheShadowOfTheSegment() {
        final Component rendered = Text.of("$#ff0000[A &cB](style:$#00ff00)").render();
        assertEquals(GREEN_SHADOW, styleOf(rendered, "A ").shadowColor());
        assertEquals(GREEN_SHADOW, styleOf(rendered, "B").shadowColor());
        assertEquals(RED_SHADOW, styleOf(Text.of("$#ff0000[A](style:bold) B").render(), "A").shadowColor());
    }

    @Test
    void resetKeepsTheColorOfTheSegment() {
        // The color action takes the color of &c, so &r changes nothing and the text stays whole.
        assertEquals(TextColor.color(0x00FF00), styleOf(Text.of("&c[A &rB](style:#00ff00)").render(), "A B").color());
        final Component rendered = Text.of("&c[&lA &rB](style:#00ff00)").render();
        assertEquals(TextColor.color(0x00FF00), styleOf(rendered, "B").color());
        assertTrue(styleOf(rendered, "B").decoration(TextDecoration.BOLD) != TextDecoration.State.TRUE);
    }

    @Test
    void aStyleFromAPlaceholderGetsTheCodesBeforeTheSegmentWhereItSetsNothing() {
        final Text<TestValues> text = bound("&7[{message}](style:{format})");
        final Component bold = text.render((key, value) -> value.text(key.equals("message") ? "Hi" : "bold"));
        assertEquals(NamedTextColor.GRAY, styleOf(bold, "Hi").color());
        assertEquals(TextDecoration.State.TRUE, styleOf(bold, "Hi").decoration(TextDecoration.BOLD));
        final Component gold = text.render((key, value) -> value.text(key.equals("message") ? "Hi" : "gold"));
        assertEquals(NamedTextColor.GOLD, styleOf(gold, "Hi").color());
    }

    @Test
    void aBranchKeepsTheStyleOfItsSegment() {
        final Component rendered = bound("&l[A &cB|C](if:{x}, style:bold)").render((key, value) -> value.text("1"));
        assertEquals(TextDecoration.State.TRUE, styleOf(rendered, "B").decoration(TextDecoration.BOLD));
        assertEquals(NamedTextColor.RED, styleOf(rendered, "B").color());
    }

    @Test
    void resetsWriteNoLookOfTheirOwn() {
        for (final String template : new String[]{"&lA &cB", "&lA &rB", "&c&lA&r[B](run:/x)", "[&lA [&cB]()]()"}) {
            final Style style = styleOf(Text.of(template).render(), "B");
            assertEquals(TextDecoration.State.NOT_SET, style.decoration(TextDecoration.BOLD), template);
        }
        assertNull(styleOf(Text.of("&cA &rB").render(), "B").color());
    }

    @Test
    void theLookAroundTheRenderedTextReachesTheTextAfterAReset() {
        final Component around = Component.text("", Style.style(TextDecoration.BOLD))
                .append(Text.of("&nA &cB").render());
        assertEquals(TextDecoration.State.TRUE, styleOf(around, "B").decoration(TextDecoration.BOLD));
        assertTrue(styleOf(around, "B").decoration(TextDecoration.UNDERLINED) != TextDecoration.State.TRUE);
    }

    @Test
    void segmentsWithoutActionsLookAsBefore() {
        assertEquals(looks(MM.deserialize("<gray>Hello, <white>Steve</white>!")), looks(Text.of("&7Hello, [&fSteve]()!").render()));
        assertEquals(looks(MM.deserialize("<red><bold>Warning:</bold> restart")), looks(Text.of("&c[&lWarning:]() restart").render()));
        assertEquals(looks(MM.deserialize("<bold>A </bold><red>B</red><bold> C</bold> D")),
                looks(Text.of("[&lA [&cB]() C]() D").render()));
    }

    @Test
    void translationsAndObjectsTakeTheCodesBeforeTheirSegment() {
        final Component translation = Text.of("&c[Diamond](lang:item.minecraft.diamond)").render();
        final TranslatableComponent found = (TranslatableComponent) (translation instanceof TranslatableComponent
                ? translation : translation.children().get(0));
        assertEquals(NamedTextColor.RED, found.color());
        final Component sprite = Text.of("&c[x](sprite:block/stone)").render();
        assertEquals(NamedTextColor.RED, sprite.color());
    }
}
