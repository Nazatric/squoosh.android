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

Current version: **1.3.0**. Builds are signed with a committed, throw-away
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

Two screens, so navigation behaves the way Android users expect:

**Library** — a grid of everything you loaded.
- Big tonal card at the top summarising the current output (`WebP · q75`), tap
  it to open the settings sheet.
- Primary **Compress all N** button, which becomes a live progress bar and
  then a large `−68%` saving figure for the whole set.
- Each tile shows its own result once compressed (`−77%`, new size vs old).
- Extended FAB to add more images; export card with *Save all*, *Share* and
  *Export all as ZIP file* (full-width buttons, no squeezed labels).
- The labelled **Clear** action in the app bar asks for confirmation before
  emptying the list.

**Editor** — tap any tile to open it.
- Full-height before/after slider: drag the round handle, and everything else
  scrolls or triggers system gestures normally.
- `←` in the app bar, the system back gesture and the back button all return to
  the library (`BackHandler`); the app opts out of predictive-back animations so
  the activity is never dismissed before the handler runs.
- `⋮` → *Remove this image* takes a single image out of the list (with a
  confirmation dialog that makes clear your original file is untouched).
- `‹ ›` arrows flip between images, each keeping its own compressed result, so
  before/after works for every image in a batch, not just one.
- Bottom panel: before → after sizes, the `−77%` figure in display type, the
  Compress button and Save/Share.

**Settings** open in a Material 3 modal bottom sheet: presets, format rows with
descriptions, a Smaller/Balanced/Best segmented control plus slider, resize with
aspect-locked fields, rotation segmented control and palette reduction.

Resize is **percent-based by default** (25/50/75/100 or a slider), so a batch
of differently sized photos is scaled consistently; switch to *Exact size* when
you need a specific pixel width.

### Accessibility

- The comparison slider exposes a description, a live percentage and two
  screen-reader actions ("show more of the original / compressed image").
- Result figures are a polite live region, so savings are announced after a run.
- Buttons use minimum heights rather than fixed heights, so they grow with the
  system font scale; icon-only controls all carry content descriptions.

Design follows the Material 3 Expressive direction: tonal surface scale, 28 dp
card shapes, pill buttons, emphasized display type for the numbers that matter,
contained cards instead of paragraphs of text, and rich iconography.

QoL extras the web app doesn't have:

- **Bulk mode**: multi-select images, apply one set of settings to all
  (3-way parallel), per-file progress, total savings.
- **Export all as ZIP** (save to a file or share), or save all to gallery.
- **Presets**: Web, Smallest, Photo, AVIF, Lossless (WebP/PNG).
- **Quick resize**: 50% / 25% / Original buttons, fit (center-crop) mode.
- **Sample images**: the three demo images that ship with squoosh.app — the red
  panda photo, the artwork and a device screenshot — bundled so you can try the
  app (and bulk mode) without picking a file.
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
  App.kt           — root shell: navigation, file pickers, snackbars
  HomeScreen.kt    — library grid, savings summary, export row
  EditorScreen.kt  — before/after editor with prev/next
  SettingsSheet.kt — bottom sheet with all encode options
  CompareView.kt   — letterboxed comparison slider (handle-only drags)
  Components.kt    — shared small composables
  Theme.kt         — Material 3 color/shape/type (expressive treatment)
assets/sample_*.jpg|png — the squoosh.app demo images
res/mipmap-*          — launcher icon from the official Squoosh artwork
keystore/squoosh.p12    — throw-away signing key for sideloadable updates
```

## Roadmap

- JPEG XL / WebP v2 via native libjxl/libwp2 (JNI) if platform support lands.
- Animated GIF/WebP input (first frame only today).
- Animated GIF/WebP output (input is first-frame only today).
