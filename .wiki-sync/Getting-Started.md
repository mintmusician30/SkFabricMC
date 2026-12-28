# Getting Started

Get SkFabric running on a Fabric server in a few minutes.

## Requirements

| Component | Version |
| :--- | :--- |
| Minecraft | `26.3` |
| Fabric Loader | `0.19.3` or newer |
| Fabric API | `0.160.5+26.3` or newer |
| Java | `25` |

## Install

1. Install **Fabric Loader 0.19.3+** on your Minecraft **26.3** server.
2. Put **Fabric API 0.160.5+26.3** and **`skfabric-0.1.0.jar`** in your server's `mods/` folder.
3. Start the server. SkFabric creates its folder and a small starter script on first start.
4. Join the server or open the server console and run `/sk reload`.

`/sk` is an alias for `/skript`. Both work for every admin command.

## Folder Layout

SkFabric stores everything under `<server>/skfabric/`:

| Path | Purpose |
| :--- | :--- |
| `scripts/` | Your `.sk` script files. Subfolders work. |
| `scripts/-file.sk` | A disabled script. Files whose names start with `-` are skipped on load. |
| `config.properties` | Settings for limits, autosave, error logging and HeavySK packages |
| `variables.tsv` | Persistent global script variables |
| `regions.tsv` | Saved region data |
| `docs/addon-syntax.md` | Written by `/sk docs` when addon syntax is registered |

If `scripts/` has no `.sk` files, SkFabric creates a small `example.sk` with a help command. Edit or delete it freely.

## Your First Script

Create `skfabric/scripts/hello.sk`:

```skript
on join:
    send "&aWelcome to the server, &e%player%&a!" to player

command /heal:
    permission: skfabric.heal
    trigger:
        heal player
        send "&aYou have been healed!" to player
```

Save the file and run:

```text
/sk reload
```

The console reports how many scripts, triggers, commands and functions loaded, plus the number of errors. Join the server and try `/heal`.

## Reload One File

After you edit a single script, reload only that file:

```text
/sk reload hello
```

This works with or without `.sk`. SkFabric runs the file's `on unload` trigger, clears its old triggers and owned boss bars, parses the file again and runs its `on load` trigger. Other scripts stay loaded.

## Disable and Enable a Script

Temporarily turn a script off without deleting it:

```text
/sk disable hello
```

SkFabric unloads the script and renames the file to `-hello.sk`. Disabled files are skipped when you run `/sk reload`. To turn it back on:

```text
/sk enable hello
```

SkFabric removes the `-` prefix and loads the file again. Both commands accept names with or without `.sk`, including files in subfolders.

## Next Steps

- Learn all commands in **[Commands & Permissions](Commands-and-Permissions)**.
- Tune limits and autosave in **[Configuration](Configuration)**.
- Browse examples in the **[Syntax & Feature Guide](Syntax-and-Feature-Guide)**.
- Build an addon with the **[Developer API](Developer-API)**.

---

**Previous:** [Home](Home) · **Next:** [Configuration →](Configuration)
