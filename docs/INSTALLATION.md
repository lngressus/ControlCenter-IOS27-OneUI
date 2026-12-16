# Installation

> Status: `DEVICE_VALIDATION_REQUIRED`.

## Requirements

- Samsung Galaxy A56 5G `SM-A566E`, Android 17 / API 37, One UI 9.0, build `A566EXXUEDZJ1` for the mapped firmware profile.
- Compatible libxposed framework with API 102 and remote preferences service enabled.
- Root/module environment configured by the device owner.
- A known recovery route that can disable the module without relying on SystemUI.

## Build from source

Use JDK 21 and run:

```bash
chmod +x gradlew scripts/build_in_codespace.sh
scripts/build_in_codespace.sh
```

The script prepares the Android command-line tools and required SDK packages when they are missing, runs unit tests and assembles debug and release APKs. Outputs and checksums are placed under `release/`.

For GitHub Actions, push the source branch and download the `IOS27ControlCenter-APKs` workflow artifact after a successful build.

## Install and scope

1. Install the release APK.
2. In the libxposed manager, enable the module.
3. Set its scope to `com.android.systemui` only. The packaged `scope.list` also declares that package.
4. Confirm API 102 compatibility in the manager.
5. Reboot the device or restart SystemUI through the device's supported management path.
6. Open IOS27 Control Center and wait for the service connection status.
7. Request diagnostics. Confirm device identity and inspect probe results before enabling customization.
8. Start with default Liquid Glass settings, then enable other supported effects one at a time.

## Permissions and data

The app does not request notification access, accessibility service access or usage access. Settings are published using libxposed RemotePreferences. A local backup is retained in the app's private preferences.

## First-run verification

Do not treat the module as active solely because it appears in the manager. The diagnostics report must show that signatures resolved and the SystemUI process completed startup. Perform the device-validation checklist in `COMPATIBILITY.md` before ordinary use.
