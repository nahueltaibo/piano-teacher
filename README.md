# Piano teacher

An Android app that teaches piano from sheet music. It listens to a real piano, over a USB cable or with the microphone, waits for the right note and scores every play. Kotlin and Jetpack Compose, works offline except for updates.

https://github.com/user-attachments/assets/42264edc-b2f5-4dff-b768-04bf602a40cd

## What it does

- **Lessons:** 38 of them, from middle C to real piano pieces.
- **Learn mode:** the music waits until you play the right note.
- **Perform mode:** it keeps going, and scores your notes and timing.
- **Songs:** 517, filtered by type, level and hands. 96 of them come in more than one version, from just the tune to the full piece.
- **Your own songs:** put MusicXML files in a folder on the device and they join the list.
- **Players:** everyone keeps their own lessons, scores and streak.

Install it from the [latest release](https://github.com/nahueltaibo/piano-teacher/releases/latest).

## Code

- `app/`: the app. `listen/` hears the piano, `music/` lays out the notes, `play/` judges what was played, `content/` reads the songs and lessons, `update/` installs new versions, `data/` keeps each player's progress, `ui/` has the screens.
- `content/`: songs and lessons, and the tools that make them. Your own MusicXML files go in a folder on the device instead. See [how to add them](content/README.md#add-your-sheet-music).
- `tools/listening/`: makes recordings of pianos and voices (`make.py`) and measures how well the app tells them apart (`bench.sh`). Run it after changing `NoteDetector`.
- `poc/` (branch `poc`): the first test version.

## Build

Needs JDK 17 or newer and the Android SDK (platform 36). Put its path in `local.properties` as `sdk.dir=...`.

    ./gradlew assembleGithubRelease      # app/build/outputs/apk/github/release/app-github-release.apk
    ./gradlew bundlePlayRelease          # app/build/outputs/bundle/playRelease/app-play-release.aab
    ./gradlew testGithubDebugUnitTest    # add -Pshots=<folder> to save a picture of every screen

`debug.keystore` signs every build and stays out of git. Without the same file a new version can't install over the old one, and the players' progress would be lost.

## Releases and updates

Every push to `main` runs [release.yml](.github/workflows/release.yml), which tests the app and publishes `piano-teacher.apk` as release `v1.1.<run number>`. Pull requests build the APK too, without publishing it.

The app reads this repo's latest release when it opens, at most every 6 hours, and offers a newer version on the main screens. **Manage profiles** shows the installed version and checks on demand. Android asks once to let the app install apps. Debug builds only check on demand.

The `SIGNING_KEYSTORE_BASE64` secret holds `debug.keystore`. The workflow stops if the APK isn't signed with that key.

## Google Play

The app isn't on Play yet. Every run also builds `piano-teacher-play.aab`, the same app without the updater, because [Play doesn't let apps update themselves](https://support.google.com/googleplay/android-developer/answer/16559646?hl=en). The package name and version code match the GitHub APK. With the same signing key too, Play can update a GitHub install and keep everyone's progress.

To set it up:

1. Create an upload key, which only proves who uploads: `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000`. Keep it out of git.
2. Set the secrets `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_ALIAS` and `UPLOAD_KEY_PASSWORD`. The next push to `main` signs the bundle.
3. Create the Play app and upload the bundle from that run to internal testing.
4. On the Play app signing page, choose **Change key** and give Play a copy of `debug.keystore`. This only works [before the first open testing or production release](https://support.google.com/googleplay/android-developer/answer/9842756?hl=en).
5. Check that Play shows the same SHA-256 as `SIGNER` in `release.yml`. If it doesn't, don't release: Play couldn't update any GitHub install.

**Play may refuse `debug.keystore`.** Its certificate is named "Android Debug", and [Play doesn't accept apps signed with a debug certificate](https://developer.android.com/studio/publish/app-signing). Google doesn't say whether that covers the key in step 4. If it's refused, move the GitHub APK to a new key first with `apksigner rotate` and give Play the new one. Installed copies on Android 9 or newer accept that. Android 8 doesn't, and needs a reinstall.
