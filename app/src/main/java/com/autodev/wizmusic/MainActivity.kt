package com.autodev.wizmusic

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.autodev.wizmusic.data.LibraryManager
import com.autodev.wizmusic.data.YtdlManager
import com.autodev.wizmusic.model.DownloadState
import com.autodev.wizmusic.model.Song
import com.autodev.wizmusic.player.MusicPlayerManager
import com.autodev.wizmusic.ui.adapter.LibraryAdapter
import com.autodev.wizmusic.ui.adapter.SearchAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * Activitatea principală a aplicației. Coordonează vizualizarea, căutarea,
 * biblioteca locală, coada de redare și controlul media.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var searchAdapter: SearchAdapter
    private lateinit var libraryAdapter: LibraryAdapter
    private var searchJob: Job? = null
    private var filterJob: Job? = null
    private var allLibrarySongs: List<Song> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initAdapters()
        initSearch()
        initLibraryFilter()
        initPlayerControls()
        initEngineControls()
        initTabs()
        refreshLibrary()
    }

    /* ------------------------------------------------------------------ *
     *  Adaptori și layouturi                                            *
     * ------------------------------------------------------------------ */
    private fun initAdapters() {
        // Adapter pentru căutare
        searchAdapter = SearchAdapter { song -> startDownload(song) }
        val searchRv = findViewById<RecyclerView>(R.id.search_recycler_view)
        searchRv.layoutManager = LinearLayoutManager(this)
        searchRv.adapter = searchAdapter

        // Adapter pentru biblioteca locală
        libraryAdapter = LibraryAdapter(
            onSongClick = { song -> MusicPlayerManager.playSong(this, song) },
            onDeleteClick = { song ->
                song.localFilePath?.let { File(it).delete() }
                refreshLibrary()
            }
        )
        val libraryRv = findViewById<RecyclerView>(R.id.library_recycler_view)
        libraryRv.layoutManager = LinearLayoutManager(this)
        libraryRv.adapter = libraryAdapter
    }

    /* ------------------------------------------------------------------ *
     *  Căutare cu debounce                                               *
     * ------------------------------------------------------------------ */
    private fun initSearch() {
        val editText = findViewById<EditText>(R.id.search_edit_text)
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchJob?.cancel()
                searchJob = lifecycleScope.launch {
                    delay(500)
                    performSearch(s?.toString().orEmpty())
                }
            }
        })
    }

    private suspend fun performSearch(query: String) {
        if (query.isBlank()) return
        val songs = YtdlManager.searchSongs(query)
        launchWhenMain { searchAdapter.submitList(songs) }
    }

    /* ------------------------------------------------------------------ *
     *  Filtrare bibliotecă locală                                       *
     * ------------------------------------------------------------------ */
    private fun initLibraryFilter() {
        val filterEt = findViewById<EditText>(R.id.library_filter_edit_text)
        filterEt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterJob?.cancel()
                filterJob = lifecycleScope.launch {
                    delay(300)
                    val query = s?.toString().orEmpty().trim().lowercase()
                    val filtered = if (query.isEmpty()) {
                        allLibrarySongs
                    } else {
                        allLibrarySongs.filter {
                            it.title.lowercase().contains(query) || it.artist.lowercase().contains(query)
                        }
                    }
                    launchWhenMain { libraryAdapter.submitList(filtered) }
                }
            }
        })
    }

    private fun refreshLibrary() {
        allLibrarySongs = LibraryManager.getLibrarySongs(this)
        libraryAdapter.submitList(allLibrarySongs)
    }

    /* ------------------------------------------------------------------ *
     *  Descărcare song                                                   *
     * ------------------------------------------------------------------ */
    private fun startDownload(song: Song) {
        // Setăm starea inițială de descărcare
        searchAdapter.updateDownloadState(song.id, DownloadState.Downloading(0f, 0))
        lifecycleScope.launch {
            val outputDir = File(filesDir, "downloads").apply { if (!exists()) mkdirs() }
            val downloadedFile = YtdlManager.downloadSong(
                context = this@MainActivity,
                song = song,
                outputDir = outputDir
            ) { progress, eta ->
                // Actualizăm progresul în adapter
                launchWhenMain {
                    searchAdapter.updateDownloadState(song.id, DownloadState.Downloading(progress, eta))
                }
            }

            if (downloadedFile != null) {
                LibraryManager.addSongToLibrary(this@MainActivity, song, downloadedFile)
                launchWhenMain {
                    searchAdapter.updateDownloadState(song.id, DownloadState.Downloaded)
                }
                refreshLibrary()
            } else {
                // Descărcare eșuată
                launchWhenMain {
                    searchAdapter.updateDownloadState(song.id, DownloadState.Error("Descărcare eșuată"))
                }
            }
        }
    }

    /* ------------------------------------------------------------------ *
     *  Controluri player                                                 *
     * ------------------------------------------------------------------ */
    private fun initPlayerControls() {
        // Mini player
        val miniPlayerBar = findViewById<View>(R.id.mini_player_bar)
        val fullPlayerOverlay = findViewById<View>(R.id.full_player_overlay)

        miniPlayerBar.setOnClickListener { fullPlayerOverlay.visibility = View.VISIBLE }

        // Butoane mini
        findViewById<View>(R.id.mini_play_pause).setOnClickListener {
            MusicPlayerManager.togglePlayPause()
        }
        findViewById<View>(R.id.mini_next).setOnClickListener {
            MusicPlayerManager.playNext(this)
        }

        // Full player
        findViewById<View>(R.id.full_play_pause).setOnClickListener {
            MusicPlayerManager.togglePlayPause()
        }
        findViewById<View>(R.id.full_next).setOnClickListener {
            MusicPlayerManager.playNext(this)
        }
        findViewById<View>(R.id.full_prev).setOnClickListener {
            MusicPlayerManager.playPrevious(this)
        }
        findViewById<View>(R.id.full_rewind).setOnClickListener {
            MusicPlayerManager.rewind10s()
        }
        findViewById<View>(R.id.full_forward).setOnClickListener {
            MusicPlayerManager.forward10s()
        }

        // Seekbar
        val seekBar = findViewById<SeekBar>(R.id.full_seekbar)
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) MusicPlayerManager.seekTo(progress)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // Listener pentru schimbarea stării de redare
        MusicPlayerManager.setOnPlaybackStateChangeListener { isPlaying, song ->
            miniPlayerBar.visibility = if (isPlaying && song != null) View.VISIBLE else View.GONE
        }

        // Listener pentru progresul track-ului
        MusicPlayerManager.setOnProgressListener { current, total ->
            launchWhenMain {
                seekBar.max = total
                seekBar.progress = current
            }
        }
    }

    /* ------------------------------------------------------------------ *
     *  Control engine YouTube‑DL                                         *
     * ------------------------------------------------------------------ */
    private fun initEngineControls() {
        val statusDot = findViewById<View>(R.id.status_dot)
        val statusText = findViewById<TextView>(R.id.status_text)
        val updateButton = findViewById<View>(R.id.update_button)

        lifecycleScope.launch {
            // Inițializare engine
            statusDot.setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.status_updating))
            statusText.text = "Inițializare..."
            val initRes = YtdlManager.initEngine(this@MainActivity)
            val initColor = if (initRes.isSuccess) R.color.status_ready else R.color.status_updating
            statusDot.setBackgroundColor(ContextCompat.getColor(this@MainActivity, initColor))
            statusText.text = if (initRes.isSuccess) "Gata" else "Eșec inițializare"
        }

        updateButton.setOnClickListener {
            lifecycleScope.launch {
                statusDot.setBackgroundColor(ContextCompat.getColor(this@MainActivity, R.color.status_updating))
                statusText.text = "Actualizare..."
                val updRes = YtdlManager.updateEngine(this@MainActivity)
                val updOk = updRes.getOrDefault(false)
                val updColor = if (updOk) R.color.status_ready else R.color.status_updating
                statusDot.setBackgroundColor(ContextCompat.getColor(this@MainActivity, updColor))
                statusText.text = if (updOk) "Actualizat" else "Eșec actualizare"
            }
        }
    }

    /* ------------------------------------------------------------------ *
     *  Taburi pentru căutare / bibliotecă                               *
     * ------------------------------------------------------------------ */
    private fun initTabs() {
        val tabLayout = findViewById<TabLayout>(R.id.tab_layout)
        val searchSection = findViewById<View>(R.id.search_section)
        val librarySection = findViewById<View>(R.id.library_section)

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> {
                        searchSection.visibility = View.VISIBLE
                        librarySection.visibility = View.GONE
                    }
                    1 -> {
                        searchSection.visibility = View.GONE
                        librarySection.visibility = View.VISIBLE
                    }
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    /* ------------------------------------------------------------------ *
     *  Utilități                                                       *
     * ------------------------------------------------------------------ */
    private inline fun launchWhenMain(crossinline block: () -> Unit) =
        lifecycleScope.launch { block() }
}
