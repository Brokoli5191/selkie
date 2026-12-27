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
