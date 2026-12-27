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
2. Open **Actions > Release > Run workflow** and enter the version without a `v`. `1.0.0-rc1` becomes
   a pre-release, `1.0.0` a normal one.

The workflow checks the format of the code, runs lint and the tests of the app, and builds and signs
the five APKs. It makes sure that each of them has the right package name, version and processor and
that none is unsigned or has a debug key, and only then creates the tag and the release. The
fingerprint of the key stands in the log. If one of the secrets is missing, the workflow stops before
it builds anything.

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
