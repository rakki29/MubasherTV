#!/usr/bin/env python3
"""
Mubasher TV Stream Updater
--------------------------
Reads `channels_source.json`, resolves live YouTube HLS (.m3u8) stream URLs via
`yt-dlp` with realistic browser User-Agent headers, and writes both
`playlist.json` and `playlist.m3u` to the repository root.

Offline or unavailable streams are handled gracefully without crashing so
remaining channels always stay up to date.
"""

from __future__ import annotations

import json
import logging
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

ROOT_DIR = Path(__file__).resolve().parent.parent
SOURCE_FILE = ROOT_DIR / "channels_source.json"
PLAYLIST_JSON_FILE = ROOT_DIR / "playlist.json"
PLAYLIST_M3U_FILE = ROOT_DIR / "playlist.m3u"

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/131.0.0.0 Safari/537.36"
)

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
logger = logging.getLogger("mubasher_updater")


def load_previous_streams() -> dict[str, str]:
    """Load previously resolved stream URLs as a fallback if a transient check fails."""
    if not PLAYLIST_JSON_FILE.exists():
        return {}
    try:
        data = json.loads(PLAYLIST_JSON_FILE.read_text(encoding="utf-8"))
        return {
            ch["id"]: ch.get("stream_url", "")
            for ch in data.get("channels", [])
            if isinstance(ch, dict) and ch.get("id") and ch.get("stream_url")
        }
    except Exception as exc:
        logger.warning("Could not read previous playlist.json: %s", exc)
        return {}


def resolve_youtube_live_url(channel_id: str, name_en: str) -> str | None:
    """Invoke yt-dlp to resolve the live HLS stream URL for a YouTube channel."""
    live_page_url = f"https://www.youtube.com/channel/{channel_id}/live"
    cmd = [
        "yt-dlp",
        "--no-warnings",
        "--no-playlist",
        "--ignore-errors",
        "--socket-timeout",
        "20",
        "--user-agent",
        USER_AGENT,
        "--add-header",
        "Accept-Language:ar,en-US;q=0.9,en;q=0.8",
        "--add-header",
        "Referer:https://www.youtube.com/",
        "--get-url",
        "-f",
        "best",
        live_page_url,
    ]

    try:
        result = subprocess.run(
            cmd,
            capture_output=True,
            text=True,
            timeout=45,
            check=False,
        )
    except subprocess.TimeoutExpired:
        logger.warning("[%s] yt-dlp timed out after 45s", name_en)
        return None
    except FileNotFoundError:
        logger.error("yt-dlp is not installed or not on PATH.")
        return None
    except Exception as exc:
        logger.warning("[%s] Unexpected subprocess error: %s", name_en, exc)
        return None

    if result.returncode != 0:
        stderr_line = (result.stderr or "").strip().splitlines()[-1:] or ["unknown error"]
        logger.warning("[%s] Offline or unavailable: %s", name_en, stderr_line[0])
        return None

    urls = [line.strip() for line in result.stdout.splitlines() if line.strip().startswith("http")]
    if not urls:
        logger.warning("[%s] yt-dlp returned no stream URL", name_en)
        return None

    # Prefer manifest/HLS URL if multiple URLs are returned
    for candidate in urls:
        if ".m3u8" in candidate or "manifest.googlevideo.com" in candidate:
            return candidate
    return urls[0]


def build_m3u(channels: list[dict[str, Any]]) -> str:
    """Generate an IPTV-compatible EXT-M3U playlist string."""
    lines = ["#EXTM3U"]
    for ch in channels:
        stream_url = ch.get("stream_url", "").strip()
        if not stream_url:
            continue
        epg_id = ch.get("epg_id", ch["id"])
        name_ar = ch.get("name_ar", "")
        name_en = ch.get("name_en", "")
        logo = ch.get("logo_url", "")
        category = ch.get("category", "News")
        display_name = f"{name_ar} ({name_en})" if name_ar and name_en else (name_ar or name_en)
        extinf = (
            f'#EXTINF:-1 tvg-id="{epg_id}" tvg-name="{display_name}" '
            f'tvg-logo="{logo}" group-title="{category}",{display_name}'
        )
        lines.append(extinf)
        lines.append(stream_url)
    return "\n".join(lines) + "\n"


def main() -> int:
    if not SOURCE_FILE.exists():
        logger.error("Missing channels_source.json at %s", SOURCE_FILE)
        return 1

    source_data = json.loads(SOURCE_FILE.read_text(encoding="utf-8"))
    source_channels = source_data.get("channels", [])
    epg_url = source_data.get("epg_url", "")
    previous_streams = load_previous_streams()

    updated_channels: list[dict[str, Any]] = []
    online_count = 0

    for entry in source_channels:
        channel_id = entry["id"]
        name_en = entry.get("name_en", channel_id)
        logger.info("Resolving live stream for %s (%s)...", name_en, channel_id)

        resolved_url = resolve_youtube_live_url(channel_id, name_en)
        if resolved_url:
            status = "online"
            stream_url = resolved_url
            online_count += 1
            logger.info("[%s] Resolved active stream.", name_en)
        else:
            # Keep previous URL empty or mark offline gracefully
            status = "offline"
            stream_url = previous_streams.get(channel_id, "")
            logger.info("[%s] Marked offline (previous fallback present: %s).", name_en, bool(stream_url))

        updated_channels.append(
            {
                "number": entry.get("number", len(updated_channels) + 1),
                "id": channel_id,
                "name_ar": entry.get("name_ar", ""),
                "name_en": name_en,
                "logo_url": entry.get("logo_url", ""),
                "stream_url": stream_url,
                "youtube_live_url": f"https://www.youtube.com/channel/{channel_id}/live",
                "epg_id": entry.get("epg_id", channel_id),
                "category": entry.get("category", "News"),
                "country": entry.get("country", ""),
                "status": status,
            }
        )

    now_iso = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    playlist_payload = {
        "app": "Mubasher TV",
        "updated_at": now_iso,
        "epg_url": epg_url,
        "online_count": online_count,
        "total_count": len(updated_channels),
        "channels": updated_channels,
    }

    PLAYLIST_JSON_FILE.write_text(
        json.dumps(playlist_payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    PLAYLIST_M3U_FILE.write_text(build_m3u(updated_channels), encoding="utf-8")

    logger.info(
        "Completed update: %d/%d channels online. Wrote %s and %s.",
        online_count,
        len(updated_channels),
        PLAYLIST_JSON_FILE.name,
        PLAYLIST_M3U_FILE.name,
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
