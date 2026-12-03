# Car Visualizer

Android application built with Kotlin, Jetpack Compose, and Media3 that plays music stored on your phone and renders a live 3-band FFT audio spectrum visualizer with smooth fading trails directly onto the now-playing album artwork for both the phone player and Android Auto.

## Features
- **Live PCM Spectrum Analysis (`Spectrum.kt`)**: Captures ExoPlayer's own PCM audio via `TeeAudioProcessor` (no microphone permission required), applies a Hann window + 1024-point FFT, and computes 3 logarithmic dB frequency bands (bass, mid, treble) with delay alignment.
- **Dynamic Album Art Rendering (`ArtRenderer.kt` & `SyncBitmapLoader.kt`)**: Draws 3 wide neon gradient spectrum bars with exponential decay, fading afterglow trails, and vertical tip fade gradients onto a 320x320 dark frame, decoding small artwork frames synchronously to prevent head-unit flicker.
- **Android Auto Media Library Service (`PlaybackService.kt` & `Library.kt`)**: Exposes the device's `MediaStore` audio library to Android Auto, supports search queries, builds a 50-track surrounding queue, and injects live spectrum artwork frames into the active `MediaItem`.
- **Jetpack Compose Cockpit UI (`MainActivity.kt` & `CarVisualizerScreen.kt`)**: Edge-to-edge Material 3 dark cockpit interface with live spectrum preview, transport controls, seek bar, runtime audio/notification permission handling, and browsable phone track list.

## Build
Run `gradle assembleDebug` (or build in Android Studio with AGP 9.1.1 / Gradle 9.3.1 / JDK 21).
