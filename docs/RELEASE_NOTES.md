# Kotatsu-Redo (Fork) v0.4.8 – Windows Release Notes

## Overview
- **Branding & Identity**: Rebranded visible desktop branding, taskbar/tray titles, splash screen, shortcuts, and Windows Apps & Features metadata to **Kotatsu-Redo (Fork)** while keeping `%USERPROFILE%\.kotatsu-desktop` and MSI `UpgradeCode` compatibility intact.
- **About & Upstream Attribution**: Added a complete offline **About Kotatsu-Redo (Fork)** screen crediting the upstream **Kotatsu-Redo** project (`https://github.com/Kotatsu-Redo/Kotatsu-Redo`), verified contributors, open-source libraries, and the fork repository (`https://github.com/margacis2/Kotatsu-Desktop`).
- **AI Manga Colorization (ONNX Runtime)**: Supports optional local CPU/DirectML ONNX colorization models across 3 resource tiers, 8 visual color styles, reference color palette hints, before/after comparison slider/side-by-side preview, cached output toggles, and colorized chapter `.cbz` export.
- **Advanced Desktop Reader & Panel View**: Supports Single Page, Double-Page Spread, Webtoon/Vertical Scroll (with rotation & orientation controls), Horizontal Strip, and AI-assisted Panel View with RTL/LTR reading order and manual boundary overlay.
- **Windows Integration & Installer**: Working `0.4.7 → 0.4.8` MSI upgrades with downgrade protection (`JpPreventDowngrading`), shared Back/`Backspace`/`Alt+Left`/`Escape` debounced navigation, multi-resolution `.ico` assets, and standalone Portable ZIP builds.

## Build & Installation
- **Run from source**: `.\gradlew :desktopApp:run`
- **Run tests**: `.\gradlew :shared:jvmTest`
- **Build Portable Windows App**: `.\gradlew :desktopApp:createDistributable` (output in `desktopApp/build/compose/releases/main/app/KotatsuDesktop`)
- **Build Windows MSI Installer** *(requires WiX Toolset 3.x)*: `.\gradlew :desktopApp:packageMsi` (output in `desktopApp/build/compose/releases/main/msi`)
