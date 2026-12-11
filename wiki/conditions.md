# Conditions

**English** · [Русский](ru/conditions.md) · [← Documentation](README.md)

Conditions show a [segment](segments.md) only in some cases: a clan tag only for players in a clan,
a VIP badge only for VIPs, "online" or "offline" depending on the status.

```text
[&8[&6{clan}&8] ](if)&f{player}
```

![With a clan the tag \[Knights\] is shown before the name; without a clan only the name is
shown](images/en/cond-intro.svg)

## Show or hide: `if` and `unless`

`if:{value}` shows the segment while the value has some text. `unless:{value}` does the opposite and
shows it while the value is empty:

```text
[&8[&6{clan}&8] ](if:{clan})&f{player}
&f{player}[ &7(no clan)](unless:{clan})
```

| `{clan}` | First line | Second line |
|---|---|---|
| `Knights` | `[Knights] Steve` | `Steve` |
| *(empty)* | `Steve` | `Steve (no clan)` |

A value made only of spaces counts as empty. A hidden segment leaves nothing behind, so keep the
spaces that belong to it **inside** the brackets, as in `[… ](if:…)` above; otherwise an empty clan
leaves a stray space before the name.

### `if` alone

`if` without a value shows the segment while every placeholder inside it has text. It saves writing
the placeholder twice:

```text
[&8[&6{clan}&8] ](if)&f{player}
[&7{city}, {country}](if)
```

The second line is shown only when both `{city}` and `{country}` are set. A segment without
placeholders has nothing to check, so `[VIP](if)` is an error.

