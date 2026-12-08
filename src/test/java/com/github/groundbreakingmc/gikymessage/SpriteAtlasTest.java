package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.object.SpriteObjectContents;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sprites from the blocks atlas or the one the atlas action names.
 */
class SpriteAtlasTest extends TextTestBase {

    @Test
    void aSpriteComesFromTheBlocksAtlasOrTheOneNamed() {
        final SpriteObjectContents blocks = (SpriteObjectContents) assertInstanceOf(ObjectComponent.class,
                Text.of("[x](sprite:block/stone)").render()).contents();
        assertEquals(SpriteObjectContents.DEFAULT_ATLAS, blocks.atlas());

        final SpriteObjectContents heart = (SpriteObjectContents) assertInstanceOf(ObjectComponent.class,
                Text.of("[x](sprite:hud/heart/full, atlas:gui)").render()).contents();
        assertEquals(Key.key("gui"), heart.atlas());
        assertEquals(Key.key("hud/heart/full"), heart.sprite());
    }

    @Test
    void anAtlasGoesWithASprite() {
        assertThrows(TextFormatException.class, () -> Text.of("[x](atlas:gui)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](head:Steve, atlas:gui)"));
    }

    @Test
    void invalidKeysAreErrors() {
        assertThrows(TextFormatException.class, () -> Text.of("[x](sprite:Not A Key)"));
        assertThrows(TextFormatException.class, () -> Text.of("[x](sprite:block/stone, atlas:Not A Key)"));
    }
}
