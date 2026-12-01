# Mubasher TV (مباشر تي في)

Arabic Live News application for **Android Mobile & Android TV** built with Kotlin, Jetpack Compose, and Media3 ExoPlayer.

## Features
- **Direct HLS Streaming (Media3 ExoPlayer):** Plays direct `.m3u8` live broadcast streams natively with low-latency buffering, backup stream failover, and automatic reconnect.
- **Professional IPTV OSD:**
  - **Bottom Info Bar OSD:** Displays channel logo, number, name, current program title, live progress bar with start/end times, and quick action buttons (Play/Pause, Audio, Subtitles, Stream Info, Favorite).
  - **Left Sidebar Channel List (Zapping OSD):** Triggered via `OK` / `DPAD_CENTER` or `DPAD_LEFT`, featuring channel logos, Arabic names, live program subtitles, All/Favorites filtering, and glowing active focus highlights.
- **Android TV & Mobile Ready:** Supports `LEANBACK_LAUNCHER`, TV Banner (`tv_banner.xml`), `DPAD_UP`/`DPAD_DOWN` instant channel zapping, and `DPAD_LEFT`/`DPAD_RIGHT`/`OK` OSD navigation.