> [!WARNING]
> In a segment with `if`, `|` splits the text into two [branches](#otherwise-), and `if` alone
> checks only the first one: `[&7{kills} | {deaths}](if)` shows just the kills. Write `\|` for a
> `|` that is text: `[&7{kills} \| {deaths}](if)`.

## Compare: `==` and `!=`

A condition can compare two values, or a value with fixed text:

```text
[&6[VIP] ](if:{group}==vip)&f{player}
[&7(away) ](if:{status}!=online)&f{player}
```

![A \[VIP\] badge only for the vip group, and (away) for a player whose status isn't
online](images/en/cond-compare.svg)

Spaces around the values don't matter. Upper and lower case do: `VIP` isn't the same as `vip`. Two
numbers are compared by value, so `10.0` equals `10`.

## Several values: `==a|b`

After `==` and `!=` you can list several values joined by `|`. `==` holds when the value is any of
them, `!=` when it is none of them:

```text
[&c[Staff] ](if:{group}==owner|admin|mod)&f{player}
[&7[Player] ](if:{group}!=owner|admin|mod)&f{player}
```

Spaces around `|` don't matter. A list only goes after `==` or `!=`: `{level}>=10|20` is an error.
To compare with a value that holds a `|`, write `\|`: `if:{tag}==a\|b`.

## Otherwise: `|`

Inside a segment with a condition, `|` splits the text into branches. The first branch is shown when
the condition holds, the second one otherwise:

```text
&f{friend} [&aonline|&7offline](if:{status}==online)
```

![Alex online in green, Steve offline in gray](images/en/cond-else.svg)

Such a segment has exactly two branches: `[A|B|C](if:…)` is an error. For more cases, use
[`else-if` and `else`](#more-cases-else-if-and-else).

`if` without a value checks the placeholders of the first branch:

```text
[&6{clan}|&7no clan](if)
```

With both `if` and `unless`, the first branch is shown while both hold, as in a segment without
branches. The other actions of the segment apply to whichever branch is shown, so
`[A|B](if:{x}, run:/cmd)` runs `/cmd` in both cases.

## More cases: `else-if` and `else`

To choose among more than two texts, put the cases in segments one after another: the first with
`if` or `unless`, the next ones with `else-if:…`, and the last one, if you need it, with `else`:

```text
[&4Owner](if:{group}==owner)[&cAdmin](else-if:{group}==admin)[&9Moderator](else-if:{group}==mod)[&7Player](else) &f{player}
```

![Owner, Admin, Moderator and Player shown for four different groups](images/en/cond-ranks.svg)

The first segment whose condition holds is shown, and the rest are skipped. `else` is shown when
none of them holds; without it, nothing is shown then. Lists of values work here as well:
`[&cStaff](if:{group}==owner|admin)[&6VIP](else-if:{group}==vip|mvp)[&7Player](else)`.

- `else-if` and `else` go right after a segment with `if`, `unless` or `else-if`, with no text,
  spaces or placeholders between them; codes are fine: `[A](if:{x})&7[B](else)`. Nothing continues
  a chain after `else`.
- A segment has at most one of `if`, `else-if` and `else`. `else-if` can be combined with `unless`, and
  then both must hold; `else` takes no value and no `unless`: write `else-if` instead.
- `else-if` without a value checks the placeholders of its own segment, as `if` alone does.
- A segment with `[A|B]` branches already has its "otherwise", so `else-if` and `else` can't follow
  it, and a segment with `else-if` can't have branches.
- Each segment of a chain has its own actions: `[A](if:{x}, run:/a)[B](else, run:/b)`.

## Numbers: `<`, `>`, `<=`, `>=`

These compare numbers, so a message can react to a ping, a level or a balance:

```text
&7Ping: [&a{ping} ms](if:{ping}<100)[&e{ping} ms](else-if:{ping}<250)[&c{ping} ms](else)
```

![The ping in green below 100 ms, in yellow below 250 ms and in red above
that](images/en/cond-numbers.svg)

A number can have a minus and a decimal point: `-5`, `2.5`. When a side isn't a number, for example
an empty value or `1,000`, the comparison doesn't hold.

## Combining conditions: `&&` and `||`

`&&` means "and", `||` means "or":

```text
[&6[VIP] ](if:{vip} || {group}==mvp)&f{player}
[&a[Claim]](if:{level}>=10 && {claimed}!=yes, run:/reward claim)
```

`&&` binds tighter, so `{a} || {b} && {c}` means "a, or both b and c". There are no parentheses; for
more complex logic, put a segment inside a segment.

`unless` turns the whole condition around, and `if` and `unless` in one segment must both hold:

| You want | Write |
|---|---|
| A **and** B | `if:{a} && {b}` |
| A **or** B | `if:{a} \|\| {b}` |
| **Not** A | `unless:{a}` |
| A **and not** B | `if:{a}, unless:{b}` |
| **Neither** A **nor** B | `unless:{a} \|\| {b}` |

For example, a VIP badge that disappears while the player is vanished:

```text
[&6[VIP] ](if:{vip}, unless:{vanished})&f{player}
```

A segment has at most one `if` and one `unless`: `[…](if:{a}, if:{b})` is an error. Join them with
`&&` instead.

## Writing rules

- In a segment without a condition, `|` is ordinary text. In a segment with one, write `\|` for a
  `|` that shouldn't split it, and in a segment with `else-if` for every `|`.
- Every part of a condition reads a placeholder, or the message doesn't load: `[x](if:yes)` and
  `[x](if:a==b)` would never change. A frequent slip is `if:{group}==vip || admin`, where `admin`
  alone reads nothing; write `if:{group}==vip|admin`. Text next to a placeholder, as in
  `if:Clan {clan}`, is an error too, since that text always makes the condition hold.
- A placeholder that the plugin doesn't know stays `{name}`, which is text, so `if:{unknown}` always
  holds.
- Operators are read from the message, never from values: a value like `x || y` is just text.
- Equality takes two signs, `==`. A single `=` is an error, and so is a single `|` outside a list of
  values: conditions are joined with `||`.

## For developers

Conditions look at the reported values:

- empty text, spaces only, and components that hold only formatting count as empty;
- numbers always count as text, `0` included;
- a missing value renders as `{key}` and therefore counts as text;
- comparisons use the plain text of both sides, so a component `Component.text("5")` equals the
  number `5`;
- `<`, `>`, `<=` and `>=` work with numbers reported in any way: `value.number(42)`,
  `value.text("2.5")` or a component.

---

[← Gradients](gradients.md) · [Documentation](README.md) · [Translations →](translations.md)
