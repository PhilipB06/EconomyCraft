# Translations

Show your mod's text in each player's own language, with the same language settings and overrides as EconomyCraft.

---

## Register your namespace

Call once when your mod starts:

```java
Translations.registerNamespace("examplemod", ExampleMod.class);
```

---

## Add language files

Put one file per language into your jar, e.g. `assets/examplemod/translations/de_de.json`:

```json
{
  "examplemod.bounty.placed": "Placed a bounty of %2$s on %1$s.",
  "examplemod.bounty.count.one": "%1$s bounty",
  "examplemod.bounty.count.other": "%1$s bounties"
}
```

- Keys must start with your namespace.
- Arguments are `%1$s`, `%2$s`, and `%%` is a percent sign.
- Always include `en_us`. It is used when a key is missing in another language.
- Use `translations/`, not `lang/`, so players who have your mod installed still get the server's text.

---

## Send text

```java
Translator t = Translations.of(player);
player.sendSystemMessage(t.tr("examplemod.bounty.placed", target.getName(), amount));
```

- `Translations.of(player)` or `Translations.of(source)` for a player or a command sender.
- `Translations.serverDefault()` for text that isn't for one player, like webhooks or the console.
- `Translations.itemName(stack)` for an item name in the player's language.
- `t.string(...)` when you need a `String` instead of a `Component`.

---

## Plurals

```java
t.plural("examplemod.bounty.count", count, count);
```

This picks `.one`, `.few`, `.many` or `.other` for the player's language, plus `.zero` and `.two` for Arabic. Pass the count as an argument too if the text shows it.

Server owners can change any of your texts in `config/economycraft/lang/<language>.json`.
