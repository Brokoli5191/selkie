# Changelog

All notable changes to Selkie are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.2] - 2026-12-31

### Changed

- What is downloading comes first on Home, above the card about a new version.
- "Retry" is gone where it can't change anything, for example if you have downloaded something before.
  If Selkie doesn't know an error, "Retry" is the main button, and yt-dlp's own words are under
  "Details" as always.
- Selkie names three more errors: a file that is too large for an SD card, a command whose file name is
  too long, and websites for which yt-dlp needs a program that Selkie doesn't have.
- A size that is only an estimate says so, for example "about 39 MB".
- If you sort formats yourself and choose another one in the download sheet, the dialog says that this
  turns off your own sorting.
- Texts and icons line up on the page about folders and in hints.
- The raincoat on the page about Selkie no longer looks like a person.
- The page about Selkie and the README mention Google Safe Browsing. Android's web view uses it when you
  sign in to a website.

### Fixed

- Incognito downloads that failed or that you canceled are gone once you close Selkie. They came back at
  the next start.
- With a gray color palette and a higher contrast, texts and buttons are easy to read again.
- `~/` in your own commands leads to the folder for commands. Those files ended up where no other app
  can open them, and tapping one crashed Selkie.
- A command that you have renamed runs with its new text when you start it again.
- You can cancel a recording that waits for free space.
- On a full phone, Selkie no longer says that a download was removed although it is still there.
- Before you delete files, Selkie only counts those that still exist.
- If you leave the page while a backup is being restored, a message tells you how it went.
- If a website is so slow that Selkie stops looking at a post, you see that some of it may be missing.
- Downloads that were in the queue before you turned on Incognito still count for the download archive.
- New downloads show up on Home even if the clock of your phone was ahead for a while.
- "Today" turns into "Yesterday" at midnight, even while you are looking at it.
- The notification about running downloads changes its language as soon as Selkie does.

## [1.0.1] - 2026-12-30

### Fixed

- If the color palette of your phone is gray, Selkie is gray too. On some Samsung phones it was blue
  or turquoise.
- With a gray palette or a higher contrast in Android's settings, the pictures show day in the light
  theme and night in the dark one, and you can see the check mark on a switch.

## [1.0.0] - 2026-12-30

The first release of Selkie, an Android app that downloads videos, music and pictures. It is a fork
of Seal, and everything below is compared with Seal 2.0.0-alpha.5, the version it started from.

### Added

- Pictures, videos and music from posts, for example on TikTok and Instagram. You see what a post
  contains and choose what to save. This needs gallery-dl, which Selkie installs when you want it.
- Recordings of live streams and internet radio. "Stop recording" saves what has arrived so far.
  If the connection breaks, the recording goes on in a second file.
- Errors in plain language, most of them with a button that helps: sign in, update, choose another
  format or folder, free up space. yt-dlp's own output is under "Details".
- If a website has changed or turns yt-dlp away as outdated, Selkie updates yt-dlp and tries the
  download once more.
- Share or paste any text, and Selkie finds all the links in it.
- Selkie notices if you already have something, or if it is still downloading. In a playlist, one
  tap deselects everything you have.
- A quick settings tile that downloads the link in the clipboard.
- The first page asks whether videos should have the best quality or play everywhere, for example
  in WhatsApp.
- Backups with settings, folders, commands, saved links, the list of downloads and logins in one
  file. Logins are left out unless you choose them, and then the backup needs a password. Selkie
  can also restore the list of downloads that Seal exports to a file.
- Home shows running, waiting, stopped and finished downloads in one list. "Resume all" restarts
  what was canceled or interrupted, and failed downloads that another try can fix.
- In the list of all downloads, you can share several at once or download them again. "Undo"
  brings back what you have just removed.
- Downloads wait when the connection is lost and go on when it is back. If they are waiting for
  Wi-Fi, one tap lets them use mobile data.
- Selkie tells you when a Wi-Fi counts as mobile data, for example a hotspot, and lets you use it
  anyway.
- If a website asks for fewer requests, all downloads from it pause together, and Selkie shows
  until when. A long playlist no longer ends with a hundred failures.
- Selkie warns you if a download will not fit on the phone. When the phone is full, downloads wait
  and go on once there is enough space.
- A help page that goes step by step: update yt-dlp, sign in, clear the cache, free the space that
  stopped downloads take. If that does not help, it has everything a bug report needs.
- If Android closes Selkie during a download, a silent notification tells you a few minutes later.
  One tap resumes the download.
