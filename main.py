#!/usr/bin/env python3
"""
main.py

Bridge module connecting Android UI actions to Python backend modules.
"""

import json
from typing import Any, Dict, List, Optional
import downloader
import storage
import player

__all__ = [
    "action_search",
    "action_download_selected",
    "action_play_pause",
    "action_next",
    "action_prev",
    "action_forward_10",
    "action_rewind_10",
    "action_forward",
    "action_rewind",
    "action_shuffle",
    "action_mp3_toggle",
    "action_mp4_toggle",
    "action_quality_toggle",
    "action_toggle_favorite",
    "action_refresh_library",
]

# Global download settings state
_SETTINGS = {
    "is_mp3": True,
    "is_mp4": False,
    "high_quality": True
}

_PLAYER_INSTANCE: Any = None


def _get_player() -> Any:
    """Get player controller singleton instance dynamically."""
    global _PLAYER_INSTANCE
    if _PLAYER_INSTANCE is not None:
        return _PLAYER_INSTANCE
    ctrl_cls = getattr(player, "PlayerController", None)
    if ctrl_cls is not None:
        try:
            _PLAYER_INSTANCE = ctrl_cls()
            return _PLAYER_INSTANCE
        except Exception:
            _PLAYER_INSTANCE = ctrl_cls
            return _PLAYER_INSTANCE
    return player


def _get_state_lists() -> Dict[str, List[Any]]:
    """Fetch current library, favorites, and playlists lists from storage."""
    try:
        lib = storage.get_library()
    except Exception:
        lib = []
    try:
        favs = storage.get_favorites()
    except Exception:
        favs = []
    try:
        pls = storage.get_playlists()
        if isinstance(pls, dict):
            pls_list = [{"name": k, "tracks": v} for k, v in pls.items()]
        elif isinstance(pls, list):
            pls_list = pls
        else:
            pls_list = []
    except Exception:
        pls_list = []

    return {
        "library": lib if isinstance(lib, list) else [],
        "favorites": favs if isinstance(favs, list) else [],
        "playlists": pls_list
    }


def _to_json(toast: str, set_text: Optional[Dict[str, str]] = None, set_list: Optional[Dict[str, List[Any]]] = None) -> str:
    """Helper to return standardized JSON response matching requirement R3."""
    base_lists = _get_state_lists()
    if set_list:
        base_lists.update(set_list)
    return json.dumps({
        "set_text": set_text if set_text is not None else {},
        "set_list": base_lists,
        "toast": toast
    })


