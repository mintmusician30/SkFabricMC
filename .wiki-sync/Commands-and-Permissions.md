# Commands & Permissions

Every admin command is available as `/sk` or `/skript`. In game, admin commands require operator permission. From the server console they work without an operator check.

## Script Control

| Command | What it does |
| :--- | :--- |
| `/sk reload` | Unloads all enabled scripts, clears owned boss bars and loads every enabled `.sk` file again |
| `/sk reload <file>` | Reloads one file: runs its `on unload`, removes its triggers and boss bars, parses it and runs its `on load` |
| `/sk load <file>` | Loads one enabled file again. Same unload then load flow as single-file reload |
| `/sk unload <file>` | Runs the file's `on unload`, removes its triggers, commands and functions. The file stays on disk |
| `/sk disable <file>` | Unloads the file and renames it with a `-` prefix, for example `hello.sk` becomes `-hello.sk` |
| `/sk enable <file>` | Removes the `-` prefix and loads the file again |
| `/sk list` | Lists every script with `[loaded]`, `[disabled]` or `[not loaded]` state |
| `/sk save` | Writes global variables to `variables.tsv` now |

File names work with or without `.sk` and can include subfolders. For example, `/sk reload shop/items` reloads `shop/items.sk`. `/sk disable shop/items` renames it to `shop/-items.sk`, and `/sk enable shop/items` restores it.

### Reload Behavior

A single-file reload and `/sk load` follow the same order:

1. Fire the script's `on unload` trigger.
2. Remove boss bars owned by that script.
3. Remove the triggers, commands and functions registered by that script.
4. Parse the file again and collect all errors.
5. Fire the script's `on load` trigger.

A full `/sk reload` fires `on unload` for all scripts, clears all script state and boss bars, then loads every enabled file and fires `on load` once all scripts have parsed. This avoids "boss bar already exists" errors when a script recreates its boss bar on load.

When a script has errors, SkFabric reports the total count and lists each error with file and line. The valid parts stay available where possible. Run `/sk errors` to show the last errors again.

## Diagnostics

| Command | What it does |
| :--- | :--- |
| `/sk help` | Shows command help |
| `/sk errors` | Shows the last script errors and the total count |
| `/sk info` | Shows version, scripts folder, loaded count and script metadata |
| `/sk info <file>` | Shows whether one file is loaded, disabled, not loaded or missing, plus metadata and errors |
| `/sk stats` | Shows registered syntax counts and loaded trigger, command, function and pending task counts |
| `/sk timings` | Shows script timing information |
| `/sk timings reset` | Resets timings and the limit abort counter |
| `/sk debug` | Shows safety limits, pending tasks and profiling state |
| `/sk debug profiling on` or `off` | Turns script profiling on or off |
| `/sk config` | Shows the config file path and current settings |
| `/sk version` | Shows the SkFabric version and Minecraft version |

## Add-ons and Documentation

| Command | What it does |
| :--- | :--- |
| `/sk addons` | Lists loaded addons, API level, registration counts and Java functions |
| `/sk packages` | Lists loaded HeavySK packages and their script counts |
| `/sk docs` | Writes the Markdown reference for all documented addon syntax to `skfabric/docs/addon-syntax.md` |

## Script Permissions

SkFabric has two permission layers:

1. **Normal server permissions.** A script `command:` section can set a `permission:` node. In game, SkFabric checks operator permission and installed Fabric Permissions API / LuckPerms providers.
2. **Runtime script permissions.** Scripts can grant and revoke permission nodes for players without a permissions plugin. Exact nodes, `*` and hierarchical wildcards such as `server.moderation.*` are supported.

```skript
command /fly:
    permission: server.fly
    trigger:
        send "&aYou may fly." to player

on join:
    grant permission "server.fly" to player

command /revoke-fly:
    trigger:
        revoke permission "server.fly" from player
        send "&7Flight permission removed." to player

command /clear-perms:
    trigger:
        clear script permissions of player
```

Syntax:

- `grant permission <string> to <players>`
- `revoke permission <string> from <players>`
- `clear script permissions of <players>`

> **Note:** Script permissions are runtime only. They are cleared when a player disconnects. Use a dedicated permissions provider or LuckPerms for durable, cross-session permissions.

## Related Pages

- **[Configuration](Configuration)** for limits, autosave and error logging settings.
- **[Developer API](Developer-API)** for addon commands and Java functions.
- **[Known Limitations](Known-Limitations)** for current behavior limits.

---

**Previous:** [Configuration](Configuration) · **Next:** [Syntax & Feature Guide →](Syntax-and-Feature-Guide)
