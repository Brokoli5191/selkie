# Contributing

Selkie is a spare-time project. Bug reports and pull requests are welcome, but an answer may take a while.

## Bug reports

- Search the [existing issues](https://github.com/Brokoli5191/selkie/issues?q=is%3Aissue) first, including the closed ones.
- If a website stopped working, update yt-dlp in the app before you report it. Most of these problems are
  already fixed there.
- If the same link also fails with yt-dlp on a computer, report it to
  [yt-dlp](https://github.com/yt-dlp/yt-dlp/issues) instead.
- Tap the failed download and then "Copy report". The report includes the versions and the log.
- Don't post cookies, passwords or links to private content.

## Building

You need JDK 21 and the Android SDK with platform 37.1.

```sh
./gradlew :app:assembleGenericDebug
```

The APKs end up in `app/build/outputs/apk`. [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) has the other
commands, a map of the code and the conventions. [docs/DECISIONS.md](docs/DECISIONS.md) says why something is
the way it is.

## Pull requests

- Open an issue first if the change is bigger than a bug fix.
- Use [Conventional Commits](https://www.conventionalcommits.org/) and keep commits small.
- New text needs an English and a German string. [docs/TRANSLATING.md](docs/TRANSLATING.md) has the details.
- `./gradlew ktfmtCheck :app:lintGenericDebug :app:verifyRoborazziGenericDebug` has to pass. The last task
  runs all tests and compares the screenshots. If a page is supposed to look different now, record new
  screenshots with `./gradlew :app:recordRoborazziGenericDebug` and look at them before you commit.
- After a change in `buildSrc` or `scripts`, `./gradlew -p buildSrc test` and `shellcheck scripts/*.sh`
  have to pass too.

## Translations

A language is a folder of texts. You can add one or finish one without touching the code, and
[docs/TRANSLATING.md](docs/TRANSLATING.md) explains how.

By contributing you agree that your work is published under the [GPL-3.0](LICENSE).
