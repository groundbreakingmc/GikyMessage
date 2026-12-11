# Troubleshooting

**English** · [Русский](ru/troubleshooting.md) · [← Documentation](README.md)

Find the symptom, then the cause and the fix.

- **Formatting:** [a style or shadow disappears after a
  color](#a-style-or-a-shadow-disappears-after-a-color) · [a hex color
  shows up as text](#a-hex-color-shows-up-as-text) · [a gradient doesn't
  appear](#a-gradient-doesnt-appear) · [a custom shadow isn't
  visible](#a-custom-shadow-isnt-visible)
- **Text:** [`{player}` instead of the name](#the-message-shows-player-instead-of-the-name) ·
  [text in brackets is an error](#text-in-brackets-is-an-error) · [a number or a price
  disappears](#a-number-or-a-price-disappears) · [`&c` in a value isn't a
  color](#c-in-a-value-shows-up-as-text) · [an extra
  space](#theres-an-extra-space-when-a-value-is-empty) · [a number comparison never
  holds](#a-number-comparison-never-holds)
- **Actions:** [a tooltip stops in the middle](#a-tooltip-stops-in-the-middle) · [nothing happens on
  click](#nothing-happens-on-click) · [a head isn't shown](#a-player-head-isnt-shown)
- **Loading:** [YAML errors](#the-config-doesnt-load-yaml-error) · [a message is empty or cut
  short](#a-message-is-empty-or-cut-short) ·
  [`TextFormatException`](#the-plugin-reports-textformatexception)

---

### A style or a shadow disappears after a color

**Cause:** a color code ends bold, italic, every other style and the custom shadow. In
`&l&6SkyCraft` the `&6` ends the bold before any text.

**Fix:** write the color first and the style or shadow after it: `&6&lSkyCraft`,
`&f$#ff5555SkyCraft`. [More](colors.md#turning-a-style-off).

### A hex color shows up as text

**Cause:** a hex code needs exactly six digits. Shorter ones such as `&#f80` aren't codes and stay
as text.

**Fix:** write all six digits: `&#ff8800`. [More](colors.md#any-color-hex-codes).

### A gradient doesn't appear

**Cause:** the letters have colors of their own: `style:` keeps them. Or the colors come from a
placeholder whose value isn't a valid list: it has fewer than two colors, a short hex code such as
`#f55`, or spaces around `-`. A list written in the message itself is checked when it loads.

**Fix:** join full colors with `-`: `style:#ff5555-#5555ff` or `style:c-9`. To color every letter,
use `force-style:`. [More](gradients.md#choosing-colors).

### A custom shadow isn't visible

**Cause:** the player's game is older than 1.21.4, the shadow code doesn't have exactly six
digits, or a color code comes after the shadow code and ends it.

**Fix:** write six digits after `$#`, and the transparency after a colon: `$#000000:80`. Put the
shadow after the color: `&f$#000000:80Text`, not `$#000000:80&fText`.
[More](colors.md#text-shadow).

---

### The message shows `{player}` instead of the name

**Cause:** the plugin doesn't provide a placeholder with exactly this name. Names are
case-sensitive, so `{Player}` isn't `{player}`.

**Fix:** check the spelling against the plugin's list of placeholders. The literal `{player}` is
there on purpose, so that typos are easy to see.

### Text in brackets is an error

**Cause:** brackets with `(` right after them make a segment, so in `[1](see the rules)` the words
`see the rules` are read as an action, and the message fails to load with `Unknown action`.

**Fix:** put a space before `(`, or escape the brackets: `\[1\](see the rules)`.
[More](escapes.md).

### A number or a price disappears

**Cause:** `#` or `$` followed by six digits (or letters from `a` to `f`) is a color or shadow code,
so `#123456` and `$100000` are read as codes.

**Fix:** put a backslash in front: `\#123456`, `\$100000`. [More](escapes.md).

### `&c` in a value shows up as text

**Cause:** values of placeholders are never read as formatting. That protects you from players who
put codes into their nicknames or messages.

**Fix:** nothing to change in the message. If a value is supposed to be colored, like a rank prefix,
the plugin has to pass it as formatted text ([for
developers](placeholders.md#formatted-values-such-as-prefixes)).

### There's an extra space when a value is empty

**Cause:** `{clan} {player}` keeps the space even when `{clan}` is empty.

**Fix:** hide the value together with its space: `[{clan} ](if:{clan}){player}`.
[More](conditions.md).

### A number comparison never holds

**Cause:** one side isn't a plain number: it's empty, or written as `1,000`, `1.2K` or `10%`.

**Fix:** make the plugin report the bare number, for example with `value.number(…)`.
[More](conditions.md#numbers----).

---

### A tooltip stops in the middle

**Cause:** a comma inside the parentheses separates actions, so `show:&7Click here, then read`
becomes the tooltip "Click here". A closing parenthesis in the text ends the whole list in the same
way.

**Fix:** put the text in quotes, `show:"&7Click here, then read"`, write a backslash before the
comma, `\,`, or write it without one. [More](segments.md#tooltips-show).

### A command or a copied text has a line break, or lost a backslash

**Cause:** action values take the same escapes as text: `\n` is a line break, `\\` is one
backslash and `\{` is a brace.

**Fix:** write `\\n` for the two characters `\n`, as in the JSON of `/tellraw`, and `\\\\` for two
backslashes. A backslash before any other character stays: `run:/say C:\Users`.
[More](escapes.md#inside-actions).

### Nothing happens on click

Check these in order:

1. **Permission.** `run:` runs the command as the player, who needs permission for it.
2. **The link.** A link without a scheme opens over `https://`. A fixed link that isn't a valid
   address stops the message from loading; a link from a placeholder that isn't valid is simply left
   out.
3. **A comma.** `run:/say Hello, world` ends at the comma. Put such values in quotes:
   `run:"/say Hello, world"`.

### A player head isn't shown

**Cause:** heads need Minecraft 1.21.9 or newer on the player's side, and the value must name a
head: a name a player could have (at most 16 characters, without spaces or non-Latin letters), a
UUID, a skin texture or a textures value. For other values the segment shows its text instead.

**Fix:** check the client version and the value. [More](segments.md#what-head-takes).

If the head shows a default skin or someone else's, the head is given by name, and the skin set on
the server, for example by SkinsRestorer, isn't used: the plugin has to give the head itself
([Java API](java-api.md#player-skins)).

---

### The config doesn't load: YAML error

**Cause:** the message is in double quotes, where YAML reads `\` as the start of [its own
escapes](https://yaml.org/spec/1.2.2/#57-escaped-characters) and doesn't accept `\$`; or an
apostrophe ends a [single-quoted](https://yaml.org/spec/1.2.2/#732-single-quoted-style) message
early; or the message has no quotes and starts with `[` or `{`, which YAML reads as a list or a map.

**Fix:** use single quotes and write apostrophes twice: `'&7Don''t pay \$100000'`.
[More](escapes.md#yaml-use-single-quotes).

### A message is empty or cut short

**Cause:** the message has no quotes in YAML. A message that starts with `&`, such as `&aHello`, is
read as a YAML [anchor](https://yaml.org/spec/1.2.2/#3222-anchors-and-aliases) and comes out empty;
` #` starts a YAML [comment](https://yaml.org/spec/1.2.2/#66-comments), so `Hi #ff0000Red` comes
out as `Hi`. YAML reports neither.

**Fix:** put the message in single quotes: `'&aHello'`, `'Hi #ff0000Red'`.
[More](escapes.md#without-quotes).

### The plugin reports `TextFormatException`

GikyMessage refuses to load a message with a mistake in it. The error names the mistake on its
first line, and the two lines under it show the message around it with `^` under the place:

```text
Unknown action: gradient
	&7Welcome to [&lSkyCraft](gradient:#55ffff-#5555ff)!
	                          ^
```

What the first line means:

| Message contains | Meaning |
|---|---|
| `Unknown action` | An action name is misspelled, such as `RUN:` or `tooltip:`, or text in brackets stands right before `(` |
| `needs a value`, `has an empty value` | An action without a value that needs one, such as `show`, or an empty one: `show:`, `font:""` |
| `is given twice`, `has one click action`, `shows one of` | An action is repeated, or two click actions (`run`, `url`, …) or two of `head`, `flat-head`, `sprite` and `lang` meet in one segment |
| `names the atlas of a sprite` | `atlas:` stands in a segment without `sprite:` |
| `Invalid … value`, `Invalid page`, `Invalid phase` | A fixed style, page number or phase isn't valid, for example `style:#f00-#00f` |
| `Unknown transform step`, `Invalid transform limit` | A step of `transform:` is misspelled, or `max:` isn't a number above zero |
| `needs ==`, `joined with \|\|`, `Values joined with \|` | A single `=` or `\|` in a condition, or a list of values after `<`, `>`, `<=` or `>=` |
| `shows one of two branches` | A segment with a condition has more than one `\|`; join more cases with `else-if` and `else` |
| `goes right after a segment`, `one link of a chain` | `else-if` or `else` doesn't follow a segment with `if`, `unless` or `else-if` right away, follows `else` or a segment with `[A\|B]` branches, or two of `if`, `else-if` and `else` share a segment |
| `else action takes no` | `else` has a value or `unless`; write `else-if:…` instead |
| `has no branches of its own` | A segment with `else-if` has a `\|`; write `\\|` for one that is text |
| `The if action without a value` | `if` or `else-if` alone stands in a segment without placeholders |
| `never changes`, `always holds` | A part of a condition reads no placeholder, such as `if:vip` or `admin` in `if:{group}==vip \|\| admin` (write `{group}==vip\|admin`), or has text next to its placeholder: `if:Clan {clan}` |
| `action list of a segment is not closed`, `closing quote` | A `)` or a quote is missing, or text follows a closing quote |
| `Invalid click value` | A fixed link or page number isn't valid, for example `url:example com` or `page:0` |
| `Invalid head` | A fixed value of `head:` or `flat-head:` names no head, such as `head:Steve Jobs` |
| `Invalid font key`, `Invalid sprite key`, `Invalid atlas key` | A key has upper-case letters, spaces or other characters that keys can't have |
| `… need Adventure 4.xx or newer` | The server's Adventure is too old for a feature the message uses |

Fix the part of the message it names, or update the server.

Only what the message itself says is checked. A value from a placeholder never stops a message: a
color, a link or a head from a placeholder that isn't valid is left out, and the rest is shown.
