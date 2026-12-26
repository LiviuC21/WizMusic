#!/usr/bin/env python3
"""
downloader.py

Skeleton implementation for YouTube search and download functionality.
The real logic will be added later; for now all functions raise
NotImplementedError to keep the module syntactically valid.
"""

from __future__ import annotations

from typing import Any, Callable, Dict, List, Optional
import os

# Import the storage module for future use
import storage  # noqa: F401  (imported for side‑effects / future use)

__all__ = ["search_youtube", "download_item", "download_playlist"]


def search_youtube(query: str, max_results: int = 20) -> List[Dict[str, Any]]:
    """
    Perform a YouTube search and return up to ``max_results`` video entries.

    Parameters
    ----------
    query : str
        The search query string.
    max_results : int, default 20
        Maximum number of results to return.

    Returns
    -------
    List[Dict[str, Any]]
        A list of dictionaries containing video metadata.

    Raises
    ------
    NotImplementedError
        Placeholder until the real implementation is added.
    """
    # Import yt_dlp locally to avoid import errors if the library is missing
    try:
        from yt_dlp import YoutubeDL
    except Exception as e:
        return [{'error': f'yt_dlp not available: {e}'}]

    # Options for a lightweight search that returns minimal metadata
    options = {
        'quiet': True,
        'no_warnings': True,
        'extract_flat': True,
        'skip_download': True,
        'noplaylist': True,
        'default_search': f'ytsearch{max_results}',
        'socket_timeout': 10,  # reasonable timeout for network operations
    }

    try:
        with YoutubeDL(options) as ydl:
            info = ydl.extract_info(query, download=False)
            if not isinstance(info, dict):
                return [{'error': 'Unexpected result format'}]
            entries = info.get('entries')
            if entries is None:
                return []
            try:
                entries_list = list(entries)
            except Exception:
                entries_list = []
            # Ensure only dict entries are returned
            entries_list = [e for e in entries_list if isinstance(e, dict)]
            return entries_list
    except Exception as e:
        return [{'error': str(e)}]


def download_item(
    url_or_id: str,
    is_audio_only: bool,
    high_quality: bool,
    on_progress: Optional[Callable[[float, int, str], None]] = None,
) -> Dict[str, Any]:
    """
    Download a single YouTube item (audio or video) and return its info.

    Parameters
    ----------
    url_or_id : str
        The YouTube URL or video ID.
    is_audio_only : bool
        If True, download only audio; otherwise download video.
    high_quality : bool
        If True, attempt to download the highest quality available.
    on_progress : Callable[[float, int, str], None], optional
        Callback invoked with progress percentage, ETA in seconds, and a status line.

    Returns
    -------
    Dict[str, Any]
        Dictionary containing download metadata or error information.

    Raises
    ------
    NotImplementedError
        Placeholder until the real implementation is added.
    """
    # Import yt_dlp locally to avoid import errors if the library is missing
    try:
        from yt_dlp import YoutubeDL
    except Exception as e:
        return {"error": f"yt_dlp not available: {e}"}

    # Determine format string based on quality and media type
    if is_audio_only:
        fmt = "bestaudio" if high_quality else "worstaudio"
    else:
        fmt = "best" if high_quality else "worst"

    # Options for downloading a single item
    options: Dict[str, Any] = {
        "quiet": True,
        "no_warnings": True,
        "format": fmt,
        "noplaylist": True,
        "socket_timeout": 10,
        "progress_hooks": [],
    }

    # Progress hook to report percentage, ETA, and status line
    def _progress_hook(d: Dict[str, Any]) -> None:
        if d.get("status") == "downloading":
            total_bytes = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
            downloaded_bytes = d.get("downloaded_bytes") or 0
            percent = (downloaded_bytes / total_bytes * 100) if total_bytes else 0
            eta = d.get("eta") or 0
            status = d.get("status") or ""
            if on_progress:
                try:
                    on_progress(percent, eta, status)
                except Exception:
                    # Ignore errors in user callback to avoid crashing
                    pass

    options["progress_hooks"].append(_progress_hook)

    # Attempt to download
    try:
        with YoutubeDL(options) as ydl:
            # yt_dlp expects a URL; if only an ID is provided, prepend the YouTube URL
            if not url_or_id.startswith(("http://", "https://")):
                url = f"https://www.youtube.com/watch?v={url_or_id}"
            else:
                url = url_or_id

            info = ydl.extract_info(url, download=True)

        # After download, verify file existence
        # yt_dlp returns the path in info["filepath"] if available
        filepath = info.get("filepath") or info.get("requested_downloads", [{}])[0].get("filepath")
        if not filepath:
            # Fallback: construct path from output template
            outtmpl = options.get("outtmpl") or "%(title)s.%(ext)s"
            # yt_dlp expands outtmpl; we can use info["title"] and ext
            title = info.get("title", "download")
            ext = info.get("ext", "mp4")
            filepath = f"{title}.{ext}"

        if not os.path.exists(filepath):
            return {"error": f"Download failed, file not found: {filepath}"}

        # Build result dictionary
        result: Dict[str, Any] = {
            "id": info.get("id"),
            "title": info.get("title"),
            "filepath": filepath,
            "error": None,
        }
        return result
    except Exception as e:
        # Catch all exceptions (network, extractor, etc.) and return error info
        return {"error": str(e)}