def action_search(payload: str) -> str:
    """Search YouTube for query (triggered by magnifier button or IME search) and return results."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload", set_text={"search_status": "Search error"})

    query = data.get("search_input") or data.get("search_input") or data.get("search_input") or ""
    trigger = data.get("trigger") or data.get("action") or "magnifier_button"
    if not isinstance(query, str) or not query.strip():
        return _to_json("No search query provided", set_text={"search_status": "Query empty", "loading": "false"})

    try:
        results = downloader.search_youtube(query.strip())
    except Exception as e:
        return _to_json(f"Search failed: {e}", set_text={"search_status": "Search error", "loading": "false"})

    items = []
    if isinstance(results, list):
        for idx, entry in enumerate(results):
            if isinstance(entry, dict):
                item = {
                    "id": str(entry.get("id") or entry.get("video_id") or f"item_{idx}"),
                    "title": str(entry.get("title") or entry.get("name") or "Untitled"),
                    "url": str(entry.get("url") or entry.get("webpage_url") or ""),
                }
                items.append(item)

    status_msg = f"Found {len(items)} results" if items else "No results found"
    return _to_json(
        f"Search complete: {status_msg}",
        set_text={"search_status": status_msg, "loading": "false", "trigger": str(trigger)},
        set_list={"results": items}
    )


def action_download_selected(payload: str) -> str:
    """Handle downloading single track or playlist."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    url = (
        data.get("url")
        or data.get("track_url")
        or data.get("selected_url")
        or (data.get("selected_item", {}).get("url") if isinstance(data.get("selected_item"), dict) else "")
        or ""
    )
    if not isinstance(url, str) or not url.strip():
        return _to_json("No URL provided")

    url_clean = url.strip()
    is_audio_only = bool(data.get("mp3_checkbox", _SETTINGS["is_mp3"]))
    high_quality = bool(data.get("quality_checkbox", _SETTINGS["high_quality"]))
    is_playlist = bool(data.get("is_playlist")) or ("playlist" in url_clean.lower()) or ("list=" in url_clean.lower())

    try:
        if is_playlist:
            try:
                results = downloader.download_playlist(url_clean, is_audio_only, high_quality)
            except TypeError:
                try:
                    results = downloader.download_playlist(url_clean, is_audio_only)
                except TypeError:
                    results = downloader.download_playlist(url_clean)
        else:
            try:
                results = downloader.download_item(url_clean, is_audio_only, high_quality)
            except TypeError:
                try:
                    results = downloader.download_item(url_clean, is_audio_only)
                except TypeError:
                    results = downloader.download_item(url_clean)
    except Exception as e:
        return _to_json(f"Download failed: {e}")

    if isinstance(results, dict) and results.get("error"):
        return _to_json(f"Download error: {results['error']}")

    items_to_save = []
    if isinstance(results, list):
        items_to_save = results
    elif isinstance(results, dict):
        items_to_save = [results]

    saved_count = 0
    for item in items_to_save:
        if isinstance(item, dict):
            try:
                storage.add_to_library(item)
                saved_count += 1
            except Exception:
                pass

    if saved_count > 0:
        msg = f"Downloaded {saved_count} item(s)"
        return _to_json(msg, set_text={"download_status": msg})

    return _to_json("No items downloaded or saved")


def action_play_pause(payload: str) -> str:
    """Toggle play/pause of current track, set playlist or playback modes if specified."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    controller = _get_player()

    playlist = data.get("playlist") or data.get("tracks")
    track_id = data.get("selected_id")
    if playlist and isinstance(playlist, list):
        controller.set_queue(playlist)
    elif track_id:
        controller.set_queue([track_id])

    if data.get("toggle_shuffle") or data.get("shuffle"):
        controller.toggle_shuffle()

    if "repeat_mode" in data:
        controller.set_repeat_mode(str(data["repeat_mode"]))

    try:
        controller.toggle_play()
        status = controller.get_status()
    except Exception as e:
        return _to_json(f"Play/Pause failed: {e}")

    state_str = status.get("state", "toggled") if isinstance(status, dict) else "toggled"
    return _to_json(
        f"Playback state: {state_str}",
        set_text={"player_status": state_str}
    )


def action_next(payload: str) -> str:
    """Skip to next track."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    controller = _get_player()
    try:
        controller.next_track()
        status = controller.get_status()
    except Exception as e:
        return _to_json(f"Next track failed: {e}")

    return _to_json(
        "Skipped to next track",
        set_text={"player_status": str(status.get("state", "playing")) if isinstance(status, dict) else "next"}
    )


def action_prev(payload: str) -> str:
    """Go to previous track."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    controller = _get_player()
    try:
        controller.prev_track()
        status = controller.get_status()
    except Exception as e:
        return _to_json(f"Previous track failed: {e}")

    return _to_json(
        "Returned to previous track",
        set_text={"player_status": str(status.get("state", "playing")) if isinstance(status, dict) else "prev"}
    )


def action_forward_10(payload: str) -> str:
    """Seek forward 10 seconds."""
    return action_forward(payload)


def action_rewind_10(payload: str) -> str:
    """Seek backward 10 seconds."""
    return action_rewind(payload)


def action_forward(payload: str) -> str:
    """Seek forward 10 seconds."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    seconds = data.get("seconds", 10)
    try:
        seconds = int(seconds)
    except Exception:
        seconds = 10

    controller = _get_player()
    try:
        controller.seek_relative(seconds)
        status = controller.get_status()
    except Exception as e:
        return _to_json(f"Forward failed: {e}")

    pos = status.get("position", 0) if isinstance(status, dict) else "forwarded"
    return _to_json(
        f"Forwarded {seconds} seconds",
        set_text={"player_status": f"Position: {pos}s"}
    )


