package com.autodev.wizmusic.data

import android.content.Context
import com.autodev.wizmusic.model.Song
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.regex.Pattern

/**
 * Manager pentru interacțiunea cu motorul yt-dlp (youtubedl-android).
 */
object YtdlManager {

    /**
     * Inițializează motorul yt-dlp pe Dispatchers.IO.
     */
    suspend fun initEngine(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { YoutubeDL.getInstance().init(context) }
    }

    /**
     * Actualizează motorul yt-dlp pe Dispatchers.IO.
     */
    suspend fun updateEngine(context: Context): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val status = YoutubeDL.getInstance()
                .updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE)
            status == YoutubeDL.UpdateStatus.DONE
        }
    }

    /**
     * Caută primele 10 rezultate pentru query și le convertește în List<Song>.
     */
    suspend fun searchSongs(query: String): List<Song> = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest("ytsearch10:$query")
            .addOption("--dump-json")
        val results = mutableListOf<Song>()
        try {
            YoutubeDL.getInstance().execute(
                request,
                stringCallback = { line ->
                    try {
                        val json = JSONObject(line)
                        val id = json.getString("id")
                        val title = json.getString("title")
                        val artist = json.optString("uploader", "Unknown")
                        val durationSec = json.optLong("duration", 0L)
                        val thumbnailUrl = json.optString("thumbnail", "")
                        results.add(
                            Song(
                                id = id,
                                title = title,
                                artist = artist,
                                durationSec = durationSec,
                                thumbnailUrl = thumbnailUrl
                            )
                        )
                    } catch (_: Exception) {
                        // ignore invalid JSON lines
                    }
                },
                progressCallback = null
            )
        } catch (_: YoutubeDLException) {
            // return empty list on failure
        }
        results
    }

    /**
     * Extrage URL-ul direct al fluxului audio pentru o piesă.
     */
    suspend fun extractStreamUrl(songUrl: String): String? = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(songUrl)
            .addOption("-f", "bestaudio[ext=m4a]/bestaudio")
            .addOption("--get-url")
        var url: String? = null
        try {
            YoutubeDL.getInstance().execute(
                request,
                stringCallback = { line ->
                    if (line.isNotBlank()) url = line.trim()
                },
                progressCallback = null
            )
        } catch (_: YoutubeDLException) {
            return@withContext null
        }
        url
    }

    /**
     * Descarcă piesa în directorul specificat și raportează progresul.
     */
    suspend fun downloadSong(
        context: Context,
        song: Song,
        outputDir: File,
        onProgress: ((Float, Long) -> Unit)?
    ): File? = withContext(Dispatchers.IO) {
        val safeTitle = song.title.replace("[^A-Za-z0-9 ]".toRegex(), "")
        val outputTemplate =
            "${outputDir.absolutePath}${File.separator}$safeTitle.%(ext)s"
        val request = YoutubeDLRequest(song.webUrl())
            .addOption("-f", "bestaudio[ext=m4a]/bestaudio")
            .addOption("-o", outputTemplate)

        val progressPattern =
            Pattern.compile("\\[download\\]\\s+(\\d+\\.\\d+)%(?: of .* at .* ETA (\\d+:\\d+:\\d+))?")

        try {
            YoutubeDL.getInstance().execute(
                request,
                stringCallback = { line ->
                    val matcher = progressPattern.matcher(line)
                    if (matcher.find()) {
                        val percent = matcher.group(1)?.toFloatOrNull() ?: 0f
                        val etaStr = matcher.group(2)
                        val etaSec = etaStr?.let { parseTimeToSeconds(it) } ?: 0L
                        onProgress?.invoke(percent, etaSec)
                    }
                },
                progressCallback = null
            )
        } catch (_: YoutubeDLException) {
            return@withContext null
        }

        // determină fișierul descărcat
        val possibleExts = listOf("m4a", "mp3", "webm", "opus")
        for (ext in possibleExts) {
            val file = File("${outputDir.absolutePath}${File.separator}$safeTitle.$ext")
            if (file.exists() && file.length() > 0) return@withContext file
        }
        null
    }

    private fun parseTimeToSeconds(time: String): Long {
        val parts = time.split(":").map { it.toLong() }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            else -> 0L
        }
    }
}
