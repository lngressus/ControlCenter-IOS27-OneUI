# Test and release report

> **Release state: `DEVICE_VALIDATION_REQUIRED`.**

## Source inventory

- Existing `:core` test source contains 56 JUnit `@Test` methods across settings codec/validation, diagnostics, color math, glass mapping, capability/flags and crash-loop behavior.
- New `:module` tests cover packed Compose color conversion, Compose call-context claims, signature resolution and runtime failure tracking.
- No source specification file named `IOS27_CONTROL_CENTER_FULL_RELEASE_SPEC.md` was present in the supplied ZIP. Therefore exact section 8/12/13 acceptance criteria could not be independently cross-checked.

## Validation status in this work session

| Check | Result |
|---|---|
| ZIP extraction and source inventory | Completed |
| `:core` source preserved | Completed |
| XML well-formedness (`xml.etree.ElementTree`) | Passed |
| Android resource-reference presence audit | Passed |
| Manifest and Xposed entry class consistency | Passed |
| Version-catalog TOML parsing | Passed |
| Shell syntax (`bash -n`) | Passed |
| Unfinished-marker source scan | Passed; no matches |
| Gradle `test` | Blocked before Gradle initialisation: wrapper download failed with `UnknownHostException: services.gradle.org`; no Android SDK is installed |
| `assembleDebug` / `assembleRelease` | Blocked before Gradle initialisation: wrapper download failed with `UnknownHostException: services.gradle.org`; no Android SDK is installed |
| aapt2 resource compilation | Not executed: Android SDK and Build Tools are unavailable |
| Install on SM-A566E | Not performed |
| SystemUI runtime behavior | Not performed |
| Swipe, notification clipping and crash recovery tests | Not performed |

## Added module test cases

- Compose ARGB packing and unpacking, transparent value, offset bit layout and non-sRGB rejection.
- Nested call frames, exact color claim and one-time claim behavior.
- Failure threshold, per-feature isolation, guard fallback and successful-value behavior.
- Exact method/field lookup, mismatch detection and missing-class handling.

## Target-device checklist

On `SM-A566E / A566EXXUEDZJ1`:

1. Confirm API 102 and SystemUI-only scope.
2. Confirm package process name and immediate detach behavior in non-target process.
3. Verify SystemUI cold start and warm restart.
4. Review every signature probe.
5. Verify light/dark theme color contrast.
6. Verify tile states, brightness slider and volume slider.
7. Verify notifications in collapsed, expanded, grouped and heads-up states.
8. Verify left/right One UI gestures and touch handling.
9. Verify remote settings update while SystemUI remains alive.
10. Verify kill switch removes all retained hook handles.
11. Verify runtime failure disables only the affected feature.
12. Verify CrashLoopGuard safe mode and nonce reset.
13. Verify JSON export/import and default reset.
14. Reboot once more with the desired settings enabled.

## Conclusion

The archive is a source integration candidate, not a device-certified release. Build, aapt2, APK installation and the full device checklist must pass before changing this report to a validated status.
