# Changelog

All notable changes to Selkie are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Posts with pictures, for example on TikTok and Instagram. Selkie shows what is in a post and saves
  the images, videos and music that you choose. This needs gallery-dl, which Selkie installs when you
  want it. It is not part of the app.
- QuickJS, which yt-dlp needs for YouTube's JavaScript challenges, and yt-dlp 2026.12.12.
- Errors in plain language, most of them with the one button that helps: sign in, update, choose
  another format or folder, make room. What yt-dlp has written stays behind "Details".
- If a website has changed or turns yt-dlp away because it is outdated, Selkie updates yt-dlp by itself
  and tries the download once more.
- Share or paste any text, and Selkie finds all the links in it. Until now, it only took several of
  them from the clipboard.
- Selkie says if you already have something, and opens it or downloads it again. It also says if the same
  is still on its way. In a playlist, one tap leaves out what you have.
- A quick settings tile that downloads the link in the clipboard. Android 13 and later can add it
  from the settings.
- The first page asks whether videos get the best quality or play everywhere, for example in WhatsApp.
- Backups: settings, folders, commands, saved links, the list of downloads and logins in one file.
  Logins are left out unless you choose them, and then the backup needs a password. The list of
  downloads that Seal has exported to a file can be restored as well.
- Home shows running, waiting, stopped and finished downloads in one list. The latest finished ones stay
  there, sorted by day, and filters appear if there are many. "Resume all" starts everything again that
  was canceled or interrupted.
- In the list of all downloads, several can be shared or downloaded again at once. "Undo" brings back
  what you have just removed, there and on Home.
- Downloads wait when the connection is lost and go on by themselves when it is back. If they wait for
  Wi-Fi, one tap lets them use mobile data.
- Selkie says when a Wi-Fi counts as mobile data, for example a hotspot. "Use it anyway" lets downloads go
  on there without your own mobile data. If a Wi-Fi wants you to sign in first, they wait for that.
- If a website asks for fewer requests, all downloads from there wait together, and Selkie says until when.
  A long playlist no longer ends with a hundred failures.
- Selkie says beforehand if a download does not fit on the phone. If the phone is full, downloads wait for
  space, say how much is missing and go on by themselves instead of failing one after the other.
- The page for when something does not work shows how much space stopped downloads take and frees it. Home
  can remove all of them at once.
- Selkie says if your proxy refuses it or cannot be reached, and if a video has not begun yet.
- If Android closes Selkie during a download, a silent notification says so some minutes later, with the
  reason if Android tells it. One tap resumes the download.
- "Stop recording" saves what there is of a live stream. Until then, Selkie shows how long and how large
  the recording is. If the connection breaks in between, the stream goes on in another file. Internet
  radio can be recorded in the same way.
- On Android 17, Selkie asks for access to your own network if a link or your proxy leads there.
- Setting "Prefer original audio", on by default. Dubbed versions no longer win because of their
  codec or resolution.
- A folder for images, and a check whether Selkie can save in a chosen folder.
- One notification for everything that is running, which Android 16 and later can also show in the
  status bar. Only a failed download makes a sound.
- Settings for contrast, animations and vibration.
- A page for updates of Selkie, yt-dlp and gallery-dl. It says what is new in Selkie, and you can skip
  a version that you do not want.
- The page for when something does not work goes step by step: update yt-dlp, sign in, clear the cache.
  If that does not help, it has everything that a bug report needs.
- Logins from another browser. Selkie reads the cookies.txt that extensions for Firefox and Chrome
  write. For each website you see when you were there last.
- A page for the download archive. It shows the entries, removes single ones and imports others from the
  clipboard.

### Changed

- Every page is new. The design follows Material 3 Expressive.
- Pages slide in from the side. When you go back, the page follows your finger and slides out there
  again.
- The title of a page moves into the bar at the top while you scroll.
- The progress of a download moves evenly, and its numbers stay long enough to be read. Selkie measures
  the speed by itself, because that of yt-dlp jumps up and down on YouTube.
