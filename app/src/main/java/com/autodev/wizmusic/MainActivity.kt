package com.autodev.wizmusic

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.RecyclerView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.autodev.wizmusic.data.YtdlManager
import com.autodev.wizmusic.model.Song
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var statusDot: View
    private lateinit var searchEditText: EditText
    private lateinit var searchRecyclerView: RecyclerView
    private lateinit var miniPlayerBar: View
    private lateinit var fullPlayerOverlay: View
    private lateinit var miniPlayPause: View
    private lateinit var miniNext: View
    private lateinit var connectivityManager: ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // Debounce job for search
    private var searchJob: Job? = null

    // Download queue and active jobs
    private val downloadQueue = mutableListOf<Song>()
    private val activeDownloads = mutableMapOf<String, Job>() // key by song id
    private val MAX_CONCURRENT_DOWNLOADS = 3

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        initYtdlEngine()
        setupSearchDebounce()
        setupMiniPlayer()
        registerNetworkCallback()
    }

    private fun initViews() {
        statusDot = findViewById(R.id.status_dot)
        searchEditText = findViewById(R.id.search_edit_text)
        searchRecyclerView = findViewById(R.id.search_recycler_view)
        miniPlayerBar = findViewById(R.id.mini_player_bar)
        fullPlayerOverlay = findViewById(R.id.full_player_overlay)
        miniPlayPause = findViewById(R.id.mini_play_pause)
        miniNext = findViewById(R.id.mini_next)
    }

    private fun initYtdlEngine() {
        // Set initial status to updating while initializing
        statusDot.setBackgroundColor(
            ContextCompat.getColor(this, R.color.status_updating)
        )
        lifecycleScope.launch {
            val result = YtdlManager.initEngine(this@MainActivity)
            if (result.isSuccess) {
                statusDot.setBackgroundColor(
                    ContextCompat.getColor(this@MainActivity, R.color.status_ready)
                )
            } else {
                statusDot.setBackgroundColor(
                    ContextCompat.getColor(this@MainActivity, R.color.status_updating)
                )
            }
        }
    }

    private fun setupSearchDebounce() {
        searchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                searchJob?.cancel()
                searchJob = lifecycleScope.launch {
                    delay(600)
                    val query = s?.toString() ?: ""
                    performSearch(query)
                }
            }
        })
    }

    private suspend fun performSearch(query: String) {
        // Perform search using YtdlManager and update UI
        val songs = YtdlManager.searchSongs(query)
        // TODO: Update adapter with the list of songs
    }

    private fun setupMiniPlayer() {
        miniPlayerBar.setOnClickListener {
            fullPlayerOverlay.visibility = View.VISIBLE
        }
        miniPlayPause.setOnClickListener {
            // TODO: Toggle play/pause logic
        }
        miniNext.setOnClickListener {
            // TODO: Skip to next track
        }
    }

    private fun registerNetworkCallback() {
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                super.onLost(network)
                runOnUiThread {
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "Conexiune pierdută",
                        Snackbar.LENGTH_INDEFINITE
                    ).setAction("Reîncearcă") {
                        initYtdlEngine()
                    }.show()
                }
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(request, networkCallback!!)
    }

    override fun onDestroy() {
        super.onDestroy()
        networkCallback?.let { connectivityManager.unregisterNetworkCallback(it) }
    }

    // Download management functions
    private fun startDownload(song: Song) {
        if (activeDownloads.containsKey(song.id)) return
        downloadQueue.add(song)
        processDownloadQueue()
    }

    private fun processDownloadQueue() {
        while (activeDownloads.size < MAX_CONCURRENT_DOWNLOADS && downloadQueue.isNotEmpty()) {
            val song = downloadQueue.removeAt(0)
            val job = lifecycleScope.launch {
                val outputDir = File(filesDir, "downloads")
                if (!outputDir.exists()) outputDir.mkdirs()
                YtdlManager.downloadSong(
                    this@MainActivity,
                    song,
                    outputDir
                ) { progress, eta ->
                    // TODO: Update UI progress for this song
                }
                activeDownloads.remove(song.id)
                processDownloadQueue()
            }
            activeDownloads[song.id] = job
        }
    }
}
