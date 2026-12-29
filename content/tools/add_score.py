"""Turns a score into a song file for the app.

  python3 add_score.py SCORE --id let-it-go --title "Let It Go" --composer "..." --subjects "Disney, Movies" \
      [--from "Frozen (2013)"] [--year 2013] [--name Easy] [--level 3] [--bpm 90] [--out ../private-songs]

SCORE is MusicXML (.musicxml, .xml, .mxl) or MIDI (.mid, .midi). A PDF or photo is first copied out by Claude as
MusicXML or LilyPond (see README), because it holds a picture of the notes rather than the notes.
Run it once per version: a second run with the same --id adds a version, and the same --name replaces it.
Needs: pip install mido music21
"""
import argparse, json, os, re
from score import FIFTHS, features, from_midi, level, pitch, summary, top_line, write_song


def from_musicxml(path):
    from music21 import converter, tempo, meter, key, spanner
    s = converter.parse(path)
    try: s = s.expandRepeats()
    except Exception as e: print('Repeats were left as written:', e)
    parts = list(s.parts)
    if len(parts) > 2: raise SystemExit(f'This score has {len(parts)} staves: {[p.partName for p in parts]}. Keep only the piano part.')
    hands = []
    for p in parts:
        best, ending = {}, {}
        for n in sorted(p.flatten().notes, key=lambda n: float(n.offset)):
            if 'ChordSymbol' in n.classes or n.duration.isGrace: continue
            t, d = round(float(n.offset), 3), round(float(n.quarterLength), 3)
            for x in (n.notes if n.isChord else [n]):
                name, tie = x.pitch.nameWithOctave.replace('-', 'b'), x.tie or n.tie
                k = ending.get((name, round(t, 2))) if tie and tie.type in ('stop', 'continue') else None
                if k: best[k] = round(best[k] + d, 3)          # tied: hold the first note, don't strike again
                else:
                    k = (t, name); best[k] = max(best.get(k, 0), d)
                ending[name, round(k[0] + best[k], 2)] = k
        hands.append(sorted(([t, d, nm] for (t, nm), d in best.items()), key=lambda x: (x[0], pitch(x[2]))))
    hands += [[]] * (2 - len(hands))
    flat = parts[0].flatten()
    sigs = [[float(x.offset), x.numerator, x.denominator] for x in flat.getElementsByClass(meter.TimeSignature)] or [[0, 4, 4]]
    ks = next(iter(flat.getElementsByClass(key.KeySignature)), None)
    minor = getattr(ks, 'mode', None) == 'minor'
    f = ks.sharps if ks else 0
    name = next(k for k, v in FIFTHS.items() if v == (f + 3 if minor else f)) + ('m' if minor else '')
    marks = [m for m in s.flatten().getElementsByClass(tempo.MetronomeMark) if m.number]
    bar = sigs[0][1] * 4 / sigs[0][2]
    first = next(iter(parts[0].getElementsByClass('Measure')), None)
    pickup = float(first.duration.quarterLength) if first is not None and 0 < first.duration.quarterLength < bar else 0
    return dict(bpm=round(marks[0].getQuarterBPM()) if marks else 90, time=sigs[0][1:], sigs=sigs if len(sigs) > 1 else None,
                key=name, pickup=pickup, rh=hands[0], lh=hands[1])


if __name__ == '__main__':
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('score')
    for x in ('id', 'title', 'composer', 'subjects'): a.add_argument('--' + x, required=True)
    a.add_argument('--from', dest='heard', default=''); a.add_argument('--year', type=int); a.add_argument('--name', default='Original')
    a.add_argument('--level', type=int); a.add_argument('--bpm', type=int)
    a.add_argument('--out', default=os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'private-songs'))
    a.add_argument('--no-melody', action='store_true', help="don't add a right-hand melody version")
    o = a.parse_args()
    assert re.fullmatch(r'[a-z0-9-]+', o.id), 'the id may only use a-z, 0-9 and -'
    v = from_midi(o.score) if re.search(r'\.midi?$', o.score, re.I) else from_musicxml(o.score)
    if not v: raise SystemExit("Couldn't find exactly two hands in this file. Export it as MusicXML, or keep only the piano tracks.")
    if o.bpm: v['bpm'] = o.bpm
    v.update(name=o.name, source='Your own score', license='Private')
    v['level'] = o.level or level(v)
    new = [v]
    if v['lh'] and not o.no_melody:
        m = {**v, 'name': 'Melody', 'rh': top_line(v['rh']), 'lh': []}
        m['level'] = min(level(m), v['level']); new.insert(0, m)
    entry = write_song(o.out, dict(id=o.id, title=o.title, composer=o.composer, year=o.year, subjects=[x.strip() for x in o.subjects.split(',')],
                                   heardIn=[x.strip() for x in o.heard.split(';') if x.strip()]), new)
    for x in entry['versions']:
        print(f"{x['name']}: level {x['level']}, {x['notes']} notes, {x['seconds']} s at {x['bpm']} bpm, {x['key']}, {x['time'][0]}/{x['time'][1]}" + ('' if x['fits61Keys'] else ', needs more than 61 keys'))
