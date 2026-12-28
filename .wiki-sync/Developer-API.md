# Developer API

SkFabric can be extended by other Fabric mods and by scripts. This page covers the add-on Java API, script extension features and the tools for inspecting them.

The supported Java surface is the **`dev.skfabric.api`** package at **API level 1** (`SkFabricAPI.API_LEVEL = 1`, `API_VERSION = "1.0.0"`). Classes in `dev.skfabric.engine` and `dev.skfabric.mc` are internal and can change between releases.

## Add-on Mods

An add-on is a normal Fabric mod that depends on SkFabric and declares the `skfabric:addon` entrypoint in `fabric.mod.json`:

```json
{
  "schemaVersion": 1,
  "id": "my_addon",
  "version": "1.0.0",
  "entrypoints": { "skfabric:addon": ["com.example.MyAddon"] },
  "depends": { "skfabric": "*" }
}
```

Compile against the SkFabric jar as a normal dependency. The addon entrypoint is loaded after SkFabric's built-in syntax is registered and before any script is parsed, so scripts can use addon syntax from the first load.

Implement `dev.skfabric.api.SkAddon`:

```java
package com.example;

import dev.skfabric.api.AddonContext;
import dev.skfabric.api.Doc;
import dev.skfabric.api.SkAddon;
import dev.skfabric.api.mc.SkFabricMc;

public final class MyAddon implements SkAddon {
    @Override
    public void onSkFabricLoad(AddonContext ctx) {
        ctx.effect("heal %livingentities% by %number% hearts", args -> {
            for (var entity : SkFabricMc.livingEntities(args, 0)) {
                double hearts = args.number(1);
                entity.heal((float) hearts * 2.0f);
            }
        }, Doc.of("Heal entity", "Heals living entities by a number of hearts."));

        ctx.condition("%player% is a veteran", args -> false);

        ctx.expression("extension build number", args -> 1)
           .placeholder("my_addon:build", context -> 1);
    }

    @Override
    public void onScriptsLoaded(AddonContext ctx) {
        // Optional: runs after every full script load or reload.
    }

    @Override
    public void onSkFabricUnload(AddonContext ctx) {
        // Optional: runs before registrations are closed.
    }
}
```

### Lifecycle

| Step | What happens |
| :--- | :--- |
| Load | SkFabric calls `onSkFabricLoad` once, before script parsing. If it throws, the addon is unloaded and an error is logged with the addon id. |
| Scripts loaded | `onScriptsLoaded` runs after every full script load or reload. |
| Unload | On addon unload or server stop, `onSkFabricUnload` runs, then SkFabric closes the `AddonContext`. |
| After close | All syntax, functions, types, placeholders and close hooks registered through that context are removed. A closed context cannot be reused. |

A handler that throws is reported as a script error tagged with the addon id. Handler code runs on the server thread.

### `AddonContext` Registration

Pattern syntax is the same as SkFabric's built-ins: `[optional]`, `(a|b)`, `%type%`, `%-type%` (may be omitted) and `%types%` (plural). First registered match wins, so register specific patterns before broad ones.

| Method | Purpose |
| :--- | :--- |
| `effect(pattern, handler)` / `effect(pattern, handler, doc)` | Registers an effect. The handler receives `Args`. |
| `condition(pattern, test)` / `condition(pattern, test, doc)` | Registers a condition. The predicate returns `true` or `false`. |
| `expression(pattern, value)` / `expression(pattern, value, doc)` | Registers a single-valued expression. Return `null` for no value. |
| `expressionList(pattern, values)` / `expressionList(pattern, values, doc)` | Registers an expression that returns a list. |
| `event(eventName, pattern)` / `event(eventName, pattern, doc)` | Registers an event scripts can listen to with `on <pattern>:`. |
| `eventFiltered(name, pattern, filter, doc)` | Registers an event with a per-firing filter predicate. |
| `function(name, fn)` / `function(name, fn, doc)` | Registers a Java function callable from scripts as `name(args)`. Survives script reloads. |
| `type(names, parser, display)` | Registers a literal type. The parser turns script text into a value; the display turns a value back into text. Return `null` for values you do not own. |
| `placeholder(name, resolver)` | Registers a computed placeholder. Resolvers run synchronously; keep them fast and do not block on I/O. |
| `onClose(runnable)` | Runs after registrations are closed when the addon unloads. |
| `fire(eventName, values)` | Fires one of this addon's events. |
| `qualify(eventName)` | Returns the internal qualified name (`addonId:eventName`) for `SkFabricAPI.fire`. |
| `id()`, `isClosed()`, `registrationCount()`, `close()` | Context inspection and manual close. |