- On Android 17, Selkie asks for access to your local network if a link leads there.
- "Prefer original audio" is on by default. Dubbed versions no longer win because of their codec
  or resolution.
- A folder for images. Selkie also checks whether it can save to the folders you choose.
- One notification for everything that is running. Android 16 and later can show it in the status
  bar. Only failed downloads make a sound.
- QuickJS, the JavaScript engine that yt-dlp needs for YouTube.
- Three levels of contrast, and settings for animations and vibration.
- One page for updates of Selkie, yt-dlp and gallery-dl. It shows what is new in Selkie, and you
  can skip a version.
- Logins can be imported from another browser. Selkie reads the cookies.txt that extensions for
  Firefox and Chrome write. The list of logins shows when you last visited each website.
- A page for the download archive that shows the entries, removes single ones and imports others
  from the clipboard.
- A few pictures of the seal in your colors, by day in the light theme and at night in the dark
  one. They react when you tap them.

### Changed

- The app is now called Selkie and has its own application ID, so you can install it next to Seal.
  The app icon and the notification icon are new.
- Every page has been redesigned with Material 3 Expressive.
- Pages follow your finger all the way out when you go back.
- Buttons, icons and switches move when you touch them, and a small seal swims along with the
  progress. You can turn this down or off under "Animations".
- The progress moves evenly, and its numbers stay long enough to be read.
- "Cookies" are now called "Logins".
- Most texts are new, so Selkie only speaks English and German for now. Seal's other languages
  come back once half of their texts are translated.
- Subtitles also come in the language of your phone unless you choose others.
- Canceling one of your own commands also stops ffmpeg and aria2c. If you correct a command,
  "Retry" runs the new version.
