# JMGO Voice Keyboard (`jmgo-voice-ime`)

**[Русский](README.md) | [English](README.en.md)**

Offline Android keyboard (RU/EN) with local on-device voice input powered by **[Telegram TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)** (`dkaraush/tinyasr`). Works completely without internet access, Google Play Services, or cloud APIs.

> **Compatibility notice:** this project was developed and **tested ONLY on the JMGO N1S 4K projector** (Chinese firmware Bonfire OS 1.1.31.23 without GMS, `armeabi-v7a`). It has **not** been tested on other projectors, Android TV boxes, firmwares, or ABIs (such as `arm64-v8a`).

> **Credits:** **without [Telegram TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) (`dkaraush/tinyasr`), this project would not exist.** All compact and fast offline speech recognition (~32 MiB model) is thanks to the authors of `tinyasr`.

---

## Features

- **Fully offline:** embedded quantized INT4 model `en-ru-uk.tzf.gz` (~32 MiB) + Silero VAD (~1.8 MiB). No internet, no GMS.
- **Russian + English:** D-pad / TV-friendly on-screen keyboard with layout switching and a voice input button.
- **JMGO voice button integration:** handles `com.jmgo.action.AI_VOICE` / `KEYCODE_JMGO_AI_VOICE = 609` and shows a global voice search overlay (`SYSTEM_ALERT_WINDOW`).
- **Minimal dependencies:** pure Android SDK + Kotlin stdlib + native `libtinyasr_jni.so` (`armeabi-v7a`). No AndroidX, Flutter, React Native, or heavy frameworks.

## Installation and Setup on JMGO N1S 4K (via ADB)

### Option 1: full setup via ADB (same as our setup)

```bash
# 1. Connect to the projector over ADB (replace IP with your projector's address)
adb connect <PROJECTOR_IP>:5555

# 2. Install the APK (from Releases or dist/)
adb install -r jmgo-voice-ime-v1.0.0-armeabi-v7a.apk

# 3. Grant microphone permission
adb shell pm grant com.jmgo.voiceime android.permission.RECORD_AUDIO

# 4. Allow drawing overlays (for the global voice search pill)
adb shell appops set com.jmgo.voiceime SYSTEM_ALERT_WINDOW allow

# 5. Enable the keyboard and set it as default
adb shell ime enable com.jmgo.voiceime/.JmgoImeService
adb shell ime set com.jmgo.voiceime/.JmgoImeService
```

Verify that everything was applied:

```bash
adb shell settings get secure default_input_method
# expected: com.jmgo.voiceime/.JmgoImeService

adb shell appops get com.jmgo.voiceime SYSTEM_ALERT_WINDOW
# expected: allow
```

### Option 2: via the setup screen on the projector

After `adb install -r ...`, open **JMGO Voice KB** and complete the 3 steps:
1. **Allow microphone** (`RECORD_AUDIO`)
2. **Enable keyboard** in Input Method settings
3. **Select as default** (`JMGO Voice Клавиатура (RU/EN)`)

> **Browser for global voice search:** by default, search results open Google in BrowseHere (`com.tcl.browser`). If you use a different browser, check its package name with:
> ```bash
> adb shell pm list packages | grep -i browser
> ```
> If needed, update the `PKG_BROWSE_HERE` constant in both files and rebuild the APK:
> - `app/src/main/java/com/jmgo/voiceime/JmgoImeService.kt` (`PKG_BROWSE_HERE`)
> - `app/src/main/java/com/jmgo/voiceime/GlobalVoiceActivity.kt` (`PKG_BROWSE_HERE`)
>
> If `com.tcl.browser` is not installed, the app automatically falls back to a generic `Intent.ACTION_VIEW`.

## Building from Source

Requirements: JDK 17, Android SDK (`compileSdk 34`, `minSdk 24`), Gradle, plus NDK and Rust (`cargo` + `armeabi-v7a` target) if rebuilding `libtinyasr_jni.so`.

The repository already includes the prebuilt `app/src/main/jniLibs/armeabi-v7a/libtinyasr_jni.so` and model files in `app/src/main/assets/models/`, so building the APK only requires:

```bash
cp local.properties.example local.properties
# set your Android SDK path in local.properties

gradle assembleRelease
# output APK: app/build/outputs/apk/release/app-release.apk (signed with debug key for adb sideloading)
```

## Export Formats (`dist/` / Releases)

- `jmgo-voice-ime-v1.0.0-armeabi-v7a.apk` — ready-to-install APK via `adb` (`armeabi-v7a` only, tested only on JMGO N1S 4K).
- `jmgo-voice-ime-v1.0.0-src.tar.gz` — clean source archive (no build caches).
- `jmgo-voice-ime-v1.0.0-src.zip` — same archive in `.zip` format.
- `jmgo-voice-ime-v1.0.0-jni-armeabi-v7a.tar.gz` — standalone prebuilt `libtinyasr_jni.so` (`armeabi-v7a`), `tinyasr_jni.c`, `include/tinyasr.h`, `LICENSE`, and `THIRD_PARTY_NOTICES.md` for reusing tinyasr in another Android app.
- `SHA256SUMS.txt` — SHA-256 checksums for all release artifacts.

## Licenses

This project is licensed under the **[GNU General Public License v3.0 or later (GPL-3.0-or-later)](LICENSE)** because it embeds and links `tinyasr` and its models.

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full details and notices:

| Component | Source | License |
| --- | --- | --- |
| **tinyasr** (Rust ASR library, C API) | [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) / [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) | **GPL-3.0-or-later** |
| **en-ru-uk.tzf.gz** (INT4 ASR model) | [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) | **GPL-3.0-or-later** (trained primarily on [YODAS v3](https://huggingface.co/datasets/espnet/yodas3), **CC BY 3.0**) |
| **silero_vad.onnx.gz** (VAD) | [snakers4/silero-vad](https://github.com/snakers4/silero-vad) | **MIT License** |
| **Android SDK & Kotlin stdlib** | Google / JetBrains | **Apache License 2.0** |
