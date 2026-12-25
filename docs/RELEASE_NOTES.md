# Kotatsu Desktop – Complete Windows Edition Release Notes

## Highlights
- **Modern Windows Desktop Shell**: Collapsible left sidebar (Home, Browse, Sources, Library, Categories, Updates, Downloads, History, Bookmarks, Trackers, Statistics, Settings), top toolbar with global search, active download indicator, update badge, and quick theme switcher.
- **Customizable Home Dashboard**: Continue Reading, Recently Updated, Recently Read, Bookmarked Pages, Active Downloads, Popular Manga, Recently Added, Latest Chapters, Active Sources, and Reading Statistics—with show/hide and section reordering.
- **Source Health Monitoring**: Dedicated **Sources** screen with search/filter, enable/disable toggles, and live latency/availability health checks.
- **Page Bookmarks & Categories**: Bookmark any page inside the reader and jump back to it from **Bookmarks**; create, rename, reorder, and delete **Categories**.
- **Enhanced Desktop Reader**: Added `Fit Height`, 90° image rotation, page bookmark toggle, and full keyboard navigation (`Left/Right`, `PageUp/PageDown`, `Home/End`, `Space`, `F`/`F11`, `Esc`, `Ctrl++/-/0`, `N/P`, `H`).
- **Enhanced Download Manager**: Configurable concurrent downloads (1–6), custom download directory, download speed (KB/s / MB/s) & size tracking, queue persistence across restarts, download history, `.cbz`/`.zip` import, `.cbz` export, and corrupted download verification.
- **Windows Integration**: Persists window size, position, last active tab, and sidebar state; supports Windows System Theme detection (`AppsUseLightTheme`) and accent color customization.

## Build & Installation
- **Run from source**: `.\gradlew :desktopApp:run`
- **Run tests**: `.\gradlew :shared:jvmTest`
- **Build Portable Windows App**: `.\gradlew :desktopApp:createDistributable` (output in `desktopApp/build/compose/binaries/main/app/KotatsuDesktop`)
- **Build Windows MSI Installer** *(requires WiX Toolset 3.x)*: `.\gradlew :desktopApp:packageMsi`
