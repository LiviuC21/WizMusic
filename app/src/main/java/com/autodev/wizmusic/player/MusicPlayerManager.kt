package com.autodev.wizmusic.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.autodev.wizmusic.data.YtdlManager
import com.autodev.wizmusic.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object MusicPlayerManager {

    private var mediaPlayer: MediaPlayer? = null
    private var currentSong: Song? = null
    private var playlist: List<Song> = emptyList()
    private var currentIndex: Int = -1

    private var playbackStateChangeListener: ((isPlaying: Boolean, currentSong: Song?) -> Unit)? = null
    private var progressListener: ((currentMs: Int, totalMs: Int) -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    init {
        setupProgressRunnable()
    }

    private fun setupProgressRunnable() {
        progressRunnable = object : Runnable {
            override fun run() {
                if (isPlaying()) {
                    val pos = getCurrentPosition()
                    val dur = getDuration()
                    progressListener?.invoke(pos, dur)
                    handler.postDelayed(this, 500)
                }
            }
        }
    }

    private fun startProgressUpdate() {
        stopProgressUpdate()
        progressRunnable?.let { handler.post(it) }
    }

    private fun stopProgressUpdate() {
        progressRunnable?.let { handler.removeCallbacks(it) }
    }

    private fun notifyPlaybackState() {
        handler.post {
            playbackStateChangeListener?.invoke(isPlaying(), currentSong)
        }
    }

    fun playSong(context: Context, song: Song) {
        currentSong = song
        resetMediaPlayer()

        scope.launch {
            try {
                val localFile = song.localFilePath?.let { File(it) }
                val sourcePath = if (localFile != null && localFile.exists()) {
                    song.localFilePath
                } else {
                    withContext(Dispatchers.IO) {
                        YtdlManager.extractStreamUrl(song.webUrl())
                    }
                }

                if (sourcePath.isNullOrEmpty()) {
                    notifyPlaybackState()
                    return@launch
                }

                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(context, Uri.parse(sourcePath))
                    setOnPreparedListener { player ->
                        player.start()
                        notifyPlaybackState()
                        startProgressUpdate()
                    }
                    setOnCompletionListener {
                        stopProgressUpdate()
                        notifyPlaybackState()
                        playNext(context)
                    }
                    setOnErrorListener { _, _, _ ->
                        resetMediaPlayer()
                        notifyPlaybackState()
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
            } catch (e: Exception) {
                e.printStackTrace()
                resetMediaPlayer()
                notifyPlaybackState()
            }
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
                stopProgressUpdate()
            } else {
                mp.start()
                startProgressUpdate()
            }
            notifyPlaybackState()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun pause() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
                stopProgressUpdate()
                notifyPlaybackState()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun resume() {
        val mp = mediaPlayer ?: return
        try {
            if (!mp.isPlaying) {
                mp.start()
                startProgressUpdate()
                notifyPlaybackState()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun seekTo(positionMs: Int) {
        val mp = mediaPlayer ?: return
        try {
            val safePos = positionMs.coerceIn(0, getDuration())
            mp.seekTo(safePos)
            progressListener?.invoke(safePos, getDuration())
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setPlaylist(songs: List<Song>, startIndex: Int) {
        playlist = songs
        if (startIndex in songs.indices) {
            currentIndex = startIndex
        } else {
            currentIndex = 0
        }
    }

    fun playNext(context: Context) {
        if (playlist.isEmpty()) return
        currentIndex = (currentIndex + 1) % playlist.size
        val nextSong = playlist.getOrNull(currentIndex) ?: return
        playSong(context, nextSong)
    }

    fun playPrevious(context: Context) {
        if (playlist.isEmpty()) return
        currentIndex = if (currentIndex - 1 < 0) playlist.size - 1 else currentIndex - 1
        val prevSong = playlist.getOrNull(currentIndex) ?: return
        playSong(context, prevSong)
    }

    fun rewind10s() {
        val currentPos = getCurrentPosition()
        seekTo((currentPos - 10000).coerceAtLeast(0))
    }

    fun forward10s() {
        val currentPos = getCurrentPosition()
        val duration = getDuration()
        seekTo((currentPos + 10000).coerceAtMost(duration))
    }

    fun isPlaying(): Boolean {
        return try {
            mediaPlayer?.isPlaying == true
        } catch (e: Exception) {
            false
        }
    }

    fun getCurrentSong(): Song? {
        return currentSong
    }

    fun getCurrentPosition(): Int {
        return try {
            mediaPlayer?.currentPosition ?: 0
        } catch (e: Exception) {
            0
        }
    }

    fun getDuration(): Int {
        return try {
            val dur = mediaPlayer?.duration ?: 0
            if (dur < 0) 0 else dur
        } catch (e: Exception) {
            0
        }
    }

    fun setOnPlaybackStateChangeListener(listener: ((isPlaying: Boolean, currentSong: Song?) -> Unit)?) {
        this.playbackStateChangeListener = listener
        listener?.invoke(isPlaying(), getCurrentSong())
    }

    fun setOnProgressListener(listener: ((currentMs: Int, totalMs: Int) -> Unit)?) {
        this.progressListener = listener
        listener?.invoke(getCurrentPosition(), getDuration())
    }

    private fun resetMediaPlayer() {
        stopProgressUpdate()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
    }
}
