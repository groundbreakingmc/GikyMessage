package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.*;

import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Compiles templates into tokens and a shared table of placeholder indices.
final class Compiler {

    private static final int INITIAL_PLACEHOLDER_CAPACITY = 16;
    private static final int PLACEHOLDER_HASH_THRESHOLD = 32;
    private static final int MAX_RETAINED_SCRATCH_CAPACITY = 8 * 1024;
    private static final int INITIAL_STACK_CAPACITY = 8;

    // Per-thread buffer for quoted action values.
    private static final ThreadLocal<StringBuilder> SCRATCH_BUFFER =
            ThreadLocal.withInitial(() -> new StringBuilder(64));

    private static final byte ACTION_UNKNOWN = 0;
    private static final byte ACTION_RUN = 1;
    private static final byte ACTION_SUGGEST = 2;
    private static final byte ACTION_URL = 3;
    private static final byte ACTION_COPY = 4;
    private static final byte ACTION_INSERT = 5;
    private static final byte ACTION_SHOW = 6;
    private static final byte ACTION_HEAD = 7;
    private static final byte ACTION_SPRITE = 8;
    private static final byte ACTION_PAGE = 9;
    private static final byte ACTION_STYLE = 10;
    private static final byte ACTION_FONT = 11;
    private static final byte ACTION_LANG = 12;
    private static final byte ACTION_PHASE = 13;
    private static final byte ACTION_IF = 14;
    private static final byte ACTION_UNLESS = 15;
    private static final byte ACTION_TRANSFORM = 16;
    private static final byte ACTION_FORCE_STYLE = 17;
    private static final byte ACTION_ATLAS = 18;
    private static final byte ACTION_FLAT_HEAD = 19;
    private static final byte ACTION_ELSE_IF = 20;
    private static final byte ACTION_ELSE = 21;

    /** The actions done on a click, a bit per action code. */
    private static final int CLICK_ACTIONS =
            1 << ACTION_RUN | 1 << ACTION_SUGGEST | 1 << ACTION_URL | 1 << ACTION_COPY | 1 << ACTION_PAGE;
    /** The actions that show something in place of the text, a bit per action code. */
    private static final int CONTENT_ACTIONS =
            1 << ACTION_HEAD | 1 << ACTION_FLAT_HEAD | 1 << ACTION_SPRITE | 1 << ACTION_LANG;
    /** The actions that make a segment a link of a chain, a bit per action code. */
    private static final int CHAIN_ACTIONS = 1 << ACTION_IF | 1 << ACTION_ELSE_IF | 1 << ACTION_ELSE;
    /**
     * The actions that may go without a value, a bit per action code: they take the text of
     * their segment, if and else-if take its placeholders, and else takes nothing.
     */
    private static final int TEXT_ACTIONS = 1 << ACTION_RUN | 1 << ACTION_SUGGEST | 1 << ACTION_URL
            | 1 << ACTION_COPY | 1 << ACTION_INSERT | 1 << ACTION_HEAD | 1 << ACTION_FLAT_HEAD | 1 << ACTION_IF
            | 1 << ACTION_ELSE_IF | 1 << ACTION_ELSE;

    /** The color of a look, among the properties that actions take from codes. */
    private static final int LOOK_COLOR = 1 << 5;
    /** The shadow of a look; the decorations have a bit each, at their ordinals. */
    private static final int LOOK_SHADOW = 1 << 6;
    private static final int LOOK_ALL = (1 << 7) - 1;

    /** The signs an action list reads, which a backslash makes part of a value. */
    private static final String LIST_ESCAPES = ",()\"'";
    /**
     * The signs a backslash stands for in an action value: those of text, of the list and of
     * conditions.
     */
    private static final String VALUE_ESCAPES = "[]{}\\|&#$=!<>" + LIST_ESCAPES;

    /** Children of a branch, whose content is one compiled token. */
    private static final Token[] NO_CHILDREN = {};

    private Compiler() {
    }

    static <C> Text<C> compile(String raw, boolean cacheable, ResolverFactory<C> factory) {
        try {
            return compileText(raw, cacheable, factory);
        } catch (TextFormatException mistake) {
            throw mistake.in(raw);
        }
    }

    // Compiles a template, or the text of a hover inside one, whose mistakes the template reports.
    private static <C> Text<C> compileText(String raw, boolean cacheable, ResolverFactory<C> factory) {
        if (raw == null || raw.isEmpty()) {
            // Empty text has no handlers and never reads a context.
            @SuppressWarnings("unchecked") final Text<C> empty = (Text<C>) Text.EMPTY;
            return empty;
        }
        if (isPlainText(raw)) {
            return new TextImpl<>(new Token.Plain(raw, Style.empty()), Token.NO_PARTS, cacheable, factory);
        }

        final PlaceholderTable placeholders = new PlaceholderTable();
        final Token root = compileToken(raw, placeholders);
        return new TextImpl<>(root, placeholders.toArray(), cacheable, factory);
    }

    private static boolean isPlainText(String raw) {
        for (int index = 0; index < raw.length(); index++) {
            switch (raw.charAt(index)) {
                case '&', '#', '$', '[', '{', '\\' -> {
                    return false;
                }
            }
        }
        return true;
    }

    private static Token compileToken(String raw, PlaceholderTable placeholders) {
        return compileToken(raw, placeholders, (short) 0, null, null, (short) 0, null, null, true);
    }

