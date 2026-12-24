# CLAUDE.md

Quick orientation for Claude Code sessions in this repo. Read this first; README.md has the full setup.

## What this is

**Piano Weave** (brand: Lumenchord, package `com.lumenchord.pianoweave`): an Android app that turns songs from
online videos into MIDI (the piano part or the whole song) and lets you practice them on an interactive falling-notes piano roll.
Kotlin + Jetpack Compose (Material 3), single module `:app`, minSdk 26, targetSdk 37. Owner/author: Krzysztof
Olszak (GitHub `Virtover`). Source is PolyForm Noncommercial (see `LICENSE`, `COMMERCIAL.MD`).

Transcription runs on a separate FastAPI server ([piano-transcription-server](https://github.com/Virtover/piano-transcription-server));
the app talks to it via Retrofit. Audio is FluidSynth (bundled SoundFont) through a small native bridge.

## Layout (`app/src/main/java/com/lumenchord/pianoweave/`)

- `MainActivity.kt` – entry; `PianoWeaveApp` switches Learn/Library tabs, hosts app-level dialogs and overlays.
- `ui/viewmodel/` – one `PianoWeaveViewModel`, split by area into `PianoWeaveViewModel<Area>.kt` files of
  extension functions (Playback, Upload, Cloud, Auth, Server, Recording, Transcription). Add new logic the same way.
- `ui/screens/` – `LearnScreen` (transcribe), `StorageScreen` (library), `PianoRollScreen` + `pianoroll/`
  (visualizer, keyboard, toolbar, settings, tutorial), `VerseOfLightScreen` (hidden, see below).
- `ui/components/` – shared dialogs and widgets (`AdaptiveNavigation`, `PianoWeaveWordmark`, `LongHoldClickable`, …).
- `ui/theme/` – `AppTheme`/`AppThemeManager` (many selectable accent themes, read via `LocalAppTheme.current`),
  `Type.kt` (fonts).
- `audio/` – `PianoPlayer` (FluidSynth), `AcousticNoteDetector` (mic + TFLite note model, used by wait mode),
  `NativeAudioEngine` (JNI, `app/src/main/cpp/`).
- `midi/` – MIDI file read/write/storage, `MidiInputManager` (USB/virtual MIDI keyboards) + `MidiNoteParser`.
- `api/`, `auth/`, `billing/`, `cloud/` – server API, Google sign-in, billing (provider code in its own source set), Google Drive sync.
- `util/AppPrefs.kt` – **every** SharedPreferences key lives here; add new keys here, not inline.

Assets (`app/src/main/assets/`): SoundFont, TFLite models, `bible_verses.json`, `config/config.txt` (gitignored;
copy from `config.example.txt`), `licenses/` (OFL texts for bundled fonts).

## Build & test

Use the `scripts/` wrappers (Git Bash): they print only errors, failures and a one-line result instead of Gradle's
full output, and always target `emulator-5554`.

```bash
scripts/check.sh [-w]                      # compile check (-w also lists warnings)
scripts/test.sh ['*VoiceCommandsTest']     # JVM unit tests (app/src/test), optional filter
scripts/itest.sh <TestClass> [am args]     # install app + test APK on the emulator, run one class
scripts/logcat.sh <Tag>... [-n 150]        # emulator logcat for given tags only (-c clears)
scripts/ui.sh                              # on-screen texts + tap coordinates (cheap, text only)
scripts/release-apk.sh stripe github       # signed release as build/release-assets/pianoweave-<billing>-<code>.apk
scripts/shot.sh [out.png]                  # screenshot downscaled to 720 px (default build/shot.png)
ANDROID_SERIAL=emulator-5554 ./gradlew :app:installDebug -q
```

**Keeping agent context small:** check UI with `scripts/ui.sh` first, `scripts/shot.sh` only when looks matter;
never dump full logcat or raw Gradle/`am instrument` output; read large files by line range; don't read
assets/binaries. Simple "where is X" lookups can go to the `finder` agent (Haiku).

**Devices:** the owner's physical phone is often attached alongside the emulator
(`emulator-5554`). Plain `installDebug` installs on *every* connected device, so always set
`ANDROID_SERIAL=emulator-5554` and use `adb -s emulator-5554`. Never install to, clear, or change the phone without asking.

**Instrumented tests:** don't use `connectedDebugAndroidTest` (it uninstalls the app afterwards, wiping its data).
`scripts/itest.sh` installs both APKs to the emulator and runs `am instrument` (e.g.
`scripts/itest.sh MidiKeyboardInstrumentedTest`).

`MidiKeyboardInstrumentedTest` uses a test-only virtual MIDI keyboard (`LoopbackMidiService`, in the test APK).
While the test APK is installed that keyboard exists system-wide and the app treats it as a real MIDI keyboard
(wait mode stops using the mic), so uninstall `com.lumenchord.pianoweave.test` after testing on any real device.
Test-APK services run in the test APK's own process, which has no Kotlin runtime: write them in Java.

`ExampleInstrumentedTest` is stale (expects package `com.example.ytpiano`) and fails on its own.

**Checking UI on the emulator:** `scripts/ui.sh` for text, `scripts/shot.sh` and read the PNG for looks. Animations are faster than
screencap; to catch frames, temporarily `adb shell settings put global animator_duration_scale 10` (Compose
follows it), capture, then **set it back to 1**. In Git Bash, prefix adb commands that take device paths
(`/sdcard/...`) with `MSYS_NO_PATHCONV=1`. A fresh install shows notification/mic permission prompts; grant with
`adb shell pm grant com.lumenchord.pianoweave android.permission.POST_NOTIFICATIONS` (and `RECORD_AUDIO`).

## Conventions

- Match surrounding code: short KDoc on non-obvious composables/functions, comments explain *why*.
- Colors come from `LocalAppTheme.current` / `MaterialTheme.colorScheme`; piano-roll shorthands are in
  `pianoroll/PianoRollColors.kt`. Dialogs follow the pattern in `ui/components/MicPermissionDialog.kt`.
- Fonts: Commissioner (`DisplayFontFamily`) for wordmark/headings; Lora (`LetterFontFamily`) only on the verse
  screen. A bundled third-party font or asset needs its license text in `assets/licenses/`.
- Layouts must work in portrait (top bar + bottom nav) and landscape (navigation rail).
- Commit messages: short imperative summary, e.g. "Add onboarding tutorial dialog to PianoRollScreen".
- Never commit `keystore.properties`, `local.properties` or `assets/config/config.txt`.

## Feature notes (not obvious from the code)

- **Wait mode** (piano roll): pauses at each note until it's played. Input is a connected MIDI keyboard if any
  (`MidiInputManager.isConnected`, observable), otherwise the microphone (`AcousticNoteDetector`). The screen
  switches between them live when a keyboard is plugged in or out.
- **Voice commands** (piano roll, off by default): one-word commands, no wake word. The mic is shared with
  wait-mode note detection (`AcousticNoteDetector`); speech is found by Silero VAD on DTLN-cleaned audio plus a
  raw Vosk stream, decoded by Vosk with a command grammar. Design notes, thresholds, measurements and test/replay
  tools are in `app/src/main/java/com/lumenchord/pianoweave/audio/CLAUDE.md` (read it before changing voice code,
  including the UI side in `pianoroll/VoiceCommand*.kt`).
- **Legal document versions** (Terms of Service, Privacy Policy, "Above all"): each version is
  `docs/<terms|privacy|above_all>/<effective date>.html` (+ `_pl.html` for Terms and Above all), listed in
  `docs/terms_versions.json` (`versions` = Terms, the key older app releases read; `privacy_policy`; `above_all`).
  `docs/terms.js` picks by today's UTC date: the fixed URLs (`terms_of_service[_upcoming][_pl].html`,
  `privacy_policy[_upcoming].html`, `above_all[_pl].html`) redirect, and version pages show an upcoming / archived
  box. "Above all" is the developer's statement that Terms section 13 points to (users needn't agree with it); each Terms version links one Above-all version
  directly (several may link the same one), so a new Above-all version comes with a new Terms version. The app
  (`LegalConsent`) fetches the same list for Terms and Privacy Policy: from a Terms version's date the transcription
  consent asks again; before it, people who already had the app see `TermsChangeDialog` once per version (fresh
  installs don't), with Terms and Privacy changes in one dialog. To change a document: add its page(s), the date
  (Terms/Privacy also in `LegalDocument.bundledVersions`) and links in the fixed pages' fallback lists, at least 7
  days ahead (the Terms promise that notice). The Privacy Policy promises no lead time. A `data-until="YYYY-MM-DD"` element on a version page (`terms.js`) is hidden from that date: e.g. the December 4, 2026 Terms note that they take effect on December 18 in the App from Google Play. All `docs/` pages share `docs/docs.css` (the look of
  pianoweave.com) and the site header and footer: start a new version from a copy of the previous one. **A new user must never get the change notice** (this bug has come
  back before): "new" means no preferences at all on the first launch, not install time = update time (they differ
  after an update before the first launch, or two installs in a row), and the user stays new until the version
  lists are first fetched (`LEGAL_NEW_USER`). `LegalConsentTest` covers this; run it after touching `LegalConsent`
  or anything that writes preferences before `LegalConsent.onAppStart`. Testing needs no made-up versions: debug builds have Settings → Debug →
  "Preview legal change notice" (each tap a different case), and any page takes `?today=YYYY-MM-DD`.
- **Modes** (`TranscriptionMode` in `api/TranscriptionModels.kt`): Piano (Transkun, request mode `piano`), Ensemble
  (every instrument its own track plus drums on channel index 9, `ensemble`) and, old servers only, Piano arrangement
  (`arrangement` + style `level2`). `offeredModes(arrangement, ensemble)` decides from server-info: `ensemble: true`
  gives Piano + Ensemble; no `ensemble` and `arrangement: true` (an old server) gives Piano + the arrangement; else
  Piano only. Piano sends no `mode` to old servers and `piano` to ones with `ensemble`; no style goes to new servers.
  Transcribe opens `TranscriptionModeDialog` when there are two. Library keys: the source key, plus `#piano-arrangement`
  or `#ensemble` (`libraryKey()`), so a link's piano, arrangement and ensemble songs are three songs and stay working
  links; the mode is read back from the key (resume, cards, library tag).
- **Multi-track MIDI**: `SimpleMidiReader` merges the notes of every track and channel (each `MidiNoteEvent` keeps its
  `channel`); the piano roll has no per-track UI, and everything plays as piano. Drums (channel index 9) are off by
  default and always in release builds (`drumNotesEnabled`): hidden, silent, not waited for. Only debug builds have
  Settings "Drum notes (debug)" (`includeDrumNotes`) to switch them on at once (`withoutDrumsUnless`). Export copies
  the server's file unchanged, drums included (an ensemble song with difficulty levels: one file per level, below).
- **Ensemble difficulty levels** (`midi/MidiVariants.kt`; server status `variants`, download `?variant=`): a job listing
  two or more gets every one downloaded into the song's one `.mid`: the primary (full) as the server sent it, then
  chunks of our own (index `PWvi`, one `PWvr` per other level) that every MIDI reader, older app versions included,
  skips. So the song stays one card, one Drive file and one delete, and old devices see full. Default and raw failing
  retry the download; other levels are tried twice and left out. Piano roll Settings → Difficulty (top, only with
  levels; Raw has an info tooltip) re-parses in place; the choice is line 17 of the song's `.meta`, per song and
  device (`MidiVariants.choose`: stored, else the mode's `defaultOrder`: ensemble full, then the hardest listed, then raw;
  piano raw first). Piano jobs get levels too: their raw is Transkun's own result, shown as "Original" (export
  `<title> - original.mid`) and kept as the primary, so older versions play what the pianist played. Piano jobs
  wait for late levels only on servers whose server-info says `piano_levels: true` (`midi/PianoLevels.kt`, kept by
  URL in prefs so the worker knows too). The server lists only levels that
  differ (a simple song: e.g. full and easy; drums alone: raw), and the menu offers exactly those; one alone is a plain file.
  `variants` is `[]` until completed and always ends with `raw` (piano jobs: `["raw"]`). An ensemble completed with only
  `["raw"]` is read again every 2 s for up to 20 s (`awaitLateLevels`: an older RunPod image's levels come late); a 404
  (`variant_unavailable`) leaves that level out.
- **Billing provider** (`BILLING_PROVIDER` in config.txt, `google_play` or `stripe`; `-PbillingProvider=stripe` or
  `ORG_GRADLE_PROJECT_billingProvider=stripe scripts/test.sh` overrides it): `app/build.gradle.kts` puts exactly one of
  `src/googlePlayBilling` / `src/stripeBilling` (tests: `src/testGooglePlayBilling` / `src/testStripeBilling`) into the
  build. Each defines `buildBilling` (a `BillingProvider`, see `main/…/billing/BillingProvider.kt`), `BillingSession` and
  `api.ProviderServerInfo`. **main/ stays neutral: never the word "stripe" there** (Play's payments policy; release
  builds fail in `check<Variant>ApkBilling` / `BundleBilling` if a Google Play package contains it, or a Stripe one Play
  Billing). Run the tests in both settings after touching billing. Stripe: pages open only on `checkout.stripe.com` /
  `billing.stripe.com`; the request id is on disk before the call (`PendingCheckoutStore`), entries belong to one account
  and server, and only the server's `paid` is success (`Checkouts`, `CheckoutStatusWorker`). `isBilledServer` is true for
  any provider; `isBillingOffered` only for the build's own (otherwise the shop says purchases aren't available).
