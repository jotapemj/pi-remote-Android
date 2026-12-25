<h1 align="center">pi remote for Android</h1>

<p align="center">
  <a href="https://github.com/jotapemj/pi-remote-Android/releases/latest"><img alt="Download latest" src="https://img.shields.io/github/v/release/jotapemj/pi-remote-Android?label=Download%20latest&logo=github&color=d97757"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin 2.2" src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white">
  <a href="https://github.com/jotapemj/pi-remote"><img alt="Bridge: pi remote" src="https://img.shields.io/badge/bridge-pi%20remote-555555"></a>
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-blue"></a>
</p>

A native Android client for [pi remote](https://github.com/jotapemj/pi-remote),
the bridge that drives the [pi coding agent](https://pi.dev) from your phone.
Kotlin and Jetpack Compose, no WebView: it speaks the bridge's own WebSocket
and REST protocol and aims for full parity with the web client.

> [!NOTE]
> The app is **in active development**. The bridge is the source of truth,
> so the app follows its features and needs a recent bridge (0.139 or later)
> for all of them to work. Older bridges answer the newer calls with an
> error, which the app shows as such.

> [!CAUTION]
> The app is only as safe as the bridge it connects to. Whoever holds the
> token can run commands on the PC. Keep the bridge **inside your tailnet**
> and read the bridge's [Security](https://github.com/jotapemj/pi-remote#security)
> section before leaving it running.

## Why a native app

The web client works on any phone, but a browser tab is a poor host for a
long-running agent:

- **The page freezes in the background.** Android suspends hidden tabs and
  the socket dies. The app keeps the link only while a turn runs, in a
  foreground service, and lets it go as soon as the turn ends. There is no
  permanent connection and no persistent icon.
- **Questions reach you outside the app.** A permission dialog or a
  yes/no question from the agent arrives as a notification with its answers
  as actions, so a blocked turn can be released from the lock screen.
- **No flicker on return.** A reconnect merges the bridge's snapshot into
  what is already drawn instead of repainting the chat.
- **It uses the system.** Read-aloud replies get media controls, attachments
  use the camera, and the app follows the back gesture and per-app language.

## Install

Download the APK from the [latest release](https://github.com/jotapemj/pi-remote-Android/releases/latest)
and open it on the phone. Android asks once to allow installs from that
source.

The app needs:

- Android 8.0 (API 26) or later.
- A running [pi remote](https://github.com/jotapemj/pi-remote) bridge on the
  PC, reachable from the phone (Tailscale is the intended route).

## Connect

The first launch asks how to reach the bridge:

- **Scan the QR code.** On the PC, open the web client and go to
  **Settings → Connect device**. Scan the code; the PC shows the device and a
  four-digit check code, and the phone receives the token only after the PC
  approves it. The QR code never carries the token. **Help**, below the scan
  button, plays a short animation of where the code is on the PC.
- **Enter it by hand.** The address (`100.x.y.z:8770`, a `*.ts.net` name, or
  a full URL) and the token printed by the bridge at startup.

The token is stored encrypted (AES-GCM, with a key held in the Android
Keystore) and is excluded from backups. Signing out removes it.

Plain HTTP is allowed on purpose: the bridge is reached over the tailnet,
which already encrypts the traffic, and it does not serve HTTPS on its own.

## Features

The app does everything the web client does, rebuilt with native
components.

- The chat streams replies and renders Markdown with code blocks, tables
  (one card per row when they do not fit the screen), images and files sent
  by the agent, tool runs folded into one line each, reasoning, token counts
  and suggested replies.
- In smooth mode the text flows in at the pace the model writes it, a few
  words fading in at the front, and the reasoning does the same. The chat
  grows line by line with the reveal and follows it unless it is scrolled
  by hand; the copy buttons and suggestions wait until the text is shown.
  Tables and drawings still arriving show as placeholder bars, never raw
  source.
- A sent message flies from the box to the top of the chat, the keyboard
  closes, and the reply fills the space below it.
- With *Visuals* on in Functions (bridge 0.143 or later), the agent can draw
  layouts and diagrams as SVG and the chat shows them as drawings. Each one
  goes through the same allow list as the web client before it is painted,
  and its copy button gives the source or a PNG of the drawing.
- Permission cards cover the `select`, `confirm`, `input` and `editor`
  dialogs, the plain-words explanation of the pending command, and
  multi-question `ask_user` cards.
- The composer takes commands (`/`), macros, image and file attachments,
  the camera and paste, and queues messages while the agent works. Uploads
  show their progress on the tile, and sending waits until they finish.
- The side rail lists recents, chats and projects, with search, trash, the
  folder picker (with *create folder*), worktrees, the session tree and
  forks.
- Project-less chats and incognito chats follow the same rules as the web
  client.
- The task sheet, the git changes list with diffs and the project file
  browser (text, image and PDF viewers) cover background work and files.
- With bridge 0.144 or later, a model whose server does not answer shows a
  coral warning before its name, and sending waits until it is back
  (commands still go, so the model can be changed). The model and provider
  pickers mark the ones that do not answer and ask before picking one.
- With *Scheduled tasks* on in Functions (bridge 0.146 or later), the rail
  lists tasks that run a prompt once, every few hours, daily, weekly or
  monthly. Each task keeps its history with the result, the denied tools
  (one tap allows them for that task) and a link to the session. When a run
  ends with the app in the background, a notification opens the task.
- Settings hold the model, reasoning, context, providers, instructions, the
  pi.dev package store, Functions and appearance (four theme families, light
  or dark, four fonts and the text size). The app speaks six languages
  (English, Spanish, German, French, Portuguese and Chinese).
- The bridge's voice engine reads replies aloud, with the phone's media
  controls on the lock screen and in the notification.
- With bridge 0.147 or later, the mic in the composer dictates. Words show
  up live while you speak, over a level wave; tap to record and stop, or
  hold and let go to send (slide onto the cross to drop it). Speech is
  transcribed by the bridge, on the PC (faster-whisper, downloaded from
  Settings) or on an external OpenAI compatible server.

The bridge's README describes each feature in detail; the behaviour here is
the same unless noted.

## Build from source

Android Studio (any recent stable) opens the project as is. From a terminal,
with `JAVA_HOME` pointing at a JDK 17 or later (Android Studio's bundled JBR
works):

```bash
./gradlew :app:assembleDebug     # debug APK in app/build/outputs/apk/debug
./gradlew test                   # unit tests of every module
```

The project builds with AGP 9, Gradle 9, Kotlin 2.2 and Compose BOM 2026.02,
against compile and target SDK 36 with min SDK 26.

### Layout

| Module | What it holds |
|---|---|
| `core:protocol` | Messages, transcript items, state, the reducer that merges snapshots, and the WebSocket link (reconnect, ping on return, RPC by name) |
| `core:markdown` | The Markdown parser used by the chat |
| `core:logic` | Pure logic ported from the web client: the command explainer, tool-run labels, paths, background tasks |
| `app` | The Compose UI, the foreground service, notifications and media session |

The three `core` modules are plain JVM code with no Android dependency, so
their tests run in seconds; the protocol tests drive the link against a
mock server.

## License

MIT. See [LICENSE](LICENSE).

The app bundles these third-party components. Jetpack (AndroidX, Compose,
CameraX, Media3) and the Kotlin libraries, OkHttp, Coil, AndroidSVG, ZXing
and Material Icons are under Apache-2.0. IBM Plex Mono, Plus Jakarta Sans,
Inter and Source Serif 4 are under OFL-1.1, with their licences in
`app/src/main/assets/licenses`.
