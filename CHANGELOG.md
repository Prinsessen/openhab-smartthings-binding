# Changelog

All notable changes to the SmartThings Cloud binding are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- `refrigerator` thing type (beta): the binding's first multi-component device.
  Doors, temperature and setpoint (read/write, with the allowed range) per
  compartment as channel groups (`cooler`, `freezer`, `cvroom`, `onedoor`),
  Power Cool / Power Freeze, vacation mode, power and energy, water filter.
  Reads `/devices/{id}/status` (every component) and skips the compartments
  the fridge lists in `custom.disabledComponents` and the capabilities in
  `custom.disabledCapabilities`. Built from three status dumps (issue #3);
  writes await a tester. JUnit test replays the dumps' shape.
- Refrigerator door times (1.9.0-beta.2, issue #3): `doorLastOpened` and
  `doorLastClosed` on `main` and every compartment, from the timestamp
  SmartThings puts on `contactSensor.contact`.
- `dryer` thing type (beta, from `feature/dryer-support`, 1.7.0-beta.2) in the
  same JAR as the refrigerator, so one beta covers both (issue #3 asked for it).

### Changed
- A refrigerator thing gets the channels its thing type declares and it lacks
  when it starts: a thing made in the UI with an earlier beta would otherwise
  never show a channel added later.

## [1.10.0] - 2026-12-22

(1.8.0 and 1.9.0 are reserved for the dishwasher and refrigerator betas, which are not released.)

### Added
- Air conditioner (issue #8, asked for and tested by [@MB4210](https://github.com/MB4210)):
  `humidity`, `volume` (beep volume, settable), `autoClean` (settable), `autoCleanProgress`,
  `autoCleanState`, `filterAlarmThreshold` (settable, only to an interval the unit supports),
  `filterUsage`, `filterStatus`, `softwareVersion`, `firmwareVersion1`, `firmwareVersion2` and
  `lastUpdate` (the time of the last valid status). A thing created with an older version gets
  the new channels when it starts.
- Air conditioner: `display` - the indoor unit's display light on or off. Write-only (`execute`
  `mode/vs/0`; Samsung's `Light_Off` turns it ON): the channel shows the last value sent, and ON
  when the unit switches on, since the display always comes on with it.

### Changed
- Air conditioner: the shortest polling interval is 6 s (was 10 s). SmartThings
  allows 12 status reads per minute per device.

### Tested
- [@MB4210](https://github.com/MB4210) confirmed every new channel, including the writes and the
  display light, on his Samsung WindFree units.

## [1.7.0] - 2026-12-10

### Added
- Combo washer/dryer support on the `washer` thing: `cycleType`, `jobPhase`,
  `scheduledPhases`, `washingProgress`, `dryingProgress`, `dryLevel` and
  `dryingTime`, populated when the machine has the dryer capabilities (issue #6,
  tested by [@shabetai](https://github.com/shabetai)). `cycleType` comes from the
  scheduled phases; Samsung's own value said `dryingOnly` during the washing phase
  of a wash+dry and is used only when there is no plan. `washingProgress` /
  `dryingProgress` stay NULL on models that do not fill them.

### Fixed
- Main UI listed the binding with "No thing types can be added": the add-on
  descriptor id was `binding-smartthingscloud` instead of `smartthingscloud`
  (issue #1).
- Washer `completionTime` crept forward by one polling interval on every poll
  (derived as now + remaining minutes each time); it is now re-derived only when
  the remaining minutes change, so it no longer floods the event log and
  persistence.

## [1.6.0] - 2026-08-08

### Added
- Support for Samsung SmartThings air conditioners (`airConditioner` thing type),
  including power, mode, target temperature and fan mode channels
  (contributed by [@phiba2](https://github.com/phiba2), PR #5).

## [1.5.0] - 2026-05-02

### Added
- `scene` thing type — execute SmartThings scenes via a switch channel.

### Security
- Removed private redirect domain and hardcoded client secret from defaults.

### Documentation
- Use placeholder values in the scene example.

## [1.4.0] - 2026-05-01

### Added
- Initial release of the SmartThings Cloud binding.
- OAuth2 PKCE authorization using the built-in client ID (no developer app required).
- Thing types: `washer`, `television`, `presence`, `lightSensor`.

[1.7.0]: https://github.com/Prinsessen/openhab-smartthings-binding/releases/tag/v1.7.0
[1.6.0]: https://github.com/Prinsessen/openhab-smartthings-binding/releases/tag/v1.6.0
[1.5.0]: https://github.com/Prinsessen/openhab-smartthings-binding/releases/tag/v1.5.0
[1.4.0]: https://github.com/Prinsessen/openhab-smartthings-binding/releases/tag/v1.4.0