- **Link preview** (server `GET api/billing/cost`: `title`, `channel`, `thumbnail`; billed servers, signed in, 450 ms
  after the field rests): no row of its own and nothing in the Transcribe button. A read link's field shows its title
  instead of the URL while unfocused (`ResolvedLinkTransformation`, cut to the field with an ellipsis), the thumbnail
  in the leading icon's place; focus brings the URL back with the cursor at its end. Channel and length are only in
  the screen-reader text. No title: the card is as it was.
- **Trim** (server-info `trimming: true`): the scissors end of the Transcribe button (`TrimSegment`) opens `TrimDialog`, and the chosen part shows under its label; the part (whole seconds,
  end null = to the end) is sent as `start_seconds`/`end_seconds` and only its length is charged. A part's library key
  is its source key plus `#part=<start>-<end>` before any `#piano-arrangement` (`api/Clips.kt`), so parts and the whole
  song are separate songs locally and on Drive (sync matches exact keys). A link's part that overlaps a part (or the
  whole) already in the library in the same mode asks first (`PartOverlapDialog`); uploads never do, as each is its
  own song. `ClipsTest` covers keys, overlaps, requests and the Drive description round trip.
- **Update source** (`UPDATE_SOURCE` in config.txt, `google_play` or `github`, independent of billing;
  `-PupdateSource=github -PupdateRepository=owner/repo` override it): exactly one of `src/googlePlayUpdates` /
  `src/githubUpdates` (tests `src/testGooglePlayUpdates` / `src/testGithubUpdates`) is in the build, each with the
  same `update.AppUpdates` entry points and an `AppUpdateNotices` composable, so main/ doesn't know which. Only
  google_play has the Play `app-update` library; only github has `REQUEST_INSTALL_PACKAGES` and installer code
  (its own manifest); `check<Variant>ApkUpdates` / `BundleUpdates` fail a release that holds the other's (a Play
  one: the permission in the manifest, or `api.github.com`). `BuildConfig.UPDATE_SOURCE` / `UPDATE_REPOSITORY`
  carry the choice; announcements send `billing` and `updates` query params. Run the unit tests in all four
  billing x update combinations after touching either.
