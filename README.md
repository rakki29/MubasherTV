# Mubasher TV (مباشر تي في)

Arabic Live News application for **Android Mobile & Android TV** built with Kotlin, Jetpack Compose, and Media3 ExoPlayer.

## Features
- **Native HLS Playback (Media3 ExoPlayer):** Plays `.m3u8` live streams directly in fullscreen with low-latency buffering and automatic exponential-backoff reconnect.
- **Android TV & Mobile Ready:** Supports `LEANBACK_LAUNCHER`, TV Banner (`tv_banner.xml`), `DPAD_UP` / `DPAD_DOWN` / `CHANNEL_UP` / `CHANNEL_DOWN` instant channel zapping, and `DPAD_CENTER` / tap overlay toggle.
- **Cloud Playlist Updater:** `scripts/update_streams.py` resolves live YouTube HLS stream URLs via `yt-dlp` every 2 hours via GitHub Actions (`.github/workflows/update_links.yml`).
- **Offline Cache & Optional EPG:** Caches `playlist.json` in `SharedPreferences` for instant startup and supports optional XMLTV EPG parsing.

## Setup Before Pushing to GitHub
1. Update `RAW_GITHUB_PLAYLIST_URL` in `app/src/main/java/com/example/config/AppConstants.kt` with your GitHub `username/repo` path.
2. Push to `main`. GitHub Actions will automatically run:
   - **Update Live News Stream Links** (or trigger manually under *Actions*) to populate `playlist.json` and `playlist.m3u`.
   - **Build Mubasher TV Debug APK** to compile and publish `MubasherTV-debug.apk` as a downloadable artifact.
