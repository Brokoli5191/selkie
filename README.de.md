<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="">

# Selkie

In English: [README.md](README.md)

Selkie ist eine Android-App, die Videos, Audio und Bilder von Websites speichert. Du teilst in einer
anderen App einen Link mit Selkie und suchst dir aus, was du haben willst. Danach liegen die Dateien
in deiner Galerie oder Musik-App.

Selkie ist ein unabhängiger Fork von [Seal](https://github.com/JunkFood02/Seal) und steht in keiner
Verbindung zu Seal oder dessen Autor.

<p>
  <img src="docs/screenshots/de/home.png" width="24%" alt="Startseite mit einem laufenden Download und zwei, die warten">
  <img src="docs/screenshots/de/video.png" width="24%" alt="Ein Video mit der Auswahl zwischen Video und Audio">
  <img src="docs/screenshots/de/images.png" width="24%" alt="Ein Beitrag mit acht Bildern, alle sind ausgewählt">
  <img src="docs/screenshots/de/history.png" width="24%" alt="Die Liste aller Downloads im dunklen Design">
</p>

> [!IMPORTANT]
> Version 1.0.0 ist noch ein Release Candidate. Die automatischen Tests laufen durch, und im Emulator
> hat die App ein Video und ein Bild von einem Testserver geladen. Die
> [Checkliste für ein echtes Handy](docs/DEVICE_TEST.md) (auf Englisch) hat noch niemand abgearbeitet.

## Was Selkie kann

Videos und Audio holt [yt-dlp](https://github.com/yt-dlp/yt-dlp). Es kennt
[sehr viele Websites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md) und lädt auch
ganze Playlists. Das Format kannst du Selkie überlassen oder selbst wählen. Außerdem kannst du einen
Ausschnitt festlegen und Untertitel mitnehmen. Ist ein Video auch synchronisiert, bekommst du die
Originalsprache.

Bilder aus Beiträgen holt [gallery-dl](https://github.com/mikf/gallery-dl), zum Beispiel von TikTok,
Instagram, X oder Reddit. Selkie zeigt dir, was in dem Beitrag steckt, und du nimmst alles oder nur
die Bilder, die dir gefallen. gallery-dl gehört nicht zur App. Bevor Selkie es installiert, fragt es
dich. Der Download hat rund 2 MB.

- Videos, Audio und Bilder haben je einen eigenen Ordner. Wenn du magst, legt Selkie darin
  Unterordner für Websites und Playlists an.
- Downloads laufen weiter, während der Bildschirm aus ist. Bricht die Verbindung ab, warten sie.
  Mobile Daten verwenden sie nur, wenn du das erlaubst.
- Scheitert ein Download, sagt dir Selkie in normalen Worten, woran es liegt, und zeigt gleich den
  passenden Knopf, etwa „Anmelden“. Das originale Protokoll kannst du weiterhin lesen.
- Websites ändern sich ständig. Kommt yt-dlp mit einer davon nicht mehr zurecht, holt Selkie die
  neueste Version und versucht es noch einmal.
- Du kannst einen Text einfügen, in dem viele Links stehen. Für die Schnelleinstellungen gibt es eine
  Kachel, die den Link aus der Zwischenablage nimmt.
- Hast du eine Datei schon, erfährst du das, bevor du sie noch einmal herunterlädst.
- Mit einem Backup nimmst du Einstellungen, Befehle und Verlauf auf ein anderes Handy mit. Auch deine
  Logins passen hinein, dann ist das Backup immer verschlüsselt.
- Eigene yt-dlp-Befehle, SponsorBlock, aria2c, Proxys und ein Download-Archiv sind für alle da, die
  damit etwas anfangen können.

Selkie zeigt keine Werbung und sammelt keine Daten. Es verbindet sich mit den Websites deiner Links,
für Updates mit GitHub, für gallery-dl mit pypi.org und files.pythonhosted.org und mit
sponsor.ajay.app, falls du SponsorBlock einschaltest.

An Kopierschutz (DRM) kommt Selkie nicht vorbei, von Netflix oder Spotify lässt sich also nichts
speichern. Was du sonst herunterladen darfst, hängt vom Gesetz in deinem Land ab und davon, was der
Urheber erlaubt.

## Unterschiede zu Seal

Selkie ist aus Seals `main`-Branch vom Dezember 2026 entstanden, samt der ganzen History. Seither hat
sich einiges geändert:

- Alle Seiten sind neu gestaltet.
- Bilder aus Beiträgen, Backups, in die auch Einstellungen und Logins passen, verständliche
  Fehlermeldungen, die Kachel und der Hinweis auf vorhandene Dateien sind dazugekommen.
- yt-dlp ist aktueller, und die App bringt die JavaScript-Engine mit, die yt-dlp mittlerweile für
  YouTube braucht.
- Selkie spricht Deutsch und Englisch. Seals andere Sprachen sind noch drin, aber rund neun von zehn
  Texten sind neu und stehen dort auf Englisch. Wie du sie übersetzt, steht in
  [docs/TRANSLATING.md](docs/TRANSLATING.md) (auf Englisch).
- Auf F-Droid gibt es Selkie nicht.

Du kannst beide Apps nebeneinander installieren. Den Verlauf speicherst du in Seal als Datei und
stellst ihn in Selkie unter „Einstellungen > Backup“ wieder her. Befehle und Shortcuts kommen über die
Zwischenablage: Exportiere sie in Seal, schalte in Selkie unter „Einstellungen > Befehle“ die Option
„Eigene Befehle für yt-dlp“ ein und tippe auf „Aus Zwischenablage importieren“. Vom Download-Archiv
kopierst du in Seal den Text und importierst ihn in Selkie unter „Einstellungen > Downloads >
Download-Archiv“.

## Installation

1. Lade dir die APK von den [Releases](https://github.com/Brokoli5191/selkie/releases) herunter. Für
   fast alle Handys passt die Datei mit `arm64-v8a` im Namen. Lässt sie sich nicht installieren, nimm
   `universal`, die ist allerdings mehr als dreimal so groß.
2. Öffne die Datei. Vielleicht fragt Android zuerst, ob dein Browser Apps installieren darf.

Ab dann sucht Selkie selbst nach neuen Versionen und installiert sie, sobald du zustimmst. Die
Prüfsummen aller Dateien stehen in `SHA256SUMS.txt`. Andere offizielle Quellen für Selkie gibt es
nicht.

## Android-Versionen

Selkie läuft ab Android 7.0 (API 24). Ein paar Dinge brauchen eine neuere Version:

| | Ab |
| --- | --- |
| Farben aus dem Hintergrundbild | Android 12 |
| Knopf in den Einstellungen, der die Kachel hinzufügt. Davor findest du sie, wenn du die Schnelleinstellungen bearbeitest. | Android 13 |
| Fortschritt in der Statusleiste | Android 16 |

Ein Problem ist bekannt: Auf Handys mit Speicherseiten von 16 KB startet FFmpeg vermutlich nicht, weil
einige seiner Bibliotheken für 4 KB gebaut sind. Selkie kann dann Bild und Ton nicht zusammenfügen. Auf
manchen Pixel-Handys lassen sich solche Speicherseiten in den Entwickleroptionen einschalten.

## Selbst bauen

Du brauchst JDK 21 und das Android SDK.

```sh
./gradlew :app:assembleGenericDebug
```

Die übrigen Befehle und einen Überblick über den Code findest du in [CLAUDE.md](CLAUDE.md). Warum
vieles so ist, wie es ist, steht in [docs/DECISIONS.md](docs/DECISIONS.md). Willst du einen Fehler
melden oder einen Pull Request schicken, lies bitte zuerst [CONTRIBUTING.md](CONTRIBUTING.md). Diese
Dateien sind auf Englisch.

## Dank

- [Seal](https://github.com/JunkFood02/Seal) von [JunkFood02](https://github.com/JunkFood02) und allen,
  die daran mitgearbeitet haben. Ohne Seal gäbe es Selkie nicht.
- [yt-dlp](https://github.com/yt-dlp/yt-dlp) und [gallery-dl](https://github.com/mikf/gallery-dl), die
  das Herunterladen übernehmen
- [youtubedl-android](https://github.com/yausername/youtubedl-android), das Python,
  [FFmpeg](https://ffmpeg.org/), [aria2](https://aria2.github.io/) und
  [QuickJS](https://bellard.org/quickjs/) auf Android bringt
- [Monet](https://github.com/Kyant0/Monet) von Kyant für die Farben und
  [Material Symbols](https://fonts.google.com/icons) für die Icons

Die vollständige Liste mit allen Lizenzen zeigt die App unter „Einstellungen > Über Selkie“.

## Lizenz

[GNU General Public License v3.0](LICENSE), wie bei Seal.

gallery-dl steht unter der GPL-2.0-only, und die beiden Lizenzen vertragen sich nicht. Deshalb ist es
in Selkie nicht enthalten. Die App lädt gallery-dl herunter, wenn du das willst, und startet es als
eigenes Programm.
