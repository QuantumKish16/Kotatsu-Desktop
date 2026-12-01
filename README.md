# Kotatsu Desktop

An unofficial desktop port of [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo) built with **Kotlin** and **Compose Multiplatform**, bringing fast multi-source manga discovery, library management, offline reading, and a customizable desktop reader to **Windows**.

![Version](https://shields.io)
![Platform](https://shields.io)
![Kotlin](https://shields.io)
![Compose Multiplatform](https://shields.io)
![Total Downloads](https://shields.io)
![Latest Release Downloads](https://shields.io)
---
## 📸 Screenshots

| Library & Global Search | Desktop Manga Reader |
| :---: | :---: |
| ![Library and Search](desktopApp/screenshots/Browse.png) | ![Manga Reader](desktopApp/screenshots/Reader.png) |
| **Offline Downloads** | **7-Category Settings Hub** |
| ![Offline Downloads](desktopApp/screenshots/Downloads.png) | ![Settings Hub](desktopApp/screenshots/Settings.png) |

## ✨ Features

### 📚 Multi-Source Catalog & Global Search
- **Hundreds of Manga Sources:** Browse and search across integrated `kotatsu-parsers-redo` sources with language filtering, sorting, and NSFW content controls.
- **Concurrent Global Search:** Search across multiple enabled sources simultaneously with configurable concurrency limits.

### 📖 Desktop-First Manga Reader
- **Multiple Reading Modes:**
  - **Standard (Single Page)** *(Default)*
  - **Two-Page Spread** (ideal for double-page illustrations)
  - **Webtoon / Vertical Scroll** (with adjustable page width)
- **Per-Manga Reader Memory:** Remembers your reading mode, reading direction (LTR/RTL), and Webtoon page width individually per title—with a prompt to save changes for **This Manga Only** or **Globally (All Manga)**.
- **Seamless Chapter Transitions:** Navigate effortlessly with arrow keys (`←` / `→`), `Spacebar`, or left/right page edge clicks—automatically advancing to the next or previous chapter at chapter boundaries.
- **Borderless Fullscreen & Custom Title Bar:** Toggle borderless fullscreen anytime with `F11` (and exit with `Esc`).
- **Chapter Details Inspector:** View chapter number, volume, scanlator/group, upload date, page progress, and online/offline status directly inside the reader.

### 💾 True Offline Reading & Downloads
- **Instant Offline Playback:** Downloaded chapters (both extracted image folders and `.cbz` archives) load directly from disk with zero network usage.
- **Offline Library Badges:** Manga with saved chapters display a **Saved Offline** icon badge on covers and offline chapter counts across **Favorites** and **History**.
- **Anti-403 CDN Downloader:** Includes source `Referer` and desktop `User-Agent` headers for reliable chapter downloads.

### 🔔 Library Tracking, Notifications & Backup
- **Favorites, History & Auto-Scroll:** Tracks reading progress per chapter and automatically scrolls to your last-read chapter when opening a manga.
- **Background Update Checker:** Periodically checks Favorites for new chapters, showing `+N` cover badges, an in-app banner, and native Windows system tray notifications.
- **7-Category Settings Hub:** Clean, organized settings for *Appearance & General*, *Reader & Display*, *Updates & Notifications*, *Downloads & Storage*, *Performance & Search*, *Backup & Data*, and *About*.
- **Full JSON Backup & Restore:** Export and restore your entire library, reading history, and preferences.

---

## 🚀 Installation (Windows 10 / 11)

Download the latest **`v0.3.0`** build from the [**Releases**](../../releases) page:

### Option 1: Windows Installer (`.msi`) — *Recommended*
1. Download **`KotatsuDesktop-0.3.0.msi`**.
2. Double-click the installer *(if Windows SmartScreen appears, click **More info → Run anyway**)*.
3. Launch **Kotatsu Desktop** from your Desktop shortcut or Start Menu.

### Option 2: Portable Version (`.zip`) — *No Installation Required*
1. Download **`KotatsuDesktop-0.3.0-Windows-Portable.zip`**.
2. Extract the archive anywhere (e.g., Desktop, `D:\`, or a USB drive).
3. Open the extracted folder and double-click **`KotatsuDesktop.exe`**.

> **Note:** Both versions store your library, reading history, settings, and downloaded chapters in `%USERPROFILE%\.kotatsu-desktop`, so switching or upgrading never deletes your data.

---

## ⌨️ Keyboard Shortcuts

| Key | Action |
| :--- | :--- |
| `←` / `→` | Previous / Next page (or switch chapters at chapter boundaries) |
| `Space` | Next page / chapter |
| `F11` | Toggle borderless fullscreen |
| `Esc` | Exit fullscreen or close active overlay |

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 21** (Azul Zulu or JetBrains Runtime recommended)
- **Windows 10/11** (with WiX Toolset 3.x installed for `.msi` packaging)

### Run & Package Commands
```powershell
# Run in development mode
.\gradlew :desktopApp:run

# Run release build
.\gradlew :desktopApp:runRelease

# Build Windows .msi installer (outputs to desktopApp/build/compose/binaries/main-release/msi/)
.\gradlew :desktopApp:packageReleaseMsi

# Build standalone portable app folder (outputs to desktopApp/build/compose/binaries/main-release/app/KotatsuDesktop/)
.\gradlew :desktopApp:createReleaseDistributable
```
> [!IMPORTANT]
> **Upgrading from an older version (`v0.2.0` or earlier)?**
> If the installed app shows **`Failed to launch JVM`**, delete the old installation folder (`C:\Program Files\Kotatsu Desktop` or `C:\Program Files\KotatsuDesktop`) and run the new `.msi` installer again. Your library, history, and downloads in `%USERPROFILE%\.kotatsu-desktop` will remain safe.
---

## 🙏 Acknowledgments
- Built on top of the open-source parser ecosystem from [Kotatsu-Redo](https://github.com/Kotatsu-Redo/Kotatsu-Redo).
- Powered by [JetBrains Compose Multiplatform](https://jetbrains.com), [Coil 3](https://github.io), and [OkHttp](https://github.io).

---

## ⚠️ Disclaimer
This is an unofficial community desktop port and is not affiliated with the original Kotatsu developers. This application does not host or distribute any manga content; all content is fetched directly from third-party sources configured by the user.
