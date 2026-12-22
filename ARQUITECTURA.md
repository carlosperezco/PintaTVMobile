# PintaTV Mobile — Arquitectura

Versión Android del receptor de DonatellaTech, para móviles y tabletas.
Paquete: `com.donatellatech.pintatvmobile`. Estado: **1.0.0**.

## Diseño

```
Kotlin (app)                                     C++ (libvtvandroid.so)
┌──────────────────────────────┐  NativeCore    ┌──────────────────────────────┐
│ MainActivity                 │ ─────────────► │ jni_bridge.cpp               │
│  · pantalla de espera        │  start/stop    │  · JniPlayer : vtv::IPlayer  │
│  · PlayerView / ImageView    │                │  · vtv::Core (el mismo de PC)│
│ PlayerController             │ ◄───────────── │     DLNA + control web       │
│  · ExoPlayer (Media3)        │  PlayerBridge  └──────────────────────────────┘
│  · imágenes (BitmapFactory)  │  load/play/...
└──────────────────────────────┘
```

- **El núcleo es el mismo que en PC**: DLNA, SSDP, control web, sesión. Viene del repositorio
  de PintaTV como submódulo de git (`external/PintaTV`); no se copia.
- **ExoPlayer (Media3)** reproduce vídeo y audio (MP4, MKV, WebM, HLS, DASH, RTSP…).
  Las imágenes se descargan y se muestran en un `ImageView`.
- **Hilos:** el núcleo llama a `PlayerBridge` desde su hilo. `PlayerController` solo
  encola el trabajo en el hilo principal, y la posición y la duración se leen de una
  copia que se actualiza cada 500 ms. Así nunca se bloquea el uno al otro.
- **MulticastLock:** sin él, muchos móviles descartan el multicast de SSDP y el TV no
  aparecería en la red.

## Pistas de audio y subtítulos
- Kotlin informa de las pistas al núcleo en JSON (`NativeCore.onPlayerTracks`), y el núcleo
  pide cambiarlas con `PlayerBridge.selectTrack(tipo, id)`. Identificador de pista = grupo × 100 + índice.
- Los subtítulos externos llegan en `load(..., subtitles)` y se añaden con `SubtitleConfiguration`.
- En el propio móvil, el reproductor muestra el botón de subtítulos; el audio se elige en el
  menú de ajustes del reproductor (si hay más de una pista).

## Abrir y compilar

1. Clonar con el núcleo: `git clone --recurse-submodules https://github.com/carlosperezco/PintaTVMobile.git`
   (o, en el espacio de trabajo local, basta con que exista `../PC/core`).
2. Android Studio → *Open* → la carpeta del proyecto.
3. Si pregunta por la JVM de Gradle, elegir **JVM 21** (Gradle 8.11.1 no funciona con Java 25).
   Si lo pide, instalar desde el SDK Manager: **NDK (Side by side)** y **CMake 3.22.1**.
4. Núcleo: Gradle usa, por orden, la propiedad `vtvCoreDir`, el submódulo `external/PintaTV/core`
   o la carpeta `../PC/core`.
5. *Run* en un móvil o tableta conectado por USB (o en un emulador, aunque en el emulador
   el descubrimiento DLNA no suele funcionar porque está en otra red).

### APK firmado
- Crear `keystore.properties` en la raíz (está en `.gitignore`):
  ```
  storeFile=C:/ruta/donatellatech-release.jks
  storePassword=...
  keyAlias=donatellatech
  keyPassword=...
  ```
- `gradlew assembleRelease` → `app/build/outputs/apk/release/PintaTVMobile-1.0.0-release.apk`.
- Sin `keystore.properties`, el APK de release sale sin firmar.
- La versión se cambia en un solo sitio: `appVersion` en `app/build.gradle.kts` (y `versionCode`).

## Probar

- Abrir la app en el móvil: muestra el nombre y la dirección del control web.
- Desde el PC: `python tools/test_dlna.py` (en la carpeta PC) o «Transmitir a dispositivo».
- Desde otro móvil: una app DLNA o el navegador con la dirección del control web.
- Mantener pulsado el nombre para cambiarlo.

## Qué guarda
- `name`: el nombre en la red, si el usuario lo cambia.
- `uuid`: un identificador aleatorio del aparato (lo exige UPnP para reconocerlo).

Nada más: ni historial, ni lo que se reproduce.

## Ajustes de la sesión
- Velocidad (`ExoPlayer.setPlaybackSpeed`) y tamaño de los subtítulos (`SubtitleView.setFractionalTextSize`).
  El retraso de subtítulos no se admite con ExoPlayer: el núcleo no lo ofrece (`capabilities()`).
- No se guardan.

## Limitaciones de esta versión

- El receptor funciona **mientras la app está abierta** (la pantalla se mantiene
  encendida). Más adelante se añadirá un servicio en primer plano para que siga
  recibiendo con la pantalla apagada (útil para música).
- Pendiente de probar el aviso de "acceso a la red local" de las versiones nuevas de
  Android: la app apunta a la API 35, que todavía no lo exige.

## Android TV y Fire TV (preparado, sin probar en un aparato real)
- Manifiesto: categoría `LEANBACK_LAUNCHER`, `android:banner="@drawable/tv_banner"` (320×180,
  `drawable-xhdpi`) y `uses-feature` de `touchscreen` y `leanback` con `required="false"`, para que la
  misma app se instale en móviles, tabletas y televisores.
- Con mando no hay pulsación larga: en TV (`FEATURE_LEANBACK` o sin pantalla táctil) el nombre recibe
  el foco, se marca con `focus_frame.xml` y se cambia con OK. El texto de ayuda cambia a `rename_hint_tv`.
- La reproducción se controla desde el transmisor o el mando web, igual que en el móvil.

## Icono

Tortuga cuyo caparazón es una pantalla. Se genera con `PC/tools/logo/gen.py`, de donde salen:
- `res/drawable/ic_launcher_foreground.xml` (icono adaptativo);
- los PNG de `mipmap-*`;
- `store/icon-512.png` (para Google Play).

## Licencias

| Biblioteca | Uso | Licencia |
|---|---|---|
| AndroidX Core | Utilidades | Apache 2.0 |
| AndroidX Media3 (ExoPlayer, UI, HLS, DASH, RTSP) | Reproducción | Apache 2.0 |
| vtvcore (este proyecto) | Núcleo | MIT |
