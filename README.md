# Fahare Extend

**English** · [Español](README.es.md)

[![Build](https://github.com/edux2/Fahare_Extend/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/edux2/Fahare_Extend/actions/workflows/build.yml)

A Minecraft: Java Edition plugin for Paper servers. When someone dies in hardcore, the run ends for everybody and a new
one starts in a brand-new world, **without restarting the server**.

It is an extended version of [Fahare](https://github.com/qixils/Fahare) (**Fa**st **Ha**rdcore **Re**set) by qixils.

## What it does

1. A player dies: a harmless lightning bolt strikes, everybody hears thunder and sees "Name has died".
2. After 5 seconds, a new Overworld, Nether and End are generated, all three from the same random seed.
3. Everybody starts from scratch: no inventory, ender chest, experience or advancements.

It also keeps backups of past runs that you can go back to, lets you play with several lives and remembers the state of
the run if the server shuts down.

## Compatibility

| Paper              | Status                                             |
|--------------------|----------------------------------------------------|
| 26.4.1             | Tested (Paper still labels its own builds as beta) |
| 26.3, 26.2, 26.1.2 | Tested                                             |
| 1.21.11            | Tested                                             |
| 1.21.10 or older   | Not supported                                      |

The same jar works on all of them. Players do not need to install anything. It does not work on Fabric, Forge or
NeoForge.

## Installation

> [!WARNING]
> Use it on a new server. Runs are played in an Overworld of the plugin, so an existing one is no longer used, and the
> Nether and the End of the server are replaced on the first reset.

1. Download the jar from the [latest release](https://github.com/edux2/Fahare_Extend/releases/latest).
2. Put it in the `plugins` folder of your server. Remove any other version of Fahare.
3. In `server.properties`, set `difficulty=hard` to get hardcore hearts and leave `level-seed` empty to get a different
   world each time.
4. Start the server.

**Aternos** only installs plugins from its own library, so it does not accept this jar.

## Configuration

It is in `plugins/Fahare/config.yml`. Changes take effect after restarting the server.

| Setting                             | Default | Description                                                                                                     |
|-------------------------------------|---------|-----------------------------------------------------------------------------------------------------------------|
| `backup`                            | `true`  | Keeps past worlds and players in `fahare-backups`. When disabled, they are permanently deleted.                 |
| `max-backups`                       | `5`     | How many backups to keep. The oldest are deleted. With `0`, or if the setting is missing, all of them are kept. |
| `auto-reset`                        | `true`  | Resets automatically. When disabled, only `/fahare reset` does it.                                              |
| `any-death`                         | `true`  | A single death is enough. When disabled, every online player has to die.                                        |
| `lives`                             | `1`     | Lives of each player. Hardcore hearts are not shown with more than one.                                         |
| `difficulty`                        | `""`    | `peaceful`, `easy`, `normal` or `hard`. When empty, the one in `server.properties` is used.                     |
| `abandoned-run-seconds`             | `60`    | If the last survivor leaves, how long to wait for them before resetting. `-1` waits forever.                    |
| `death-effects.lightning`           | `true`  | Lightning where the player died. It is only visual.                                                             |
| `death-effects.sound`               | `true`  | Thunder for every player.                                                                                       |
| `death-effects.title`               | `auto`  | Big text. `auto` uses the language of each player (English, Spanish or Arabic). You can also write your own, with `{player}` and [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/) colors. Empty (`""`) hides it. |
| `death-effects.subtitle`            | `auto`  | Small text, only if that death ended the run. Works like the title.                                             |
| `death-effects.reset-delay-seconds` | `5`     | Seconds between the death and the reset.                                                                        |

## Commands

| Command                    | Permission       | Description                         |
|----------------------------|------------------|-------------------------------------|
| `/fahare reset`            | `fahare.reset`   | Starts a new run now.               |
| `/fahare restore <backup>` | `fahare.restore` | Goes back to a past run. See below. |

By default, both are for operators only.

## Restoring a run

If a run ended because of a bug, you can go back to it with `/fahare restore 2026-12-31-1`. Backups are named after their
date and a number, and the command suggests the ones that exist.

- The three worlds come back as they were at the time of the reset.
- Players recover their inventory, ender chest, experience, effects and advancements, and continue where they were.
- Eliminated players get one life back, with the things they had when they died, in their bed or at the spawn point.
- The run you were playing gets its own backup, and the restored one is used up. If `backup` is disabled, the run you
  were playing is deleted.
- Players who are offline get their things when they join.

If a backup cannot be created, for example because the disk is full, the worlds are not reset and the run goes on: whoever
had died gets one life back, with their things.

Backups made before version 2.1.0 only bring the worlds back. A backup may not work on another version of Minecraft.

## Known limitations

- The server freezes for a few seconds while it generates the worlds. The slower the server, the longer it takes.
- Statistics and unlocked recipes are not reset, so they are not part of backups either.

## Development

- **`core`**: the rules of the game (lives, end of the run, steps of a reset, seeds, backups and saved state). It does
  not depend on Minecraft. What it needs from a server is described by the interfaces in `core.port`.
- **`paper`**: implements those interfaces using only the public Paper API, with no version-specific code.

Supporting another platform, such as Fabric, means adding a module next to `paper`.

```sh
./gradlew build            # tests, check against every version, and jar in paper/build/libs
./gradlew :paper:runServer # test server
```

To support a new version of Minecraft, add its API to `paperChecked` in `gradle.properties` first.

Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## License

[MIT](LICENSE). Fahare was created by [qixils](https://github.com/qixils).
