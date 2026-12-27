# SkFabric

SkFabric is a one-of-a-kind drop in replacement Skript + SkBee port for Fabric servers on Minecraft 26.3.
It lets you write `.sk` scripts with familiar Skript and SkBee syntax, all in one mod.
SkFabric is rewritten from scratch and includes over 2,290 unique syntaxes.

## Requirements

- Minecraft 26.3
- Fabric Loader 0.19.3 or newer
- Fabric API 0.160.5+26.3
- Java 25

## Install

1. Put Fabric API and `skfabric-0.1.0.jar` in your server's `mods/` folder.
2. Start the server. SkFabric creates `skfabric/scripts/` and `skfabric/config.properties`.
3. Put your `.sk` scripts in `skfabric/scripts/`. Subfolders work.
4. Run `/sk reload` in game or in the console.

`/sk` is an alias for `/skript`.

Useful commands:
- `/sk reload [file]` - reload all scripts or one file
- `/sk errors` - show all script errors and the total count
- `/sk info [file]` - show script state and metadata
- `/sk stats` - show registered syntax counts
- `/sk version` - show the SkFabric version

## Example

```skript
on join:
    send "&6Welcome to the server, %player%!" to player

command /hello:
    trigger:
        send "Hello!" to player
```

## Build

```bash
./gradlew build
```

The jar is written to `build/libs/skfabric-0.1.0.jar`.
