package com.donatellatech.pintatvmobile

import androidx.annotation.Keep

/**
 * Reproductor visto desde el núcleo C++ (equivale a vtv::IPlayer).
 *
 * IMPORTANTE: el núcleo llama a estos métodos desde SU hilo. Las implementaciones
 * deben limitarse a encolar el trabajo en el hilo principal (Handler.post) y no
 * pueden llamar de vuelta a [NativeCore] de forma síncrona.
 *
 * Los nombres y firmas deben coincidir con jni_bridge.cpp.
 */
@Keep
interface PlayerBridge {
    fun load(uri: String, title: String, mime: String, kind: Int, autoplay: Boolean, subtitles: Array<String>)
    fun play()
    fun pause()
    fun stop()
    fun seek(seconds: Double)
    fun setVolume(volume: Int)
    fun setMute(muted: Boolean)
    fun position(): Double
    fun duration(): Double

    /** type: [TRACK_AUDIO] o [TRACK_SUBTITLE]; id = -1 desactiva los subtítulos. */
    fun selectTrack(type: Int, id: Int)

    /** Velocidad de reproducción (1.0 = normal). No se guarda. */
    fun setSpeed(speed: Double)

    /** Tamaño de los subtítulos (1.0 = normal). No se guarda. */
    fun setSubtitleScale(scale: Double)

    companion object {
        // Mismo orden que vtv::PlayState
        const val STATE_IDLE = 0
        const val STATE_LOADING = 1
        const val STATE_PLAYING = 2
        const val STATE_PAUSED = 3
        const val STATE_STOPPED = 4
        const val STATE_ENDED = 5
        const val STATE_ERROR = 6

        // Mismo orden que vtv::MediaKind
        const val KIND_UNKNOWN = 0
        const val KIND_VIDEO = 1
        const val KIND_AUDIO = 2
        const val KIND_IMAGE = 3

        // Mismo orden que vtv::TrackInfo::Type
        const val TRACK_AUDIO = 0
        const val TRACK_SUBTITLE = 1
    }
}
