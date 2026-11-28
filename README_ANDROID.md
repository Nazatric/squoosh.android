# Squoosh for Android

A super-minimal, fast, native port of [Squoosh](https://squoosh.app) in
**Kotlin + Jetpack Compose** (no WebView, no WASM, no heavy dependencies).
Everything runs on-device — nothing is uploaded.

## Download

Latest APK (auto-built by GitHub Actions on every push):

- **Release APK (1.1 MB, recommended):**
  https://github.com/Nazatric/squoosh.android/releases/download/android-latest/squoosh-android-release.apk
- Debug APK:
  https://github.com/Nazatric/squoosh.android/releases/download/android-latest/squoosh-android-debug.apk
- Release page: https://github.com/Nazatric/squoosh.android/releases/tag/android-latest

Install the APK directly on your phone (allow "Install unknown apps" for
your browser/files app). Requires Android 8.0+ (API 26+).

Current version: **1.1.0**. Builds are signed with a committed, throw-away
keystore (`android/keystore/squoosh.p12`), so every future CI build installs
as an update over the previous one. If you installed 1.0.0, uninstall it once —
that build was signed with an ephemeral key.

Not for Play Store upload; a store release needs a private upload key.

## Features

Parity with the Squoosh web app:

| Web feature | Android |
| --- | --- |
| MozJPEG encoder | JPEG encoder (quality slider, default 75) |
| OxiPNG encoder | PNG encoder (lossless) |
| WebP encoder | WebP lossy/lossless (default 75) |
| AVIF encoder | AVIF output when the device exposes an AVIF `CompressFormat` (Android 12+), otherwise a clear error |
| Browser GIF encoder | GIF89a encoder (pure Kotlin LZW) |
| QOI encoder/decoder | QOI encoder/decoder (pure Kotlin) |
| Decoders (JPEG/PNG/WebP/GIF/BMP/AVIF) | Platform decoders + QOI |
| Resize (triangle/catrom/mitchell/lanczos3) | Same kernels, separable resampler |
| Reduce palette (quantize) | Median-cut + Floyd–Steinberg dither |
| Rotate (0/90/180/270) | Same |
| Before/after compare slider | Same (drag divider) |
| Size/savings readout | Same (+ elapsed time) |
| Save / download | Save to gallery (Pictures/Squoosh) + share sheet |
| JPEG XL, WebP v2 | Decode-only (no public Android encoder; web ships WASM codecs) |

## Using it

The screen is a numbered list, so nothing is hidden:

1. **Format** — full-width rows with a one-line description of each format
   (WebP is marked *Recommended*; formats your device can't encode are greyed
   out with the reason).
2. **Quality** — Smaller / Balanced / Best presets plus a slider that explains
   what the value means.
3. **Size** — resize with an aspect-locked width field, 50%/25% shortcuts, and
   a choice of resampling method.
4. **Rotation** — None / 90° / 180° / 270°.
5. **Colours** — optional palette reduction with dithering.

A summary line above **Compress** tells you exactly what you'll get
(`WebP · quality 75 · 1200×896 → sample-photo.webp`). After compressing, the
result card shows before/after sizes, savings, dimensions and timing, with
**Save to gallery** and **Share** buttons.

Gestures: scroll anywhere including over the image; the compare divider only
captures touches that start on its round handle, so system back-swipe and
gesture navigation keep working. Edge-to-edge layout with safe-area insets and
predictive back are enabled.

Bulk lives at the bottom of the same screen: it says how many images it will
process with the settings above, shows per-file progress, and offers
**Export ZIP**, **Save all** and **Share ZIP**.

QoL extras the web app doesn't have:

- **Bulk mode**: multi-select images, apply one set of settings to all
  (3-way parallel), per-file progress, total savings.
- **Export all as ZIP** (save to a file or share), or save all to gallery.
- **Presets**: Web, Smallest, Photo, AVIF, Lossless (WebP/PNG).
- **Quick resize**: 50% / 25% / Original buttons, fit (center-crop) mode.
- **Sample photo**: a bundled 1200×896 landscape JPEG to try the app without
  picking a file (the original size is real, so savings are honest).
- **EXIF orientation** auto-applied; large photos are downsampled on decode
  to avoid OOM; dark/light theme follows the system.

## Fully offline

`AndroidManifest.xml` explicitly removes the `INTERNET` permission
(`tools:node="remove"`), so no dependency can re-add it — the app physically
cannot reach the network. There is no analytics, no crash reporting and no ads.

## How it stays small and fast

- No WebView, no WASM runtime, no image-loading library — one 1.1 MB APK.
- Decoding is bounds-first with `inSampleSize`, so a 50 MP photo never
  allocates a full-resolution buffer just to make a thumbnail.
- Resizing is a separable, scale-aware resampler (Lanczos3 by default) run in
  bands, and dithering uses two row buffers: memory stays bounded on big images.
- Bulk mode runs three images at a time on `Dispatchers.Default`.
- QOI and GIF89a encoders are pure Kotlin (a few hundred lines) instead of
  native dependencies.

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
assets/sample_photo.jpg — bundled sample photo
keystore/squoosh.p12    — throw-away signing key for sideloadable updates
```

## Roadmap

- JPEG XL / WebP v2 via native libjxl/libwp2 (JNI) if platform support lands.
- Animated GIF/WebP input (first frame only today).
- Animated GIF/WebP output (input is first-frame only today).
