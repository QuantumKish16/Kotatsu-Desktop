# Kotatsu Desktop

[![Release](https://shields.io)](https://github.com)
[![Platform](https://shields.io)](https://github.com)
[![Kotlin](https://shields.io)](https://jetbrains.com)

A fast, modern, open-source desktop manga reader powered by **Compose Multiplatform** and **`kotatsu-parsers-redo`**, bringing Kotatsu's extensive catalog of 1,000+ manga sources to **Windows** and **Linux**.

---

## Features
* **1,000+ Manga Sources:** Global multi-source search, single-source browsing, pinned favorite sources, and content-type (**Manga, Comics, Manhwa, Manhua, NSFW**) & **Genre** filters.
* **Built-in Desktop Reader:** Smooth vertical webtoon scroll, single-page, and double-page reading modes with zoom, keyboard navigation, and automatic progress tracking.
* **Offline Downloads:** Download individual chapters or batch-download series into CBZ/folder archives for offline reading.
* **External Tracker Sync:** Connect **AniList** or **MangaBaka** in **Settings → Tracking & Sync** to automatically update chapter progress and reading status.
* **In-App Update Notifier & Chapter Alerts:** Automatic GitHub Release checks on startup and per-manga new chapter notifications via system tray alerts.
* **Network & Proxy Controls:** Built-in DNS-over-HTTPS (`1.1.1.1`, `8.8.8.8`, AdGuard), `wsrv.nl` image optimization proxy, and custom HTTP/SOCKS proxy support.

---

## Installation

Download the latest release from the [**GitHub Releases**](https://github.com/QuantumKish16/Kotatsu-Desktop/releases) page:

### Windows
* **Installer (`.msi`):** Download `KotatsuDesktop-0.4.0.msi` and run the installer.
* **Portable (`.zip`):** Download `KotatsuDesktop-Windows-Portable.zip`, extract it anywhere, and launch `KotatsuDesktop.exe`.

> **⚠️ Important — Windows Launch / SmartScreen & Runtime Notes:**
> * **Windows SmartScreen ("Windows protected your PC"):** Because the installer is not signed with a paid EV code-signing certificate, Windows SmartScreen may block the first launch. Click **More info** → **Run anyway**.
> * **App Fails to Start / Missing DLL or Runtime Error:** Make sure you extracted **all files** from `KotatsuDesktop-Windows-Portable.zip` (do not run `KotatsuDesktop.exe` directly from inside the ZIP archive without extracting), or install/repair the [**Microsoft Visual C++ Redistributable (x64)**](https://aka.ms).
> * **Blank / Glitched Window on Older GPUs:** Launch from Command Prompt/PowerShell with software rendering enabled:
>   ```powershell
>   \$env:SKIKO_RENDER_API="SOFTWARE"; .\KotatsuDesktop.exe
>   ```

### Linux
* **Debian / Ubuntu / Linux Mint (`.deb`):**
  ```bash
  sudo apt install ./kotatsu-desktop_0.4.0-1_amd64.deb
  ```
* **Fedora / RHEL / openSUSE (`.rpm`):**
  ```bash
  sudo dnf install ./kotatsu-desktop-0.4.0-1.x86_64.rpm
  ```

> **⚠️ Important — Linux Launch & GPU Rendering Troubleshooting:**
> * **App Fails to Launch or Crashes Immediately:** Run `/opt/kotatsu-desktop/bin/KotatsuDesktop` from a terminal to view the exact error output.
> * **Wayland / NVIDIA / Blank Window Issue:** Force X11 or software rendering if Skiko/OpenGL fails to initialize on Wayland or hybrid GPUs:
>   ```bash
>   SKIKO_RENDER_API=SOFTWARE /opt/kotatsu-desktop/bin/KotatsuDesktop
>   ```
> * **Missing `libfuse2` / Shared Libraries:** Ensure `libx11-6`, `libxext6`, `libxrender1`, `libxtst6`, `libxi6`, and `libgl1` are installed on minimal Linux distros.

### Cross-Platform Runnable JAR (Windows / Linux / macOS)
Requires **Java 21+** installed on your system:
```bash
java -jar KotatsuDesktop-linux-x64-0.4.0.jar
# or on Windows:
java -jar KotatsuDesktop-windows-x64-0.4.0.jar
```

> **⚠️ Important — JAR Launch Error (`UnsupportedClassVersionError`):**
> If you see `UnsupportedClassVersionError` or `java: command not found`, verify your Java version with `java -version` and install **JDK 21 or newer** (such as Eclipse Temurin 21 or Azul Zulu 21).

---

## Building from Source
1. Clone the repository:
   ```bash
   git clone https://github.com/QuantumKish16/Kotatsu-Desktop.git
   cd Kotatsu-Desktop
   ```
2. Run the desktop app directly with Gradle (JDK 21 required):
   ```bash
   ./gradlew :desktopApp:run
   ```
3. Build native installers:
   ```bash
   # Windows MSI
   ./gradlew :desktopApp:packageMsi

   # Linux DEB & RPM
   ./gradlew :desktopApp:packageDeb :desktopApp:packageRpm
   ```
