# Skullz PDF for Android

A minimal, fast, OLED-dark PDF reader for Android inspired by desktop **Skullz PDF**, built with Kotlin, Jetpack Compose, and native `PdfRenderer`.

## Features

- **Reading modes:** Book (default), continuous Scroll, and Text Reflow
- **Page-turn animations:** Paper Curl, 3D Flip, Slide, Fade, or None
- **Recolor / Dark mode:** Built-in presets (*Skullz Dark*, *OLED Black*, *Warm Sepia*, *Night Amber*, *Catppuccin*, *Gruvbox*, *Midnight*), custom hex colors, *Keep Hue*, and *Reverse Video*
- **Readability:** Auto-crop white margins, 0–80% night dimmer, supersampled rendering, and focal-point pinch / double-tap zoom with full 2D panning
- **Ergonomics:** One-handed tap zones, volume key page turns, Portrait/Landscape toggle, half-height live-preview Comfort sheet, and a customizable bottom quick bar
- **Library & tools:** Smart-case search, filterable Table of Contents, bookmarks, reading-position history, and Open With / Share intent support

## Download

Grab the latest signed APK from the [Releases](https://github.com/Albanaurics/Skullz-Pdf-Android/releases) page (Android 8.0+ / API 26+).

## Build from Source

1. Open this folder in **Android Studio** (JDK 17–21, Android SDK 35).
2. Let Gradle sync and run on your device or emulator (`./gradlew assembleDebug`).
3. For a signed release build (`./gradlew assembleRelease`), add your own local `keystore.properties` (gitignored):

```properties
storeFile=your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```
