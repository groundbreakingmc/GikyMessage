package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import net.kyori.adventure.text.object.SpriteObjectContents;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes a component as a format string that compiles to a component that looks and acts the
 * same. The tree is read as the game reads it: every piece of text gets the style it ends up
 * with, then codes give each piece its look and segments its events.
 *
 * <p>Codes can only switch a decoration on, so one that a component switches off is written as
 * not set: a piece the tree leaves unbold is unbold. The look of the components around the
 * finished text, such as the italic of item lore, no longer meets an explicit {@code false}.
 * Text that the pattern of placeholders matches becomes a placeholder; all other text is kept
 * as it reads, escaped where it would look like a code.
 */
final class FormatWriter {

    /** The placeholders written as they are: {@code {key}}. */
    static final Pattern BRACES = Pattern.compile("\\{([^{}]+)}");

    private static final String LEGACY_CODES = "0123456789abcdef";
    private static final TextDecoration[] DECORATIONS = TextDecoration.values();
    private static final char[] DECORATION_CODES = new char[DECORATIONS.length];

    static {
        DECORATION_CODES[TextDecoration.OBFUSCATED.ordinal()] = 'k';
        DECORATION_CODES[TextDecoration.BOLD.ordinal()] = 'l';
        DECORATION_CODES[TextDecoration.STRIKETHROUGH.ordinal()] = 'm';
        DECORATION_CODES[TextDecoration.UNDERLINED.ordinal()] = 'n';
        DECORATION_CODES[TextDecoration.ITALIC.ordinal()] = 'o';
    }

    private final Pattern placeholders;
    private final StringBuilder out = new StringBuilder();
    // The look that the codes written so far give the text that follows.
    private TextColor color;
    private int decorations;
    private ShadowColor shadow;

    private FormatWriter(Pattern placeholders) {
        this.placeholders = placeholders;
    }

    /**
     * Writes a component.
     *
     * @param component    the component
     * @param placeholders the pattern of placeholders in its text, with the key in group 1
     * @return the format string
     * @throws TextFormatException if the component holds something no format string shows
     */
    static String write(Component component, Pattern placeholders) {
        final List<Piece> pieces = new ArrayList<>();
        collect(component, Style.empty(), pieces);
        final FormatWriter writer = new FormatWriter(placeholders);
        writer.writePieces(pieces);
        return writer.out.toString();
    }

    // The pieces of the tree in reading order, each with the style it ends up with. Text next to
    // text that is written the same way joins it, so codes or brackets stand between any two
    // pieces of text: a & or a # at the end of one never forms a code with the next.
    private static void collect(Component component, Style inherited, List<Piece> pieces) {
        final Style style = inherited.merge(component.style());
        if (component instanceof TextComponent text) {
            if (!text.content().isEmpty()) {
                final Piece last = pieces.isEmpty() ? null : pieces.get(pieces.size() - 1);
                if (last != null && last.kind == Piece.TEXT && sameLook(last.style, style) && sameEvents(last.style, style)) {
                    pieces.set(pieces.size() - 1, new Piece(Piece.TEXT, last.text + text.content(), null, last.style));
                } else {
                    pieces.add(new Piece(Piece.TEXT, text.content(), null, style));
                }
            }
        } else if (component instanceof TranslatableComponent translatable) {
            if (Translations.hasArguments(translatable)) {
                throw unsupported("Translation arguments of " + translatable.key());
            }
            final String fallback = Platform.TRANSLATION_FALLBACKS ? translatable.fallback() : null;
            // Without a fallback the game shows the key to clients that lack it.
            pieces.add(new Piece(Piece.LANG, fallback != null ? fallback : translatable.key(), translatable.key(), style));
        } else if (Platform.OBJECT_COMPONENTS && ObjectPieces.isObject(component)) {
            pieces.add(ObjectPieces.of(component, style));
        } else {
            throw unsupported(component.getClass().getSimpleName());
        }
        for (final Component child : component.children()) {
            collect(child, style, pieces);
        }
    }

    private void writePieces(List<Piece> pieces) {
        int index = 0;
        while (index < pieces.size()) {
            final Piece first = pieces.get(index);
            // A segment holds the pieces next to each other with the same events; one that
            // shows content of its own, such as a translation, has a segment to itself.
            int end = index + 1;
            if (first.kind == Piece.TEXT) {
                while (end < pieces.size() && pieces.get(end).kind == Piece.TEXT
                        && sameEvents(pieces.get(end).style, first.style)) {
                    end++;
                }
            }
            this.codes(first.style);
            if (first.kind == Piece.TEXT && !hasEvents(first.style)) {
                for (int piece = index; piece < end; piece++) {
                    this.codes(pieces.get(piece).style);
                    this.text(pieces.get(piece).text);
                }
            } else {
                this.segment(pieces, index, end);
            }
            index = end;
        }
    }

