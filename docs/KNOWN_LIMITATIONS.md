# Known Limitations & Platform Differences

1. **Android Home Screen Widgets (`widget` package)**
   - **Status**: Not applicable on Windows.
   - **Reason**: Android `AppWidgetProvider` is OS-specific. Replaced on Windows with the **Home Dashboard** and **System Tray** background update notifications.

2. **WebView-Based Cloudflare Challenge Solver (`browser` package)**
   - **Status**: Adapted.
   - **Reason**: Android uses `android.webkit.WebView` to interactively solve Cloudflare Turnstile/JS challenges. On Windows Desktop, users can configure a `cf_clearance` cookie, DNS-over-HTTPS (Cloudflare/Google/AdGuard/0ms), HTTP/SOCKS proxy, or `wsrv.nl` image proxy in **Settings → Network & Proxy**.

3. **Additional Trackers (MyAnimeList, Shikimori, Kitsu)**
   - **Status**: Partial.
   - **Reason**: **AniList**, **MangaBaka**, and **Kotatsu Sync** are fully implemented and tested. Additional OAuth tracker providers from Android can be added to `TrackerSyncService` using the same pattern.

4. **Windows `.msi` Installer Packaging**
   - **Status**: Requires WiX Toolset 3.x on the build host.
   - **Reason**: Compose Multiplatform's `:desktopApp:packageMsi` task delegates to `jpackage`, which requires WiX Toolset 3.x (`candle.exe` / `light.exe`) on Windows. The **Standalone Portable Windows Distribution** (`:desktopApp:createDistributable` + `.zip`) builds without WiX and bundles the full JVM runtime.

5. **Database Backend**
   - **Status**: JSON (`userdata.json`) + disk image cache.
   - **Reason**: Preserves full compatibility with `Kotatsu-Desktop` data files in `%USERPROFILE%\.kotatsu-desktop` and Android `.bk.zip` import/export without requiring native SQLite JNI binaries.
