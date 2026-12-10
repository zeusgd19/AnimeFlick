package com.zeusgd.AnimeFlick

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.PlaybackParameters
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.Tracks
import com.google.android.exoplayer2.source.MediaSource
import com.google.android.exoplayer2.source.ProgressiveMediaSource
import com.google.android.exoplayer2.source.hls.HlsMediaSource
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout
import com.google.android.exoplayer2.ui.PlayerView
import com.google.android.exoplayer2.upstream.DataSource
import com.google.android.exoplayer2.upstream.DefaultDataSource
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource
import com.google.android.exoplayer2.util.MimeTypes
import com.zeusgd.AnimeFlick.model.animeSlugFromEpisodeSlug
import com.zeusgd.AnimeFlick.model.episodeNumberFromSlug
import com.zeusgd.AnimeFlick.model.slugToTitle
import com.zeusgd.AnimeFlick.ui.auth.AuthViewModel
import com.zeusgd.AnimeFlick.viewmodel.AnimeViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Reproductor nativo (ExoPlayer) para todos los servidores.
 * - Si el vídeo falla, cambia solo al siguiente servidor que funcione (misma variante SUB/DUB).
 * - Recuerda por dónde ibas en cada episodio y continúa desde ahí.
 * - Al acabar un episodio pasa al siguiente.
 * - Velocidad de reproducción y ajuste de imagen (encajar, recortar, estirar).
 */
class VideoPlayerActivity : AppCompatActivity() {

    private lateinit var playerView: PlayerView
    private lateinit var player: ExoPlayer
    private lateinit var loading: View
    private lateinit var loadingScrim: View
    private lateinit var touchBlocker: View
    private lateinit var statusView: TextView

    private val animeViewModel: AnimeViewModel by viewModels()
    private val authViewModel: AuthViewModel by viewModels()

    private var currentSlug = ""
    private var server = ""
    private var variant = "SUB"
    /** Servidores ya probados en este episodio ("Nombre|SUB"), para no repetirlos. */
    private val triedServers = mutableSetOf<String>()
    private var switchJob: Job? = null
    private var restoredPosition = false

