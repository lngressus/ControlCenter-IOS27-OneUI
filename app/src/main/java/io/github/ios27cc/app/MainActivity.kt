package io.github.ios27cc.app

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.ios27cc.core.capability.TargetDevice
import io.github.ios27cc.core.diagnostics.DiagnosticsCodec
import io.github.ios27cc.core.settings.ActiveTintMode
import io.github.ios27cc.core.settings.ControlCenterSettings
import io.github.ios27cc.core.settings.ContrastLevel
import io.github.ios27cc.core.settings.CornerStyle
import io.github.ios27cc.core.settings.DecodeResult
import io.github.ios27cc.core.settings.SettingsCodec
import io.github.ios27cc.core.settings.SliderFillStyle
import io.github.ios27cc.core.settings.TintPreset
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ControlCenterSettingsScreen()
                }
            }
        }
    }
}

@Composable
private fun ControlCenterSettingsScreen() {
    val context = LocalContext.current
    val localExtras = remember {
        context.getSharedPreferences("ios27cc_ui_extras", android.content.Context.MODE_PRIVATE)
    }
    var settings by remember { mutableStateOf(SettingsRepository.load(context).settings) }
    var killSwitch by remember { mutableStateOf(SettingsRepository.load(context).killSwitch) }
    var diagnosticsJson by remember { mutableStateOf(SettingsRepository.load(context).diagnosticsJson) }
    var serviceConnected by remember { mutableStateOf(App.service != null) }

    var animationScale by remember { mutableFloatStateOf(localExtras.getFloat("animation_scale", 1.0f)) }
    var layoutColumns by remember { mutableIntStateOf(localExtras.getInt("layout_columns", 4)) }
    var performanceMode by remember { mutableStateOf(localExtras.getString("performance_mode", "BALANCED") ?: "BALANCED") }

    val serviceListener = remember {
        object : App.ServiceStateListener {
            override fun onServiceStateChanged(service: io.github.libxposed.service.XposedService?) {
                serviceConnected = service != null
                if (service != null) {
                    val snapshot = SettingsRepository.load(context)
                    settings = snapshot.settings
                    killSwitch = snapshot.killSwitch
                    diagnosticsJson = snapshot.diagnosticsJson
                }
            }
        }
    }
    DisposableEffect(Unit) {
        App.addServiceStateListener(serviceListener)
        onDispose { App.removeServiceStateListener(serviceListener) }
    }

    fun updateSettings(transform: (ControlCenterSettings) -> ControlCenterSettings) {
        val updated = transform(settings)
        settings = updated
        SettingsRepository.save(context, updated)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val json = SettingsCodec.encode(settings, System.currentTimeMillis(), pretty = true)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    ?: throw IOException("The selected document could not be opened")
            }.onSuccess {
                Toast.makeText(context, "Настройки экспортированы", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Ошибка экспорта: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: throw IOException("The selected document could not be opened")
            }.onSuccess { json ->
                when (val decoded = SettingsCodec.decode(json)) {
                    is DecodeResult.Success -> {
                        settings = decoded.settings
                        SettingsRepository.save(context, decoded.settings)
                        Toast.makeText(context, "Настройки импортированы", Toast.LENGTH_SHORT).show()
                    }
                    is DecodeResult.Failure -> {
                        Toast.makeText(context, "JSON не принят: ${decoded.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }.onFailure {
                Toast.makeText(context, "Ошибка импорта: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "IOS27 Control Center",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (serviceConnected) "● Служба libxposed подключена" else "○ Служба libxposed не подключена",
            color = if (serviceConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Профиль прошивки: ${TargetDevice.MODEL} · Android ${TargetDevice.SDK_INT} · One UI 9.0",
            style = MaterialTheme.typography.bodySmall,
        )

        SettingsSection(
            title = "1. Обзор и главный переключатель",
            description = "Общее состояние визуального модуля и аварийное отключение хуков.",
        ) {
            PreferenceSwitch("Включить настройки модуля", settings.enabled) {
                updateSettings { current -> current.copy(enabled = it) }
            }
            PreferenceSwitch("Аварийный kill switch", killSwitch) {
                killSwitch = it
                SettingsRepository.setKillSwitch(context, it)
            }
            Text(
                "Kill switch снимает установленные хуки SystemUI и возвращает стандартную отрисовку One UI.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SettingsSection(
            title = "2. Liquid Glass",
            description = "Материал, прозрачность, градиент и интенсивность светового канта.",
        ) {
            ChoicePreference("Оттенок", TintPreset.entries.map { it.name }, settings.glass.tintPreset.name) { selected ->
                updateSettings { s -> s.copy(glass = s.glass.copy(tintPreset = TintPreset.valueOf(selected))) }
            }
            RangePreference("Непрозрачность", settings.glass.opacityPercent, 10, 90, "%") { value ->
                updateSettings { s -> s.copy(glass = s.glass.copy(opacityPercent = value)) }
            }
            PreferenceSwitch("Градиентная заливка", settings.glass.gradientBrush) {
                updateSettings { s -> s.copy(glass = s.glass.copy(gradientBrush = it)) }
            }
            RangePreference("Интенсивность канта", settings.glass.rimIntensityPercent, 0, 100, "%") { value ->
                updateSettings { s -> s.copy(glass = s.glass.copy(rimIntensityPercent = value)) }
            }
            RangePreference("Толщина канта", (settings.glass.rimWidthDp * 10).toInt(), 5, 30, "×0,1 dp") { value ->
                updateSettings { s -> s.copy(glass = s.glass.copy(rimWidthDp = value / 10f)) }
            }
            GlassPreview(settings)
        }

        SettingsSection(
            title = "3. Быстрые настройки и плитки",
            description = "Состояние активных плиток и форма углов.",
        ) {
            PreferenceSwitch("Скругление и тонирование плиток", settings.tiles.enabled) {
                updateSettings { s -> s.copy(tiles = s.tiles.copy(enabled = it)) }
            }
            ChoicePreference("Акцент активной плитки", ActiveTintMode.entries.map { it.name }, settings.tiles.activeTint.name) {
                updateSettings { s -> s.copy(tiles = s.tiles.copy(activeTint = ActiveTintMode.valueOf(it))) }
            }
            ChoicePreference("Форма углов", CornerStyle.entries.map { it.name }, settings.tiles.cornerStyle.name) {
                updateSettings { s -> s.copy(tiles = s.tiles.copy(cornerStyle = CornerStyle.valueOf(it))) }
            }
            RangePreference("Радиус углов", settings.tiles.cornerPercent, 15, 50, "%") { value ->
                updateSettings { s -> s.copy(tiles = s.tiles.copy(cornerPercent = value)) }
            }
            PreferenceSwitch("Круглые кнопки", settings.roundButtons.enabled) {
                updateSettings { s -> s.copy(roundButtons = s.roundButtons.copy(enabled = it)) }
            }
        }

        SettingsSection(
            title = "4. Ползунки яркости и громкости",
            description = "Настройки визуального заполнения; стандартное управление One UI не перехватывается.",
        ) {
            PreferenceSwitch("Стеклянная дорожка", settings.sliders.glassTrack) {
                updateSettings { s -> s.copy(sliders = s.sliders.copy(glassTrack = it)) }
            }
            ChoicePreference("Стиль заполнения", SliderFillStyle.entries.map { it.name }, settings.sliders.fillStyle.name) {
                updateSettings { s -> s.copy(sliders = s.sliders.copy(fillStyle = SliderFillStyle.valueOf(it))) }
            }
            PreferenceSwitch("Показывать бегунок", settings.sliders.showThumb) {
                updateSettings { s -> s.copy(sliders = s.sliders.copy(showThumb = it)) }
            }
        }

        SettingsSection(
            title = "5. Карточки уведомлений",
            description = "Полупрозрачная подложка, радиусы и сохранение цветных уведомлений.",
        ) {
            PreferenceSwitch("Стеклянный фон уведомлений", settings.notifications.enabled) {
                updateSettings { s -> s.copy(notifications = s.notifications.copy(enabled = it)) }
            }
            RangePreference("Непрозрачность", settings.notifications.opacityPercent, 40, 100, "%") { value ->
                updateSettings { s -> s.copy(notifications = s.notifications.copy(opacityPercent = value)) }
            }
            RangePreference("Масштаб скругления", settings.notifications.cornerScalePercent, 100, 200, "%") { value ->
                updateSettings { s -> s.copy(notifications = s.notifications.copy(cornerScalePercent = value)) }
            }
            PreferenceSwitch("Световой кант", settings.notifications.rimEnabled) {
                updateSettings { s -> s.copy(notifications = s.notifications.copy(rimEnabled = it)) }
            }
            PreferenceSwitch("Сохранять цветные уведомления", settings.notifications.keepColorized) {
                updateSettings { s -> s.copy(notifications = s.notifications.copy(keepColorized = it)) }
            }
        }

        SettingsSection(
            title = "6. Медиаплеер и дополнительные поверхности",
            description = "Настройка стеклянного оформления поддерживаемых поверхностей быстрых настроек.",
        ) {
            PreferenceSwitch("Оформлять дополнительные поверхности", settings.modules.otherModulesGlass) {
                updateSettings { s -> s.copy(modules = s.modules.copy(otherModulesGlass = it)) }
            }
            Text(
                "В переданном реестре :core нет отдельной цели для управления всеми элементами медиаплеера. " +
                    "Перехватываются только поверхности, проходящие через зарегистрированные Compose-точки.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SettingsSection(
            title = "7. Анимации",
            description = "Локальные предпочтения интерфейса приложения.",
        ) {
            RangePreference("Масштаб анимаций", (animationScale * 100).toInt(), 0, 150, "%") { value ->
                animationScale = value / 100f
                localExtras.edit().putFloat("animation_scale", animationScale).apply()
            }
            Text(
                "Масштаб сохраняется в настройках приложения. Для изменения анимаций SystemUI в исходном :core " +
                    "не предоставлена отдельная HookPoint-цель.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SettingsSection(
            title = "8. Раскладка",
            description = "Сохранённое предпочтение количества колонок для будущего layout-интегратора.",
        ) {
            RangePreference("Количество колонок", layoutColumns, 2, 6, " кол.") { value ->
                layoutColumns = value
                localExtras.edit().putInt("layout_columns", value).apply()
            }
            Text(
                "Параметр хранится локально и не меняет системную сетку: реестр :core не содержит цели измерения/раскладки плиток.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SettingsSection(
            title = "9. Производительность",
            description = "Профиль предпочтений приложения; системные процессы и тайминги не ограничиваются.",
        ) {
            ChoicePreference(
                "Профиль",
                listOf("QUALITY", "BALANCED", "LOW_POWER"),
                performanceMode,
            ) {
                performanceMode = it
                localExtras.edit().putString("performance_mode", it).apply()
            }
            Text(
                "Профиль записывается локально. Автоматическое изменение кадровой частоты или системных эффектов " +
                    "не выполняется без соответствующей точки интеграции.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SettingsSection(
            title = "10. Доступность",
            description = "Порог контрастности и ограничение прозрачности.",
        ) {
            ChoicePreference("Контраст", ContrastLevel.entries.map { it.name }, settings.accessibility.contrastLevel.name) {
                updateSettings { s -> s.copy(accessibility = s.accessibility.copy(contrastLevel = ContrastLevel.valueOf(it))) }
            }
            PreferenceSwitch("Уменьшить прозрачность", settings.accessibility.reduceTransparency) {
                updateSettings { s -> s.copy(accessibility = s.accessibility.copy(reduceTransparency = it)) }
            }
            PreferenceSwitch("Усилить контраст канта", settings.accessibility.boostRimContrast) {
                updateSettings { s -> s.copy(accessibility = s.accessibility.copy(boostRimContrast = it)) }
            }
        }

        SettingsSection(
            title = "11. Статус и диагностика",
            description = "Последний отчёт SystemUI, декодируемый через DiagnosticsCodec.",
        ) {
            OutlinedButton(onClick = {
                SettingsRepository.requestDiagnostics()
                diagnosticsJson = SettingsRepository.load(context).diagnosticsJson
            }) {
                Text("Запросить отчёт")
            }
            val report = diagnosticsJson?.let(DiagnosticsCodec::decode)
            if (report == null) {
                Text("Отчёт ещё не получен. Проверьте scope и подключение libxposed.", style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Уровень поддержки: ${report.supportLevel}", fontWeight = FontWeight.SemiBold)
                Text("Хуки: ${report.hooksInstalled} установлено · ${report.hooksFailed} ошибок")
                Text("Устройство: ${report.device.model} · ${report.device.buildIncremental}")
                Text(
                    text = DiagnosticsCodec.toPlainText(report),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        SettingsSection(
            title = "12. Экспорт и импорт JSON",
            description = "Резервная копия типизированных настроек :core с версией схемы.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportLauncher.launch("IOS27ControlCenter-settings.json") }) {
                    Text("Экспорт")
                }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) {
                    Text("Импорт")
                }
            }
            Text("Формат: ${SettingsCodec.FORMAT}, schema ${SettingsCodec.CURRENT_SCHEMA_VERSION}.")
        }

        SettingsSection(
            title = "13. Восстановление и безопасность",
            description = "Откат настроек, сброс CrashLoopGuard и аварийное отключение.",
        ) {
            RangePreference("Порог перезапусков", settings.safety.crashLoopThreshold, 2, 5, " раза") { value ->
                updateSettings { s -> s.copy(safety = s.safety.copy(crashLoopThreshold = value)) }
            }
            RangePreference("Окно CrashLoopGuard", settings.safety.crashLoopWindowSeconds, 30, 600, " сек.") { value ->
                updateSettings { s -> s.copy(safety = s.safety.copy(crashLoopWindowSeconds = value)) }
            }
            RangePreference("Стабильная работа", settings.safety.stableUptimeSeconds, 15, 300, " сек.") { value ->
                updateSettings { s -> s.copy(safety = s.safety.copy(stableUptimeSeconds = value)) }
            }
            Button(onClick = { SettingsRepository.resetGuard(context) }) {
                Text("Сбросить безопасный режим")
            }
            OutlinedButton(onClick = {
                settings = ControlCenterSettings.DEFAULT
                killSwitch = false
                animationScale = 1.0f
                layoutColumns = 4
                performanceMode = "BALANCED"
                localExtras.edit().clear().apply()
                SettingsRepository.save(context, settings)
                SettingsRepository.setKillSwitch(context, false)
            }) {
                Text("Сбросить настройки модуля")
            }
        }

        SettingsSection(
            title = "14. О приложении и совместимость",
            description = "Профиль, для которого подготовлен реестр сигнатур.",
        ) {
            Text("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}")
            Text("Android API: ${Build.VERSION.SDK_INT}")
            Text("Целевой профиль: ${TargetDevice.NAME} (${TargetDevice.MODEL})")
            Text("Сборка: ${TargetDevice.BUILD}")
            Text("Проверка на устройстве: DEVICE_VALIDATION_REQUIRED", fontWeight = FontWeight.SemiBold)
            Text(
                "Вне целевой прошивки модуль использует проверку сигнатур и отключает недоступные возможности. " +
                    "Совместимость с другими сборками не считается подтверждённой.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Сохранение в libxposed RemotePreferences происходит при подключённой службе. " +
                "Локальная копия настроек остаётся доступной при отключённой службе.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun PreferenceSwitch(title: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChanged)
    }
}

@Composable
private fun RangePreference(
    title: String,
    value: Int,
    minimum: Int,
    maximum: Int,
    suffix: String,
    onChanged: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title)
            Text("$value$suffix", fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.toFloat().coerceIn(minimum.toFloat(), maximum.toFloat()),
            onValueChange = { onChanged(it.toInt().coerceIn(minimum, maximum)) },
            valueRange = minimum.toFloat()..maximum.toFloat(),
        )
    }
}

@Composable
private fun ChoicePreference(
    title: String,
    options: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelected(option) },
                    label = { Text(option) },
                )
            }
        }
    }
}

@Composable
private fun GlassPreview(settings: ControlCenterSettings) {
    val fill = when (settings.glass.tintPreset) {
        TintPreset.CLEAR -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = settings.glass.opacityPercent / 100f)
        TintPreset.FROST -> MaterialTheme.colorScheme.surface.copy(alpha = settings.glass.opacityPercent / 100f)
        TintPreset.GRAPHITE -> MaterialTheme.colorScheme.inverseSurface.copy(alpha = settings.glass.opacityPercent / 100f)
        TintPreset.CUSTOM -> MaterialTheme.colorScheme.primary.copy(alpha = settings.glass.opacityPercent / 100f)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = fill,
        shape = MaterialTheme.shapes.large,
        border = androidx.compose.foundation.BorderStroke(
            width = (settings.glass.rimWidthDp).dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = settings.glass.rimIntensityPercent / 100f),
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Предпросмотр Liquid Glass", fontWeight = FontWeight.SemiBold)
            Text("Контраст и альфа рассчитываются библиотекой :core.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