    // Codes put their look on the pieces of text they style. A reset only stops giving it and
    // writes nothing, so the look of the components around a piece, such as the look of a
    // segment's actions, reaches the text after it. A reset cancels only the inherited look:
    // what the components around already give from codes. A branch of a segment starts with
    // the codes and the inherited look of the segment's text. blankSpaces tells that nothing
    // around the text draws on spaces, so gradients in it may give spaces any color.
    private static Token compileToken(String raw, PlaceholderTable placeholders,
                                      short decorations, TextColor color, ShadowColor shadow,
                                      short inheritedDecorations, TextColor inheritedColor,
                                      ShadowColor inheritedShadow, boolean blankSpaces) {
        if (raw.isEmpty()) return new Token.Plain("", Style.empty());

        final char[] src = raw.toCharArray();
        final int len = src.length;
        // Only brackets of segments open and close groups; any other bracket is text.
        final boolean[] segments = raw.indexOf('[') >= 0 ? segmentBrackets(src, 0, len) : null;

        short curDeco = decorations;
        TextColor curColor = color;
        ShadowColor curShadow = shadow;

        Frame[] stack = null;
        int depth = 0;

        short inhDeco = inheritedDecorations;
        TextColor inhColor = inheritedColor;
        ShadowColor inhShadow = inheritedShadow;

        final StringBuilder textBuf = new StringBuilder();
        Token[] rootTokens = new Token[8];
        int rootTokenCnt = 0;

        // Hoisting the first style to the root is unsafe if a later root-level &r must cancel it.
        boolean canHoistRootStyle = true;

        String[] dynStatic = null;
        int[] dynPh = null;
        int dynPhCnt = 0;
        boolean hasDyn = false;

        int pos = 0;
        boolean noMorePlaceholders = false;

        while (pos < len) {
            final char c = src[pos];

            // Escape sequences
            if (c == '\\' && pos + 1 < len) {
                switch (src[pos + 1]) {
                    case 'n' -> {
                        textBuf.append('\n');
                        pos += 2;
                        continue;
                    }
                    case '[' -> {
                        textBuf.append('[');
                        pos += 2;
                        continue;
                    }
                    case ']' -> {
                        textBuf.append(']');
                        pos += 2;
                        continue;
                    }
                    case '{' -> {
                        textBuf.append('{');
                        pos += 2;
                        continue;
                    }
                    case '}' -> {
                        textBuf.append('}');
                        pos += 2;
                        continue;
                    }
                    case '\\' -> {
                        textBuf.append('\\');
                        pos += 2;
                        continue;
                    }
                    case '|' -> {
                        textBuf.append('|');
                        pos += 2;
                        continue;
                    }
                    // The signs that start a code, and the parentheses of an action list.
                    case '&', '#', '$', '(', ')' -> {
                        textBuf.append(src[pos + 1]);
                        pos += 2;
                        continue;
                    }
                }
                textBuf.append(c);
                pos++;
                continue;
            }

            // Color / decoration codes: &, and a hex color alone: #rrggbb
            final boolean bareHex = c == '#';
            if (bareHex || c == '&' && pos + 1 < len) {
                // A color alone is read as & followed by it.
                final char next = bareHex ? '#' : src[pos + 1];
                final int digits = bareHex ? pos + 1 : pos + 2;
                final char code = Character.toLowerCase(next);
                final TextColor legacyColor = StyleUtils.fromLegacyCode(next);
                final int hexColor = next == '#' ? StyleUtils.parseHex(src, digits) : -1;

                // Flush only for valid codes, preserving the accumulated text's previous style.
                final boolean willChangeColor = legacyColor != null || hexColor != -1;
                final boolean willChangeDeco = code == 'l' || code == 'o' || code == 'n'
                        || code == 'm' || code == 'k' || code == 'r';

                // A code that leaves the look as it is does not split the text.
                final TextColor nextColor = hexColor != -1 ? StyleUtils.textColorOf(hexColor) : legacyColor;
                if ((willChangeColor || willChangeDeco)
                        && keepsLook(code, nextColor, curDeco, curColor, curShadow, inhDeco, inhColor, inhShadow)) {
                    pos = hexColor != -1 ? digits + 6 : pos + 2;
                    continue;
                }

                if (willChangeColor || willChangeDeco) {
                    final Token styleFlush = flushText(textBuf, dynStatic, dynPh, dynPhCnt, hasDyn,
                            curDeco, curColor, curShadow, inhDeco, inhColor, inhShadow);
                    if (styleFlush != null) {
                        if (depth == 0) {
                            if (rootTokenCnt == 0 && styleFlush instanceof Token.Plain) {
                                if (curDeco != 0 || curColor != null || curShadow != null) {
                                    canHoistRootStyle = !hasResetAhead(src, segments, pos, curDeco != 0 || curShadow != null);
                                }
                                if (canHoistRootStyle) {
                                    inhDeco = curDeco;
                                    inhColor = curColor;
                                    inhShadow = curShadow;
                                }
                            }
                            rootTokens = pushToken(rootTokens, rootTokenCnt++, styleFlush);
                        } else {
                            stack[depth - 1].add(styleFlush);
                        }
                    }
                    textBuf.setLength(0);
                    dynPhCnt = 0;
                    hasDyn = false;
                }

                // A color starts plain text in that color, as classic codes do: styles and the
                // shadow end with it.
                if (nextColor != null) {
                    curColor = nextColor;
                    curDeco = StyleUtils.resetDecorations(inhDeco);
                    curShadow = inhShadow == null ? null : ShadowColor.none();
                    pos = hexColor != -1 ? digits + 6 : pos + 2;
                    continue;
                }

                switch (code) {
                    case 'l' -> {
                        curDeco = StyleUtils.withDecoration(curDeco, TextDecoration.BOLD, StyleUtils.BIT_TRUE);
                        pos += 2;
                        continue;
                    }
                    case 'o' -> {
                        curDeco = StyleUtils.withDecoration(curDeco, TextDecoration.ITALIC, StyleUtils.BIT_TRUE);
                        pos += 2;
                        continue;
                    }
                    case 'n' -> {
                        curDeco = StyleUtils.withDecoration(curDeco, TextDecoration.UNDERLINED, StyleUtils.BIT_TRUE);
                        pos += 2;
                        continue;
                    }
                    case 'm' -> {
                        curDeco = StyleUtils.withDecoration(curDeco, TextDecoration.STRIKETHROUGH, StyleUtils.BIT_TRUE);
                        pos += 2;
                        continue;
                    }
                    case 'k' -> {
                        curDeco = StyleUtils.withDecoration(curDeco, TextDecoration.OBFUSCATED, StyleUtils.BIT_TRUE);
                        pos += 2;
                        continue;
                    }
                    case 'r' -> {
                        curDeco = StyleUtils.resetDecorations(inhDeco);
                        curColor = inhColor == null ? null : NamedTextColor.WHITE;
                        curShadow = inhShadow == null ? null : ShadowColor.none();
                        pos += 2;
                        continue;
                    }
                }

                textBuf.append(c);
                pos++;
                continue;
            }

            // Shadow color: $ or $# and six digits
            if (c == '$' && pos + 1 < len) {
                final int digits = src[pos + 1] == '#' ? pos + 2 : pos + 1;
                final int shadowColor = StyleUtils.parseHex(src, digits);
                if (shadowColor != -1) {
                    if (!Platform.SHADOW_COLORS) throw unsupported("Shadow colors", "4.18", pos);
                    // Opaque unless an alpha follows the color: $#ff5555:80.
                    final int alpha = StyleUtils.parseAlpha(src, digits + 6);
                    final ShadowColor nextShadow = StyleUtils.shadowColorOf((alpha == -1 ? 0xFF : alpha) << 24 | shadowColor);
                    if (same(nextShadow, curShadow)) {
                        pos = digits + (alpha == -1 ? 6 : 9);
                        continue;
                    }
                    // Flush accumulated text before the shadow style changes.
                    final Token shadowFlush = flushText(textBuf, dynStatic, dynPh, dynPhCnt, hasDyn,
                            curDeco, curColor, curShadow, inhDeco, inhColor, inhShadow);
                    if (shadowFlush != null) {
                        if (depth == 0) {
                            if (rootTokenCnt == 0 && shadowFlush instanceof Token.Plain) {
                                if (curDeco != 0 || curColor != null || curShadow != null) {
                                    canHoistRootStyle = !hasResetAhead(src, segments, pos, curDeco != 0 || curShadow != null);
                                }
                                if (canHoistRootStyle) {
                                    inhDeco = curDeco;
                                    inhColor = curColor;
                                    inhShadow = curShadow;
                                }
                            }
                            rootTokens = pushToken(rootTokens, rootTokenCnt++, shadowFlush);
                        } else {
                            stack[depth - 1].add(shadowFlush);
                        }
                    }
                    textBuf.setLength(0);
                    dynPhCnt = 0;
                    hasDyn = false;
                    curShadow = nextShadow;
                    pos = digits + (alpha == -1 ? 6 : 9);
                    continue;
                }

                textBuf.append(c);
                pos++;
                continue;
            }

            // Placeholder: {key}
            if (c == '{' && !noMorePlaceholders) {
                int braceEnd = pos + 1;
                while (braceEnd < len && src[braceEnd] != '}') braceEnd++;

                if (braceEnd < len) {
                    final int keyOff = pos + 1;
                    final int keyLen = braceEnd - keyOff;
                    final int phIdx = placeholders.intern(src, keyOff, keyLen);
                    if (dynPh == null) {
                        dynPh = new int[INITIAL_PLACEHOLDER_CAPACITY];
                        dynStatic = new String[INITIAL_PLACEHOLDER_CAPACITY + 1];
                    } else if (dynPhCnt == dynPh.length) {
                        dynPh = Arrays.copyOf(dynPh, dynPh.length << 1);
                        dynStatic = Arrays.copyOf(dynStatic, dynStatic.length << 1);
                    }

                    dynStatic[dynPhCnt] = textBuf.isEmpty() ? null : textBuf.toString();
                    textBuf.setLength(0);
                    dynPh[dynPhCnt] = phIdx;
                    dynPhCnt++;
                    hasDyn = true;

                    pos = braceEnd + 1;
                    continue;
                }

                noMorePlaceholders = true;
                textBuf.append(c);
                pos++;
                continue;
            }

            // Open a segment: [
            if (c == '[' && segments[pos]) {
                final Token accumulated = flushText(
                        textBuf, dynStatic, dynPh, dynPhCnt, hasDyn,
                        curDeco, curColor, curShadow,
                        inhDeco, inhColor, inhShadow);
                if (accumulated != null) {
                    if (depth == 0) {
                        if (rootTokenCnt == 0 && accumulated instanceof Token.Plain) {
                            if (curDeco != 0 || curColor != null || curShadow != null) {
                                canHoistRootStyle = !hasResetAhead(src, segments, pos, curDeco != 0 || curShadow != null);
                            }
                            if (canHoistRootStyle) {
                                inhDeco = curDeco;
                                inhColor = curColor;
                                inhShadow = curShadow;
                            }
                        }
                        rootTokens = pushToken(rootTokens, rootTokenCnt++, accumulated);
                    } else {
                        stack[depth - 1].add(accumulated);
                    }
                }
                textBuf.setLength(0);
                dynPhCnt = 0;
                hasDyn = false;

                if (stack == null) {
                    stack = new Frame[INITIAL_STACK_CAPACITY];
                } else if (depth == stack.length) {
                    stack = Arrays.copyOf(stack, stack.length << 1);
                }
                Frame frame = stack[depth];
                if (frame == null) {
                    frame = new Frame();
                    stack[depth] = frame;
                }
                // The actions follow the text, but what they take from the codes decides how
                // the text is compiled.
                final int close = segmentEnd(segments, src, pos);
                final List<ActionValue> looks = actionValues(src, close + 2, findClosingParen(src, close + 1),
                        1 << ACTION_STYLE | 1 << ACTION_FORCE_STYLE | 1 << ACTION_FONT);
                final TakenLook taken = takenLook(looks);
                final boolean blankAround = depth == 0 ? blankSpaces : stack[depth - 1].blankSpaces;
                frame.reset(curDeco, curColor, curShadow, inhDeco, inhColor, inhShadow, pos + 1, taken,
                        blankAround && !drawsOnSpaces(looks));
                final SegmentStart start = SegmentStart.of(curDeco, curColor, curShadow,
                        inhDeco, inhColor, inhShadow, taken);
                curDeco = start.decorations;
                curColor = start.color;
                curShadow = start.shadow;
                inhDeco = start.inheritedDecorations;
                inhColor = start.inheritedColor;
                inhShadow = start.inheritedShadow;
                depth++;
                pos++;
                continue;
            }

            // Close a segment: ], always followed by its actions
            if (c == ']' && segments != null && segments[pos]) {
                final int contentEnd = pos;
                final int parenEnd = findClosingParen(src, pos + 1);
                // Without actions, as in [&lText](), the segment only keeps its look inside.
                final boolean noActions = isBlank(src, pos + 2, parenEnd);
                final int actStart = pos + 2;
                final int actEnd = parenEnd;
                pos = parenEnd + 1;

                final Token innerText = flushText(
                        textBuf, dynStatic, dynPh, dynPhCnt, hasDyn,
                        curDeco, curColor, curShadow,
                        inhDeco, inhColor, inhShadow);
                textBuf.setLength(0);
                dynPhCnt = 0;
                hasDyn = false;

                final Frame frame = stack[--depth];
                frame.childCount = joinChains(frame.children, frame.childCount);
                curDeco = frame.outerDecorations;
                curColor = frame.outerColor;
                curShadow = frame.outerShadow;
                inhDeco = frame.inheritedDecorations;
                inhColor = frame.inheritedColor;
                inhShadow = frame.inheritedShadow;

                // A group that opens the template must not become the root: everything after it
                // would be its child and inherit its events and inner style.
                if (depth == 0 && rootTokenCnt == 0) canHoistRootStyle = false;

                if (noActions) {
                    // Such a segment only ends the codes inside it, and its pieces carry them,
                    // so they join the text around it.
                    for (int index = 0; index < frame.childCount; index++) {
                        if (depth == 0) rootTokens = pushToken(rootTokens, rootTokenCnt++, frame.children[index]);
                        else stack[depth - 1].add(frame.children[index]);
                    }
                    if (innerText != null) {
                        if (depth == 0) rootTokens = pushToken(rootTokens, rootTokenCnt++, innerText);
                        else stack[depth - 1].add(innerText);
                    }
                    continue;
                }

                final Token bracketToken = buildBracketToken(
                        innerText,
                        frame.outerDecorations,
                        frame.outerColor,
                        frame.outerShadow,
                        frame.children, frame.childCount,
                        src, actStart, actEnd, placeholders,
                        inhDeco, inhColor, inhShadow, frame.taken,
                        frame.contentStart, contentEnd, frame.pipe,
                        depth == 0 ? blankSpaces : stack[depth - 1].blankSpaces);

                if (depth == 0) {
                    rootTokens = pushToken(rootTokens, rootTokenCnt++, bracketToken);
                } else {
                    stack[depth - 1].add(bracketToken);
                }
                continue;
            }

            // A | inside a group may separate branches; whether it does is known once the
            // group's actions are read, so it is only noted here and kept as text.
            if (c == '|' && depth > 0 && stack[depth - 1].pipe == -1) stack[depth - 1].pipe = pos;

            textBuf.append(c);
            pos++;
        }

        // Every segment is closed by now: its brackets are marked only in pairs.
        final Token pending = flushText(textBuf, dynStatic, dynPh, dynPhCnt, hasDyn,
                curDeco, curColor, curShadow,
                inhDeco, inhColor, inhShadow);

        if (pending != null) rootTokens = pushToken(rootTokens, rootTokenCnt++, pending);
        rootTokenCnt = joinChains(rootTokens, rootTokenCnt);

        final Token root = rootTokenCnt == 1
                ? rootTokens[0]
                : buildRootToken(rootTokens, rootTokenCnt, canHoistRootStyle);

        return root;
    }

    // Whether a valid code gives the text the look it already has: a color code, when nextColor
    // is not null, &r, or a decoration. It reads the look the code would start from now.
    private static boolean keepsLook(char code, TextColor nextColor, short deco, TextColor color, ShadowColor shadow,
                                     short inhDeco, TextColor inhColor, ShadowColor inhShadow) {
        if (nextColor == null && code != 'r') {
            return StyleUtils.withDecoration(deco, StyleUtils.decorationOf(code), StyleUtils.BIT_TRUE) == deco;
        }
        // A color and &r both end decorations and the shadow.
        final TextColor resetColor = nextColor != null ? nextColor : inhColor == null ? null : NamedTextColor.WHITE;
        return StyleUtils.resetDecorations(inhDeco) == deco
                && same(inhShadow == null ? null : ShadowColor.none(), shadow)
                && same(resetColor, color);
    }

    // The same color or shadow. Instances of different classes, such as a named color and a hex
    // one on an Adventure that keeps them apart, stay different.
    static boolean same(Object first, Object second) {
        return first == second || first != null && second != null && first.getClass() == second.getClass()
                && first.equals(second);
    }

