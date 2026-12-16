# Security policy

## Supported scope

The runtime is declared only for `com.android.systemui`. `ModuleEntry` immediately detaches for every other process. The static Xposed scope file contains only `com.android.systemui`.

## Runtime safeguards

- All target methods and fields are resolved by exact class, member name and parameter types before hooking.
- A relocated Kotlin-mangled name is accepted only when its base name and parameter types match.
- Missing or incompatible members disable dependent features instead of guessing a replacement.
- Hook callbacks use the protective exception mode. Transformations are isolated and counted by `RuntimeFailureTracker`.
- A feature is no longer transformed after the configured failure threshold is reached.
- The kill switch unhooks every installed visual interceptor.
- `CrashLoopGuard` can enter safe mode after repeated SystemUI starts and stores state in device-protected storage when a SystemUI application context is available.
- Touch dispatch, pointer-input handlers and gesture callbacks are not hooked.

## Data handling

The module reads settings from libxposed RemotePreferences. Settings JSON is bounded and validated by `SettingsCodec`; diagnostics JSON is bounded and validated by `DiagnosticsCodec`. The app keeps a local settings copy to make recovery possible when the framework service is unavailable. No account, location or telemetry collection is implemented.

## Reporting a security issue

Do not publish an exploit or a device-specific crash reproduction before maintainers can investigate it. Include the app version, framework version/API, device model, Android build fingerprint, relevant `DiagnosticsCodec` output and the smallest reproducible sequence. Remove notification contents, personal identifiers and other private information before sharing logs.

## Validation status

`DEVICE_VALIDATION_REQUIRED`. Source-level safeguards do not replace a review of the final APK and a physical-device recovery test.
