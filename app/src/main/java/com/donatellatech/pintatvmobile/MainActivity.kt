package com.donatellatech.pintatvmobile

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import java.io.File
import java.util.UUID

/**
 * Pantalla única: pantalla de espera (nombre, estado, dirección del control web)
 * y, encima, el vídeo o la imagen que se reciba.
 *
 * Versión de prueba: el receptor funciona mientras la app está abierta.
 * Mantener la pantalla encendida es lo esperado en un "TV".
 */
class MainActivity : Activity(), PlayerController.Listener {

    private lateinit var prefs: SharedPreferences
    private lateinit var controller: PlayerController

    private lateinit var playerView: PlayerView
    private lateinit var imageView: ImageView
    private lateinit var idle: View
    private lateinit var nameText: TextView
    private lateinit var nowText: TextView
    private lateinit var errorText: TextView
    private lateinit var urlTitle: TextView
    private lateinit var urlText: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var multicastLock: WifiManager.MulticastLock? = null
    private var coreRunning = false

    private val refreshUrls = object : Runnable {
        override fun run() {
            updateIdle()
            handler.postDelayed(this, 15000) // la IP puede cambiar (otra wifi)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        playerView = findViewById(R.id.player_view)
        imageView = findViewById(R.id.image_view)
        idle = findViewById(R.id.idle)
        nameText = findViewById(R.id.name_text)
        nowText = findViewById(R.id.now_text)
        errorText = findViewById(R.id.error_text)
        urlTitle = findViewById(R.id.url_title)
        urlText = findViewById(R.id.url_text)
        findViewById<TextView>(R.id.footer_text).text =
            getString(R.string.footer, BuildConfig.VERSION_NAME)

        prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (prefs.getString(KEY_UUID, null) == null) {
            prefs.edit().putString(KEY_UUID, UUID.randomUUID().toString()).apply()
        }

        controller = PlayerController(this, this)
        playerView.player = controller.player
        nameText.setOnLongClickListener { showRenameDialog(); true }
        // Android TV / Fire TV: con el mando no hay pulsación larga. El nombre se elige con
        // las flechas y se cambia con OK.
        if (isTelevision()) {
            nameText.setOnClickListener { showRenameDialog() }
            findViewById<TextView>(R.id.rename_hint).setText(R.string.rename_hint_tv)
            nameText.requestFocus()
        }
        idle.setOnClickListener { if (controller.state == PlayerBridge.STATE_PAUSED) controller.togglePause() }

        // Sin este cerrojo, muchos móviles descartan el multicast (SSDP) para ahorrar batería.
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("PintaTV-ssdp").apply {
            setReferenceCounted(false)
            acquire()
        }

        startCore()
        onUiStateChanged()
        handler.post(refreshUrls)
    }

    /** true en Android TV y Fire TV (sin pantalla táctil, con mando). */
    private fun isTelevision(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        NativeCore.stop()            // primero el núcleo: deja de dar órdenes
        coreRunning = false
        playerView.player = null
        controller.release()
        multicastLock?.release()
        super.onDestroy()
    }

    // =========================================================================
    // Núcleo
    // =========================================================================
    private fun deviceName(): String =
        prefs.getString(KEY_NAME, null) ?: getString(R.string.default_name, Build.MODEL)

    /** Copia la página del control web (asset) a una carpeta que el núcleo pueda leer. */
    private fun prepareWebRoot(): String {
        val dir = File(filesDir, "web").apply { mkdirs() }
        assets.open("remote.html").use { input ->
            File(dir, "remote.html").outputStream().use { input.copyTo(it) }
        }
        return dir.absolutePath
    }

    private fun startCore() {
        val webRoot = runCatching { prepareWebRoot() }.getOrDefault(filesDir.absolutePath)
        coreRunning = NativeCore.start(
            deviceName(),
            prefs.getString(KEY_UUID, null)!!,
            DEFAULT_PORT,
            webRoot,
            BuildConfig.VERSION_NAME,
            controller
        )
        if (!coreRunning) {
            val msg = if (NativeCore.lastError() == NativeCore.ERROR_PORT) R.string.error_port else R.string.error_network
            errorText.setText(msg)
            errorText.visibility = View.VISIBLE
        }
        updateIdle()
    }

    private fun showRenameDialog() {
        val input = EditText(this).apply {
            setText(deviceName())
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(64))
            selectAll()
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.rename_title)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty() && name != deviceName()) {
                    prefs.edit().putString(KEY_NAME, name).apply()
                    NativeCore.stop()
                    startCore()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // =========================================================================
    // Interfaz
    // =========================================================================
    private fun updateIdle() {
        nameText.text = deviceName()
        val urls = if (coreRunning) NativeCore.remoteUrls() else emptyArray()
        urlTitle.text = if (!coreRunning) "" else getString(if (urls.isEmpty()) R.string.idle_no_network else R.string.idle_remote)
        urlText.text = urls.joinToString("\n")
    }

    @OptIn(UnstableApi::class)
    override fun onSubtitleScaleChanged(scale: Float) {
        playerView.subtitleView?.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * scale)
    }

    override fun onUiStateChanged() {
        val st = controller.state
        val active = st == PlayerBridge.STATE_LOADING || st == PlayerBridge.STATE_PLAYING ||
            st == PlayerBridge.STATE_PAUSED || st == PlayerBridge.STATE_ENDED
        val img = controller.image
        val showImage = active && img != null
        val showVideo = active && controller.hasVideo && !showImage

        imageView.setImageBitmap(if (showImage) img else null)
        imageView.visibility = if (showImage) View.VISIBLE else View.GONE
        playerView.visibility = if (showVideo) View.VISIBLE else View.INVISIBLE
        idle.visibility = if (showImage || showVideo) View.GONE else View.VISIBLE

        nowText.text = when (st) {
            PlayerBridge.STATE_LOADING -> getString(R.string.idle_loading)
            PlayerBridge.STATE_PLAYING -> if (controller.title.isNotEmpty()) getString(R.string.idle_now_playing, controller.title) else ""
            PlayerBridge.STATE_PAUSED -> if (controller.title.isNotEmpty()) getString(R.string.idle_paused, controller.title) else ""
            else -> ""
        }
        nowText.visibility = if (nowText.text.isEmpty()) View.GONE else View.VISIBLE

        if (st == PlayerBridge.STATE_ERROR) {
            errorText.text = getString(R.string.idle_error, controller.errorText)
            errorText.visibility = View.VISIBLE
        } else if (coreRunning) {
            errorText.visibility = View.GONE
        }

        // Pantalla completa (sin barras del sistema) mientras se muestra contenido.
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        if (showImage || showVideo) {
            insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            insets.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_UUID = "uuid"
        const val DEFAULT_PORT = 39520
    }
}