    private static Token flushText(
            StringBuilder textBuf,
            String[] dynStatic, int[] dynPh, int dynPhCnt, boolean hasDyn,
            short deco, TextColor color, ShadowColor shadow,
            short inhDeco, TextColor inhColor, ShadowColor inhShadow
    ) {
        if (textBuf.isEmpty() && dynPhCnt == 0) return null;

        final short deltaDeco = StyleUtils.decorationDelta(deco, inhDeco);
        final TextColor deltaColor = color != inhColor ? color : null;
        final ShadowColor deltaShadow = shadow != inhShadow ? shadow : null;

        final Style style = StyleUtils.create(deltaColor, deltaShadow, deltaDeco);

        if (!hasDyn) {
            final String s = textBuf.isEmpty() ? "" : textBuf.toString();
            return new Token.Plain(s, style);
        } else {
            final String tail = textBuf.isEmpty() ? null : textBuf.toString();

            int trimLen;
            if (tail != null) {
                trimLen = dynPhCnt + 1;
            } else {
                trimLen = dynPhCnt;
                while (trimLen > 0 && dynStatic[trimLen - 1] == null) trimLen--;
            }

            final String[] staticParts;
            if (trimLen == 0) {
                staticParts = Token.NO_PARTS;
            } else {
                staticParts = Arrays.copyOf(dynStatic, trimLen);
                if (tail != null) staticParts[dynPhCnt] = tail;
            }

            final int[] phIndices = Arrays.copyOf(dynPh, dynPhCnt);
            return new Token.PlainDyn(staticParts, phIndices, style);
        }
    }

    private static Token buildBracketToken(
            Token innerText,
            short decorations,
            TextColor color,
            ShadowColor shadow,
            Token[] children,
            int childCount,
            char[] source,
            int actionStart,
            int actionEnd,
            PlaceholderTable placeholders,
            short inheritedDecorations,
            TextColor inheritedColor,
            ShadowColor inheritedShadow,
            TakenLook taken,
            int contentStart,
            int contentEnd,
            int pipe,
            boolean blankSpaces
    ) {
        final StringBuilder scratch = SCRATCH_BUFFER.get();
        try {
            return buildBracketToken0(
                    innerText, decorations, color, shadow, children, childCount,
                    source, actionStart, actionEnd, placeholders,
                    inheritedDecorations, inheritedColor, inheritedShadow, taken,
                    contentStart, contentEnd, pipe, false, blankSpaces, scratch
            );
        } finally {
            releaseScratch(scratch);
        }
    }

