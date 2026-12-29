"""Shared by build.py and add_score.py: reading MIDI, spelling notes, difficulty, and writing song files."""
import json, os, re, statistics as st
import mido
from notation import pitch

HERE = os.path.dirname(os.path.abspath(__file__))
ORDER = ['Melody', 'Easy', 'Medium', 'Full', 'Original']
FIFTHS = {'C': 0, 'G': 1, 'D': 2, 'A': 3, 'E': 4, 'B': 5, 'F#': 6, 'C#': 7, 'F': -1, 'Bb': -2, 'Eb': -3, 'Ab': -4, 'Db': -5, 'Gb': -6, 'Cb': -7, 'G#': 8, 'D#': 9, 'A#': 10}


def fifths(key):
    k = FIFTHS[key[:-1]] - 3 if key.endswith('m') else FIFTHS[key]
    return k - 12 if k > 7 else k


def spell(midi, key):
    k = fifths(key)
    low = k - (2 if key.endswith('m') else 3)
    for f in range(low, low + 12):
        if f * 7 % 12 == midi % 12:
            letter = 'FCGDAEB'[(f + 1) % 7]
            acc = (f + 1) // 7
            return letter + ('#' * acc if acc > 0 else 'b' * -acc) + str((midi - acc) // 12 - 1)


def from_midi(path):
    m = mido.MidiFile(path)
    q = m.ticks_per_beat
    keys, times, tempos, tracks = [], [], [], []
    for tr in m.tracks:
        t, on, notes = 0, {}, []
        for x in tr:
            t += x.time
            if x.type == 'key_signature': keys.append((t, x.key))
            elif x.type == 'time_signature': times.append((t, x.numerator, x.denominator))
            elif x.type == 'set_tempo': tempos.append((t, 60e6 / x.tempo))
            elif x.type == 'note_on' and x.velocity:
                on.setdefault((x.channel, x.note), []).append(t)
            elif x.type in ('note_off', 'note_on') and on.get((x.channel, x.note)):
                s = on[x.channel, x.note].pop(0)
                if t > s: notes.append((s, t - s, x.note))
        if notes: tracks.append((tr.name.lower(), notes))
    if len(tracks) > 2:                       # some scores name extra staves up/down or right/left
        up = [n for name, ns in tracks if re.match(r'up|right|rh', name) for n in ns]
        down = [n for name, ns in tracks if re.match(r'down|left|lh', name) for n in ns]
        tracks = [('', up), ('', down)] if up and down and len(up) + len(down) == sum(len(ns) for _, ns in tracks) else []
    if len(tracks) != 2: return None
    tracks = [ns for _, ns in tracks]
    a, b = (st.mean(n for *_, n in tr) for tr in tracks)
    if a < b - 3: tracks.reverse()
    keys.sort(); times.sort()
    end = max(s + d for tr in tracks for s, d, _ in tr)
    tempos = sorted(tempos) or [(0, 90)]
    span = {}
    for i, (t, b) in enumerate(tempos):
        span[round(b)] = span.get(round(b), 0) + (tempos[i + 1][0] if i + 1 < len(tempos) else end) - t
    bpm = max(span, key=span.get)
    key_at = lambda t: ([k for s, k in keys if s <= t] or ['C'])[-1]
    hands = []
    for tr in tracks:
        best = {}
        for s, d, n in tr:
            best[s, n] = max(d, best.get((s, n), 0))
        hands.append([[round(s / q, 3), round(d / q, 3), spell(n, key_at(s))] for (s, n), d in sorted(best.items())])
    first = times[0] if times else (0, 4, 4)
    sigs = [[round(t / q, 3), a, b] for t, a, b in times]
    pickup = sigs[1][0] if len(sigs) > 1 and sigs[1][0] < sigs[1][1] * 4 / sigs[1][2] else 0
    keyname = max({k for _, k in keys} or {'C'}, key=lambda k: sum((keys[i + 1][0] if i + 1 < len(keys) else end) - keys[i][0] for i in range(len(keys)) if keys[i][1] == k))
    main = max(((a, b) for _, a, b in times), key=lambda ab: sum((times[i + 1][0] if i + 1 < len(times) else end) - times[i][0] for i in range(len(times)) if times[i][1:] == ab)) if times else (4, 4)
    return dict(bpm=bpm, time=list(main), sigs=sigs if len(sigs) > 1 else None, key=keyname, pickup=pickup, rh=hands[0], lh=hands[1])


# ---------- difficulty ----------
def features(v):
    sec = 60 / v['bpm']
    hands = [h for h in (v['rh'], v['lh']) if h]
    speed, poly, leap, reach = [], [], [], []
    for h in hands:
        on = {}
        for s, d, n in h: on.setdefault(s, []).append(pitch(n))
        ts = sorted(on)
        rate = [sum(1 for u in ts if t <= u < t + 2 / sec) / 2 for t in ts]
        speed.append(sorted(rate)[int(len(rate) * .85)])
        poly.append(st.mean(len(on[t]) for t in ts))
        reach.append(sorted(max(on[t]) - min(on[t]) for t in ts)[int(len(ts) * .9)])
        mid = [st.mean(on[t]) for t in ts]
        jumps = sorted(abs(a - b) for a, b in zip(mid, mid[1:])) or [0]
        leap.append(jumps[int(len(jumps) * .9)])
    names = [n for h in hands for *_, n in h]
    both = {s for s, *_ in v['rh']} ^ {s for s, *_ in v['lh']}
    allon = {s for s, *_ in v['rh']} | {s for s, *_ in v['lh']}
    black = sum('#' in n or 'b' in n for n in names) / len(names)
    span = max(map(pitch, names)) - min(map(pitch, names))
    return [1, max(speed) ** .5, sum(speed) ** .5, len(hands) - 1, sum(p - 1 for p in poly), max(leap) / 12, max(reach) / 12,
            black, (len(both) / len(allon) if len(hands) > 1 else 0), min(len(set(names)), 40) / 10]


def level(v):
    w = json.load(open(HERE + '/level-weights.json'))
    return min(10, max(2 if v['lh'] else 1, round(sum(a * b for a, b in zip(w, features(v))))))


def top_line(hand):
    top = {}
    for a, d, nm in hand:
        if d > .06 and (a not in top or pitch(nm) > pitch(top[a][1])): top[a] = (d, nm)
    r = [[a, d, nm] for a, (d, nm) in sorted(top.items())]
    return [[a, round(min(d, r[i + 1][0] - a), 3) if i + 1 < len(r) else d, nm] for i, (a, d, nm) in enumerate(r)]


def summary(v):
    ps = [pitch(n) for h in (v['rh'], v['lh']) for *_, n in h]
    end = max(x[0] + x[1] for x in v['rh'] + v['lh'])
    chords = any(a[0] == b[0] for h in (v['rh'], v['lh']) for a, b in zip(h, h[1:]))
    return dict(name=v['name'], level=v['level'], hands=2 if v['lh'] else 1, bpm=v['bpm'], key=v['key'], time=v['time'],
                seconds=round(end * 60 / v['bpm']), notes=len(ps), lowest=min(ps), highest=max(ps),
                fits61Keys=min(ps) >= 36 and max(ps) <= 96, hasChords=chords, license=v['license'])


def dump(path, data, **k):
    with open(path, 'w', encoding='utf8') as f: json.dump(data, f, ensure_ascii=False, **k)


def write_song(out, info, versions):
    """Adds or replaces versions of one song in out/songs and out/catalog.json."""
    os.makedirs(out + '/songs', exist_ok=True)
    path, cat = f"{out}/songs/{info['id']}.json", out + '/catalog.json'
    old = json.load(open(path, encoding='utf8'))['versions'] if os.path.exists(path) else []
    names = {v['name'] for v in versions}
    allv = sorted([v for v in old if v['name'] not in names] + [{k: x for k, x in v.items() if x is not None} for v in versions],
                  key=lambda v: (v['level'], ORDER.index(v['name']) if v['name'] in ORDER else 9))
    dump(path, {**{k: info[k] for k in ('id', 'title', 'composer', 'year')}, 'versions': allv}, separators=(',', ':'))
    songs = json.load(open(cat, encoding='utf8'))['songs'] if os.path.exists(cat) else []
    entry = {**info, 'versions': [summary(v) for v in allv]}
    songs = [s for s in songs if s['id'] != info['id']] + [entry]
    dump(cat, dict(songs=sorted(songs, key=lambda s: (s['versions'][0]['level'], s['title']))), indent=1)
    return entry
