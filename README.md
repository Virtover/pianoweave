<p align="center">
  <img src="screenshots/app_icon.png" width="112" alt="Piano Weave icon" />
</p>

<h1 align="center">Piano Weave</h1>

<p align="center">
  <b>Learn piano from the songs you love.</b><br>
  Piano Weave turns songs from online videos into MIDI, the piano alone or the whole song with every instrument, and lets you practice them on an interactive falling-notes piano roll.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Google%20Play-Coming%20soon-34A853?style=for-the-badge&logo=googleplay&logoColor=white"
       alt="Coming soon to Google Play" height="36" />
  &nbsp;
  <a href="https://github.com/Virtover/pianoweave/releases/latest"><img src="https://img.shields.io/badge/Download-APK-2EA043?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK" height="36" /></a>
  &nbsp;
  <a href="https://discord.gg/apuqsu5Z7A"><img src="https://img.shields.io/badge/Join%20the%20Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Join the Discord" height="36" /></a>
  <!-- Ko-fi support is paused for now.
  &nbsp;
  <a href="https://ko-fi.com/Y3G527Q9PN"><img src="https://img.shields.io/badge/Support%20on%20Ko--fi-29ABE0?style=for-the-badge&logo=ko-fi&logoColor=white" alt="Support on Ko-fi" height="36" /></a> -->
</p>

<p align="center">
  <a href="#features">Features</a> •
  <a href="#screenshots">Screenshots</a> •
  <a href="#build-from-source">Build from source</a> •
  <a href="#project-structure">Project structure</a> •
  <a href="#license">License</a> •
  <a href="COMMERCIAL.MD">Commercial use</a>
</p>

## Features

* **AI transcription, Piano:** For piano pieces, or to take just the piano out of a full song. Works from a video link (such as YouTube), an audio/video file or a microphone recording.
* **AI transcription, Ensemble:** Transcribes the whole song, not just the piano. For a full song with other instruments: two-hand piano versions at the difficulty you choose (Full, Advanced, Intermediate, Easy, Beginner), plus the raw multi-track with each instrument on its own track.
* **Interactive piano roll:** Falling notes with A/B looping, speed control and transposition.
* **Wait mode:** Pauses at each note until you play it. It listens to your acoustic piano through the microphone, or to a MIDI keyboard, with the rest of the song playing along.
* **Voice commands:** Practice hands-free. Say a command on its own (play, pause, wait, loop, full screen, loop start / loop end, again, back, forward, slower, faster, normal), or a few in a row ("full screen, play"), and "undo" to take one back. For noisy rooms it can listen only to what starts with "Selah" ("Selah, full screen wait"). Recognized on the device with Vosk; the 40 MB model downloads the first time it is turned on.
* **MIDI keyboards:** USB and virtual MIDI keyboards connect automatically; Bluetooth LE MIDI keyboards are found and connected on the MIDI & Bluetooth page and reconnect on their own afterwards. Their notes play through the app's piano sound, which can be turned off for keyboards with their own speakers. The phone can also act as a Bluetooth MIDI device, so a computer (a DAW, or a web page in Chrome or Edge) can connect to it and exchange notes with the app.
* **Grand piano sound:** FluidSynth with a bundled SoundFont for a rich, realistic piano.
* **Cloud sync:** Back up and sync your song library with Google Drive.
* **Made for any screen:** Portrait and landscape layouts, and many color themes.

## Screenshots

<table>
  <tr>
    <td width="50%" align="center">
      <img src="screenshots/landscape_01_hero.png" width="100%" alt="Piano Weave" /><br>
      <sub><b>&nbsp;</b></sub>
    </td>
    <td width="50%" align="center">
      <img src="screenshots/landscape_03_wait_mode.png" width="100%" alt="Wait mode" /><br>
      <sub><b>Wait mode</b></sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="screenshots/landscape_02_transcribe.png" width="100%" alt="AI transcription" /><br>
      <sub><b>AI transcription</b></sub>
    </td>
    <td width="50%" align="center">
      <img src="screenshots/landscape_04_practice.png" width="100%" alt="Practice" /><br>
      <sub><b>Practice</b></sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="screenshots/landscape_05_library.png" width="100%" alt="MIDI library" /><br>
      <sub><b>MIDI library</b></sub>
    </td>
    <td width="50%" align="center">
      <img src="screenshots/landscape_07_voice.png" width="100%" alt="Voice commands" /><br>
      <sub><b>Voice commands</b></sub>
    </td>
  </tr>
</table>

## Build from source

### Requirements

* Android Studio (latest stable) or the Android command-line tools
* JDK 17+
* Android SDK Platform 37
* Android NDK `30.0.16248370` (pinned in `app/build.gradle.kts`)
* CMake `3.22.1`

