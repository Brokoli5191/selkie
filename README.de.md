<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/readme/header.de.dark.svg">
    <img src="docs/readme/header.de.svg" width="100%" alt="Selkie: Her mit dem Link. Eine Möwe trägt ein Stück Kette übers Meer, und eine Robbe schaut zu ihr hinauf.">
  </picture>
</p>

<p align="center">Selkie lädt Videos, Musik und Bilder auf dein Android-Handy.</p>

<p align="center">
  <a href="https://github.com/Brokoli5191/selkie/releases/latest"><img src="docs/readme/download.de.svg" height="46" alt="Herunterladen"></a>&nbsp;
  <a href="README.md"><img src="docs/readme/language.de.svg" height="46" alt="In English"></a>
</p>

<p align="center">
  <a href="https://github.com/Brokoli5191/selkie/releases/latest"><img src="https://img.shields.io/github/v/release/Brokoli5191/selkie?label=Release&amp;style=flat&amp;labelColor=23363F&amp;color=F0AE3A&amp;logo=github&amp;logoColor=white" alt="Release"></a>
  <a href="https://github.com/Brokoli5191/selkie/releases"><img src="https://img.shields.io/github/downloads/Brokoli5191/selkie/total?label=Downloads&amp;style=flat&amp;labelColor=23363F&amp;color=F0AE3A&amp;logo=github&amp;logoColor=white" alt="Downloads"></a>
  <a href="#installation"><img src="https://img.shields.io/badge/Android-7.0%2B-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=android&amp;logoColor=white" alt="Android 7.0+"></a>
  <a href="docs/TRANSLATING.md"><img src="https://img.shields.io/badge/Sprachen-Deutsch%2C%20Englisch-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=googletranslate&amp;logoColor=white" alt="Sprachen"></a>
  <br>
  <a href="LICENSE"><img src="https://img.shields.io/badge/Lizenz-GPL--3.0-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=gnu&amp;logoColor=white" alt="Lizenz"></a>
  <a href="https://github.com/Brokoli5191/selkie/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Brokoli5191/selkie/ci.yml?branch=main&amp;label=CI&amp;style=flat&amp;labelColor=23363F&amp;logo=githubactions&amp;logoColor=white" alt="CI"></a>
  <a href="https://github.com/Brokoli5191/selkie/commits/main"><img src="https://img.shields.io/github/last-commit/Brokoli5191/selkie?label=Letzter%20Commit&amp;style=flat&amp;labelColor=23363F&amp;color=F0AE3A&amp;logo=git&amp;logoColor=white" alt="Letzter Commit"></a>
  <a href="https://m3.material.io"><img src="https://img.shields.io/badge/Material%203-Expressive-F0AE3A?style=flat&amp;labelColor=23363F&amp;logo=materialdesign&amp;logoColor=white" alt="Material 3 Expressive"></a>
</p>

<p align="center">
  <img src="docs/screenshots/de/tiles.png" width="100%" alt="Sechs Seiten der App: ein laufender Download, die Bilder eines Beitrags, eine Playlist, die Formate eines Videos, ein Fehler mit dem passenden Button und die Seite für die Farben">
</p>

## Was Selkie kann