def action_rewind(payload: str) -> str:
    """Seek backward 10 seconds."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    seconds = data.get("seconds", 10)
    try:
        seconds = int(seconds)
    except Exception:
        seconds = 10

    controller = _get_player()
    try:
        controller.seek_relative(-seconds)
        status = controller.get_status()
    except Exception as e:
        return _to_json(f"Rewind failed: {e}")

    pos = status.get("position", 0) if isinstance(status, dict) else "rewinded"
    return _to_json(
        f"Rewound {seconds} seconds",
        set_text={"player_status": f"Position: {pos}s"}
    )


def action_shuffle(payload: str) -> str:
    """Toggle shuffle mode."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    controller = _get_player()
    try:
        is_shuffle = controller.toggle_shuffle()
        status = controller.get_status()
    except Exception as e:
        return _to_json(f"Shuffle toggle failed: {e}")

    shuffle_str = "ON" if is_shuffle else "OFF"
    return _to_json(
        f"Shuffle {shuffle_str}",
        set_text={"shuffle_status": shuffle_str}
    )


def action_mp3_toggle(payload: str) -> str:
    """Toggle MP3 download format setting."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    _SETTINGS["is_mp3"] = not _SETTINGS["is_mp3"]
    if _SETTINGS["is_mp3"]:
        _SETTINGS["is_mp4"] = False

    status = "MP3 Enabled" if _SETTINGS["is_mp3"] else "MP3 Disabled"
    return _to_json(
        status,
        set_text={"format_status": "MP3" if _SETTINGS["is_mp3"] else "Default"}
    )


def action_mp4_toggle(payload: str) -> str:
    """Toggle MP4 download format setting."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    _SETTINGS["is_mp4"] = not _SETTINGS["is_mp4"]
    if _SETTINGS["is_mp4"]:
        _SETTINGS["is_mp3"] = False

    status = "MP4 Video Enabled" if _SETTINGS["is_mp4"] else "MP4 Disabled"
    return _to_json(
        status,
        set_text={"format_status": "MP4" if _SETTINGS["is_mp4"] else "Default"}
    )


def action_quality_toggle(payload: str) -> str:
    """Toggle audio/video quality setting."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    _SETTINGS["high_quality"] = not _SETTINGS["high_quality"]
    status = "High Quality Enabled" if _SETTINGS["high_quality"] else "Standard Quality Enabled"
    return _to_json(
        status,
        set_text={"quality_status": "High" if _SETTINGS["high_quality"] else "Standard"}
    )


def action_toggle_favorite(payload: str) -> str:
    """Toggle favorite status of a track."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    track_id = data.get("selected_id") or data.get("selected_id") or data.get("selected_id")
    if not track_id and isinstance(data.get("selected_item"), dict):
        track_id = data["selected_item"].get("id") or data["selected_item"].get("track_id")
    if not track_id:
        return _to_json("No track ID provided")

    try:
        fav_list = storage.toggle_favorite(str(track_id))
        fav_status = "Toggled"
    except Exception as e:
        return _to_json(f"Toggle favorite failed: {e}")

    return _to_json(
        "Toggled favorite status",
        set_text={"favorite_status": fav_status}
    )


def action_refresh_library(payload: str) -> str:
    """Refresh library list."""
    try:
        data = json.loads(payload) if payload else {}
    except Exception:
        return _to_json("Invalid JSON payload")

    lists = _get_state_lists()
    lib_count = len(lists.get("library", []))

    return _to_json(
        "Library refreshed",
        set_text={"library_count": f"{lib_count} items"}
    )


if __name__ == "__main__":
    import sys
    payload_input = sys.argv[1] if len(sys.argv) > 1 else "{}"
    print(action_refresh_library(payload_input))
