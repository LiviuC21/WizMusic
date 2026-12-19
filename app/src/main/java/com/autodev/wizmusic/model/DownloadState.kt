package com.autodev.wizmusic.model

/**
 * Sealed class care modelează starea curentă a descărcării unui track.
 *
 * @property Idle      - descărcarea nu a început.
 * @property Downloading - descărcarea este în desfășurare, cu progres și ETA.
 * @property Downloaded  - descărcarea s-a finalizat cu succes.
 * @property Error       - a apărut o eroare în timpul descărcării.
 */
sealed class DownloadState {

    /**
     * Descărcarea nu a început încă.
     */
    object Idle : DownloadState()

    /**
     * Descărcarea este în desfășurare.
     *
     * @param progress Progresul descărcării (0.0f – 1.0f).
     * @param etaSec   Estimarea timpului rămas (în secunde).
     */
    data class Downloading(val progress: Float, val etaSec: Long) : DownloadState()

    /**
     * Descărcarea a fost finalizată cu succes.
     */
    object Downloaded : DownloadState()

    /**
     * A apărut o eroare în timpul descărcării.
     *
     * @param message Mesaj descriptiv al erorii.
     */
    data class Error(val message: String) : DownloadState()
}
