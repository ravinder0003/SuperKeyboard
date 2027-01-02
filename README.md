# SuperKeyboard

A standalone native Android `InputMethodService` keyboard (`com.gboardstudio.keyboard`) with **28 themes**, **Raised 2D + 4 tactile 3D keycap styles**, **independent 4-way key spacing & padding**, **multi-language cycling**, **auto-correct with Backspace undo**, **offline TinyASR voice typing (75+ languages)**, and **Gboard-style sub-menu Settings**.

> **Download the latest APK** from the [Releases](https://github.com/ravinder0003/SuperKeyboard/releases) page (`SuperKeyboard-v4.18.0.apk`, ~36 MB with bundled offline English voice model & Silero VAD, Android 8.0+ / API 26+, `arm64-v8a`).

## Features

- **28 Built-in Themes (140 2D/3D combos):**
  - **Gboard / Material You:** Light, Dark, AMOLED Black, Ocean Blue, Forest Green, Warm Coral
  - **iOS / Samsung:** iOS Light, iOS Dark, Samsung Light, Samsung Dark
  - **OEM Brands:** Sony Xperia Classic, Sony Xperia Dark, Samsung One UI, BlackBerry Classic, HTC Sense, Nothing OS, OnePlus OxygenOS, LG Smart Keyboard
  - **GitHub Community:** Catppuccin Mocha, Catppuccin Latte, Tokyo Night, Dracula, Nord, Gruvbox Dark, Rosé Pine, SwiftKey Carbon, Cyberpunk Neon, E-Ink Paper
- **5 Keycap Styles (apply to all 28 themes):**
  - **Raised 2D** (Samsung / Xperia-style crisp floating keys with ambient shadow & top rim)
  - **Sculpted 3D** (top sheen + thick bottom lip + press-down travel)
  - **Puffy Glass 3D** (rounded glossy cushion + specular top pill)
  - **Mechanical 3D** (crisp chamfered edges + deep extruded skirt)
  - **Neumorphic 3D** (soft dual-shadow extrusion)
  - Enhanced light-theme 3D tray contrast and automatic foreground contrast (`contrastColor`) so toolbar icons and overlays stay readable on every theme (including Sony Xperia Classic).
- **Full Size & 4-Way Spacing:** Independent top/bottom/left/right key gaps, outer padding, width %, key height, corner radius, and separate font sizes for capitals, lowercase, and suggestions.
- **Smart Typing & Auto-Correct:** 9,991-word dictionary with fuzzy typo correction, **auto-correct on Space & punctuation** with **Gboard-style Backspace undo** (restores and learns your original word), missing-space splitter, auto-space, smart auto-capitalization, multi-touch fast typing, borderless Canvas key-press popups, and 6 typing animations.
- **Languages & Layout:** Multi-select enabled languages (long-press Spacebar cycles only selected ones), dedicated number row, small numpad in `?123`, clipboard history, emoji picker, and always resets to `ABC` on reopen.
- **Offline Voice Typing (TinyASR):**
  - Powered by **TinyASR** (on-device INT4 Zipformer via native `arm64-v8a` JNI) — no Google Mic dependency required.
  - **Bundled offline:** **Silero VAD** (`silero_vad.onnx`) and **English** (`en-ru-uk.tzf`) ship inside the APK so English works 100% offline immediately after install.
  - **75+ Downloadable Languages:** Searchable **Manage Offline Languages** page fetches the latest catalog from GitHub (`raw.githubusercontent.com/dkaraush/tinyasr/main/models.json`) with an offline bundled fallback, shows shared-pack info, live download progress, and lets you delete non-bundled packs.
  - **Mic Button Mode:** Choose **Tap to Speak** or **Hold to Speak** (hold mic while talking, release to finish & transcribe).
- **Voice Translation & Optional AI Refinement:**
  - Built-in free Google Translate fallback for Hindi / English / Hinglish / Spanish.
  - Optional user-supplied **Gemini API** (`gemini-3.5-flash-lite` → `3.1-flash-lite` → `3.8-flash` → `2.5-flash` on 404) or **Groq API** (`llama-3.3-70b-versatile`) key for context-aware cleanup & homophone fixes (`mike`/`bike`/`mitti` → `mic`), with a built-in **Test API Key** button.
- **Setup, Updates & Settings UI:**
  - Dedicated 3-step **Setup Wizard** (Enable keyboard, Select keyboard, Microphone permission with clear warning if denied).
  - **In-app GitHub Auto-Updater** powered by GitHub Releases & Actions CI.
  - Gboard-style sub-menu layout, **System / Light / Dark** appearance toggle, Save/Import config JSON via Android Storage Access Framework, and single-press Back to exit.

## Preview

See [`docs/3d_themes_preview.html`](docs/3d_themes_preview.html) for an interactive browser preview of all 3D keycap styles.

## Build from Source

Requires Android SDK build-tools 35.0.0, platform `android-35`, OpenJDK 17+, and a debug keystore at `~/.android/debug.keystore` (pure SDK build, no Gradle required). The prebuilt `arm64-v8a` native library (`jniLibs/arm64-v8a/libtinyasr_jni.so`), bundled `assets/tinyasr/` models, and C JNI bridge (`native/tinyasr_jni.c`) are included in this repo.

```bash
chmod +x build.sh
./build.sh
```

> Release builds tagged `v*` are automatically built, page-aligned (`zipalign -p -f 4`), signed, and published to GitHub Releases via [`.github/workflows/build.yml`](.github/workflows/build.yml).

## Credits & Acknowledgements

- **Creator & Product Direction:** [**ravinder0003**](https://github.com/ravinder0003) — idea, design feedback, testing, and countless hours iterating on every detail.
- **AI Pair Programming & Base Inspiration:** **Google** — for **Antigravity** (AI coding assistant), **Gboard** (starting point & layout inspiration), Android SDK, and Google Translate APIs.
- **Offline Speech Recognition:**
  - **TinyASR** ([`dkaraush/tinyasr`](https://github.com/dkaraush/tinyasr) / Telegram Messenger) — fast on-device INT4 Zipformer ASR engine (Apache-2.0) and language model catalog.
  - **Silero VAD** (`snakers4/silero-vad`) — lightweight on-device voice activity detection.
- **Open-Source Community & GitHub Theme Palettes:**
  - **HeliBoard** — Android keyboard UX & theming inspiration
  - **Catppuccin** (`catppuccin/catppuccin`) — Mocha & Latte palettes
  - **Tokyo Night** (`enkia/tokyo-night-vscode-theme`)
  - **Dracula** (`dracula/dracula-theme`)
  - **Nord** (`nordtheme/nord`)
  - **Gruvbox** (`morhetz/gruvbox`)
  - **Rosé Pine** (`rose-pine/rose-pine-theme`)
- **OEM Keyboard Design Inspirations:** Sony Xperia, Samsung One UI, Apple iOS, BlackBerry, HTC Sense, Nothing OS, OnePlus OxygenOS, LG, and Microsoft SwiftKey.
- **Optional AI Voice Refinement Providers:** Google AI Studio (Gemini API) & Groq API.
