package io.github.ios27cc.module

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import io.github.ios27cc.core.ModuleContract
import io.github.ios27cc.core.capability.CapabilityDetector
import io.github.ios27cc.core.capability.CapabilityReport
import io.github.ios27cc.core.capability.DeviceProfile
import io.github.ios27cc.core.capability.Feature
import io.github.ios27cc.core.capability.HookPoint
import io.github.ios27cc.core.capability.HookRole
import io.github.ios27cc.core.capability.ProbeSet
import io.github.ios27cc.core.capability.ProbeStatus
import io.github.ios27cc.core.capability.SupportLevel
import io.github.ios27cc.core.diagnostics.ContrastSummary
import io.github.ios27cc.core.diagnostics.DiagnosticsCodec
import io.github.ios27cc.core.diagnostics.DiagnosticsReport
import io.github.ios27cc.core.diagnostics.FillStrategy
import io.github.ios27cc.core.diagnostics.GuardSummary
import io.github.ios27cc.core.diagnostics.RimStrategy
import io.github.ios27cc.core.design.GlassColorMapper
import io.github.ios27cc.core.design.LiquidGlassTokens
import io.github.ios27cc.core.design.SurfacePaint
import io.github.ios27cc.core.flags.FeatureFlags
import io.github.ios27cc.core.settings.ActiveTintMode
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.DecodeResult
import io.github.ios27cc.core.settings.SettingsCodec
import io.github.ios27cc.core.safety.CrashLoopGuard
import io.github.ios27cc.core.safety.GuardState
import io.github.ios27cc.core.safety.GuardStateCodec
import io.github.ios27cc.module.hook.RuntimeFailureTracker
import io.github.ios27cc.module.hook.SignatureProbe
import io.github.ios27cc.module.hook.compose.ComposeCallContext
import io.github.ios27cc.module.hook.compose.ComposeColor
import io.github.ios27cc.module.hook.compose.SurfaceFrame
import io.github.ios27cc.module.hook.compose.SurfaceKind
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.max

/**
 * Runtime coordinator for SystemUI. Only members declared in the immutable :core HookPoint
 * registry are resolved; a missing or changed firmware signature leaves its dependent feature
 * untouched. Visual hooks never intercept touch dispatch, pointer input, or gesture callbacks.
 */
