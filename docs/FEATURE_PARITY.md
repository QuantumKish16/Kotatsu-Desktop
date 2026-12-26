# Feature Parity Report: Kotatsu-Redo (Android) vs Kotatsu-Redo (Fork) (Windows)

| Category | Feature | Android (`Kotatsu-Redo`) | Windows (`Kotatsu-Redo (Fork)`) | Notes |
| :--- | :--- | :---: | :---: | :--- |
| **Architecture** | `kotatsu-parsers-redo` source engine | ✅ | ✅ | Shared JVM parser library via JitPack |
| | Native UI without emulator/WebView | ✅ (Android Views/Compose) | ✅ (Compose Multiplatform) | Hardware-accelerated Skiko/Direct3D + Software fallback |
| | Persistent local storage | ✅ (Room/SQLite) | ✅ (JSON + Disk Cache) | Portable `%USERPROFILE%\.kotatsu-desktop` store |
| **Layout & Navigation** | Desktop Left Sidebar + Collapsible Rail | ❌ (Mobile Bottom Bar) | ✅ | Home, Browse, Sources, Library, Categories, Updates, Downloads, History, Bookmarks, Trackers, Stats, Settings |
| | Top Toolbar with Global Search & Quick Actions | ✅ | ✅ | Global search, active downloads indicator, updates badge, theme switcher |
| | Remember Window Size, Position & Last Tab | N/A | ✅ | Persisted across restarts |
| **Home Dashboard** | Continue Reading, Recently Read/Added/Updated | ✅ | ✅ | Progressive loading, customizable & reorderable sections |
| | Popular Manga, Bookmarked Pages, Active Downloads | ✅ | ✅ | Real source data + live download state |
| **Discovery & Sources** | Multi-source Global Search & Filters | ✅ | ✅ | Language, Content Type, Genre, Sort, NSFW toggle |
| | Source Health Monitoring & Diagnostics | ❌ | ✅ | Live latency & error tracking (`probeSourceHealth`) |
| | Enable/Disable Sources & Source Migration | ✅ | ✅ | Per-source toggles + Find Alternatives migration |
| **Manga Details** | Cover, Alt Titles, Description, Tags, Status | ✅ | ✅ | Full metadata + cached details |
| | Chapter Search, Sort, Filter & Batch Actions | ✅ | ✅ | Multi-select download & mark read/unread |
| **Reader** | Single, Double Spread, Webtoon, Horizontal Strip | ✅ | ✅ | Per-manga mode, RTL/LTR, and width memory |
| | Fit Screen, Fit Width, Fit Height, Original Size | ✅ | ✅ | Plus custom zoom (`Ctrl + +/-/0`) |
| | Image Rotation (0°/90°/180°/270°) & Color Filters | ✅ | ✅ | Brightness, contrast, grayscale, invert, blue-light filter |
| | Page Bookmarks | ✅ | ✅ | Toggle bookmark in Reader HUD; jump from Bookmarks screen |
| | Desktop Keyboard & Mouse Shortcuts | Partial | ✅ | Arrows, PageUp/Down, Home/End, Space, F/F11, Esc, H, N/P |
| **Downloads & Offline** | Concurrent Queue, Pause/Resume, Cancel, Retry | ✅ | ✅ | Configurable 1–6 simultaneous downloads, speed & size |
| | Custom Download Location & Queue Persistence | ✅ | ✅ | Survives app restarts + Download History |
| | CBZ/ZIP Import, CBZ Export & Integrity Verify | ✅ | ✅ | Import `.cbz`/`.zip`, export `.cbz`, clean broken folders |
| **Library & Backups** | Favorites, Custom Categories, History | ✅ | ✅ | Create, rename, reorder, delete categories |
| | Android `.bk.zip` Backup Import & JSON Export | ✅ | ✅ | Imports Android Kotatsu `.bk.zip` backups |
| **Trackers & Sync** | AniList, MangaBaka, Kotatsu Sync | ✅ | ✅ | OAuth/token login, auto-bind, manual & auto progress sync |
| **Updates & Windows** | Background Update Checks & Tray Notifications | ✅ | ✅ | Windows System Tray, native notifications, auto-start minimized |
| **Settings** | Performance Profiles, Network/DoH/Proxy, Reset | ✅ | ✅ | Battery/Balanced/Performance, DoH, HTTP/SOCKS proxy, Reset to defaults |
