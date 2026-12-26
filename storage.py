#!/usr/bin/env python3
"""
storage.py

Data storage manager handling local JSON files for library, playlists,
favorites, and settings.
"""

from __future__ import annotations

import json
import os
from pathlib import Path
from typing import Dict, List, Any

# --------------------------------------------------------------------------- #
# Constants
# --------------------------------------------------------------------------- #

DATA_DIR: Path = Path(os.getenv("APPDATA", Path.home())) / ".my_music_app"

LIBRARY_FILE: Path = DATA_DIR / "library.json"
PLAYLISTS_FILE: Path = DATA_DIR / "playlists.json"
FAVORITES_FILE: Path = DATA_DIR / "favorites.json"

# --------------------------------------------------------------------------- #
# Helper functions (not exported)
# --------------------------------------------------------------------------- #

def _ensure_data_dir() -> None:
    """Ensure that the data directory exists."""
    try:
        DATA_DIR.mkdir(parents=True, exist_ok=True)
    except Exception:
        pass

def _load_json(file_path: Path, default: Any = None) -> Any:
    """
    Load JSON data from the given file path. Returns default if the file
    does not exist or contains invalid JSON.
    """
    if default is None:
        default = []
    _ensure_data_dir()
    if not file_path.exists():
        return default
    try:
        with file_path.open("r", encoding="utf-8") as f:
            data = json.load(f)
            return data if data is not None else default
    except Exception:
        return default

def _save_json(file_path: Path, data: Any) -> None:
    """
    Save JSON data to the given file path.
    """
    _ensure_data_dir()
    try:
        with file_path.open("w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=4)
    except Exception:
        pass

def _extract_track_id(track: Dict) -> str | None:
    """Helper to retrieve track identifier across varying schemas."""
    if not isinstance(track, dict):
        return None
    return str(track.get("id") or track.get("track_id") or track.get("trackId") or "")

# --------------------------------------------------------------------------- #
# Public API
# --------------------------------------------------------------------------- #

def get_library() -> List[Dict]:
    """
    Return the list of tracks in the library.
    """
    data = _load_json(LIBRARY_FILE, default=[])
    return data if isinstance(data, list) else []

def add_to_library(track: Dict) -> None:
    """
    Add a track to the library.
    """
    library = get_library()
    track_id = _extract_track_id(track)

    # Replace existing if ID matches, else append
    if track_id:
        library = [t for t in library if _extract_track_id(t) != track_id]
    library.append(track)
    _save_json(LIBRARY_FILE, library)

def delete_from_library(track_id: str) -> None:
    """
    Delete a track from the library by its ID.
    """
    library = get_library()
    new_library = [t for t in library if _extract_track_id(t) != str(track_id)]
    _save_json(LIBRARY_FILE, new_library)

def toggle_favorite(track_id: str) -> bool:
    """
    Toggle the favorite status of a track. Return the new status.
    """
    favorites = _load_json(FAVORITES_FILE, default=[])
    if not isinstance(favorites, list):
        favorites = []

    target_id = str(track_id)
    if target_id in favorites:
        favorites.remove(target_id)
        new_status = False
    else:
        favorites.append(target_id)
        new_status = True

    _save_json(FAVORITES_FILE, favorites)
    return new_status

def get_favorites() -> List[Dict]:
    """
    Return the list of favorite tracks.
    """
    favorites = _load_json(FAVORITES_FILE, default=[])
    if not isinstance(favorites, list):
        return []

    # If favorites contains full track dicts, return them directly
    if favorites and isinstance(favorites[0], dict):
        return favorites

    # Otherwise match favorite IDs against current library
    fav_ids = set(str(fid) for fid in favorites)
    library = get_library()
    return [t for t in library if _extract_track_id(t) in fav_ids]

def get_playlists() -> Dict[str, List[Dict]]:
    """
    Return a mapping from playlist names to lists of tracks.
    """
    playlists = _load_json(PLAYLISTS_FILE, default={})
    if not isinstance(playlists, dict):
        return {}
    return playlists

def create_playlist(name: str) -> bool:
    """
    Create a new playlist with the given name. Return True if
    successful, False if a playlist with that name already exists.
    """
    playlists = get_playlists()
    if name in playlists:
        return False
    playlists[name] = []
    _save_json(PLAYLISTS_FILE, playlists)
    return True

def delete_playlist(name: str) -> bool:
    """
    Delete the playlist with the given name. Return True if
    successful, False if the playlist does not exist.
    """
    playlists = get_playlists()
    if name not in playlists:
        return False
    del playlists[name]
    _save_json(PLAYLISTS_FILE, playlists)
    return True

def add_track_to_playlist(playlist_name: str, track: Dict) -> bool:
    """
    Add a track to the specified playlist. Return True if
    successful, False if the playlist does not exist or the track
    is already present.
    """
    playlists = get_playlists()
    if playlist_name not in playlists:
        return False

    playlist_tracks = playlists[playlist_name]
    if not isinstance(playlist_tracks, list):
        playlist_tracks = []

    target_id = _extract_track_id(track)
    if target_id:
        for t in playlist_tracks:
            if _extract_track_id(t) == target_id:
                return False
    elif track in playlist_tracks:
        return False

    playlist_tracks.append(track)
    playlists[playlist_name] = playlist_tracks
    _save_json(PLAYLISTS_FILE, playlists)
    return True
