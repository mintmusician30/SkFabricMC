# Syntax & Feature Guide

SkFabric supports **over 2,290 unique Skript and SkBee syntaxes** out of the box. This page shows the main feature groups with examples you can copy into `skfabric/scripts/`.

## Script Basics

```skript
# Comments start with a hash sign.
on join:
    send "&6Welcome, %player%!" to player

command /hello [<text>]:
    trigger:
        if arg-1 is set:
            send "Hello, %arg-1%!" to player
        else:
            send "Hello!" to player
```

## Variables & Data Types

- **Global variables:** `{balance::%uuid of player%}`. They persist across restarts in `skfabric/variables.tsv`.
- **Local variables:** `{_temp}`. They are scoped to the current trigger or event.
- **Lists:** `set {_names::*} to "Alex", "Steve"` and `loop {_names::*}:`.
- **Built-in constructors:** `vector(x, y, z)` and `location(x, y, z[, world])`.
- **Strict validation:** Unknown items, blocks and types fail at parse time instead of silently returning nothing.
- **Items and blocks:** Use normal Skript names such as `diamond sword`, `oak stairs` and `red_concrete`.

## Events

```skript
on join:
    send "&aWelcome back!" to player

on quit:
    broadcast "&7%player% left the server."

on load:
    broadcast "&6Scripts loaded."

on unload:
    broadcast "&7Scripts unloading."
```

`on load` and `on unload` are useful for setup and cleanup. A single-file reload runs `on unload` before the old triggers are removed, then runs `on load` after the file is parsed again.

## Virtual Chest GUIs

```skript
command /menu:
    trigger:
        set {_gui} to chest inventory with 3 rows named "&8Server Menu"
        set slot 13 of {_gui} to diamond sword named "&bStarter Kit"
        open {_gui} to player

on inventory click:
    if name of event-inventory is "&8Server Menu":
        cancel event
        if index of event-slot is 13:
            close player's inventory
            give 1 of diamond sword to player
```

## Boss Bars

```skript
on load:
    create boss bar "server_bar" titled "&6&lSERVER &7| &fWelcome!"
    set boss bar "server_bar" color to "yellow"
    set boss bar "server_bar" progress to 100
    show boss bar "server_bar"

on join:
    add player to boss bar "server_bar"
```

Boss bars are tracked by the script that created them. A reload or unload of that script clears its boss bars first, so recreating the bar on load does not fail with "Boss bar already exists".

## NBT and Block Data

```skript
command /nbtitem:
    trigger:
        set {_item} to diamond sword
        modify custom nbt of {_item}:
            set int tag "points" of nbt to 7
            set int array tag "arr" of nbt to 1, 2, 3
        send "NBT: %snbt of nbt of {_item}%" to player

command /waterlog:
    trigger:
        set {_b} to oak stairs
        set blockdata tag "waterlogged" of {_b} to true
        send "Waterlogged: %blockdata tag ""waterlogged"" of {_b}%" to player
```

## Custom Item Templates

Custom items are copies of vanilla ItemStacks with persistent custom data. They are not new registry entries and do not create a new client-side item model.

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

Syntax:
- `register custom item <string> based on <itemstack> named <string>`
- `unregister custom item <string>`
- `give custom item <string> to <players>`
- `custom item <string> exists`
- `<itemstack> is custom item <string>`

Definitions are recreated by scripts on reload or startup. Already-issued items keep their custom-item ID after you unregister the template.

## Custom Potion Presets

A custom potion preset is a named configuration of one vanilla status effect. It is not a new Potion or MobEffect registry entry, and it does not add a new brewing ingredient or bottle type.

```skript
on load:
    register custom potion "swift" with effect speed of tier 2 for 2 minutes

command /swift:
    trigger:
        apply custom potion "swift" to player
```

Syntax:
- `register custom potion <string> with effect <statuseffect> of tier <number> for <timespan>`
- `unregister custom potion <string>`
- `apply custom potion <string> to <livingentities>`
- `custom potion <string> exists`

## Script Permissions

```skript
grant permission "server.fly" to player
if player has permission "server.fly":
    send "You may fly." to player
revoke permission "server.fly" from player
clear script permissions of player
```

Script permissions are runtime only and are cleared when a player disconnects. See **[Commands & Permissions](Commands-and-Permissions)** for the full command and permission behavior.

## Tab List, Scoreboard and Titles

```skript
on join:
    set tab list header of player to "&6&lSKFABRIC\n&7Welcome, &f%player%&7!"
    set tab list footer of player to "&aOnline and ready!"

command /title:
    trigger:
        send title "&6&lSKFABRIC" with subtitle "&eWelcome!" to player for 3 seconds with fadein 1 second and fadeout 1 second
        send action bar "&aTip: use /spawn to return to the hub" to player
```

## Chunk Generators and Biomes

```skript
chunk generator with id "probe_gen":
    vanilla decor: false
    chunk gen:
        set chunkdata block at vector(1, 2, 3) to red_concrete
```

Custom `chunk gen:`, `biome gen:` and `block pop:` sections run during chunk generation. See **[Known Limitations](Known-Limitations)** for what is stored but not applied to vanilla terrain flags.

## Placeholders

SkFabric registers built-in placeholders and also accepts computed placeholders from add-on mods. Scripts can read them as normal text placeholders. See **[Developer API](Developer-API)** for the placeholder registration API.

## Error Handling

SkFabric scans the whole file and reports every syntax error with its file name and line number, plus a total count. Run `/sk errors` to show them again. The valid parts of a script stay available where possible.

---

**Previous:** [Commands & Permissions](Commands-and-Permissions) · **Next:** [Developer API →](Developer-API)
