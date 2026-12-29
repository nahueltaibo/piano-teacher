# Piano teacher

An Android app that teaches piano from sheet music. It listens to a real piano, over a USB cable or with the microphone, waits for the right note and scores every play. Kotlin and Jetpack Compose, works offline.

- `app/`: the app. `listen/` hears the piano, `music/` lays out the notes, `play/` judges what was played, `content/` reads the songs and lessons, `data/` keeps each player's progress, `ui/` has the screens.
- `content/`: songs and lessons, and the tools that make them. See `content/README.md`.
- `poc/` (branch `poc`): the first test version.

## Build

Needs JDK 17 or newer and the Android SDK (platform 35). Put its path in `local.properties` as `sdk.dir=...`.

    ./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
    ./gradlew testDebugUnitTest    # add -Pshots=<folder> to save a picture of every screen

`debug.keystore` signs every build and stays out of git. Without the same file a new version can't install over the old one, and the players' progress would be lost.

Songs in `content/private-songs/` go into the app when they're there, and also stay out of git. Don't share an APK that has them.
