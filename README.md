# Pocket Mic Studio

Free, offline Android microphone and experimental feedback protection, evolving into a digital audio mixer and karaoke studio.

**Current baseline: v1.1.0 (experimental).** Android 8.0+, target API 35. Physical-device feedback protection is not validated; feedback and Bluetooth latency remain known limitations. Start with low speaker volume and keep the phone away from the speaker. Stop immediately if squealing occurs.

## Available now

- Phone microphone routed to a selected Bluetooth media speaker.
- Route verification, microphone gain and live level meter.
- High-pass filtering, noise gate, peak limiting and heuristic feedback attenuation / emergency stop.
- Offline operation; no internet permission or audio recording.

## Architecture

```mermaid
flowchart LR
  A[Phone microphone] --> B[AudioRecord]
  B --> C[Feedback guard and gain]
  C --> D[AudioTrack]
  D --> E[Bluetooth speaker]
  E -. Acoustic feedback .-> A
  F[Route and focus checks] --> D
```

Future mixer, echo cancellation and karaoke modules are planned, not implemented. See [roadmap](ROADMAP.md) and [baseline details](docs/v1.1-baseline.md).

## Build

On Linux x86_64 with Java 17+, curl, unzip, zip and coreutils, run `bash build.sh`. The script downloads checksum-pinned SDK tools, runs Java tests, builds and verifies a locally signed APK. CI artifacts use disposable development keys and may not install over existing releases. Never publish private signing keys. See [privacy](PRIVACY.md) and [contributing](CONTRIBUTING.md).

## Licence

Apache-2.0. No bundled commercial music or lyrics.