- Buttons, icons, switches and numbers move when you touch them or when something has happened. The
  arrow of "Download" falls into its tray, the land goes round on the globe, and a small seal swims
  along with the download. Under "Animations" you can have fewer of them or none.
- A few pictures of the seal, by day in the light theme and at night in the dark one, in the colors
  that you have chosen. They live a little, and somebody answers when you tap them.
- The page for the look of the app shows what you change, and new colors fade in. On Android 12 and
  later, the app also starts in the theme that you have chosen there.
- What was called "Cookies" is now called "Logins".
- Most texts are new as well, so Selkie only speaks English and German for now. Another language comes
  back as soon as half of its texts are translated.
- The app is now called Selkie and has its own application ID, so it installs next to Seal.
- A new app icon, which also has a drawing for the colors of the wallpaper, and a new notification icon.
- Subtitles, formats and names of files have settings that explain themselves, with fewer dialogs.
- Subtitles also come in the language of the phone, unless you choose others.
- Videos and songs keep a picture when the website has deleted its own.
- Your own commands wait and run in the same list as all other downloads. Canceling stops ffmpeg and
  aria2c as well. If you correct a command, "Retry" runs the new one.
- An update of yt-dlp waits until no download is using it, and the new version has to start before it
  replaces the old one.
- The updater looks at Selkie's own releases, picks the file for the device's processor and
  checks its SHA-256.
- yt-dlp starts faster, so you see sooner what is behind a link.
- Looking up a link waits 15 seconds for an answer. If the connection breaks, Selkie tries up to
  three more times.
