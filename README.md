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

Needs JDK 17 or newer and the Android SDK (platform 35). Put its path in `local.properties` as `sdk.dir=...`.

    ./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest    # add -Pshots=<folder> to save a picture of every screen

`debug.keystore` signs every build and stays out of git. Without the same file a new version can't install over the old one, and the players' progress would be lost.

## Releases and updates

Every push to `main` runs [release.yml](.github/workflows/release.yml), which tests the app and publishes `piano-teacher.apk` as release `v1.1.<run number>`. Pull requests build the APK too, without publishing it.

The app reads this repo's latest release when it opens, at most every 6 hours, and offers a newer version on the main screens. **Manage profiles** shows the installed version and checks on demand. Android asks once to let the app install apps. Debug builds only check on demand.

The `SIGNING_KEYSTORE_BASE64` secret holds `debug.keystore`. The workflow stops if the APK isn't signed with that key.