- Videos und Audio kommen über [yt-dlp](https://github.com/yt-dlp/yt-dlp), und das kennt
  [sehr viele Websites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md). Ganze Playlists,
  Ausschnitte und Untertitel gehen auch.
- Bilder kommen über [gallery-dl](https://github.com/mikf/gallery-dl), zum Beispiel aus Beiträgen auf
  TikTok, Instagram, X oder Reddit. Das ist ein eigener Download von rund 2 MB, und Selkie fragt dich vorher.
- Downloads laufen weiter, wenn der Bildschirm aus ist, und warten, wenn die Verbindung abbricht. Mobile
  Daten verwenden sie nur, wenn du das erlaubst.
- Hat sich eine Website geändert und yt-dlp kommt nicht mehr mit, holt Selkie die neueste Version und
  probiert es noch einmal.
- Eine Kachel in den Schnelleinstellungen lädt den Link herunter, den du gerade kopiert hast.
- Hast du eine Datei schon, sagt dir Selkie das vorher.
- Wer sich auskennt, kann eigene yt-dlp-Befehle, SponsorBlock, aria2c, Proxys und ein Download-Archiv
  verwenden.
- Werbung und Tracking gibt es nicht.

An Kopierschutz (DRM) kommt Selkie nicht vorbei, von Netflix oder Spotify lässt sich also nichts
speichern. Was du sonst herunterladen darfst, hängt vom Gesetz in deinem Land ab und davon, was der
Urheber erlaubt.

<details>
<summary>Mit welchen Servern sich Selkie verbindet</summary>

Mit den Websites hinter deinen Links, für Updates mit GitHub, für gallery-dl mit pypi.org und
files.pythonhosted.org, und mit sponsor.ajay.app, falls du SponsorBlock einschaltest. Meldest du dich auf
einer Website an, prüft die WebView von Android deren Seiten mit Google Safe Browsing.
</details>

## Installation

Lade die APK vom [neuesten Release](https://github.com/Brokoli5191/selkie/releases/latest) herunter und
öffne sie. Für fast alle Handys ist das die Datei mit `arm64-v8a` im Namen. `universal` läuft überall, ist
aber mehr als dreimal so groß. Vielleicht fragt Android, ob dein Browser Apps installieren darf. Neue
Versionen findet Selkie danach selbst.

Du brauchst Android 7.0 oder neuer. Farben aus dem Hintergrundbild gibt es ab Android 12, den
Fortschritt in der Statusleiste ab Android 16.

<details>
<summary>Bekanntes Problem mit Speicherseiten von 16 KB</summary>

Auf Handys, die sie verwenden, startet FFmpeg vermutlich nicht, weil einige seiner Bibliotheken für 4 KB
gebaut sind. Selkie kann dann Bild und Ton nicht zusammenfügen. Auf manchen Pixel-Handys lassen sich
solche Speicherseiten in den Entwickleroptionen einschalten.
</details>

## Selkie und Seal

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/readme/land.dark.svg">
  <img src="docs/readme/land.svg" align="right" width="300" alt="Am Strand hängt ein Regenmantel, daneben stehen Stiefel und eine Laterne. Die Fußspuren enden bei einer Robbe.">
</picture>

In schottischen Sagen sind Selkies Robben, die an Land ihr Fell ablegen und zu Menschen werden. Dieses Selkie
ist ein unabhängiger Fork von [Seal](https://github.com/JunkFood02/Seal) und steht in keiner Verbindung zu
Seal oder dessen Autor. Es ist aus Seals Code vom Dezember 2026 entstanden, samt der ganzen History.

Seither wurden alle Seiten neu gestaltet. Neu sind auch Bilder aus Beiträgen, Aufnahmen von Livestreams,
verständliche Fehlermeldungen, die Kachel und Backups mit Einstellungen und Logins. Außerdem bringt die
App die JavaScript-Engine mit, die yt-dlp mittlerweile für YouTube braucht.

Selkie spricht Deutsch und Englisch. Seals andere Sprachen kommen wieder dazu, sobald sie zur Hälfte
übersetzt sind.

<details>
<summary>Von Seal zu Selkie umziehen</summary>

Du kannst beide Apps nebeneinander installieren.

- Liste der Downloads: in Seal als „Vollständiges Backup“ in eine Datei exportieren und in Selkie unter
  „Einstellungen > Backup“ wiederherstellen
- Befehlsvorlagen und Verknüpfungen (in Selkie heißen sie Bausteine): in Seal in die Zwischenablage
  exportieren, in Selkie unter „Einstellungen > Befehle“ die Option „Eigene Befehle für yt-dlp“ einschalten
  und auf „Aus Zwischenablage importieren“ tippen
- Download-Archiv: in Seal, wo es auf Deutsch „Archiv herunterladen“ heißt, den Text kopieren und in Selkie
  unter „Einstellungen > Downloads > Download-Archiv“ importieren
</details>

## Mithelfen

Wie du einen Fehler meldest und die App selbst baust, steht in [CONTRIBUTING.md](CONTRIBUTING.md), und wie
du eine Sprache hinzufügst, in [docs/TRANSLATING.md](docs/TRANSLATING.md). Beide sind auf Englisch.

## Dank und Lizenz

Selkie ist von [Brokoli5191](https://github.com/Brokoli5191). Ohne
[Seal](https://github.com/JunkFood02/Seal) von [JunkFood02](https://github.com/JunkFood02) und allen, die
daran mitgearbeitet haben, gäbe es die App nicht. Das Herunterladen übernehmen
[yt-dlp](https://github.com/yt-dlp/yt-dlp) und [gallery-dl](https://github.com/mikf/gallery-dl).
[youtubedl-android](https://github.com/yausername/youtubedl-android) bringt Python,
[FFmpeg](https://ffmpeg.org/), [aria2](https://aria2.github.io/) und
[QuickJS](https://bellard.org/quickjs/) auf Android. Die Farben stammen von
[Monet](https://github.com/Kyant0/Monet) von Kyant, die Icons aus den
[Material Symbols](https://fonts.google.com/icons). Die vollständige Liste mit allen Lizenzen steht in der
App unter „Einstellungen > Über Selkie“.

Selkie steht wie Seal unter der [GNU General Public License v3.0](LICENSE). gallery-dl ist GPL-2.0-only,
und die beiden Lizenzen vertragen sich nicht. Deshalb steckt gallery-dl nicht in Selkie: Die App lädt es
herunter, wenn du es willst, und startet es als eigenes Programm.
