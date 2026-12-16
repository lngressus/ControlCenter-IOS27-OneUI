# Architecture

> Status: `DEVICE_VALIDATION_REQUIRED`.

## Runtime boundaries

```text
libxposed framework (API 102)
          |
          v
ModuleEntry
  |-- process name != com.android.systemui -> detach()
  |
  v
SystemUiHookEngine
  |-- SignatureProbe + :core HookPoint registry
  |-- CapabilityDetector / FeatureFlags
  |-- SettingsCodec / RemotePreferences
  |-- CrashLoopGuard / device-protected state
  |-- RuntimeFailureTracker
  |
  v
Compose and notification visual interceptors
```

The settings application uses the libxposed service to publish the settings document and emergency flags. Both the app and SystemUI module share `:core` to avoid independent settings, validation and diagnostics models.

## Modules

### `:core`

Contains the firmware target profile, hook registry, device support evaluator, feature dependencies, settings schema and migration, GlassColorMapper, LiquidGlassTokens, DiagnosticsCodec and CrashLoopGuard. This module remains unchanged by the release integration.

### `:module`

`ModuleEntry` is listed in `META-INF/xposed/java_init.list`. Its first lifecycle callback checks the process name and detaches outside SystemUI. When SystemUI's package class loader is ready, `SystemUiHookEngine` resolves the registry. A hook is installed only for a resolved `HOOK` method. `FIELD` members are read reflectively and `DEOPTIMIZE` entries are deoptimized only after successful probing.

The Compose bridge uses a per-thread `ComposeCallContext` stack to associate the color overloads called inside `BoxWithOutline`. The bridge rewrites visual colors only; it does not replace lambdas, modifiers that own pointer input, touch dispatch, or gesture handlers. Notification hooks alter tint, radii and an optional drawing rim.

Settings are read from the `ios27cc_settings` RemotePreferences group. The listener re-decodes settings as they change. The emergency switch unhooks installed handles. Runtime exceptions are recorded per `Feature` and make that feature pass through without transformation.

### `:app`

The Compose/Material 3 app edits the core settings model and publishes it through libxposed service RemotePreferences. Its local copy supports editing and export while the framework service is unavailable. Diagnostics broadcasts are accepted only when `DiagnosticsCodec` validates the report.

## API 102 metadata

`module.prop` declares minimum and target API 102, protective exception handling and static scope.
Automatic hot reload is not enabled: the entry point does not promise a reload migration path.
`scope.list` contains only `com.android.systemui`. `java_init.list` names the real `ModuleEntry`
class.

## Known integration boundaries

The supplied core registry contains no independent SystemUI hook points for arbitrary animation timing, tile-grid measurements or system performance governors. Corresponding app sections retain local preferences and display this boundary instead of claiming a system effect. The module reports solid-color fallback for the current border/background bridge; a runtime gradient Brush factory has not been validated.

## Safety properties

- The target process is checked before setup.
- No hook is guessed from a partial signature.
- The original chain is called exactly once on the normal path.
- The module changes drawing inputs only and preserves application callbacks and touch processing.
- Each hook transformation can fail back to the original chain.
- Hook handles are retained and unhooked on kill switch.