Android Studio installs the SDK, NDK and CMake on demand. From the command line (Windows):

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-37" "ndk;30.0.16248370" "cmake;3.22.1"
```

### Transcription server

Transcription runs on the [Piano Transcription Server](https://github.com/Virtover/piano-transcription-server), hosted locally or on a server. It is chosen in the app's server settings.

<p align="center">
  <img src="screenshots/landscape_06_server.png" width="70%" alt="Server settings" /><br>
  <sub><b>Server settings</b></sub>
</p>

The official server is the only server that ever receives the user's Google token. Custom servers chosen in the
app are always used anonymously and without in-app purchases.

### Configuration

1. Copy `app/src/main/assets/config/config.example.txt` to `app/src/main/assets/config/config.txt`.
2. Set your `DEFAULT_API_BASE_URL` in the config file (e.g., `http://10.0.2.2:8000/` for a local emulator).
3. Set `WEB_CLIENT_ID` to your Google OAuth "Web application" client ID, and optionally `DISCORD_URL` to show a Discord button in app settings.
4. `BILLING_PROVIDER` chooses how the build sells credits and plans: `google_play` (the default) or `stripe`. It is
   read when the app is built, and only that provider's code is in the package. `./gradlew assembleDebug
   -PbillingProvider=stripe` overrides it for one build. Stripe builds are named `app-stripe-…` and must never be
   uploaded to Google Play.
5. `UPDATE_SOURCE` chooses where the build finds new versions: `google_play` (the default; Play in-app updates) or
   `github`, which needs `UPDATE_REPOSITORY=owner/repo` (e.g. `Virtover/pianoweave`). A `github` build reads that
   repository's latest release at most every 6 hours, offers the asset `pianoweave-<billing>-<versionCode>.apk`
   for its billing provider when it is newer, and installs it after checking it is signed like the installed app
   (Android asks the user to confirm, and to allow installing apps the first time). `-PupdateSource=github
   -PupdateRepository=owner/repo` override them for one build. Such builds are named `app-github-…`, hold the
   `REQUEST_INSTALL_PACKAGES` permission and must never be uploaded to Google Play; a release build of either
   source fails if it holds the other's code. `scripts/release-apk.sh <google_play|stripe> [github] [owner/repo]`
   builds a signed release with the asset's name in `build/release-assets/` and prints the `gh release create`
   command to publish it.

### Build

Open the project in Android Studio and build the `:app` module, or build a debug APK from the command line:

```bash
./gradlew assembleDebug      # Windows: .\gradlew assembleDebug
```

Debug builds do not need a keystore. They are signed with the default Android debug key.

> [!NOTE]
> Self-built apps cannot make purchases on the official Piano Weave server. Google Play Billing only works for the
> official app installed from Google Play, and the official server's sign-in only accepts apps signed with the official
> key, which Stripe purchases need too. Transcription through your own server does not need purchases and works normally.

All dependencies resolve from Maven Central, Google Maven, and the bundled `local-maven/` folder (see [Third-party software](#third-party-software)). No extra steps are required after cloning.

<details>
<summary><b>Release build</b></summary>

<br>

Release builds are signed with a dedicated upload keystore for Google Play. If `keystore.properties` is missing (for example, on a fresh clone), release signing is skipped and only debug builds are available.

Create a local `keystore.properties` file in the project root:

```properties
storeFile=C:/Users/YourName/.android/pianoweave-upload.jks
storePassword=YOUR_KEYSTORE_PASSWORD
keyAlias=pianoweave
keyPassword=YOUR_KEY_PASSWORD
```

The keystore itself should be stored outside the repository. Keep both the keystore and its passwords secure and backed up.

The release build uses the `release` signing configuration defined in `app/build.gradle.kts`.

To generate a signed Android App Bundle for Google Play:

```bash
./gradlew bundleRelease      # Windows: .\gradlew bundleRelease
```

The resulting bundle is located at `app/build/outputs/bundle/release/app-release.aab`. Every release build checks that
the package holds only its own billing provider and update source (`checkReleaseApkBilling`, `checkReleaseBundleBilling`,
`checkReleaseApkUpdates`, `checkReleaseBundleUpdates`).

**Publish a GitHub release** (for builds outside Google Play, which update themselves from it): raise `versionCode` in
`app/build.gradle.kts`, then build the Stripe APK and publish it with the [GitHub CLI](https://cli.github.com/) as a
normal release (apps ignore pre-releases):

```bash
scripts/release-apk.sh stripe github Virtover/pianoweave
gh release create v<versionCode> --repo Virtover/pianoweave --title "Piano Weave <versionName> (<versionCode>)" \
  --notes "What changed" build/release-assets/pianoweave-stripe-<versionCode>.apk