- You can paste a command the way a guide shows it, with `yt-dlp` in front, a `\` at the end of a
  line and a link at the end.
- A yt-dlp update waits until no download is using yt-dlp. The new version has to start before it
  replaces the old one.
- Updates of the app come from Selkie's own releases, and their SHA-256 is checked.
- yt-dlp starts faster, so you see sooner what is behind a link.
- Looking up a link waits 15 seconds for an answer instead of 5. If the connection breaks, Selkie
  tries up to three more times.
- Crash reports no longer contain links or file names. A user name and password in a link stay out
  of the clipboard and out of backups without a password.
- Android's own backup no longer includes cookies and the data of the web view.
- The app targets Android 17 (API 37) and still runs on Android 7.

### Fixed

#### Downloads

- The phone stays awake while something is downloading with the screen off.
- Videos and clips are no longer cut off where the connection broke.
- If a website or your router does not answer for a while, the download tries again after 1, 5 and
  15 minutes before it counts as failed.
- "Retry" starts a video from scratch if one of its files was broken.
- Restarting the app no longer loses the errors of failed downloads.
- If the cover or the subtitles cannot be embedded, the download is saved without them instead of
  being lost.
- If a website has a video in several parts that cannot be joined, each part is saved as a file.
- Live streams with aria2c and internet radio no longer start over in the same file when the
  connection breaks.
- If aria2c cannot download something, yt-dlp does it instead.
- If a file that yt-dlp needs to start is missing or damaged, Selkie unpacks it again.

#### Formats

- "Best quality" takes the largest version of a video, even if a smaller one has the newer codec.
- "Plays everywhere" no longer saves YouTube videos in 360p only because there is nothing larger
  in a single file.
- A format you have picked is found again if the website has given it another ID by the time the
  download starts. The audio always has the language you have picked.
- Dolby audio (E-AC-3), FLAC and Opus in `.m4a` files no longer fail while their tags are written.

#### Links and playlists

- A link is no longer lost if you share it while the app is closed or another sheet is open.
- Links without a space between them are recognized, and two links to the same video appear only
  once.
- Links with characters such as "汉" or "ä" work on BiliBili and other websites.
- Links to a mix from the YouTube app open the mix. A link to a channel shows its videos, live
  streams and Shorts, not only the names of these three lists.
- "Start right away" no longer downloads every video on a page that yt-dlp does not know, for
  example on a news page. You choose from them first.
- The button in the sheet for a playlist downloads the type that is selected now, not the one that
  was selected first.
- YouTube playlists and the formats of BiliBili work while "Appear as the built-in browser" is on.
- Music players show the songs of a playlist as one album, and a single song no longer gets its
  title as the album.

#### Clips, chapters and subtitles

- Clips of videos on X and of songs on SoundCloud no longer fail, and neither do clips from
  YouTube (`youtube.com/clip/…`).
- In a clip, the subtitles fit what is said, and SponsorBlock only cuts out ads within the clip.
  Both used to go by the times of the whole video.
- Music can be split into its chapters in every format. Each song has its own title, number,
  album, cover and length.
- Subtitles in several languages are loaded with a pause between them, so websites refuse them
  less often.

#### Files and folders

- Names with emojis no longer fail on SD cards that do not accept them. The emojis are left out.
- Your own templates for file names can contain characters such as `:` and `?`. The ID in them now
  needs a length limit, like the title.
- A backup is saved even if Android closes Selkie while you choose the place for it.

#### Commands

- `--exec` works, and so do options that write a file with a relative name.
- A command that turns a saved video into something else, for example into audio, no longer
  deletes the video.
- Commands that leave the file names to yt-dlp no longer fail with "File name too long".
- A command that the download archive blocks can be downloaded anyway.
- A command that stops early, for example with `--max-downloads`, no longer counts as failed.
- Importing command templates adds them. The import compared the wrong list, so it never added
  anything.

#### Logins and privacy

- Cookies of a website that is embedded in another one no longer replace that one's own.
- Logins also work on phones that keep their browser's cookies in another place, for example some
  from Huawei.
- Clips and live streams no longer go around a SOCKS proxy.
- Notifications no longer show the title of a download in Incognito.

#### App

- Turning the phone keeps your place on a page and what you have typed. It no longer opens the
  sheet again right after "Download".

### Removed

- Sponsor page and sponsor hints, links to Seal's Telegram channel, Matrix space and Weblate
  project, and the F-Droid build variant.

[Unreleased]: https://github.com/Brokoli5191/selkie/compare/v1.0.2...main
[1.0.2]: https://github.com/Brokoli5191/selkie/releases/tag/v1.0.2
[1.0.1]: https://github.com/Brokoli5191/selkie/releases/tag/v1.0.1
[1.0.0]: https://github.com/Brokoli5191/selkie/releases/tag/v1.0.0

---

# Changelog of Seal

Selkie started from Seal's `main` branch after 2.0.0-alpha.5. Everything below this line is the
history of Seal, kept as it was.

All notable changes (starting from v1.7.3) to stable releases will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [v2.0.0][2.0.0] - unreleased

### Notable changes from v1.13

- Concurrent downloading
- Download queue
- User interface overhaul
- Large screen support
- Resume failed/canceled download
- Backup & restore unfinished tasks in the download queue
- Select from formats/playlists in Quick Download
- Predictive back animation support for Android 14+
- Bump up minimum API level to 24 (Android 7.0)

## [v1.13.0][1.13.0] - 2024-08-18

### Fixed

- Fix the issue where exported command templates could not be imported in v1.12.x
- Fix an unexpected behavior where multiple formats would be selected

### Change

- Update `youtubedl-android` to v0.16.1
- Update translations

## [v1.12.1][1.12.1] - 2024-04-17

### Added

* Add auto update interval for yt-dlp
* Cookies page now shows the current count of cookies stored in the database

### Fixed

* Intercept non-HTTP(s) URLs opened in WebView
* Videos are remuxed to mkv even when download subtitle is disabled
* Use MD2 ModalBottomSheetLayout in devices on API < 30
* Block downloads when updating yt-dlp

### Known issues

* TextFields(IME) fallback to plain character mode when showing a ModalBottomSheet
* yt-dlp might be broken if you tried to download something while it was
  updating (`bad local file header`). To fix it, you just need to update yt-dlp again

## [v1.12.0][1.12.0] - 2024-04-05

### Added

* Search from download history
* Search from subtitles in format selection page
* Export download history to file/clipboard
* Import download history from file/clipboard
* Re-download unavailable videos
* Download auto-translated subtitles
* Remember subtitle selection for next downloads
* Remux videos into mkv container for better compatibility
* Configuration for not using the download type in the last download
* Improve UI/UX for download error handling
* Add splash screen
* Haptic feedback BZZZTT!!1!

### Changed

* Long pressing on an item in download history now selects it
* Use nightly builds for yt-dlp by default
* Migrate `Slider` & `ProgressIndicator` to the new visual styles in MD3
* Use default display name from system for locales
* Metadata of videos is also embedded in the files now
* A few UI changes that I forgot

### Fixed

* Fix a permission issue when using Seal in a different user profile or private space
* Fix an issue where the text cannot be copied in the menu of the download history
* Display approximate file size for formats when there's no exact value available
* Fix an issue causes app to crash when the selected template is not available
* Custom command now ignore empty URLs, which means you can insert URLs along with arguments in
  command templates
* Fix an issue where some formats may be unavailable when downloading playlists

### Known issues

* TextFields(IME) fallback to plain character mode when showing a ModalBottomSheet
* ModalBottomSheet handles insets incorrectly on devices below API 30

## [v1.11.3][1.11.3] - 2024-01-22

### Added

* Merge multiple audio streams into a single file
* Allow downloading with cellular network temporarily

### Fixed

* App creates duplicated command templates on initialization
* Cannot make video clip in FormatPage

## [v1.11.2][1.11.2] - 2024-01-06

### Added

* Keep subtitles files after embedding into videos
* Force all connections via ipv4
* Prefer vp9.2 if av1 hardware decoding unavailable
* Add system locale settings for Android 13+

### Fixed

* User agent gets enabled when refreshing cookies
* Restrict filenames not working in custom commands

### Changed

* Transition animation should look more smooth now

## [v1.11.1][1.11.1] - 2023-12-16

### Added

* Add `--restrict-filenames` option in yt-dlp
* Add playlist title as an option for subdirectory
* Add more thanks to sponsors

### Fixed

* Fix some minor UI bugs
* Fix an issue causing error when parsing video info

## [v1.11.0][1.11.0] - 2023-11-18

### Added

* Custom output template (`-o` option in yt-dlp)
* Export cookies to a text file
* Make embed metadata in audio files optional
* Add the ability to record download archive, and skip duplicate downloads
* Add cancel button to the download page
* Add input chips for sponsorblock categories
* Add subtitle selection dialog in format page, make auto-translated subtitles available in subtitle
  selection
* Add more thanks to sponsors

### Changed

* Move the directory for storing temporary files to external storage (`Seal/tmp`)
* Change the default output template to `%(title)s.%(ext)s`
* Temporary directory now are enabled by default for downloads in general mode
* Move actions in format page to dropdown menu
* Download subtitles are now available when downloading audio files
* `android:enableOnBackInvokedCallback` is changed to `false` due to compatibility issues

### Fixed

* Fix an issue causes sharing videos to fail on certain devices
* Fix an issue causes uploader marked as null, make uploader_id as a fallback to uploader
* Fix an issue when a user performs multiple clicks causing duplicate navigating behaviors

### Removed

* Custom prefix for output template has been removed, please migrate to custom output template

## [v1.10.0][1.10.0] - 2023-08-30

### Added

**Subtitles**

* Convert subtitles to another format
* Select subtitle language in format selection

**Format selection**

* Display icons(video/audio) on `FormatItem`s
* Split video by chapters
* Select subtitle to download by language names/codes

**Custom commands**

* Create custom command tasks in the Running Tasks page
* Configure download directory separately for custom command tasks
* Select multiple command templates to export & remove

**Cookies**

* Add `CookiesQuickSettingsDialog` for refreshing & configuring cookies in configuration menu
* Add user agent header when downloading with cookies enabled

**Other New Features & UI Improvements**

* Show `PlainToolTip` when long-press on `PlaylistItem`
* Add monochrome theme
* Add proxy configuration for network connections
* Add translations in Swedish and Portuguese

### Fixed

* App crashes when being opened in the system share sheet
* Video not shown in YouTube playlist results
* Cookies cannot be disabled after clearing cookies
* Hide video only formats when save as audio enabled
* Parsing error with decimal value in width/height
* Audio codec preference not works as expected
* Could not fetch video info when `originalUrl` is null

### Changed

**Notable Changes**

* Upgrade target API level to 34 (Android 14)
* Preferred video format changed to two options: Legacy and Quality
* UI improvements to the configuration dialog

**Other Changes**

* Update `ColorScheme`s and components to reflect the new MD3 color roles
* Update youtubedl-android version, added pycryptodomex to the library
* Move Video formats to the bottom of the `FormatPage`
* Notifications now are enabled by default
* Minor UI improvements & changes

## [v1.9.2][1.9.2] - 2023-04-27

### Fixed

* Fix a bug causing Incognito mode not working in v1.9.1
* Fix misplaced quality tags in `AudioQuickSettingsDialog`
* Fix mismatched formats when using Save as audio & Download playlist

## [v1.9.1][1.9.1] - 2023-04-11

### Added

* Add Sponsor page: You can now support this app by sponsoring on GitHub!

### Fixed

* Fix a bug causing warnings not shown in logs of completed custom command tasks
* Fix a bug causing videos not scanned into media library when private mode is enabled

### Changed

* Move the directory for temporary files to `cacheDir`

## [v1.9.0][1.9.0] - 2023-03-12

### Added

* Add Preview channel for auto-updating
* Add an option to update to Nightly builds of yt-dlp
* Add a dialog for F-Droid builds in auto-update settings
* Add a switch for auto-updating yt-dlp
* Add the ability to share files in `VideoDetailDrawer`
* Add a badge to the icon to indicate the count of running processes
* Add a switch for disabling the temporary directory
* Add format & quality preference for audio
* Add custom format sorter
* Add the ability to clip video and audio in `FormatSelectionPage` (experimental)
* Add the ability to edit video titles in `FormatSelectionPage` before downloading
* Add the ability to share the thumbnail url in `FormatSelectionPage`
* Implement a new method to extract cookies from the `WebView` database

### Changed

- Change the operation of open link to long pressing the link button in `VideoDetailDrawer`
- Change the thread number range of multi-threaded download to 1-24
- Change the status bar icon to filled icon
- Change the quick settings for media format in the configuration dialog

### Fixed

- Fix a bug causing high-quality audio not downloaded with YT Premium cookies & YT Music URLs
- UI bug in `ShortcutChip` with long template
- Fix a bug causing empty subtitle language breaks downloads
- Fix an issue causing specific languages not visible in system settings on Android 13+
- Fix a UI bug in the format selection page
- Fix a bug causing app to crash when toasting in Android 5.0
- Fix a UI bug causing LTR texts to display incorrectly in RTL locale environment
- Add legacy app icon for API 21~25

### Known issues

- Cookies may not work as expected in some devices, please try to re-generate cookies after this
  occurs. File an issue on GitHub with your device info when experience errors.

## [v1.8.2][1.8.2] - 2023-02-10

### Fixed

- Trimmed ASCII characters filename
- Unexpected error when downloading multiple video to SD card with quick download
- Error when cropping vertical thumbnails as artwork
- ID conflicts when importing custom templates

### Changed

- Add `horizontalScroll` to `LogPage`
- Revert the URL intent filters

## [v1.8.1][1.8.1] - 2023-02-01

### Fixed

- App crashes when downloading in private mode
- Unexpected ImeActions in TextFields
- Disable SD card download when the directory is not set
- Localized strings for file size texts

## [v1.8.0][1.8.0] - 2023-01-29

### Added

- Download to SD card
- Quick download in parallel
- Task dashboard & log page for custom commands
- Custom shortcuts for command templates
- Subtitle preferences
- Apply `--embed-chapters` for video downloads by default
- New color schemes for UI theming

### Changed

- New transition animation between destinations
- Change `minSdkVersion` to 21 (Android 5.0)
- Accessibility improvements to components
- Revert playlist items limit in v1.7.3
- Scan the download directory to the system media library after running commands
- Change the LongClick operations of `FormatItem` to share the stream URLs

## [v1.7.3][1.7.3] - 2023-01-10

### Fixed

- `Webview` captures Cookies from wrong domains
- Notifications of custom commands remain unfinished status
- App crashes when fails to parse video info for format selection
- App crashes when parsing channel info for playlist download

### Added

- Tips about streams merging in `FormatSelectionPage`

### Changed

- Playlist results are limited to 200 videos

[1.7.3]: https://github.com/JunkFood02/Seal/releases/tag/v1.7.3

[1.8.0]: https://github.com/JunkFood02/Seal/releases/tag/v1.8.0

[1.8.1]: https://github.com/JunkFood02/Seal/releases/tag/v1.8.1

[1.8.2]: https://github.com/JunkFood02/Seal/releases/tag/v1.8.2

[1.9.0]: https://github.com/JunkFood02/Seal/releases/tag/v1.9.0

[1.9.1]: https://github.com/JunkFood02/Seal/releases/tag/v1.9.1

[1.9.2]: https://github.com/JunkFood02/Seal/releases/tag/v1.9.2

[1.10.0]: https://github.com/JunkFood02/Seal/releases/tag/v1.10.0

[1.11.0]: https://github.com/JunkFood02/Seal/releases/tag/v1.11.0

[1.11.1]: https://github.com/JunkFood02/Seal/releases/tag/v1.11.1

[1.11.2]: https://github.com/JunkFood02/Seal/releases/tag/v1.11.2

[1.11.3]: https://github.com/JunkFood02/Seal/releases/tag/v1.11.3

[1.12.0]: https://github.com/JunkFood02/Seal/releases/tag/v1.12.0

[1.12.1]: https://github.com/JunkFood02/Seal/releases/tag/v1.12.1

[1.13.0]: https://github.com/JunkFood02/Seal/releases/tag/v1.13.0