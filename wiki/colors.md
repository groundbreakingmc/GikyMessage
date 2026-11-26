# Colors and styles

**English** · [Русский](ru/colors.md) · [← Documentation](README.md)

Put `&` and a code in front of the text. A **color** lasts until the next color; a **style** such as
bold lasts until `&r`.

```text
&aGreen text, &6then gold, &#ff55ffthen any color you like
```

![Green, gold and pink text](images/en/colors-intro.svg)

**On this page:** [the 16 colors](#the-16-colors) · [hex colors](#any-color-hex-codes) ·
[styles](#styles) · [turning a style off](#turning-a-style-off) · [text shadow](#text-shadow) ·
[color as an action](#coloring-one-part-style)

## The 16 colors

![The 16 Minecraft colors with their codes and names](images/en/colors-palette.svg)

| Code | Name | Code | Name |
|---|---|---|---|
| `&0` | `black` | `&8` | `dark_gray` |
| `&1` | `dark_blue` | `&9` | `blue` |
| `&2` | `dark_green` | `&a` | `green` |
| `&3` | `dark_aqua` | `&b` | `aqua` |
| `&4` | `dark_red` | `&c` | `red` |
| `&5` | `dark_purple` | `&d` | `light_purple` |
| `&6` | `gold` | `&e` | `yellow` |
| `&7` | `gray` | `&f` | `white` |

You need the names for the [`style` action](#coloring-one-part-style). Codes also work in
upper case: `&A` is the same as `&a`.

## Any color: hex codes

`&#` followed by six hex digits gives any color. The `&` is optional, so `#ff8800` is the same
code:

```text
&#ff8800Orange &#00aaffsky blue #ff66ccpink
```

![Orange, sky blue and pink text](images/en/colors-hex.svg)

A code is always exactly six digits, so the text after it can start with any character:
`&#ff8800Bad` is the word "Bad" in orange. Shorter codes such as `&#f80` aren't codes and stay as
text.

A `#` followed by six digits or letters from `a` to `f` is a color even where you mean it as text,
for example in a ticket number. Put a backslash in front to show it: `\#123456`.

## Styles

| Code | Style |
|---|---|
| `&l` | **Bold** |
| `&o` | *Italic* |
| `&n` | Underlined |
| `&m` | ~~Strikethrough~~ |
| `&k` | Obfuscated: random characters that keep changing |
| `&r` | Reset: plain text again, without color or style |

```text
&lBold&r &oItalic&r &nUnderlined&r &mStrikethrough&r &kObfuscated
```

![Bold, italic, underlined, strikethrough and obfuscated text](images/en/colors-styles.svg)

Styles add up: `&l&n` is bold and underlined. Write the color first and the styles after it: a color
code ends styles, so `&c&l` gives bold red, while `&l&c` gives plain red.

## Turning a style off

A color code ends bold, italic and every other style, as [classic `§`
codes](https://minecraft.wiki/w/Formatting_codes#Java_Edition) do. That's true for `&0`–`&f`,
`&#rrggbb` and a bare `#rrggbb`: the text after them is regular, in the new color. To end a style
without a new color, use `&r`, or keep the style inside a segment without actions, `[…]()`:

```text
&f&lSkyCraft &7— survival server
&f&lSkyCraft&r &7— survival server
[&f&lSkyCraft]() &7— survival server
```

![All three lines look the same: only SkyCraft is bold](images/en/colors-reset.svg)

In the first line `&7` ends the bold. In the second `&r` ends it and resets the text to plain white,
then `&7` makes it gray. The third one keeps the style inside the segment: after `]()` the text
continues in the color and style it had before `[`. That's handy when the text after the styled part
has no color code of its own, as in `&a[&lSkyCraft]() welcomes you`. Brackets without `()` are just
text.

## Text shadow

Minecraft draws a darker copy of the text under it. `$#` and six hex digits set the color of that
shadow. The `#` is optional here, so `$ff5555` is the same code:

```text
&f$#ff5555Red shadow   &f$#5555ff:80Half-transparent blue   &f$#000000:00No shadow
```

![White text with a red shadow, a half-transparent blue shadow and no
shadow](images/en/colors-shadow.svg)

| You write | Shadow |
|---|---|
| `$#RRGGBB`, `$RRGGBB` | Fully visible, in that color |
| `$#RRGGBB:AA` | The two digits after the colon are transparency: `00` invisible, `80` half, `ff` fully visible |
| `$#000000:00` | No shadow at all |

Write the shadow after the color, like a style: a color code ends the custom shadow. So
`&f$#ff5555Text` is white with a red shadow, while `$#ff5555&fText` has the usual shadow. `&r` ends
it too.

A `$` followed by six digits is a shadow even where you mean a price. Put a backslash in front to
show it as text: `\$100000`.

> [!NOTE]
> Players see [custom shadows](https://minecraft.wiki/w/Text_component_format#Java_Edition) on
> Minecraft 1.21.4 and newer; older clients draw the usual shadow. The server needs Adventure 4.18
> or newer, otherwise the message fails to load with an error that says so.

## Coloring one part: `style`

[Segments](segments.md) can set the color and style of their text with the `style` action. The value
can come from a placeholder, for example a team color:

```text
[{player}](style:{team_color}) &7joined the game
```

![Steve in red and Alex in blue, depending on the team](images/en/colors-team.svg)

`style:` takes one or more values separated by spaces: a color in any form, such as `red`, `c`, `&c`,
`#ff5555` or `&#ff5555`, or a [gradient](gradients.md): colors joined by `-`, such as
`#ff5555-#5555ff`; the words `bold`, `italic`, `underlined`, `strikethrough`, `obfuscated` and
`reset`; `&` codes; and a [shadow](#text-shadow) written as in text, starting with `$`, such as
`$#000000:80`, `$#000000:00` for no shadow, or a [shadow gradient](gradients.md#shadow-gradients)
such as `$#000000-#333333`:

```text
[Event starts now!](style:gold)
[Event starts now!](style:"gold bold")
[Event starts now!](style:&6&l)
[Event starts now!](style:"gold $#000000:80")
```

`style:` only fills what the segment's own text leaves unset. It replaces the look the segment gets
from codes before it, but codes inside the segment and the colors of parts that placeholders insert,
such as a colored prefix or a highlighted mention, stay as they are:

```text
&7[{message}](style:gold)   the message is gold, not gray
&a[&bText](style:red)       Text stays aqua
```

A color code or `&r` inside the segment ends only the styles of codes, not the look of the action:
in `&l[&6VIP &f{player}](style:bold)` the name is white and still bold.

`reset` in `style:` resets the shadow as well. A fixed value that isn't valid stops the message from
loading with an error. A value from a placeholder may set anything a fixed one can: colors,
gradients, styles and shadows. If it's empty or isn't valid, the segment keeps the look it had
before it. Checking the value is up to the plugin that reports it: a chat plugin that lets players
pick their color checks the choice and tells the player what's wrong with it.

### Overriding everything: `force-style`

To give the whole segment one look no matter what's inside, use `force-style`. It takes the same
values as `style:` and overrides codes inside the segment and the parts that placeholders insert:

```text
[&bText](force-style:red)                       Text is red
[{prefix} {player}](force-style:"gray italic")  all gray and italic, the colored prefix too
```

`force-style:` wins over `style:`: `[Text](style:red, force-style:blue)` is blue. A forced
[gradient](gradients.md#colors-inside-the-segment) colors every letter, too.
`force-style:reset` also removes every shadow inside the segment.

Shadows in `style:` and `force-style:` need Adventure 4.18 or newer, like [shadow
codes](#text-shadow). Where the server has no shadow colors, a fixed shadow makes the message fail
to load with an error, and a shadow from a placeholder is left out while the rest of the style still
applies.

## For developers

A color placeholder is reported as text, in any of the forms above, a gradient included. It may
hold anything `style:` takes, so a shadow in it starts with `$`, as in `"red $#000000:80"`:

```java
case "team_color" -> (player, value) -> value.text(teamOf(player).colorCode()); // "&c", "red", "#ff5555"…
```

---

[← Quick start](quick-start.md) · [Documentation](README.md) · [Placeholders →](placeholders.md)
