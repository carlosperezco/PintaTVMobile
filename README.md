<p align="center"><img src="store/icon-512.png" width="128" alt="PintaTV Mobile logo"></p>

# PintaTV Mobile

**Turn an Android phone, tablet or Fire TV into a TV that receives videos, music and pictures
from your local network.** PintaTV Mobile is a UPnP AV / DLNA-compatible *media renderer* with a
browser remote control. It is part of [DonatellaTech](https://donatellatech.com/).

[Español](README.es.md) · [Italiano](README.it.md) · Website: <https://donatellatech.com/PintaMobile/>

---

## What it does

- Appears on the network as a TV: PintaCast (PC or Android), VLC, media servers and other
  UPnP/DLNA apps can send media to it.
- Plays video, music, pictures and network streams (HLS, DASH, RTSP) with ExoPlayer (Media3),
  using the device's own decoders.
- **Web remote** from any browser: play/pause, seek, volume, audio and subtitle tracks,
  subtitle size, speed, sleep timer and the sender's queue.
- With PintaCast: shared queue, real *end of media*, track selection.
- Interface in English, Spanish and Italian.

<p align="center"><img src="screenshots/pintatvmobile.png" width="300" alt="PintaTV Mobile ready to receive content"></p>

## Download

The signed APK is on the [Releases](https://github.com/carlosperezco/PintaTVMobile/releases/latest)
page (`PintaTVMobile-X.Y.Z-release.apk`). Android 7.0 or later. To install it, allow your browser
or file manager to *install unknown apps* when Android asks.

**Fire TV** (tested on Fire OS; models with Vega OS cannot install APKs): install the free *Downloader*
app, allow it under *Settings → My Fire TV → Developer options → Install unknown apps*, and open the
APK link from the Releases page in it. PintaTV Mobile appears in *Apps & channels*; change its name by
selecting it with the remote and pressing OK.

## Privacy: the minimum indispensable

No accounts, no cloud, no telemetry, no ads. It only talks to devices on your local network and
**does not store playlists, history or anything about what you play**. It keeps two values: the
network name (if you change it) and a random device identifier required by UPnP.

Permissions: network access and Wi-Fi multicast (to be found by senders on the local network).

## Build

```bash
git clone --recurse-submodules https://github.com/carlosperezco/PintaTVMobile.git
```

Open the folder in Android Studio (Gradle JVM 21, NDK and CMake 3.22.1) and run it. The shared C++
core comes from the [PintaTV](https://github.com/carlosperezco/PintaTV) repository as a git
submodule in `external/PintaTV`. Signed builds: see [ARQUITECTURA.md](ARQUITECTURA.md) (Spanish).

The internal prefix `vtv` (`vtvcore`, `vtv::`) comes from the project's working name, *VirtualTV*.

*DLNA® is a trademark of the Digital Living Network Alliance. PintaTV Mobile is not DLNA-certified;
it is compatible with UPnP AV / DLNA devices.*

## The name

*Pinta* honours *Chelonoidis abingdonii*, the Pinta Island giant tortoise of the Galápagos.

## License

[MIT](LICENSE) — Copyright (c) 2026 Carlos N. Perez-Montenegro (DonatellaTech).
Third-party libraries: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Bugs and suggestions: [issues](https://github.com/carlosperezco/PintaTVMobile/issues) ·
contact: contacto@donatellatech.com
