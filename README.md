<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="">

# Selkie

Auf Deutsch: [README.de.md](README.de.md)

Selkie is an Android app that saves videos, audio and pictures from websites. Share a link with it
from any other app and choose what you want. You find the files in your gallery or music app.

It is an independent fork of [Seal](https://github.com/JunkFood02/Seal) and not affiliated with Seal
or its author.

<p>
  <img src="docs/screenshots/en/home.png" width="24%" alt="Home with a running download and two that are waiting">
  <img src="docs/screenshots/en/video.png" width="24%" alt="The sheet for a video, with a choice between video and audio">
  <img src="docs/screenshots/en/images.png" width="24%" alt="The sheet for a post with eight pictures, all of them selected">
  <img src="docs/screenshots/en/history.png" width="24%" alt="The list of all downloads with the dark theme">
</p>

> [!IMPORTANT]
> Version 1.0.0 is still a release candidate. It passes its automated tests, and in an emulator it has
> downloaded a video and a picture from a test server. Nobody has gone through the
> [checklist for a real phone](docs/DEVICE_TEST.md) yet.

## What it does

[yt-dlp](https://github.com/yt-dlp/yt-dlp) gets the videos and the audio. It knows a
[long list of websites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md) and can also
load whole playlists. You can leave the format to Selkie or pick it by hand, cut out a part and take
subtitles along. If a video also has dubbed versions, you get the original language.

[gallery-dl](https://github.com/mikf/gallery-dl) gets the pictures out of posts, for example on
TikTok, Instagram, X or Reddit. Selkie shows what is in the post, and you take all of it or only the
pictures that you like. gallery-dl is not a part of the app. Selkie asks you before it installs it,
which means a download of about 2 MB.

- Videos, audio and pictures each have a folder of their own. If you want, Selkie also makes
  subfolders for websites and playlists.
- Downloads go on while the screen is off. If the connection breaks, they wait for it. They only use
  mobile data if you allow that.
- When a download fails, Selkie tells you in plain words what is wrong and gives you the button that
  helps, "Sign in" for example. The original log is still there for whoever wants to read it.
- Websites change all the time. If yt-dlp no longer understands one of them, Selkie updates it and
  tries once more.
- You can paste a text with many links in it. There is also a tile for the quick settings that takes
  the link from the clipboard.
- If you already have a file, Selkie tells you before it downloads it again.
- A backup brings your settings, commands and history to another phone. Your logins can go into it as
  well, and then it is always encrypted.
- Commands of your own, SponsorBlock, aria2c, proxies and a download archive are there for those who
  know what to do with them.

Selkie has no ads and collects no data. It connects to the websites of your links, to GitHub for
updates, to pypi.org and files.pythonhosted.org for gallery-dl and, only if you turn on SponsorBlock,
to sponsor.ajay.app.

Copy protection (DRM) stays what it is: Selkie cannot save anything from Netflix or Spotify. What else
you may download depends on the law in your country and on what the author allows.

## How it differs from Seal

Selkie began with Seal's `main` branch of December 2026 and keeps its complete history. These things
are different now:

- Every page is new.
- Pictures from posts, backups that also hold settings and logins, errors in plain words, the tile and
  the hint for files that you already have were not in Seal.
- yt-dlp is newer, and the app contains the JavaScript engine that yt-dlp needs for YouTube by now.
- Selkie speaks English and German. The other languages of Seal are still in the app, but about nine of
  ten texts are new and appear in English there. You can [help translate them](docs/TRANSLATING.md).
- Selkie is not on F-Droid.

You can install both apps at the same time. In Seal, save your history to a file and restore it in
Selkie under Settings > Backup. Commands and shortcuts go through the clipboard: export them in Seal,
turn on Settings > Commands > "Use your own yt-dlp commands" in Selkie and tap "Import from
clipboard". For the download archive, copy its text in Seal and import it under Settings >
Downloads > Download archive.

## Installation

1. Download the APK from the [releases](https://github.com/Brokoli5191/selkie/releases). The one with
   `arm64-v8a` in its name is right for nearly every phone. If it does not install, take `universal`,
   which is more than three times as large.
2. Open it. Android may ask you first whether your browser is allowed to install apps.

After that, Selkie looks for new versions by itself and installs them when you say so. The checksums
of all files are in `SHA256SUMS.txt`. There are no other official places to get Selkie from.

## Android versions

Selkie runs on Android 7.0 (API 24) and later. Some things need a newer version:

| | Since |
| --- | --- |
| Colors from your wallpaper | Android 12 |
| A button in the settings that adds the tile. Before that, you find it when you edit the quick settings. | Android 13 |
| Progress in the status bar | Android 16 |

There is one known problem. If a phone uses memory pages of 16 KB, FFmpeg will probably not start,
because some of its libraries are built for 4 KB. Then Selkie cannot put picture and sound together.
On some Pixel phones you can turn these pages on in the developer options.

## Building

You need JDK 21 and the Android SDK.

```sh
./gradlew :app:assembleGenericDebug
```

[CLAUDE.md](CLAUDE.md) has the other commands and a map of the code. The reasons behind it are in
[docs/DECISIONS.md](docs/DECISIONS.md). If you want to report a bug or send a pull request, read
[CONTRIBUTING.md](CONTRIBUTING.md) first.

## Credits

- [Seal](https://github.com/JunkFood02/Seal) by [JunkFood02](https://github.com/JunkFood02) and its
  contributors, without which there would be no Selkie
- [yt-dlp](https://github.com/yt-dlp/yt-dlp) and [gallery-dl](https://github.com/mikf/gallery-dl),
  which do the downloading
- [youtubedl-android](https://github.com/yausername/youtubedl-android), which brings Python,
  [FFmpeg](https://ffmpeg.org/), [aria2](https://aria2.github.io/) and
  [QuickJS](https://bellard.org/quickjs/) to Android
- [Monet](https://github.com/Kyant0/Monet) by Kyant for the colors, and
  [Material Symbols](https://fonts.google.com/icons) for the icons

The app shows the complete list with all licenses under Settings > About.

## License

[GNU General Public License v3.0](LICENSE), the same as Seal.

gallery-dl has the license GPL-2.0-only, which does not go together with that. This is why Selkie
does not contain it. It downloads gallery-dl when you ask for it and runs it as a program of its own.
