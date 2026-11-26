package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.key.InvalidKeyException;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;

import java.util.Base64;
import java.util.UUID;

/**
 * Reads the values of head and flat-head. It is a class of its own because it uses Adventure's
 * object types, absent before 4.25: only templates with heads load it.
 *
 * <p>The form of a value tells what it names: a UUID, a skin texture of a resource pack as a key
 * with a namespace or a path, a player name of up to 16 characters, or the {@code textures}
 * value of a profile, the base64 text that skin sites give.
 */
final class Heads {

    private static final int MAX_NAME_LENGTH = 16;

    private Heads() {
    }

    /**
     * Reads a head from its value.
     *
     * @param value the value as written or read from placeholders
     * @param hat   whether the head shows the hat layer of the skin
     * @return the head, or null when the value names none
     */
    static PlayerHeadObjectContents fromValue(String value, boolean hat) {
        if (value.isEmpty()) return null;
        final PlayerHeadObjectContents.Builder head = ObjectContents.playerHead().hat(hat);

        final UUID id = uuid(value);
        if (id != null) return head.id(id).build();

        // Player names have neither, base64 has no colon and no key has capitals.
        if (value.indexOf(':') >= 0 || value.indexOf('/') >= 0) {
            try {
                return head.texture(Key.key(value)).build();
            } catch (InvalidKeyException notAKey) {
                if (value.indexOf(':') >= 0) return null;
            }
        }

        if (value.length() <= MAX_NAME_LENGTH) {
            try {
                return head.name(value).build();
            } catch (IllegalArgumentException rejected) {
                // Newer Adventure rejects names that no player can have, such as ones with spaces.
                return null;
            }
        }

        return isTextures(value)
                ? head.profileProperty(PlayerHeadObjectContents.property("textures", value)).build()
                : null;
    }

    /**
     * The value that names a head, in a form {@link #fromValue} reads. The textures value of its
     * profile comes first, since it shows the skin without a lookup, then the UUID, the player
     * name and the skin texture.
     *
     * @param head the head
     * @return the value, or null for a head that names none of them
     */
    static String valueOf(PlayerHeadObjectContents head) {
        for (final PlayerHeadObjectContents.ProfileProperty property : head.profileProperties()) {
            if (property.name().equals("textures")) return property.value();
        }
        if (head.id() != null) return head.id().toString();
        if (head.name() != null) return head.name();
        return head.texture() != null ? head.texture().asString() : null;
    }

    /**
     * The head a placeholder reported as a component, shown with or without the hat layer. A
     * plugin reports the skin of a player that way, as the server has it, including one set by
     * a skin plugin: {@code Component.object(ObjectContents.playerHead(player))} on Paper.
     *
     * @return the head, or null when the value is no head
     */
    static PlayerHeadObjectContents fromComponent(Object value, boolean hat) {
        if (!(value instanceof ObjectComponent object)
                || !(object.contents() instanceof PlayerHeadObjectContents head)) return null;
        return head.hat() == hat ? head : head.toBuilder().hat(hat).build();
    }

    // A UUID with or without its dashes.
    private static UUID uuid(String value) {
        final int length = value.length();
        if (length != 32 && length != 36) return null;
        for (int index = 0; index < length; index++) {
            final char character = value.charAt(index);
            final boolean dash = length == 36 && (index == 8 || index == 13 || index == 18 || index == 23);
            if (dash ? character != '-' : Character.digit(character, 16) == -1) return null;
        }
        final String hex = length == 32 ? value : value.replace("-", "");
        return new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16),
                Long.parseUnsignedLong(hex.substring(16), 16));
    }

    // The textures value of a profile is base64 of a JSON object.
    private static boolean isTextures(String value) {
        try {
            final byte[] decoded = Base64.getDecoder().decode(value);
            return decoded.length > 0 && decoded[0] == '{';
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
    }
}