```

`scripts/release-apk.sh` is a bash script; in PowerShell run it as
`& "C:\Program Files\Git\bin\bash.exe" scripts/release-apk.sh stripe github Virtover/pianoweave`.

Keep the upload keystore safe. It is required for future release uploads to Google Play.

</details>

<details>
<summary><b>Account deletion page</b></summary>

<br>

`docs/delete_account.html` (served by GitHub Pages) lets users delete their server account and their Drive cloud library.
The production server URL and the Web client ID are set in `docs/config.js`.
Keep them in sync with `DEFAULT_API_BASE_URL` and `WEB_CLIENT_ID` in a release `config.txt`.

For the page to work:

* the Web client must list `https://virtover.github.io` under **Authorized JavaScript origins** and be in the same
  Google Cloud project as the Android client (Drive's app folder is per project);
* its client ID must be in the server's `GOOGLE_OAUTH_CLIENT_IDS`;
* the server must allow CORS requests from `https://virtover.github.io` (`DELETE /api/account` with an `Authorization` header).

</details>

### iPhone and iPad (iOS)

The iOS app is in `iosApp/` and shares the `shared` module (Kotlin Multiplatform, Compose Multiplatform) with
Android: MIDI reading, difficulty levels, sheet music, the falling notes, the keyboard and the themes. So far it plays
MIDI files: a library (also shown in the Files app), files added from Files, AirDrop or Mail, the falling notes over a
keyboard you can play, the same grand piano SoundFont, speed, the timeline and the difficulty levels of songs from the
Android app's library. Sign-in, transcription and sheet music come next.

It is built on a Mac with:

* **Xcode** 26 or newer, opened once (it installs its command line tools);
* **Android Studio** (or a JDK 17+ and the Android SDK): Gradle builds the Kotlin framework, and the shared module's
  Android half needs the SDK. Open the project in Android Studio once, which writes `local.properties`.

```bash
git clone https://github.com/Virtover/pianoweave.git && cd pianoweave
./gradlew :shared:compileKotlinIosSimulatorArm64   # the first run downloads Kotlin/Native; a check that the Mac is ready
open iosApp/iosApp.xcodeproj
```

In Xcode choose an iPhone simulator and press Run: the **Compile Kotlin Framework** step runs Gradle and builds the
`Shared` framework first. For a real iPhone, choose your team under *Signing & Capabilities* (a free Apple ID works
for your own device). `keystore.properties` and `config.txt` are not needed for iOS.

The shared code is checked on any computer: `./gradlew :shared:testAndroidHostTest` runs its tests, and
`./gradlew :shared:compileKotlinIosSimulatorArm64` compiles the iOS side (linking the app needs the Mac).

## Project structure

* **`shared`:** Code Android and iOS share, in the same packages as the app's: MIDI reading and difficulty levels,
  sheet music, the piano roll's falling notes and keyboard, the themes; `iosMain` holds the iOS app itself.
* **`iosApp`:** The Xcode project: the SwiftUI entry point that shows the shared Compose UI.
* **`audio`:** Real-time FluidSynth integration for grand piano synthesis, plus microphone note detection for wait mode and on-device voice commands.
* **`midi`:** Binary MIDI parsing, the song library and hardware input management.
* **`api`:** Retrofit-based communication with the transcription backend.
* **`auth`, `billing`, `cloud`:** Google sign-in, credits and plans (Google Play Billing or Stripe, per build) and Google Drive sync.
* **`update`:** New versions, from Google Play in-app updates or from GitHub releases, per build.
* **`ui`:** Jetpack Compose screens, components and themes.

## License

Piano Weave's source code is licensed under the
[PolyForm Noncommercial License](LICENSE).

Commercial use requires prior permission from the copyright holder.
See [COMMERCIAL.MD](COMMERCIAL.MD) for examples of permitted use,
activities requiring a commercial license, and licensing enquiries.

The license applies to this repository's source code, not automatically
to the official app distributed by its author or to third-party software.

### Third-party software

* **[FluidSynth](https://github.com/FluidSynth/fluidsynth)** is licensed under LGPL-2.1 and is dynamically linked.
* **[fluidsynth-kmp](https://github.com/kotlinds/fluidsynth-kmp)** (Kotlin wrapper) is licensed under Apache-2.0. The modified build in `local-maven/` is built from [this fork](https://github.com/Virtover/fluidsynth-kmp/tree/fix-16kb-alignment), and the changes are limited to linker flags and the NDK version.
* **[Vosk speech recognition model](https://alphacephei.com/vosk/models)** (`vosk-model-small-en-us-0.15`) is licensed under Apache-2.0 and downloaded at runtime.
* **[DTLN](https://github.com/breizhn/DTLN)** speech enhancement models (`dtln_1.tflite`, `dtln_2.tflite`) by Nils L. Westhausen are licensed under MIT (`app/src/main/assets/licenses/DTLN-MIT.txt`).
* The bundled SoundFont and ML model have their own licenses. See the files in `app/src/main/assets/`.
