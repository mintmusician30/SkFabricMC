# SkFabric

**A one-of-a-kind drop-in replacement for Skript and SkBee on Fabric servers for Minecraft 26.3.**

Write `.sk` scripts with familiar Skript and SkBee syntax, all in one mod. No Bukkit, Spigot or Paper needed.
SkFabric is rewritten from scratch and includes **over 2,290 unique syntaxes**.

## Explore the Wiki

| Page | What you will find |
| :--- | :--- |
| **[Getting Started](Getting-Started)** | Install SkFabric, understand the folders and run your first script |
| **[Commands & Permissions](Commands-and-Permissions)** | Every `/sk` command, reload behavior and script permissions |
| **[Syntax & Feature Guide](Syntax-and-Feature-Guide)** | Features with ready-to-use examples |
| **[Configuration](Configuration)** | `config.properties`, limits, safety settings and HeavySK packages |
| **[Developer API](Developer-API)** | Build add-on mods, register syntax and use the script extension features |
| **[Known Limitations](Known-Limitations)** | Current limits and what to expect in version 0.1.0 |

## Why SkFabric?

| Feature | Details |
| :--- | :--- |
| **One mod** | Skript and SkBee syntax together, with no plugin loader |
| **Fabric native** | Runs directly on Fabric servers for Minecraft 26.3 |
| **Single-file reload** | `/sk reload <file>` runs unload and load for just that script |
| **Safe reloads** | Old triggers and owned boss bars are cleared before a script loads again |
| **Clear errors** | SkFabric reports every script error with the file, line and total count |
| **Extensible** | Let add-on mods register syntax, events, functions, types and placeholders |
| **Script-aware tools** | `/sk info`, `/sk list`, `/sk stats`, `/sk errors` and more |

## Requirements

| Component | Version |
| :--- | :--- |
| Minecraft | `26.3` |
| Fabric Loader | `0.19.3` or newer |
| Fabric API | `0.160.5+26.3` or newer |
| Java | `25` |

## Quick Example

```skript
on join:
    send "&6Welcome to the server, %player%!" to player

command /hello:
    trigger:
        send "Hello!" to player
```

Place the file in `skfabric/scripts/` and run `/sk reload` in game or in the console. That is all it takes.

## Need Help?

- Check **[Known Limitations](Known-Limitations)** before you report a problem.
- Found a bug or a missing syntax? Open an issue on [GitHub](https://github.com/MintMusician30/SkFabricMC/issues) with the exact `.sk` snippet and the console log.

---

**Next:** [Getting Started →](Getting-Started)
