# Changelog

All notable changes to the SmartThings Cloud binding are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0-beta.3] - 2026-12-29

For **openHAB 5.3**. Everything in 1.11.0 below, on top of 2.0.0-beta.2: the air conditioner's `state` channel
and the thing type `device`. Both were tested by [@MB4210](https://github.com/MB4210) in 1.11.0-beta.2 (issue #8).
Built against the released openHAB 5.3.0, all 24 unit tests pass there. Not yet run on a live openHAB 5.3 by the author.

## [2.0.0-beta.2] - 2026-12-23

For **openHAB 5.3**. Everything in 1.7.0 and 1.10.0 below, on top of 2.0.0-beta.1. Built against the released
openHAB 5.3.0, all 19 unit tests pass there. Not yet run on a live openHAB 5.3 by the author.

## [2.0.0-beta.1] - 2026-11-26

For **openHAB 5.3** (snapshots and milestones from 2026-11-22 on). Same features as 1.6.0, which stays
the version for openHAB 5.0 - 5.2.

### Changed
- openHAB 5.3 moved to Jetty 12 / Jakarta EE 10 and removed the OSGi `HttpService`, so 1.6.0 does not start
  there. The authorization page (`/smartthingscloud`) is now a `jakarta.servlet` servlet published to the OSGi
  servlet whiteboard instead of being registered through the `HttpService`.

### Added
- `SmartThingsCloudServletTest`: the overview page, Samsung's error, the SmartApp lifecycle (PING, CONFIGURATION,
  INSTALL handing the tokens to the bridge) and a bad form POST - the same assertions pass on 1.6.0 and here.
  The authorization flow itself has not yet been run on a live openHAB 5.3.

## [1.11.0] - beta

### Added
- Air conditioner: `state` (advanced) - SmartThings' raw JSON with the current values, exactly as the
  binding read it at the last poll (issue #8, asked for by [@MB4210](https://github.com/MB4210)). It costs
  no extra request.
- New thing type `device`: any SmartThings device, also one the binding has no thing type for. One channel,
  `state`, with the raw status of every component (issue #8).

### Changed since 1.11.0-beta.1
- `state` held the device description (`GET /devices/{deviceId}`, no values), read once an hour. It is now
  the status.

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
