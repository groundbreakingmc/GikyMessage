package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Mistakes written in a template fail it while compiling, with a message that names them. A
 * value from a placeholder never does: it is only known on a render.
 */
class FormatErrorTest extends TextTestBase {

    private static TextFormatException mistake(String template) {
        return assertThrows(TextFormatException.class, () -> Text.of(template), template);
    }

    private static String failure(String template) {
        return mistake(template).reason();
    }

    @Test
    void unknownActionsAreErrors() {
        assertEquals("Unknown action: RUN", failure("[x](RUN:/spawn)"));
        assertEquals("Unknown action: tooltip", failure("[x](tooltip:hi)"));
    }

    @Test
    void anActionNeedsAValueThatIsNotEmpty() {
        assertTrue(failure("[x](show)").contains("needs a value"));
        assertTrue(failure("[x](show:)").contains("empty value"));
        assertTrue(failure("[x](show:\"\")").contains("empty value"));
        assertTrue(failure("[x](suggest:   )").contains("empty value"));
    }

    @Test
    void anActionIsGivenOnce() {
        assertEquals("The show action is given twice", failure("[x](show:a, show:b)"));
        assertTrue(failure("[x](if:{a}, if:{b})").contains("&&"));
    }

    @Test
    void aSegmentHasOneClickActionAndOneKindOfContent() {
        assertEquals("A segment has one click action, and this one has both url and run",
                failure("[x](url:https://example.com, run:/spawn)"));
        assertTrue(failure("[x](copy:a, page:2)").contains("copy and page"));
        assertTrue(failure("[x](head:Steve, sprite:block/stone)").contains("head and sprite"));
    }

    @Test
    void textAfterAClosingQuoteIsAnError() {
        assertTrue(failure("[x](show:\"a\"b)").contains("closing quote"));
        assertEquals(Text.of("[x](show:a, run:/a)").render(), Text.of("[x](show:\"a\" , run:/a)").render());
    }

    @Test
    void invalidFixedValuesAreErrors() {
        assertEquals("Invalid page: two", failure("[x](page:two)"));
        assertEquals("Invalid style value: rainbow", failure("[x](style:rainbow)"));
        assertEquals("Invalid force-style value: gold huge", failure("[x](force-style:gold huge)"));
    }

    @Test
    void aComparisonNeedsTwoEqualsSigns() {
        assertEquals("A comparison needs ==, not =: {group}=vip", failure("[x](if:{group}=vip)"));
        assertEquals(Text.of("x").render(), bound("[x](if:{group}==vip)").render((key, out) -> out.text("vip")));
    }

    @Test
    void branchesMatchTheirConditions() {
        assertTrue(failure("[A|B|C](if:{x})").contains("has 3"));
        assertTrue(failure("[a](if:{x})[A|B](else-if:{y})").contains("no branches"));
    }

    @Test
    void elseGoesRightAfterAConditionAndTakesNone() {
        for (final String template : new String[]{"[B](else)", "[A](if:{x}) [B](else)",
                "[A](if:{x})[B](else)[C](else)", "[A](if:{x})[B](else)[C](else-if:{y})"}) {
            final TextFormatException mistake = mistake(template);
            assertTrue(mistake.reason().contains("goes right after a segment with if"), template);
            assertEquals(template.lastIndexOf("else"), mistake.index(), template);
        }
        assertTrue(failure("[A](if:{x})[B](else:{y})").contains("write else-if:"));
        assertTrue(failure("[A](if:{x})[B](else, unless:{y})").contains("takes no condition"));
        assertTrue(failure("[A](if:{x})[B](else, if:{y})").contains("both else and if"));
        assertEquals("B", plain(bound("[A](unless:{x})[B](else)").render(values("x", "1"))));
    }

    @Test
    void theMessageShowsWhereTheMistakeIs() {
        final TextFormatException mistake = mistake("&7Welcome to [&lSkyCraft](gradient:#55ffff-#5555ff)!");
        assertEquals(26, mistake.index());
        assertEquals("Unknown action: gradient\n"
                + "\t&7Welcome to [&lSkyCraft](gradient:#55ffff-#5555ff)!\n"
                + "\t" + " ".repeat(26) + "^", mistake.getMessage());
    }

    @Test
    void mistakesInBranchesHoversAndConditionsAreFoundInTheTemplate() {
        // In a quoted hover, after an escape of the action list, which its text no longer has.
        assertEquals(20, mistake("[x](show:\"a\\, b [y](colr:red)\")").index());
        // In a branch, and in a condition in the hover of a nested segment.
        assertEquals(12, mistake("[A{x}|B [y](colr:red)](if:{x})").index());
        assertEquals(23, mistake("[[x](show:'[{y}](if:{y}=z)')](run:/a)").index());
        // At the wrong sign of a condition, and at the | that starts a third branch.
        assertEquals(21, mistake("[x](if:{a} && {group}=vip)").index());
        assertEquals(4, mistake("[A|B|C](if:{x})").index());
        // At the second action of a kind that a segment has once.
        assertEquals(12, mistake("[x](run:/a, url:https://example.com)").index());
    }

    @Test
    void aLongTemplateIsShownAroundTheMistake() {
        final String template = "&a" + "word ".repeat(30) + "[here](rn:/spawn)" + " more".repeat(30);
        final String[] lines = mistake(template).getMessage().split("\n");
        assertEquals(3, lines.length);
        assertTrue(lines[1].startsWith("\t...") && lines[1].endsWith("..."), lines[1]);
        assertEquals(lines[1].indexOf("rn:"), lines[2].indexOf('^'));
    }

    @Test
    void aComponentWithoutAFormatHasNoPlace() {
        final TextFormatException failure = assertThrows(TextFormatException.class,
                () -> Text.format(Component.keybind("key.jump")));
        assertEquals(-1, failure.index());
        assertEquals(failure.reason(), failure.getMessage());
    }

    @Test
    void invalidValuesFromPlaceholdersLeaveTheLookAsItIs() {
        assertEquals(Text.of("x").render(), bound("[x](style:{c})").render((key, out) -> out.text("rainbow")));
    }
}