    // Codes inside a segment end at its ], so the look before it continues after it.
    private void segment(List<Piece> pieces, int start, int end) {
        final TextColor color = this.color;
        final int decorations = this.decorations;
        final ShadowColor shadow = this.shadow;
        final Piece first = pieces.get(start);
        this.out.append('[');
        if (first.kind != Piece.HEAD && first.kind != Piece.FLAT_HEAD && first.kind != Piece.SPRITE) {
            for (int piece = start; piece < end; piece++) {
                this.codes(pieces.get(piece).style);
                this.text(pieces.get(piece).text);
            }
        }
        this.out.append("](");
        final int actions = this.out.length();
        this.events(first.style);
        switch (first.kind) {
            case Piece.LANG -> this.action(actions, "lang", this.values(first.value));
            case Piece.HEAD -> this.action(actions, "head", first.value);
            case Piece.FLAT_HEAD -> this.action(actions, "flat-head", first.value);
            case Piece.SPRITE -> {
                this.action(actions, "sprite", first.value);
                if (first.atlas != null) this.action(actions, "atlas", first.atlas);
            }
            default -> {
            }
        }
        this.out.append(')');
        this.color = color;
        this.decorations = decorations;
        this.shadow = shadow;
    }

    private void events(Style style) {
        final int actions = this.out.length();
        final ClickEvent<?> click = style.clickEvent();
        if (click != null) {
            final String name = Clicks.name(click);
            switch (name) {
                case "run_command" -> this.action(actions, "run", this.values(Clicks.text(click)));
                case "suggest_command" -> this.action(actions, "suggest", this.values(Clicks.text(click)));
                case "open_url" -> this.action(actions, "url", this.values(Clicks.text(click)));
                case "copy_to_clipboard" -> this.action(actions, "copy", this.values(Clicks.text(click)));
                case "change_page" -> this.action(actions, "page", Integer.toString(Clicks.page(click)));
                default -> throw unsupported("The " + name + " click action");
            }
        }
        final HoverEvent<?> hover = style.hoverEvent();
        if (hover != null) {
            if (hover.action() != HoverEvent.Action.SHOW_TEXT) {
                throw unsupported("The " + HoverEvent.Action.NAMES.key(hover.action()) + " hover action");
            }
            this.action(actions, "show", write((Component) hover.value(), this.placeholders));
        }
        if (style.insertion() != null) this.action(actions, "insert", this.values(style.insertion()));
        if (style.font() != null) this.action(actions, "font", key(style.font()));
    }

    // Adds an action to the list that starts at start; an empty value, which does nothing, is
    // left out, since an action list does not take one. The value is escaped already, so only
    // the quote around it, where it needs one, is escaped here.
    private void action(int start, String name, String value) {
        if (value.isEmpty()) return;
        if (this.out.length() > start) this.out.append(", ");
        this.out.append(name).append(':');
        final boolean quoted = !pairsParentheses(value)
                || value.charAt(0) == '"' || value.charAt(0) == '\''
                || value.charAt(0) == ' ' || value.charAt(value.length() - 1) == ' ';
        if (!quoted) {
            this.out.append(value);
            return;
        }
        final char quote = value.indexOf('"') >= 0 && value.indexOf('\'') < 0 ? '\'' : '"';
        this.out.append(quote);
        for (int index = 0; index < value.length(); index++) {
            final char character = value.charAt(index);
            if (character == '\\' && index + 1 < value.length()) {
                this.out.append(character).append(value.charAt(++index));
                continue;
            }
            if (character == quote) this.out.append('\\');
            this.out.append(character);
        }
        this.out.append(quote);
    }

    // Whether a value can go without quotes: it has no comma and its parentheses are paired,
    // escaped signs aside.
    private static boolean pairsParentheses(String value) {
        int depth = 0;
        for (int index = 0; index < value.length(); index++) {
            switch (value.charAt(index)) {
                case '\\' -> index++;
                case ',' -> {
                    return false;
                }
                case '(' -> depth++;
                case ')' -> {
                    if (--depth < 0) return false;
                }
                default -> {
                }
            }
        }
        return depth == 0;
    }

