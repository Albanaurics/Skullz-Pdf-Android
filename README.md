# Skullz PDF for Android

A lightweight, minimalist, OLED-dark PDF reader for Android inspired by desktop **Skullz PDF** (built in Kotlin + Jetpack Compose + native Android `PdfRenderer`).

## Features

- **Minimalist & Fast**: Native Kotlin + Jetpack Compose UI matching desktop Skullz PDF's exact monochrome palette (`#0D0D0D` background, `#141414` panels, `#E5E5E5` ink, monospace status bar).
- **Smooth Reader & Layouts**: Continuous scrolling, pinch-to-zoom & double-tap zoom, **Fit Width / Best Fit**, **Dual-Page (2-up)** view, and 90° clockwise rotation.
- **Recolor / Dark Mode**:
  - Fast GPU `ColorMatrix` recolor (zero pixel-loop overhead).
  - Optional **Keep Hue** mode (`recolor-keephue`) to preserve diagram and photo colors while remapping luminance.
  - **Reverse Video** toggle.
  - Presets: *Skullz Dark*, *Catppuccin*, *Gruvbox*, *Sepia Paper*, *Midnight*, plus custom hex colors (`Light (BG)` / `Dark (FG)`).
- **Search, TOC & Bookmarks**:
  - Smart-case full-document search (via `pdfbox-android` for API 26+ compatibility) with progress bar, match count, and previous/next navigation.
  - Filterable Table of Contents bottom sheet with indented hierarchy.
  - Per-document Bookmarks (add, label, jump, delete).
- **Storage & Intents**:
  - Storage Access Framework file picker (`Open`).
  - Registers for **Open with** (`ACTION_VIEW`) and **Share** (`ACTION_SEND`) intents from file managers, browsers, and chat apps.
  - Recent documents list with reading progress and automatic per-file page/zoom/rotation/recolor history.

## Building the APK

### Option 1: GitHub Actions (recommended — no local Android SDK needed)

1. Push this folder to a GitHub repository.
2. Open the **Actions** tab — the `Build Skullz PDF Android APK` workflow runs automatically on pushes to `main`/`master` (or manually via **Run workflow**).
3. Download the `skullz-pdf-android-debug` artifact and install `app-debug.apk` on your Android device.

### Option 2: Android Studio (local)

1. Open this folder in Android Studio (Ladybug or newer).
2. Let Gradle sync (uses JDK 17 and Android SDK 35).
3. Run on a connected device/emulator or click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## Project Structure

```text
app/src/main/java/com/skullz/pdf/
├── SkullzPdfApp.kt              # PDFBoxResourceLoader init
├── MainActivity.kt              # Edge-to-edge host, file picker, VIEW/SEND intents
├── data/
│   ├── Models.kt                # Settings, presets, TOC, bookmarks, search, metadata
│   └── PreferencesStore.kt      # SharedPreferences persistence (settings, recents, history, bookmarks)
├── pdf/
│   ├── PdfEngine.kt             # Thread-safe PdfRenderer + LRU cache + PDFBox TOC/search
│   └── RecolorProcessor.kt      # GPU ColorMatrix + Keep-Hue HSV pixel processor
└── ui/
    ├── ReaderViewModel.kt       # State & coroutine orchestration
    ├── theme/Theme.kt           # Exact desktop Skullz PDF dark palette
    ├── screens/
    │   ├── HomeScreen.kt        # Minimalist landing screen & recent documents
    │   └── ReaderScreen.kt      # Reader, gestures, dual-page, top/bottom bars
    └── components/
        ├── SearchBar.kt         # Smart-case search overlay
        ├── TocSheet.kt          # Filterable Table of Contents modal sheet
        ├── BookmarksSheet.kt    # Per-document bookmarks modal sheet
        ├── RecolorSheet.kt      # Recolor presets, keep-hue, reverse-video, custom hex
        └── DocInfoDialog.kt     # Key-value PDF metadata dialog
```
