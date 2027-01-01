# Changelog

## [2.1.1] - 2027-01-01

### Fixed

- The worlds were deleted if their backup could not be created, for example because the disk was full.
  Now they are not reset and the run goes on: whoever had died gets one life back, with their things
- Players lost their progress if it could not be saved in the backup. Now they keep it
- Players who had been eliminated and were offline when their run was restored came back as spectators

### Development

- The checks against newer versions of Paper always use JDK 25
- The tests pass on Windows without permission to create symbolic links

## [2.1.0] - 2026-12-31

### Added

- Backups now include the progress of players: inventory, ender chest, experience, effects, advancements and location
- `/fahare restore <backup>` command to go back to a past run, with its worlds and its players
- `difficulty` option to choose the difficulty of the worlds without changing `server.properties`

### Changed

- When a death ends the run, the things of the dead player go to the backup instead of being dropped.
  They are still dropped if backups are disabled

### Fixed

- Hardcore hearts are now shown the first time a player joins on 1.21.11
- Players who connected right when a reset was starting could be left waiting forever
- If the worlds cannot be reset, players no longer lose their progress

## [2.0.1] - 2026-12-31

### Changed

- The title and subtitle shown when a player dies are now in the language of each player by default.
  To use this with an existing configuration file, set both `title` and `subtitle` to `auto`

## [2.0.0] - 2026-12-31

### Added

- Support for Paper 26.2, 26.3 and 26.4, as well as 1.21.11, in the same jar
- Lightning, thunder and a title when a player dies, all of them configurable
- `reset-delay-seconds` option to see what happened before the world is reset
- `max-backups` option to limit how many old worlds are kept
- `abandoned-run-seconds` option to reset the world when the last survivor leaves and does not come back
- Resets interrupted by a server shutdown are finished on the next start
- Spanish translation
- Arabic translation by rinad.online on Discord

### Changed

- The Overworld, the Nether and the End now share the same seed
- `any-death` is now enabled in new configuration files
- Eliminated players stay where they died until the reset
- Deaths are remembered after restarting the server
- Text in `level-seed` is now supported
- The project is split into a platform-independent `core` and a `paper` module

### Fixed

- Worlds from other plugins are no longer reset
- Players could be sent to a world that no longer existed after a reset
- Players leaving during a reset could get stuck in limbo as spectators
- Players riding an entity, or being ridden, could prevent the world from being reset
- Game rules are now kept after a reset
- Players could appear inside solid blocks and suffocate at the start of a run
- The Nether and the End no longer change their names after a reset
- Difficulty is now properly set on regenerated worlds

## [1.4.0] - 2026-05-31

### Added

- `FahareResetEvent` allows developers to perform actions after a reset is finished (@DeltaJordan)

### Changed

- Updated to 26.1.x

## [1.3.1] - 2026-01-27

### Fixed

- Fixed the reset command registering as `/reset` instead of `/fahare reset`

## [1.3.0] - 2026-01-27

### Added

- Newly generated worlds log their seeds to console
- All generated worlds now respect the `level-seed` and `difficulty` properties of `server.properties`
- Hardcore hearts are now displayed when `lives` is set to 1, `auto-reset` is set to true, and `difficulty` is set to hard

### Changed

- Offline players now have their data cleared when joining the server after a reset (@leumasme)
- More data is cleared on reset
- Migrated commands to native brigadier for reduced file size
- Target Minecraft & Java versions bumped; updates prior to 1.21.6 no longer supported

## [1.2.1] - 2024-07-22

### Changed

- Health and hunger are now reset for all online players when starting a new world (#1)
- The difficulty of the original overworld is now copied onto the newly generated world (#3)

## [1.2.0] - 2024-01-27

### Added

- New config option "lives" which specifies how many deaths each player is allowed

### Changed

- Spectators no longer inherently count as dead players

### Fixed

- Removed a rare freeze on reset by forcefully loading and recreating the fake overworld

## [1.1.1] - 2023-09-17

### Changed

- Player inventories, ender chests, and XP are now cleared on reset
- The server should no longer attempt multiple resets at the same time

## [1.1.0] - 2023-08-21

### Added

- Configuration file with various settings
- `/fahare reset` command to manually reset the world (requires `fahare.reset` permission)
- Optional config setting to disable the automatic reset feature in favor of the reset command
- Optional config setting to reset the world on *any* player death, not just when all players die

### Changed

- Deleted worlds are now backed up in the `fahare-backups` folder by default (configurable)

## [1.0.1] - 2023-08-07

### Added

- MIT license

### Changed

- Made more log messages translatable
- De-duplicated error logs
- Switched log messages to use the world short name instead of the key to match vanilla logs

## [1.0.0] - 2023-08-06

### Added

- Automatic world reset when all online players die
- Support for Paper 1.19.3+
- English translation

[2.1.1]: https://github.com/edux2/Fahare_Extend/compare/v2.1.0...v2.1.1
[2.1.0]: https://github.com/edux2/Fahare_Extend/compare/v2.0.1...v2.1.0
[2.0.1]: https://github.com/edux2/Fahare_Extend/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/edux2/Fahare_Extend/compare/v1.4.0...v2.0.0
[1.4.0]: https://github.com/qixils/fahare/compare/v1.3.1...v1.4.0
[1.3.1]: https://github.com/qixils/fahare/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/qixils/fahare/compare/v1.2.1...v1.3.0
[1.2.1]: https://github.com/qixils/fahare/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/qixils/fahare/compare/v1.1.1...v1.2.0
[1.1.1]: https://github.com/qixils/fahare/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/qixils/fahare/compare/v1.0.1...v1.1.0
[1.0.1]: https://github.com/qixils/fahare/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/qixils/fahare/releases/tag/v1.0.0
