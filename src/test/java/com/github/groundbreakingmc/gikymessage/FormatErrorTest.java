package com.github.groundbreakingmc.gikymessage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Mistakes written in a template fail it while compiling, with a message that names them. A
 * value from a placeholder never does: it is only known on a render.
 */
class FormatErrorTest extends TextTestBase {

    private static String failure(String template) {
        return assertThrows(TextFormatException.class, () -> Text.of(template), template).getMessage();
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
        assertEquals("A segment has one click action, and this one has both run and url",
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
    void invalidValuesFromPlaceholdersLeaveTheLookAsItIs() {
        assertEquals(Text.of("x").render(), bound("[x](style:{c})").render((key, out) -> out.text("rainbow")));
    }
}
