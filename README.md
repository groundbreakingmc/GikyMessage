<div align="center">

# GikyMessage

**Compile once. Render forever.**

Write rich Minecraft messages — colors, gradients, clickable buttons, hover cards — as short strings
that stay readable in a config file. GikyMessage turns them into
[Adventure](https://docs.papermc.io/adventure/text/) components, fast.

[![JitPack](https://jitpack.io/v/groundbreakingmc/GikyMessage.svg)](https://jitpack.io/#groundbreakingmc/GikyMessage)
[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](#installation)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

**English** · [Русский](README_RU.md)

</div>

<p align="center">
  <img src="wiki/images/en/hero.svg" alt="The three messages in Minecraft chat: a clan tag and a player name with a hover card, a teleport request with Accept and Deny buttons, and a SALE banner in a red-to-orange gradient">
</p>

All it takes is three lines in a plugin's config:

```yaml
# messages.yml of a plugin that uses GikyMessage
chat: '[&8[&6{clan}&8] ](if)[&f{player}](show:&7Rank: &6{rank}\n&7Kills: &f{kills}, suggest:/msg {player} )&7: &f{message}'
tpa: '&e{player} wants to teleport to you. [&a[Accept]](run:/tpaccept {player}, show:&aClick to accept) [&c[Deny]](run:/tpdeny {player})'
sale: '[&lSALE](style:#ff5555-#ffaa00) &7— &f30% off everything until Sunday!'
```

## Why GikyMessage

- **Readable in a config.** The `&` codes everyone knows, plus `[text](action)` for parts that react
  to clicks and hovers. There are no closing tags to forget.
- **Safe with player input.** Values in `{placeholders}` are inserted as plain text. A nickname like
  `&kTroll`, or a chat message that contains `[click](run:/op me)`, can't change your formatting.
- **Fast.** A template is parsed once, when your plugin loads. Sending a message only fills in the
  values, and a [binding](wiki/java-api.md#the-same-player-again-and-again-bind) skips even that
  work while nothing has changed. [The numbers](#performance).
- **Mistakes are loud.** A misspelled action, an invalid value or a condition that could never change
  stops the message from loading, and the error points at the place, before any player sees it.
- **Plain Adventure.** The result is an ordinary Adventure `Component`, so it works on Paper,
  Velocity and [any other platform](https://docs.papermc.io/adventure/platform/) that uses
  Adventure.

## Where to start

| You are… | Read |
|---|---|
| Writing messages for a server | [Quick start: your first message in 5 minutes](wiki/quick-start.md), then keep the [cheat sheet](wiki/cheatsheet.md) at hand |
| Building a plugin | [Installation](#installation) below, then the [Java API guide](wiki/java-api.md) |
| Looking at a message that doesn't work | [Troubleshooting](wiki/troubleshooting.md) |
| Asking an AI assistant to write messages or convert them | [`llms.txt`](llms.txt): the whole format and the rules for converting MiniMessage and `&` codes, in one file |

> [!TIP]
> **Moving from MiniMessage?** Send your AI assistant the file [`llms.txt`](llms.txt) or its link,
> `https://raw.githubusercontent.com/groundbreakingmc/GikyMessage/main/llms.txt`, paste your
> messages and ask: *"Convert these to GikyMessage."*

## The format at a glance

| You write | Players see |
|---|---|
| `&aGreen &#ff8800orange &lbold` | <img src="wiki/images/en/glance-colors.svg" alt="Green, orange and bold text"> |
| `&7Hello, &f{player}&7!` | <img src="wiki/images/en/glance-placeholder.svg" alt="Hello, Steve!"> |
| `[&a[Spawn]](run:/spawn, show:&7Teleport to spawn)` | <img src="wiki/images/en/glance-click.svg" alt="A green [Spawn] button with a tooltip"> |
| `[Skyblock Season 3](style:#55ffff-#5555ff)` | <img src="wiki/images/en/glance-gradient.svg" alt="Text that fades from aqua to blue"> |
| `[&6{clan} ](if)&f{player}` | <img src="wiki/images/en/glance-condition.svg" alt="The clan tag is shown only for a player who has a clan"> |
| `&7Balance: &e[{balance}](transform:compact)` | <img src="wiki/images/en/glance-transform.svg" alt="Balance: 1.2M"> |

Each line links to the full story: [colors](wiki/colors.md), [placeholders](wiki/placeholders.md),
[segments](wiki/segments.md), [gradients](wiki/gradients.md), [conditions](wiki/conditions.md),
[transforms](wiki/transforms.md).

## Installation

GikyMessage needs **Java 21** and the **Adventure API**. Paper, Velocity and other Adventure
platforms already ship Adventure, so you declare it as `compileOnly` and don't bundle it.

The library comes from [JitPack](https://jitpack.io/#groundbreakingmc/GikyMessage). Put the latest
version from this badge in place of `VERSION`:
[![JitPack](https://jitpack.io/v/groundbreakingmc/GikyMessage.svg)](https://jitpack.io/#groundbreakingmc/GikyMessage)

<details open>
<summary><b>Gradle (Kotlin DSL)</b></summary>

```kotlin
repositories {
    maven("https://jitpack.io")
}

dependencies {
    implementation("com.github.groundbreakingmc:GikyMessage:VERSION")
    compileOnly("net.kyori:adventure-api:5.2.0") // or your platform's API, which includes it
}
```

</details>

<details>
<summary><b>Gradle (Groovy DSL)</b></summary>

```groovy
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.groundbreakingmc:GikyMessage:VERSION'
    compileOnly 'net.kyori:adventure-api:5.2.0'
}
```

</details>

<details>
<summary><b>Maven</b></summary>

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.groundbreakingmc</groupId>
        <artifactId>GikyMessage</artifactId>
        <version>VERSION</version>
    </dependency>
    <dependency>
        <groupId>net.kyori</groupId>
        <artifactId>adventure-api</artifactId>
        <version>5.2.0</version>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

</details>

> [!IMPORTANT]
> GikyMessage is a library, not a server plugin: it goes **inside** your plugin's jar. Bundle it
> with the [Shadow plugin](https://gradleup.com/shadow/) (`com.gradleup.shadow`) and [relocate
> it](https://gradleup.com/shadow/configuration/relocation/), so that two plugins with different
> GikyMessage versions don't collide:
>
> ```kotlin
> tasks.shadowJar {
>     relocate("com.github.groundbreakingmc.gikymessage", "com.example.myplugin.libs.gikymessage")
> }
> ```

It is built against Adventure 5.2.0 and also runs on older Adventure versions. A few features need a
newer one; see [version requirements](wiki/java-api.md#version-requirements).

## Java in 30 seconds

```yaml
# config.yml
join: '&8[&a+&8] &7{player} joined the server'
```

```java
public final class WelcomePlugin extends JavaPlugin implements Listener {

    private Text<Player> joinMessage;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // Parse the template once, when the plugin starts.
        joinMessage = Text.of(getConfig().getString("join"), key -> switch (key) {
            case "player" -> (player, value) -> value.text(player.getName());
            default -> null; // unknown placeholders stay visible as {key}
        });
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // Each join only fills in the value.
        event.joinMessage(joinMessage.render(event.getPlayer()));
    }
}
```

![\[+\] Steve joined the server](wiki/images/en/readme-join.svg)

The [Java API guide](wiki/java-api.md) covers the rest: other value types, formatted prefixes,
bindings for scoreboards and action bars, threads and errors.

## Performance

The benchmark takes one join message with a button that has a click and a hover, with 1, 3 or 5
values, in GikyMessage and in [MiniMessage](https://docs.papermc.io/adventure/minimessage/). The
times are the average for one message on one thread; less is better.

**Compiling** a message, with `Text.of` and `MiniMessage.deserialize`:

| Values | GikyMessage | MiniMessage |
|---|---|---|
| 1 | 1.3 µs | 17 µs |
| 3 | 1.7 µs | 21 µs |
| 5 | 1.8 µs | 27 µs |

**Rendering** a compiled message with the values of a player. MiniMessage is measured in the two
ways plugins use it: parsing the message once and putting the values in with `replaceText`, and
parsing it on every send with the values as placeholders.

| Values | GikyMessage | MiniMessage, `replaceText` | MiniMessage, parsing on every send |
|---|---|---|---|
| 1 | 84 ns | 480 ns | 18 µs |
| 3 | 140 ns | 780 ns | 22 µs |
| 5 | 190 ns | 1.1 µs | 29 µs |

A render allocates 270–540 bytes in GikyMessage, 3–6.6 KB with `replaceText` and 38–61 KB when the
message is parsed on every send.

Done right, a plugin compiles its messages only when it starts or reloads, while rendering runs on
every send: its numbers are the ones a running server feels.

Measured with JMH 1.37 on Temurin 21.0.12 and Adventure 5.2.0, in a virtual machine with 3 cores of
an AMD Ryzen 9 7950X3D. The benchmark is in [`src/jmh`](src/jmh/java/com/github/groundbreakingmc/gikymessage/benchmark/MessageBenchmark.java): run it
with `./gradlew jmh`, and add `--args="-prof gc"` to measure memory as well.

## Documentation

| | |
|---|---|
| **Learn** | [Quick start](wiki/quick-start.md) · [Cheat sheet](wiki/cheatsheet.md) |
| **Format** | [Colors and styles](wiki/colors.md) · [Placeholders](wiki/placeholders.md) · [Segments](wiki/segments.md) · [Gradients](wiki/gradients.md) · [Conditions](wiki/conditions.md) · [Translations](wiki/translations.md) · [Transforms](wiki/transforms.md) · [Escaping](wiki/escapes.md) |
| **Practice** | [Recipes](wiki/recipes.md) · [Troubleshooting](wiki/troubleshooting.md) |
| **Develop** | [Java API](wiki/java-api.md) |
| **For AI** | [llms.txt](llms.txt): the format and the MiniMessage conversion rules in one file for AI assistants |

## License

[Apache License 2.0](LICENSE)
