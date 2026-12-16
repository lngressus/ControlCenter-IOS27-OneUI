# IOS27 Control Center

Модуль оформления SystemUI в стиле Liquid Glass для Samsung One UI. Проект разделён на `:core` (проверяемая модель настроек и безопасности), `:module` (libxposed API 102 runtime) и `:app` (Compose-приложение настроек).

> **Статус релиза: `DEVICE_VALIDATION_REQUIRED`.** APK необходимо собрать и проверить на целевом устройстве. Создание архива исходников не является подтверждением работы хуков на реальной прошивке.

## Целевой профиль

- Устройство: Samsung Galaxy A56 5G, `SM-A566E`.
- Платформа: Android 17 / API 37.
- Оболочка: One UI 9.0.
- Сборка исходной карты сигнатур: `A566EXXUEDZJ1`.
- Framework API: libxposed 102.

Реестр `HookPoint` хранится в `:core` и используется как единственный список разрешённых целей. Каждая цель проверяется `SignatureProbe` до установки хука. При отсутствии класса или несовпадении сигнатуры соответствующая возможность остаётся в стандартном состоянии One UI.

## Состав

| Модуль | Назначение |
|---|---|
| `:core` | Настройки, миграция JSON, WCAG-контраст, карта сигнатур, feature flags, диагностика и CrashLoopGuard |
| `:module` | Входная точка libxposed API 102, SystemUI runtime, контроль сбоев и визуальные перехватчики |
| `:app` | Material 3 / Compose-интерфейс, RemotePreferences, импорт и экспорт JSON, отчёт диагностики |

Приложение содержит 14 экранных разделов. Часть разделов (анимации, произвольная раскладка, профиль производительности) сохраняет локальные пользовательские предпочтения; в предоставленном реестре `:core` нет SystemUI hook points, которые позволили бы применять эти значения к системным компонентам. Эти элементы не следует считать активными системными модификациями.

## Сборка

Требуются JDK 21+, Android SDK API 37 и Android Build Tools 37.0.0. На чистом GitHub Codespace можно выполнить:

```bash
chmod +x gradlew scripts/build_in_codespace.sh
scripts/build_in_codespace.sh
```

Скрипт подготавливает JDK/SDK при необходимости, пишет `local.properties`, выполняет:

```bash
./gradlew clean test assembleDebug assembleRelease
```

И копирует APK в `release/APK/`, а контрольные суммы — в `release/checksums/SHA256SUMS.txt`.

## Установка

1. Соберите APK или скачайте артефакт успешного CI run.
2. Установите приложение-модуль и разрешите его в совместимом libxposed framework.
3. Ограничьте scope пакетом `com.android.systemui`.
4. Перезапустите SystemUI или устройство.
5. Откройте приложение и убедитесь, что служба libxposed подключена.
6. Проверьте отчёт диагностики и затем включайте визуальные функции постепенно.

Подробности: [docs/INSTALLATION.md](docs/INSTALLATION.md), [docs/RECOVERY.md](docs/RECOVERY.md).

## Безопасность и восстановление

- Entry point немедленно вызывает `detach()` вне процесса `com.android.systemui`.
- Хуки ставятся только после проверки сигнатур из `:core`.
- Исключения собственных преобразований учитываются `RuntimeFailureTracker`.
- Установленные хуки снимаются при включении kill switch.
- `CrashLoopGuard` использует состояние в device-protected storage, когда контекст SystemUI доступен.
- Сенсорные обработчики и Compose pointer callbacks не перехватываются; стандартные свайпы One UI остаются в исходной цепочке.

См. [SECURITY.md](SECURITY.md) и [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md).

## Валидация

Исходная карта сигнатур заявлена для `SM-A566E / A566EXXUEDZJ1`. Проверка XML и ссылок ресурсов выполняется автоматическим аудитом сборочного архива. Проверка aapt2, Gradle unit tests, APK install и поведение на физическом телефоне требуют Android SDK и целевого устройства.

**Текущий статус: `DEVICE_VALIDATION_REQUIRED`.** Чек-лист находится в [COMPATIBILITY.md](COMPATIBILITY.md) и [docs/TEST_REPORT.md](docs/TEST_REPORT.md).

## Лицензия

Apache License 2.0. См. [LICENSE](LICENSE).
