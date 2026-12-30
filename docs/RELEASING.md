# Releasing

The workflow **Release** on GitHub builds the releases. It needs a signing key once. After that, a version
number is enough.

## The key

Android only installs an update if it is signed with the same key as the version before. If the key is lost,
everybody has to uninstall Selkie before they can install a new version. Keep the file and its passwords in a
safe place outside of this repository.

1. Create the key:

   ```sh
   keytool -genkeypair -keystore selkie.jks -alias selkie -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Selkie"
   ```

   Everybody can read the name behind `-dname` out of every APK, and it stays the same for as long as the app
   exists. So it should not contain an address.

2. Turn the file into text. On Linux and macOS:

   ```sh
   base64 < selkie.jks | tr -d '\n' > selkie.jks.b64
   ```

   In PowerShell:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\selkie.jks")) | Set-Content -NoNewline selkie.jks.b64
   ```

3. Add four secrets under **Settings > Secrets and variables > Actions**:

   | Secret | Content |
   | --- | --- |
   | `SIGNING_KEYSTORE_B64` | the text from `selkie.jks.b64` |
   | `SIGNING_STORE_PASSWORD` | the password of the keystore |
   | `SIGNING_KEY_ALIAS` | `selkie` |
   | `SIGNING_KEY_PASSWORD` | the password of the key, usually the same one |

4. Delete `selkie.jks.b64`.

## A release

1. Collect the changes under `## [Unreleased]` in `CHANGELOG.md`. For a finished version, move them under a
   heading of their own, for example `## [1.1.0] - 2027-01-15`, and add its link at the end of Selkie's part of
   the file. Put the version into `gradle.properties` as well, for everybody who builds the app from the code.
2. Open **Actions > Release > Run workflow**, leave the branch at `main` and enter the version without a `v`.
   `1.1.0-rc1` becomes a pre-release, `1.1.0` a normal one.

The workflow checks the code format, runs lint and the tests of the app, and builds and signs the five APKs. It
checks the package name, version, processor and signature of each APK, and only then creates the tag and the
release. The fingerprint of the key is in the log. If one of the secrets is missing or wrong, the workflow stops
before it builds anything and says which one.

Don't push changes to `.github/workflows` while it is running. GitHub only lets it create the tag if the workflow
files of its commit are also at the end of a branch. If the last job fails with "Resource not accessible by
integration", put the old files back, restart the failed job, and change the files after that.

## A preview

To try a version on a phone, start the same workflow with "Selkie Preview" ticked. It needs no secrets then. The
result is a separate app called Selkie Preview that can be installed next to Selkie. Its tag begins with
`preview-`, so the version number stays free for the release, and nobody gets the preview as an update.

The workflow makes a new key for each preview and throws it away, so Android can't install one preview over
another. Uninstall the old one first. A preview does tell you about later releases, but they are installed as a
second app.

## Between two releases

Phones update yt-dlp and gallery-dl by themselves. So once a week, the workflow **Newest tools** runs the tests
with the newest versions of both. If it fails, get the same versions with
`scripts/install-test-tools.sh --newest <folder>`, adapt Selkie without breaking it for the yt-dlp that it comes
with, and publish a new version.

GitHub turns the weekly run off after 60 days without any activity in the repository. The **Actions** tab then has
a button to turn it on again.

## On your own computer

Put the same details into `keystore.properties` next to `gradlew`. Git ignores that file.

```properties
storeFile=/path/to/selkie.jks
storePassword=...
keyAlias=selkie
keyPassword=...
```

```sh
./gradlew :app:assembleGenericRelease -Pselkie.version=1.1.0-rc1
```