Every registration is tracked by the context. You do not need to keep and close each one yourself.

### Events from Java

Register an event with `event` or `eventFiltered`, then fire it with `ctx.fire` or `SkFabricAPI.fire`:

```java
ctx.event("my_event", "extension pulse");

// Later, on the server thread:
var result = ctx.fire("my_event", Map.of("power", 5));
if (result.cancelled()) {
    // a script ran `cancel event`
}
Object edited = result.get("power"); // scripts may change `event-power`
```

Values you pass become `event-<key>` in scripts. Scripts listen like this:

```skript
on extension pulse:
    send "Power is %event-power%!" to player
    if event-power > 10:
        cancel event
```

Use `SkFabricAPI.hasListeners("my_addon:my_event")` to skip building expensive event data when no script listens.

### `Args` Helpers

`Args` gives typed, null-safe access to script arguments. Index `0` is the first `%placeholder%` in the pattern; tagged or mode groups are not counted.

| Method | Result |
| :--- | :--- |
| `object(i)` / `string(i)` / `number(i)` / `integer(i)` / `bool(i)` | First value converted to the requested type, or `null` for missing objects |
| `timespan(i)` | A `Types.Timespan` value, ticks from a number, or `null` |
| `list(i)` | All values of the argument, empty when omitted |
| `of(i, Type)` / `first(i, Type)` | Values of the argument that match the Java type |
| `has(i)` | True when the argument was present and produced a value |
| `string(i, def)`, `number(i, def)`, `integer(i, def)`, `bool(i, def)` | Value with a fallback default |
| `expr(i)`, `count()`, `context()` | Raw expression, argument count and execution context |
| `put(key, value)` | Writes an event value readable as `event-<key>` |

### `Doc`

`Doc` adds documentation to any registration. `/sk docs` exports it to `skfabric/docs/addon-syntax.md`.

```java
Doc.of("Ruby Sword", "Gives the player a ruby sword.", "give custom item \"ruby_sword\" to player")
   .since("1.0.0")
   .returns("itemstack")
```

Fields: `name`, `description`, `examples`, `since`, `returns`. `Doc.NONE` means no documentation.

### `SkFabricAPI`

`dev.skfabric.api.SkFabricAPI` is the main entry point outside a registration callback.

| Area | Methods |
| :--- | :--- |
| Addon lifecycle | `loadAddon(id, addon)`, `unloadAddon(id)`, `notifyScriptsLoaded()`, `addons()`, `isAddonLoaded(id)`, `registrationCount(id)` |
| Events | `fire(eventName, values)`, `fire(eventName, fill)`, `hasListeners(eventName)`, `EventResult(cancelled, values)` with `get(key)` and `get(key, Type)` |
| Variables | `getVariable(name)`, `getList(name)`, `listKeys(name)`, `setVariable(name, value)`, `deleteVariable(name)` |
| Functions | `callFunction(name, args...)`, `functionExists(name)` |
| Introspection | `patterns(kind)`, `docsMarkdown()` |
| Versioning | `API_LEVEL`, `API_VERSION` |

Variable names use the script name without braces. For example, `"kills::steve"` reads `{kills::steve}`. For a list, pass the name without `::*`, for example `"kills"`. Setting a variable to `null` deletes it. `callFunction` returns the returned values, an empty list, or `null` when no such function exists.