    private static Token buildBracketToken0(
            Token innerText,
            short decorations,
            TextColor color,
            ShadowColor shadow,
            Token[] children,
            int childCount,
            char[] source,
            int actionStart,
            int actionEnd,
            PlaceholderTable placeholders,
            short inheritedDecorations,
            TextColor inheritedColor,
            ShadowColor inheritedShadow,
            // What the segment's style action takes from the codes before it.
            TakenLook taken,
            // Where the content of the segment is in the source, and where its first | of its own
            // is, or -1; such content is split into branches when the segment has conditions.
            int contentStart,
            int contentEnd,
            int pipe,
            // Whether this builds one branch of a choice, which decides about it instead.
            boolean branch,
            // Whether nothing around the segment draws on spaces.
            boolean blankSpaces,
            StringBuilder scratch
    ) {
        byte selectedClickType = -1;
        String selectedClickValue = null;
        boolean selectedClickDynamic = false;

        int pageValue = -1;

        byte selectedContentType = ACTION_UNKNOWN;
        String selectedContentValue = null;
        boolean selectedContentDynamic = false;

        String styleValue = null;
        boolean styleDynamic = false;

        String forceStyleValue = null;
        boolean forceStyleDynamic = false;

        String showText = null;
        boolean showDynamic = false;

        String insertionValue = null;
        boolean insertionDynamic = false;

        String fontValue = null;

        String atlasValue = null;

        String phaseValue = null;
        String transformValue = null;

        // The value of if or else-if; without one they check the placeholders of the segment.
        String ifValue = null;
        boolean ifDynamic = false;
        boolean ifPlaceholders = false;

        String unlessValue = null;
        boolean unlessDynamic = false;

        // Every action given so far, a bit per action code. Each is given once.
        int given = 0;
        // Where each given action is in the source, at the index of its action code: its name,
        // and its value, or its name again for an action without one.
        final int[] keyAt = new int[ACTION_NAMES.length];
        final int[] valueAt = new int[ACTION_NAMES.length];
        // The raw value of show, for the places of mistakes in its text.
        String showValue = null;
        byte clickAction = ACTION_UNKNOWN;

        int position = actionStart;

        while (position < actionEnd) {
            while (position < actionEnd && (source[position] == ' ' || source[position] == ',')) {
                position++;
            }

            if (position >= actionEnd) {
                break;
            }

            int keyOffset = position;

            while (position < actionEnd && source[position] != ':' && source[position] != ',') {
                position++;
            }

            int keyEnd = position;

            while (keyEnd > keyOffset && source[keyEnd - 1] == ' ') {
                keyEnd--;
            }

            final byte action = actionType(source, keyOffset, keyEnd - keyOffset);
            if (action == ACTION_UNKNOWN) {
                throw new TextFormatException("Unknown action: " + new String(source, keyOffset, keyEnd - keyOffset),
                        keyOffset);
            }
            final String name = ACTION_NAMES[action];

            final boolean valueless = position >= actionEnd || source[position] == ',';
            if (valueless && (TEXT_ACTIONS & 1 << action) == 0) {
                throw new TextFormatException("The " + name + " action needs a value, as in " + name + ":…", keyOffset);
            }

            if (action == ACTION_ELSE && !valueless) {
                throw new TextFormatException("The else action takes no value; write else-if:… for a condition",
                        keyOffset);
            }

            final boolean condition = action == ACTION_IF || action == ACTION_UNLESS || action == ACTION_ELSE_IF;
            if ((given & 1 << action) != 0) {
                throw new TextFormatException("The " + name + " action is given twice"
                        + (condition ? "; join the conditions with && or ||" : ""), keyOffset);
            }
            // A segment does one thing on a click, shows one kind of content and is one link of
            // a chain.
            requireOne(given, action, CLICK_ACTIONS, "has one click action", keyOffset);
            requireOne(given, action, CONTENT_ACTIONS, "shows one of head, flat-head, sprite and lang", keyOffset);
            requireOne(given, action, CHAIN_ACTIONS, "is one link of a chain", keyOffset);
            if (action == ACTION_ELSE && (given & 1 << ACTION_UNLESS) != 0
                    || action == ACTION_UNLESS && (given & 1 << ACTION_ELSE) != 0) {
                throw new TextFormatException("The else action takes no condition; write else-if:… with it",
                        keyOffset);
            }
            given |= 1 << action;
            keyAt[action] = keyOffset;
            valueAt[action] = keyOffset;

            // if alone shows the segment while every placeholder in it has text; with branches,
            // the placeholders of the first one.
            if (valueless && (action == ACTION_IF || action == ACTION_ELSE_IF)) {
                ifPlaceholders = true;
                continue;
            }
            if (action == ACTION_ELSE) continue;

            final String value;
            final boolean dynamic;

            if (valueless) {
                // Any other action alone takes the text of the segment as a player reads it.
                value = plainText(source, contentStart, contentEnd);
                dynamic = hasPlaceholder(value);
                if (value.isEmpty()) {
                    throw new TextFormatException("The " + name + " action takes the text of its segment, "
                            + "and this one has none", keyOffset);
                }
            } else {
                position++;

                while (position < actionEnd && source[position] == ' ') {
                    position++;
                }
                // A quoted value starts after its quote.
                valueAt[action] = position < actionEnd && (source[position] == '"' || source[position] == '\'')
                        ? position + 1 : position;

                final boolean detectDynamic = switch (action) {
                    case ACTION_RUN,
                            ACTION_SUGGEST,
                            ACTION_URL,
                            ACTION_COPY,
                            ACTION_INSERT,
                            ACTION_SHOW,
                            ACTION_HEAD, ACTION_FLAT_HEAD, ACTION_STYLE, ACTION_FORCE_STYLE, ACTION_LANG,
                            ACTION_IF, ACTION_UNLESS, ACTION_ELSE_IF -> true;

                    default -> false;
                };

                final boolean quoted;

                int valueStart = -1;
                int valueEnd = -1;

                if (position < actionEnd && (source[position] == '"' || source[position] == '\'')) {
                    quoted = true;

                    final char quote = source[position];
                    position++;

                    scratch.setLength(0);

                    while (position < actionEnd) {
                        final char character = source[position++];

                        if (character == quote) {
                            break;
                        }

                        // Escapes are kept as written and resolved as without quotes.
                        if (character == '\\' && position < actionEnd) {
                            scratch.append(character).append(source[position++]);
                            continue;
                        }

                        scratch.append(character);
                    }

                    while (position < actionEnd && source[position] == ' ') {
                        position++;
                    }

                    if (position < actionEnd && source[position] != ',') {
                        throw new TextFormatException("Text after the closing quote of the " + name + " action",
                                position);
                    }
                } else {
                    quoted = false;
                    valueStart = position;

                    // A comma inside paired parentheses belongs to the value, and so does an
                    // escaped one.
                    int depth = 0;
                    while (position < actionEnd && (source[position] != ',' || depth > 0)) {
                        final char character = source[position];
                        if (character == '\\') {
                            position = Math.min(position + 2, actionEnd);
                            continue;
                        }
                        if (character == '(') {
                            depth++;
                        } else if (character == ')') {
                            depth--;
                        }

                        position++;
                    }

                    valueEnd = position;

                    // Spaces that end a suggestion are kept, so the player can type on after them.
                    if (action != ACTION_SUGGEST) {
                        while (valueEnd > valueStart && source[valueEnd - 1] == ' ') {
                            valueEnd--;
                        }
                    }
                }

                if (quoted ? scratch.isEmpty() : valueStart == valueEnd) {
                    throw new TextFormatException("The " + name + " action has an empty value", keyOffset);
                }

                if (action == ACTION_PAGE) {
                    final CharSequence page = quoted ? scratch : CharBuffer.wrap(source, valueStart, valueEnd - valueStart);
                    pageValue = parseIntOrMinusOne(page);
                    if (pageValue == -1) {
                        throw new TextFormatException("Invalid page: " + page, valueAt[ACTION_PAGE]);
                    }
                    continue;
                }

                value = quoted ? scratch.toString() : new String(source, valueStart, valueEnd - valueStart);
                dynamic = detectDynamic && hasPlaceholder(value);
            }
            // A value with placeholders resolves its escapes as it is split into parts, and a
            // condition as it is read; show is text of its own, so only the list's escapes go.
            final String resolved = dynamic ? value : unescape(value, 0, value.length());

            switch (action) {
                case ACTION_RUN, ACTION_SUGGEST, ACTION_URL, ACTION_COPY -> {
                    selectedClickType = switch (action) {
                        case ACTION_RUN -> Token.EventContent.RUN;
                        case ACTION_SUGGEST -> Token.EventContent.SUGGEST;
                        case ACTION_URL -> Token.EventContent.URL;
                        default -> Token.EventContent.COPY;
                    };
                    clickAction = action;
                    selectedClickValue = resolved;
                    selectedClickDynamic = dynamic;
                }

                case ACTION_SHOW -> {
                    showValue = value;
                    showText = listUnescape(value);
                    showDynamic = dynamic;
                }

                case ACTION_INSERT -> {
                    insertionValue = resolved;
                    insertionDynamic = dynamic;
                }

                case ACTION_PHASE -> phaseValue = resolved;

                case ACTION_TRANSFORM -> transformValue = resolved;

                case ACTION_IF, ACTION_ELSE_IF -> {
                    ifValue = value;
                    ifDynamic = dynamic;
                }

                case ACTION_UNLESS -> {
                    unlessValue = value;
                    unlessDynamic = dynamic;
                }

                case ACTION_FONT -> fontValue = resolved;

                case ACTION_ATLAS -> atlasValue = resolved;

                case ACTION_HEAD, ACTION_FLAT_HEAD, ACTION_SPRITE, ACTION_LANG -> {
                    selectedContentType = action;
                    selectedContentValue = resolved;
                    // A sprite key is read as it is.
                    selectedContentDynamic = dynamic && action != ACTION_SPRITE;
                }

                case ACTION_STYLE -> {
                    styleValue = resolved;
                    styleDynamic = dynamic;
                }

                case ACTION_FORCE_STYLE -> {
                    forceStyleValue = resolved;
                    forceStyleDynamic = dynamic;
                }
            }
            // Bound as the action is read, so the keys follow the order the template names them
            // in, whenever each action is built.
            if (dynamic) placeholders.internAll(action == ACTION_SHOW ? showText : value);
        }

        // A | splits the text of a segment with a condition into two branches.
        final boolean conditional = (given & (1 << ACTION_IF | 1 << ACTION_UNLESS | 1 << ACTION_ELSE_IF)) != 0;
        if (pipe != -1 && !branch && (given & 1 << ACTION_ELSE_IF) != 0) {
            throw new TextFormatException("A segment with else-if has no branches of its own; write \\| for a | "
                    + "that is text", pipe);
        }
        if (atlasValue != null && selectedContentType != ACTION_SPRITE) {
            throw new TextFormatException("The atlas action names the atlas of a sprite, and this segment has none",
                    keyAt[ACTION_ATLAS]);
        }

        final Key font = fontValue == null ? null : parseKey("font", fontValue, valueAt[ACTION_FONT]);

        final byte clickType = selectedClickType;
        final String clickValue = selectedClickValue;
        final boolean clickDynamic = selectedClickDynamic;

        final ClickEvent<?> staticClick = clickType != -1 && clickDynamic
                ? null
                : buildStaticClick(clickType, clickValue, pageValue,
                valueAt[clickType != -1 ? clickAction : ACTION_PAGE]);

        final HoverEvent<?> staticHover =
                showText != null && !showDynamic
                        ? HoverEvent.showText(compileHover(showText, showValue, valueAt[ACTION_SHOW]).render())
                        : null;

        // The codes before the segment are on the pieces of its text, as SegmentStart tells.
        // Heads, sprites and translations show no pieces, so they take those codes themselves.
        // What an action takes with a value from placeholders fills what the value leaves unset.
        final boolean replacesText = selectedContentType != ACTION_UNKNOWN;
        final Style ownCodes = replacesText
                ? codesBefore(decorations, color, shadow, inheritedDecorations, inheritedColor, inheritedShadow,
                LOOK_ALL & ~(taken.fixed | taken.dynamic))
                : Style.empty();
        final Style filledCodes = codesBefore(decorations, color, shadow,
                inheritedDecorations, inheritedColor, inheritedShadow, taken.dynamic & ~taken.fixed);

        // Keep metadata on the content root; dynamic actions replace only their own events.
        final Style contentStyle = ownCodes.merge(StyleUtils.create(
                null,
                null,
                (short) 0,
                staticClick,
                staticHover,
                insertionDynamic ? null : insertionValue,
                font
        ));

        Token contentToken;

        final boolean head = selectedContentType == ACTION_HEAD || selectedContentType == ACTION_FLAT_HEAD;
        if ((head || selectedContentType == ACTION_SPRITE) && !Platform.OBJECT_COMPONENTS) {
            throw unsupported("Head and sprite objects", "4.25", keyAt[selectedContentType]);
        }

        // Transforms rewrite the segment's text before a translation or a gradient uses it.
        final Transforms transforms = transformValue == null ? null
                : Transforms.parse(transformValue, valueAt[ACTION_TRANSFORM]);

        if (head) {
            // flat-head leaves out the hat layer of the skin.
            final boolean hat = selectedContentType == ACTION_HEAD;
            if (selectedContentDynamic) {
                final DynamicValue dynamicHead = parseDynamicValue(selectedContentValue, placeholders);
                contentToken = new Token.ObjDyn(
                        dynamicHead.staticParts,
                        dynamicHead.placeholderIndices,
                        hat,
                        contentStyle,
                        transform(wrapContent(innerText, children, childCount, contentStyle), transforms)
                );
            } else {
                try {
                    contentToken = Token.Obj.head(selectedContentValue, hat, contentStyle);
                } catch (IllegalArgumentException rejected) {
                    // Like an invalid sprite key, a fixed value that names no head is a template error.
                    throw new TextFormatException("Invalid head: " + selectedContentValue,
                            valueAt[selectedContentType], rejected);
                }
            }
        } else if (selectedContentType == ACTION_SPRITE) {
            contentToken = Token.Obj.sprite(
                    atlasValue == null ? null : parseKey("atlas", atlasValue, valueAt[ACTION_ATLAS]),
                    parseKey("sprite", selectedContentValue, valueAt[ACTION_SPRITE]),
                    contentStyle
            );
        } else if (selectedContentType == ACTION_LANG) {
            if (!Platform.TRANSLATION_FALLBACKS) throw unsupported("Translations", "4.13", keyAt[ACTION_LANG]);
            final Token text = transform(wrapContent(innerText, children, childCount, contentStyle), transforms);
            if (selectedContentDynamic) {
                final DynamicValue key = parseDynamicValue(selectedContentValue, placeholders);
                contentToken = Token.Translated.create(text, key.staticParts, key.placeholderIndices);
            } else {
                contentToken = Token.Translated.create(text, selectedContentValue, isDynamic(text));
            }
        } else {
            contentToken = transform(wrapContent(
                    innerText,
                    children,
                    childCount,
                    contentStyle
            ), transforms);
        }

        // style fills only what the segment's text leaves unset, force-style overrides
        // everything. phase shifts every gradient of the segment. A gradient sees the looks
        // applied before it; the codes, force-style after style and the segments around it
        // decide whether spaces stay blank.
        final float phase = parsePhase(phaseValue, valueAt[ACTION_PHASE]);
        final boolean blankAround = blankSpaces
                && !StyleUtils.drawsOnSpaces(decorations) && !StyleUtils.drawsOnSpaces(inheritedDecorations);
        contentToken = withLook(contentToken, styleValue, styleDynamic, false, phase, placeholders,
                blankAround && !drawsOnSpaces(forceStyleValue, forceStyleDynamic), valueAt[ACTION_STYLE]);
        if (!filledCodes.isEmpty()) {
            contentToken = Token.LookContent.create(contentToken, new Look(null, filledCodes, null, null), false,
                    isDynamic(contentToken), false);
        }
        contentToken = withLook(contentToken, forceStyleValue, forceStyleDynamic, true, phase, placeholders,
                blankAround, valueAt[ACTION_FORCE_STYLE]);

        final Token segment;
        if (!clickDynamic && !showDynamic && !insertionDynamic) {
            segment = contentToken;
        } else {
            final DynamicValue click = clickDynamic ? parseDynamicValue(clickValue, placeholders) : null;
            final DynamicValue insertion = insertionDynamic ? parseDynamicValue(insertionValue, placeholders) : null;
            segment = new Token.EventContent(
                    contentToken,
                    clickDynamic ? clickType : Token.EventContent.NONE,
                    clickDynamic ? click.staticParts : Token.NO_PARTS,
                    clickDynamic ? click.placeholderIndices : Token.NO_PH,
                    showDynamic ? compileHover(showText, showValue, valueAt[ACTION_SHOW], placeholders) : null,
                    insertionDynamic ? insertion.staticParts : null,
                    insertionDynamic ? insertion.placeholderIndices : null
            );
        }

        // A branch is decided by the choice around it.
        if (branch) return segment;

        // Conditions decide about the finished segment, so they apply last.
        final byte ifAction = (given & 1 << ACTION_ELSE_IF) != 0 ? ACTION_ELSE_IF : ACTION_IF;
        final Token.Condition ifCondition = condition(ifValue, ifDynamic, false, placeholders, valueAt[ifAction]);
        final Token.Condition unless = condition(unlessValue, unlessDynamic, true, placeholders,
                valueAt[ACTION_UNLESS]);
        if (pipe != -1 && conditional) {
            // The text of the branches is under the segment's looks and font.
            final boolean blankContent = blankSpaces && fontValue == null
                    && !drawsOnSpaces(styleValue, styleDynamic) && !drawsOnSpaces(forceStyleValue, forceStyleDynamic);
            return choice(decorations, color, shadow, source, actionStart, actionEnd,
                    placeholders, inheritedDecorations, inheritedColor, inheritedShadow, taken,
                    contentStart, contentEnd, ifPlaceholders ? keyAt[ACTION_IF] : -1, blankSpaces, blankContent,
                    Token.Condition.both(ifCondition, unless), scratch);
        }
        final Token.Condition condition = Token.Condition.both(ifPlaceholders
                ? placeholdersPresent(ACTION_NAMES[ifAction], plainText(source, contentStart, contentEnd),
                placeholders, keyAt[ifAction])
                : ifCondition, unless);
        // A segment of a chain waits for the segments after it, which joinChains joins it with.
        if ((given & 1 << ACTION_ELSE_IF) != 0) {
            return new Link(Link.ELSE_IF, segment, condition, keyAt[ACTION_ELSE_IF]);
        }
        if ((given & 1 << ACTION_ELSE) != 0) return new Link(Link.ELSE, segment, null, keyAt[ACTION_ELSE]);
        return condition == null ? segment : new Link(Link.IF, segment, condition, contentStart - 1);
    }

