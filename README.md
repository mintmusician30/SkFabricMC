# SkFabric

SkFabric is a one-of-a-kind drop-in replacement for Skript and SkBee on Fabric servers for Minecraft 26.3.
Write `.sk` scripts with familiar Skript and SkBee syntax, all in one mod, without Bukkit, Spigot or Paper.
SkFabric is rewritten from scratch and includes over 2,290 unique syntaxes.

## Requirements

- Minecraft 26.3
- Fabric Loader 0.19.3 or newer
- Fabric API 0.160.5+26.3
- Java 25

## Install

1. Put Fabric API and `skfabric-0.1.2.jar` in your server's `mods/` folder.
2. Start the server. SkFabric creates `skfabric/scripts/` and `skfabric/config.properties`.
3. Put your `.sk` scripts in `skfabric/scripts/`. Subfolders work.
4. Run `/sk reload` in game or in the console.

`/sk` is an alias for `/skript`.

Useful commands:
- `/sk reload [file]` - reload all scripts or one file
- `/sk load [file]` - load one file
- `/sk unload [file]` - unload one file
- `/sk disable <file>` - unload a file and rename it with a `-` prefix
- `/sk enable <file>` - remove the `-` prefix and load the file again
- `/sk errors` - show all script errors and the total count
- `/sk info [file]` - show script state and metadata
- `/sk list` - list scripts with loaded, disabled or not loaded state
- `/sk stats` - show registered syntax counts
- `/sk version` - show the SkFabric version

Script files whose names start with `-` are disabled. `/sk enable` removes the `-` prefix and loads the file. `/sk disable` unloads the file and adds the `-` prefix. File names work with or without `.sk`, including files in subfolders.

Reloading a single file runs that script's `on unload` trigger, removes its old triggers and clears its boss bars, then parses the file and runs its `on load` trigger. `/sk reload` without a file does the same for all enabled scripts.

## Example

```skript
on join:
    send "&6Welcome to the server, %player%!" to player

command /hello:
    trigger:
        send "Hello!" to player
```

## Developer API

SkFabric has a Java API for addon mods and advanced scripts. The supported surface is the `dev.skfabric.api` package (API level 1). Everything in `dev.skfabric.engine` and `dev.skfabric.mc` is internal and can change.

To make an addon, declare the `skfabric:addon` entrypoint in your mod's `fabric.mod.json`:

```json
{
  "entrypoints": { "skfabric:addon": ["com.example.MyAddon"] },
  "depends": { "skfabric": "*", "fabricloader": ">=0.19.3", "minecraft": "~26.3", "java": ">=25" }
}
```

Implement `SkAddon` and register your syntax through `AddonContext`:

```java
package com.example;

import dev.skfabric.api.AddonContext;
import dev.skfabric.api.Doc;
import dev.skfabric.api.SkAddon;

public final class MyAddon implements SkAddon {
    @Override
    public void onSkFabricLoad(AddonContext ctx) {
        ctx.effect("heal %livingentities% by %number% hearts", args -> {
            // args.object(0) is the living entity, args.number(1) is the number of hearts
        }, Doc.of("Heal entity", "Heals the target by the given number of hearts."));

        ctx.condition("%player% is a veteran", args -> {
            return false; // replace with your own check
        });

        ctx.expression("extension build number", args -> 1)
           .placeholder("my_mod:build", context -> 1);

        ctx.event("my_event", "extension pulse");
        ctx.onClose(() -> {
            // release your own resources here
        });
    }
}
```

Add-ons can register:

- **Effects, conditions and expressions** with SkFabric pattern syntax: `[optional]`, `(a|b)`, `%type%`, `%-type%` and `%types%`.
- **Events** that scripts listen to with `on <pattern>:`. Fire them with `ctx.fire("my_event", Map.of("value", 5))`, or call `SkFabricAPI.fire("my_mod:my_event", values)` from other code. Script edits to `event-<key>` values come back in the `EventResult`.
- **Java functions** callable from scripts with `ctx.function("name", args -> ...)`.
- **Literal types** with `ctx.type("ruby", parser, display)`.
- **Placeholders** with `ctx.placeholder("my_mod:rank", context -> ...)`.
- **Documentation** with `Doc`. `/sk docs` writes the Markdown reference for all registered add-on syntax to `skfabric/docs/addon-syntax.md`.

`AddonContext` keeps every registration in one handle. SkFabric closes the context when the addon unloads or the server stops, so your syntax, functions, types, placeholders and close hooks are removed together. A handler that throws is reported as a script error tagged with the addon id.

The rest of the API is available from `SkFabricAPI` and `SkFabricMc`:

- **Lifecycle:** `SkFabricAPI.loadAddon`, `unloadAddon`, `notifyScriptsLoaded`, `addons`, `isAddonLoaded`, `registrationCount`.
- **Events:** `SkFabricAPI.fire(...)`, `hasListeners(...)`, `EventResult` (`cancelled`, `get`).
- **Variables:** `getVariable`, `getList`, `listKeys`, `setVariable`, `deleteVariable` for global script variables.
- **Functions:** `callFunction(name, args...)`, `functionExists(name)`.
- **Introspection:** `patterns(kind)` and `docsMarkdown()`.
- **Minecraft helpers:** `SkFabricMc.server()`, `onlinePlayers()`, `players(args, i)`, `entities(args, i)`, `livingEntities(args, i)`, `message(player, text)`, `runOnServer(task)`.

`Args` gives typed, null-safe access to script arguments: `object`, `list`, `string`, `number`, `integer`, `bool`, `timespan`, `of(i, Type)`, `first(i, Type)`, `has` and `put`. `Doc` adds a name, description, examples, return types and a `since` version to any registration.

Use `/sk addons` in game to list loaded addons and their registration counts. Use `/sk docs` to write the add-on syntax reference.

SkFabric also gives scripts direct access to a few extension features: custom item templates, custom potion presets, runtime script permissions and computed placeholders. See the [Developer API wiki page](https://github.com/MintMusician30/SkFabricMC/wiki/Developer-API) for the complete guide, syntax and examples.

## Build

```bash
./gradlew build
```

The jar is written to `build/libs/skfabric-0.1.2.jar`.
