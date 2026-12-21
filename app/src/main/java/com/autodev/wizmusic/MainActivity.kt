package com.autodev.wizmusic

import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.autodev.wizmusic.data.LibraryManager
import com.autodev.wizmusic.data.YtdlManager
import com.autodev.wizmusic.databinding.ActivityMainBinding
import com.autodev.wizmusic.model.Song
import com.autodev.wizmusic.player.MusicPlayerManager
import com.autodev.wizmusic.ui.adapter.LibraryAdapter
import com.autodev.wizmusic.ui.adapter.SearchAdapter
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity(), SeekBar.OnSeekBarChangeListener {

    private val ytdlManager = YtdlManager
    private val libraryManager = LibraryManager
    private val musicPlayerManager = MusicPlayerManager

    private lateinit var binding: ActivityMainBinding
    private lateinit var searchAdapter: SearchAdapter
    private lateinit var libraryAdapter: LibraryAdapter

    private var allLibrarySongs: List<Song> = emptyList()
    private var currentSearchResults: List<Song> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                ytdlManager.initEngine(this@MainActivity)
            }
        }

        setupMiniPlayer()
        setupFullPlayer()
        setupUpdateButton()
        setupTabLayout()
        setupSearch()
        loadLibrary()
    }

    /* ----------------- SEARCH ----------------- */
    private fun performSearch(query: String) {
        lifecycleScope.launch {
            val results = withContext(Dispatchers.IO) { ytdlManager.searchSongs(query) }
            currentSearchResults = results
            searchAdapter.submitList(results)
        }
    }

    /* ----------------- MINI PLAYER ----------------- */
    private fun setupMiniPlayer() {
        binding.miniPlayPause.setOnClickListener { musicPlayerManager.togglePlayPause() }
        binding.miniNext.setOnClickListener { musicPlayerManager.playNext() }
    }

    /* ----------------- FULL PLAYER ----------------- */
    private fun setupFullPlayer() {
        binding.fullPlayPause.setOnClickListener { musicPlayerManager.togglePlayPause() }
        binding.fullPrev.setOnClickListener { musicPlayerManager.playPrevious(this) }
        binding.fullRewind.setOnClickListener { musicPlayerManager.rewind10s() }
        binding.fullForward.setOnClickListener { musicPlayerManager.forward10s() }
        binding.fullNext.setOnClickListener { musicPlayerManager.playNext() }
        binding.fullSeekbar.setOnSeekBarChangeListener(this)
        musicPlayerManager.setOnPlaybackStateChangeListener { _, _ ->
            // Update UI accordingly
        }
        musicPlayerManager.setOnProgressListener { currentMs, totalMs ->
            if (totalMs > 0) {
                binding.fullSeekbar.progress = ((currentMs.toFloat() / totalMs) * 100).toInt()
            }
            binding.fullCurrentTime.text = formatTime(currentMs)
            binding.fullTotalDuration.text = formatTime(totalMs)
        }
    }

    /* ----------------- UPDATE ENGINE ----------------- */
    private fun setupUpdateButton() {
        binding.updateButton.setOnClickListener {
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) { ytdlManager.updateEngine(this@MainActivity) }
                if (result.isSuccess) {
                    binding.statusDot.setBackgroundColor(resources.getColor(R.color.status_ready, theme))
                } else {
                    binding.statusDot.setBackgroundColor(resources.getColor(R.color.status_updating, theme))
                }
            }
        }
    }

    /* ----------------- TAB LAYOUT ----------------- */
    private fun setupTabLayout() {
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> {
                        binding.searchSection.visibility = View.VISIBLE
                        binding.librarySection.visibility = View.GONE
                    }
                    1 -> {
                        binding.searchSection.visibility = View.GONE
                        binding.librarySection.visibility = View.VISIBLE
                    }
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    /* ----------------- SEARCH UI ----------------- */
    private fun setupSearch() {
        searchAdapter = SearchAdapter(
            onDownloadClick = { song -> startDownload(song) }
        )
        binding.searchRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = searchAdapter
        }

        libraryAdapter = LibraryAdapter(
            onSongClick = { song ->
                val index = allLibrarySongs.indexOf(song)
                if (index != -1) playSongAtIndex(index)
            },
            onDeleteClick = { song -> deleteSong(song.id) }
        )
        binding.libraryRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = libraryAdapter
        }
    }

    /* ----------------- DOWNLOAD ----------------- */
    private fun startDownload(song: Song) {
        lifecycleScope.launch {
            val outputDir = File(getExternalFilesDir(null), "downloads")
            val result = withContext(Dispatchers.IO) {
                ytdlManager.downloadSong(this@MainActivity, song, outputDir)
            }
            if (result.isSuccess) {
                val file = result.getOrNull()
                if (file != null && file.exists()) {
                    libraryManager.addSongToLibrary(this@MainActivity, song, file)
                    loadLibrary()
                }
            }
        }
    }

    /* ----------------- DELETE ----------------- */
    private fun deleteSong(songId: String) {
        lifecycleScope.launch {
            libraryManager.removeSongFromLibrary(this@MainActivity, songId)
            loadLibrary()
        }
    }

    /* ----------------- FILTER ----------------- */
    private fun filterLibrary(query: String) {
        val filtered = libraryManager.filterSongs(query, allLibrarySongs)
        libraryAdapter.submitList(filtered)
    }

    /* ----------------- PLAYBACK ----------------- */
    private fun playSongAtIndex(index: Int) {
        musicPlayerManager.setPlaylist(allLibrarySongs, index)
        musicPlayerManager.togglePlayPause()
    }

    /* ----------------- LIBRARY LOAD ----------------- */
    private fun loadLibrary() {
        lifecycleScope.launch {
            allLibrarySongs = libraryManager.getLibrarySongs(this@MainActivity)
            libraryAdapter.submitList(allLibrarySongs)
        }
    }

    override fun onResume() {
        super.onResume()
        musicPlayerManager.resume()
    }

    /* ----------------- SEEK BAR LISTENERS ----------------- */
    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
        if (fromUser) {
            val duration = musicPlayerManager.getCurrentDuration()
            val newPosition = (duration * progress) / 100
            musicPlayerManager.seekTo(newPosition)
        }
    }

    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
    override fun onStopTrackingTouch(seekBar: SeekBar?) {}

    /* ----------------- UTIL ----------------- */
    private fun formatTime(ms: Int): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }
}