    // The codes that turn the look written so far into the look of this style. A color code
    // ends decorations and the shadow, so they are written again after one.
    private void codes(Style style) {
        final TextColor color = style.color();
        final int decorations = decorationsOf(style);
        final ShadowColor shadow = shadowOf(style);
        final boolean keeps = Compiler.same(color, this.color)
                && (this.decorations & ~decorations) == 0
                && (shadow != null || this.shadow == null);
        if (!keeps) {
            if (color == null) {
                this.out.append("&r");
            } else if (color instanceof NamedTextColor named) {
                this.out.append('&').append(LEGACY_CODES.charAt(legacyIndex(named)));
            } else {
                this.out.append("&#").append(String.format("%06x", color.value()));
            }
            this.color = color;
            this.decorations = 0;
            this.shadow = null;
        }
        for (final TextDecoration decoration : DECORATIONS) {
            final int bit = 1 << decoration.ordinal();
            if ((decorations & bit) != 0 && (this.decorations & bit) == 0) {
                this.out.append('&').append(DECORATION_CODES[decoration.ordinal()]);
            }
        }
        this.decorations = decorations;
        if (shadow != null && !Compiler.same(shadow, this.shadow)) {
            final int argb = shadow.value();
            this.out.append("$#").append(String.format("%06x", argb & 0xFFFFFF));
            if (argb >>> 24 != 0xFF) this.out.append(':').append(String.format("%02x", argb >>> 24));
            this.shadow = shadow;
        }
    }

    // Text as it reads, with placeholders: every sign that would start an escape, a code, a
    // segment or a placeholder is escaped.
    private void text(String text) {
        final Matcher matcher = this.placeholders.matcher(text);
        int position = 0;
        while (matcher.find()) {
            final String key = matcher.group(1);
            if (key == null || key.isEmpty() || key.indexOf('{') >= 0 || key.indexOf('}') >= 0) continue;
            this.escape(text, position, matcher.start());
            this.out.append('{').append(key).append('}');
            position = matcher.end();
        }
        this.escape(text, position, text.length());
    }

    private void escape(String text, int start, int end) {
        for (int index = start; index < end; index++) {
            final char character = text.charAt(index);
            switch (character) {
                case '\\', '[', ']', '{' -> this.out.append('\\').append(character);
                case '\n' -> this.out.append("\\n");
                case '&' -> {
                    final char next = index + 1 < end ? text.charAt(index + 1) : ' ';
                    if (Character.isLetterOrDigit(next) || next == '#') this.out.append('\\');
                    this.out.append('&');
                }
                case '#' -> {
                    if (hexFollows(text, index + 1, end)) this.out.append('\\');
                    this.out.append('#');
                }
                case '$' -> {
                    final int digits = index + 1 < end && text.charAt(index + 1) == '#' ? index + 2 : index + 1;
                    if (hexFollows(text, digits, end)) this.out.append('\\');
                    this.out.append('$');
                }
                default -> this.out.append(character);
            }
        }
    }

    // An action value with placeholders: a backslash, a brace that would open a placeholder and
    // a line break are escaped in the rest of it.
    private String values(String value) {
        final Matcher matcher = this.placeholders.matcher(value);
        final StringBuilder result = new StringBuilder(value.length());
        int position = 0;
        while (matcher.find()) {
            final String key = matcher.group(1);
            if (key == null || key.isEmpty() || key.indexOf('{') >= 0 || key.indexOf('}') >= 0) continue;
            escapeValue(value, position, matcher.start(), result);
            result.append('{').append(key).append('}');
            position = matcher.end();
        }
        escapeValue(value, position, value.length(), result);
        return result.toString();
    }

    private static void escapeValue(String value, int start, int end, StringBuilder result) {
        for (int index = start; index < end; index++) {
            final char character = value.charAt(index);
            switch (character) {
                case '\\', '{' -> result.append('\\').append(character);
                case '\n' -> result.append("\\n");
                default -> result.append(character);
            }
        }
    }

    private static boolean hexFollows(String text, int start, int end) {
        if (end - start < 6) return false;
        for (int index = start; index < start + 6; index++) {
            if (!StyleUtils.isHexChar(text.charAt(index))) return false;
        }
        return true;
    }

    private static boolean hasEvents(Style style) {
        return style.clickEvent() != null || style.hoverEvent() != null || style.insertion() != null
                || style.font() != null;
    }

    // Whether codes give both styles the same look.
    private static boolean sameLook(Style first, Style second) {
        return Compiler.same(first.color(), second.color())
                && decorationsOf(first) == decorationsOf(second)
                && Compiler.same(shadowOf(first), shadowOf(second));
    }

    private static boolean sameEvents(Style first, Style second) {
        return Objects.equals(first.clickEvent(), second.clickEvent())
                && Objects.equals(first.hoverEvent(), second.hoverEvent())
                && Objects.equals(first.insertion(), second.insertion())
                && Objects.equals(first.font(), second.font());
    }

    private static int decorationsOf(Style style) {
        int decorations = 0;
        for (final TextDecoration decoration : DECORATIONS) {
            if (style.decoration(decoration) == TextDecoration.State.TRUE) decorations |= 1 << decoration.ordinal();
        }
        return decorations;
    }

    // A transparent shadow is no shadow.
    private static ShadowColor shadowOf(Style style) {
        if (!Platform.SHADOW_COLORS) return null;
        final ShadowColor shadow = style.shadowColor();
        return shadow == null || shadow.value() >>> 24 == 0 ? null : shadow;
    }

