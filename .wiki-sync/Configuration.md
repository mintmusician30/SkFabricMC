# Configuration

SkFabric reads settings from `skfabric/config.properties`. The file is created on first start. Edit it, then run `/sk reload` to apply the changes. `/sk config` shows the path and current values.

## Settings

| Key | Default | What it controls |
| :--- | :--- | :--- |
| `enable-heavy-sk` | `true` | Loads `.heavysk` packages found under `scripts/` |
| `enable-error-logging` | `true` | Writes script parse and runtime errors to the server log |
| `syntax-correction-mode` | `partial` | How SkFabric corrects small syntax mistakes while parsing |
| `autosave-seconds` | `300` | How often global variables are saved to disk. Minimum is 20 seconds |
| `max-steps-per-run` | `2000000` | Maximum script statements a single trigger run may execute |
| `max-millis-per-run` | `1000` | Maximum run time in milliseconds for one trigger run |
| `max-call-depth` | `128` | Maximum nested function call depth |
| `max-pending-tasks` | `20000` | Maximum queued wait tasks |
| `max-spawns-per-tick` | `200` | Maximum entities scripts may spawn per server tick |
| `max-particles-per-tick` | `5000` | Maximum particles scripts may spawn per server tick |

The safety limits stop runaway scripts before they freeze the server. When a run hits a limit, SkFabric aborts that run and reports it. `/sk stats` shows the number of aborted runs since the last timings reset, and `/sk debug` shows the active limits.

## Example File

```properties
# SkFabric configuration. Reload with /skript reload.
enable-heavy-sk=true
enable-error-logging=true
syntax-correction-mode=partial
autosave-seconds=300
max-steps-per-run=2000000
max-millis-per-run=1000
max-call-depth=128
max-pending-tasks=20000
max-spawns-per-tick=200
max-particles-per-tick=5000
```

## Data Files

| File | Contents |
| :--- | :--- |
| `skfabric/variables.tsv` | Persistent global variables such as `{balance::%uuid of player%}` |
| `skfabric/regions.tsv` | Saved region data |
| `skfabric/docs/addon-syntax.md` | Addon syntax reference written by `/sk docs` |

Use `/sk save` to write variables immediately. SkFabric also saves on shutdown and every `autosave-seconds` seconds. The periodic save runs off the server thread so it does not stall ticks.

## HeavySK Packages

A `.heavysk` file placed under `skfabric/scripts/` is a script package. SkFabric loads the `.sk` scripts inside it as virtual files and lists them with `/sk packages`. Set `enable-heavy-sk=false` to skip packages without deleting them.

## Disabled Scripts

Files whose names start with `-` inside `skfabric/scripts/` are ignored by full reload and startup. Use `/sk disable <file>` and `/sk enable <file>` to switch a script on and off safely. SkFabric unloads the script before renaming it and loads it after restoring the name.

---

**Previous:** [Getting Started](Getting-Started) · **Next:** [Commands & Permissions →](Commands-and-Permissions)
