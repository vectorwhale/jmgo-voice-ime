# Third-Party Notices and Licenses

This project (`jmgo-voice-ime`) is distributed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)** — see [LICENSE](LICENSE).

**Without [Telegram TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) (`dkaraush/tinyasr`), this project would not exist.**

Below are all third-party components, models, datasets, and platform SDKs used by this project, together with their respective licenses.

---

## 1. tinyasr (Rust ASR library + C API)

- **Authors / Source:** [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) / [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR)
- **Location in repo:** `third_party/tinyasr/` (and compiled into `app/src/main/jniLibs/armeabi-v7a/libtinyasr_jni.so`)
- **License:** **GNU General Public License v3.0 or later (GPL-3.0-or-later)**
- **Full license text:** [third_party/tinyasr/LICENSE](third_party/tinyasr/LICENSE)

## 2. tinyasr Quantized INT4 Model (`en-ru-uk.tzf.gz`)

- **Source:** [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) / [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr)
- **Location in repo:** `app/src/main/assets/models/en-ru-uk.tzf.gz` (~31.9 MiB)
- **License:** **GNU General Public License v3.0 or later (GPL-3.0-or-later)**
- **Training data attribution:** As documented in `third_party/tinyasr/README.md`, tinyasr models were trained primarily on [YODAS v3](https://huggingface.co/datasets/espnet/yodas3) (ESPnet), licensed under **Creative Commons Attribution 3.0 Unported (CC BY 3.0)** — <https://creativecommons.org/licenses/by/3.0/> (a corpus of Creative Commons-licensed YouTube audio; see the dataset card for per-source attribution).

## 3. Silero VAD (`silero_vad.onnx.gz`)

- **Source:** [snakers4/silero-vad](https://github.com/snakers4/silero-vad)
- **Location in repo:** `app/src/main/assets/models/silero_vad.onnx.gz` (~1.8 MiB)
- **License:** **MIT License**
- **Notice:**
  > Copyright (c) Silero Team
  >
  > Permission is hereby granted, free of charge, to any person obtaining a copy
  > of this software and associated documentation files (the "Software"), to deal
  > in the Software without restriction, including without limitation the rights
  > to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
  > copies of the Software, and to permit persons to whom the Software is
  > furnished to do so, subject to the following conditions:
  >
  > The above copyright notice and this permission notice shall be included in all
  > copies or substantial portions of the Software.
  >
  > THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
  > IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
  > FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
  > AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
  > LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
  > OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
  > SOFTWARE.

## 4. Android SDK & Kotlin Standard Library

- **Components:** Android SDK (`minSdk 24`, `targetSdk 34`), Kotlin stdlib (`2.0.21`)
- **License:** **Apache License 2.0** — <https://www.apache.org/licenses/LICENSE-2.0>
- **Note:** This app has zero third-party UI, analytics, or cloud dependencies (`android.useAndroidX=false`).