    /**
     * Builds a segment with two branches, as in {@code [Yes|No](if:…)}: its content is split at
     * the | outside nested segments, each branch is built with the segment's actions, and the
     * first one is shown while the condition holds, the second one otherwise. Both start in the
     * segment's style, as the text of a segment without branches does.
     *
     * @param firstPlaceholders where if without a value is, which also needs every placeholder of
     *                          the first branch to have text, or -1
     * @param blankSpaces       whether nothing around the segment draws on spaces
     * @param blankContent      whether nothing around the text of the branches draws on spaces
     * @param condition         the rest of the condition, or null
     */
    private static Token choice(short decorations, TextColor color, ShadowColor shadow, char[] source,
                                int actionStart, int actionEnd, PlaceholderTable placeholders,
                                short inheritedDecorations, TextColor inheritedColor, ShadowColor inheritedShadow,
                                TakenLook taken, int contentStart, int contentEnd, int firstPlaceholders,
                                boolean blankSpaces, boolean blankContent, Token.Condition condition,
                                StringBuilder scratch) {
        final SegmentStart start = SegmentStart.of(decorations, color, shadow,
                inheritedDecorations, inheritedColor, inheritedShadow, taken);
        // The start and the end of each branch in the source, one after another.
        final int[] bounds = splitBranches(source, contentStart, contentEnd);
        if (bounds.length != 4) {
            // The second | is where the third branch starts.
            throw new TextFormatException("A segment with a condition and | shows one of two branches, as in "
                    + "[Yes|No](if:…), and this one has " + bounds.length / 2 + "; join more with else-if and "
                    + "else, and write \\| for a | that is text", bounds[3]);
        }
        final Token[] built = new Token[2];
        for (int index = 0; index < 2; index++) {
            final int branchStart = bounds[index * 2];
            final int branchEnd = bounds[index * 2 + 1];
            final Token text;
            try {
                text = compileToken(new String(source, branchStart, branchEnd - branchStart), placeholders,
                        start.decorations, start.color, start.shadow,
                        start.inheritedDecorations, start.inheritedColor, start.inheritedShadow,
                        blankContent);
            } catch (TextFormatException mistake) {
                throw mistake.movedBy(branchStart);
            }
            built[index] = buildBracketToken0(text,
                    decorations, color, shadow, NO_CHILDREN, 0, source, actionStart, actionEnd,
                    placeholders, inheritedDecorations, inheritedColor, inheritedShadow, taken,
                    branchStart, branchEnd, -1, true, blankSpaces, scratch);
        }
        final Token.Condition first = firstPlaceholders != -1
                ? Token.Condition.both(placeholdersPresent("if", plainText(source, bounds[0], bounds[1]),
                placeholders, firstPlaceholders), condition)
                : condition;
        return choose(List.of(first), List.of(built[0]), built[1]);
    }

    /**
     * Joins every segment with if or unless and the else-if and else segments right after it
     * into one choice, in place.
     *
     * @return the number of tokens left
     */
    private static int joinChains(Token[] tokens, int count) {
        int written = 0;
        for (int index = 0; index < count; index++) {
            if (!(tokens[index] instanceof Link first)) {
                tokens[written++] = tokens[index];
                continue;
            }
            if (first.kind != Link.IF) {
                throw new TextFormatException("The " + (first.kind == Link.ELSE ? "else" : "else-if")
                        + " action goes right after a segment with if, unless or else-if, with no text between "
                        + "them and no else before it", first.at);
            }
            final List<Token.Condition> conditions = new ArrayList<>(2);
            final List<Token> branches = new ArrayList<>(2);
            conditions.add(first.condition);
            branches.add(first.segment);
            Token fallback = null;
            while (index + 1 < count && tokens[index + 1] instanceof Link next && next.kind != Link.IF) {
                index++;
                if (next.kind == Link.ELSE) {
                    fallback = next.segment;
                    break;
                }
                conditions.add(next.condition);
                branches.add(next.segment);
            }
            tokens[written++] = choose(conditions, branches, fallback);
        }
        return written;
    }

    // The first branch whose condition holds, otherwise the fallback, or nothing without one.
    private static Token choose(List<Token.Condition> conditions, List<Token> branches, Token fallback) {
        if (conditions.size() == 1 && fallback == null) return new Token.Conditional(branches.get(0), conditions.get(0));
        return new Token.Choice(conditions.toArray(new Token.Condition[0]), branches.toArray(new Token[0]), fallback);
    }

    /**
     * A segment of a chain, as compiled: a segment with if or unless that may start one, or an
     * else-if or else segment that continues the one before it. joinChains replaces it with the
     * chain once its level of the template is read, so it is never rendered.
     *
     * @param kind      {@link #IF}, {@link #ELSE_IF} or {@link #ELSE}
     * @param segment   the segment without its condition
     * @param condition the condition, or null for else
     * @param at        where else-if or else is in the source, for a chain without a start
     */
    private record Link(byte kind, Token segment, Token.Condition condition, int at) implements Token {

        static final byte IF = 0;
        static final byte ELSE_IF = 1;
        static final byte ELSE = 2;

        @Override
        public Component render(Object[] placeholders, long[] numbers) {
            throw new IllegalStateException("A chain is joined while compiling");
        }
    }

    // The start and the end of each branch: the content split at every | outside nested
    // segments, their actions and placeholders. Escapes are kept, so each branch is compiled as
    // written.
    private static int[] splitBranches(char[] source, int start, int end) {
        int[] bounds = new int[6];
        int count = 0;
        final boolean[] segments = segmentBrackets(source, start, end);
        int depth = 0;
        int branchStart = start;
        for (int index = start; index < end; index++) {
            final char character = source[index];
            if (character == '\\') {
                index++;
            } else if (character == '{') {
                while (index + 1 < end && source[index + 1] != '}') index++;
            } else if (character == '[' && segments[index - start]) {
                depth++;
            } else if (character == ']' && segments[index - start]) {
                depth--;
                index = findClosingParen(source, index + 1);
            } else if (character == '|' && depth == 0) {
                if (count + 2 > bounds.length) bounds = Arrays.copyOf(bounds, bounds.length << 1);
                bounds[count++] = branchStart;
                bounds[count++] = index;
                branchStart = index + 1;
            }
        }
        if (count + 2 > bounds.length) bounds = Arrays.copyOf(bounds, bounds.length + 2);
        bounds[count++] = branchStart;
        bounds[count++] = end;
        return Arrays.copyOf(bounds, count);
    }

    // Holds while every placeholder in the text has text; the text must have one.
    private static Token.Condition placeholdersPresent(String action, String text, PlaceholderTable placeholders,
                                                       int at) {
        final int[] indices = parseDynamicValue(text, placeholders).placeholderIndices;
        if (indices.length == 0) {
            throw new TextFormatException("The " + action + " action without a value checks the placeholders of its "
                    + "segment, and this one has none: " + text, at);
        }
        Token.Condition result = null;
        for (final int index : indices) {
            result = Token.Condition.both(result, new Token.Presence(new int[]{index}, false));
        }
        return result;
    }

    /**
     * The text of a segment as a player reads it, written as an action value: codes and the
     * brackets and actions of nested segments are left out and escapes are resolved, while
     * placeholders stay as written and a backslash or a brace of the text stays escaped.
     */
    private static String plainText(char[] src, int start, int end) {
        final boolean[] segments = segmentBrackets(src, start, end);
        final StringBuilder text = new StringBuilder(end - start);
        boolean noMorePlaceholders = false;
        for (int index = start; index < end; index++) {
            final char character = src[index];
            if (character == '\\') {
                final char escaped = index + 1 < end ? src[index + 1] : 0;
                switch (escaped) {
                    case 'n' -> text.append('\n');
                    case '[', ']', '}', '|', '&', '#', '$', '(', ')' -> text.append(escaped);
                    case '{', '\\' -> text.append('\\').append(escaped);
                    default -> {
                        // A backslash the text shows.
                        text.append("\\\\");
                        continue;
                    }
                }
                index++;
                continue;
            }
            if (character == '{') {
                if (!noMorePlaceholders) {
                    int close = index + 1;
                    while (close < end && src[close] != '}') close++;
                    if (close < end) {
                        text.append(src, index, close + 1 - index);
                        index = close;
                        continue;
                    }
                    noMorePlaceholders = true;
                }
                text.append("\\{");
                continue;
            }
            if (segments[index - start]) {
                if (character == ']') index = findClosingParen(src, index + 1);
                continue;
            }
            final int code = codeLength(src, index);
            if (code > 0) {
                index += code - 1;
                continue;
            }
            text.append(character);
        }
        return text.toString();
    }

    // The length of the color, decoration or shadow code at index, or 0 for text, read as the
    // compiler reads codes.
    private static int codeLength(char[] src, int index) {
        final char character = src[index];
        if (character == '#') return StyleUtils.parseHex(src, index + 1) != -1 ? 7 : 0;
        if (index + 1 >= src.length) return 0;
        final char next = src[index + 1];
        if (character == '&') {
            if (next == '#') return StyleUtils.parseHex(src, index + 2) != -1 ? 8 : 0;
            if (StyleUtils.fromLegacyCode(next) != null) return 2;
            return switch (Character.toLowerCase(next)) {
                case 'l', 'o', 'n', 'm', 'k', 'r' -> 2;
                default -> 0;
            };
        }
        if (character == '$') {
            final int digits = next == '#' ? index + 2 : index + 1;
            if (StyleUtils.parseHex(src, digits) == -1) return 0;
            return digits - index + (StyleUtils.parseAlpha(src, digits + 6) == -1 ? 6 : 9);
        }
        return 0;
    }

    private static Token transform(Token content, Transforms transforms) {
        return transforms == null ? content
                : Token.TransformContent.create(content, transforms.steps(), transforms.limit(), isDynamic(content));
    }

    /**
     * Compiles the value of if or unless: alternatives joined by {@code ||}, each made of parts
     * joined by {@code &&}, so && binds tighter. Every part is a comparison or a presence check.
     * Null for no value.
     *
     * @param at where the value starts in the source; the value is a copy of it, escapes and all
     */
    private static Token.Condition condition(String value, boolean dynamic, boolean negated,
                                             PlaceholderTable placeholders, int at) {
        if (value == null) return null;
        // unless negates the whole value: !(a || b) is !a && !b, and !(a && b) is !a || !b.
        Token.Condition result = null;
        int alternativeAt = at;
        for (final String alternative : splitLogic(value, '|')) {
            Token.Condition parts = null;
            int partAt = alternativeAt;
            for (final String part : splitLogic(alternative, '&')) {
                final Token.Condition next = comparison(part, dynamic, negated, placeholders, partAt);
                parts = parts == null ? next : negated ? Token.Condition.either(parts, next) : Token.Condition.both(parts, next);
                // Past the part and its && or ||.
                partAt += part.length() + 2;
            }
            result = result == null ? parts : negated ? Token.Condition.both(result, parts) : Token.Condition.either(result, parts);
            alternativeAt += alternative.length() + 2;
        }
        return result;
    }

    // Splits a condition at every && or || outside braces, as the operator character says.
    private static List<String> splitLogic(String value, char operator) {
        final List<String> parts = new ArrayList<>(2);
        int braces = 0;
        int partStart = 0;
        for (int index = 0; index + 1 < value.length(); index++) {
            final char character = value.charAt(index);
            if (character == '\\') {
                index++;
            } else if (character == '{') {
                braces++;
            } else if (character == '}') {
                if (braces > 0) braces--;
            } else if (braces == 0 && character == operator && value.charAt(index + 1) == operator) {
                parts.add(value.substring(partStart, index));
                partStart = index + 2;
                index++;
            }
        }
        parts.add(value.substring(partStart));
        return parts;
    }

