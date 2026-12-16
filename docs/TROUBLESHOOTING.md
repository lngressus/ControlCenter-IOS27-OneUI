# Troubleshooting

> Status: `DEVICE_VALIDATION_REQUIRED`.

## Framework service is not connected

Check that a supported libxposed framework is installed, API 102 is available, the module is enabled and its scope includes `com.android.systemui`. Restart the app after framework changes. The local settings copy remains editable, but it cannot update SystemUI until RemotePreferences service is connected.

## SystemUI reports unsupported

Compare the live device profile with `SM-A566E`, API 37, One UI 9.0 and build `A566EXXUEDZJ1`. A mismatch may result in `COMPATIBLE`, `PARTIAL` or `UNSUPPORTED`. The probe report is authoritative for the signatures present in the running class loader; do not copy signatures from unrelated builds.

## A hook point is missing

`SignatureProbe` requires the expected owner class and parameter types. A relocated Kotlin name is accepted only if the base name and parameter types still match. Otherwise the dependent feature stays disabled. Gather the diagnostics report and compare the decompiled method signature against the existing registry before proposing changes.

## Appearance remains stock

Confirm the main module switch is enabled, kill switch is off, CrashLoopGuard is not in safe mode and the selected feature is available. Then inspect feature reasons in the diagnostics JSON. A feature can be unavailable even when the device model matches.

## Notification cards have clipped edges

Turn off notification rim first. The drawing path reads the known clipping fields and clips its custom stroke, but firmware-level validation is still required for grouped, heads-up and expanded notifications.

## Settings do not update live

Confirm the service connection. The app writes `settings_json` to the `ios27cc_settings` remote group and SystemUI listens for preference changes. Request a new report after reconnecting.

## App cannot import a JSON file

The document must be a JSON object with format `ios27cc-settings` and a supported schema version. The decoder rejects oversized, malformed or newer unsupported documents and validates all values before applying them.

## How to collect a useful report

Open the diagnostics section, request a report, and copy its plain-text representation. Include the device build and framework API. Remove notification content and private data before sharing.
