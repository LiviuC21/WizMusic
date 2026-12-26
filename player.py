#!/usr/bin/env python3
"""
player.py

Pure‑Python controller for managing an audio playback queue,
shuffle, repeat, and playback state.  The class exposes a
minimal API that can be called from the UI action handlers
in a Chaquopy Android app.

All state is kept in memory; no external libraries or
file I/O are required.
"""

from __future__ import annotations

import random
from typing import Dict, List, Optional


class PlayerController:
    """
    Controller for managing audio playback, queue, shuffle, repeat,
    and playback position.  All methods return a status dictionary
    that can be serialized to JSON for the UI.
    """

    def __init__(self) -> None:
        # Queue of track dictionaries
        self._queue: List[Dict] = []

        # Index of the current track in the queue
        self._current_index: int = 0

        # Current playback position in seconds
        self._position: int = 0

        # Playback state
        self._is_playing: bool = False

        # Shuffle state
        self._shuffle: bool = False
        self._shuffle_order: List[int] = []
        self._shuffle_pos: int = 0

        # Repeat mode: 'none', 'one', or 'all'
        self._repeat_mode: str = "none"

    # ------------------------------------------------------------------
    # Public API
    # ------------------------------------------------------------------

    def set_queue(self, tracks: List[Dict], start_index: int = 0) -> Dict:
        """
        Set the playback queue with the given list of track dictionaries
        and optionally start playback at the specified index.
        """
        self._queue = tracks[:] if tracks else []
        if self._queue:
            self._current_index = max(0, min(start_index, len(self._queue) - 1))
        else:
            self._current_index = 0

        self._position = 0
        self._is_playing = False

        if self._shuffle:
            self._shuffle_order = self._generate_shuffle_order()
            # Position in shuffle order corresponding to current track
            try:
                self._shuffle_pos = self._shuffle_order.index(self._current_index)
            except ValueError:
                self._shuffle_pos = 0
        else:
            self._shuffle_order = []
            self._shuffle_pos = 0

        return self.get_status()

    def toggle_play(self) -> Dict:
        """
        Toggle between play and pause.  If no track is loaded,
        the method returns the current status unchanged.
        """
        if not self._queue:
            return self.get_status()

        self._is_playing = not self._is_playing
        return self.get_status()

    def next_track(self) -> Dict:
        """
        Advance to the next track according to shuffle and repeat settings.
        """
        if not self._queue:
            return self.get_status()

        if self._repeat_mode == "one":
            # Stay on the same track
            self._position = 0
            return self.get_status()

        if self._shuffle:
            self._shuffle_pos += 1
            if self._shuffle_pos >= len(self._shuffle_order):
                if self._repeat_mode == "all":
                    self._shuffle_pos = 0
                else:
                    # End of queue: stop playback
                    self._is_playing = False
                    self._position = self._current_track_duration()
                    return self.get_status()
            self._current_index = self._shuffle_order[self._shuffle_pos]
        else:
            self._current_index += 1
            if self._current_index >= len(self._queue):
                if self._repeat_mode == "all":
                    self._current_index = 0
                else:
                    # End of queue: stop playback
                    self._is_playing = False
                    self._position = self._current_track_duration()
                    return self.get_status()

        self._position = 0
        return self.get_status()

    def prev_track(self) -> Dict:
        """
        Go back to the previous track according to shuffle and repeat settings.
        """
        if not self._queue:
            return self.get_status()

        if self._repeat_mode == "one":
            self._position = 0
            return self.get_status()

        if self._shuffle:
            self._shuffle_pos -= 1
            if self._shuffle_pos < 0:
                if self._repeat_mode == "all":
                    self._shuffle_pos = len(self._shuffle_order) - 1
                else:
                    # Beginning of queue: stay on first track
                    self._shuffle_pos = 0
            self._current_index = self._shuffle_order[self._shuffle_pos]
        else:
            self._current_index -= 1
            if self._current_index < 0:
                if self._repeat_mode == "all":
                    self._current_index = len(self._queue) - 1
                else:
                    # Beginning of queue: stay on first track
                    self._current_index = 0

        self._position = 0
        return self.get_status()

    def seek_relative(self, seconds: int) -> Dict:
        """
        Seek forward or backward by the given number of seconds.
        """
        if not self._queue:
            return self.get_status()

        new_pos = self._position + seconds
        duration = self._current_track_duration()
        if new_pos < 0:
            new_pos = 0
        elif new_pos > duration:
            new_pos = duration
        self._position = new_pos
        return self.get_status()

    def toggle_shuffle(self) -> bool:
        """
        Toggle shuffle mode.  Returns the new shuffle state.
        """
        self._shuffle = not self._shuffle
        if self._shuffle:
            self._shuffle_order = self._generate_shuffle_order()
            try:
                self._shuffle_pos = self._shuffle_order.index(self._current_index)
            except ValueError:
                self._shuffle_pos = 0
        else:
            self._shuffle_order = []
            self._shuffle_pos = 0
        return self._shuffle

    def set_repeat_mode(self, mode: str) -> str:
        """
        Set the repeat mode ('none', 'one', 'all') and return the new mode.
        """
        mode = mode.lower() if isinstance(mode, str) else "none"
        if mode not in ("none", "one", "all"):
            mode = "none"
        self._repeat_mode = mode
        return self._repeat_mode

    def get_status(self) -> Dict:
        """
        Return a dictionary representing the current playback status,
        including track info, position, duration, and play state.
        """
        track = self._current_track()
        duration = self._current_track_duration()
        return {
            "track": track,
            "position": self._position,
            "duration": duration,
            "is_playing": self._is_playing,
            "shuffle": self._shuffle,
            "repeat_mode": self._repeat_mode,
        }

    # ------------------------------------------------------------------
    # Internal helpers
    # ------------------------------------------------------------------

    def _current_track(self) -> Optional[Dict]:
        if not self._queue:
            return None
        return self._queue[self._current_index]

    def _current_track_duration(self) -> int:
        track = self._current_track()
        if track and isinstance(track.get("duration"), int):
            return track["duration"]
        return 0

    def _generate_shuffle_order(self) -> List[int]:
        indices = list(range(len(self._queue)))
        random.shuffle(indices)
        return indices
