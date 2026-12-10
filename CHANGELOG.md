# Changelog

All notable changes to the SmartThings Cloud binding are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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
