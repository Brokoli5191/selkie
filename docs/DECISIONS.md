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
