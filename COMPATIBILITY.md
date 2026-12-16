# Compatibility and device validation

> **Current status: `DEVICE_VALIDATION_REQUIRED`.**
>
> This repository contains a source integration for one firmware profile. It is not a claim that
> the APK has already been built, installed, or validated on physical hardware.

## Mapped target

| Property | Expected value |
|---|---|
| Device | Samsung Galaxy A56 5G |
| Model | `SM-A566E` |
| Android | Android 17 / API 37 |
| One UI | 9.0 |
| Build incremental | `A566EXXUEDZJ1` |
| Hook framework | libxposed API 102 |
| Declared scope | `com.android.systemui` |

The authoritative target, `HookPoint` registry, and capability rules remain in `:core`. The module
does not silently substitute guessed signatures for missing members. A relocated Kotlin-mangled
name is accepted only when the base method name and all parameter types still match.

## Compatibility policy

- Exact mapped target and successful probes: `TARGET_FIRMWARE`.
- Samsung One UI 9 / Android 17 with successful feature-specific probes: `COMPATIBLE` or `PARTIAL`.
- Missing individual points disable only dependent features.
- Unsupported device profile: no visual hooks are installed.
- Other Samsung models, firmware builds, Android releases, and One UI versions are not certified by
  this source integration.

## SM-A566E validation checklist

Run this checklist on a clean test setup before treating the module as a release:

1. Record model, Android API, One UI version, build incremental, build display and fingerprint.
2. Confirm the installed framework exposes libxposed API 102.
3. Confirm the module's effective scope contains `com.android.systemui` and no other package.
4. Confirm the `ModuleEntry` callback detaches immediately in a non-SystemUI process.
5. Confirm SystemUI reaches `onPackageReady` and reports the expected process/class loader.
6. Capture every `SignatureProbe` result and compare it with the checked-in `:core` registry.
7. Confirm missing/mismatched members leave their dependent surfaces unchanged.
8. Confirm a cold SystemUI start with all module settings at defaults.
9. Confirm warm SystemUI restart and the configured CrashLoopGuard stable-uptime reset.
10. Confirm clear, frost, graphite and custom tints in light and dark theme.
11. Confirm quick-setting tile inactive/active colors and corner geometry.
12. Confirm brightness and volume controls still respond normally during drag.
13. Confirm standard left-edge and right-edge One UI swipe gestures remain unchanged.
14. Confirm notification tint, clipping, grouping, collapsed, expanded and heads-up states.
15. Confirm settings edits arrive through RemotePreferences without restarting SystemUI.
16. Confirm the diagnostics report reflects the active settings, feature decisions and probe results.
17. Confirm the kill switch unhooks all retained handles and stock drawing returns.
18. Induce a controlled hook transformation failure in a test build and verify per-feature fallback.
19. Confirm CrashLoopGuard safe mode and reset nonce behavior.
20. Export settings JSON, import it back, reject malformed/unsupported JSON and reset defaults.
21. Reboot with the module enabled and repeat the cold-start and recovery checks.

## Current source integration limits

The existing `:core` registry does not provide independently verified hook points for general
SystemUI animation timing, quick-settings grid measurement, or system performance governor control.
The corresponding app sections store local preferences and explicitly disclose that they do not
alter those SystemUI behaviors.

The current Compose color bridge uses a solid-color fallback. The `:core` model contains gradient
tokens and Brush probe definitions, but a production Brush construction/replacement path has not
been established or validated here. Do not treat the gradient toggle as proof of a runtime gradient
until a device test verifies it.

## Validation status record

- Python XML well-formedness and resource-reference checks: passed in the packaging session.
- Manifest and `META-INF/xposed/java_init.list` class-name checks: passed.
- Shell syntax and version-catalog TOML parsing: passed.
- Gradle test tasks, APK assembly, aapt2 compilation, installation and all hardware checks:
  **not run** in the current environment.
- Required final state: `DEVICE_VALIDATION_REQUIRED` until the checklist above is completed.
