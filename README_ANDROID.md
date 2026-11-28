# Squoosh for Android

A super-minimal, fast, native port of [Squoosh](https://squoosh.app) in
**Kotlin + Jetpack Compose** (no WebView, no WASM, no heavy dependencies).
Everything runs on-device — nothing is uploaded.

## Download

Latest APK (auto-built by GitHub Actions on every push):

- Release: https://github.com/Nazatric/squoosh.android/releases/tag/android-latest
- Direct: https://github.com/Nazatric/squoosh.android/releases/download/android-latest/squoosh-android-release.apk

Install the APK directly on your phone (allow "Install unknown apps" for
your browser/files app). Requires Android 8.0+ (API 26+); AVIF output
requires Android 12+ (API 31+).

## Features

Parity with the Squoosh web app:

| Web feature | Android |
| --- | --- |
| MozJPEG encoder | JPEG encoder (quality slider, default 75) |
| OxiPNG encoder | PNG encoder (lossless) |
| WebP encoder | WebP lossy/lossless (default 75) |
| AVIF encoder | AVIF encoder (default 50, Android 12+) |
| Browser GIF encoder | GIF89a encoder (pure Kotlin LZW) |
| QOI encoder/decoder | QOI encoder/decoder (pure Kotlin) |
| Decoders (JPEG/PNG/WebP/GIF/BMP/AVIF) | Platform decoders + QOI |
| Resize (triangle/catrom/mitchell/lanczos3) | Same kernels, separable resampler |
| Reduce palette (quantize) | Median-cut + Floyd–Steinberg dither |
| Rotate (0/90/180/270) | Same |
| Before/after compare slider | Same (drag divider) |
| Size/savings readout | Same (+ elapsed time) |
| Save / download | Save to gallery (Pictures/Squoosh) + share sheet |
| JPEG XL, WebP v2 | Not available — no Android platform codec (WASM-only on web) |

QoL extras the web app doesn't have:

- **Bulk mode**: multi-select images, apply one set of settings to all
  (3-way parallel), per-file progress, total savings.
- **Export all as ZIP** (save to a file or share), or save all to gallery.
- **Presets**: Web, Smallest, Photo, AVIF, Lossless (WebP/PNG).
- **Quick resize**: 50% / 25% / Original buttons, fit (center-crop) mode.
- **Sample image**: try the app without picking a file.
- **EXIF orientation** auto-applied; large photos are downsampled on decode
  to avoid OOM; dark/light theme follows the system.

## Build

```sh
cd android
gradle assembleDebug assembleRelease
```

APKs land in `android/app/build/outputs/apk/{debug,release}/`.
CI (`.github/workflows/android.yml`) builds both on push and publishes them
to the `android-latest` release.

## Layout

```
android/app/src/main/java/app/squoosh/android/
  MainActivity.kt  — entry point + theme
  App.kt           — Compose UI (single scroll screen, compare view, bulk)
  ViewModel.kt     — state, single + batch processing (coroutines)
  Engine.kt        — decode/resize/rotate/quantize/encode pipeline
  Codecs.kt        — pure-Kotlin QOI + GIF89a codecs
  Formats.kt       — formats, settings, presets
  Save.kt          — MediaStore save, share sheet, ZIP export
```

## Roadmap

- JPEG XL / WebP v2 via native libjxl/libwp2 (JNI) if platform support lands.
- Animated GIF/WebP input (first frame only today).
- Custom launcher icon (currently the platform default).
