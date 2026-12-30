# Contributing

Selkie is a spare-time project. Bug reports and pull requests are welcome, answers may take a while.

## Bug reports

- Search the [existing issues](https://github.com/Brokoli5191/selkie/issues?q=is%3Aissue) first, including the closed ones.
- Update yt-dlp in the app before you report a website that stopped working. Most of these problems
  are already fixed there.
- If the same link fails with yt-dlp on a computer as well, the report belongs to
  [yt-dlp](https://github.com/yt-dlp/yt-dlp/issues).
- Tap the failed download and then "Copy report". That has the versions and the log in it.
- Do not post cookies, passwords or links to private content.

## Building

You need JDK 21 and the Android SDK with platform 37.1.

```sh
./gradlew :app:assembleGenericDebug
```

The APKs are in `app/build/outputs/apk`. [CLAUDE.md](CLAUDE.md) has the other commands and a map of the
code, and [docs/DECISIONS.md](docs/DECISIONS.md) says why something is the way it is.

## Pull requests

- Open an issue first if the change is larger than a bug fix.
- Use [Conventional Commits](https://www.conventionalcommits.org/) and keep commits small.
- New text needs an English and a German string. What else to keep in mind is in
  [docs/TRANSLATING.md](docs/TRANSLATING.md).
- `./gradlew ktfmtCheck :app:lintGenericDebug :app:verifyRoborazziGenericDebug` has to pass. The last
  one runs all tests and compares the screenshots. If a page is meant to look different now, take new
  ones with `./gradlew :app:recordRoborazziGenericDebug` and look at them before you commit them.
- After a change in `buildSrc` or `scripts`, `./gradlew -p buildSrc test` and `shellcheck scripts/*.sh`
  have to pass as well.

## Translations

A language is a folder with texts, and you can add one or finish one without touching the code.
[docs/TRANSLATING.md](docs/TRANSLATING.md) says how.

By contributing you agree that your work is published under the [GPL-3.0](LICENSE).
