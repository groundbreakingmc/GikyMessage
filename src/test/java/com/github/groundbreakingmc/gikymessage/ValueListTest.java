package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Values joined by | on the right side of a comparison: == holds for any of them and != for
 * none of them.
 */
class ValueListTest extends TextTestBase {

    private static String shown(String template, String group) {
        final StringBuilder builder = new StringBuilder();
        append(builder, bound(template).render((key, out) -> out.text(group)));
        return builder.toString();
    }

    private static void append(StringBuilder builder, Component component) {
        if (component instanceof TextComponent text) builder.append(text.content());
        for (final Component child : component.children()) append(builder, child);
    }

    @Test
    void equalsHoldsForAnyValue() {
        assertEquals("staff", shown("[staff](if:{group}==owner|admin)", "owner"));
        assertEquals("staff", shown("[staff](if:{group} == owner | admin)", "admin"));
        assertEquals("", shown("[staff](if:{group}==owner|admin)", "player"));
    }

    @Test
    void notEqualsHoldsForNoneOfThem() {
        assertEquals("", shown("[player](if:{group}!=owner|admin)", "owner"));
        assertEquals("", shown("[player](if:{group}!=owner|admin)", "admin"));
        assertEquals("player", shown("[player](if:{group}!=owner|admin)", "vip"));
    }

    @Test
    void unlessInvertsTheWholeList() {
        assertEquals("", shown("[player](unless:{group}==owner|admin)", "admin"));
        assertEquals("player", shown("[player](unless:{group}==owner|admin)", "vip"));
        assertEquals("staff", shown("[staff](unless:{group}!=owner|admin)", "owner"));
    }

    @Test
    void listsWorkInBranchesAndBesideOtherConditions() {
        final String ranks = "[Staff](if:{group}==owner|admin)[VIP](else-if:{group}==vip|mvp)[Player](else)";
        assertEquals("Staff", shown(ranks, "admin"));
        assertEquals("VIP", shown(ranks, "mvp"));
        assertEquals("Player", shown(ranks, "default"));
        assertEquals("x", shown("[x](if:{group}==a|b || {group}==c)", "c"));
    }

    @Test
    void anEscapedPipeIsPartOfTheValue() {
        assertEquals("x", shown("[x](if:{group}==a\\|b)", "a|b"));
        assertEquals("", shown("[x](if:{group}==a\\|b)", "a"));
    }

    @Test
    void misplacedListsAreErrors() {
        assertThrows(TextFormatException.class, () -> Text.of("[x](if:{level}>=10|20)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](if:{level}<1|2)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](if:{a}|{b}==x)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](if:{a} | {b})"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](if:{group}==a|)"));
    }
}
