package com.autodev.wizmusic.data

import android.content.Context
import com.autodev.wizmusic.model.Song
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Gestionează stocarea locală a bibliotecii de melodii și persistența metadatelor în JSON.
 */
object LibraryManager {

    private const val LIBRARY_FILE_NAME = "library.json"

    /**
     * Încarcă lista de melodii din fișierul `library.json`. Dacă există un
     * `localFilePath` care nu mai există pe disc, acesta este setat la `null`.
     *
     * @param context Contextul aplicației.
     * @return Lista de melodii (posibil goală).
     */
    fun getLibrarySongs(context: Context): List<Song> {
        val libraryFile = File(context.filesDir, LIBRARY_FILE_NAME)
        if (!libraryFile.exists()) return emptyList()

        return try {
            val jsonText = libraryFile.readText()
            val jsonArray = JSONArray(jsonText)
            val songs = mutableListOf<Song>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                val artist = obj.optString("artist", "")
                val durationSec = obj.optLong("durationSec", 0L)
                val thumbnailUrl = obj.optString("thumbnailUrl", "")
                var localFilePath = obj.optString("localFilePath", null)
                var localThumbnailPath = obj.optString("localThumbnailPath", null)

                // Verificăm existența fișierului local
                if (localFilePath != null) {
                    val file = File(localFilePath)
                    if (!file.exists()) localFilePath = null
                }

                // Construim obiectul Song
                val song = Song(
                    id = id,
                    title = title,
                    artist = artist,
                    durationSec = durationSec,
                    thumbnailUrl = thumbnailUrl,
                    localFilePath = localFilePath,
                    localThumbnailPath = localThumbnailPath
                )
                songs.add(song)
            }
            songs
        } catch (e: IOException) {
            emptyList()
        } catch (e: JSONException) {
            emptyList()
        }
    }

    /**
     * Adaugă sau actualizează o melodie în biblioteca locală, asociind-o cu fișierul descărcat.
     *
     * @param context Contextul aplicației.
     * @param song    Metadatele originale ale piesei.
     * @param downloadedFile Fișierul audio descărcat.
     * @return Obiectul `Song` actualizat cu calea locală.
     */
    fun addSongToLibrary(context: Context, song: Song, downloadedFile: File): Song {
        val libraryFile = File(context.filesDir, LIBRARY_FILE_NAME)
        val currentSongs = getLibrarySongs(context).toMutableList()

        // Creați noul obiect Song cu calea locală
        val updatedSong = song.copy(localFilePath = downloadedFile.absolutePath)

        // Dacă există deja o piesă cu același ID, înlocuiți-o
        val existingIndex = currentSongs.indexOfFirst { it.id == updatedSong.id }
        if (existingIndex >= 0) {
            currentSongs[existingIndex] = updatedSong
        } else {
            currentSongs.add(updatedSong)
        }

        // Persistăm starea actualizată
        persistLibrary(libraryFile, currentSongs)

        return updatedSong
    }

    /**
     * Elimină o melodie din biblioteca locală și șterge fișierul audio asociat.
     *
     * @param context Contextul aplicației.
     * @param songId  Identificatorul piesei de șters.
     * @return `true` dacă operația a avut succes, altfel `false`.
     */
    fun removeSongFromLibrary(context: Context, songId: String): Boolean {
        val libraryFile = File(context.filesDir, LIBRARY_FILE_NAME)
        val currentSongs = getLibrarySongs(context).toMutableList()

        val index = currentSongs.indexOfFirst { it.id == songId }
        if (index < 0) return false

        val songToRemove = currentSongs[index]

        // Ștergem fișierul local dacă există
        songToRemove.localFilePath?.let { path ->
            try {
                val file = File(path)
                if (file.exists()) file.delete()
            } catch (_: IOException) {
                // Ignorăm eroarea pentru a nu opri aplicația
            }
        }

        // Eliminăm înregistrarea din bibliotecă
        currentSongs.removeAt(index)

        // Persistăm starea actualizată
        persistLibrary(libraryFile, currentSongs)

        return true
    }

    /**
     * Filtrează o listă de melodii pe baza unei interogări. Se caută în titlu și artist,
     * ignorând diferențele de majuscule/minuscule.
     *
     * @param query  Cuvântul cheie de căutare.
     * @param songs  Lista de melodii de filtrat.
     * @return Lista de melodii care conțin `query` în titlu sau artist.
     */
    fun filterSongs(query: String, songs: List<Song>): List<Song> {
        if (query.isBlank()) return songs
        val lower = query.lowercase()
        return songs.filter { it.title.lowercase().contains(lower) || it.artist.lowercase().contains(lower) }
    }

    /**
     * Persistă lista de melodii în fișierul JSON specificat.
     *
     * @param file   Fișierul de scris.
     * @param songs  Lista de melodii.
     */
    private fun persistLibrary(file: File, songs: List<Song>) {
        try {
            val jsonArray = JSONArray()
            for (song in songs) {
                val obj = JSONObject()
                obj.put("id", song.id)
                obj.put("title", song.title)
                obj.put("artist", song.artist)
                obj.put("durationSec", song.durationSec)
                obj.put("thumbnailUrl", song.thumbnailUrl)
                obj.put("localFilePath", song.localFilePath ?: JSONObject.NULL)
                obj.put("localThumbnailPath", song.localThumbnailPath ?: JSONObject.NULL)
                jsonArray.put(obj)
            }
            file.writeText(jsonArray.toString())
        } catch (_: IOException) {
            // Ignorăm eroarea pentru a nu opri aplicația
        } catch (_: JSONException) {
            // Ignorăm eroarea pentru a nu opri aplicația
        }
    }
}
