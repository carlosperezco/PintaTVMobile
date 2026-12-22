package com.donatellatech.pintatvmobile

/**
 * Acceso al núcleo C++ (libvtvandroid.so).
 *
 * Todas las funciones se llaman desde el hilo principal.
 */
object NativeCore {
    init {
        System.loadLibrary("vtvandroid")
    }

    const val ERROR_NONE = 0
    const val ERROR_NETWORK = 1
    const val ERROR_PORT = 2

    /** Arranca el receptor. Devuelve false si falla (ver [lastError]). */
    external fun start(name: String, uuid: String, port: Int, webRoot: String, version: String, player: PlayerBridge): Boolean

    external fun stop()

    /** Direcciones del control web ("http://192.168.1.20:39520/"). */
    external fun remoteUrls(): Array<String>

    external fun lastError(): Int

    /** Avisos del reproductor hacia el núcleo (estados de [PlayerBridge]). */
    external fun onPlayerState(state: Int, error: String)

    external fun onPlayerVolume(volume: Int, muted: Boolean)

    /** Lista de pistas en JSON: [{"type":"audio","id":1,"lang":"spa","title":"","codec":"","selected":true}, ...] */
    external fun onPlayerTracks(json: String)
}
