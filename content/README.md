# Songs and lessons

- `catalog.json`: every song with its subjects, films and versions (level 1-10, hands, tempo, length, `fits61Keys`, license). Enough for the song list and its filters.
- `songs/<id>.json`: the notes. Each version has `rh` and `lh`, lists of `[start, length, "F#4"]` in quarter-note beats (`bpm` counts quarter notes too), plus `time`, `sigs` (time signature changes), `key`, `pickup` (beats before bar 1) and, for our own arrangements, `chords`.
- `lessons.json`: 9 units, 38 lessons, with new notes, drills (same note format) and the songs to play. Pass mark 80%, in Perform. Each lesson has `newSongs`: ids of the songs whose first version opens there, so its length is the count to show.
- `opensAtLesson` in `catalog.json`: the lesson a player must have reached for that version to show as playable. `tools/lessons.py` sets it from the notes, rhythms and level of the version. Show the rest only when the player asks for songs beyond their level.
- `CREDITS.md`: who typeset the Mutopia scores, with each license. Show it in the app's About screen.

## Versions

`Melody` (right hand only), `Easy` (single bass notes), `Medium` (left-hand chords), `Full` (moving left hand), `Original` (the composer's own notes).
Levels are estimated from speed, chords, jumps, black keys and how independent the hands are, matched to pieces of well-known difficulty (`tools/level-anchors.json`).

## Add your sheet music

Your own songs never go in this repo or the APK. They stay in a folder on the device:

1. Copy MusicXML files (`.musicxml`, `.xml` or `.mxl`, up to 20 MB) straight into one folder. Subfolders aren't read.
2. In the app, open **Manage profiles**, then **Song folder**, and choose it.

The app looks for changes each time it comes to the front. The same screen lists every file it couldn't use, and why. Export only the piano part: a score with more than two staves is left out.

The title and composer come from the score. Optional tags go inside `<identification>`:

```xml
<identification>
  <creator type="composer">Someone</creator>
  <miscellaneous>
    <miscellaneous-field name="subjects">Movies, Kids</miscellaneous-field>
    <miscellaneous-field name="from">Some Film (2013)</miscellaneous-field>
    <miscellaneous-field name="level">3</miscellaneous-field>
    <miscellaneous-field name="version">Easy</miscellaneous-field>
  </miscellaneous>
</identification>
```

- `subjects`: any of Disney, Movies, Classical, Modern, Jazz, Kids, Folk, Holiday, Hymns, Opera and Marches, separated by commas.
- `from`: the film or show, with semicolons between several.
- `level`: 1 to 10. Without it, the app estimates one from the notes.
- `version`: `Easy`, `Medium`, `Full`, `Original` or a name of up to 20 characters. Without it, it's `Original`.

Files with the same title and composer become versions of one song. The app adds a right-hand `Melody` version unless a file is tagged `Melody`. Scores and stars belong to the title and composer, so changing either starts the song afresh.

For a PDF or photo, Claude can read the pages and type them as MusicXML. Compare each line with the page and listen to the result, because reading a picture can get notes wrong. If the PDF came from a notation program, ask for the MusicXML instead.

## Rebuild

    git clone https://github.com/MutopiaProject/MutopiaProject mutopia
    python3 -c "import json;print(*json.load(open('tools/originals.json')),sep='\n')" | python3 tools/convert_mutopia.py mutopia midi   # needs LilyPond 2.24
    python3 tools/build.py mutopia midi .   # needs pip install mido
    python3 tools/lessons.py .        # stops if a song uses something not taught yet

Our own arrangements and pieces are in `tools/tunes.txt`, the lesson plan is in `tools/lessons.txt`, and songs we don't have notes for are in `tools/wanted.json`.
