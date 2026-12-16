# Changelog

## 1.0.0 — release candidate

- Добавлена точка входа libxposed API 102 с ранним `detach()` вне SystemUI.
- Добавлена сигнатурная проверка runtime-целей из неизменённого `:core`.
- Добавлены visual interceptors для зарегистрированных Compose background/border целей, плиток, дорожек слайдеров и карточек уведомлений.
- Добавлены `RuntimeFailureTracker`, динамическое чтение remote preferences, аварийное снятие хуков и интеграция CrashLoopGuard.
- Создано Compose-приложение с 14 разделами настроек, диагностикой и JSON import/export.
- Добавлены скрипт Codespaces, GitHub Actions workflow и эксплуатационная документация.
- Релиз помечен `DEVICE_VALIDATION_REQUIRED`; подтверждение поведения на SM-A566E не заявляется.
