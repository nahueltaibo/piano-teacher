# Piano teacher proof of concept

Throwaway Android app that tests the risky parts before the real one is designed. Not meant to be built on.

| Question | Where to look |
|---|---|
| Can the phone's mic recognise notes and chords? | 1 Mic test |
| How much better is a USB cable, and how late is the mic? | 2 Mic or cable |
| Does the moving staff feel right, waiting or not? | 3 Moving staff |

- `app/`: the app. `NoteDetector.java` does the listening, `Player.java` the judging.
- `MidiInput.java` reads the cable through Android's MIDI service. If that's missing or finds nothing, `UsbPiano.java` reads the USB port directly.
- `build-apk.sh`: builds `piano-poc.apk` on Ubuntu, no Android Studio needed.
- `bench/check.sh`: runs the tests on synthetic piano audio. It can't run yet: `make.py`, which generates that audio, isn't in the repo.

## Known limits

- Mic range is C2 to C7. The staff shows the treble clef range only.
- The mic decides about 105 ms after a key is struck, plus the phone's own audio delay.
- Synthetic results (bench, simulated phone mic with noise): expected notes confirmed 94 to 100% of the time.
  A wrong single note was approved 0 to 4% of the time, and a wrong chord 4 to 14%. A real room may be worse.
