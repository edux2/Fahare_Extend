# Fahare Extend

[Español](README.md) · **English**

Fahare (short for **Fa**st **Ha**rdcore **Re**set) is a Minecraft: Java Edition multiplayer server plugin that
automatically resets your hardcore world when a player dies, without restarting the server. Everybody gets a brand-new
Overworld, Nether and End, all of them generated from the same random seed.

This is an extended fork of [qixils/Fahare](https://github.com/qixils/Fahare).

## Compatibility

A single jar works on Paper, tested on 1.21.11, 26.1.2, 26.2, 26.3 and 26.4.1. Players do not need to install anything.
It does not work on Fabric, Forge or NeoForge.

> [!WARNING]
> Use it on a new server. Runs are played in an Overworld of the plugin, so an existing one is no longer used, and the
> Nether and the End of the server are replaced on the first reset.

By default, the plugin is configured to a fairly normal hardcore experience,
though note that for the full experience you should change `difficulty` in your `server.properties` to `hard`.
This will trigger the plugin to enable hardcore hearts and grants a proper hardcore experience.
On 1.21.11, players see them from the second time they join.

Leave `level-seed` empty in `server.properties` to get a different world each time.

## Installation

Download the jar from the *Artifacts* of the latest run in
[Actions](https://github.com/edux2/Fahare_Extend/actions/workflows/build.yml?query=branch%3Amain), which requires being
signed in to GitHub, and put it in the `plugins` folder. Remove the original Fahare if you had it.

## Configuration

| Setting                             | Default                    | Description                                                                                                                                                    |
|-------------------------------------|----------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `backup`                            | `true`                     | Whether to keep the old worlds in the `fahare-backups` folder.<br>When disabled, worlds will be permanently deleted upon reset.                                |
| `max-backups`                       | `5`                        | How many backups to keep. The oldest ones are deleted after each reset. `0` keeps them all, which is also what happens if the setting is missing.              |
| `auto-reset`                        | `true`                     | Whether resets should happen automatically upon the death of all players.<br>When disabled, you may instead run `/fahare reset` to manually reset the world.   |
| `any-death`                         | `true`                     | Whether to trigger a reset upon *any* death.<br>When disabled, automatic resets will trigger only when all online players are dead.                            |
| `lives`                             | `1`                        | How many lives a player should have before they are considered dead.                                                                                           |
| `abandoned-run-seconds`             | `60`                       | If the last survivor leaves and only dead players remain online, how long to wait for them before resetting. `-1` waits forever.                               |
| `death-effects.lightning`           | `true`                     | Whether a lightning bolt strikes where a player dies. It is only visual.                                                                                       |
| `death-effects.sound`               | `true`                     | Whether every player hears thunder.                                                                                                                            |
| `death-effects.title`               | `{player} ha muerto`       | Text shown to every player, in [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/) format.                                                    |
| `death-effects.subtitle`            | `Generando un mundo nuevo...` | Text shown under the title if the death ended the run.                                                                                                      |
| `death-effects.reset-delay-seconds` | `5`                        | Seconds between the death that ends the run and the reset.                                                                                                     |

The server pauses for a few seconds while it generates the new worlds.

## Commands

| Command         | Permission     | Description               |
|-----------------|----------------|---------------------------|
| `/fahare reset` | `fahare.reset` | Manually reset the world. |

## Development

- `core` holds the rules of the game: lives, when a run ends, the steps of a reset, seeds, backups and saved state.
  It does not depend on Minecraft. What it needs from a server is described by the interfaces in `core.port`.
- `paper` implements those interfaces with the Paper API and nothing else, so there is no version-specific code.

Supporting another platform, such as Fabric, means adding a module next to `paper`.

`./gradlew build` runs the tests, checks that the plugin compiles against every version in `gradle.properties` and
leaves the jar in `paper/build/libs`. To support a new version of Minecraft, add its API to `paperChecked` first.

## License

[MIT](LICENSE). Fahare was created by [qixils](https://github.com/qixils).