- Names of files are a little shorter, because yt-dlp adds something to them while it works.
- A crash report no longer contains links or names of files.
- A name and a password in a link stay out of the clipboard and of a backup without a password.
- A command can be pasted as it stands in a guide, with `yt-dlp` in front, a `\` at the end of a line
  and a link at the end.
- Android's own backup no longer takes cookies and the data of the web view along.
- The app is built for Android 17 (API 37) with Material 3 1.5.0. It still runs on Android 7.

### Fixed

- The phone stays awake while something is downloaded with the screen off.
- On some Samsung phones, apps stay blue although another color palette is chosen. Selkie has the right
  colors there.
- "Best quality" takes the largest version of a video, even if a smaller one has the newer codec.
- "Plays everywhere" no longer saves a video from YouTube in 360p only because the website has nothing
  larger in a single file.
- Restarting the app no longer loses the errors of failed downloads.
- Videos and clips are no longer cut off where the connection has broken.
- Clips of videos on X and of songs on SoundCloud no longer fail.
- In a part of a video, the subtitles fit what is said, and SponsorBlock only cuts out the advertisements
  in that part. Until now, both went by the times of the whole video.
- Failed downloads say whether looking up the link or downloading it went wrong. The two texts were
  swapped.
- Playlists: the button in the sheet downloads the type that is selected, not the one that was
  selected first.
- A link that is shared while the app is closed or while another sheet is open is not lost.
- Links without a space between them are recognized, and two links to the same video appear only
  once.
- Turning the phone right after "Download" no longer opens the sheet again.
- Cookies that belong to a website inside of another one no longer replace its own.
- Importing command templates adds them. The import compared the wrong list, so it never added
  anything. Shortcuts that are there already are not added twice.
- Subtitles that are chosen for a single video are embedded and converted as the settings say.
- A command that turns a saved video into something else, for example into sound, no longer deletes
  the video.
- If a finished download cannot be put into the list of all downloads, Selkie tries that once more. If
  it fails again, the log of the download says so.
- Selkie no longer leaves empty folders in "Download" when your files go somewhere else.
- If a website or your router does not answer for a while, the download tries again by itself after 1, 5
  and 15 minutes before it counts as failed. "Try now" does it at once.
- A long list of unfinished downloads no longer holds up the start of the app.
- If a website only lets browsers in, Selkie says so. On TikTok, gallery-dl tries it then if it is
  installed.
- If a file that yt-dlp and gallery-dl need to start is missing or damaged, Selkie unpacks everything
  again and goes on, and so does "Retry". Before, every download failed.
- If aria2c cannot download something, yt-dlp does it instead.
- Clips from YouTube (`youtube.com/clip/…`) no longer fail with "Out of memory".
- Playlists and channels on YouTube no longer fail while "Appear as the built-in browser" is on.
- Subtitles in several languages are loaded with a pause between them, so that websites refuse them
  less often.
- A song, a video or the recording of a live stream is saved without its cover if something is wrong
  with the picture. Until now it was downloaded and then lost.
- Music can be split into its chapters in every format, and each song has its own title, number, album,
  cover and length.
- Dolby sound (E-AC-3), FLAC and Opus in `.m4a` files no longer fail while their tags are written.
- A video is saved even if its subtitles cannot be converted or embedded. Those that do not fit into a
  video, such as the comments on BiliBili, lie next to it, and the others still get in.
- Names with emojis no longer fail on SD cards that do not take any. The files go there without them.
- Your own names for files can have signs such as `:` and `?` in them.
- A format that you have picked is also found if the website has given it another ID until the
  download starts. A sound always comes in the language that you have picked: YouTube numbers its
  languages anew each time, and another one could arrive without a word.
- If a website has a video in several parts that cannot be joined, each part is saved as a file. Until
  now nothing was saved, and neither was the sound of such a video if it has a cover. A part that is
  picked by itself has its own name, not the one of the whole video.
- If the connection breaks, internet radio no longer begins anew in the same file, and neither does a
  live stream with aria2c turned on. Until now, everything before that was lost.
- Links with characters such as "汉" or "ä" in them no longer fail on BiliBili and other websites.
- Links to a mix from the YouTube app open the mix. Until now, yt-dlp could not find it.
- A link to a channel on YouTube shows its videos, live streams and Shorts, and no longer only the
  names of these three lists.
- "Start right away" no longer downloads every video on a page that yt-dlp does not know, for
  example on a news page. You choose from them first.
- Logins also work on phones that keep the cookies of their browser in another place, for example some
  of Huawei.
- Music players show the songs of a playlist as one album, and a single song no longer gets its
  title as the album.
- Commands that leave the names of files to yt-dlp no longer fail with "File name too long", and neither
  do videos with many question marks or quotation marks in their title. A template of your own for
  names has to limit the ID as well.
- The speed limit says that it does not apply to parts of videos and live streams.
- A command that the download archive blocks can be downloaded anyway.
- Commands with `--exec` work, and so do options that write a file with a relative name.
- Parts of videos and live streams no longer go around a SOCKS proxy.
- BiliBili has all its formats again while "Appear as the built-in browser" is on.
- If a link leads to a login page, Selkie offers to sign in.
- Selkie looks for a newer yt-dlp in more cases in which the old one stumbles over a changed website.
- "Retry" downloads a video anew if one of its files was broken. Until now, it ended with the same error each
  time.
- Up to Android 10, "Retry" and "Resume all" ask for the permission to save files if it is missing.
- Selkie no longer closes when your phone is too full to save a command.
- A backup is saved even if Android has closed Selkie while you chose the place for it.
- A turned phone no longer forgets where you were on a page and what you have typed there.
- Unfinished downloads are kept when the list of downloads cannot be read.
- Notifications no longer show the title of a download in Incognito.
- A command with a playlist or several links says how many files are saved and how many videos failed.
- A command that stops early, for example with `--max-downloads`, no longer counts as failed.

### Removed

- Sponsor page and sponsor hints, links to Seal's Telegram channel, Matrix space and Weblate
  project, and the F-Droid build variant.

[Unreleased]: https://github.com/Brokoli5191/selkie/commits/main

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