# JMGO Voice Клавиатура (`jmgo-voice-ime`)

**[Русский](README.md) | [English](README.en.md)**

Офлайн-клавиатура для Android (RU/EN) с локальным голосовым вводом на базе **[Telegram TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)** (`dkaraush/tinyasr`). Работает полностью без интернета, Google Play Services и облачных API.

> **Важно (совместимость):** проект разрабатывался и **проверялся ТОЛЬКО на проекторе JMGO N1S 4K** (китайская прошивка Bonfire OS 1.1.31.23 без GMS, архитектура `armeabi-v7a`). На других проекторах, ТВ-приставках, прошивках и архитектурах (`arm64-v8a` и др.) работа **не проверялась**.

> **Благодарность:** **без [Telegram TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) (`dkaraush/tinyasr`) этого проекта бы не существовало.** Вся магия компактного и быстрого офлайн-распознавания речи (модель ~32 МБ) — заслуга авторов `tinyasr`.

---

## Возможности

- **Полностью офлайн:** встроенная квантованная INT4-модель `en-ru-uk.tzf.gz` (~32 МБ) + Silero VAD (~1.8 МБ). Без интернета и без Google-сервисов.
- **Русский + английский:** D-pad / TV-дружелюбная экранная клавиатура с переключением раскладок и кнопкой голосового ввода.
- **Интеграция с кнопкой голоса JMGO:** обработка системного события `com.jmgo.action.AI_VOICE` / `KEYCODE_JMGO_AI_VOICE = 609` и оверлей для глобального голосового поиска (`SYSTEM_ALERT_WINDOW`).
- **Минимум зависимостей:** чистый Android SDK + Kotlin stdlib + нативная библиотека `libtinyasr_jni.so` (`armeabi-v7a`). Без AndroidX, Flutter, React Native и тяжёлых фреймворков.

## Установка и настройка на JMGO N1S 4K (через ADB)

### Вариант 1: полностью через ADB (как у нас)

```bash
# 1. Подключиться к проектору по ADB (замените IP на адрес вашего проектора)
adb connect <PROJECTOR_IP>:5555

# 2. Установить APK (из Releases или папки dist/)
adb install -r jmgo-voice-ime-v1.0.0-armeabi-v7a.apk

# 3. Выдать право на микрофон
adb shell pm grant com.jmgo.voiceime android.permission.RECORD_AUDIO

# 4. Разрешить оверлей поверх других окон (для глобального голосового поиска)
adb shell appops set com.jmgo.voiceime SYSTEM_ALERT_WINDOW allow

# 5. Включить клавиатуру и сделать её клавиатурой по умолчанию
adb shell ime enable com.jmgo.voiceime/.JmgoImeService
adb shell ime set com.jmgo.voiceime/.JmgoImeService
```

Проверка, что всё применилось:

```bash
adb shell settings get secure default_input_method
# должно вывести: com.jmgo.voiceime/.JmgoImeService

adb shell appops get com.jmgo.voiceime SYSTEM_ALERT_WINDOW
# должно быть: allow
```

### Вариант 2: через экран настройки на проекторе

После `adb install -r ...` запустите приложение **JMGO Voice KB** и выполните 3 шага:
1. **Разрешить микрофон** (`RECORD_AUDIO`)
2. **Включить клавиатуру** в настройках методов ввода
3. **Выбрать по умолчанию** (`JMGO Voice Клавиатура (RU/EN)`)

> **Браузер для глобального голосового поиска:** по умолчанию результат поиска открывается в Google через BrowseHere (`com.tcl.browser`). Если у вас установлен другой браузер, проверьте его package name командой:
> ```bash
> adb shell pm list packages | grep -i browser
> ```
> При необходимости замените константу `PKG_BROWSE_HERE` в двух файлах и пересоберите APK:
> - `app/src/main/java/com/jmgo/voiceime/JmgoImeService.kt` (`PKG_BROWSE_HERE`)
> - `app/src/main/java/com/jmgo/voiceime/GlobalVoiceActivity.kt` (`PKG_BROWSE_HERE`)
>
> Если `com.tcl.browser` не установлен, приложение автоматически попробует открыть URL через обычный системный `Intent.ACTION_VIEW`.

## Сборка из исходников

Требования: JDK 17, Android SDK (`compileSdk 34`, `minSdk 24`), Gradle, NDK и Rust (`cargo` + `armeabi-v7a` target) для пересборки `libtinyasr_jni.so`.

В репозитории уже лежит готовая `app/src/main/jniLibs/armeabi-v7a/libtinyasr_jni.so` и модели в `app/src/main/assets/models/`, поэтому для сборки только APK достаточно:

```bash
cp local.properties.example local.properties
# укажите путь к Android SDK в local.properties

gradle assembleRelease
# готовый APK: app/build/outputs/apk/release/app-release.apk (подписан debug-ключом для sideload через adb)
```

## Форматы выгрузки (`dist/` / Releases)

- `jmgo-voice-ime-v1.0.0-armeabi-v7a.apk` — готовый APK для установки через `adb` (только `armeabi-v7a`, проверено только на JMGO N1S 4K).
- `jmgo-voice-ime-v1.0.0-src.tar.gz` — архив чистых исходников (без кэшей сборки).
- `jmgo-voice-ime-v1.0.0-src.zip` — тот же архив в формате `.zip`.
- `jmgo-voice-ime-v1.0.0-jni-armeabi-v7a.tar.gz` — отдельно скомпилированная библиотека `libtinyasr_jni.so` (`armeabi-v7a`), `tinyasr_jni.c`, `include/tinyasr.h` и `LICENSE` (если кто-то захочет встроить tinyasr в своё Android-приложение).
- `SHA256SUMS.txt` — контрольные суммы всех файлов.

## Лицензии

Этот проект распространяется под лицензией **[GNU General Public License v3.0 or later (GPL-3.0-or-later)](LICENSE)**, поскольку использует библиотеку и модели `tinyasr`.

Все сторонние компоненты и лицензии подробно указаны в [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md):

| Компонент | Источник | Лицензия |
| --- | --- | --- |
| **tinyasr** (Rust ASR library, C API) | [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) / [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) | **GPL-3.0-or-later** |
| **en-ru-uk.tzf.gz** (модель ASR INT4) | [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) | **GPL-3.0-or-later** (обучена преимущественно на [YODAS v3](https://huggingface.co/datasets/espnet/yodas3), **CC BY 3.0**) |
| **silero_vad.onnx.gz** (VAD) | [snakers4/silero-vad](https://github.com/snakers4/silero-vad) | **MIT License** |
| **Android SDK & Kotlin stdlib** | Google / JetBrains | **Apache License 2.0** |

## English Summary

Offline Russian/English Android keyboard (`InputMethodService`) with local on-device voice input powered by **[Telegram TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)** (`dkaraush/tinyasr`). No internet, no GMS, no cloud APIs.

- **Tested ONLY on JMGO N1S 4K** (Bonfire OS 1.1.31.23, Chinese firmware without GMS, `armeabi-v7a`).
- **Without Telegram TinyASR, this project would not exist.**
- Licensed under **GPL-3.0-or-later**. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for all component licenses (GPL-3.0-or-later, CC BY 3.0, MIT, Apache 2.0).