    /**
     * A comparison when the part contains one outside placeholders, otherwise a presence check.
     * The right side of == and != may list values joined by |: == holds for any of them, != for
     * none of them.
     */
    private static Token.Condition comparison(String value, boolean dynamic, boolean negated,
                                              PlaceholderTable placeholders, int at) {
        final int found = comparisonOperator(value);
        if (found < 0) {
            final int equals = outsideBraces(value, '=');
            if (equals >= 0) {
                throw new TextFormatException("A comparison needs ==, not =: " + value.strip(), at + equals);
            }
            final int pipe = outsideBraces(value, '|');
            if (pipe >= 0) {
                throw new TextFormatException("Conditions are joined with ||, not |: " + value.strip(), at + pipe);
            }
            final DynamicValue parts = parts(value, dynamic, placeholders);
            if (parts.placeholderIndices.length == 0) {
                throw new TextFormatException("A condition without placeholders never changes: " + value.strip(),
                        at + leadingSpaces(value));
            }
            for (final String part : parts.staticParts) {
                if (part != null && !part.isBlank()) {
                    throw new TextFormatException("A condition with text besides its placeholders always holds: "
                            + value.strip(), at + leadingSpaces(value));
                }
            }
            return new Token.Presence(parts.placeholderIndices, negated);
        }
        final int index = found >>> 3;
        final byte operator = (byte) (found & 7);
        // Spaces around a side never count. Without them here, fixed text needs no trimming per
        // render and a side that is one placeholder is read without building its text.
        final String leftText = value.substring(0, index).strip();
        final int leftPipe = outsideBraces(value.substring(0, index), '|');
        if (leftPipe >= 0) {
            throw new TextFormatException("Values joined with | go after == or !=: " + value.strip(), at + leftPipe);
        }
        final List<String> options = options(value.substring(index + Token.Comparison.OPERATORS[operator].length()));
        if (options.size() > 1 && operator != Token.Comparison.EQUAL && operator != Token.Comparison.NOT_EQUAL) {
            throw new TextFormatException("Values joined with | are compared with == or !=, not "
                    + Token.Comparison.OPERATORS[operator] + ": " + value.strip(), at + index);
        }
        final DynamicValue left = parts(leftText, dynamic, placeholders);
        // == a|b is a or b and != a|b is neither, so the inverse of unless joins them the other way.
        final boolean any = (operator == Token.Comparison.EQUAL) != negated;
        Token.Condition result = null;
        for (final String option : options) {
            if (option.isEmpty()) {
                throw new TextFormatException("An empty value among the values joined with |: " + value.strip(),
                        at + index);
            }
            final DynamicValue right = parts(option, dynamic, placeholders);
            if (left.placeholderIndices.length == 0 && right.placeholderIndices.length == 0) {
                throw new TextFormatException("A comparison without placeholders never changes: " + value.strip(),
                        at + leadingSpaces(value));
            }
            final Token.Condition next = new Token.Comparison(left.staticParts, left.placeholderIndices,
                    right.staticParts, right.placeholderIndices, operator, negated);
            result = result == null ? next : any ? Token.Condition.either(result, next) : Token.Condition.both(result, next);
        }
        return result;
    }

    private static int leadingSpaces(String value) {
        return value.length() - value.stripLeading().length();
    }

    // The values of a right side, split at every | outside placeholders; \| is a | of a value.
    private static List<String> options(String side) {
        final List<String> options = new ArrayList<>(2);
        int braces = 0;
        int optionStart = 0;
        for (int index = 0; index < side.length(); index++) {
            final char character = side.charAt(index);
            if (character == '\\') {
                index++;
            } else if (character == '{') {
                braces++;
            } else if (character == '}') {
                if (braces > 0) braces--;
            } else if (braces == 0 && character == '|') {
                options.add(side.substring(optionStart, index).strip());
                optionStart = index + 1;
            }
        }
        options.add(side.substring(optionStart).strip());
        return options;
    }

    // The index of the first such character outside placeholders, or -1.
    private static int outsideBraces(String value, char wanted) {
        int braces = 0;
        for (int index = 0; index < value.length(); index++) {
            final char character = value.charAt(index);
            if (character == '\\') {
                index++;
            } else if (character == '{') {
                braces++;
            } else if (character == '}') {
                if (braces > 0) braces--;
            } else if (braces == 0 && character == wanted) {
                return index;
            }
        }
        return -1;
    }

    private static DynamicValue parts(String value, boolean dynamic, PlaceholderTable placeholders) {
        return dynamic ? parseDynamicValue(value, placeholders)
                : new DynamicValue(new String[]{unescape(value, 0, value.length())}, Token.NO_PH);
    }

    // The first comparison operator outside braces, as its index times 8 plus its code, or -1.
    private static int comparisonOperator(String value) {
        int braces = 0;
        for (int index = 0; index < value.length(); index++) {
            final char character = value.charAt(index);
            if (character == '\\') {
                index++;
            } else if (character == '{') {
                braces++;
            } else if (character == '}') {
                if (braces > 0) braces--;
            } else if (braces == 0) {
                for (int operator = 0; operator < Token.Comparison.OPERATORS.length; operator++) {
                    if (value.startsWith(Token.Comparison.OPERATORS[operator], index)) return index << 3 | operator;
                }
            }
        }
        return -1;
    }

    // Any decimal number; a whole cycle of the colors is 1, so only the fraction matters.
    private static float parsePhase(String value, int at) {
        if (value == null) return 0f;
        for (int index = 0; index < value.length(); index++) {
            final char character = value.charAt(index);
            if ((character < '0' || character > '9') && character != '.' && character != '-' && character != '+') {
                throw new TextFormatException("Invalid phase: " + value, at);
            }
        }
        final double phase;
        try {
            phase = Double.parseDouble(value);
        } catch (NumberFormatException invalid) {
            throw new TextFormatException("Invalid phase: " + value, at, invalid);
        }
        return (float) (phase - Math.floor(phase));
    }

    // Steps applied to every text node in order, and a limit on characters, -1 for none.
    private record Transforms(byte[] steps, int limit) {

        private static Transforms parse(String value, int at) {
            final String[] names = value.trim().split("\\s+");
            final byte[] steps = new byte[names.length];
            int count = 0;
            int limit = -1;
            for (final String raw : names) {
                final String name = raw.toLowerCase(java.util.Locale.ROOT);
                if (name.startsWith("max:")) {
                    final int parsed = parseIntOrMinusOne(name.substring(4));
                    if (parsed <= 0) throw new TextFormatException("Invalid transform limit: " + raw, at);
                    limit = limit == -1 ? parsed : Math.min(limit, parsed);
                    continue;
                }
                steps[count++] = switch (name) {
                    case "upper" -> Token.TransformContent.UPPER;
                    case "lower" -> Token.TransformContent.LOWER;
                    case "smallcaps" -> Token.TransformContent.SMALL_CAPS;
                    case "compact" -> Token.TransformContent.COMPACT;
                    default -> throw new TextFormatException("Unknown transform step: " + raw, at);
                };
            }
            return new Transforms(Arrays.copyOf(steps, count), limit);
        }
    }

    // Splits an action value into text and placeholders; the text resolves its escapes.
    private static DynamicValue parseDynamicValue(String value, PlaceholderTable placeholders) {
        String[] staticParts = new String[INITIAL_PLACEHOLDER_CAPACITY + 1];
        int[] placeholderIndices = new int[INITIAL_PLACEHOLDER_CAPACITY];
        int count = 0;
        int offset = 0;

        int start = placeholderStart(value, 0);
        while (start != -1) {
            final int end = value.indexOf('}', start + 1);
            if (end == -1) break;

            if (count == placeholderIndices.length) {
                placeholderIndices = Arrays.copyOf(placeholderIndices, placeholderIndices.length << 1);
                staticParts = Arrays.copyOf(staticParts, staticParts.length << 1);
            }
            staticParts[count] = start == offset ? null : unescape(value, offset, start);
            placeholderIndices[count++] = placeholders.intern(value, start + 1, end - start - 1);
            offset = end + 1;
            start = placeholderStart(value, offset);
        }

        final String tail = offset == value.length() ? null : unescape(value, offset, value.length());
        int staticCount = tail == null ? count : count + 1;
        while (staticCount > 0 && tail == null && staticParts[staticCount - 1] == null) {
            staticCount--;
        }

        final String[] resultStatic = staticCount == 0
                ? Token.NO_PARTS
                : Arrays.copyOf(staticParts, staticCount);
        if (tail != null) resultStatic[count] = tail;

        final int[] resultIndices = count == 0
                ? Token.NO_PH
                : Arrays.copyOf(placeholderIndices, count);
        return new DynamicValue(resultStatic, resultIndices);
    }

    // The { that opens the first placeholder of an action value from index, or -1.
    private static int placeholderStart(String value, int index) {
        for (; index < value.length(); index++) {
            final char character = value.charAt(index);
            if (character == '\\') index++;
            else if (character == '{') return value.indexOf('}', index + 1) == -1 ? -1 : index;
        }
        return -1;
    }

    // Whether an action value has a placeholder.
    private static boolean hasPlaceholder(String value) {
        return placeholderStart(value, 0) != -1;
    }

    /**
     * The text of an action value with its escapes resolved: {@code \n} is a line break, and a
     * backslash before a sign that the format or an action list reads stands for that sign. Any
     * other backslash stays, so a path such as {@code C:\Users} needs none.
     */
    private static String unescape(String value, int start, int end) {
        final int first = value.indexOf('\\', start);
        if (first == -1 || first >= end) return value.substring(start, end);
        final StringBuilder text = new StringBuilder(end - start);
        text.append(value, start, first);
        for (int index = first; index < end; index++) {
            final char character = value.charAt(index);
            if (character == '\\' && index + 1 < end) {
                final char escaped = value.charAt(index + 1);
                if (escaped == 'n') {
                    text.append('\n');
                    index++;
                    continue;
                }
                if (VALUE_ESCAPES.indexOf(escaped) >= 0) {
                    text.append(escaped);
                    index++;
                    continue;
                }
            }
            text.append(character);
        }
        return text.toString();
    }

