# [Squoosh]!

[Squoosh] is an image compression web app that reduces image sizes through numerous formats.

> **Android app:** this repository also carries a native Kotlin + Jetpack Compose
> port of Squoosh — see [README_ANDROID.md](README_ANDROID.md). It is free and
> offline; if it helped you, you can [support it](README_ANDROID.md#support-this-project).

### Support

The Android port is free, ad-free and fully offline. If it saved you some
megabytes, a thank-you over UPI is always welcome:
<img src="docs/support/fampay.png" alt="FamPay" width="16" height="16" align="absmiddle"> **`nazaqat@fam`** —
[donate page](https://nazatric.github.io/squoosh.android/) ·
[QR and details](README_ANDROID.md#support-this-project).

# Privacy

Squoosh does not send your image to a server. All image compression processes locally.

However, Squoosh utilizes Google Analytics to collect the following:

- [Basic visitor data](https://support.google.com/analytics/answer/6004245?ref_topic=2919631).
- The before and after image size value.
- If Squoosh PWA, the type of Squoosh installation.
- If Squoosh PWA, the installation time and date.

# Developing

To develop for Squoosh:

1. Clone the repository
1. To install node packages, run:
   ```sh
   npm install
   ```
1. Then build the app by running:
   ```sh
   npm run build
   ```
1. After building, start the development server by running:
   ```sh
   npm run dev
   ```

# Contributing

Squoosh is an open-source project that appreciates all community involvement. To contribute to the project, follow the [contribute guide](/CONTRIBUTING.md).

[squoosh]: https://squoosh.app
