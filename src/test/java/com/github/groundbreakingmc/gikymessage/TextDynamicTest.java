package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Placeholders in text and in action values, and whole messages that mix them with codes and events.
 */
class TextDynamicTest extends TextTestBase {

    @Test
    void aPlaceholderWithoutAValueStaysAsWritten() {
        assertRenders(Component.text("Hello, {player}!"), "Hello, {player}!");
    }

    @Test
    void aPlaceholderTakesTheStyleAroundIt() {
        assertRenders(Component.text("Hello, Steve!", NamedTextColor.YELLOW), "&eHello, {player}!", "player", "Steve");
        assertRenders(Component.text("Player: Steve", NamedTextColor.GREEN, TextDecoration.BOLD),
                "&a&lPlayer: {player}", "player", "Steve");
        assertRenders(Component.text("Steve joined"), "{player} joined", "player", "Steve");
    }

    @Test
    void placeholdersRepeatAndComeInAnyOrder() {
        assertRenders(Component.text("Steve vs Steve"), "{player} vs {player}", "player", "Steve");
        assertRenders(Component.text("100 coins for Steve Jobs"), "{coins} coins for {player}",
                "player", "Steve Jobs", "coins", "100");
        assertRenders(Component.text("Steve killed Alex with a sword"), "{killer} killed {victim} with {weapon}",
                "killer", "Steve", "victim", "Alex", "weapon", "a sword");
    }

    @Test
    void valuesKeepTheirTextAndStyle() {
        final Text<TestValues> text = bound("&e前{value}後");
        assertEquals(MM.serialize(Component.text("前😀後", NamedTextColor.YELLOW)),
                MM.serialize(text.render(values("value", Component.text("😀")))));
        final Component styled = Component.text("red", NamedTextColor.RED).append(Component.text("child"));
        assertEquals(MM.serialize(Component.text("前", NamedTextColor.YELLOW).append(styled).append(Component.text("後"))),
                MM.serialize(text.render(values("value", styled))));
        // Codes in a value are shown, not read.
        assertRenders(Component.text("x").hoverEvent(Component.text("&cSteve")), "[x](show:{player})", "player", "&cSteve");
    }

    @Test
    void aResolverMayRenderAnotherText() {
        // The inner text renders while the outer one is still resolving its values.
        final Text<TestValues> inner = bound("Inner {value}");
        final Component rendered = bound("Outer {nested}").render((key, value) ->
                value.component(inner.render(values("value", "ok"))));
        assertEquals(MM.serialize(Component.text("Outer Inner ok")), MM.serialize(rendered));
    }

    @Test
    void placeholdersInClickValues() {
        assertRenders(Component.text("TP to Steve").clickEvent(ClickEvent.runCommand("/tp Steve")),
                "[TP to {player}](run:/tp {player})", "player", "Steve");
        assertRenders(Component.text("x").clickEvent(ClickEvent.suggestCommand("/msg Steve Jobs ")),
                "[x](suggest:/msg {player} )", "player", "Steve Jobs");
        assertRenders(Component.text("x").clickEvent(ClickEvent.openUrl("https://example.com/Steve")),
                "[x](url:https://example.com/{player})", "player", "Steve");
        assertRenders(Component.text("Steve killed Alex").clickEvent(ClickEvent.runCommand("/spectate Alex Steve sword")),
                "[{killer} killed {victim}](run:/spectate {victim} {killer} {weapon})",
                "killer", "Steve", "victim", "Alex", "weapon", "sword");
        // A long value in another script keeps every character.
        final String prefix = "текст😀".repeat(64);
        assertEquals(ClickEvent.copyToClipboard(prefix + "AB尾A"),
                bound("[x](copy:'" + prefix + "{a}{b}尾{a}')")
                        .render(values("a", Component.text("A"), "b", Component.text("B"))).clickEvent());
    }

    @Test
    void placeholdersInHoverText() {
        assertRenders(Component.text("Steve", NamedTextColor.GOLD).hoverEvent(Component.text("Inspect Steve, 100 coins")),
                "&6[{player}](show:'Inspect {player}, {coins} coins')", "player", "Steve", "coins", "100");
        assertRenders(Component.text("x").hoverEvent(Component.text("Steve", NamedTextColor.GOLD)),
                "[x](show:&6{player})", "player", "Steve");
    }

    @Test
    void placeholdersInSeveralActionsAtOnce() {
        assertRenders(Component.text("Steve paid 100")
                        .clickEvent(ClickEvent.runCommand("/pay Steve 100"))
                        .hoverEvent(Component.text("Pay 100 to Steve")),
                "[{player} paid {coins}](run:/pay {player} {coins}, show:'Pay {coins} to {player}')",
                "player", "Steve", "coins", "100");
        assertRenders(Component.text("Steve", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/tp Steve"))
                        .hoverEvent(Component.text("Teleport to Steve")),
                "&a[{player}](show:'Teleport to {player}', run:/tp {player})", "player", "Steve");
    }

    @Test
    void wholeMessages() {
        assertRenders(Component.text("Text ", NamedTextColor.RED, TextDecoration.BOLD)
                        .append(Component.text("simple text ").clickEvent(ClickEvent.runCommand("/cmd"))
                                .append(Component.text("@").hoverEvent(Component.text("Hover text")))),
                "&c&lText [{text} [@](show:Hover text)](run:/{command})", "text", "simple text", "command", "cmd");
        assertRenders(Component.empty()
                        .append(Component.text("Steve").clickEvent(ClickEvent.runCommand("/tp Steve")))
                        .append(Component.text(" "))
                        .append(Component.text("Alex").clickEvent(ClickEvent.runCommand("/tp Alex"))),
                "[{p1}](run:/tp {p1}) [{p2}](run:/tp {p2})", "p1", "Steve", "p2", "Alex");
        assertRenders(Component.text("[", NamedTextColor.GRAY)
                        .append(Component.text("Steve", NamedTextColor.GOLD).clickEvent(ClickEvent.runCommand("/whois Steve")))
                        .append(Component.text("]")),
                "&7\\[&6[{player}](run:/whois {player})&7]", "player", "Steve");
        assertRenders(Component.text("Stats ").clickEvent(ClickEvent.runCommand("/stats Steve"))
                        .append(Component.text("100 coins").hoverEvent(Component.text("Steve has 100 coins"))),
                "[Stats [{coins} coins](show:'{player} has {coins} coins')](run:/stats {player})",
                "player", "Steve", "coins", "100");
    }
}
