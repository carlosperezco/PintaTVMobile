<p align="center"><img src="store/icon-512.png" width="128" alt="Logo di PintaTV Mobile"></p>

# PintaTV Mobile

**Trasforma un telefono, un tablet Android o un Fire TV in un televisore che riceve video,
musica e immagini dalla rete locale.** PintaTV Mobile è un *media renderer* compatibile con
UPnP AV / DLNA, con telecomando dal browser. Fa parte di [DonatellaTech](https://donatellatech.com/).

[English](README.md) · [Español](README.es.md) · Sito: <https://donatellatech.com/PintaMobile/>

---

## Cosa fa

- Si presenta in rete come un televisore: PintaCast (PC o Android), VLC, media server e altre app
  UPnP/DLNA possono inviargli contenuti.
- Riproduce video, musica, immagini e flussi di rete (HLS, DASH, RTSP) con ExoPlayer (Media3),
  usando i decodificatori del dispositivo.
- **Telecomando web** da qualsiasi browser: riproduci/pausa, avanzamento, volume, tracce audio e
  sottotitoli, dimensione dei sottotitoli, velocità, spegnimento programmato e coda del trasmettitore.
- Con PintaCast: coda condivisa, *fine del contenuto* reale e scelta delle tracce.
- Interfaccia in italiano, inglese e spagnolo.

<p align="center"><img src="screenshots/pintatvmobile.png" width="300" alt="PintaTV Mobile pronto a ricevere contenuti"></p>

## Download

L'APK firmato è nella pagina [Releases](https://github.com/carlosperezco/PintaTVMobile/releases/latest)
(`PintaTVMobile-X.Y.Z-release.apk`). Android 7.0 o successivo. Per installarlo, consenti al browser o
al gestore di file di *installare app sconosciute* quando Android lo chiede.

**Fire TV** (provato con Fire OS; i modelli con Vega OS non installano APK): installa l'app gratuita
*Downloader*, consentila in *Impostazioni → La mia Fire TV → Opzioni sviluppatore → Installa app
sconosciute* e apri in essa il link dell'APK dalla pagina Releases. PintaTV Mobile compare in
*App e canali*; il nome si cambia selezionandolo con il telecomando e premendo OK.

## Privacy: il minimo indispensabile

Nessun account, cloud, telemetria o pubblicità. Comunica solo con i dispositivi della rete locale e
**non salva playlist, cronologia né nulla di ciò che si riproduce**. Conserva due dati: il nome in
rete (se lo cambi) e un identificativo casuale del dispositivo richiesto da UPnP.

Permessi: accesso alla rete e multicast Wi-Fi (per essere trovato dai trasmettitori nella rete locale).

## Compilare

```bash
git clone --recurse-submodules https://github.com/carlosperezco/PintaTVMobile.git
```

Apri la cartella in Android Studio (JVM di Gradle 21, NDK e CMake 3.22.1) ed eseguila. Il nucleo C++
condiviso proviene dal repository [PintaTV](https://github.com/carlosperezco/PintaTV) come submodule
git in `external/PintaTV`. APK firmato: vedi [ARQUITECTURA.md](ARQUITECTURA.md) (in spagnolo).

Il prefisso interno `vtv` (`vtvcore`, `vtv::`) deriva dal nome di lavoro del progetto, *VirtualTV*.

*DLNA® è un marchio della Digital Living Network Alliance. PintaTV Mobile non è certificato DLNA; è
compatibile con dispositivi UPnP AV / DLNA.*

## Il nome

*Pinta* rende omaggio a *Chelonoidis abingdonii*, la tartaruga gigante dell'isola Pinta, nelle Galápagos.

## Licenza

[MIT](LICENSE) — Copyright (c) 2026 Carlos N. Perez-Montenegro (DonatellaTech).
Librerie di terze parti: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Errori e suggerimenti: [issues](https://github.com/carlosperezco/PintaTVMobile/issues) ·
contatto: contacto@donatellatech.com