def download_playlist(
    playlist_url: str,
    is_audio_only: bool,
    on_item_finish: Optional[Callable[[Dict[str, Any]], None]] = None,
) -> List[Dict[str, Any]]:
    """
    Download all items in a YouTube playlist.

    Parameters
    ----------
    playlist_url : str
        The URL of the YouTube playlist.
    is_audio_only : bool
        If True, download only audio for each item; otherwise download video.
    on_item_finish : Callable[[Dict[str, Any]], None], optional
        Callback invoked after each item finishes downloading.

    Returns
    -------
    List[Dict[str, Any]]
        List of dictionaries containing metadata for each downloaded item.

    Raises
    ------
    NotImplementedError
        Placeholder until the real implementation is added.
    """
    # Import yt_dlp locally to avoid import errors if the library is missing
    try:
        from yt_dlp import YoutubeDL
    except Exception as e:
        return [{"error": f"yt_dlp not available: {e}"}]

    # Ensure the playlist URL is a full URL
    if not playlist_url.startswith(("http://", "https://")):
        # Assume a playlist ID was provided
        playlist_url = f"https://www.youtube.com/playlist?list={playlist_url}"

    # Options for downloading a playlist
    options: Dict[str, Any] = {
        "quiet": True,
        "no_warnings": True,
        "format": "bestaudio" if is_audio_only else "best",
        "noplaylist": False,
        "socket_timeout": 10,
        "progress_hooks": [],
    }

    # Progress hook placeholder (not used for playlist but kept for consistency)
    def _progress_hook(d: Dict[str, Any]) -> None:
        if d.get("status") == "downloading":
            total_bytes = d.get("total_bytes") or d.get("total_bytes_estimate") or 0
            downloaded_bytes = d.get("downloaded_bytes") or 0
            percent = (downloaded_bytes / total_bytes * 100) if total_bytes else 0
            eta = d.get("eta") or 0
            status = d.get("status") or ""
            # Optionally log progress
            # print(f"Downloading: {percent:.2f}% ETA {eta}s")
        elif d.get("status") == "finished":
            # print("Download finished")
            pass

    options["progress_hooks"].append(_progress_hook)

    # Attempt to download the playlist
    try:
        with YoutubeDL(options) as ydl:
            info = ydl.extract_info(playlist_url, download=True)
    except Exception as e:
        # Return a single error dict if the whole operation fails
        return [{"error": str(e)}]

    # Prepare the result list
    results: List[Dict[str, Any]] = []

    # The extracted info may contain a list of entries or a single entry
    entries = info.get("entries") if isinstance(info, dict) else None
    if not entries:
        # Treat the whole info as a single entry
        entries = [info]

    # Import os for file existence checks
    import os

    for entry in entries:
        if not isinstance(entry, dict):
            continue

        # Determine the file path
        filepath = entry.get("filepath") or entry.get("requested_downloads", [{}])[0].get("filepath")
        if not filepath:
            # Fallback: construct from title and extension
            title = entry.get("title", "download")
            ext = entry.get("ext", "mp4")
            # Sanitize title for filesystem (basic)
            safe_title = "".join(c for c in title if c.isalnum() or c in " _-").rstrip()
            filepath = f"{safe_title}.{ext}"

        # Verify the file exists
        file_exists = os.path.exists(filepath)

        result: Dict[str, Any] = {
            "id": entry.get("id"),
            "title": entry.get("title"),
            "filepath": filepath if file_exists else None,
            "error": None if file_exists else f"file not found: {filepath}",
        }

        results.append(result)

        # Invoke the callback if provided
        if on_item_finish:
            try:
                on_item_finish(result)
            except Exception:
                # Ignore errors in user callback to avoid crashing
                pass

    return results
