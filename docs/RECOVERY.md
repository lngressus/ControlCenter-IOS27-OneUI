# Recovery and rollback

> Status: `DEVICE_VALIDATION_REQUIRED`.

## App-level emergency switch

1. Open IOS27 Control Center.
2. Enable **Аварийный kill switch**.
3. Wait for the SystemUI report to refresh.
4. Verify the report says `killSwitch=true` and the installed hook count is zero.
5. Leave the switch enabled until the issue is understood.

The module listens for RemotePreferences changes and calls `unhook()` for every retained hook handle.

## If SystemUI is unstable

If the UI is not usable, use the recovery path provided by the installed root/module manager:

1. Disable IOS27 Control Center in the framework manager or disable its module package.
2. Reboot the device using the supported recovery route.
3. Confirm that stock SystemUI starts.
4. Collect the previous diagnostics and relevant logs only after removing personal notification content.
5. Keep the module disabled until the cause is identified.

Do not delete unrelated SystemUI data or reset the device as the first recovery action.

## CrashLoopGuard safe mode

The guard records SystemUI start times in device-protected storage. When the configured number of starts occurs inside the configured time window, the module does not install hooks. After SystemUI is stable for the configured duration, the recent start history is cleared.

When the app and framework service are available, use **Сбросить безопасный режим** to increment the reset nonce. The module observes that nonce and clears safe mode. If the app cannot connect, first restore normal framework service availability; do not edit internal guard JSON by hand.

## Full removal

1. Disable the module in the libxposed manager.
2. Reboot.
3. Uninstall the app APK through Android package management.
4. Verify that `com.android.systemui` works without the module.

## Validation requirement

The emergency switch, manager-level disable and safe-mode reset must each be exercised on the target device before the release can be described as recovery-tested.
