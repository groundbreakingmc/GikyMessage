package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Heads named by a name, a UUID, a skin texture or a textures value, or reported by a
 * placeholder, with or without the hat layer.
 */
class HeadValueTest extends TextTestBase {

    private static final UUID NOTCH = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final String TEXTURES = Base64.getEncoder().encodeToString(
            "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/abc\"}}}"
                    .getBytes(StandardCharsets.UTF_8));

    private static PlayerHeadObjectContents head(Component component) {
        return (PlayerHeadObjectContents) assertInstanceOf(ObjectComponent.class, component).contents();
    }

    @Test
    void theFormOfTheValueTellsWhatItNames() {
        assertEquals("Steve", head(Text.of("[x](head:Steve)").render()).name());
        assertEquals(".Steve", head(Text.of("[x](head:.Steve)").render()).name());
        assertEquals(NOTCH, head(Text.of("[x](head:069a79f4-44e9-4726-a5be-fca90e38aaf5)").render()).id());
        assertEquals(NOTCH, head(Text.of("[x](head:069a79f444e94726a5befca90e38aaf5)").render()).id());
        assertEquals(Key.key("entity/player/wide/steve"),
                head(Text.of("[x](head:entity/player/wide/steve)").render()).texture());
        assertEquals(Key.key("myserver", "skins/knight"),
                head(Text.of("[x](head:myserver:skins/knight)").render()).texture());
        assertEquals(List.of(PlayerHeadObjectContents.property("textures", TEXTURES)),
                head(Text.of("[x](head:" + TEXTURES + ")").render()).profileProperties());
    }

    @Test
    void aFixedValueThatNamesNoHeadIsAnError() {
        assertThrows(TextFormatException.class, () -> Text.of("[x](head:Steve Jobs)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](head:this-is-not-a-texture-value-at-all)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](head:Bad:Key)"));
    }

    @Test
    void aPlaceholderValueThatNamesNoHeadLeavesTheText() {
        assertEquals(Component.text("x"), bound("[x](head:{name})").render((key, out) -> out.text("Steve Jobs")));
        assertEquals(NOTCH, head(bound("[x](head:{name})").render((key, out) -> out.text(NOTCH.toString()))).id());
    }

    @Test
    void flatHeadLeavesOutTheHatLayer() {
        assertTrue(head(Text.of("[x](head:Steve)").render()).hat());
        assertFalse(head(Text.of("[x](flat-head:Steve)").render()).hat());
        assertFalse(head(bound("[{player}](flat-head)").render((key, out) -> out.text("Steve"))).hat());
        assertThrows(TextFormatException.class, () -> Text.of("[x](head:Steve, flat-head:Steve)"));
    }

    @Test
    void aHeadFromAPlaceholderKeepsItsSkin() {
        final PlayerHeadObjectContents.SkinSource steve = builder -> builder.name("Steve").id(NOTCH);
        final Component skin = Component.object(ObjectContents.playerHead(steve));
        final PlayerHeadObjectContents flat = head(bound("[x](flat-head:{skin})").render((key, out) -> out.component(skin)));
        assertEquals(NOTCH, flat.id());
        assertFalse(flat.hat());
        assertTrue(head(bound("[x](head:{skin})").render((key, out) -> out.component(skin))).hat());
    }
}
