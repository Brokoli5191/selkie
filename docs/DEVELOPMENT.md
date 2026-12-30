# Working on Selkie

Android app that downloads videos, audio and pictures with yt-dlp and gallery-dl. Independent fork of
[Seal](https://github.com/JunkFood02/Seal). Kotlin, Jetpack Compose, Material 3 Expressive.

Why something is the way it is: [`docs/DECISIONS.md`](DECISIONS.md). One line for each new decision goes
there.

## Commands

You need JDK 21 and the Android SDK (platform 37.1). Some tests run the real yt-dlp and need `python3`,
`mutagen` and `ffmpeg`, others run the real gallery-dl. `scripts/install-test-tools.sh <folder>` puts
gallery-dl into a folder, and `GALLERY_DL_PACKAGES` has to name that folder. The rest you install yourself.
Without these tools, the tests are skipped, except in CI. With `--newest`, the script takes the versions
that phones get today, and `-PytDlp=<folder>/yt-dlp` runs the tests with that yt-dlp.

```sh
./gradlew :app:assembleGenericDebug                    # APKs in app/build/outputs/apk
./gradlew ktfmtFormat                                  # format, CI runs ktfmtCheck
./gradlew :app:lintGenericDebug
./gradlew :app:testGenericDebugUnitTest                # all unit tests, screenshots are only drawn
./gradlew :app:testGenericDebugUnitTest --tests '*FormatSorterTest'
./gradlew :app:verifyRoborazziGenericDebug             # unit tests, compares the screenshots
./gradlew :app:recordRoborazziGenericDebug --tests '*HomeScreenshots'   # new screenshots
./gradlew :app:assembleGenericRelease                  # needs the signing variables, see docs/RELEASING.md
./gradlew :app:assemblePreviewRelease                  # Selkie Preview, can be installed next to Selkie
./gradlew -p buildSrc test                             # tests of the version code and the translations
./gradlew -q :app:missingTexts --language fr           # what a language does not have yet
```

There are unit tests for the debug build only. The first build downloads yt-dlp and checks its SHA-256
(`DownloadRawResource` in `buildSrc`).

## Where things are

Everything below `app/src/main/java/app/brokoli5191/selkie`:

| Package | What it does |
| --- | --- |
| `engine` | Starts Python processes, keeps yt-dlp up to date. `ProcessRunner` is the interface that tests replace |
| `gallery` | gallery-dl: installing it from PyPI, what it says about a post, its arguments |
| `download` | The queue (`Downloader`), its tasks and states, arguments for yt-dlp. `LinkLookup` decides which program fits a link, `JobRunner` which one downloads it, and `LiveRunner` records live streams. Who has to wait stands in `SharedSpace` and `WebsiteBreaks` |
| `errors` | From the output of a tool to an `ErrorCategory`, as pure functions |
| `storage` | Unfinished files, moving them to their folders, SD card, what became of saved files |
| `service` | Foreground service, notifications and their buttons, wake lock, the tile for the quick settings. `InterruptionWatch` and `InterruptionService` (a process of its own) tell about downloads that have ended together with the app |
| `history`, `database` | Finished downloads ("All downloads" in the app), command templates, cookie profiles (Room) |
| `settings` | Every setting as a typed object, e.g. `settings[Formats.Video]`. `ToolUpdates` decides when yt-dlp and gallery-dl are updated |
| `cookies` | From the store of the web view to `cookies.txt` and back |
| `backup` | One file with everything (`BackupFile` describes the format), restoring it, exports of Seal |
| `links`, `net`, `media` | Links in a text, HTTP and network state, types of media |
| `update`, `crash` | New versions of the app, crash reports |
| `ui/theme` | Colors, shapes, type, motion |
| `ui/component` | Everything that more than one screen uses. Experimental Material APIs only in `ui/component/experimental`, one file each |
| `ui/icon` | `LivelyIcon` and how each icon moves, part by part. The shapes come from the `ic_<name>.xml` |
| `ui/scene` | The few pictures of the app (`docs/DRAWINGS.md`) |
| `ui/navigation` | `Route`, `Navigator` (each page has its own), `PagePile`: pages that slide in and out and follow the finger |
| `ui/<area>` | One package for each area: `XxxScreen` draws a state, `XxxPages.kt` connects the screens with the rest of the app |

`MainActivity` is the app. `QuickDownloadActivity` takes what other apps share and what the quick
settings tile finds in the clipboard, and shows nothing but the sheet. `AppModule.kt` puts everything
together (Koin). `util/ProjectLinks` has the addresses of the project. `:color` turns a seed color into
a color scheme.

## How the Python tools are started

`PythonRuntime` knows the paths. Android 10 and later only start programs from the folder for native
libraries, so Python itself is `<nativeLibraryDir>/libpython.so` from youtubedl-android. Its standard
library, ffmpeg and aria2c are unpacked to `noBackupFilesDir/youtubedl-android/packages` by
`EngineSetup`. The environment is the one `YoutubeDL.executeImpl` sets up: `LD_LIBRARY_PATH`,
`SSL_CERT_FILE`, `PYTHONHOME`, `HOME`, `TMPDIR`, `PATH`. After unpacking, `EngineSetup` starts Python
once. If it does not start then, or if Android cannot load it later, everything is unpacked again and the
program gets a second try: once by itself until the app is closed, and whenever somebody taps "Retry".

- yt-dlp: `libpython.so start_yt_dlp.py yt-dlp <arguments>`, both files are in
  `<noBackupFilesDir>/youtubedl-android/yt-dlp`. Never call `YoutubeDL.execute()` of the library. All
  calls go through `YtDlp`, which holds the `YtDlpGate`, so an update cannot swap the file under a
  running process.
- `start_yt_dlp.py` (`res/raw`) changes what yt-dlp does with videos in fragments, clips, live streams,
  aria2c, SOCKS proxies, saved files, subtitles, names and `--exec`. Its beginning says why. It knows the functions that count
  fragments by their checksums. If yt-dlp has changed them, a video that was stopped begins anew. If
  `RealFragmentsTest` or `RealYtDlpTest` fails with a newer yt-dlp, look at what has changed in its
  `YoutubeDL.py`, `downloader/fragment.py`, `hls.py` and `external.py`.
- The script also keeps what Python makes of yt-dlp in `<codeCacheDir>/yt-dlp` (`COMPILED_YT_DLP`).
  Python would compile the archive at every start otherwise, and yt-dlp would need three times as long.
- stdout and stderr are read separately. The error matcher needs the complete stderr, so never pass
  `--no-warnings` or `-q`.
- gallery-dl: `libpython.so -m gallery_dl --config-ignore --no-input --no-colors <arguments>` with
  `PYTHONPATH` set to `<noBackupFilesDir>/gallery-dl/versions/<version>-<n>:<the file of yt-dlp>` and
  `PYTHONUNBUFFERED=1`. It is GPL-2.0-only, so it is only ever a process of its own: never import it, and
  never put it into the APK.
- gallery-dl leaves some videos to yt-dlp, so its processes hold the `YtDlpGate` as well. That yt-dlp
  runs without the script, because gallery-dl has another license.
- `InstalledGalleryDl` holds one folder for each installation. An update fills a new one and switches
  over, and a running process keeps the old one until it ends.
- What gallery-dl does comes back as lines that begin with `@selkie@` (`PostEvents` has the arguments
  for them and reads them), what it knows about a post as JSON on stdout.
- Every process gets its own copy of `cookies.txt`, because yt-dlp writes to it.

## Conventions

- Names say what something is. Comments explain why, not what. No `TODO`.
- Logic that can be a pure function is one, and has a unit test.
- `XxxScreen` takes state and callbacks and nothing from Koin, so a screenshot test can show it.
- Corners come from `SelkieShapes`, colors from the theme (`colorScheme.screen`, `card`, `sheet`,
  `inset`). No numbers for corners in screens, no gradients, no shadows.
- A list of cards outside of `Screen` and `SheetPage` needs `roundEnds`. Otherwise they have sharp corners
  where it goes on.
- Curves come from `curves` in `Motion.kt` for what comes, goes or unfolds, and from `LocalMotion` for what
  moves aside (`rearranging`) or jumps under a finger (`jumping`). Nothing slides past its place.
  `MaterialTheme.motionScheme` is only for Material: while the theme changes, whatever fades with it jumps.
- A color that depends on a state comes from `fadingColor`, and a row is a `BasicRow`. What Material
  fades by itself is late while the theme changes, and then `SameColorsTest` fails.
- What fills a card lies `CardGap` from its edges and has `SelkieShapes.InCard`. For any other distance:
  inner radius = outer radius - space between the two (`SelkieShape.within`). Pictures outside of cards
  are the rounder the larger they are (`SelkieShapes.Media`).
- What can be tapped is cut to its shape before it gets `clickable`. Otherwise the light under a finger has
  sharp corners, and the picture tests fail.
- Windows come from `setSelkieContent`, `Sheet` and `CardDialog`, where a double tap counts once.
- At most one main action in view: a `MainButton`, a `MainSplitButton`, or a `ButtonPair` with `isMain` in the
  dock of a `Screen`.
- Something moves when somebody has touched it or when something has happened, and it does what it stands for.
  Only pictures and progress move on their own. An icon never turns as a whole: only the part moves that would
  move on the real thing. A new icon needs a movement in `ui/icon`, or `IconAnswersTest` fails.
- `LocalMotion` decides whether something may travel or grow. Without that, everything still says the same.
- Text can be twice as large: no fixed heights around text, no `fontSize`, dialogs scroll.
- `rememberSaveable` finds its values through the hash codes of all keys around it. So `key()` gets a text, a
  number or an enum, or a turned phone forgets everything below it.
- The tiles in the READMEs come from `ReadmeScreenshots` and are recorded and compared like all the others.
  `scripts/draw-readme.py` makes the other pictures out of `scene_home.svg` and `scene_about.svg`. Run it
  again when they change.
- Icons are Material Symbols (Rounded, weight 500) as `ic_<name>.xml`, with one path of absolute `M`, `L`, `Q`
  and `Z` and rounded coordinates, because `ui/icon` takes them apart.
- Strings: English in `values`, German in `values-de` with Austrian wording and "du", one file for
  each area (`strings_home.xml`). Other languages fall back to English. No exclamation marks.
- Texts outside of a window, for example in notifications, come from `Context.inChosenLanguage()`. Without
  an open window, Android gives the app the language of the phone.
- A text says in plain words what the title, the button or the switch leave open, as short as a whole
  sentence can be. If they leave nothing open, there is no text. German is written for the situation
  and not translated from English.
- Any other language is only a folder with texts, and it gets into the app when half of them are there
  (`docs/TRANSLATING.md`). A text that gets another meaning gets another name, or the old translations go
  on saying the old one. Sentences are never put together in the code, lists come from `joined()`,
  numbers and sizes from `ui/text/Texts.kt`, and layouts know start and end, not left and right.
- The name of the app is Selkie. "Seal" stands only in credits, license notices, history and where
  Seal's exports are imported.
- Cookies, passwords and proxies with a login never go to logs, crash reports or the clipboard
  (`String.withoutSecrets()`).
- [Conventional Commits](https://www.conventionalcommits.org/), small and about one thing.
