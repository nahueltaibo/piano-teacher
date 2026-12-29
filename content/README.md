# Songs and lessons

- `catalog.json`: every song with its subjects, films and versions (level 1-10, hands, tempo, length, `fits61Keys`, license). Enough for the song list and its filters.
- `songs/<id>.json`: the notes. Each version has `rh` and `lh`, lists of `[start, length, "F#4"]` in quarter-note beats (`bpm` counts quarter notes too), plus `time`, `sigs` (time signature changes), `key`, `pickup` (beats before bar 1) and, for our own arrangements, `chords`.
- `lessons.json`: 9 units, 38 lessons, with new notes, drills (same note format) and the songs to play. Pass mark 80%. Each lesson has `newSongs`: ids of the songs whose first version opens there, so its length is the count to show.
- `opensAtLesson` in `catalog.json`: the lesson a player must have reached for that version to show as playable. `tools/lessons.py` sets it from the notes, rhythms and level of the version. Show the rest only when the player asks for songs beyond their level.
- `private-songs/`: songs made from sheet music you give Claude. Same format, ignored by git. Keep them out of any public copy of the app.
- `CREDITS.md`: who typeset the Mutopia scores, with each license. Show it in the app's About screen.

## Versions

`Melody` (right hand only), `Easy` (single bass notes), `Medium` (left-hand chords), `Full` (moving left hand), `Original` (the composer's own notes).
Levels are estimated from speed, chords, jumps, black keys and how independent the hands are, matched to pieces of well-known difficulty (`tools/level-anchors.json`).

## Add your sheet music

MusicXML is best, then MIDI:

    pip install mido music21
    python3 tools/add_score.py score.musicxml --id my-song --title "My Song" --composer "Someone" --subjects "Disney, Movies" --from "Film (2013)"

Run it again with another `--name` (Easy, Medium...) to add a second version of the same song.

For a PDF or photo, Claude reads the pages and types them as LilyPond or MusicXML with bar checks, converts that with LilyPond to MIDI, and runs the same command.
Compare each line with the page and listen to the result, because reading a picture can get notes wrong. If the PDF came from a notation program, ask for the MusicXML instead.

## Rebuild

    git clone https://github.com/MutopiaProject/MutopiaProject mutopia
    python3 -c "import json;print(*json.load(open('tools/originals.json')),sep='\n')" | python3 tools/convert_mutopia.py mutopia midi   # needs LilyPond 2.24
    python3 tools/build.py mutopia midi .
    python3 tools/lessons.py .        # stops if a song uses something not taught yet

Our own arrangements and pieces are in `tools/tunes.txt`, the lesson plan is in `tools/lessons.txt`, and songs we don't have notes for are in `tools/wanted.json`.
