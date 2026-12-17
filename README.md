# FlopiaPerks 2.1.0

Paper 26.2 plugin targeting Java 25. Provides VIP and VIP+ perks, player scale settings, cosmetic particles, utility commands, portable Ender Chest and portable Shulker Box.

## Build with GitHub Actions

1. Create a GitHub repository.
2. Upload the complete contents of this project, including the hidden `.github` directory.
3. Open the **Actions** tab.
4. Select **Build FlopiaPerks** and wait for the workflow to finish.
5. Open the successful workflow run and download the `FlopiaPerks-2.1.0` artifact.
6. Extract the artifact ZIP; it contains `FlopiaPerks-2.1.0.jar`.

The workflow installs JDK 25 and Gradle 9.1.0, then compiles against Paper API `26.2.build.135-stable` and LuckPerms API 5.4.

## Installation

1. Make a backup of the server.
2. Put `FlopiaPerks-2.1.0.jar` into the server's `plugins` folder.
3. Start the Paper 26.2 server.
4. Edit `plugins/FlopiaPerks/config.yml` if you want to change scale limits, particle settings, radius or messages.
5. Use `/perksadmin reload` after changing the config.

LuckPerms is optional at runtime but recommended. It handles the permission nodes below through Bukkit's permission system. This plugin does not create groups or assign permissions.

## Permissions

| Permission | Purpose |
|---|---|
| `flopiaperks.rank.vip` | VIP features |
| `flopiaperks.rank.vipplus` | VIP+ features (includes VIP) |
| `flopiaperks.admin` | Administrative commands; default OP |

## Commands

### Player commands

- `/perks` — help
- `/perks status` — current perk settings
- `/perks scale <number|reset>` — set/reset player scale
- `/perks particles on|off` — toggle personal particles
- `/perks particles type <type>` — choose an unlocked particle type
- `/hat` — wear the main-hand item
- `/workbench` — open a workbench (VIP)
- `/enderchest` — open Ender Chest (VIP+)
- `/feed` — restore hunger (VIP+)
- `/anvil` — open anvil (VIP+)
- `/stonecutter` — open stonecutter (VIP+)
- `/loom` — open loom (VIP+)
- `/near` — list visible players within the configured radius (VIP+)

### Administrative commands

- `/perksadmin reload`
- `/perksadmin reset <player>`
- `/perksadmin setscale <player> <number>`
- `/perksadmin info <player>`

## Particle types

VIP: `HEART`, `FLAME`, `SOUL_FIRE_FLAME`, `HAPPY_VILLAGER`, `CRIT`, `ENCHANT`, `NOTE`.

VIP+: all VIP types plus `PORTAL`, `WITCH`, `END_ROD`, `SNOWFLAKE`, `DRIPPING_WATER`, `CHERRY_LEAVES`, `TOTEM_OF_UNDYING`, `DRAGON_BREATH`, `ELECTRIC_SPARK`, `SCULK_SOUL`, `GLOW`.

## Notes

- Player settings are stored in `plugins/FlopiaPerks/players.yml`.
- `/enderchest` may conflict with a command of the same name supplied by another plugin (for example, an EssentialsX configuration). If the plain command resolves to another plugin, check the server's command conflict configuration or use the namespaced command `flopiaperks:enderchest`.
- The portable Shulker Box uses a custom inventory and writes its contents back to the held Shulker Box when it closes. It blocks moving the source box, dropping it, swapping hands, and nesting Shulker Boxes into the portable container.
- No real-server runtime test is claimed by this source package. Compile and test it on a staging Paper 26.2 server before production use.
