# Piano teacher

An Android app that teaches piano from sheet music. It listens to a real piano, over a USB cable or with the microphone, waits for the right note and scores every play. Kotlin and Jetpack Compose, works offline except for updates.

https://github.com/user-attachments/assets/42264edc-b2f5-4dff-b768-04bf602a40cd

## What it does

- **Lessons:** 38 of them, from middle C to real piano pieces.
- **Learn mode:** the music waits until you play the right note.
- **Perform mode:** it keeps going, and scores your notes and timing. A lesson is done once every piece in it gets 80% here.
- **Practice a part:** pause, drag the notes back or ahead, and play from there. Or start again.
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

Builds made here are signed with your own debug key, so they can't install over a released version.

## Releases and updates

Every push to `main` runs [release.yml](.github/workflows/release.yml), which tests the app and publishes `piano-teacher.apk` as release `v1.1.<run number>`. Pull requests build the APK too, without publishing it.

The app reads this repo's latest release when it opens, at most every 6 hours, and offers a newer version on the main screens. **Manage profiles** shows the installed version and checks on demand. Android asks once to let the app install apps. Debug builds only check on demand.

One app key signs every release, and it stays out of git. Without it a new version can't install over the old one, and the players' progress would be lost. The secrets `APP_SIGNING_KEYSTORE_BASE64`, `APP_SIGNING_KEYSTORE_PASSWORD`, `APP_SIGNING_KEY_ALIAS` and `APP_SIGNING_KEY_PASSWORD` hold it. The `APP_SIGNING_SHA256` variable is its certificate's SHA-256, and the workflow stops if the APK is signed with anything else.

The app was `com.nahueltaibo.pianoteacher` before, signed with another key. Android treats that as a different app. Its last version, named **Piano teacher (old)** on the device, installs this one and hands over the players and their progress the first time this one opens. Earlier versions can do neither, so update those first.

## Google Play

Every run also builds `piano-teacher-play.aab`, the same app without the updater, because [Play doesn't let apps update themselves](https://support.google.com/googleplay/android-developer/answer/16559646?hl=en). It has the package name and version code of the GitHub APK. Once Play has the same app key too, either place can update an install from the other and keep everyone's progress.

To set it up:

1. Set the secrets `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_ALIAS` and `UPLOAD_KEY_PASSWORD`. The upload key only proves who uploads. The next push to `main` signs the bundle with it.
2. Create the Play app and upload the bundle from that run to internal testing.
3. On the Play app signing page, choose **Change key** and give Play the app key. This only works [before the first open testing or production release](https://support.google.com/googleplay/android-developer/answer/9842756?hl=en).
4. Check that Play shows the same SHA-256 as `APP_SIGNING_SHA256`. If it doesn't, don't release: Play couldn't update any GitHub install.
