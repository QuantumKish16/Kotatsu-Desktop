# Android Reading Synchronization Compatibility

Kotatsu-Redo (Fork) supports **two** synchronization modes with Kotatsu / Kotatsu-Redo on Android:

## 1. Kotatsu Sync Server (Cloud / Self-Hosted `kotatsu-syncserver`)
- Compatible with the official Kotatsu-Redo sync server (`https://kotatsuredo.app`) or any self-hosted `kotatsu-syncserver` instance.
- Uses `POST /auth`, `GET/POST /resource/favourites`, and `GET/POST /resource/history`.
- Merges favorites, categories, and reading history using `updated_at` and `deleted_at` timestamps so newer reading progress is never overwritten by older data.
- Configure in **Settings → Tracking & Sync → Kotatsu Sync**.

## 2. Local Wi-Fi (LAN) Synchronization Bridge
- Built-in local HTTP server (`LocalLanSyncServer`) on port `8765` with a 128-bit random pairing token (`kotatsu-sync://pair?url=http://<lan-ip>:8765&token=<token>`).
- Exposes authenticated endpoints (`Authorization: Bearer <token>`):
  - `GET /status`
  - `GET/POST /resource/favourites`
  - `GET/POST /resource/history`
  - `GET/POST /resource/bookmarks`
- **Android Companion Note**: The upstream Kotatsu-Redo Android app currently authenticates against `kotatsu-syncserver` using email/password JWT (`/auth`). To connect directly to the Desktop LAN bridge without a cloud server, either point a self-hosted `kotatsu-syncserver` / companion client at the LAN endpoint using the pairing token, or use the shared `kotatsuredo.app` sync server for zero-config two-way sync.
