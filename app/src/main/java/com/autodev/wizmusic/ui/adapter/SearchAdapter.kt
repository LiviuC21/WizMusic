package com.autodev.wizmusic.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.autodev.wizmusic.R
import com.autodev.wizmusic.model.DownloadState
import com.autodev.wizmusic.model.Song
import com.autodev.wizmusic.util.ImageLoader

/**
 * Adapter pentru afișarea rezultatelor căutării YouTube și a progresului descărcării.
 *
 * @param onDownloadClick Callback invocat când utilizatorul apasă butonul de descărcare.
 */
class SearchAdapter(
    private val onDownloadClick: (Song) -> Unit
) : RecyclerView.Adapter<SearchAdapter.SearchViewHolder>() {

    /** Lista curentă de melodii afișate. */
    private var songs: List<Song> = emptyList()

    /** Mapă id → stare curentă a descărcării. */
    private val downloadStates: MutableMap<String, DownloadState> = mutableMapOf()

    /**
     * Încarcă o nouă listă de melodii și resetează stările de descărcare.
     */
    fun submitList(newSongs: List<Song>) {
        songs = newSongs
        downloadStates.clear()
        notifyDataSetChanged()
    }

    /**
     * Actualizează starea descărcării pentru un anumit ID de piesă.
     */
    fun updateDownloadState(songId: String, state: DownloadState) {
        downloadStates[songId] = state
        val index = songs.indexOfFirst { it.id == songId }
        if (index >= 0) notifyItemChanged(index)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SearchViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_song_search, parent, false)
        return SearchViewHolder(view)
    }

    override fun onBindViewHolder(holder: SearchViewHolder, position: Int) {
        holder.bind(songs[position])
    }

    override fun getItemCount(): Int = songs.size

    inner class SearchViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val titleText: TextView = itemView.findViewById(R.id.title_text)
        private val channelText: TextView = itemView.findViewById(R.id.channel_text)
        private val durationText: TextView = itemView.findViewById(R.id.duration_text)
        private val thumbnailImage: ImageView = itemView.findViewById(R.id.thumbnail_image)
        private val downloadButton: ImageButton = itemView.findViewById(R.id.download_button)
        private val downloadProgress: ProgressBar = itemView.findViewById(R.id.download_progress)

        fun bind(song: Song) {
            titleText.text = song.title
            channelText.text = song.artist
            durationText.text = song.formattedDuration()
            ImageLoader.loadThumbnail(itemView.context, song.thumbnailUrl, thumbnailImage)

            downloadButton.setOnClickListener { onDownloadClick(song) }

            // Actualizează progresul și vizibilitatea în funcție de starea curentă
            when (val state = downloadStates[song.id] ?: DownloadState.Idle) {
                is DownloadState.Downloading -> {
                    downloadProgress.visibility = View.VISIBLE
                    downloadProgress.max = 100
                    downloadProgress.progress = state.progress.toInt().coerceIn(0, 100)
                }
                else -> {
                    downloadProgress.visibility = View.GONE
                }
            }
        }
    }
}
