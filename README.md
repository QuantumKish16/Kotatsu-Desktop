# Kotatsu Desktop

An unofficial desktop port of [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo) built with **Kotlin** and **Compose Multiplatform**, bringing fast multi-source manga discovery, library management, offline reading, external tracker sync, and a customizable desktop reader to **Windows** and **Linux**.

![Version](https://img.shields.io/github/v/release/QuantumKish16/Kotatsu-Desktop)
![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20Linux-blue)
![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)
![Compose Multiplatform](https://img.shields.io/badge/Compose-Multiplatform-4285F4)
[![Release](https://img.shields.io/github/v/release/QuantumKish16/Kotatsu-Desktop?label=latest%20release)](https://github.com/QuantumKish16/Kotatsu-Desktop/releases/latest)
![Total Downloads](https://img.shields.io/github/downloads/QuantumKish16/Kotatsu-Desktop/total)

---
## 📸 Screenshots

| Library & Global Search | Desktop Manga Reader |
| :---: | :---: |
| ![Library and Search](desktopApp/screenshots/Browse.png) | ![Manga Reader](desktopApp/screenshots/Reader.png) |
| **Offline Downloads** | **10-Category Settings Hub** |
| ![Offline Downloads](desktopApp/screenshots/Downloads.png) | ![Settings Hub](desktopApp/screenshots/Settings.png) |

## ✨ Features

### 📚 Multi-Source Catalog & Global Search
- **1,000+ Manga Sources:** Browse and search across integrated `kotatsu-parsers-redo` sources with language filtering, sorting, and NSFW content controls.
- **Content-Type & Genre Filters:** Filter your Browse search by **All, Manga, Comics, Manhwa, Manhua, or NSFW** plus interactive **Genre** chips across both global and single-source searches.
- **Concurrent Global Search & Source Migration:** Search across multiple enabled sources simultaneously, or use **Find Alternatives** on any manga page to migrate your progress and favorites to another source in one click.

### 📖 Desktop-First Manga Reader
- **Multiple Reading Modes:**
  - **Standard (Single Page)** *(Default)*
  - **Two-Page Spread** (ideal for double-page illustrations)
  - **Webtoon / Vertical Scroll** (with adjustable page width & auto-scroll)
  - **Horizontal Strip**
- **Per-Manga Reader Memory & Color Correction:** Remembers your reading mode, reading direction (LTR/RTL), and Webtoon page width individually per title—plus brightness, contrast, grayscale, invert, and blue-light filter adjustments.
- **Seamless Chapter Transitions:** Navigate effortlessly with arrow keys (`←` / `→`), `Spacebar`, or left/right page edge clicks—automatically advancing to the next or previous chapter at chapter boundaries.
- **Borderless Fullscreen & Custom Title Bar:** Toggle borderless fullscreen anytime with `F11` (and exit with `Esc`).
- **Chapter Details Inspector:** View chapter number, volume, scanlator/group, upload date, page progress, and online/offline status directly inside the reader.

### 💾 True Offline Reading & Downloads
- **Instant Offline Playback:** Downloaded chapters (both extracted image folders and `.cbz` archives) load directly from disk with zero network usage.
- **Offline Library Badges:** Manga with saved chapters display a **Saved Offline** icon badge on covers across **Favorites** and **History**.
- **Anti-403 CDN Downloader:** Includes source `Referer` and desktop `User-Agent` headers for reliable chapter downloads.

### 🔔 Tracking, Background System Tray & Backup
- **Two-Way Tracker Sync (AniList & MangaBaka):** Connect your accounts in **Settings → Tracking & Sync**, link series directly on any manga page, and automatically sync reading progress.
- **Background System Tray & Chapter Alerts:** Keep Kotatsu Desktop running silently in the system tray when closed (with optional **Start Minimized in Tray on Boot**) to scan **Favorites & History** for new chapters, displaying `+N` badges across both screens alongside native desktop notifications.
- **In-App Update Notifier & Animated Splash Screen:** Instant startup splash screen and automatic GitHub Release checks on launch with OS-aware one-click downloads.
- **Network & Proxy Controls:** Built-in DNS-over-HTTPS (`1.1.1.1`, `8.8.8.8`, AdGuard, `0ms`), `wsrv.nl` image optimization proxy, and custom HTTP/SOCKS proxy support.
- **10-Category Settings Hub & Cross-Platform Backup:** Organized settings with periodic auto-backups, full JSON export/restore, and Android Kotatsu `.bk.zip` backup import.

---

## 🚀 Installation

Download the latest **`v0.4.1`** build from the [**Releases**](../../releases) page:

### Windows 10 / 11

#### Option 1: Windows Installer (`.msi`) — *Recommended*
1. Download **`KotatsuDesktop-0.4.1.msi`**.
2. Double-click the installer *(if Windows SmartScreen appears, click **More info → Run anyway**)*.
3. Launch **Kotatsu Desktop** from your Desktop shortcut or Start Menu.

#### Option 2: Portable Version (`.zip`) — *No Installation Required*
1. Download **`KotatsuDesktop-Windows-Portable.zip`**.
2. Extract the archive anywhere (e.g., Desktop, `D:\`, or a USB drive).
3. Open the extracted folder and double-click **`KotatsuDesktop.exe`**.

### Linux

#### Debian / Ubuntu / Linux Mint (`.deb`)
```bash
sudo apt install ./kotatsu-desktop_0.4.1-1_amd64.deb
```

#### Fedora / RHEL / openSUSE (`.rpm`)
```bash
sudo dnf install ./kotatsu-desktop-0.4.1-1.x86_64.rpm
```

### Cross-Platform Runnable JAR (Windows / Linux / macOS)
Requires **Java 21+** installed on your system:
```bash
java -jar KotatsuDesktop-linux-x64-0.4.1.jar
# or on Windows:
java -jar KotatsuDesktop-windows-x64-0.4.1.jar
```

> **Note:** All versions store your library, reading history, settings, and downloaded chapters in `~/.kotatsu-desktop` (`%USERPROFILE%\.kotatsu-desktop` on Windows), so switching or upgrading never deletes your data.

> [!IMPORTANT]
> **Troubleshooting Launch & Startup Errors**
> - **Upgrading from `v0.2.0` or earlier on Windows (`Failed to launch JVM`):** Delete the old installation folder (`C:\Program Files\Kotatsu Desktop` or `C:\Program Files\KotatsuDesktop`) and run the new `.msi` installer again.
> - **Windows Portable fails to start / missing DLL:** Ensure you extracted **all files** from the `.zip` archive before running `KotatsuDesktop.exe` (do not launch it directly from inside the ZIP preview), or install the [Microsoft Visual C++ Redistributable (x64)](https://aka.ms).
> - **Blank or glitched window on Wayland / NVIDIA / older GPUs:** Launch with software rendering enabled:
>   - **Windows (PowerShell):** `\$env:SKIKO_RENDER_API="SOFTWARE"; .\KotatsuDesktop.exe`
>   - **Linux:** `SKIKO_RENDER_API=SOFTWARE /opt/kotatsu-desktop/bin/KotatsuDesktop`
> - **Runnable `.jar` (`UnsupportedClassVersionError`):** Verify `java -version` shows **JDK 21 or newer** (such as Eclipse Temurin 21 or Azul Zulu 21).

---

## ⌨️ Keyboard Shortcuts

| Key | Action |
| :--- | :--- |
| `←` / `→` | Previous / Next page (or switch chapters at chapter boundaries) |
| `Space` | Next page / chapter |
| `F11` | Toggle borderless fullscreen |
| `Esc` | Exit fullscreen or toggle reader HUD |
| `H` | Toggle reader HUD |
| `Ctrl` + `+` / `-` / `0` | Zoom in / Zoom out / Reset zoom |

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 21** (Azul Zulu or JetBrains Runtime recommended)
- **Windows 10/11** (with WiX Toolset 3.x installed for `.msi` packaging) or **Linux** (`rpm`, `fakeroot`, `binutils` for `.deb` / `.rpm` packaging)

### Run & Package Commands
```powershell
# Run in development mode
.\gradlew :desktopApp:run

# Build Windows .msi installer
.\gradlew :desktopApp:packageMsi

# Build standalone portable Windows folder
.\gradlew :desktopApp:createDistributable

# Build Linux .deb and .rpm packages
./gradlew :desktopApp:packageDeb :desktopApp:packageRpm

# Build standalone runnable JAR for current OS
./gradlew :desktopApp:packageUberJarForCurrentOS
```

---

## 🙏 Acknowledgments
- Built on top of the open-source parser ecosystem from [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo) [0.1.4].
- Powered by [JetBrains Compose Multiplatform](https://jetbrains.com) [0.1.7], [Coil 3](https://github.io), and [OkHttp](https://github.io).

---

## ⚠️ Disclaimer
This is an unofficial community desktop port and is not affiliated with the original Kotatsu developers. This application does not host or distribute any manga content; all content is fetched directly from third-party sources configured by the user.
