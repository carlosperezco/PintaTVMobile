<p align="center"><img src="store/icon-512.png" width="128" alt="Logo de PintaTV Mobile"></p>

# PintaTV Mobile

**Convierte un móvil, una tableta Android o un Fire TV en un televisor que recibe vídeos,
música e imágenes de la red local.** PintaTV Mobile es un *receptor multimedia* compatible con
UPnP AV / DLNA, con mando desde el navegador. Forma parte de [DonatellaTech](https://donatellatech.com/).

[English](README.md) · [Italiano](README.it.md) · Página: <https://donatellatech.com/PintaMobile/>

---

## Qué hace

- Aparece en la red como un televisor: PintaCast (PC o Android), VLC, servidores multimedia y otras
  aplicaciones UPnP/DLNA pueden enviarle contenido.
- Reproduce vídeo, música, imágenes y emisiones de red (HLS, DASH, RTSP) con ExoPlayer (Media3),
  usando los decodificadores del propio aparato.
- **Mando web** desde cualquier navegador: reproducir/pausa, avance, volumen, pistas de audio y
  subtítulos, tamaño de subtítulos, velocidad, apagado programado y la cola del transmisor.
- Con PintaCast: cola compartida, *fin del contenido* real y elección de pistas.
- Interfaz en español, inglés e italiano.

<p align="center"><img src="screenshots/pintatvmobile.png" width="300" alt="PintaTV Mobile listo para recibir contenido"></p>

## Descarga

El APK firmado está en la página de [Releases](https://github.com/carlosperezco/PintaTVMobile/releases/latest)
(`PintaTVMobile-X.Y.Z-release.apk`). Android 7.0 o posterior. Para instalarlo, permita al navegador o
al gestor de archivos *instalar aplicaciones desconocidas* cuando Android lo pida.

**Fire TV** (probado con Fire OS; los modelos con Vega OS no instalan APK): instale la app gratuita
*Downloader*, permítala en *Configuración → Mi Fire TV → Opciones para desarrolladores → Instalar apps
desconocidas* y abra en ella el enlace del APK de la página de Releases. PintaTV Mobile aparece en
*Apps y canales*; el nombre se cambia eligiéndolo con el mando y pulsando OK.

## Privacidad: lo mínimo indispensable

Sin cuentas, nube, telemetría ni publicidad. Solo se comunica con aparatos de su red local y **no
guarda listas, historial ni nada sobre lo que se reproduce**. Conserva dos datos: el nombre en la
red (si usted lo cambia) y un identificador aleatorio del aparato que exige UPnP.

Permisos: acceso a la red y multidifusión Wi-Fi (para que los transmisores lo encuentren en la red local).

## Compilar

```bash
git clone --recurse-submodules https://github.com/carlosperezco/PintaTVMobile.git
```

Abra la carpeta en Android Studio (JVM de Gradle 21, NDK y CMake 3.22.1) y ejecútela. El núcleo C++
compartido viene del repositorio [PintaTV](https://github.com/carlosperezco/PintaTV) como submódulo de
git en `external/PintaTV`. APK firmado: ver [ARQUITECTURA.md](ARQUITECTURA.md).

El prefijo interno `vtv` (`vtvcore`, `vtv::`) viene del nombre de trabajo del proyecto, *VirtualTV*.

*DLNA® es una marca de la Digital Living Network Alliance. PintaTV Mobile no está certificado por
DLNA; es compatible con dispositivos UPnP AV / DLNA.*

## El nombre

*Pinta* rinde homenaje a *Chelonoidis abingdonii*, la tortuga gigante de la isla Pinta, en Galápagos.

## Licencia

[MIT](LICENSE) — Copyright (c) 2026 Carlos N. Perez-Montenegro (DonatellaTech).
Bibliotecas de terceros: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Errores y sugerencias: [issues](https://github.com/carlosperezco/PintaTVMobile/issues) ·
contacto: contacto@donatellatech.com
