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
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link Text#format(Component, Pattern)} writes a component as a format string that compiles to
 * a component that looks and acts the same, and {@link Text#of(Component)} compiles it.
 */
class ComponentFormatTest extends TextTestBase {

    private static final Pattern PERCENT = Pattern.compile("%([^%]+)%");
    private static final Pattern ANGLE = Pattern.compile("<([a-z_]+)>");

    @ParameterizedTest
    @ValueSource(strings = {
            "<red><bold>Text <!bold>bold</!bold> continue...",
            "<gray>Hello, <white>Steve</white>!",
            "<b>Bold</b> normal <i>italic</i> <u><st>both</st></u> <obf>x</obf>",
            "<gradient:#55ffff:#5555ff><bold>SkyCraft</bold></gradient> <gray>» <white>Welcome!",
            "<rainbow>Rainbow text</rainbow>",
            "<click:run_command:/spawn><hover:show_text:'<green>Click, to teleport'><gold>[Spawn]</gold></hover></click> after",
            "<click:open_url:'https://example.com/a?b=1,2'><blue><u>Link</u></blue></click>",
            "<click:copy_to_clipboard:'play.example.com'>Copy</click><click:change_page:3>Page</click>",
            "<click:suggest_command:'/msg Steve '>Message</click>",
            "<insert:'hi, there'><u>ins</u></insert>",
            "<shadow:#ff0000:0.5>Sh <red>red</red></shadow> <shadow:black>dark</shadow> <!shadow>none",
            "<font:uniform>font</font> <font:myfonts:big>big</font>",
            "<lang:item.minecraft.diamond> and <lang_or:block.stone:Stone>",
            "<hover:show_text:'<hover:show_text:inner>outer'>nested hover</hover>",
            "<gray>Tom & Jerry &c #ff0000 $123456 $#123456 a\\\\b [x](y) {k} <red>]( | \\</red>",
            "<red>line one<newline><gray>line two",
            "<#ff8800>orange <bold>bold</bold> <#ff8800>same",
            "<red>a<bold>b</bold>c&</red><red><bold>d</bold></red>",
    })
    void looksTheSameAfterCompiling(String miniMessage) {
        final Component component = MM.deserialize(miniMessage);
        assertEquals(looks(component), looks(Text.of(component).render()), Text.format(component));
    }

    @Test
    void writesTheShortestCodes() {
        assertEquals("&c&lText &cbold&l continue...",
                Text.format(MM.deserialize("<red><bold>Text <!bold>bold</!bold> continue...")));
        assertEquals("&lA &c&lB&r&l C", Text.format(MM.deserialize("<b>A <red>B</red> C</b>")));
        assertEquals("&#ff8800orange &lbold&#ff8800 same",
                Text.format(MM.deserialize("<#ff8800>orange <bold>bold</bold> same")));
        assertEquals("$#ff0000:7fSh &c$#ff0000:7fred", Text.format(MM.deserialize("<shadow:#ff0000:0.5>Sh <red>red")));
    }

    @Test
    void escapesTextThatWouldReadAsSyntax() {
        final String text = "Tom & Jerry &c #ff0000 $123456 $#123456 a\\b [x](y) {k\nline";
        // After \$ the # is escaped too, or #123456 would still be a color.
        assertEquals("Tom & Jerry \\&c \\#ff0000 \\$123456 \\$\\#123456 a\\\\b \\[x\\](y) \\{k\\nline",
                Text.format(Component.text(text), PERCENT));
        assertEquals(Component.text(text), Text.of(Component.text(text), PERCENT, key -> null).render().compact());
        // Text that is written the same way joins, so a & never meets the text of the next piece.
        final Component split = Component.text("a&", NamedTextColor.RED).append(Component.text("cool", NamedTextColor.RED));
        assertEquals(looks(split), looks(Text.of(split).render()));
    }

    @Test
    void turnsMatchesOfThePatternIntoPlaceholders() {
        assertEquals("{player} joined", Text.format(Component.text("{player} joined")));
        assertEquals("{player} joined \\{x}", Text.format(Component.text("%player% joined {x}"), PERCENT));
        assertEquals("&7Hello, &f{player}&7!", Text.format(MM.deserialize("<gray>Hello, <white><player></white>!"), ANGLE));
        assertEquals("[x](run:/msg {player} hi, show:{player})", Text.format(Component.text("x")
                .clickEvent(ClickEvent.runCommand("/msg %player% hi"))
                .hoverEvent(HoverEvent.showText(Component.text("%player%"))), PERCENT));

        final Text<TestValues> text = Text.of(MM.deserialize("<gray>Hi, <white><player></white>!"), ANGLE,
                key -> (context, value) -> context.resolve(key, value));
        assertEquals(java.util.List.of("player"), text.keys());
        assertEquals(looks(MM.deserialize("<gray>Hi, <white>Steve</white>!")),
                looks(text.render((key, value) -> value.text("Steve"))));
    }

    @Test
    void quotesValuesThatAnActionListCannotHoldAsTheyAre() {
        final String[] values = {"/msg Steve ", " lead", "a, b", "(a)", "\"quoted\"", "it's \"both\"", "back\\slash, x"};
        for (final String value : values) {
            final Component component = Component.text("x").clickEvent(ClickEvent.suggestCommand(value));
            assertEquals(component.clickEvent(), Text.of(component).render().clickEvent(), Text.format(component));
        }
        final Component insert = Component.text("x").insertion("a, \\ b");
        assertEquals("a, \\ b", Text.of(insert).render().insertion(), Text.format(insert));
    }

    @Test
    void leavesOutDecorationsThatAreSwitchedOff() {
        assertEquals("A B", Text.format(Component.text("A ", Style.style(TextDecoration.BOLD.withState(false)))
                .append(Component.text("B"))));
        assertEquals("x", Text.format(Component.text("x").shadowColor(ShadowColor.none())));
    }

    @Test
    void writesHeadsAndSprites() {
        final UUID id = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        final Component heads = Component.text("")
                .append(Component.object(ObjectContents.playerHead().name("Notch").build()))
                .append(Component.object(ObjectContents.playerHead().id(id).hat(false).build()))
                .append(Component.object(ObjectContents.playerHead().profileProperty(
                        PlayerHeadObjectContents.property("textures", "eyJ0ZXh0dXJlcyI6e319")).build()))
                .append(Component.object(ObjectContents.sprite(Key.key("item/diamond"))).color(NamedTextColor.RED))
                .append(Component.object(ObjectContents.sprite(Key.key("gui"), Key.key("hud/heart/full"))));
        assertEquals("[](head:Notch)[](flat-head:069a79f4-44e9-4726-a5be-fca90e38aaf5)[](head:eyJ0ZXh0dXJlcyI6e319)"
                + "&c[](sprite:item/diamond)&r[](sprite:hud/heart/full, atlas:gui)", Text.format(heads));
        assertEquals(looks(heads), looks(Text.of(heads).render()));
    }

    @Test
    void writesNamedColorsAsCodesAndOthersAsHex() {
        final Component component = Component.text("a", TextColor.color(0x123456)).append(Component.text("b", NamedTextColor.RED));
        assertEquals("&#123456a&cb", Text.format(component));
    }

    @Test
    void rejectsWhatNoFormatStringShows() {
        final Component[] components = {
                Component.keybind("key.jump"),
                Component.score("Steve", "kills"),
                Component.selector("@p"),
                Component.translatable("chat.type.text", Component.text("Steve"), Component.text("hi")),
                Component.text("x").hoverEvent(HoverEvent.showEntity(Key.key("pig"), UUID.randomUUID())),
                Component.text("x").clickEvent(ClickEvent.openFile("/tmp/file")),
                Component.text("a").append(Component.text("b").hoverEvent(HoverEvent.showText(Component.keybind("key.jump")))),
        };
        for (final Component component : components) {
            assertThrows(TextFormatException.class, () -> Text.format(component), component.toString());
        }
        assertThrows(IllegalArgumentException.class, () -> Text.format(Component.text("x"), Pattern.compile("%[^%]+%")));
    }

    @Test
    void writesNothingForAnEmptyComponent() {
        assertEquals("", Text.format(Component.empty()));
        assertEquals(Component.empty(), Text.of(Component.empty()).render());
    }
}