    /**
     * The value of show with the escapes of the action list resolved. Its other escapes stay
     * for its text, which is compiled as a template of its own.
     */
    private static String listUnescape(String value) {
        if (value.indexOf('\\') == -1) return value;
        final StringBuilder text = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            final char character = value.charAt(index);
            if (character == '\\' && index + 1 < value.length()) {
                final char escaped = value.charAt(index + 1);
                if (LIST_ESCAPES.indexOf(escaped) < 0) text.append(character);
                text.append(escaped);
                index++;
                continue;
            }
            text.append(character);
        }
        return text.toString();
    }

    // Compares a character range with a string without allocating a substring.
    static boolean regionEquals(char[] src, int off, int len, String s) {
        if (s.length() != len) return false;
        for (int i = 0; i < len; i++)
            if (src[off + i] != s.charAt(i)) return false;
        return true;
    }

    private static Token wrapContent(
            Token innerText,
            Token[] children,
            int childCount,
            Style style
    ) {
        final int count = childCount + (innerText == null ? 0 : 1);
        if (count == 0) return new Token.Plain("", style);

        if (count == 1) {
            final Token token = childCount == 1 ? children[0] : innerText;
            if (token instanceof Token.Plain plain) {
                final Style merged = plain.style().merge(
                        style,
                        Style.Merge.Strategy.IF_ABSENT_ON_TARGET
                );
                return new Token.Plain(plain.text(), merged);
            }
            // A sole child whose root style is fixed becomes the root itself, one level less.
            if (token instanceof Token.PlainDyn || token instanceof Token.DynChildren) {
                return Token.withRootStyle(token, style);
            }

            final Token[] content = {token};
            return isDynamic(token)
                    ? new Token.DynChildren("", style, content, 1)
                    : new Token.Constant("", style, content, 1);
        }

        // Frames reuse their child arrays while compiling subsequent groups.
        final Token[] content = Arrays.copyOf(children, count);
        if (innerText != null) content[childCount] = innerText;

        return hasDynamicChildren(content, count)
                ? new Token.DynChildren("", style, content, count)
                : new Token.Constant("", style, content, count);
    }

    private static boolean hasDynamicChildren(Token[] children, int count) {
        for (int index = 0; index < count; index++) {
            if (isDynamic(children[index])) return true;
        }
        return false;
    }

    private static boolean isDynamic(Token token) {
        return token instanceof Token.PlainDyn
                || token instanceof Token.EventContent
                || token instanceof Token.ObjDyn
                || token instanceof Token.DynChildren
                || token instanceof Token.LookContent
                || token instanceof Token.Translated
                || token instanceof Token.TransformContent
                || token instanceof Token.Conditional
                || token instanceof Token.Choice;
    }

    private static Token buildRootToken(Token[] tokens, int count, boolean canHoistRootStyle) {
        if (canHoistRootStyle && count > 1 && tokens[0] instanceof Token.Plain first) {
            final Token[] children = Arrays.copyOfRange(tokens, 1, count);
            final boolean dynChild = hasDynamicChildren(children, children.length);
            return dynChild
                    ? new Token.DynChildren(first.text(), first.style(), children, children.length)
                    : new Token.Constant(first.text(), first.style(), children, children.length);
        }
        final boolean dynChild = hasDynamicChildren(tokens, count);
        return dynChild
                ? new Token.DynChildren("", Style.empty(), Arrays.copyOf(tokens, count), count)
                : new Token.Constant("", Style.empty(), tokens, count);
    }

    // Whether a code ahead resets the look of the text: &r, or with colorsReset any color code,
    // which ends decorations and the shadow as well. Text inside segments counts too, since it
    // inherits the root; escapes, placeholders and action lists are skipped.
    private static boolean hasResetAhead(char[] src, boolean[] segments, int start, boolean colorsReset) {
        for (int index = start; index < src.length; index++) {
            final char character = src[index];

            if (character == '\\') {
                index++;
                continue;
            }

            if (character == '{') {
                int end = index + 1;
                while (end < src.length && src[end] != '}') end++;
                if (end < src.length) index = end;
                continue;
            }

            if (character == ']' && segments != null && segments[index]) {
                index = findClosingParen(src, index + 1);
                continue;
            }

            if (character == '&' && index + 1 < src.length) {
                final char code = src[index + 1];
                if (code == 'r' || code == 'R') return true;
                if (colorsReset && (StyleUtils.fromLegacyCode(code) != null
                        || code == '#' && StyleUtils.parseHex(src, index + 2) != -1)) return true;
            }
            if (colorsReset && character == '#' && StyleUtils.parseHex(src, index + 1) != -1) {
                return true;
            }
        }
        return false;
    }

    // What codes give beyond what the components around already give, limited to the look
    // properties in mask.
    private static Style codesBefore(short decorations, TextColor color, ShadowColor shadow,
                                     short inheritedDecorations, TextColor inheritedColor,
                                     ShadowColor inheritedShadow, int mask) {
        return StyleUtils.create(
                (mask & LOOK_COLOR) != 0 && color != inheritedColor ? color : null,
                (mask & LOOK_SHADOW) != 0 && shadow != inheritedShadow ? shadow : null,
                StyleUtils.withDecorationsOf((short) 0,
                        StyleUtils.decorationDelta(decorations, inheritedDecorations), mask));
    }

    // The ] that closes the segment opened at open, found by the marks of segmentBrackets: no
    // bracket inside an action list is marked.
    private static int segmentEnd(boolean[] segments, char[] src, int open) {
        int depth = 0;
        for (int index = open + 1; index < segments.length; index++) {
            if (!segments[index]) continue;
            if (src[index] == '[') {
                depth++;
            } else if (depth-- == 0) {
                return index;
            }
        }
        throw new IllegalStateException("Segment brackets are marked in pairs");
    }

    /**
     * An action of a list and its value as written, with its escapes.
     *
     * @param action the action code
     * @param raw    the value
     */
    private record ActionValue(byte action, String raw) {
    }

    /**
     * Reads the values of some actions of an action list before its segment is built, as the
     * segment reads them. Mistakes in the list are reported when the segment is built.
     *
     * @param actions a bit per action code to read
     */
    private static List<ActionValue> actionValues(char[] src, int start, int end, int actions) {
        final List<ActionValue> values = new ArrayList<>(2);
        int position = start;
        while (position < end) {
            while (position < end && (src[position] == ' ' || src[position] == ',')) position++;
            final int nameStart = position;
            while (position < end && src[position] != ':' && src[position] != ',') position++;
            int nameEnd = position;
            while (nameEnd > nameStart && src[nameEnd - 1] == ' ') nameEnd--;
            if (position >= end || src[position] == ',') continue;

            final byte action = actionType(src, nameStart, nameEnd - nameStart);
            final boolean read = (actions & 1 << action) != 0;
            position++;
            while (position < end && src[position] == ' ') position++;

            // The value is read as the segment reads it: quoted, or up to the next comma.
            final StringBuilder value = read ? new StringBuilder() : null;
            if (position < end && (src[position] == '"' || src[position] == '\'')) {
                final char quote = src[position++];
                while (position < end && src[position] != quote) {
                    if (src[position] == '\\' && position + 1 < end) {
                        if (read) value.append(src[position]);
                        position++;
                    }
                    if (read) value.append(src[position]);
                    position++;
                }
                while (position < end && src[position] != ',') position++;
            } else {
                final int valueStart = position;
                int depth = 0;
                while (position < end && (src[position] != ',' || depth > 0)) {
                    if (src[position] == '\\') position++;
                    else if (src[position] == '(') depth++;
                    else if (src[position] == ')') depth--;
                    position++;
                }
                position = Math.min(position, end);
                int valueEnd = position;
                while (valueEnd > valueStart && src[valueEnd - 1] == ' ') valueEnd--;
                if (read) value.append(src, valueStart, valueEnd - valueStart);
            }
            if (read) values.add(new ActionValue(action, value.toString()));
        }
        return values;
    }

    // What the style action among these values takes from the codes before its segment.
    private static TakenLook takenLook(List<ActionValue> values) {
        int fixed = 0;
        int dynamic = 0;
        for (final ActionValue value : values) {
            if (value.action != ACTION_STYLE) continue;
            final String raw = value.raw;
            if (hasPlaceholder(raw)) {
                // A value from placeholders may take anything a style can set.
                dynamic = LOOK_ALL;
            } else {
                final Look parsed = Look.parse(unescape(raw, 0, raw.length()), 0f);
                if (parsed != null) fixed |= lookProperties(parsed);
            }
        }
        return fixed == 0 && dynamic == 0 ? TakenLook.NONE : new TakenLook(fixed, dynamic);
    }

    // Whether the style, force-style or font among these values may draw on spaces.
    private static boolean drawsOnSpaces(List<ActionValue> values) {
        for (final ActionValue value : values) {
            if (value.action == ACTION_FONT) return true;
            final String raw = value.raw;
            if (drawsOnSpaces(unescape(raw, 0, raw.length()), hasPlaceholder(raw))) return true;
        }
        return false;
    }

    // Whether a style or force-style value may draw on spaces; one from placeholders may.
    private static boolean drawsOnSpaces(String value, boolean dynamic) {
        if (value == null) return false;
        if (dynamic) return true;
        final Look look = Look.parse(value, 0f);
        return look != null && StyleUtils.drawsOnSpaces(look.style);
    }

    // The look properties a look sets.
    private static int lookProperties(Look look) {
        int properties = 0;
        if (look.style.color() != null || look.colors != null) properties |= LOOK_COLOR;
        if (look.shadows != null || Platform.SHADOW_COLORS && StyleUtils.hasShadow(look.style)) {
            properties |= LOOK_SHADOW;
        }
        for (final TextDecoration decoration : TextDecoration.values()) {
            if (look.style.decoration(decoration) != TextDecoration.State.NOT_SET) {
                properties |= 1 << decoration.ordinal();
            }
        }
        return properties;
    }

    /**
     * The look properties that a segment's style action takes from the codes before it: those
     * its fixed value sets, or all of them for a value from placeholders.
     *
     * @param fixed   the properties a fixed value sets
     * @param dynamic the properties a value from placeholders may set
     */
    private record TakenLook(int fixed, int dynamic) {

        private static final TakenLook NONE = new TakenLook(0, 0);
    }

    /**
     * The codes the text of a segment starts with, and what the components around its pieces
     * already give. The pieces carry the codes before the segment, except what its style action
     * takes: a fixed value replaces those codes, and under a value from
     * placeholders they fill what the value leaves unset, given by the segment.
     *
     * @param decorations           the decorations from codes
     * @param color                 the color from codes, or null
     * @param shadow                the shadow from codes, or null
     * @param inheritedDecorations  the decorations the components around give
     * @param inheritedColor        the color the components around give, or null
     * @param inheritedShadow       the shadow the components around give, or null
     */
    private record SegmentStart(short decorations, TextColor color, ShadowColor shadow,
                                short inheritedDecorations, TextColor inheritedColor,
                                ShadowColor inheritedShadow) {

        private static SegmentStart of(short decorations, TextColor color, ShadowColor shadow,
                                       short inheritedDecorations, TextColor inheritedColor,
                                       ShadowColor inheritedShadow, TakenLook taken) {
            // Codes a fixed value replaces are as if they were not written.
            decorations = StyleUtils.withDecorationsOf(decorations, inheritedDecorations, taken.fixed);
            if ((taken.fixed & LOOK_COLOR) != 0) color = inheritedColor;
            if ((taken.fixed & LOOK_SHADOW) != 0) shadow = inheritedShadow;
            // Codes that fill under a value from placeholders come from the segment.
            inheritedDecorations = StyleUtils.withDecorationsOf(inheritedDecorations, decorations, taken.dynamic);
            if ((taken.dynamic & LOOK_COLOR) != 0) inheritedColor = color;
            if ((taken.dynamic & LOOK_SHADOW) != 0) inheritedShadow = shadow;
            return new SegmentStart(decorations, color, shadow, inheritedDecorations, inheritedColor, inheritedShadow);
        }
    }

    // The token with a style or force-style action applied. A value with placeholders is read
    // on each render, and an invalid one there leaves the look as it was: the plugin that
    // reports the value checks it.
    private static Token withLook(Token content, String raw, boolean dynamic, boolean force,
                                  float phase, PlaceholderTable placeholders, boolean blankSpaces, int at) {
        if (raw == null) return content;
        if (dynamic) {
            final DynamicValue value = parseDynamicValue(raw, placeholders);
            return Token.LookContent.create(content, value.staticParts, value.placeholderIndices, phase, force,
                    blankSpaces);
        }
        final Look look = Look.parse(raw, phase);
        if (look == null) {
            throw new TextFormatException("Invalid " + (force ? "force-" : "") + "style value: " + raw, at);
        }
        // Only a shadow puts a $ into a valid style.
        if (!Platform.SHADOW_COLORS && raw.indexOf('$') >= 0) throw unsupported("Shadow colors", "4.18", at);
        if (look.isEmpty()) return content;
        return Token.LookContent.create(content, look, force, isDynamic(content), blankSpaces);
    }

    /**
     * Marks the brackets of segments, indexed from start: a [ and the ] that pairs with it when
     * an action list follows that ] at once. Every other bracket is text. Brackets pair as nested
     * ones do, each ] with the last [ still open; escapes, placeholders and action lists are
     * skipped, as the compiler skips them.
     */
    private static boolean[] segmentBrackets(char[] src, int start, int end) {
        final boolean[] segments = new boolean[end - start];
        int[] open = new int[INITIAL_STACK_CAPACITY];
        int depth = 0;
        boolean noMorePlaceholders = false;
        for (int index = start; index < end; index++) {
            final char character = src[index];
            if (character == '\\') {
                index++;
            } else if (character == '{' && !noMorePlaceholders) {
                int close = index + 1;
                while (close < end && src[close] != '}') close++;
                if (close < end) {
                    index = close;
                } else {
                    noMorePlaceholders = true;
                }
            } else if (character == '[') {
                if (depth == open.length) open = Arrays.copyOf(open, depth << 1);
                open[depth++] = index;
            } else if (character == ']' && depth > 0) {
                final int opening = open[--depth];
                if (index + 1 < end && src[index + 1] == '(') {
                    final int close = findClosingParen(src, index + 1);
                    if (close == -1 || close >= end) {
                        throw new TextFormatException("The action list of a segment is not closed; write \\[ "
                                + "for a [ that is text", index + 1);
                    }
                    segments[opening - start] = true;
                    segments[index - start] = true;
                    index = close;
                }
            }
        }
        return segments;
    }

    private static boolean isBlank(char[] src, int start, int end) {
        for (int index = start; index < end; index++) {
            if (src[index] != ' ') return false;
        }
        return true;
    }

    // Finds the ) that closes the action list opened at start. The list is read the way its
    // actions are: a quote opens a quoted value only as the first character of a value, so an
    // apostrophe inside an unquoted value, as in show:Don't, is ordinary text. Parentheses
    // inside an unquoted value are paired, as in url:en.wikipedia.org/wiki/Java_(language), and
    // an escaped sign, as in show:Sad :\), is part of the value.
    private static int findClosingParen(char[] src, int start) {
        int pos = start + 1;
        final int len = src.length;
        boolean inName = true;
        boolean valueStart = false;
        int depth = 0;
        while (pos < len) {
            final char c = src[pos];
            if (c == ')' && depth == 0) return pos;
            if (inName) {
                if (c == ':') {
                    inName = false;
                    valueStart = true;
                }
            } else if (c == '\\') {
                valueStart = false;
                pos++;
            } else if (c == '(') {
                valueStart = false;
                depth++;
            } else if (c == ')') {
                depth--;
            } else if (c == ',' && depth == 0) {
                inName = true;
                valueStart = false;
            } else if (valueStart && c != ' ') {
                valueStart = false;
                if (c == '"' || c == '\'') {
                    pos++;
                    while (pos < len && src[pos] != c) {
                        if (src[pos] == '\\') pos++;
                        pos++;
                    }
                }
            }
            pos++;
        }
        return -1;
    }

    // Rejects an action at the given place when the segment already gives another of the
    // actions in the mask.
    private static void requireOne(int given, byte action, int mask, String rule, int at) {
        if ((mask & 1 << action) == 0 || (given & mask) == 0) return;
        throw new TextFormatException("A segment " + rule + ", and this one has both "
                + ACTION_NAMES[Integer.numberOfTrailingZeros(given & mask)] + " and " + ACTION_NAMES[action], at);
    }

    private static Token[] pushToken(Token[] arr, int count, Token token) {
        if (count == arr.length) arr = Arrays.copyOf(arr, arr.length * 2);
        arr[count] = token;
        return arr;
    }

    // Each name sits at the index of its action code.
    private static final String[] ACTION_NAMES = {
            null, "run", "suggest", "url", "copy", "insert", "show", "head", "sprite", "page",
            "style", "font", "lang", "phase", "if", "unless", "transform", "force-style", "atlas",
            "flat-head", "else-if", "else"
    };

    private static byte actionType(char[] source, int offset, int length) {
        for (byte action = ACTION_RUN; action < ACTION_NAMES.length; action++) {
            if (regionEquals(source, offset, length, ACTION_NAMES[action])) return action;
        }
        return ACTION_UNKNOWN;
    }

    private static int parseIntOrMinusOne(CharSequence value) {
        final int length = value.length();

        if (length == 0) {
            return -1;
        }

        int index = 0;
        boolean negative = false;
        int limit = -Integer.MAX_VALUE;

        final char first = value.charAt(0);

        if (first < '0' || first > '9') {
            if (first == '-') {
                negative = true;
                limit = Integer.MIN_VALUE;
            } else if (first != '+') {
                return -1;
            }

            index++;

            if (index == length) {
                return -1;
            }
        }

        final int multiplyLimit = limit / 10;
        int result = 0;

        while (index < length) {
            final int digit = value.charAt(index++) - '0';

            if (digit < 0 || digit > 9) {
                return -1;
            }

            if (result < multiplyLimit) {
                return -1;
            }

            result *= 10;

            if (result < limit + digit) {
                return -1;
            }

            result -= digit;
        }

        return negative ? result : -result;
    }

    private record DynamicValue(String[] staticParts, int[] placeholderIndices) {
    }

    private static Key parseKey(String action, String value, int at) {
        try {
            return Key.key(value);
        } catch (RuntimeException exception) {
            throw new TextFormatException("Invalid " + action + " key: " + value, at, exception);
        }
    }

    // Like an invalid sprite key, a static value that Adventure rejects, such as a URL with
    // spaces or page 0, is a template error.
    private static ClickEvent<?> buildStaticClick(byte type, String value, int page, int at) {
        try {
            if (type != -1) return Token.EventContent.buildClick(type, value);
            return page != -1 ? ClickEvent.changePage(page) : null;
        } catch (IllegalArgumentException rejected) {
            throw new TextFormatException("Invalid click value: " + (type != -1 ? value : page), at, rejected);
        }
    }

    // Raised while compiling: rendering such a template would fail to link on this Adventure.
    private static TextFormatException unsupported(String feature, String adventureVersion, int at) {
        return new TextFormatException(feature + " need Adventure " + adventureVersion
                + " or newer, and the Adventure in use is older", at);
    }

    /**
     * Compiles the text of a hover with the placeholders of its template. A mistake in it is
     * moved to its place in the template: the value of show starts at, and its text is the value
     * with the escapes of the action list resolved.
     */
    private static Token compileHover(String text, String value, int at, PlaceholderTable placeholders) {
        try {
            return compileToken(text, placeholders);
        } catch (TextFormatException mistake) {
            throw mistake.movedTo(mistake.index() < 0 ? at : at + valueIndex(value, mistake.index()));
        }
    }

    // Compiles the text of a hover without placeholders on its own, as compileHover places mistakes.
    private static Text<Object> compileHover(String text, String value, int at) {
        try {
            return compileText(text, false, null);
        } catch (TextFormatException mistake) {
            throw mistake.movedTo(mistake.index() < 0 ? at : at + valueIndex(value, mistake.index()));
        }
    }

    // The index in a value of the character at index in the value with the escapes of the
    // action list resolved, as listUnescape resolves them.
    private static int valueIndex(String value, int index) {
        int text = 0;
        for (int at = 0; at < value.length(); at++) {
            if (value.charAt(at) == '\\' && at + 1 < value.length() && LIST_ESCAPES.indexOf(value.charAt(at + 1)) >= 0) {
                at++;
            }
            if (text++ == index) return at;
        }
        return value.length();
    }

    private static void releaseScratch(StringBuilder scratch) {
        if (scratch.capacity() > MAX_RETAINED_SCRATCH_CAPACITY) {
            SCRATCH_BUFFER.set(new StringBuilder(64));
        } else {
            scratch.setLength(0);
        }
    }

    private static final class Frame {

        private short outerDecorations;
        private TextColor outerColor;
        private ShadowColor outerShadow;
        private short inheritedDecorations;
        private TextColor inheritedColor;
        private ShadowColor inheritedShadow;
        private Token[] children = new Token[8];
        private int childCount;
        // Where the group's content starts in the source, and where its first | of its own is, or
        // -1 for none.
        private int contentStart;
        private int pipe;
        private TakenLook taken;
        // Whether nothing around the group's content draws on spaces: neither the segments
        // around nor this one's style, force-style and font.
        private boolean blankSpaces;

        private void reset(
                short outerDecorations,
                TextColor outerColor,
                ShadowColor outerShadow,
                short inheritedDecorations,
                TextColor inheritedColor,
                ShadowColor inheritedShadow,
                int contentStart,
                TakenLook taken,
                boolean blankSpaces
        ) {
            this.outerDecorations = outerDecorations;
            this.outerColor = outerColor;
            this.outerShadow = outerShadow;
            this.inheritedDecorations = inheritedDecorations;
            this.inheritedColor = inheritedColor;
            this.inheritedShadow = inheritedShadow;
            this.childCount = 0;
            this.contentStart = contentStart;
            this.pipe = -1;
            this.taken = taken;
            this.blankSpaces = blankSpaces;
        }

        private void add(Token token) {
            this.children = pushToken(this.children, this.childCount++, token);
        }
    }

    // Indices preserve registration order, including keys from later-discarded content.
    private static final class PlaceholderTable {

        private static final String[] EMPTY_KEYS = new String[0];

        private String[] keys;
        private Map<String, Integer> indices;
        private int count;

        private int intern(char[] source, int offset, int length) {
            if (this.indices == null) {
                for (int index = 0; index < this.count; index++) {
                    if (regionEquals(source, offset, length, this.keys[index])) return index;
                }

                final String key = new String(source, offset, length);
                final int index = this.add(key);
                if (this.count == PLACEHOLDER_HASH_THRESHOLD) this.promoteToHash();
                return index;
            }

            final String key = new String(source, offset, length);
            final Integer existing = this.indices.get(key);
            if (existing != null) return existing;

            final int index = this.add(key);
            this.indices.put(key, index);
            return index;
        }

        private int intern(String source, int offset, int length) {
            if (this.indices == null) {
                for (int index = 0; index < this.count; index++) {
                    final String key = this.keys[index];
                    if (key.length() == length && source.regionMatches(offset, key, 0, length)) {
                        return index;
                    }
                }

                final String key = source.substring(offset, offset + length);
                final int index = this.add(key);
                if (this.count == PLACEHOLDER_HASH_THRESHOLD) this.promoteToHash();
                return index;
            }

            final String key = source.substring(offset, offset + length);
            final Integer existing = this.indices.get(key);
            if (existing != null) return existing;

            final int index = this.add(key);
            this.indices.put(key, index);
            return index;
        }

        // Binds every placeholder of an action value, in the order it names them.
        private void internAll(String value) {
            for (int start = placeholderStart(value, 0); start != -1; ) {
                final int end = value.indexOf('}', start + 1);
                this.intern(value, start + 1, end - start - 1);
                start = placeholderStart(value, end + 1);
            }
        }

        private int add(String key) {
            this.ensureCapacity();
            final int index = this.count++;
            this.keys[index] = key;
            return index;
        }

        private void promoteToHash() {
            final Map<String, Integer> map = new HashMap<>(this.count * 2);
            for (int index = 0; index < this.count; index++) {
                map.put(this.keys[index], index);
            }
            this.indices = map;
        }

        private String[] toArray() {
            return this.count == 0 ? EMPTY_KEYS : Arrays.copyOf(this.keys, this.count);
        }

        private void ensureCapacity() {
            if (this.keys == null) {
                this.keys = new String[INITIAL_PLACEHOLDER_CAPACITY];
            } else if (this.count == this.keys.length) {
                this.keys = Arrays.copyOf(this.keys, this.keys.length << 1);
            }
        }
    }
}
