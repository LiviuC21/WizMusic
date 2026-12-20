package com.autodev.wizmusic.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.autodev.wizmusic.R
import com.autodev.wizmusic.model.Song
import com.autodev.wizmusic.util.ImageLoader
import java.io.File

/**
 * Adapter pentru afișarea pieselor descărcate local în biblioteca aplicației.
 *
 * @param onSongClick Callback invocat când utilizatorul apasă pe un element din listă.
 * @param onDeleteClick Callback invocat când utilizatorul apasă pe butonul de ștergere.
 */
class LibraryAdapter(
    private val onSongClick: (Song) -> Unit,
    private val onDeleteClick: (Song) -> Unit
) : RecyclerView.Adapter<LibraryAdapter.LibraryViewHolder>() {

    private val songs = mutableListOf<Song>()

    /**
     * Înlocuiește conținutul curent cu o nouă listă de piese.
     */
    fun submitList(newSongs: List<Song>) {
        songs.clear()
        songs.addAll(newSongs)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LibraryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_song_library, parent, false)
        return LibraryViewHolder(view)
    }

    override fun onBindViewHolder(holder: LibraryViewHolder, position: Int) {
        val song = songs[position]
        holder.bind(song)
    }

    override fun getItemCount(): Int = songs.size

    inner class LibraryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val thumbnailImage: ImageView = itemView.findViewById(R.id.thumbnail_image)
        private val titleText: TextView = itemView.findViewById(R.id.title_text)
        private val artistText: TextView = itemView.findViewById(R.id.artist_text)
        private val durationText: TextView = itemView.findViewById(R.id.duration_text)
        private val missingFileIcon: ImageView = itemView.findViewById(R.id.missing_file_icon)
        private val deleteButton: ImageView = itemView.findViewById(R.id.delete_button)

        fun bind(song: Song) {
            titleText.text = song.title
            artistText.text = song.artist
            durationText.text = song.formattedDuration()

            // Încarcă miniatura (locală sau de la distanță)
            ImageLoader.loadThumbnail(
                itemView.context,
                song.thumbnailUrl,
                thumbnailImage
            )

            // Verifică dacă fișierul local există
            val fileExists = song.localFilePath?.let { File(it).exists() } ?: false
            missingFileIcon.visibility = if (fileExists) View.GONE else View.VISIBLE

            // Setează click-urile
            deleteButton.setOnClickListener { onDeleteClick(song) }
            itemView.setOnClickListener { onSongClick(song) }
        }
    }
}