    private val handler = Handler(Looper.getMainLooper())
    private val speeds = floatArrayOf(1f, 1.25f, 1.5f, 2f, 0.75f)
    private var speedIndex = 0
    private val resizeModes = intArrayOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT,
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        AspectRatioFrameLayout.RESIZE_MODE_FILL
    )
    private val resizeLabels = arrayOf("Ajustar", "Recortar", "Estirar")
    private var resizeIndex = 0

    private val positions by lazy { getSharedPreferences("playback_positions", Context.MODE_PRIVATE) }

    private val savePositionTask = object : Runnable {
        override fun run() {
            savePosition()
            handler.postDelayed(this, 10_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()

        loading = findViewById(R.id.loading_overlay)
        loadingScrim = findViewById(R.id.loading_scrim)
        touchBlocker = findViewById(R.id.touch_blocker)
        statusView = findViewById(R.id.player_status)
        playerView = findViewById(R.id.player_view)

        currentSlug = intent.getStringExtra("currentSlug").orEmpty()
        server = intent.getStringExtra("currentServer").orEmpty()
        variant = intent.getStringExtra("variant") ?: "SUB"
        animeViewModel.preferredVariant = variant
        intent.getStringArrayListExtra("triedServers")?.let { triedServers.addAll(it) }

        player = ExoPlayer.Builder(this)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        playerView.player = player
        playerView.keepScreenOn = true

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> {
                        showLoading(false)
                        restorePositionOnce()
                    }
                    Player.STATE_ENDED -> {
                        clearPosition(currentSlug)
                        playNextEpisode(auto = true)
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.w("VideoPlayer", "Error en $server: ${error.errorCodeName}", error)
                switchToAnotherServer()
            }

            override fun onTracksChanged(tracks: Tracks) {
                // AV1 de 10 bits sin decodificador por hardware se ve verde y duplicado: cambiamos de servidor
                val video = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO } ?: return
                val format = video.getTrackFormat(0)
                if (VideoCodecSupport.isProblematic(format)) {
                    android.util.Log.w("VideoPlayer", "$server usa AV1 10 bits (${format.codecs}) sin soporte por hardware")
                    player.stop()
                    switchToAnotherServer("$server usa un formato que tu móvil no muestra bien, buscando otro servidor…")
                }
            }
        })

        setupControls()
        updateTitle()

        val videoUrl = intent.getStringExtra("videoUrl")
        val embedUrl = intent.getStringExtra("embedUrl")
        @Suppress("DEPRECATION", "UNCHECKED_CAST")
        val headers = intent.getSerializableExtra("headers") as? HashMap<String, String> ?: hashMapOf()
        when {
            videoUrl != null -> {
                showLoading(true)
                play(videoUrl, headers)
            }
            embedUrl != null -> openServerPage(embedUrl)
            else -> finish()
        }
    }

    // ------------------------------------------------------------------
    // Servidor que no arranca solo: el usuario pulsa play en su reproductor
    // ------------------------------------------------------------------

    private var webView: android.webkit.WebView? = null

    private fun openServerPage(embedUrl: String) {
        val container = findViewById<View>(R.id.web_container)
        val wv = findViewById<android.webkit.WebView>(R.id.webview_player)
        webView = wv
        container.visibility = View.VISIBLE
        playerView.visibility = View.INVISIBLE
        findViewById<View>(R.id.web_close).setOnClickListener { finish() }
        WebSniffExtractor.attach(wv, embedUrl, autoPlay = true) { result ->
            // En cuanto el vídeo empieza a pedirse, cerramos la página y seguimos en ExoPlayer
            closeServerPage()
            showLoading(true)
            play(result.url, result.headers)
        }
    }

    private fun closeServerPage() {
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
        }
        findViewById<View>(R.id.web_container).visibility = View.GONE
        playerView.visibility = View.VISIBLE
    }

    // ------------------------------------------------------------------
    // Controles
    // ------------------------------------------------------------------

    private fun setupControls() {
        playerView.findViewById<ImageButton>(R.id.btn_player_back)?.setOnClickListener { finish() }

        playerView.findViewById<TextView>(R.id.btn_player_speed)?.let { speedBtn ->
            speedBtn.setOnClickListener {
                speedIndex = (speedIndex + 1) % speeds.size
                val speed = speeds[speedIndex]
                player.playbackParameters = PlaybackParameters(speed)
                speedBtn.text = formatSpeed(speed)
                showStatus("Velocidad ${formatSpeed(speed)}", 1200)
            }
        }

        playerView.findViewById<ImageButton>(R.id.btn_player_resize)?.setOnClickListener {
            resizeIndex = (resizeIndex + 1) % resizeModes.size
            playerView.resizeMode = resizeModes[resizeIndex]
            showStatus(resizeLabels[resizeIndex], 1200)
        }

        playerView.findViewById<View>(R.id.btn_next_episode)?.apply {
            visibility = if (currentSlug.isNotEmpty()) View.VISIBLE else View.GONE
            setOnClickListener { playNextEpisode(auto = false) }
        }
    }

    private fun formatSpeed(speed: Float) =
        if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"

    private fun updateTitle() {
        val title = animeSlugFromEpisodeSlug(currentSlug)?.let(::slugToTitle).orEmpty()
        val number = episodeNumberFromSlug(currentSlug)
        playerView.findViewById<TextView>(R.id.player_title)?.text = when {
            title.isNotEmpty() && number != null -> "$title · Episodio $number"
            title.isNotEmpty() -> title
            else -> "AnimeFlick"
        }
        playerView.findViewById<TextView>(R.id.player_subtitle)?.text =
            listOf(server, variant).filter { it.isNotBlank() }.joinToString(" · ")
    }

    // ------------------------------------------------------------------
    // Reproducción
    // ------------------------------------------------------------------

    private fun play(url: String, headers: Map<String, String>, startAtZero: Boolean = false) {
        android.util.Log.d("VideoPlayer", "Reproduciendo ($server): $url")
        restoredPosition = startAtZero
        player.setMediaSource(buildMediaSource(url, headers))
        player.prepare()
        player.playWhenReady = true
    }

    private fun buildMediaSource(url: String, headers: Map<String, String>): MediaSource {
        val isHls = url.startsWith("file:") || url.contains(".m3u8", true) ||
            url.contains("urlset") || server.equals("HLS", ignoreCase = true)

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setMimeType(if (isHls) MimeTypes.APPLICATION_M3U8 else null)
            .build()

        val factory: DataSource.Factory = if (url.startsWith("file:")) {
            ZillaDataSource.Factory(this)
        } else {
            val userAgent = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
                ?: WebSniffExtractor.USER_AGENT
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
                // El Range lo gestiona ExoPlayer: si lo forzamos, rompe el avance en MP4
                .setDefaultRequestProperties(headers.filterKeys { !it.equals("Range", true) && !it.equals("User-Agent", true) })
            DefaultDataSource.Factory(this, http)
        }

        return if (isHls) {
            HlsMediaSource.Factory(factory).setAllowChunklessPreparation(true).createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(factory).createMediaSource(mediaItem)
        }
    }

    /** El vídeo actual falla: probamos otro servidor del mismo episodio sin salir del reproductor. */
    private fun switchToAnotherServer(message: String? = null) {
        if (currentSlug.isEmpty() || switchJob?.isActive == true) {
            if (currentSlug.isEmpty()) {
                showLoading(false)
                showStatus("No se pudo reproducir este vídeo", 4000)
            }
            return
        }
        savePosition()
        triedServers += "$server|$variant"
        showLoading(true)
        showStatus(message ?: "$server no funciona, buscando otro servidor…", 0)
        switchJob = lifecycleScope.launch {
            val playable = animeViewModel.findPlayableForSlug(
                currentSlug, context = this@VideoPlayerActivity, variant = variant, exclude = triedServers
            )
            if (playable != null) {
                server = playable.server
                triedServers += playable.key
                updateTitle()
                showStatus("Reproduciendo desde ${playable.server}", 2000)
                play(playable.url, playable.headers)
            } else {
                showLoading(false)
                showStatus("Ningún servidor funciona ahora mismo. Prueba más tarde.", 6000)
            }
        }
    }

    private fun playNextEpisode(auto: Boolean) {
        if (currentSlug.isEmpty() || switchJob?.isActive == true) return
        savePosition()
        player.pause()
        showLoading(true)
        showStatus(if (auto) "Cargando el siguiente episodio…" else "Buscando el siguiente episodio…", 0)
        switchJob = lifecycleScope.launch {
            val playable = animeViewModel.findPlayableForNext(currentSlug, context = this@VideoPlayerActivity)
            if (playable != null) {
                currentSlug = playable.slug
                server = playable.server
                triedServers.clear()
                triedServers += playable.key
                updateTitle()
                hideStatus()
                play(playable.url, playable.headers)
                markSeen(playable.slug)
            } else {
                showLoading(false)
                showStatus(if (auto) "No hay más episodios disponibles" else "No se puede reproducir el siguiente episodio", 4000)
            }
        }
    }

    /** El siguiente episodio cuenta como visto, igual que al abrirlo desde la ficha. */
    private fun markSeen(slug: String) {
        animeViewModel.markEpisodeSeen(this, slug)
        val prefs = getSharedPreferences("auth_prefs", MODE_PRIVATE)
        if (prefs.getString("access_token", null) != null) {
            authViewModel.checkLoginStatus(prefs)
            authViewModel.addWatchedEpisode(slug, this)
        }
    }

    // ------------------------------------------------------------------
    // Continuar donde lo dejaste
    // ------------------------------------------------------------------

    private fun restorePositionOnce() {
        if (restoredPosition) return
        restoredPosition = true
        val saved = positions.getLong(currentSlug, 0L)
        val duration = player.duration
        if (currentSlug.isNotEmpty() && saved > 15_000 && (duration == C.TIME_UNSET || saved < duration - 30_000)) {
            player.seekTo(saved)
            showStatus("Continuando desde ${formatTime(saved)}", 2500)
        }
    }

    private fun savePosition() {
        if (currentSlug.isEmpty() || !::player.isInitialized) return
        val pos = player.currentPosition
        val duration = player.duration
        if (pos < 15_000) return
        if (duration != C.TIME_UNSET && pos > duration - 30_000) clearPosition(currentSlug)
        else positions.edit().putLong(currentSlug, pos).apply()
    }

    private fun clearPosition(slug: String) {
        if (slug.isNotEmpty()) positions.edit().remove(slug).apply()
    }

    private fun formatTime(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    // ------------------------------------------------------------------
    // UI auxiliar
    // ------------------------------------------------------------------

    private val hideStatusTask = Runnable { statusView.visibility = View.GONE }

    private fun showStatus(text: String, durationMs: Long) {
        handler.removeCallbacks(hideStatusTask)
        statusView.text = text
        statusView.visibility = View.VISIBLE
        if (durationMs > 0) handler.postDelayed(hideStatusTask, durationMs)
    }

    private fun hideStatus() {
        handler.removeCallbacks(hideStatusTask)
        statusView.visibility = View.GONE
    }

    private fun showLoading(show: Boolean) {
        val v = if (show) View.VISIBLE else View.GONE
        loading.visibility = v
        loadingScrim.visibility = v
        touchBlocker.visibility = v
        playerView.useController = !show
    }

    private fun hideSystemUI() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        supportActionBar?.hide()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    override fun onStart() {
        super.onStart()
        playerView.player = player
        handler.post(savePositionTask)
    }

    override fun onStop() {
        super.onStop()
        savePosition()
        handler.removeCallbacks(savePositionTask)
        player.playWhenReady = false
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        playerView.player = null
        player.release()
    }
}
