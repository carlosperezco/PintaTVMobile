# Third-party notices

The code in this repository is MIT licensed ([LICENSE](LICENSE)). The shared core (`vtvcore`,
from the [PintaTV](https://github.com/carlosperezco/PintaTV) repository as a git submodule) is
part of the project and also MIT.

The compiled app uses, unmodified:

| Library | Used for | License | Source |
|---|---|---|---|
| AndroidX Core | Utilities | Apache 2.0 | https://android.googlesource.com/platform/frameworks/support |
| AndroidX Media3 (ExoPlayer, UI, HLS, DASH, RTSP) | Playback | Apache 2.0 | https://github.com/androidx/media |
| Guava (dependency of Media3) | Utilities | Apache 2.0 | https://github.com/google/guava |

Media decoding is done by Android's own codecs (MediaCodec), provided by the device. The app
contains no decoders of its own.

**Trademarks.** DLNA® is a trademark of the Digital Living Network Alliance. PintaTV Mobile is
not DLNA-certified; it is compatible with UPnP AV / DLNA devices.

**Specifications** (public documents, implemented from scratch): UPnP Device Architecture;
UPnP AV MediaRenderer, AVTransport:1, RenderingControl:1, ConnectionManager:1; DIDL-Lite;
IETF RFC 6455 (WebSocket); NIST FIPS 180-4 (SHA-1).

**Logo and icons:** original work for the project, MIT licensed.
