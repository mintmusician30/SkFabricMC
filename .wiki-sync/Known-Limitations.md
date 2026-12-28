# Known Limitations (v0.1.0)

SkFabric aims to run Skript and SkBee scripts on Fabric. These are the current limits in version 0.1.0.

## World Loading

- **Existing worlds only:** `load world from <creator>` loads existing worlds and custom datapack dimensions. It does not create new dimensions at runtime yet.
- **Workaround:** Pre-create the world or dimension in your world data or datapack, then load it from a script.

## Chunk Generation

- **Vanilla terrain flags:** Custom `chunk gen:`, `biome gen:` and `block pop:` sections run in-world during chunk generation.
- Flags such as `vanilla decor`, `vanilla caves` and `vanilla structures` are stored, but they do not override the vanilla terrain passes yet.

## Custom Items and Potions

- **Custom item templates** are copies of vanilla ItemStacks with persistent custom data. They are not new entries in the item registry and do not create a new client-side item model.
- **Custom potion presets** configure one vanilla status effect. They are not new Potion or MobEffect registry entries and do not add new brewing ingredients or potion bottle types.

## Permissions

- **Script permission grants are runtime only.** `grant permission` and related syntax are cleared when a player disconnects.
- For durable permissions across sessions, use a Fabric Permissions API provider or LuckPerms.

## Server Commands

- `/sk reload` runs `on unload` for all scripts before loading them again. Scripts should not depend on state from another script's runtime variables during a full reload without saving it first.
- Boss bars are tracked by the script that created them. A single-file reload clears only that script's boss bars; use unique names for boss bars shared between scripts.

## Developer API

- The supported API is the `dev.skfabric.api` package at API level 1. Classes in `dev.skfabric.engine` and `dev.skfabric.mc` are internal and can change between releases.
- Addon registration happens once in `onSkFabricLoad`. A closed `AddonContext` cannot be reused.
- Placeholder resolvers run synchronously in the script context. Keep them fast and avoid blocking I/O.

## Reporting Bugs

If a valid Skript or SkBee syntax throws an error or fails to parse, open an issue on [GitHub](https://github.com/MintMusician30/SkFabricMC/issues) with:

1. The exact `.sk` snippet.
2. The full console log or the output of `/sk errors`.
3. Your SkFabric, Fabric Loader, Fabric API and Minecraft versions from `/sk version`.

---

**Previous:** [Developer API](Developer-API) · **Back to [Home](Home)**
