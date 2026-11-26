package com.github.groundbreakingmc.gikymessage;

/**
 * Reports a template that cannot be compiled. Either Adventure rejects a static value, such
 * as the selected sprite key, a font key, a head name or a click value, and its cause is
 * preserved, or the template uses a feature that the Adventure API in use cannot represent:
 * translations before 4.13, shadow colors before 4.18, head and sprite objects before 4.25.
 * Other malformed syntax may be tolerated; this is not a general validation result. It also
 * reports a component that holds something no format string shows, such as a keybind.
 *
 * @see Text#of(String)
 * @see Text#format(Component, java.util.regex.Pattern)
 * @since 1.0
 */
public final class TextFormatException extends IllegalArgumentException {

    /**
     * Creates a format exception.
     *
     * @param message the detail message, or {@code null}
     * @param cause   the underlying failure, or {@code null}
     * @since 1.0
     */
    public TextFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
