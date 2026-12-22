# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/); versionado semántico.

## [1.0.0] — 2026-12-22
- Captura de pantalla en `screenshots/` y en los README.
- Primera versión pública con el nombre **PintaTV Mobile** (paquete `com.donatellatech.pintatvmobile`).
- El núcleo se toma del submódulo `external/PintaTV` (o de `../PC/core`).
- Firma de la versión release con `keystore.properties` (fuera de git); APK `PintaTVMobile-X.Y.Z-release.apk`.
- README en inglés, español e italiano.
- Preparado para televisores Android (sin probar todavía en un aparato real): aparece en el lanzador de
  la TV (banner propio), no exige pantalla táctil y el nombre se cambia con el mando (flechas + OK).

### 0.0.1 — desarrollo (resumen del trabajo previo)
- Receptor UPnP AV / DLNA (MediaRenderer) con el núcleo de PC compilado con el NDK.
- Reproducción con ExoPlayer (Media3): vídeo, audio, HLS, DASH, RTSP; imágenes.
- Pistas de audio y subtítulos, subtítulos externos.
- Control web desde el navegador.
- Velocidad y tamaño de los subtítulos.
- Interfaz en español, inglés e italiano.
