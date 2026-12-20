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

/**
 * Manager care face legătura între aplicație și API-urile bibliotecii youtubedl‑android.
 *
 * Toate operaţiunile se execută pe [Dispatchers.IO] pentru a nu bloca firul UI.
 */
object YtdlManager {

    /**
     * Iniţializează motorul YouTube‑DL.
     *
     * @param context Contextul aplicaţiei.
     * @return Rezultatul iniţializării (Unit în caz de succes).
     */
    suspend fun initEngine(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            YoutubeDL.getInstance().init(context)
            Result.success(Unit)
        } catch (e: YoutubeDLException) {
            Result.failure(e)
        }
    }

    /**
     * Actualizează motorul YouTube‑DL la cea mai recentă versiune stabilă.
     *
     * @param context Contextul aplicaţiei.
     * @return Rezultatul actualizării (Boolean în caz de succes).
     */
    suspend fun updateEngine(context: Context): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val status = YoutubeDL.getInstance()
                .updateYoutubeDL(context, YoutubeDL.UpdateChannel._STABLE)
            // Conform cerinței R3: mapăm UpdateStatus? la Boolean
            val success = status == YoutubeDL.UpdateStatus.DONE || status != null
            Result.success(success)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Caută primele 10 rezultate pentru interogarea dată.
     *
     * @param query Termenul de căutare.
     * @return Lista de [Song] obţinute din răspunsul JSON.
     */
    suspend fun searchSongs(query: String): List<Song> = withContext(Dispatchers.IO) {
        // Închidem orice proces de căutare anterioară
        YoutubeDL.getInstance().destroyProcessById("search")

        val request = YoutubeDLRequest("ytsearch10:$query")
        request.addOption("--dump-json")

        val result = YoutubeDL.getInstance().execute(request, "search")
        val output = result.out

        val songs = mutableListOf<Song>()
        output.lines()
            .filter { it.isNotBlank() }
            .forEach { line ->
                try {
                    val json = JSONObject(line)
                    val id = json.optString("id", "")
                    if (id.isEmpty()) return@forEach
                    val title = json.optString("title", "")
                    val artist = json.optString("uploader", "")
                    val durationSec = json.optLong("duration", 0L)
                    val thumbnailUrl = json.optString("thumbnail", "")
                    songs += Song(id, title, artist, durationSec, thumbnailUrl)
                } catch (_: Exception) {
                    // Ignorăm liniile malformate
                }
            }
        songs
    }

    /**
     * Extrage URL-ul de streaming audio pentru o piesă YouTube.
     *
     * @param songUrl URL-ul videoclipului YouTube.
     * @return URL-ul de streaming audio (sau null dacă nu se găsește).
     */
    suspend fun extractStreamUrl(songUrl: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = YoutubeDLRequest(songUrl)
            request.addOption("-f", "bestaudio[ext=m4a]/bestaudio")
            request.addOption("--get-url")
            val result = YoutubeDL.getInstance().execute(request)
            result.out.trim()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Descarcă o piesă și raportează progresul prin callback.
     *
     * @param context   Contextul aplicaţiei.
     * @param song      Piesa care urmează să fie descărcată.
     * @param outputDir Directorul în care să se salveze fişierul.
     * @param onProgress Callback pentru raportarea progresului (procent, ETA în secunde).
     * @return Fișierul descărcat (sau null dacă descărcarea eșuează).
     */
    suspend fun downloadSong(
        context: Context,
        song: Song,
        outputDir: File,
        onProgress: (Float, Long) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        try {
            val processId = "dl-${song.id}"
            val request = YoutubeDLRequest(song.webUrl())
            request.addOption("-o", "${outputDir.absolutePath}/${song.id}.%(ext)s")

            val result = YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, _ ->
                onProgress(progress, etaInSeconds)
            }

            if (!result.out.isNullOrBlank()) {
                File(outputDir, "${song.id}.m4a")
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
