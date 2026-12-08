package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

/**
 * Click, hover and insertion actions, alone, together and in nested segments.
 */
class TextClickHoverTest extends TextTestBase {

    @Test
    void everyClickActionMakesItsEvent() {
        assertRenders(Component.text("x").clickEvent(ClickEvent.runCommand("/tp 100 64 200")), "[x](run:/tp 100 64 200)");
        assertRenders(Component.text("x").clickEvent(ClickEvent.suggestCommand("/msg ")), "[x](suggest:/msg )");
        assertRenders(Component.text("x").clickEvent(ClickEvent.openUrl("https://example.com/search?q=hello&page=1")),
                "[x](url:https://example.com/search?q=hello&page=1)");
        assertRenders(Component.text("x").clickEvent(ClickEvent.copyToClipboard("some text")), "[x](copy:\"some text\")");
        assertRenders(Component.text("x").clickEvent(ClickEvent.changePage(2)), "[x](page:2)");
    }

    @Test
    void codesBeforeAndInsideASegmentStyleItsText() {
        final ClickEvent<?> spawn = ClickEvent.runCommand("/spawn");
        assertRenders(Component.text("Go", NamedTextColor.GREEN).clickEvent(spawn), "&a[Go](run:/spawn)");
        assertRenders(Component.text("Go", NamedTextColor.GREEN).clickEvent(spawn), "[&aGo](run:/spawn)");
        assertRenders(Component.text("Go", NamedTextColor.YELLOW, TextDecoration.BOLD).clickEvent(spawn),
                "&e&l[Go](run:/spawn)");
    }

    @Test
    void hoverTextHasCodesOfItsOwn() {
        assertRenders(Component.text("x").hoverEvent(Component.text("Hello!")), "[x](show:Hello!)");
        assertRenders(Component.text("x").hoverEvent(Component.text("Bold red", NamedTextColor.RED, TextDecoration.BOLD)),
                "[x](show:&c&lBold red)");
        // The hover starts without the style of its segment.
        assertRenders(Component.text("Peek", NamedTextColor.LIGHT_PURPLE, TextDecoration.ITALIC)
                        .hoverEvent(Component.text("Boo!", NamedTextColor.YELLOW)),
                "&d&o[Peek](show:&eBoo!)");
    }

    @Test
    void quotesAndApostrophesInValues() {
        // Quotes make a quoted value only at its start.
        assertRenders(Component.text("x").clickEvent(ClickEvent.runCommand("/say \"hi\"")), "[x](run:/say \"hi\")");
        assertRenders(Component.text("x").hoverEvent(Component.text("Don't click")), "[x](show:Don't click)");
        assertRenders(Component.text("x").hoverEvent(Component.text("Has spaces here")), "[x](show:'Has spaces here')");
        assertRenders(Component.text("x")
                        .clickEvent(ClickEvent.runCommand("/spawn"))
                        .hoverEvent(Component.text("It's spawn")),
                "[x](show:It's spawn, run:/spawn)");
        assertRenders(Component.text("x")
                        .clickEvent(ClickEvent.runCommand("/spawn"))
                        .hoverEvent(Component.text("Spawn (safe zone)")),
                "[x](show:'Spawn (safe zone)', run:/spawn)");
    }

    @Test
    void aClickAndAHoverGoTogetherInAnyOrder() {
        final Component expected = Component.text("Buy", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/shop buy diamond"))
                .hoverEvent(Component.text("Price: 10 coins"));
        assertRenders(expected, "&a[Buy](run:/shop buy diamond, show:\"Price: 10 coins\")");
        assertRenders(expected, "&a[Buy](show:Price: 10 coins, run:/shop buy diamond)");
    }

    @Test
    void insertionGoesWithOtherEvents() {
        assertRenders(Component.text("x").insertion("hello "), "[x](insert:\"hello \")");
        assertRenders(Component.text("x").clickEvent(ClickEvent.runCommand("/spawn")).insertion("spawn"),
                "[x](run:/spawn, insert:spawn)");
        assertRenders(Component.text("x").hoverEvent(Component.text("Shift to insert")).insertion("Steve"),
                "[x](show:Shift to insert, insert:Steve)");
    }

    @Test
    void nestedSegmentsKeepTheirOwnEvents() {
        // The events of the outer segment reach the inner text; the inner ones win.
        assertRenders(Component.text("outer ").clickEvent(ClickEvent.runCommand("/outer"))
                        .append(Component.text("inner").hoverEvent(Component.text("tip"))),
                "[outer [inner](show:tip)](run:/outer)");
        assertRenders(Component.text("outer ").clickEvent(ClickEvent.runCommand("/outer"))
                        .append(Component.text("inner").clickEvent(ClickEvent.runCommand("/inner"))),
                "[outer [inner](run:/inner)](run:/outer)");
        assertRenders(Component.text("outer ")
                        .clickEvent(ClickEvent.runCommand("/outer"))
                        .hoverEvent(Component.text("outer tip"))
                        .append(Component.text("inner").hoverEvent(Component.text("inner tip"))),
                "[outer [inner](show:inner tip)](run:/outer, show:outer tip)");
        assertRenders(Component.text("L1 ").clickEvent(ClickEvent.runCommand("/l1"))
                        .append(Component.text("L2 ").hoverEvent(Component.text("tip"))
                                .append(Component.text("L3").clickEvent(ClickEvent.runCommand("/l3")))),
                "[L1 [L2 [L3](run:/l3)](show:tip)](run:/l1)");
        assertRenders(Component.text("").clickEvent(ClickEvent.runCommand("/cmd"))
                        .append(Component.text("outer ", NamedTextColor.RED))
                        .append(Component.text("inner", NamedTextColor.RED).hoverEvent(Component.text("tip"))),
                "&c[outer [inner](show:tip)](run:/cmd)");
    }
}
