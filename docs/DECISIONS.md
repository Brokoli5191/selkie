# Decisions

One line per decision that the task left open. Newest milestone last.

## Milestone 1: import and rename

- Upstream's workflows, fastlane store texts, translated READMEs, `.idea` folder and code of conduct (its contact is Seal's author) are gone. Selkie writes its own where it needs them.
- The `fdroid` flavor is gone, because Selkie is only published on GitHub. `githubPreview` stays, so a preview can be installed next to the release.
- Room keeps schema version 5 as its starting point and drops versions 1 to 4, because no Selkie installation can have them. Every change from here on gets a migration.
- The app version lives in `gradle.properties` as `selkie.version`. The release workflow overrides it, and `buildSrc` derives the version code from it.
- The updater reads the version from the release's tag and takes only a file whose name ends in the exact ABI, otherwise the universal one. Unknown version suffixes are ignored instead of guessed.
- The updater compares the APK with the SHA-256 that GitHub reports for it and deletes it when they differ.
- Whoever runs a release candidate gets the pre-release channel by default, otherwise a tester would never hear about the next candidate.
- In languages that wrote "Seal" in their own script (Bengali, Hindi, Malayalam, Punjabi) the name is now "Selkie" in Latin letters, like the app name on the home screen.
- The link to help translate is gone together with Weblate. Selkie has no translation platform yet.

## Milestone 2: toolchain, yt-dlp library, one download engine

- `targetSdk` is 37. The behavior changes that matter here (edge-to-edge, foreground service types, permissions for local networks, resizable windows) are covered or do not apply.
- The Gradle heap is 3 GB. With 4 GB a build and its tests did not fit into a machine with 16 GB.
- The old `Downloader` object and `DownloaderV2` are both gone. One new `Downloader` holds the queue, and videos, playlists, shared links and custom commands all go through it.
- Selkie starts yt-dlp itself instead of through `YoutubeDL.execute()`. The library reads the output character by character without telling the two streams apart, and it kills only its own child, so ffmpeg and aria2c would go on after a cancel. The command line and the environment are the same as in the library.
- A yt-dlp release is bundled at build time with a fixed version and SHA-256 and replaces the one inside the library. The version from the library is from November 2025, and it cannot solve YouTube's current JavaScript challenges.
- `--ignore-config` is always passed, because yt-dlp also looks for a configuration in the download folder, where other apps can write.
- Every task has a folder of its own for unfinished files. Files move to the folders of the user when all of them are complete, so a gallery never shows half a video, and a stopped download finds its parts again.
- Finished files that would overwrite others get a number, together with their subtitles.
- yt-dlp gets a private copy of `cookies.txt` for each process, because it writes to that file when it ends. The original lies in `noBackupFilesDir`.
- A playlist entry is downloaded through its own link if it has one, otherwise through the playlist and its position.
- A shared link that turns out to be a playlist downloads nothing and says so, instead of fetching a whole channel by accident.
- There are two notification channels, one for running downloads and one for results. Both are silent, because nobody wants a sound for each video of a playlist.
- Tasks that ran when the app was closed come back as "interrupted" with a button to go on. They do not start by themselves, because the app may have been closed on purpose.
- Whether the phone decodes AV1 is asked when it matters and no longer stored as a setting.
- `accompanist-permissions` stays until the redesign, it is not deprecated.

## Milestone 3: fixes

- The processor is kept awake while a task runs or waits for its turn, but not while the queue only waits for a network. The foreground service stays in both cases, otherwise Android could close the app before the network is back.
- An update of yt-dlp holds back new tasks for ten minutes at most. A recording can run for hours, and the rest of the queue does not have to wait for it. The files are then swapped at the next moment in which no yt-dlp process runs.
- The automatic update of yt-dlp only begins while nothing is running. Whoever presses "Update" can do it at any time.
- A nightly build never replaces a newer release, because there are days without one. Going back from nightly to stable installs the release, even if it is older.
- `--cache-dir` is passed as asked. On a computer it made no difference that could be measured, so nothing in the app promises more speed.
- `lang` in front of the sorter is not enough for videos: on YouTube, a small file with picture and original sound would win over the large picture, which has no language. So Selkie also asks for `bv+ba[language_preference>0]` first and falls back to yt-dlp's own `bv*+ba/b`.
- A format that is suggested and kept is not passed on as a fixed ID, so the settings for conversion still apply. Formats picked by hand are taken as they are.
- If a website does not answer although the phone is online, that is an error. If the phone has lost its connection, or loses it within a second, the task waits and goes on by itself.
- After a restart, tasks that waited for a network go on. Tasks that ran or were queued come back as interrupted.
- Unfinished files lie in `Download/Selkie/.tmp`. The dot hides them from galleries and file managers.
- The notification also has "Cancel all" if more than one download is active, and at most 20 results stay visible, because Android ignores an app's notifications after the fiftieth.
- An exported `cookies.txt` stays as it is if WebView's database cannot be read, so nobody is logged out by that.
- The arguments for yt-dlp are tested with the bundled yt-dlp against a local server. These tests are skipped on computers without Python, mutagen or ffmpeg, but not on GitHub.

## Milestone 4: CI and releases

- The workflows use the `basic` cache of `gradle/actions`. The default one is closed source and has its own terms of use.
- CI keeps one debug APK for `arm64-v8a`. All five together would have more than 600 MB for every push.
- The release job that builds may only read the repository. A second job that runs no project code gets the write permission and publishes the files.
- The signing key reaches Gradle through environment variables, never through a file in the workspace or an argument that shows up in the log.
- A release that already has a tag is refused before anything is built.
- `scripts/check-release.sh` checks package, version code, signature and ABI of every APK before anything is published.

## Milestone 5: Design system

- The signature is one cut-off upper corner, like the dog-ear on a file icon. The main action has it. Where no main action is in view, the chosen one of a group may have it.
- All corners are tokens in `SelkieShapes`. The shapes are a class of our own, because the ones in Compose cannot change from a round corner into a cut one.
- Screens have a title of their own that scrolls with the list. The large app bars of Material 3 have a fixed height and cut the title off at 200 % font size.
- Text has no extra space between the letters. Material Design adds some, One UI does not.
- Without dynamic color the app is water blue, the color of the water in the app icon. Seven other colors can be chosen.
- Contrast "Same as Android" reads Android's own setting on Android 14 and later. The colors of the wallpaper contain it already, so nothing is added to them.
- Animations "Fewer" fades things instead of moving them. "Off" also stops animations inside of components that know nothing of the setting.
- Icons are single Material Symbols (Rounded, weight 500, Apache 2.0) instead of `material-icons-extended`, which is not maintained any more.
- `LoadingIndicator`, bottom sheets and tooltips are still experimental in Material 3 1.5.0. Each has one wrapper in `ui/component/experimental`. `MaterialShapes` is not used.
- New strings go into one file for each area, such as `strings_appearance.xml`.
- Screenshot tests draw their sample pictures themselves, so no picture in the repository belongs to somebody else.