- **GitHub updates** (`src/githubUpdates/…/update/`): `releases/latest` of UPDATE_REPOSITORY at start and on
  resume, at most every 6 h, with ETag; 403/429 pause by Retry-After / reset or 1 h doubling, other failures 30 min,
  all silent (`UpdateSchedule`). The asset `pianoweave-<billing>-<versionCode>.apk` above the installed version is
  offered in a dialog ("Later" remembered per versionCode); accepting needs "Install unknown apps" (dialog sends to
  that setting, resumes after), downloads to cache (HTTPS, 400 MB cap, exact listed size), then `refuseArchive`:
  same package, the named and a higher versionCode, signing certificate SHA-256 set equal to the installed app's;
  then a `PackageInstaller` session (user confirms Android's prompt). The file is deleted after the hand-off or a
  failure. `scripts/release-apk.sh` builds the assets. Debug: Settings → Debug → "Simulate app update" asks GitHub
  now (ignores the pause and Later); "Preview update offer" steps through the screens with a made-up release.
- **In-app updates** (google_play update source: `src/googlePlayUpdates/…/update/AppUpdates.kt`, Play `app-update`): once per start, after the permission prompts, a
  newer Play version is offered as a flexible update (Restart snackbar when downloaded); priority 4–5 forces the
  immediate flow; a declined version rests 3 days. Debug builds: Settings → Debug → "Simulate app update" runs it
  against `FakeAppUpdateManager`. A real check only works on a Play install (internal app sharing).
- **Server announcements** (`api/Announcements.kt`, server `GET /api/announcements`): fetched at launch, on every
  resume (throttled 30 s) and on server change, from the selected server *and* the official one (a takedown
  notice comes from there). Each server's last good list is kept in prefs and stays shown on 404/503/offline.
  Critical non-dismissible → full-screen `Dialog` (Back can't close it; "Hide this message" goes through a
  warning with checkbox + 5 s countdown and moves it to the Learn banner, whose ✕ then moves it to the bottom of
  Settings, from where it can go back); critical dismissible → pop-up once per run; the rest → the Learn
  screen's `AnnouncementBanners`. Links open only `https` in the browser. To test against a local mock on the
  API 37 emulator use `adb reverse tcp:PORT tcp:PORT` + `http://127.0.0.1:PORT/`: `10.0.2.2` is a local-network
  address, which the app can't reach on API 37 without a local-network permission.
- **Developer accounts** (`ui/viewmodel/PianoWeaveViewModelDeveloper.kt`): the server's administrator makes an
  account a developer's (admin web page or `python -m app.admin user <who> developer on`); `GET /api/billing/balance`
  then says `developer: true` and the server never charges its jobs. The app shows "∞ DEV" instead of the credits pill
  (it opens `DeveloperPanelDialog`: `GET /api/developer/server` every 5 s, and the latest job's `developer` details),
  skips its own balance checks, swaps the round logo for the cat (`developer_icon`) and draws `developer_background`
  behind everything, dimmed (`AdaptiveNavigation`'s `backdrop`). Background "Regular" (Settings → Developer, or
  the panel) brings back the regular background, logo and launcher icon together (`wantsDeveloperIcons`). Signing out or
  changing servers clears it with the balance. The launcher icon is the cat too: the manifest's launcher entries
  are aliases of `MainActivity` (`LauncherDefault`, `LauncherDeveloper`, `LauncherLight`), one enabled; `LauncherIcon`
  remembers the wish on a definite answer (balance, sign-out) and swaps them in `onStop`, as a swap can close the app.
  The cat wins over the light icon.
  **Idle fun** (`ui/components/developer/DeveloperIdle.kt`, developer accounts only, either background): after 60 s without
  a touch Maxwell spins about his upright axis and bounces like the DVD logo over Learn, the Library, Settings or the
  piano roll; at random moments 1–5 min of time in the app apart, idle or not (never while a song plays), a full-screen fake ad (`IdleAds.kt`: made-up products, each with its own drawn, moving
  banner, "Skip ad" after 3 s) sells something silly (never NSFW, no real brands). Maxwell is a 3D model built in
  code (`Maxwell3D.kt`: the black loaf of the clip, from ellipsoids and cones, ~6000 smooth-shaded triangles sorted by depth, whiskers drawn on top, `drawVertices` on API 29+,
  paths before), no model file or 3D library.
  The server's admin web page can add ads of its own (**Developer ads**: texts, font, colours, a drawing or up to
  six images): `GET /api/developer/ads`, kept by `DeveloperAdStore` (list in prefs per server, images in
  `filesDir/developer_ads` by SHA-256, checked on download), read on the developer's balance at most every 10 min;
  they show three times in four when there are any. A server without them (404) leaves only the app's own.
  The prize ad ("Wygrałeś 2137 tokenów", `IdlePrizeAd.kt`) is deliberately as cheap as such ads get: marquees,
  flashing frame, a countdown that restarts, a growing winners count; every button only closes it. Debug builds:
  Settings → Debug → "Show Maxwell now" / "Show idle ad now" / "Show prize ad now" (`DeveloperIdle.preview`). One switch
  in Settings → Developer and in the panel turns both off (`IS_DEVELOPER_IDLE_FUN_ENABLED`). Touches come from
  `MainActivity.onUserInteraction` and, as dialogs are their own windows, from `DialogSurface` (`reportsActivity`); a
  playing song counts as activity.
- **Piano roll keys & notes** (Settings → More → Keyboard & notes): which keys are drawn (`KeyboardRange`: All 88
  by default, Song, Follow, Custom; `ui/screens/pianoroll/KeyboardWindow.kt`) and note names on notes and played keys.
  Only the drawing changes: wait mode always listens to all 88 keys. Notes outside the keys shown get edge markers, and
  a strip under the keys shows the whole keyboard. The song map (`SongMap.kt`) sits under Loop in Practice and is also
  switched by holding the loop button, as the metronome by holding the speed button (both say so in their subtitle).
- **Sheet music** (piano roll, the toolbar's music-book button): the server makes it from the song's MIDI file
  (`POST /api/sheet-music`, any song, free; 404 on older servers), and `sheet/SheetMusicStore` keeps it by the file's
  SHA-256 in `noBackupFilesDir/sheet_music`, so it opens offline after the first time. The store is written to survive
  power cuts (synced temp file, atomic rename, a checksum header checked on every read); `SheetScoreParser` checks
  every index before anything is drawn. `SheetLayout` + `drawSheet` draw it for the screen (theme colors, a line that
  follows playback, wait mode's notes lit) and for the PDF export (ink on white); MusicXML export comes from the server.
  The sheet stays in the original key when transposed. `SheetMusicStoreTest` (kills a real writer process mid-write)
  and `SheetScoreParserTest` (cut-off and damaged answers) cover it on the JVM.
  With cloud sync on, it goes to Drive as **song sidecars** (`cloud/SongSidecars.kt`, `SongSidecarSync`, `sheet/SheetSidecars`):
  inside the song's own Drive file, after the MIDI, as `PWsc` chunks every MIDI reader skips (older versions list every
  app-folder file as a song and delete empty ones, so no file or folder of its own), stripped before the MIDI is saved
  locally. The file's appProperties `pwSidecars` (a digest of the ids) lets a sync skip unchanged songs without a request;
  a song's file is downloaded only when one side changed, uploaded again only for what Drive lacks. Deleting or replacing
  the song takes its sidecars along. Opening sheet music asks Drive before the server when its copy has untaken ones.
  A new kind is a `SidecarSource`; what the user writes must be its own kind.
  `SongSidecarsTest` and `SheetSidecarsTest` cover it.
- **Piano roll views** (`RollView`, pref `ROLL_VIEW`; before 1.4.0 only `IS_SHEET_MUSIC_VIEW`, still written for a
  downgrade): falling notes → sheet music → chords; a leftward swipe goes to the next, a rightward one back, round.
  Settings → Music & keyboard → View chooses one. The swipe's tip (`SHEET_SWIPE`) only where the server makes sheet music.
- **Chord chart** (`sheet/ChordChart*.kt`, `ChordChartPane`): the server sends `chart` in the sheet music JSON (key and
  relative, tempo, meter, chords, changes by beat, guessed sections; server docs/api.md "Sheet music"); absent on old
  servers and too-long files. `ChordCharts` keeps it beside the score as its own store entry (`Kind.CHART`), so whether a
  level has one is a file check. A score kept before charts existed is asked again when the chord view opens and by the
  prefetch (background budget), the answer replacing the score; an answer without a chart is remembered
  (`Kind.NO_CHART`, 14 days, never synced). It syncs as the sidecar kind `sheet-chart` (older versions leave it in Drive).
  **How it is drawn** (the view, the settings' preview and the PDF alike): `SongbookPlan` puts the chart in sections and
  lines, `Songbook` holds the pure layout rules, `SongbookPainter` measures and draws them (`SongbookSizes` PHONE, TABLET,
  TABLET_WIDE, PAPER). `ChartLyrics` (Off, Beside, Below; the same words and
  controls, `ChartChoices`, in the settings and on the export screen): *beside* (default) has the words in a column and equal bars beside them
  (`Songbook.slots`: one bar width and one number of bars a row for the whole song, the chord column widened first, then
  one bar's chords set down to 75 %, then a bar fewer a row); *below* has each chord over its syllable
  (`Songbook.words`/`flow`: a chord wider than its word takes no room from the words unless the next chord would meet
  it). Music without words looks the same in both: a song of it (or with lyrics off) is equal bars, four to a line, in
  two columns on paper and tablets; a stretch of over four bars (`SongbookPlan.isLong`, also what is played on long after
  a line's words, `sungBars`) is rows of four or eight equal bars over the whole width (`SongSet.bareRows`); a short one
  stays by its section's name. A song without bars has chord lines.
  A bar with one chord shows no beats, one with more a dot for each held beat. *Simple* chords are simplified and equal
  neighbours merged (`ChordChartLayout.merged`) before any of that is worked out; editing always shows the real ones.
  Lyrics below on a tablet is **pages** of one or two columns, as tall as the chart's room (`Songbook.pages`, also the
  PDF's page breaks; `ChartPages`, a `VerticalPager` turned by a drag, the arrows in the top bar (`ChartBar`), Page
  Up/Down, or by playing); everything else is one scrolling column. In landscape there is one bar (title, key, pages,
  full screen, pencil) and the edit panel stands at the right. Transposition respells by pitch class (`ChordSymbols`).
  TalkBack reads chords as words (`ChartText.spoken`). `SongbookTest` and `SongbookPlanTest` cover the rules;
  `ChartRulesTest` and `SheetRulesTest` lay out generated songs (`GeneratedSongs` in `src/sharedTest`) and check what
  always holds (nothing cut, overlapping, lost or out of order), and `ChartPagesInstrumentedTest` does it with real type.
  **What the user makes of a chart** is theirs, apart from the chart, per song (by the song MIDI's SHA-256,
  `SongFileStore`, atomic writes) and synced as user-written sidecar kinds (`UserSidecars`): `section-layout`
  (`SectionLayout`: the whole section list once edited, replacing the server's; fitted and flagged when a chart made
  again has other units; same ranges merge label by label, else the later layout wins) and `chord-edits`
  (`ChordEdits`: an overlay anchored by grid step snapped to a beat, or ms without bars, never by change index; applied
  by `ChordChartLayout.shown`). Resets are kept as tombstones (`SectionLayout.reset`, `ChordEdits.resetAt`, per-place
  `revert`) so no device brings old edits back; undo/redo (`EditHistory`, 200 steps a song, this run only) writes the
  state given back as a new edit (`restore` in `PianoWeaveViewModelChords`; edits kept one at a time, `chartEditLock`).
  **The editor** (Edit, or a long press on a chord or section): playback pauses, taps only edit (no seek, no play, no
  swipe to another view, no following playback), and an edit bar stays pinned above the chart (Done, undo, redo, reset
  and what can be done to the thing in hand; what was just done is said in the bar; a paste with its own Undo, gone with any other edit (`EditHistory.last`); Ctrl+Z,
  Ctrl+Shift+Z/Ctrl+Y, Escape, Alt+arrows). A tap on a beat puts a field in place of its chord (typed as people write
  them, `ChordInput`; shown at once in the chart), with the key's chords and kinds of chord one tap away, move a beat
  earlier/later (never over a neighbouring change), remove, give back to the chart, new section here; a tap on a
  section's name puts a field in its place, with names, "all with these chords", and its bars' start/end, ×n passes,
  merge, remove (`SectionEdits`, bar charts only). Everything typed is what is shown: a moved chart's chord is kept
  moved back. No dialogs or sheets. What is typed is never lost: written down as a draft while typing and on the way
  out (`ChartDraft`, pref `CHART_DRAFT`), kept if valid when the screen or app is left, and brought back in its field
  when the chart shows again; an invalid chord keeps its field (Back, taps elsewhere and Done say why; Discard lets go).
  Edits run in the view model's scope, so leaving never cancels one. Charts without bars edit the same way: chords
  move by the score's beat grid between their neighbours and "Add chord" adds one a beat later (`UnmeteredEditing`);
  their sections count the chart's own changes, found by time; lines are cut where a section starts. On a short
  screen with the keyboard up the edit bar is one row and the piano roll's bars hide while typing.
- **Lyrics** (`sheet/Lyrics.kt`, `SongLyricsFetch`): a link job whose video had captions has `lyrics: true` in its status;
  its lyrics (`GET /api/transcriptions/{id}/lyrics`, server docs/api.md "Lyrics") are fetched with the new song's sheet
  music (in-app and `TranscriptionWorker`), kept per song key as the generated sidecar kind `song-lyrics` (`SongLyrics`,
  no time of its own, so devices agree), and the job is remembered (`song_jobs`) so a fetch that didn't finish is tried
  once more when the music is opened; a 404 ends it. Songs from before have no job to ask: none. The user's lyrics
  (`LyricEdits`, kind `lyric-edits`) are the whole list of lines once anything is changed, by time (ms), the later
  device's standing, reset as a tombstone; never replaced by captions. The chord view writes the chart in lines by the
  words (`ChordChartLayout.lyricRows`, app-side, as the server's rule: a line at the bar line nearest a lyric line, at
  sections, a lyric line within a bar of the one that began a line joins it, wordless stretches over 8 bars in fours;
  not metered: `lineLyrics`, each chord line takes the lyric lines from its first change on). On **sheet music** lyrics are off by default
  (`SHOW_LYRICS_SHEET`): `SheetLyrics` puts each word at a note of the tune where a whole line matches (by syllables and
  time), else on the nearest beat, and says whether nearly all matched (`isMatched`; if not, a quiet note by the switch).
  `SheetLayout` measures each system's ink (`systemInk`, `Skyline`) for the room between staves, words and systems, so
  heights differ: use `System.top`/`height`, `systemAt` and `pages`, never a constant. Chord charts have
  `SHOW_LYRICS_CHORDS`. Editing in the same edit mode: words in place, split at the cursor, join, start a
  beat or bar line earlier/later, remove, "Add words" on a line without, "Paste lyrics" (the clipboard, one line per
  existing line's timing, or per chart line; extras join the last), Reset → Lyrics; all in undo/redo and drafts
  (`ChartDraft` kind `l`). Automatic captions say so. `LyricsTest` and `ChartEditsRestoreTest` cover it.
  Exports (sheet PDF, MusicXML, chord chart PDF) are only in the song card's menu, never the piano roll. A PDF opens
  `SongExportScreen`: its settings start as the view's and change only this export, and its preview draws the pages with
  the code that writes the file (`PdfPages`). The chord PDF is A4 portrait, the same from every device.
  Deleting a song removes its files. PDFs (`SheetPdf`, `ChordChartPdf`)
  share `PdfHeader`: title, key/BPM (a range "≈ 72 BPM (64–80)" when not steady)/meter/level/length/transposition, the
  source link, app and date; the chord PDF is the chart as shown (user sections and edits). New UI words are
  string resources (see **Languages**).
  `ChordChartTest`, `ChordChartsTest`, `SectionLayoutTest`, `ChordEditsTest`, `ChartEditorTest`, `EditHistoryTest`, `ChartEditsRestoreTest` cover it.
- **Languages**: English, Polish, German, Spanish, French, Brazilian Portuguese (`Language` in `PianoWeaveApp.kt`); the
  phone's language if the app has it, else English, or the one chosen in the app settings. No user-visible words in
  code: `str(R.string.x, …)` / `plural(R.plurals.x, count, …)` (`AppText.kt`) or `stringResource`, the texts in
  `res/values/strings_{core,components,learn,roll}.xml` or the flavour's own file, and in every `values-*` beside it in
  the same change. A whole sentence per entry, never pieces; a comment says where it shows, and `<!-- fits N -->` is the
  room in characters for every language. Voice commands, note names (C to B) and chord symbols stay English.
  `TranslationsTest` checks names, arguments, plurals and room; `LanguageLayoutTest` (device) draws the screens in every
  language on a small phone.
- **Piano roll tutorial**: the 4-step walkthrough dialog (incl. voice commands) opens only when asked for: from
  `PianoRollInvite`, one line "New here? See how it works ›" in a quiet warm tone (portrait and full screen: on the
  stage under the toolbar; landscape: in the toolbar in place of the song's title, `ModernToolbar(invite = …)`), or from Settings. The invite shows whenever the song is paused (in landscape the title
  crossfades back while playing), on every song, until its words are tapped (finishing or skipping the
  walkthrough both count) or its ✕ (Undo snackbar); other taps just play (`HAS_SEEN_PIANO_ROLL_TUTORIAL`, account progress).
- **Piano roll hints** (`pianoroll/PianoRollHints.kt`): one-time tips (voice commands, "What can I say" hold, song map,
  metronome, difficulty), meant to be quiet and about the button, not themselves: its edge warms to gold (two breaths,
  then resting) and a small one-line caption sits beside it (`HintAnchor`, in the button's Box; a non-focusable popup,
  touches pass through). It comes at once (difficulty: 0.6 s later) after the action it answers: the second tap-pause in an open (voice commands), loop on
  (song map), a speed chosen (metronome; slower on a song with levels: difficulty), voice commands' second switch-on
  (`VOICE_COMMANDS_ON_COUNT`: every command). Never for wait mode, never for what a voice
  command did (`voiceActsUntil`) and goes on a tap on it, on play, on a command note (`VoiceFeedbackChip`), after 6.5 s or when the feature is used. At most one per open;
  the invite steps aside while one shows, and so does the "What can I say?" pill (for good, that time); never over dialogs, the count-in, a wait or full screen. Shown = done; found = done too, but only by the gesture
  or button the tip teaches (holding Loop, holding the speed button, the toolbar mic, holding the mic, the Difficulty
  menu; `hints.found`), not the same setting reached another way.
  Flags in account progress (`HINT_*`). Debug: Settings → Debug → "Reset tips".
- **Verse of Light** (hidden): hold the round Piano Weave icon (top bar / rail) for 7 s the first time, 3 s the
  second, 2 s after (`VERSE_OF_LIGHT_OPEN_COUNT`); a normal tap still opens Settings. Shows a gold cross and a
  random verse from `bible_verses.json` (other languages: `bible_verses_<tag>.json`, same order, real translations
  whose licences allow it, credited in `licenses/Bible-translations.txt` and `THIRD_PARTY_NOTICES.md`) with the matching Hebrew name of God, revealed by a shine sweep that copies
  the splash icon's animation (`res/drawable/splash_icon*.xml`). Tapping the name or verse copies it. Its look is
  meant to match the splash screen: palette `#0F0B09` background, `#FFDEB2` glow, ribbon golds (by day the same gold
  cross on a page brightest around it, settling into warm shade at the edges, words in deep gold).
- **Light themes** (hidden): hold the Lamplight tile in any theme picker for 5 s (`IS_LIGHT_THEME_UNLOCKED`, and it switches to
  day at once); then a
  Night / Day toggle shows above the themes (`IS_LIGHT_THEME`). The day themes are a set of their own (`dayThemes` in
  `AppTheme.kt`, 12, one clear colour each; default Radiance), drawn from the design canvas "Piano Weave by Day"
  (claude.ai artifact). Switching keeps the same theme if it exists on the other side, else its partner
  (`dayPartners`, e.g. Night Watch ↔ Morning Watch), else that side's last choice (`SELECTED_THEME_ID` /
  `SELECTED_DAY_THEME_ID`), else that side's default. Style by Scripture: light, not glare and no darkness: warm
  parchment (`NeutralPalette.Sunlit`), cards lifted by light rather than shadow, gold lit from within, no rays or sun
  shapes (the owner rejected them). Key buttons are gold leaf by day (`goldLeaf`, `AppTheme.fill`, ink on it).
  `AppThemeManager.isLight` is snapshot state read by `Moods`, `SupportRose`, `Ink` (use it instead of `Color.White`
  for text and hairlines on surfaces; text on an accent keeps the `isLightAccent` rule) and `lampGlow`. Outside the
  app: `LauncherLight` icon, `LightMainActivity` (an explicitly light-themed launcher target for Android 12 Samsung
  devices), and `Theme.PianoWeave.Light` (window background, and the splash via `setSplashScreenTheme` on API 33+),
  all in the chosen "Warm across, edges": the night drawables' ribbons in warm golds shaded across, a fine
  gold line, the bright edges; the launcher icon on the piano roll's sunlit stage.
- **Account progress** (`util/AccountProgress.kt`): tutorials done, the light unlock and the verse count live in their
  own prefs file (`account_progress`), so Android Auto Backup keeps them with the Google account (the backup rules
  in `res/xml/` keep only that file and the MIDI library: settings stay per device); with cloud sync on,
  they are also merged with `piano_weave_progress.json` in the Drive app folder (`cloud/AccountProgressSync.kt`,
  after each library sync and on each change; later change wins, counts only grow unless reset later than the other side's last change). Only unlocks and things done belong
  there, never choices (theme, Night / Day stay per device). `listCloudMidis` skips that
  file, but **app versions before 55 list it as a song**. Debug builds: Settings → Debug → "Ignore account progress"
  uses an empty stand-in file that never syncs (a newcomer's view); off brings the real progress back.
- **Debug section** (Settings, debug builds only, heading included: `DebugSettingsSection`): every testing switch lives
  there; "Official server" swaps the official server for a dev server (address and name typed there, optional defaults
  `DEV_API_BASE_URL` / `DEV_SERVER_NAME` in config.txt) through `AppConfig.applyDebugServer`, which every user of the
  official server reads; release builds ignore it. Also e.g. "Learn header pill" forces the Learn header to the credits or the support pill on any server. "Reset light themes" / "Reset Verse of
  Light" make each hidden feature unfound again, on the account too.
