package com.github.groundbreakingmc.gikymessage.benchmark;

import com.github.groundbreakingmc.gikymessage.ResolverFactory;
import com.github.groundbreakingmc.gikymessage.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * The numbers in README.md: compiling a message, and rendering it with 1, 3 or 5 values, in
 * GikyMessage and in MiniMessage. MiniMessage is measured in the two ways plugins use it: parsing
 * the message on every send with its values as placeholders, and parsing it once and putting the
 * values in with {@code replaceText}.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class MessageBenchmark {

    /** The values of one player; every message reads some of them as text. */
    public record Profile(String player, String clan, String coins, String gems, String level) {

        String get(String key) {
            return switch (key) {
                case "player" -> this.player;
                case "clan" -> this.clan;
                case "coins" -> this.coins;
                case "gems" -> this.gems;
                case "level" -> this.level;
                default -> throw new IllegalArgumentException(key);
            };
        }
    }

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final ResolverFactory<Profile> VALUES = key -> switch (key) {
        case "player" -> (profile, value) -> value.text(profile.player());
        case "clan" -> (profile, value) -> value.text(profile.clan());
        case "coins" -> (profile, value) -> value.text(profile.coins());
        case "gems" -> (profile, value) -> value.text(profile.gems());
        case "level" -> (profile, value) -> value.text(profile.level());
        default -> null;
    };

    // The same message in both formats, with a button that has a click and a hover.
    private static final String GIKY_BUTTON = " [&a[Profile]](run:/profile, show:&7Open the profile)";
    private static final String MINI_BUTTON =
            " <click:run_command:/profile><hover:show_text:'<gray>Open the profile'><green>[Profile]</green></hover></click>";
    private static final String[] KEYS_1 = {"player"};
    private static final String[] KEYS_3 = {"clan", "player", "coins"};
    private static final String[] KEYS_5 = {"clan", "player", "coins", "gems", "level"};

    // Players change on every render, as they do on a server.
    private static final Profile[] PROFILES = new Profile[64];

    static {
        for (int index = 0; index < PROFILES.length; index++) {
            PROFILES[index] = new Profile("Player" + index, "Clan" + index % 7, String.valueOf(1000 + index * 37),
                    String.valueOf(index * 3), String.valueOf(1 + index % 50));
        }
    }

    @Param({"1", "3", "5"})
    public int values;

    private String gikyMessage;
    private String miniMessage;
    private String miniMessageWithBraces;
    private String[] keys;

    private Text<Profile> text;
    private Component parsed;
    private TextReplacementConfig replacement;
    private Profile current;
    private int next;

    @Setup
    public void setUp() {
        switch (this.values) {
            case 1 -> {
                this.gikyMessage = "&8[&a+&8] &f{player} &7joined the server." + GIKY_BUTTON;
                this.miniMessage = "<dark_gray>[<green>+</green>]</dark_gray> <white><player></white> "
                        + "<gray>joined the server.</gray>" + MINI_BUTTON;
                this.keys = KEYS_1;
            }
            case 3 -> {
                this.gikyMessage = "&8[&6{clan}&8] &f{player} &7joined with &e{coins} &7coins." + GIKY_BUTTON;
                this.miniMessage = "<dark_gray>[<gold><clan></gold>]</dark_gray> <white><player></white> "
                        + "<gray>joined with</gray> <yellow><coins></yellow> <gray>coins.</gray>" + MINI_BUTTON;
                this.keys = KEYS_3;
            }
            case 5 -> {
                this.gikyMessage = "&8[&6{clan}&8] &f{player} &7joined with &e{coins} &7coins, &b{gems} &7gems "
                        + "and level &a{level}&7." + GIKY_BUTTON;
                this.miniMessage = "<dark_gray>[<gold><clan></gold>]</dark_gray> <white><player></white> "
                        + "<gray>joined with</gray> <yellow><coins></yellow> <gray>coins,</gray> <aqua><gems></aqua> "
                        + "<gray>gems and level</gray> <green><level></green><gray>.</gray>" + MINI_BUTTON;
                this.keys = KEYS_5;
            }
            default -> throw new IllegalStateException("No message with " + this.values + " values");
        }
        this.miniMessageWithBraces = this.miniMessage;
        for (final String key : this.keys) {
            this.miniMessageWithBraces = this.miniMessageWithBraces.replace("<" + key + ">", "{" + key + "}");
        }

        this.text = Text.of(this.gikyMessage, VALUES);
        this.parsed = MINI_MESSAGE.deserialize(this.miniMessageWithBraces);
        this.replacement = TextReplacementConfig.builder()
                .match(Pattern.compile("\\{(\\w+)}"))
                .replacement((match, builder) -> builder.content(this.current.get(match.group(1))))
                .build();

        // The three ways show the same text, or the comparison is not fair.
        final String expected = plain(this.text.render(PROFILES[0]));
        if (!expected.equals(plain(this.parseOnSend(PROFILES[0])))
                || !expected.equals(plain(this.replaceText(PROFILES[0])))) {
            throw new IllegalStateException("The messages differ: " + expected);
        }
    }

    @Benchmark
    public Text<Profile> compileGikyMessage() {
        return Text.of(this.gikyMessage, VALUES);
    }

    @Benchmark
    public Component compileMiniMessage() {
        return MINI_MESSAGE.deserialize(this.miniMessageWithBraces);
    }

    @Benchmark
    public Component renderGikyMessage() {
        return this.text.render(this.nextProfile());
    }

    @Benchmark
    public Component renderMiniMessageParsedOnEachSend() {
        return this.parseOnSend(this.nextProfile());
    }

    @Benchmark
    public Component renderMiniMessageWithReplaceText() {
        return this.replaceText(this.nextProfile());
    }

    private Component parseOnSend(Profile profile) {
        final TagResolver[] resolvers = new TagResolver[this.keys.length];
        for (int index = 0; index < resolvers.length; index++) {
            resolvers[index] = Placeholder.unparsed(this.keys[index], profile.get(this.keys[index]));
        }
        return MINI_MESSAGE.deserialize(this.miniMessage, resolvers);
    }

    private Component replaceText(Profile profile) {
        this.current = profile;
        return this.parsed.replaceText(this.replacement);
    }

    private Profile nextProfile() {
        return PROFILES[this.next++ & PROFILES.length - 1];
    }

    private static String plain(Component component) {
        final StringBuilder builder = new StringBuilder();
        appendPlain(builder, component);
        return builder.toString();
    }

    private static void appendPlain(StringBuilder builder, Component component) {
        if (component instanceof TextComponent text) builder.append(text.content());
        for (final Component child : component.children()) appendPlain(builder, child);
    }
}
