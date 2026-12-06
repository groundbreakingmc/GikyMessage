package com.github.groundbreakingmc.gikymessage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.Style;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A compiled Adventure template with handlers bound to its unique placeholder keys.
 * Keep the instance and supply the current context to {@link #render(Object)}.
 *
 * <p>Keys are case-sensitive and omit braces. Missing or null values use literal
 * {@code {key}} fallbacks; use an empty value for empty text. Replacements are not
 * parsed as templates. Enclosing actions can modify their formatting; following
 * static text keeps the template's style. String-valued actions recursively use
 * text-node content from replacements.
 *
 * <p>Rendering runs on the calling thread. Shared handlers must support their callers'
 * execution contexts and safely access their data. Direct render calls do not retain
 * the context; returned components and optional cached values may refer to its data.
 * A {@link #bind(Object)} binding retains its context for repeated renders.
 *
 * @param <C> the context passed to the bound handlers
 * @since 1.0
 */
public sealed interface Text<C> permits TextImpl {

    /**
     * The shared empty text, with no handlers.
     *
     * @since 1.0
     */
    Text<Void> EMPTY = new TextImpl<>(new Token.Plain("", Style.empty()), new String[0], false, null);

    /**
     * Compiles without handlers; placeholders keep their literal fallbacks.
     * Unclosed groups are closed at end of input, unclosed placeholders stay literal,
     * and unknown actions are ignored.
     *
     * @param raw the format string, or null for empty text
     * @return the compiled text
     * @throws TextFormatException      if Adventure rejects a static value, such as a key, a head
     *                                  name or a click value, or the template uses a feature that
     *                                  the Adventure in use lacks
     * @throws IllegalArgumentException if Adventure rejects another action value
     * @since 1.0
     */
    static @NotNull Text<Void> of(@Nullable String raw) {
        return Compiler.compile(raw, false, null);
    }

    /**
     * Compiles the template, then binds each unique key once in compiler registration
     * order. This includes keys in content replaced by an action. Binding obtains
     * handlers, not values; later registry changes do not replace stored handlers.
     *
     * @param raw     the format string, or null for empty text
     * @param factory the factory used only during this call; null handlers mean literal fallback
     * @param <C>     the render context type
     * @return the compiled text with its bound handlers
     * @throws NullPointerException     if factory is null
     * @throws TextFormatException      if Adventure rejects a static value, such as a key, a head
     *                                  name or a click value, or the template uses a feature that
     *                                  the Adventure in use lacks
     * @throws IllegalArgumentException if Adventure rejects another action value
     * @throws RuntimeException         if binding fails; remaining keys are not bound
     * @since 1.0
     */
    static <C> @NotNull Text<C> of(@Nullable String raw, @NotNull ResolverFactory<C> factory) {
        return Compiler.compile(raw, false, Objects.requireNonNull(factory, "factory"));
    }

    /**
     * Compiles without handlers, with the last-result cache described by
     * {@link #cacheableOf(String, ResolverFactory)}.
     *
     * @param raw the format string, or null for empty text
     * @return the compiled text with literal fallbacks
     * @throws TextFormatException      if Adventure rejects a static value, such as a key, a head
     *                                  name or a click value, or the template uses a feature that
     *                                  the Adventure in use lacks
     * @throws IllegalArgumentException if Adventure rejects another action value
     * @since 1.0
     */
    static @NotNull Text<Void> cacheableOf(@Nullable String raw) {
        return Compiler.compile(raw, true, null);
    }

    /**
     * Compiles and binds as {@link #of(String, ResolverFactory)}, retaining the last
     * complete value tuple and result per text and physical thread. Every contextual
     * render still calls its bound handlers and compares component values, including
     * styles and events. Equal tuples reuse the result; a different context can replace
     * it. This is not a cache indexed by context. Texts without keys need no result cache.
     *
     * @param raw     the format string, or null for empty text
     * @param factory the factory used only during this call
     * @param <C>     the render context type
     * @return the compiled text with bound handlers and an optional result cache
     * @throws NullPointerException     if factory is null
     * @throws TextFormatException      if Adventure rejects a static value, such as a key, a head
     *                                  name or a click value, or the template uses a feature that
     *                                  the Adventure in use lacks
     * @throws IllegalArgumentException if Adventure rejects another action value
     * @throws RuntimeException         if binding fails; remaining keys are not bound
     * @since 1.0
     */
    static <C> @NotNull Text<C> cacheableOf(@Nullable String raw, @NotNull ResolverFactory<C> factory) {
        return Compiler.compile(raw, true, Objects.requireNonNull(factory, "factory"));
    }

    /**
     * Compiles a component as {@link #of(String)} compiles its format string
     * {@link #format(Component)}: text in braces, such as {@code {player}}, is a placeholder.
     *
     * @param component the component
     * @return the compiled text
     * @throws NullPointerException if component is null
     * @throws TextFormatException  if the component holds something no format string shows, as
     *                              {@link #format(Component, Pattern)} tells
     * @since 1.0
     */
    static @NotNull Text<Void> of(@NotNull Component component) {
        return Compiler.compile(format(component), false, null);
    }

    /**
     * Compiles a component and binds its placeholders as {@link #of(String, ResolverFactory)}
     * does; text in braces, such as {@code {player}}, is a placeholder.
     *
     * @param component the component
     * @param factory   the factory used only during this call
     * @param <C>       the render context type
     * @return the compiled text with its bound handlers
     * @throws NullPointerException if component or factory is null
     * @throws TextFormatException  if the component holds something no format string shows, as
     *                              {@link #format(Component, Pattern)} tells
     * @throws RuntimeException     if binding fails; remaining keys are not bound
     * @since 1.0
     */
    static <C> @NotNull Text<C> of(@NotNull Component component, @NotNull ResolverFactory<C> factory) {
        return of(component, FormatWriter.BRACES, factory);
    }

    /**
     * Compiles a component and binds its placeholders as {@link #of(String, ResolverFactory)}
     * does, with placeholders written the way the pattern matches them, such as
     * {@code %([^%]+)%} for {@code %player%}.
     *
     * @param component    the component
     * @param placeholders the pattern of a placeholder, with the key in group 1
     * @param factory      the factory used only during this call
     * @param <C>          the render context type
     * @return the compiled text with its bound handlers
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the pattern has no group
     * @throws TextFormatException      if the component holds something no format string shows,
     *                                  as {@link #format(Component, Pattern)} tells
     * @throws RuntimeException         if binding fails; remaining keys are not bound
     * @since 1.0
     */
    static <C> @NotNull Text<C> of(@NotNull Component component, @NotNull Pattern placeholders,
                                   @NotNull ResolverFactory<C> factory) {
        return Compiler.compile(format(component, placeholders), false, Objects.requireNonNull(factory, "factory"));
    }

    /**
     * Writes a component as a format string; text in braces, such as {@code {player}}, stays a
     * placeholder.
     *
     * @param component the component
     * @return the format string
     * @throws NullPointerException if component is null
     * @throws TextFormatException  if the component holds something no format string shows, as
     *                              {@link #format(Component, Pattern)} tells
     * @since 1.0
     */
    static @NotNull String format(@NotNull Component component) {
        return format(component, FormatWriter.BRACES);
    }

    /**
     * Writes a component as a format string that compiles to a component that looks and acts
     * the same. Text that the pattern matches becomes a placeholder with the key of group 1; all
     * other text is escaped where it would read as a code, a segment or a placeholder. Codes can
     * only switch a decoration on, so one a component switches off is written as not set, which
     * the text then shows the same way unless the components around it set that decoration.
     *
     * <p>Text, translations without arguments, heads and sprites are written, with their
     * colors, decorations, shadows, fonts, insertions, texts on hover and clicks that run or
     * suggest a command, open a link, copy text or change a page. Anything else has no format
     * string: keybinds, scores, selectors, NBT values, translation arguments, items and
     * entities on hover, and other clicks.
     *
     * @param component    the component
     * @param placeholders the pattern of a placeholder, with the key in group 1
     * @return the format string
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the pattern has no group
     * @throws TextFormatException      if the component holds something no format string shows
     * @since 1.0
     */
    static @NotNull String format(@NotNull Component component, @NotNull Pattern placeholders) {
        Objects.requireNonNull(component, "component");
        if (placeholders.matcher("").groupCount() < 1) {
            throw new IllegalArgumentException("The pattern of a placeholder needs the key in group 1: " + placeholders);
        }
        return FormatWriter.write(component, placeholders);
    }

    /**
     * Renders literal fallbacks for every placeholder without calling handlers.
     * Formatting, actions and the optional result cache still apply.
     *
     * @return the rendered component
     * @since 1.0
     */
    @NotNull Component render();

    /**
     * Calls each bound handler once, in the order of {@link #keys()}, before checking
     * the result cache. Repeated keys share one value. No key lookup or binding is
     * performed here. Keys without a handler keep their literal fallback.
     *
     * @param context the current context, passed unchanged to handlers, including null
     * @return the rendered component
     * @throws RuntimeException if a handler fails; remaining handlers are not called
     * @since 1.0
     */
    @NotNull Component render(@Nullable C context);

    /**
     * Creates an independent cache for repeated renders under one context.
     * Creation does not call handlers. Keep the binding between renders; it retains
     * the context and uses its own cache even when this text is cacheable.
     *
     * @param context the context retained and passed unchanged to handlers, including null
     * @return a new binding for sequential use
     * @since 1.0
     */
    @NotNull BoundText<C> bind(@Nullable C context);

    /**
     * Returns the unique placeholder keys of this template, without braces, in the order the
     * template first names them: the order in which they are bound and in which their
     * handlers run. Keys in content replaced by an action and keys without a handler are
     * included.
     * A text without keys renders the same component on every call.
     *
     * @return an unmodifiable list, empty when the template has no placeholders
     * @since 1.0
     */
    @NotNull @Unmodifiable List<String> keys();
}
