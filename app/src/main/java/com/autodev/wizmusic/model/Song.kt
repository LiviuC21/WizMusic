package com.autodev.wizmusic.model

/**
 * Reprezentă un element audio, fie că este un videoclip YouTube online,
 * fie o copie descărcată local.
 *
 * @property id Identificatorul unic (de obicei ID-ul YouTube).
 * @property title Titlul piesei.
 * @property artist Numele artistului sau canalului.
 * @property durationSec Durata în secunde.
 * @property thumbnailUrl URL-ul imaginii miniatură pentru versiunea online.
 * @property localFilePath Calea locală către fișierul audio (null dacă nu există).
 * @property localThumbnailPath Calea locală către miniatură (null dacă nu există).
 */
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val localFilePath: String? = null,
    val localThumbnailPath: String? = null
) {
    /**
     * Returnează durata piesei sub forma "MM:SS".
     */
    fun formattedDuration(): String {
        val minutes = durationSec / 60
        val seconds = durationSec % 60
        return String.format("%02d:%02d", minutes, seconds)
    }

    /**
     * Returnează URL-ul complet al videoclipului YouTube asociat acestui ID.
     */
    fun webUrl(): String = "https://www.youtube.com/watch?v=$id"
}
