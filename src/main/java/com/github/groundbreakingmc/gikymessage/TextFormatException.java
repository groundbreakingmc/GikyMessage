package com.github.groundbreakingmc.gikymessage;

import org.jetbrains.annotations.NotNull;

import java.io.Serial;

/**
 * Reports a template that cannot be compiled, or a component that {@link Text#format} cannot
 * write. A template fails on a mistake in its format or its actions; on a fixed value that
 * Adventure rejects, such as a sprite key, a font key, a head name or a click value, and then
 * the cause is preserved; and on a feature that the Adventure API in use cannot represent:
 * translations before 4.13, shadow colors before 4.18, head and sprite objects before 4.25. A
 * component fails when it holds something no format string shows, such as a keybind.
 *
 * <p>For a template, the message names the mistake and shows where it is:
 *
 * <pre>{@code
 * Unknown action: gradient
 *     [&lSky](gradient:#55ffff-#5555ff)
 *             ^
 * }</pre>
 *
 * @see Text#of(String)
 * @see Text#format(net.kyori.adventure.text.Component, java.util.regex.Pattern)
 * @since 1.0
 */
public final class TextFormatException extends IllegalArgumentException {

    @Serial
    private static final long serialVersionUID = 1L;

    // A longer template is shown in part, around the mistake.
    private static final int EXCERPT_LENGTH = 100;
    private static final int EXCERPT_BEFORE = 40;

    /** What is wrong, without the template. */
    private final String reason;
    /** The template of the mistake, or null; set by the compiler before the exception leaves it. */
    private String template;
    /** The index of the mistake in the template, or -1. */
    private int index;

    TextFormatException(String reason, int index) {
        this(reason, index, null);
    }

    TextFormatException(String reason, int index, Throwable cause) {
        super(reason, cause);
        this.reason = reason;
        this.index = index;
    }

    /**
     * Returns the mistake alone, without the template: a message for one line, such as a line
     * in chat.
     *
     * @return what is wrong
     * @since 1.0
     */
    public @NotNull String reason() {
        return this.reason;
    }

    /**
     * Returns where the mistake is in the template: the index of its first character, or -1
     * when it has no place in a template, as for a component that {@link Text#format} cannot
     * write.
     *
     * @return the index in the template, or -1
     * @since 1.0
     */
    public int index() {
        return this.index;
    }

    /**
     * Returns the mistake and, for a template, the part of it around the mistake with a caret
     * under its first character, on two more lines.
     *
     * @return the message
     */
    @Override
    public String getMessage() {
        if (this.template == null || this.index < 0) return this.reason;
        final int length = this.template.length();
        final int start = length <= EXCERPT_LENGTH ? 0
                : Math.max(0, Math.min(this.index - EXCERPT_BEFORE, length - EXCERPT_LENGTH));
        final int end = Math.min(length, start + EXCERPT_LENGTH);
        final StringBuilder message = new StringBuilder(this.reason.length() + 2 * (end - start) + 16)
                .append(this.reason).append("\n\t");
        if (start > 0) message.append("...");
        for (int at = start; at < end; at++) {
            // A line break or a tab would move the caret away from its character.
            final char character = this.template.charAt(at);
            message.append(Character.isISOControl(character) ? ' ' : character);
        }
        if (end < length) message.append("...");
        message.append("\n\t").append(" ".repeat(this.index - start + (start > 0 ? 3 : 0))).append('^');
        return message.toString();
    }

    // Moves the place of a mistake found in a part of the template, which starts at offset.
    TextFormatException movedBy(int offset) {
        this.index += offset;
        return this;
    }

    // Puts the mistake at a place in the template; for a part whose places do not match it.
    TextFormatException movedTo(int index) {
        this.index = index;
        return this;
    }

    // Names the template that the place of the mistake refers to.
    TextFormatException in(String template) {
        this.template = template;
        return this;
    }
}
