# ValoLingua

Zero-lag on-device Android overlay HUD that auto-detects and translates foreign mobile game menus, chat, and UI text into English in real time—100% offline with zero FPS drop for Valorant Mobile and other games.

## Features

- **In-Place English Client Overlay**: Touch-passthrough hardware-accelerated overlay renders translated English text directly over foreign menus, buy screens, weapons, agents, settings, and chat without blocking aim or taps.
- **Zero-FPS-Drop Frame Guard**: Downscaled `MediaProjection` sampling with strided 64-bit luma-diff detection skips unchanged frames before running OCR, avoiding unnecessary CPU and GPU load during matches.
- **Sub-Millisecond Game Glossary + Parallel NMT**: Built-in Valorant Mobile and universal mobile game UI fast-path dictionary resolves recurring terms in under 1 ms, paired with parallel on-device ML Kit neural translation for unseen sentences.
- **100% Offline Outdoor Mode**: Pre-download language packs over Wi-Fi or mobile data and run all text recognition, language identification, and translation locally on-device with no internet required.
- **Text-Only by Default**: Runs purely on screen text without microphone capture or audio focus interruption (optional voice comms translation remains available as a toggle).
- **Multi-Script & Multi-Game Support**: Switch between **Chinese + EN**, **Japanese + EN**, **Korean + EN**, **SEA / EU / LATAM**, and **South Asia (Devanagari)** recognizers, or customize a focused Chat Region of Interest (ROI).

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **On-Device ML**: Google ML Kit (Language Identification, On-Device Translation, Text Recognition for Latin, Chinese, Japanese, Korean, and Devanagari)
- **Overlay & Capture**: Android `WindowManager` (`TYPE_APPLICATION_OVERLAY`), `MediaProjection` + `ImageReader`, Foreground Service (`specialUse | mediaProjection | microphone`)
- **State & Persistence**: `ViewModel`, Kotlin Coroutines & Flow, Jetpack DataStore Preferences

## Getting Started

1. Clone the repository and open it in Android Studio (or build from the command line).
2. Build and run unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ```
3. On your Android device:
   - Grant **Floating HUD** (`SYSTEM_ALERT_WINDOW`) and **Screen Capture** permissions on the Control screen.
   - Open the **Languages** tab (or tap **1-Tap English Client Setup**) to download offline packs for your game's language.
   - Tap **Launch Overlay HUD** and switch to Valorant Mobile or any other game.

## License

This project is licensed under the [MIT License](LICENSE).
