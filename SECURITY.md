# Security

Only the latest release of Selkie gets fixes. The app finds it by itself, or you get it from the
[releases](https://github.com/Brokoli5191/selkie/releases/latest).

## Reporting a problem

Please don't open a public issue for a security problem.
[Report it privately](https://github.com/Brokoli5191/selkie/security/advisories/new) instead, where only the
maintainer can read it. Selkie is a spare-time project, so an answer may take a few days.

Include the versions of Selkie and Android, and the steps or the link that show the problem. Leave out
passwords and cookies.

## What belongs here

- A link, a website or another app makes Selkie run something, or read or overwrite files it should not touch.
- Logins, cookies or passwords end up in a log, in a crash report, in a backup without a password, or with
  somebody else.
- Selkie installs an update that does not come from this repository.

Selkie comes with yt-dlp, Python, FFmpeg, aria2 and QuickJS, and it downloads gallery-dl when you ask for it.
Report problems in one of them to that project. If Selkie ships a version with a hole that is already public,
a normal issue here is fine.
