# Kotatsu Desktop

An unofficial desktop port of [Kotatsu-Redo](https://github.com) built with **Kotlin** and **Compose Multiplatform**, bringing fast multi-source manga discovery, library management, offline reading, external tracker & Kotatsu Server sync, AI-assisted Panel View, and local ONNX manga colorization to **Windows** and **Linux**.

![Version](https://img.shields.io/github/v/release/QuantumKish16/Kotatsu-Desktop)
![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20Linux-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Compose Multiplatform](https://img.shields.io/badge/Compose-Multiplatform-4285F4)
[![Release](https://img.shields.io/github/v/release/QuantumKish16/Kotatsu-Desktop?label=latest%20release)](https://github.com/QuantumKish16/Kotatsu-Desktop/releases/latest)
![Total Downloads](https://img.shields.io/github/downloads/QuantumKish16/Kotatsu-Desktop/total)
---

## 📸 Screenshots

| Home Dashboard | Browse & Multi-Source Search |
| :---: | :---: |
| ![Home Dashboard](desktopApp/screenshots/Home.png) | ![Library and Search](desktopApp/screenshots/Browse.png) |
| **Desktop Manga Reader** | **AI Panel Reading Mode** |
| ![Manga Reader](desktopApp/screenshots/Reader.png) | ![Panel Reading Mode](desktopApp/screenshots/PanelView.png) |
| **AI Colorization Model Studio** | **Side-by-Side Original vs AI Colorized** |
| ![AI Colorization Studio](desktopApp/screenshots/AIColorization.png) | ![Original vs Colorized Comparison](desktopApp/screenshots/ColorComparison.png) |
| **Offline Downloads** | **Settings Hub** |
| ![Offline Downloads](desktopApp/screenshots/Downloads.png) | ![Settings Hub](desktopApp/screenshots/Settings.png) |

---

##  Features

###  Multi-Source Catalog & Global Search
- **1,000+ Manga Sources:** Browse and search across integrated `kotatsu-parsers-redo` sources with language filtering, sorting (`Popular`, `Latest`, `New`, `Top Rated`), source health/latency diagnostics, and NSFW content controls.
- **Content-Type & Genre Filters:** Filter your Browse search by **All, Manga, Comics, Manhwa, Manhua, or NSFW** plus interactive **Genre** chips across both global and single-source searches.
- **Concurrent Global Search & Source Migration:** Search across multiple enabled sources simultaneously without UI blocking, or use **Find Alternatives** on any manga page to migrate your progress and favorites to another source in one click.

###  Desktop-First Manga Reader & AI Panel View
- **Multiple Reading Modes:**
  - **Single Page** *(Default — with `Fit Screen`, `Fit Width`, `Fit Height`, `Original Size`, and `LTR`/`RTL` support)*
  - **Two-Page Spread** *(ideal for double-page illustrations, with spread offset control)*
  - **Webtoon / Vertical Scroll** *(with adjustable page width %, panel spacing, auto-scroll, and 90° rotation)*
  - **Horizontal Strip**
- **AI-Assisted Panel Reading Mode:**
  - Automatically detects individual manga/comic panels via local ONNX models (`RF-DETR` / `YOLOv26n`) or contour detection, smoothly zooming into each panel following your `LTR` or `RTL` reading direction.
  - Includes an interactive **Overlay & Boundary Editor** to inspect, add, resize, reorder, or delete panel boxes, plus persistent panel coordinate caching (`~/.kotatsu-desktop/panel_cache`).
- **Per-Manga Reader Memory & Color Correction:** Remembers your reading mode, reading direction, and Webtoon page width individually per title—plus brightness, contrast, grayscale, invert, and blue-light filter adjustments.
- **Desktop Controls:** Cursor-centered `Ctrl + Scroll` zoom, drag-to-pan, double-click zoom, mouse back/forward navigation, page bookmarks, auto-hiding HUD, and borderless fullscreen (`F11`).

###  Local AI Manga Colorization (ONNX Runtime)
Runs **100% locally** on your machine via ONNX Runtime (CPU with optional DirectML GPU acceleration on Windows — no cloud APIs or external accounts required after model download):
- **10 Verified Open-Source ONNX Models Across 3 Resource Tiers** *(downloaded on demand with SHA-256 verification)*:
  - **Lightweight:** `Mini-UNet MobileNetV3 (v3.0)` (~15.3 MB, Unlicense), `Manga Colorizer v2 (INT8)` (~31.0 MB, MIT)
  - **Balanced:** `Manga Colorization v2 (FP16)` (~58.8 MB, MIT), `Manga Colorization v2 (FP16-Safe)` (~58.9 MB, MIT), `ColorUNet-Manga-61M (FP16)` (~63.1 MB, MIT), `DDColor-Tiny Dual-Decoder` (~117.3 MB, Apache-2.0)
  - **High Quality:** `ColorUNet-Manga-61M (FP32)` (~125.9 MB, MIT), `Manga Light Colorizer v6 (GAN)` (~182.5 MB, CC-BY-NC-SA-4.0), `DDColor Artistic (Large)` (~447.9 MB, Apache-2.0), `DDColor Paper (Large)` (~447.9 MB, Apache-2.0)
- **Content Presets & 8 Color Styles:** Content-aware presets (`Auto`, `Manga`, `Manhwa / Webtoon`, `Manhua`, `Comics`, `Illustration`, `Dark Ink Wash`) and visual styles (`Natural Anime`, `Vibrant Anime`, `Soft Pastel`, `Cinematic`, `Watercolor`, `Manga Print Color`, `Dark Fantasy`, `Custom Palette`), plus optional color-reference image guidance.
- **Comparison Previews & CBZ Export:** Interactive **Side-by-Side**, **Before/After Slider**, **Original Only**, **Colorized Only**, and **Model A vs Model B** previews; toggle **Original | AI Colorized** directly in the reader; save colorized PNG pages or **Export CBZ** of an entire colorized chapter without altering original files.

###  True Offline Reading, Downloads & Sync
- **Instant Offline Playback:** Downloaded chapters (extracted folders and `.cbz`/`.zip` archives) load directly from disk with zero network usage, pause/resume queue controls, and **Saved Offline** cover badges.
- **Customizable Home Dashboard & Start Screen:** Launch straight into **Home**, **Favorites / Library**, **History**, **Updates**, or **Browse**, with a collapsible navigation sidebar and customizable Home sections.
- **Two-Way Tracker & Kotatsu Server Sync:** Sync progress with **AniList**, **MangaBaka**, and **Kotatsu Sync Server** (`kotatsuredo.app` or self-hosted `kotatsu-syncserver`), plus JSON backup export/restore and Android Kotatsu `.bk.zip` import.
- **Background System Tray & Auto-Updater:** Keep Kotatsu Desktop running silently in the system tray (single-instance restored when clicking the desktop shortcut) to check for new chapters and GitHub Releases automatically.

---

##  Installation (`v0.5.0`)

Download the latest **`v0.5.0`** build from the [**Releases**](https://github.com) page:

### Windows 10 / 11

#### Option 1: Windows Installer (`.msi`) — *Recommended*
1. Download **`KotatsuDesktop-0.5.0.msi`**.
2. Double-click the installer *(if Windows SmartScreen appears, click **More info → Run anyway**)*.
   - **Upgrading from an older release:** Run the `0.5.0` `.msi` directly—Windows Installer upgrades your existing installation automatically while preserving all user data.
3. Launch **Kotatsu Desktop** from your Desktop shortcut or Start Menu.

#### Option 2: Portable Version (`.zip`) — *No Installation Required*
1. Download **`KotatsuDesktop-Windows-Portable.zip`**.
2. Extract **all files** to a folder (do not launch directly from inside Windows Explorer's ZIP preview).
3. Open the extracted folder and double-click **`KotatsuDesktop.exe`**.

### Linux

#### Debian / Ubuntu / Linux Mint (`.deb`)
```bash
      sudo apt install ./kotatsu-desktop_0.5.0-1_amd64.deb
```
#### Fedora / RHEL / openSUSE (`.rpm`)
```bash
sudo dnf install ./kotatsu-desktop-0.5.0-1.x86_64.rpm
```
### Cross-Platform Runnable JAR (Windows / Linux / macOS)
Requires **Java 21+** installed on your system:
````bash
java -jar KotatsuDesktop-linux-x64-0.5.0.jar
# or on Windows:
java -jar KotatsuDesktop-windows-x64-0.5.0.jar
````
**User Data Preservation**: 
All builds store your library, reading history, bookmarks, settings, downloads, ONNX models, and caches in ~/.kotatsu-desktop (%USERPROFILE%\.kotatsu-desktop on Windows), completely separate from application binaries.

> [!IMPORTANT]
> **Troubleshooting Launch & Startup Errors**
> - **Upgrading from v0.2.0 or earlier on Windows (Failed to launch JVM):** Delete the old installation folder (`C:\Program Files\Kotatsu Desktop` or `C:\Program Files\KotatsuDesktop`) and run the new `.msi` installer again.
> - **Windows Portable fails to start / missing DLL:** Ensure you extracted **all files** from the `.zip` archive before running `KotatsuDesktop.exe` (do not launch it directly from inside the ZIP preview), or install the [Microsoft Visual C++ Redistributable (x64)](https://aka.ms).
> - **Blank or glitched window on Wayland / NVIDIA / older GPUs:** Launch with software rendering enabled:
>   - **Windows (PowerShell):** `\$env:SKIKO_RENDER_API="SOFTWARE"; .\KotatsuDesktop.exe`
  >   - **Linux:** `SKIKO_RENDER_API=SOFTWARE /opt/kotatsu-desktop/bin/KotatsuDesktop`
> - **Runnable `.jar` (`UnsupportedClassVersionError`):** Verify `java -version` shows **JDK 21 or newer** (such as Eclipse Temurin 21 or Azul Zulu 21).

## ⌨️ Keyboard Shortcuts

| Key | Action |
| :--- | :--- |
| `←` /` →` or `Page Up` / `Page Down`| Previous / Next page (respects RTL direction; switches chapters at boundaries) |
| `Space` / `Shift + Space` | Next / Previous page (or scroll smoothly in Webtoon mode, configurable in Settings)|
| `Home` / `End` | Jump to first / last page of the chapter |
| `Backspace` / `Alt + ←` | Navigate backward (automatically ignored while typing in search/filter fields)|
| `F11`or`F` | Toggle borderless fullscreen|
| `Esc` | Exit fullscreen, close active dialog/preview, or exit the Reader|
| `H` | Show / hide Reader HUD|
| `Ctrl + +` / `Ctrl + -` / `Ctrl + 0` | Zoom in / Zoom out / Reset zoom (or Ctrl + Mouse Wheel at cursor)|
| `Ctrl + R` / `Ctrl + Shift + R` | Rotate page 90° clockwise / counterclockwise|
| `N` / `P`| Next / Previous chapter|
| `B` | Toggle page bookmark|
| `F / W / G / O` | Fit screen / Fit width / Fit height / Original size (when F fullscreen shortcut is disabled)|
| `R` | Toggle Right-to-Left / Left-to-Right reading direction|
| `Ctrl + F`| Focus global search bar outside the Reader|

---

## Building from Source
 ### Prerequisites
- JDK 21 (Azul Zulu 21 or JetBrains Runtime recommended)
- Windows 10/11 (WiX Toolset 3.x is handled automatically via Gradle for .msi packaging) or Linux (rpm, fakeroot, binutils for .deb / .rpm packaging)

### Run & Package Commands
```bash
# Run in development mode
.\gradlew :desktopApp:run

# Run release build with ProGuard verification
.\gradlew :desktopApp:runRelease

# Run shared unit tests
.\gradlew :shared:jvmTest

# Build Windows .msi installer
.\gradlew :desktopApp:packageMsi

# Build standalone portable Windows folder
.\gradlew :desktopApp:createDistributable

# Build Linux .deb and .rpm packages
./gradlew :desktopApp:packageDeb :desktopApp:packageRpm

# Build standalone runnable JAR for current OS
./gradlew :desktopApp:packageUberJarForCurrentOS
```
## Acknowledgments & Open-Source Licenses

### Upstream Project & Contributors

- Built on top of the open-source Kotatsu-Redo project (GPL-3.0) and kotatsu-parsers-redo (GPL-3.0).
- Credit and appreciation to **Koitharu** (original Kotatsu creator), **ztimms73** (Kotatsu-Redo maintainer), **margacis2** (UI & AI Colorization fork contributions), and all community contributors.

### Core Libraries & AI Models

- **Kotlin** (2.5.0) & **Kotlinx Coroutines / Serialization** — Apache-2.0
- **JetBrains Compose Multiplatform & Material 3** (1.13.0) — Apache-2.0
- **Coil 3** (3.7.0) & **OkHttp / DoH** (5.5.1) — Apache-2.0
- **Microsoft ONNX Runtime** (1.32.0, optional local download) — MIT
- **Jsoup** (1.24.1) — MIT
- **Optional ONNX Colorization Models** — Licensed individually by their upstream authors (Unlicense, MIT, Apache-2.0, CC-BY-NC-SA-4.0)

##  Support & License

***If you find Kotatsu Desktop useful, consider supporting development on GitHub Sponsors.***

---
## Disclaimer

Kotatsu Desktop is an unofficial, community-built desktop app. It is not affiliated with or endorsed by the original Kotatsu or Kotatsu-Redo teams, or by any content source it can access.

The developers do not host, store or distribute any manga or other content. ***The app works like a web browser***: content is loaded from third-party websites, which are responsible for it. ***Send copyright or DMCA takedown requests to the website hosting the content.***

You are responsible for using the app in line with the laws where you live and the terms of the sites you visit. Please support creators by buying official releases where available.

The software is provided without warranty, as set out in the **GPL-3.0 license**.