    private static int legacyIndex(NamedTextColor color) {
        for (int index = 0; index < LEGACY_CODES.length(); index++) {
            if (StyleUtils.fromLegacyCode(LEGACY_CODES.charAt(index)) == color) return index;
        }
        throw new IllegalStateException("Every named color has a code: " + color);
    }

    // A key without the minecraft namespace, which the actions take as the default.
    static String key(Key key) {
        return key.namespace().equals(Key.MINECRAFT_NAMESPACE) ? key.value() : key.asString();
    }

    private static TextFormatException unsupported(String what) {
        return new TextFormatException(what + " has no format string to show it", null);
    }

    /**
     * A piece of text or of other content and the style it ends up with.
     *
     * @param kind  {@link #TEXT}, {@link #LANG}, {@link #HEAD}, {@link #FLAT_HEAD} or {@link #SPRITE}
     * @param text  the text, the fallback of a translation, or null
     * @param value the value of the content action, or null for text
     * @param atlas the atlas of a sprite outside the default one, or null
     * @param style the style
     */
    private record Piece(byte kind, String text, String value, String atlas, Style style) {

        static final byte TEXT = 0;
        static final byte LANG = 1;
        static final byte HEAD = 2;
        static final byte FLAT_HEAD = 3;
        static final byte SPRITE = 4;

        Piece(byte kind, String text, String value, Style style) {
            this(kind, text, value, null, style);
        }
    }

    /**
     * Reads heads and sprites. It is a class of its own because it uses Adventure's object
     * types, absent before 4.25: only components with objects load it.
     */
    private static final class ObjectPieces {

        private static boolean isObject(Component component) {
            return component instanceof ObjectComponent;
        }

        private static Piece of(Component component, Style style) {
            final Object contents = ((ObjectComponent) component).contents();
            if (contents instanceof SpriteObjectContents sprite) {
                final String atlas = sprite.atlas().equals(SpriteObjectContents.DEFAULT_ATLAS) ? null : key(sprite.atlas());
                return new Piece(Piece.SPRITE, null, key(sprite.sprite()), atlas, style);
            }
            if (contents instanceof PlayerHeadObjectContents head) {
                final String value = Heads.valueOf(head);
                if (value == null) throw unsupported("A head without a name, a UUID or a skin");
                return new Piece(head.hat() ? Piece.HEAD : Piece.FLAT_HEAD, null, value, style);
            }
            throw unsupported("The " + contents.getClass().getSimpleName() + " object");
        }
    }

    /**
     * Reads the arguments of translations. Adventure 4.15 replaced the older method, which is
     * called by reflection, since this library is built against the newer one.
     */
    private static final class Translations {

        private static final boolean ARGUMENTS = Platform.declares(TranslatableComponent.class, "arguments");
        private static final MethodHandle ARGS = ARGUMENTS ? null
                : method(TranslatableComponent.class, "args", MethodType.methodType(List.class));

        private static boolean hasArguments(TranslatableComponent translatable) {
            if (ARGUMENTS) return !translatable.arguments().isEmpty();
            try {
                return !((List<?>) ARGS.invoke(translatable)).isEmpty();
            } catch (Throwable failure) {
                throw new IllegalStateException("Cannot read the arguments of " + translatable.key(), failure);
            }
        }
    }

    private static MethodHandle method(Class<?> type, String name, MethodType signature) {
        try {
            return MethodHandles.publicLookup().findVirtual(type, name, signature);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException("This Adventure has neither known method for " + name, missing);
        }
    }

    /**
     * Reads clicks. Adventure 4.22 gave them payloads in place of a text value; the older
     * method is called by reflection, since this library is built against the newer one.
     */
    private static final class Clicks {

        private static final boolean PAYLOADS = Platform.declares(ClickEvent.class, "payload");
        private static final MethodHandle VALUE = PAYLOADS ? null
                : method(ClickEvent.class, "value", MethodType.methodType(String.class));

        private static String name(ClickEvent<?> click) {
            return ClickEvent.Action.NAMES.key(click.action());
        }

        private static String text(ClickEvent<?> click) {
            if (PAYLOADS) return ((ClickEvent.Payload.Text) click.payload()).value();
            return oldValue(click);
        }

        private static int page(ClickEvent<?> click) {
            if (PAYLOADS) return ((ClickEvent.Payload.Int) click.payload()).integer();
            return Integer.parseInt(oldValue(click));
        }

        private static String oldValue(ClickEvent<?> click) {
            try {
                return (String) VALUE.invoke(click);
            } catch (Throwable failure) {
                throw new IllegalStateException("Cannot read the value of " + click, failure);
            }
        }
    }
}
