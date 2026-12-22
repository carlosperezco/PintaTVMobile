package com.donatellatech.pintatvmobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.Keep
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Reproductor de la app: vídeo y audio con ExoPlayer; imágenes con un decodificador propio.
 *
 * - Las órdenes del núcleo (PlayerBridge) llegan desde su hilo y se pasan al hilo principal.
 * - Los cambios de estado se avisan al núcleo (NativeCore) y a la interfaz ([Listener]).
 */
@Keep
@OptIn(UnstableApi::class)
class PlayerController(context: Context, private val listener: Listener) : PlayerBridge {

    interface Listener {
        /** Cambió el estado, si hay vídeo o la imagen mostrada (hilo principal). */
        fun onUiStateChanged()

        /** Nuevo tamaño de los subtítulos (1.0 = normal; hilo principal). */
        fun onSubtitleScaleChanged(scale: Float) {}
    }

    private val main = Handler(Looper.getMainLooper())
    private val appContext = context.applicationContext

    // setEnableDecoderFallback: si el decodificador por hardware no puede con un vídeo
    // (por ejemplo HEVC de 10 bits en una tablet sencilla), se prueban los demás,
    // incluido el decodificador por software del sistema, antes de dar error.
    val player: ExoPlayer = ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(
                    context,
                    DefaultHttpDataSource.Factory()
                        .setAllowCrossProtocolRedirects(true)
                        .setUserAgent("PintaTV/" + BuildConfig.VERSION_NAME)
                )
            )
        )
        .build()

    // --- Estado visible para la interfaz (hilo principal) ---
    var state = PlayerBridge.STATE_IDLE
        private set
    var hasVideo = false
        private set
    var title = ""
        private set
    var errorText = ""
        private set
    var image: Bitmap? = null
        private set

    // --- Valores que el núcleo lee desde su hilo ---
    @Volatile private var positionSec = 0.0
    @Volatile private var durationSec = 0.0

    private var showingImage = false
    private var stopRequested = false
    /** Ya estuvo listo (READY) desde la última carga: un BUFFERING posterior no es "cargando". */
    private var readySinceLoad = false
    private var imageToken = 0
    private var volume = 100
    private var muted = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!showingImage) {
                positionSec = player.currentPosition.coerceAtLeast(0) / 1000.0
                val d = player.duration
                durationSec = if (d == C.TIME_UNSET || d < 0) 0.0 else d / 1000.0
            }
            main.postDelayed(this, 500)
        }
    }

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) = updateFromPlayer()
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updateFromPlayer()

            override fun onPlayerError(error: PlaybackException) {
                errorText = describeError(error)
                setState(PlayerBridge.STATE_ERROR)
            }

            override fun onTracksChanged(tracks: Tracks) {
                hasVideo = tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
                reportTracks(tracks)
                listener.onUiStateChanged()
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val t = mediaMetadata.title?.toString()
                if (!t.isNullOrEmpty()) {
                    title = t
                    listener.onUiStateChanged()
                }
            }
        })
        main.post(ticker)
    }

    /** Libera el reproductor (al cerrar la actividad, con el núcleo ya detenido). */
    fun release() {
        main.removeCallbacksAndMessages(null)
        imageToken++
        player.release()
    }

    // =========================================================================
    // Para la interfaz (hilo principal)
    // =========================================================================
    fun togglePause() {
        if (state == PlayerBridge.STATE_PLAYING) doPause() else doPlay()
    }

    // =========================================================================
    // PlayerBridge (hilo del núcleo): solo se encola el trabajo
    // =========================================================================
    override fun load(uri: String, title: String, mime: String, kind: Int, autoplay: Boolean, subtitles: Array<String>) {
        val subs = subtitles.toList()
        main.post { doLoad(uri, title, mime, kind, autoplay, subs) }
    }

    override fun selectTrack(type: Int, id: Int) {
        main.post { doSelectTrack(type, id) }
    }

    override fun play() {
        main.post { doPlay() }
    }

    override fun pause() {
        main.post { doPause() }
    }

    override fun stop() {
        main.post { doStop() }
    }

    override fun seek(seconds: Double) {
        main.post {
            if (showingImage) return@post
            // En un contenido no buscable (p. ej. MKV sin índice o servidor sin peticiones
            // por rangos) ExoPlayer volvería al principio: se ignora la búsqueda.
            if (!player.isCurrentMediaItemSeekable) {
                Log.w(TAG, "Contenido no buscable: se ignora la búsqueda")
                return@post
            }
            player.seekTo((seconds * 1000).toLong().coerceAtLeast(0))
        }
    }

    override fun setVolume(volume: Int) {
        main.post {
            this.volume = volume.coerceIn(0, 100)
            applyVolume()
        }
    }

    override fun setMute(muted: Boolean) {
        main.post {
            this.muted = muted
            applyVolume()
        }
    }

    override fun setSpeed(speed: Double) {
        main.post { player.setPlaybackSpeed(speed.toFloat().coerceIn(0.25f, 4f)) }
    }

    override fun setSubtitleScale(scale: Double) {
        main.post { listener.onSubtitleScaleChanged(scale.toFloat().coerceIn(0.3f, 4f)) }
    }

    override fun position(): Double = positionSec

    override fun duration(): Double = durationSec

    // =========================================================================
    // Implementación (hilo principal)
    // =========================================================================
    private fun doLoad(uri: String, title: String, mime: String, kind: Int, autoplay: Boolean, subtitles: List<String>) {
        stopRequested = false
        readySinceLoad = false
        errorText = ""
        this.title = title
        positionSec = 0.0
        durationSec = 0.0
        if (kind == PlayerBridge.KIND_IMAGE || mime.startsWith("image/", ignoreCase = true)) {
            player.stop()
            player.clearMediaItems()
            loadImage(uri)
            return
        }
        showingImage = false
        image = null
        val item = MediaItem.Builder()
            .setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title.ifEmpty { null }).build())
        when {
            mime.contains("mpegurl", ignoreCase = true) -> item.setMimeType(MimeTypes.APPLICATION_M3U8)
            mime.contains("dash", ignoreCase = true) -> item.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        // Subtítulos externos: el primero queda seleccionado (si se envían, es para verlos).
        if (subtitles.isNotEmpty()) {
            item.setSubtitleConfigurations(subtitles.mapIndexed { i, u ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(u))
                    .setMimeType(subtitleMime(u))
                    .setSelectionFlags(if (i == 0) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            })
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
        player.setMediaItem(item.build())
        player.playWhenReady = autoplay
        player.prepare()
        setState(PlayerBridge.STATE_LOADING)
    }

    private fun doPlay() {
        if (showingImage) {
            if (image != null) setState(PlayerBridge.STATE_PLAYING)
            return
        }
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        player.play()
    }

    private fun doPause() {
        if (showingImage) {
            if (image != null) setState(PlayerBridge.STATE_PAUSED)
            return
        }
        player.pause()
    }

    private fun doStop() {
        stopRequested = true
        imageToken++
        if (showingImage) {
            showingImage = false
            image = null
        } else {
            player.stop()
        }
        setState(PlayerBridge.STATE_STOPPED)
    }

    private fun applyVolume() {
        player.volume = if (muted) 0f else volume / 100f
        NativeCore.onPlayerVolume(volume, muted)
    }

    private fun updateFromPlayer() {
        if (showingImage) return
        if (player.playbackState == Player.STATE_READY) readySinceLoad = true
        val s = when (player.playbackState) {
            // Si está en pausa y solo rellena el búfer, sigue "en pausa": si se avisara
            // "cargando", los controladores enviarían Play y se reanudaría solo.
            Player.STATE_BUFFERING ->
                if (readySinceLoad && !player.playWhenReady) PlayerBridge.STATE_PAUSED else PlayerBridge.STATE_LOADING
            Player.STATE_READY -> if (player.playWhenReady) PlayerBridge.STATE_PLAYING else PlayerBridge.STATE_PAUSED
            Player.STATE_ENDED -> PlayerBridge.STATE_ENDED
            else -> when {
                state == PlayerBridge.STATE_ERROR -> PlayerBridge.STATE_ERROR
                stopRequested -> PlayerBridge.STATE_STOPPED
                else -> PlayerBridge.STATE_IDLE
            }
        }
        setState(s)
    }

    private fun setState(s: Int) {
        if (s == state && s != PlayerBridge.STATE_ERROR) return
        state = s
        NativeCore.onPlayerState(s, if (s == PlayerBridge.STATE_ERROR) errorText else "")
        listener.onUiStateChanged()
    }

    /** Texto del error para el usuario; detalle técnico solo si no es un caso conocido. */
    private fun describeError(error: PlaybackException): String {
        if (error is ExoPlaybackException && error.type == ExoPlaybackException.TYPE_RENDERER &&
            error.rendererFormatSupport != C.FORMAT_HANDLED
        ) {
            val f = error.rendererFormat
            if (f != null) {
                var codec = (f.sampleMimeType ?: f.codecs ?: "?").substringAfter('/').uppercase()
                // hvc1.2 / hev1.2 = perfil Main 10 (10 bits)
                if (f.codecs?.let { it.startsWith("hvc1.2") || it.startsWith("hev1.2") } == true) codec += " 10 bit"
                val size = if (f.width > 0 && f.height > 0) " ${f.width}×${f.height}" else ""
                return appContext.getString(R.string.error_unsupported_format, codec + size)
            }
        }
        return error.errorCodeName + (error.message?.let { ": $it" } ?: "")
    }

    // --- Pistas -----------------------------------------------------------------
    // Identificador de pista = grupo * 100 + índice dentro del grupo (estable mientras dure el contenido).

    private fun reportTracks(tracks: Tracks) {
        val list = JSONArray()
        tracks.groups.forEachIndexed { g, group ->
            val type = when (group.type) {
                C.TRACK_TYPE_AUDIO -> "audio"
                C.TRACK_TYPE_TEXT -> "subtitle"
                else -> return@forEachIndexed
            }
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val f = group.getTrackFormat(i)
                list.put(JSONObject().apply {
                    put("type", type)
                    put("id", g * 100 + i)
                    put("lang", f.language ?: "")
                    put("title", f.label ?: "")
                    put("codec", (f.sampleMimeType ?: "").substringAfter('/'))
                    put("selected", group.isTrackSelected(i))
                    put("external", f.id?.contains("external", ignoreCase = true) == true)
                })
            }
        }
        NativeCore.onPlayerTracks(list.toString())
    }

    private fun doSelectTrack(type: Int, id: Int) {
        if (showingImage) return
        val trackType = if (type == PlayerBridge.TRACK_AUDIO) C.TRACK_TYPE_AUDIO else C.TRACK_TYPE_TEXT
        val params = player.trackSelectionParameters.buildUpon()
        if (id < 0) {
            if (trackType == C.TRACK_TYPE_TEXT) params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = player.currentTracks.groups.getOrNull(id / 100) ?: return
            if (group.type != trackType || id % 100 >= group.length) return
            params.setTrackTypeDisabled(trackType, false)
                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, id % 100))
        }
        player.trackSelectionParameters = params.build()
    }

    private fun subtitleMime(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            path.endsWith(".ttml") || path.endsWith(".dfxp") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    // --- Imágenes -------------------------------------------------------------
    private fun loadImage(uri: String) {
        showingImage = true
        image = null
        hasVideo = false
        setState(PlayerBridge.STATE_LOADING)
        val token = ++imageToken
        thread(name = "image-loader") {
            val result = runCatching { downloadBitmap(uri) }
            main.post {
                if (token != imageToken) return@post
                val bmp = result.getOrNull()
                if (bmp == null) {
                    errorText = result.exceptionOrNull()?.message ?: "image"
                    setState(PlayerBridge.STATE_ERROR)
                } else {
                    image = bmp
                    setState(PlayerBridge.STATE_PLAYING)
                }
            }
        }
    }

    private fun downloadBitmap(uri: String): Bitmap {
        val conn = URL(uri).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.instanceFollowRedirects = true
        try {
            val bytes = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_IMAGE_BYTES) { "image too large" }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            // Se reduce la imagen para no pasar de MAX_IMAGE_SIDE píxeles por lado.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > MAX_IMAGE_SIDE || bounds.outHeight / sample > MAX_IMAGE_SIDE) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?: throw IllegalArgumentException("unsupported image")
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val TAG = "PintaTV"
        const val MAX_IMAGE_BYTES = 50 * 1024 * 1024
        const val MAX_IMAGE_SIDE = 4096
    }
}
