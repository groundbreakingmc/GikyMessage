# Escaping and quotes

**English** · [Русский](ru/escapes.md) · [← Documentation](README.md)

A few characters have a job in the format: `[` and `]` with `(` right after them make
[segments](segments.md), `{` and `}` make [placeholders](placeholders.md). Brackets without `(`
after them are plain text and need nothing:

```text
&8[&6VIP&8] &f{player}&7: &fHi!
```

![\[VIP\] Steve: Hi! with visible square brackets](images/en/esc-brackets.svg)

Where a character would do its job, put a backslash in front to show it as text:

| You write | You get |
|---|---|
| `\[` and `\]` | `[` and `]` where they would make a segment, as in `\[1\](see the rules)` |
| `\(` and `\)` | `(` and `)`; right after `]`, `\(` keeps the brackets text too: `[1]\(see the rules)` |
| `\{` and `\}` | `{` and `}` |
| `\\|` | `\|` inside a segment with a [condition](conditions.md#otherwise-), where `\|` alone would split it |
| `\\` | `\` |
| `\&`, `\#` and `\$` | `&`, `#` and `$` where they would start a [color or shadow code](colors.md) |
| `\n` | A line break |

The same escapes work in action values, see [below](#inside-actions).

## Line breaks

`\n` starts a new line, which is handy for multi-line announcements and tooltips:

```text
&6&lSkyCraft&r\n&7Welcome back, &f{player}&7!\n&7Type &e/help &7to get started.
```

![A three-line welcome message](images/en/esc-newline.svg)

## What happens without a backslash

- Brackets are text unless `(` follows the `]`: `[VIP]`, `:-[` and `a ] b` show as written. Text in
  brackets right before `(` reads as a segment: `[1](see the rules)` stops the message from loading
  with an error about the unknown action `see the rules`. Write `\[1\](see the rules)` or
  `[1]\(see the rules)`.
- `{` without a matching `}` is ordinary text.
- `&`, `#` and `$` followed by something that isn't a code stay as they are: `Tom & Jerry`, `#1`,
  `$5`.
- Where they would start a code, they need the backslash: `R&D` loses its `&D`, which is the code of
  a color, and `$100000` is read as a shadow. Write `R\&D` and `\$100000`.

## Inside actions

[Action](segments.md) values take the same escapes as text, with or without quotes: `\{` is a brace
rather than a placeholder, `\\` a backslash and `\n` a line break. A backslash also turns the signs
that the action list reads into part of the value: `\,`, `\(`, `\)`, `\"` and `\'` don't end the
value or the list, aren't paired and don't open quotes. In a [condition](conditions.md), `\=`, `\!`,
`\<` and `\>` are text rather than a comparison: `if:{answer}==a\=b`.

```text
[&e[Hi]](run:/tellraw @a \{"text":"Hi"})
[&7:(](show:Sad :\))
```

Any other backslash stays as written, so `run:/say C:\Users` needs nothing. Since `\n` is a line
break in every value, write `\\n` for the two characters `\n`, as in the JSON of `/tellraw`:
`run:/tellraw @a \{"text":"Line one\\nLine two"}`.

The text of `show:` is a format string of its own, so its escapes work as in any text, and nothing
needs to be doubled: `show:&7R\&D` shows `R&D`. An action without a value, as in
`[play.example.com](copy)`, takes the text as the player reads it, so `[a\{b}](copy)` copies `a{b}`.

### Quotes

A comma separates actions, so a value that contains commas is easier to write in quotes, `"…"` or
`'…'`, than with `\,` before each of them:

```text
[&e[?]](show:"&6Rules\n&71. Be nice, no spam, no ads\n&72. No cheats")
```

Inside quotes commas and parentheses are part of the value, the other escapes work as without
quotes, and spaces at the ends are kept. Only the quote itself needs a backslash there: `\"` or
`\'`.

A quote opens quotes only as the first character of a value, so `show:He said "hi"` needs none.
When a value needs quotes, take the kind it doesn't contain, and no backslash is needed:
`show:"It's free, try it"`. In a YAML file take `"…"`, see [below](#quotes-inside-actions).

## YAML: use single quotes

Most plugins keep messages in YAML files, and YAML has quoting rules of its own. [Single
quotes](https://yaml.org/spec/1.2.2/#732-single-quoted-style) keep everything as written, so the
message reaches GikyMessage unchanged:

```yaml
price: '&7Price: &e\$100000 &7coins'
```

In **double** quotes YAML [handles backslashes
itself](https://yaml.org/spec/1.2.2/#57-escaped-characters), and `\$` stops the whole file from
loading with an error about an unknown escape character. If you have to use double quotes, double
every backslash: `"&7Price: &e\\$100000 &7coins"`.

Inside single quotes, an apostrophe is written twice:

```yaml
vote: '&7Don''t forget to vote today!'
```

### Without quotes

Without quotes YAML reads some characters itself, and a message that starts with them breaks,
sometimes silently. Checked with [SnakeYAML](https://bitbucket.org/snakeyaml/snakeyaml), which
Bukkit and Paper use:

| You write | YAML reads |
|---|---|
| `msg: [VIP](show:Hi)` or `msg: {player} joined` | A [list or a map](https://yaml.org/spec/1.2.2/#74-flow-collection-styles): the file doesn't load |
| `msg: &aHello` | An [anchor](https://yaml.org/spec/1.2.2/#3222-anchors-and-aliases) named `aHello`: the message is empty, with no error |
| `msg: Hi #ff0000Red` | A [comment](https://yaml.org/spec/1.2.2/#66-comments) after the space: the message is `Hi`, with no error |
| `msg: Hi: there` | A map inside the value: the file doesn't load |

In single quotes all of them are read as written, so put every message in single quotes, even one
that would work without them.

### Quotes inside actions

A message in YAML single quotes reads best with [quoted action values](#quotes) in double quotes:
YAML leaves `"` alone there, and the value needs no backslashes. An apostrophe in the value is
written twice, as everywhere in the message:

```yaml
rules: '[&e[?]](show:"&7Be nice, no spam. Don''t cheat.")'
```

A double quote inside such a value, as in `show:"He said \"hi\", then left"`, needs one backslash,
the same as outside YAML. The YAML quotes never add more. Only YAML double quotes would, since there
YAML takes a backslash for itself, and `\"` turns into `\\\"`:

```yaml
good: '[Steve](show:He said "hi")'
bad: "[Steve](show:\"He said \\\"hi\\\"\")"
```

Both show the same tooltip.

---

[← Transforms](transforms.md) · [Documentation](README.md) · [Recipes →](recipes.md)
