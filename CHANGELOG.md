# Changelog

<a id="v1.4.2"></a>
## [Interval Timer (Privacy Friendly) v1.4.2] - 2026-12-16

### Changed & Fixed
- Changed the background phase-change floating/heads-up popup banner auto-dismiss duration from 10 seconds to 5 seconds.
- Added an always-on persistent foreground workout notification in the swipe-down notification shade showing the active preset/phase, remaining sets, live `mm:ss` countdown, and Pause/Resume controls from second 0 (`FOREGROUND_SERVICE_IMMEDIATE`), decoupled from the 5-second background phase-change popup so dismissing or timing out the popup never removes the shade timer or stops foreground service protection.
- Fixed multi-workout lifecycle and background-freeze bugs when switching between presets (e.g., "Small" → "Large" → "Small"): paired `WorkoutActivity` `onStart()`/`onStop()` service binding symmetrically, prevented `MainActivity.onDestroy()` and delayed previous-session `WorkoutActivity.onDestroy()` callbacks from stopping or clobbering active workouts, added `singleTask` `onNewIntent` UI/session reset, cleanly canceled prior `CountDownTimer`s/callbacks on `startWorkout()`, and held a bounded `PARTIAL_WAKE_LOCK` during active unpaused countdowns.


<a id="v1.4.1"></a>
## [Interval Timer (Privacy Friendly) v1.4.1] - 2026-12-11

### Changed & Fixed
- Added configurable `START IN` (`[-] 00 : 00 [+]`) stepper on Quickstart and per-preset in Add/Edit Preset, defaulting to `00 : 00` so workouts jump immediately into `WORK` unless a start countdown is set.
- Added full-color 10-second floating top phase-change banner overlay (`SYSTEM_ALERT_WINDOW`) with swipe-to-dismiss, Pause/Resume, and Close controls (and cleaned up the fallback foreground notification to remove duplicate icons and fill 100% of the card background).


<a id="v1.4.0"></a>
## [Interval Timer (Privacy Friendly) v1.4.0] - 2026-12-11

### Added
- Added saved workout presets (`YOUR PRESETS`) on the home screen with one-touch `START`, total workout duration calculation, preset creation/editing/duplication/sharing/reordering, and SQLite persistence compatible with Privacy Friendly Backup.
- Redesigned the home screen `Quickstart` card with collapsible header, `[-]` / `[+]` steppers for `SETS`, `WORK`, and `REST`, one-tap `SAVE` as preset, and `START` bar.
- Redesigned the active workout view with full-screen phase color coding, remaining set counter, and `mm:ss` countdown display.
- Fixed Android 8+ notification channel initialization in `PFIntervalTimer` and added color-coded phase-change heads-up pop-up banner (`[sets] - mm:ss` with Pause/Resume and Dismiss) that auto-hides after 10 seconds or when swiped away.


<a id="v1.3"></a>
## [Interval Timer (Privacy Friendly) v1.3](https://github.com/SecUSo/privacy-friendly-interval-timer/releases/tag/v1.3) - 2023-09-26

## What's Changed
* Feature/backup integration by [@coderPaddyS](https://github.com/coderPaddyS) in [#43](https://github.com/SecUSo/privacy-friendly-interval-timer/pull/43)

## New Contributors
* [@coderPaddyS](https://github.com/coderPaddyS) made their first contribution in [#43](https://github.com/SecUSo/privacy-friendly-interval-timer/pull/43)

**Full Changelog**: https://github.com/SecUSo/privacy-friendly-interval-timer/compare/v1.2...v1.3

[Changes][v1.3]


<a id="v1.2"></a>
## [Interval Timer (Privacy Friendly) v1.2](https://github.com/SecUSo/privacy-friendly-interval-timer/releases/tag/v1.2) - 2020-05-02

- Enabled more flexible user control of training/break times and set number.
- Smaller UI improvements
- Added adaptive icon
- Notification fixes


[Changes][v1.2]


<a id="v1.0.2"></a>
## [Privacy Friendly Interval Timer v1.0.2](https://github.com/SecUSo/privacy-friendly-interval-timer/releases/tag/v1.0.2) - 2018-03-09

Google added to BuildScript

[Changes][v1.0.2]


<a id="v1.0.1"></a>
## [Privacy Friendly Interval Timer v1.0.1](https://github.com/SecUSo/privacy-friendly-interval-timer/releases/tag/v1.0.1) - 2018-03-06

Privacy Friendly Interval Timer supports the user during his/her circuit training session and helps him achieve his/her training goals. In order to support the user during his training, the app provides stopwatches, which can be configured according to the user’s own training and resting phases. In addition, the app reminds the user of previously defined training sessions via a notification. To check the user’s goals and to recognize training progress, the app offers the possibility to retrieve statistics about the training times and the calories burned in a daily, weekly or monthly overview. 

This App requires minimal permissions and is part of the Privacy Friendly Apps group
developed by the research group SECUSO at Technische Universität Darmstadt. 


[Changes][v1.0.1]


[v1.3]: https://github.com/SecUSo/privacy-friendly-interval-timer/compare/v1.2...v1.3
[v1.2]: https://github.com/SecUSo/privacy-friendly-interval-timer/compare/v1.0.2...v1.2
[v1.0.2]: https://github.com/SecUSo/privacy-friendly-interval-timer/compare/v1.0.1...v1.0.2
[v1.0.1]: https://github.com/SecUSo/privacy-friendly-interval-timer/tree/v1.0.1

<!-- Generated by https://github.com/rhysd/changelog-from-release v3.9.0 -->
