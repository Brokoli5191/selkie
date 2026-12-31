<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/readme/header.en.dark.svg">
    <img src="docs/readme/header.en.svg" width="100%" alt="Selkie: Throw me a link. A gull carries a chain link across the sea, and a seal looks up at it.">
  </picture>
</p>

<p align="center">Selkie downloads videos, music and pictures to your Android phone.</p>

<p align="center">
  <a href="https://github.com/Brokoli5191/selkie/releases/latest"><img src="docs/readme/download.en.svg" height="46" alt="Download"></a>&nbsp;
  <a href="README.de.md"><img src="docs/readme/language.en.svg" height="46" alt="Auf Deutsch"></a>
</p>

<p align="center">
  <a href="https://github.com/Brokoli5191/selkie/releases/latest"><img src="https://img.shields.io/github/v/release/Brokoli5191/selkie?label=Release&amp;style=flat&amp;labelColor=23363F&amp;color=F0AE3A&amp;logo=github&amp;logoColor=white" alt="Release"></a>
  <a href="https://github.com/Brokoli5191/selkie/releases"><img src="https://img.shields.io/github/downloads/Brokoli5191/selkie/total?label=Downloads&amp;style=flat&amp;labelColor=23363F&amp;color=F0AE3A&amp;logo=github&amp;logoColor=white" alt="Downloads"></a>
  <a href="#installation"><img src="https://img.shields.io/badge/Android-7.0%2B-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=android&amp;logoColor=white" alt="Android 7.0+"></a>
  <a href="docs/TRANSLATING.md"><img src="https://img.shields.io/badge/Languages-English%2C%20German-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=googletranslate&amp;logoColor=white" alt="Languages"></a>
  <br>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=gnu&amp;logoColor=white" alt="License"></a>
  <a href="https://github.com/Brokoli5191/selkie/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Brokoli5191/selkie/ci.yml?branch=main&amp;label=CI&amp;style=flat&amp;labelColor=23363F&amp;logo=githubactions&amp;logoColor=white" alt="CI"></a>
  <a href="https://github.com/Brokoli5191/selkie/commits/main"><img src="https://img.shields.io/github/last-commit/Brokoli5191/selkie?label=Last%20commit&amp;style=flat&amp;labelColor=23363F&amp;color=F0AE3A&amp;logo=git&amp;logoColor=white" alt="Last commit"></a>
  <a href="https://m3.material.io"><img src="https://img.shields.io/badge/Material%203-Expressive-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=materialdesign&amp;logoColor=white" alt="Material 3 Expressive"></a>
</p>

<p align="center">
  <img src="docs/screenshots/en/tiles.png" width="100%" alt="Six pages of the app: a running download, the pictures of a post, a playlist, the formats of a video, an error with the button that helps, and the page for the colors">
</p>

## What it does

- Saves videos and audio with [yt-dlp](https://github.com/yt-dlp/yt-dlp), which supports a
  [long list of websites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md). You can also
  get whole playlists, just a part of a video, or its subtitles.
- Saves pictures with [gallery-dl](https://github.com/mikf/gallery-dl), for example from posts on TikTok,
  Instagram, X or Reddit. That is an extra download of about 2 MB, and Selkie asks first.
- Keeps downloading while the screen is off and waits when the connection drops. It only uses mobile data
  if you let it.
- Updates yt-dlp and tries again when a website has changed and the old version can't read it anymore.
- Downloads the link you just copied when you tap its tile in the quick settings.
- Tells you if you already have a file.
- Runs your own yt-dlp commands and supports SponsorBlock, aria2c, proxies and a download archive.
- Has no ads and no tracking.

Selkie can't save anything with copy protection (DRM), so Netflix and Spotify don't work. What else you
may download depends on the law in your country and on what the author allows.

<details>
<summary>Which servers Selkie connects to</summary>

The websites behind your links, GitHub for updates, pypi.org and files.pythonhosted.org for gallery-dl, and
sponsor.ajay.app if you turn on SponsorBlock. When you sign in to a website, Android's web view checks its
pages with Google Safe Browsing.
</details>

## Installation

Download the APK from the [latest release](https://github.com/Brokoli5191/selkie/releases/latest) and open
it. For almost every phone, that is the file with `arm64-v8a` in its name. `universal` runs on everything
but is more than three times the size. Android may ask whether your browser is allowed to install apps.
After that, Selkie finds new versions by itself.

You need Android 7.0 or later. Colors from your wallpaper need Android 12, and progress in the status bar
needs Android 16.

<details>
<summary>Known problem with 16 KB memory pages</summary>

FFmpeg probably won't start on phones that use them, because some of its libraries are built for 4 KB.
Selkie then can't put picture and sound together. Some Pixel phones let you turn these pages on in the
developer options.
</details>

## Selkie and Seal

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/readme/land.dark.svg">
  <img src="docs/readme/land.svg" align="right" width="300" alt="A raincoat, boots and a lantern on a beach. The footprints end at a seal.">
</picture>

In Scottish folklore, a selkie is a seal that takes off its skin on land and becomes human. This one is an
independent fork of [Seal](https://github.com/JunkFood02/Seal), not affiliated with Seal or its author. It
started from Seal's code in December 2026 and keeps the whole commit history.

Every page has been redesigned since then. Pictures from posts, live stream recordings, error messages in
plain words, the quick settings tile, and backups with settings and logins are new. The app also includes the
JavaScript engine that yt-dlp now needs for YouTube.

Selkie speaks English and German. Seal's other languages come back once half of their texts are translated.

<details>
<summary>Moving from Seal to Selkie</summary>

You can have both apps installed at the same time.

- List of downloads: in Seal, export a "Full backup" to a file. Restore it in Selkie under Settings > Backup.
- Command templates and shortcuts: in Seal, export them to the clipboard. In Selkie, go to Settings >
  Commands, turn on "Use your own yt-dlp commands" and tap "Import from clipboard".
- Download archive: in Seal, copy its text. Import it in Selkie under Settings > Downloads > Download archive.
</details>

## Helping

[CONTRIBUTING.md](CONTRIBUTING.md) explains how to report a bug and how to build the app.
[docs/TRANSLATING.md](docs/TRANSLATING.md) explains how to add a language.

## Credits and license

Selkie is made by [Brokoli5191](https://github.com/Brokoli5191). It would not exist without
[Seal](https://github.com/JunkFood02/Seal) by [JunkFood02](https://github.com/JunkFood02) and its
contributors. [yt-dlp](https://github.com/yt-dlp/yt-dlp) and
[gallery-dl](https://github.com/mikf/gallery-dl) do the downloading.
[youtubedl-android](https://github.com/yausername/youtubedl-android) brings Python,
[FFmpeg](https://ffmpeg.org/), [aria2](https://aria2.github.io/) and
[QuickJS](https://bellard.org/quickjs/) to Android. The colors come from
[Monet](https://github.com/Kyant0/Monet) by Kyant, the icons from
[Material Symbols](https://fonts.google.com/icons). The app has the full list with all licenses under
Settings > About.

Selkie is licensed under the [GNU General Public License v3.0](LICENSE), like Seal. gallery-dl is
GPL-2.0-only, and the two licenses are not compatible. That is why gallery-dl is not part of Selkie. The app
downloads it when you ask for it and runs it as a separate program.