### `SkFabricMc`

`dev.skfabric.api.mc.SkFabricMc` contains Minecraft-side helpers. Call these on the server thread.

| Method | Purpose |
| :--- | :--- |
| `server()` | The running `MinecraftServer`, or `null` before startup and after shutdown |
| `onlinePlayers()` | List of online `ServerPlayer` objects |
| `players(args, i)`, `entities(args, i)`, `livingEntities(args, i)` | Typed argument values |
| `message(player, text)` | Sends plain-text chat to a player |
| `runOnServer(task)` | Runs a task on the next server tick. Safe to call from other threads; no-op when no server is running |

## Script Extension Features

### Custom Item Templates

Custom items are copies of existing vanilla ItemStacks with persistent custom data. They are not new entries in the item registry and do not create a new client-side item model.

```skript
on load:
    register custom item "ruby_sword" based on diamond sword named "&cRuby Sword"

command /ruby:
    trigger:
        give custom item "ruby_sword" to player

on right click:
    if player's tool is custom item "ruby_sword":
        send "&cThe ruby blade hums." to player
```

- `register custom item <string> based on <itemstack> named <string>`
- `unregister custom item <string>`
- `give custom item <string> to <players>`
- `custom item <string> exists`
- `<itemstack> is custom item <string>`

Definitions live in memory and are recreated by scripts on reload or startup. Already-issued items keep their custom-item ID after the template is unregistered.

### Custom Potion Presets

A custom potion preset is a named reusable configuration of one vanilla status effect. It is not a new Potion or MobEffect registry entry and does not add a brewing ingredient or potion bottle type.

```skript
on load:
    register custom potion "swift" with effect speed of tier 2 for 2 minutes

command /swift:
    trigger:
        apply custom potion "swift" to player
```

- `register custom potion <string> with effect <statuseffect> of tier <number> for <timespan>`
- `unregister custom potion <string>`
- `apply custom potion <string> to <livingentities>`
- `custom potion <string> exists`

### Script-Managed Permissions

Grants are runtime only and are checked in addition to the installed Fabric Permissions API or LuckPerms provider and vanilla operator permissions. Exact nodes, `*` and hierarchical wildcards like `server.moderation.*` work. Grants are removed when a player disconnects.

```skript
grant permission "server.fly" to player
if player has permission "server.fly":
    send "You may fly." to player
revoke permission "server.fly" from player
clear script permissions of player
```

- `grant permission <string> to <players>`
- `revoke permission <string> from <players>`
- `clear script permissions of <players>`

For durable permissions across sessions, use a dedicated permissions provider.

### Dynamic Placeholders

Extensions can register computed placeholders without replacing built-ins:

```java
AutoCloseable registration = PlaceholderRegistry.register(
    "my_mod:rank",
    context -> rankService.getRank((ServerPlayer) context.get("player"))
);

// On extension unload:
registration.close();
```

Names are case-insensitive, duplicate registrations are rejected, and closing the handle removes only the resolver that handle installed. Resolvers run synchronously in the script context.

## Inspecting Add-ons In Game

| Command | Result |
| :--- | :--- |
| `/sk addons` | Lists API level and version, loaded addons with registration counts, and Java function names |
| `/sk docs` | Writes `skfabric/docs/addon-syntax.md` with every documented add-on syntax grouped by addon and kind |

## Best Practices

- Keep handlers fast and run them on the server thread. Use `SkFabricMc.runOnServer` when you start from another thread.
- Register specific patterns before broad patterns.
- Store no state in a closed `AddonContext`. Use `onClose` to release your own resources.
- Add `Doc` info to public syntax so `/sk docs` produces a useful reference.
- Check `SkFabricAPI.API_LEVEL` in `onSkFabricLoad` if your addon depends on a specific API level.

---

**Previous:** [Syntax & Feature Guide](Syntax-and-Feature-Guide) · **Next:** [Known Limitations →](Known-Limitations)
