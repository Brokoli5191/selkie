# Releasing

Releases are built by the workflow **Release** on GitHub. It needs a key once, and after that only
a version number.

## The key

Android installs an update only if it is signed with the same key as the version before. If the key
is lost, everybody has to uninstall Selkie first. Keep the file and its passwords in a safe place
outside of this repository.

1. Create the key:

   ```sh
   keytool -genkeypair -keystore selkie.jks -alias selkie -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Selkie"
   ```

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

1. Write the changes under `## [Unreleased]` in `CHANGELOG.md`. For a finished version, give them a
   heading of their own, for example `## [1.0.0] - 2027-01-15`.
2. Open **Actions > Release > Run workflow**, leave the branch at `main` and enter the version without
   a `v`. `1.0.0-rc1` becomes a pre-release, `1.0.0` a normal one.

The workflow checks the format of the code, runs lint and the tests of the app, and builds and signs
the five APKs. It makes sure that each of them has the right package name, version and processor and
that none is unsigned or has a debug key, and only then creates the tag and the release. The
fingerprint of the key stands in the log. If one of the secrets is missing, the workflow stops before
it builds anything.

Do not push changes to `.github/workflows` while it is running. GitHub only lets it create the tag if the
workflow files of its commit are also at the end of a branch. If the last job fails with "Resource not
accessible by integration", put the old files back, start the failed job again, and change them after that.

## A preview

To try a version on a phone before there is a key, start the same workflow with a check mark at "Selkie
Preview". It needs no secrets then, and what it publishes is an app of its own. Its name is Selkie
Preview, and it can be on a phone together with Selkie. The tag begins with `preview-`, so the version
is still free for the release, and nobody gets it as an update.

The workflow makes a key for each preview and does not keep it. That is why Android does not install one
preview over another. Uninstall the old one first. A preview does hear of later releases, but they are
installed as a second app.

## Between two releases

Phones update yt-dlp and gallery-dl by themselves, so the workflow **Newest tools** runs the tests with
their newest versions once a week. If it fails, get the same versions with
`scripts/install-test-tools.sh --newest <folder>`, adapt Selkie to them without breaking it for the
bundled yt-dlp, and publish a new version.

GitHub turns the weekly run off if nothing happens in the repository for 60 days. The tab **Actions**
then has a button to turn it on again.

## On your own computer

Put the same details into `keystore.properties` next to `gradlew`. Git ignores that file.

```properties
storeFile=/path/to/selkie.jks
storePassword=...
keyAlias=selkie
keyPassword=...
```

```sh
./gradlew :app:assembleGenericRelease -Pselkie.version=1.0.0-rc1
```