internal class SystemUiHookEngine(
    private val module: XposedModule,
    private val classLoader: ClassLoader,
) {
    private val preferences: SharedPreferences = module.getRemotePreferences(ModuleContract.PREFS_GROUP)
    private val hookHandles = CopyOnWriteArrayList<XposedInterface.HookHandle>()
    private val probeSet: ProbeSet = ProbeSet.probeAll(SignatureProbe(classLoader))
    private val capability: CapabilityReport = CapabilityDetector.detect(deviceProfile(), probeSet.results)
    private val failures = RuntimeFailureTracker(3) { feature, error ->
        module.log(Log.ERROR, ModuleContract.LOG_TAG, "Disabling $feature after repeated hook failures", error)
    }

    @Volatile
    private var settings: ControlCenterSettings = readSettings().settings

    @Volatile
    private var killSwitch: Boolean = preferences.getBoolean(ModuleContract.KEY_KILL_SWITCH, false)

    @Volatile
    private var guardState: GuardState = GuardState()

    @Volatile
    private var hooksInstalled = false

    @Volatile
    private var latestSourceSchema: Int? = readSettings().sourceSchema

    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == ModuleContract.KEY_SETTINGS_JSON ||
            key == ModuleContract.KEY_KILL_SWITCH || key == ModuleContract.KEY_GUARD_RESET_NONCE ||
            key == ModuleContract.KEY_REPORT_REQUEST_NONCE
        ) {
            refreshFromPreferences()
        }
    }

    fun start() {
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener)
        val resetNonce = preferences.getLong(ModuleContract.KEY_GUARD_RESET_NONCE, 0L)
        val loaded = loadGuardState()
        val reset = CrashLoopGuard.applyResetNonce(loaded, resetNonce) ?: loaded
        val configured = CrashLoopGuard.withSafetySettings(reset, settings.safety)
        val decision = CrashLoopGuard.onProcessStart(
            configured,
            SystemClock.elapsedRealtime(),
            System.currentTimeMillis(),
        )
        guardState = decision.state
        persistGuardState()
        if (decision.enteredSafeModeNow) {
            module.log(Log.ERROR, ModuleContract.LOG_TAG, "Crash-loop guard entered safe mode; no hooks installed")
        }
        if (decision.installHooks && !killSwitch && capability.supportLevel != SupportLevel.UNSUPPORTED) {
            installHooks()
        } else {
            module.log(
                Log.WARN,
                ModuleContract.LOG_TAG,
                "Hooks withheld: support=${capability.supportLevel}, safeMode=${guardState.safeMode}, killSwitch=$killSwitch",
            )
        }
        reportDiagnostics()
        val stableDelay = settings.safety.stableUptimeSeconds * 1000L
        Handler(Looper.getMainLooper()).postDelayed({
            if (hooksInstalled && !guardState.safeMode) {
                guardState = CrashLoopGuard.onStableUptime(guardState)
                persistGuardState()
            }
        }, stableDelay.toLong())
    }

    private fun refreshFromPreferences() {
        val decoded = readSettings()
        settings = decoded.settings
        latestSourceSchema = decoded.sourceSchema
        killSwitch = preferences.getBoolean(ModuleContract.KEY_KILL_SWITCH, false)
        guardState = CrashLoopGuard.withSafetySettings(guardState, settings.safety)
        val nonce = preferences.getLong(ModuleContract.KEY_GUARD_RESET_NONCE, guardState.acknowledgedResetNonce)
        guardState = CrashLoopGuard.applyResetNonce(guardState, nonce) ?: guardState
        persistGuardState()

        if (killSwitch || guardState.safeMode) {
            removeHooks()
        } else {
            installHooks()
        }
        reportDiagnostics()
    }

    private fun installHooks() {
        if (hooksInstalled || killSwitch || guardState.safeMode) return
        val enabled = FeatureFlags.resolve(
            settings = settings,
            capability = capability,
            killSwitch = killSwitch,
            safeMode = guardState.safeMode,
            runtimeDisabled = failures.disabledFeatures(),
        )
        if (!enabled.anyEnabled) return

        HookPoint.entries.forEach { point ->
            if (point.role != HookRole.HOOK || !probeSet.usable(point)) return@forEach
            val method = probeSet.method(point) ?: return@forEach
            val handler = handlerFor(point) ?: return@forEach
            try {
                val handle = module.hook(method)
                    .setId("ios27cc:${point.name}")
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(handler)
                hookHandles += handle
            } catch (error: Throwable) {
                module.log(Log.WARN, ModuleContract.LOG_TAG, "Could not hook ${point.displaySignature}", error)
            }
        }

        HookPoint.entries.filter { it.role == HookRole.DEOPTIMIZE && probeSet.usable(it) }
            .mapNotNull(probeSet::method)
            .forEach { method ->
                try {
                    module.deoptimize(method)
                } catch (error: Throwable) {
                    module.log(Log.WARN, ModuleContract.LOG_TAG, "Could not deoptimize ${method.name}", error)
                }
            }
        hooksInstalled = hookHandles.isNotEmpty()
        module.log(Log.INFO, ModuleContract.LOG_TAG, "Installed ${hookHandles.size} visual hook(s)")
    }

    private fun removeHooks() {
        hookHandles.forEach { handle ->
            runCatching { handle.unhook() }
                .onFailure { module.log(Log.WARN, ModuleContract.LOG_TAG, "Unable to remove hook", it) }
        }
        hookHandles.clear()
        hooksInstalled = false
        module.log(Log.WARN, ModuleContract.LOG_TAG, "All IOS27CC hooks removed; One UI visual behavior restored")
    }

    private fun handlerFor(point: HookPoint): XposedInterface.Hooker? = when (point) {
        HookPoint.QS_BOX_WITH_OUTLINE -> XposedInterface.Hooker { chain ->
            val enabled = isEnabled(Feature.QS_GLASS_SURFACES) ||
                isEnabled(Feature.QS_BRUSH_GRADIENTS) || isEnabled(Feature.QS_TILE_CORNERS)
            if (!enabled) return@Hooker chain.proceed()
            val frame = failures.guard(Feature.QS_GLASS_SURFACES) {
                createSurfaceFrame(chain.args)
            } ?: return@Hooker chain.proceed()
            val args = chain.args.toTypedArray()
            if (settings.tiles.enabled && isEnabled(Feature.QS_TILE_CORNERS)) {
                replaceCornerShape(args)
            }
            val context = ComposeCallContext.current()
            val kind = if (settings.tiles.enabled) SurfaceKind.TILE else SurfaceKind.OTHER
            context.pushKind(kind)
            context.pushFrame(frame)
            try {
                chain.proceed(args)
            } finally {
                context.popFrame()
                context.popKind()
            }
        }

        HookPoint.COMPOSE_BORDER_COLOR -> XposedInterface.Hooker { chain ->
            val original = chain.getArg(2) as? Long
            val frame = original?.let { ComposeCallContext.current().claimBorder(it) }
            if (frame == null || !isEnabled(Feature.QS_GLASS_SURFACES)) {
                chain.proceed()
            } else {
                val color = failures.guard(Feature.QS_GLASS_SURFACES) {
                    ComposeColor.fromArgb(frame.rimTop)
                } ?: return@Hooker chain.proceed()
                val args = chain.args.toTypedArray()
                args[2] = color
                chain.proceed(args)
            }
        }

        HookPoint.COMPOSE_BACKGROUND_COLOR -> XposedInterface.Hooker { chain ->
            val original = chain.getArg(1) as? Long
            val frame = original?.let { ComposeCallContext.current().claimBackground(it) }
            if (frame == null || !isEnabled(Feature.QS_GLASS_SURFACES)) {
                chain.proceed()
            } else {
                val color = failures.guard(Feature.QS_GLASS_SURFACES) {
                    ComposeColor.fromArgb(frame.fill?.bottom ?: ComposeColor.TRANSPARENT.toInt())
                } ?: return@Hooker chain.proceed()
                val args = chain.args.toTypedArray()
                args[1] = color
                chain.proceed(args)
            }
        }

        HookPoint.QS_ROUND_ICON -> XposedInterface.Hooker { chain ->
            if (!isEnabled(Feature.QS_GLASS_SURFACES) || !settings.roundButtons.enabled) {
                return@Hooker chain.proceed()
            }
            val args = chain.args.toTypedArray()
            val packed = args.getOrNull(4) as? Long ?: return@Hooker chain.proceed()
            val mapped = failures.guard(Feature.QS_GLASS_SURFACES) {
                mapActiveColor(packed, settings.roundButtons.activeTint)
            } ?: return@Hooker chain.proceed()
            args[4] = ComposeColor.fromArgb(mapped)
            chain.proceed(args)
        }

        HookPoint.QS_SLIDER_TRACK_DRAW -> XposedInterface.Hooker { chain ->
            if (!isEnabled(Feature.QS_SLIDER_STYLE) || !settings.sliders.glassTrack) {
                return@Hooker chain.proceed()
            }
            val args = chain.args.toTypedArray()
            val originalStart = (args.getOrNull(4) as? Long)?.let(ComposeColor::toArgbOrNull)
                ?: return@Hooker chain.proceed()
            val originalEnd = (args.getOrNull(5) as? Long)?.let(ComposeColor::toArgbOrNull)
                ?: return@Hooker chain.proceed()
            val originalThumb = (args.getOrNull(6) as? Long)?.let(ComposeColor::toArgbOrNull)
                ?: return@Hooker chain.proceed()
            val paint = failures.guard(Feature.QS_SLIDER_STYLE) {
                GlassColorMapper.sliderPaint(originalStart, originalEnd, originalThumb, settings.sliders)
            } ?: return@Hooker chain.proceed()
            args[4] = ComposeColor.fromArgb(paint.start)
            args[5] = ComposeColor.fromArgb(paint.end)
            args[6] = ComposeColor.fromArgb(paint.thumb)
            chain.proceed(args)
        }

        HookPoint.QS_SEE_THROUGH_CONTAINER -> XposedInterface.Hooker { chain ->
            if (!isEnabled(Feature.QS_SEE_THROUGH_CONTROL) || settings.panel.seeThroughEnabled) {
                return@Hooker chain.proceed()
            }
            val args = chain.args.toTypedArray()
            args[1] = false
            chain.proceed(args)
        }

        HookPoint.NOTIF_BG_SET_TINT -> XposedInterface.Hooker { chain ->
            if (!isEnabled(Feature.NOTIFICATION_GLASS)) return@Hooker chain.proceed()
            val tint = chain.getArg(0) as? Int ?: return@Hooker chain.proceed()
            val mapped = failures.guard(Feature.NOTIFICATION_GLASS) {
                GlassColorMapper.notificationTint(
                    tint,
                    LiquidGlassTokens.resolve(settings).notification(isDarkTheme()),
                    settings.notifications.keepColorized,
                    settings.accessibility.contrastLevel,
                )
            } ?: return@Hooker chain.proceed()
            val args = chain.args.toTypedArray()
            args[0] = mapped
            chain.proceed(args)
        }

        HookPoint.NOTIF_BG_SET_RADIUS -> XposedInterface.Hooker { chain ->
            if (!isEnabled(Feature.NOTIFICATION_CORNERS)) return@Hooker chain.proceed()
            val args = chain.args.toTypedArray()
            val density = systemDensity()
            val maxRadius = LiquidGlassTokens.NOTIFICATION_MAX_RADIUS_DP * density
            args[0] = GlassColorMapper.scaledRadius(
                (args[0] as? Float) ?: return@Hooker chain.proceed(),
                settings.notifications.cornerScalePercent,
                maxRadius,
            )
            args[1] = GlassColorMapper.scaledRadius(
                (args[1] as? Float) ?: return@Hooker chain.proceed(),
                settings.notifications.cornerScalePercent,
                maxRadius,
            )
            chain.proceed(args)
        }

        HookPoint.NOTIF_BG_ON_DRAW -> XposedInterface.Hooker { chain ->
            val result = chain.proceed()
            if (isEnabled(Feature.NOTIFICATION_RIM)) {
                val view = chain.thisObject as? View
                val canvas = chain.getArg(0) as? Canvas
                if (view != null && canvas != null) {
                    failures.guard(Feature.NOTIFICATION_RIM) {
                        drawNotificationRim(view, canvas)
                        true
                    }
                }
            }
            result
        }

        else -> null
    }

    private fun createSurfaceFrame(args: List<Any?>): SurfaceFrame? {
        val border = args.getOrNull(3) as? Long ?: return null
        val background = args.getOrNull(4) as? Long ?: return null
        val originalArgb = ComposeColor.toArgbOrNull(background) ?: return null
        val resolved = LiquidGlassTokens.resolve(settings).panel(isDarkTheme())
        val paint = GlassColorMapper.surfaceFor(
            originalArgb,
            resolved,
            settings.tiles.activeTint,
            settings.accessibility.contrastLevel,
            settings.glass.gradientBrush,
        )
        return SurfaceFrame(
            borderColor = border,
            backgroundColor = background,
            fill = paint,
            rimTop = resolved.rimTop,
            rimBottom = resolved.rimBottom,
            gradientRim = settings.glass.gradientBrush,
        )
    }

    private fun replaceCornerShape(args: Array<Any?>) {
        val method = probeSet.method(HookPoint.COMPOSE_ROUNDED_PERCENT) ?: return
        val replacement = runCatching { method.invoke(null, settings.tiles.cornerPercent) }.getOrNull() ?: return
        if (args.size > 5) args[5] = replacement
    }

    private fun mapActiveColor(packed: Long, tintMode: ActiveTintMode): Int {
        val original = ComposeColor.toArgbOrNull(packed) ?: return packed.ushr(32).toInt()
        val resolved = LiquidGlassTokens.resolve(settings).panel(isDarkTheme())
        return GlassColorMapper.surfaceFor(
            original,
            resolved,
            tintMode,
            settings.accessibility.contrastLevel,
            settings.glass.gradientBrush,
        ).bottom
    }

    private fun drawNotificationRim(view: View, canvas: Canvas) {
        if (view.width <= 0 || view.height <= 0) return
        val top = readField(HookPoint.NOTIF_BG_FIELD_CLIP_TOP, view) as? Int ?: 0
        val bottom = readField(HookPoint.NOTIF_BG_FIELD_CLIP_BOTTOM, view) as? Int ?: 0
        val radii = readField(HookPoint.NOTIF_BG_FIELD_CORNER_RADII, view) as? FloatArray
        val defaultRadius = 18f * systemDensity()
        val radius = radii?.firstOrNull()?.takeIf { it > 0f } ?: defaultRadius
        val inset = max(0.5f, settings.glass.rimWidthDp * systemDensity() / 2f)
        val tokens = LiquidGlassTokens.resolve(settings).notification(isDarkTheme())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = settings.glass.rimWidthDp * systemDensity()
            color = tokens.rimTop
        }
        val rect = RectF(inset, max(top.toFloat(), inset), view.width - inset, view.height - max(bottom.toFloat(), inset))
        if (rect.width() <= 0f || rect.height() <= 0f) return
        val save = canvas.save()
        try {
            canvas.clipRect(0f, top.toFloat(), view.width.toFloat(), (view.height - bottom).toFloat())
            canvas.drawRoundRect(rect, radius, radius, paint)
        } finally {
            canvas.restoreToCount(save)
        }
    }

    private fun readField(point: HookPoint, receiver: Any): Any? =
        runCatching { probeSet.field(point)?.get(receiver) }.getOrNull()

    private fun isEnabled(feature: Feature): Boolean {
        if (killSwitch || guardState.safeMode) return false
        val flags = FeatureFlags.resolve(
            settings,
            capability,
            killSwitch,
            guardState.safeMode,
            failures.disabledFeatures(),
        )
        return flags.isEnabled(feature)
    }

    private fun readSettings(): SettingsSnapshot {
        val json = preferences.getString(ModuleContract.KEY_SETTINGS_JSON, null)
        return when (val result = SettingsCodec.decode(json.orEmpty())) {
            is DecodeResult.Success -> SettingsSnapshot(result.settings, result.sourceSchemaVersion)
            is DecodeResult.Failure -> SettingsSnapshot(ControlCenterSettings.DEFAULT, null)
        }
    }

    private fun loadGuardState(): GuardState {
        val context = currentApplicationContext() ?: return GuardState()
        val file = File(context.createDeviceProtectedStorageContext().filesDir, ModuleContract.GUARD_FILE_NAME)
        return GuardStateCodec.decode(runCatching { file.takeIf(File::exists)?.readText() }.getOrNull())
    }

    private fun persistGuardState() {
        val context = currentApplicationContext() ?: return
        val file = File(context.createDeviceProtectedStorageContext().filesDir, ModuleContract.GUARD_FILE_NAME)
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(GuardStateCodec.encode(guardState))
        }.onFailure {
            module.log(Log.WARN, ModuleContract.LOG_TAG, "Crash guard state could not be persisted", it)
        }
    }

    private fun currentApplicationContext(): Context? = runCatching {
        val activityThread = Class.forName("android.app.ActivityThread")
        val currentApplication = activityThread.getDeclaredMethod("currentApplication")
        currentApplication.isAccessible = true
        currentApplication.invoke(null) as? Application
    }.getOrNull()

    private fun deviceProfile(): DeviceProfile = DeviceProfile(
        manufacturer = Build.MANUFACTURER.orEmpty(),
        model = Build.MODEL.orEmpty(),
        device = Build.DEVICE.orEmpty(),
        sdkInt = Build.VERSION.SDK_INT,
        oneUiVersion = systemProperty("ro.build.version.oneui")?.toIntOrNull(),
        buildIncremental = Build.VERSION.INCREMENTAL.orEmpty(),
        buildDisplay = Build.DISPLAY.orEmpty(),
        fingerprint = Build.FINGERPRINT.orEmpty(),
    )

    private fun systemProperty(name: String): String? = runCatching {
        val type = Class.forName("android.os.SystemProperties")
        type.getDeclaredMethod("get", String::class.java).invoke(null, name) as? String
    }.getOrNull()?.takeIf(String::isNotBlank)

    private fun isDarkTheme(): Boolean {
        val context = currentApplicationContext() ?: return true
        return (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    private fun systemDensity(): Float =
        currentApplicationContext()?.resources?.displayMetrics?.density ?: 1f

    private fun reportDiagnostics() {
        val resolved = LiquidGlassTokens.resolve(settings)
        val decisions = FeatureFlags.resolve(
            settings = settings,
            capability = capability,
            killSwitch = killSwitch,
            safeMode = guardState.safeMode,
            runtimeDisabled = failures.disabledFeatures(),
        )
        val dark = resolved.panelDark
        val light = resolved.panelLight
        val notificationDark = resolved.notificationDark
        val notificationLight = resolved.notificationLight
        val report = DiagnosticsReport(
            generatedAtEpochMs = System.currentTimeMillis(),
            moduleVersionName = MODULE_VERSION,
            moduleVersionCode = MODULE_VERSION_CODE,
            processName = ModuleContract.SYSTEMUI_PACKAGE,
            frameworkName = runCatching { module.frameworkName }.getOrDefault("unknown"),
            frameworkVersion = runCatching { module.frameworkVersion }.getOrDefault("unknown"),
            frameworkVersionCode = runCatching { module.frameworkVersionCode }.getOrDefault(0L),
            apiVersion = runCatching { module.apiVersion }.getOrDefault(102),
            remotePreferencesAvailable = true,
            device = deviceProfile(),
            supportLevel = capability.supportLevel,
            probes = capability.probes.values.toList(),
            features = decisions.decisions.values.toList(),
            hooksInstalled = hookHandles.size,
            hooksFailed = capability.probes.values.count { it.status == ProbeStatus.ERROR },
            fillStrategy = FillStrategy.SOLID_COLOR,
            rimStrategy = RimStrategy.SOLID_COLOR,
            killSwitch = killSwitch,
            guard = GuardSummary(
                safeMode = guardState.safeMode,
                safeModeEntries = guardState.safeModeEntries,
                recentStarts = guardState.recentStartsElapsedMs.size,
                lastStartWallMs = guardState.lastStartWallMs,
            ),
            settingsSourceSchema = latestSourceSchema,
            settingsIssueCount = 0,
            runtimeFailures = failures.snapshot(),
            contrast = ContrastSummary(
                target = settings.accessibility.contrastLevel.textRatio,
                panelDark = dark.achievedContrast,
                panelLight = light.achievedContrast,
                notificationDark = notificationDark.achievedContrast,
                notificationLight = notificationLight.achievedContrast,
            ),
        )
        val context = currentApplicationContext() ?: return
        val intent = Intent(ModuleContract.ACTION_MODULE_REPORT)
            .setPackage(MODULE_APP_PACKAGE)
            .putExtra(ModuleContract.EXTRA_REPORT_JSON, DiagnosticsCodec.encode(report))
        runCatching { context.sendBroadcast(intent) }
            .onFailure { module.log(Log.WARN, ModuleContract.LOG_TAG, "Diagnostics broadcast failed", it) }
    }

    private data class SettingsSnapshot(
        val settings: ControlCenterSettings,
        val sourceSchema: Int?,
    )

    companion object {
        private const val MODULE_VERSION = "1.0.0"
        private const val MODULE_VERSION_CODE = 1L
        private const val MODULE_APP_PACKAGE = "io.github.ios27cc.app"
    }
}
