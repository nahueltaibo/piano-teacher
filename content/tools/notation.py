"""Parses tunes.txt and builds the simplified versions of each tune."""
import re

STEP = dict(c=0, d=2, e=4, f=5, g=7, a=9, b=11)
ORDER = 'cdefgab'
NOTE = re.compile(r"^([a-gr])(ss|ff|s|f)?([',]*)(\d+)?(\.*)(~)?$")
QUALITY = {'': (0, 4, 7), 'm': (0, 3, 7), '7': (0, 4, 10)}


def pitch(name):
    """'F#4' -> 66"""
    m = re.match(r'([A-G])([#b]*)(-?\d)$', name)
    return STEP[m[1].lower()] + m[2].count('#') - m[2].count('b') + 12 * (int(m[3]) + 1)


def melody(text, bar, pickup, where):
    """Returns ([start, length, name], ...) and the bar starts. Checks every bar line."""
    out, bars = [], []
    letter, octave, length, dots, at, tie = 0, 4, 1.0, 0, 0.0, False
    parts = text.split('|')
    for i, part in enumerate(parts):
        start = at
        if not (i == 0 and pickup):
            bars.append(start)
        for tok in part.split():
            m = NOTE.match(tok)
            assert m, f'{where}: bad token {tok}'
            if m[4]:
                length, dots = 4 / int(m[4]), len(m[5])
            elif m[5]:
                raise ValueError(f'{where}: dot without a length in {tok}')
            dur = length * (2 - 0.5 ** dots)
            if m[1] != 'r':
                new = ORDER.index(m[1])
                diff = (new - letter + 3) % 7 - 3
                total = octave * 7 + letter + diff + 7 * (m[3].count("'") - m[3].count(','))
                octave, letter = divmod(total, 7)
                name = m[1].upper() + {None: '', 's': '#', 'f': 'b', 'ss': '##', 'ff': 'bb'}[m[2]] + str(octave)
                if tie:
                    assert out[-1][2] == name, f'{where}: tie to a different note'
                    out[-1][1] += dur
                else:
                    out.append([at, dur, name])
            tie = bool(m[6])
            at += dur
        want = pickup if i == 0 and pickup else bar
        last = i == len(parts) - 1
        assert abs(at - start - want) < 1e-6 or last and 0 < at - start < want, \
            f'{where}: bar {i + (0 if pickup else 1)} has {at - start} beats, wants {want}: {part}'
    return out, bars


def chords(text, bars, bar, end, where):
    rows = text.split('|')
    assert len(rows) == len(bars), f'{where}: {len(rows)} chord bars for {len(bars)} bars'
    out = []
    for start, row in zip(bars, rows):
        cells = row.split()
        each = bar / len(cells)
        for i, c in enumerate(cells):
            if c == '.':
                out[-1][1] += each
            else:
                out.append([start + i * each, each, c])
    out = [[t, min(d, end - t), c] for t, d, c in out if t < end - 1e-6 and c != '-']
    return out


def chord_notes(symbol):
    m = re.match(r'([A-G])([#bsf]?)(m|7)?$', symbol)
    root = (STEP[m[1].lower()] + {'': 0, '#': 1, 's': 1, 'b': -1, 'f': -1}[m[2]]) % 12
    letter = 'CDEFGAB'.index(m[1])
    names = []
    for iv, deg in zip(QUALITY[m[3] or ''], (0, 2, 6 if m[3] == '7' else 4)):
        pc, l = (root + iv) % 12, 'CDEFGAB'[(letter + deg) % 7]
        acc = (pc - STEP[l.lower()] + 6) % 12 - 6
        names.append((pc, l, acc))
    return names


def named(midi, spelled):
    for pc, l, acc in spelled:
        if midi % 12 == pc:
            octave = (midi - acc) // 12 - 1
            return l + ('#' * acc if acc > 0 else 'b' * -acc) + str(octave)
    raise KeyError(midi)


def put(pc, low):
    """Lowest key at or above `low` with this pitch class."""
    return low + (pc - low) % 12


def arrange(mel, chs, bar, unit):
    """Easy: single bass notes. Medium: chords. Full: moving left hand and a second right-hand voice."""
    def ceiling(t, d):
        near = [pitch(n) for s, l, n in mel if s < t + d - 1e-6 and s + l > t + 1e-6]
        return min(near) if near else 72

    easy, medium, full_l, full_r = [], [], [], [list(n) for n in mel]
    for t, d, sym in chs:
        sp = chord_notes(sym)
        pcs = [p[0] for p in sp]
        top = ceiling(t, d)
        root = put(pcs[0], 43)
        while root >= top:
            root -= 12
        easy.append([t, d, named(root, sp)])
        # close position around C3-G4, whichever inversion sits just under the melody
        best = None
        for low in range(46, 58):
            v = sorted(put(p, low) for p in pcs)
            if v[-1] < top and v[-1] <= 64 and (best is None or abs(v[0] - 51) < abs(best[0] - 51)):
                best = v
        if best is None:
            best = sorted(put(p, 41) for p in pcs)
            while best[-1] >= top:
                best = [x - 12 for x in best]
        medium += [[t, d, named(x, sp)] for x in best]
        # moving left hand
        bass = put(pcs[0], 40)
        while bass >= top - 7:
            bass -= 12
        steps = max(1, round(d / unit))
        if unit == 1.5:                       # 6/8: broken chord in eighths
            tones = [bass, bass + (pcs[2] - bass) % 12, bass + 12]
            for i in range(int(round(d / 0.5))):
                x = tones[i % 3]
                full_l.append([t + i * 0.5, 0.5, named(x, sp)])
        elif bar in (3.0,):                   # waltz: bass, chord, chord
            for i in range(int(round(d))):
                on = round((t - chs[0][0]) + i) % 3 == 0 or i == 0
                if on:
                    full_l.append([t + i, 1.0, named(bass, sp)])
                else:
                    full_l += [[t + i, 1.0, named(x, sp)] for x in best[1:] if x != bass]
        elif d >= 1 and abs(d - round(d)) < 1e-6:  # broken chord 1-5-3-5 in eighths
            tones = [bass, bass + (pcs[2] - bass) % 12, bass + (pcs[1] - bass) % 12, bass + (pcs[2] - bass) % 12]
            for i in range(int(round(d * 2))):
                full_l.append([t + i * 0.5, 0.5, named(tones[i % 4], sp)])
        else:
            full_l.append([t, d, named(bass, sp)])
        # a chord tone a third to a sixth under the melody on each chord change
        for s, l, n in mel:
            if abs(s - t) < 1e-6 and l >= 0.99:
                m = pitch(n)
                for gap in range(3, 10):
                    if (m - gap) % 12 in pcs and m - gap >= 57 and m % 12 in pcs:
                        full_r.append([s, l, named(m - gap, sp)])
                        break
    # nothing in the left hand may land on or above a right-hand note sounding with it
    def clear(left, right):
        for s, l, n in left:
            for s2, l2, n2 in right:
                if s < s2 + l2 - 1e-6 and s2 < s + l - 1e-6 and pitch(n) >= pitch(n2):
                    return (s, n, n2)
        return None
    lows = {}
    for t, d, sym in chs:
        lows[t] = named(put(chord_notes(sym)[0][0], 40) - (12 if put(chord_notes(sym)[0][0], 40) > 47 else 0), chord_notes(sym))
    for x in full_l:                          # a broken chord that runs into the melody goes back to its bass note
        if clear([x], mel):
            x[2] = lows[max(t for t in lows if t <= x[0] + 1e-6)]
    full_l = [list(y) for y in dict.fromkeys(tuple(x) for x in full_l)]
    full_r = [x for x in full_r if x in mel or not clear(full_l, [x])]
    full_r.sort(key=lambda x: (x[0], pitch(x[2])))
    return easy, medium, full_l, full_r, clear


def load(path):
    out = []
    for block in open(path, encoding='utf8').read().split('\n@')[1:]:
        lines = [l for l in block.split('\n') if l and not l.startswith('#')]
        f = [x.strip() for x in lines[0].split('|')]
        extra = dict(x.split('=', 1) for x in f[8:] if re.match(r'^\w+=', x))
        heard = next((x for x in f[8:] if not re.match(r'^\w+=', x)), '')
        n, d = map(int, f[5].split('/'))
        bar, pickup = n * 4 / d, float(extra.get('pickup', 0))
        mel, bars = melody(lines[1][4:], bar, pickup, f[0])
        end = max(t + l for t, l, _ in mel)
        chs = chords(lines[2][3:], bars, bar, max(end, bars[-1] + bar) if not pickup else bars[-1] + bar - pickup, f[0])
        chs = [[t, dd, c[0] + {'s': '#', 'f': 'b'}.get(c[1:2], c[1:2]) + c[2:]] for t, dd, c in chs]
        out.append(dict(slug=f[0], title=f[1], composer=f[2], year=int(f[3]), key=f[4], time=[n, d], bpm=int(f[6]),
                        subjects=[s.strip() for s in f[7].split(',')], heard=[h.strip() for h in heard.split(';') if h.strip()],
                        pickup=pickup, bar=bar, mel=mel, chords=chs, group=extra.get('group', f[0])))
    return out


if __name__ == '__main__':
    import sys
    for b in open(sys.argv[1], encoding='utf8').read().split('\n@')[1:]:
        open('/tmp/one.txt', 'w').write('x\n@' + b)
        try:
            s = load('/tmp/one.txt')[0]
            ps = [pitch(n) for *_, n in s['mel']]
            e, m, fl, fr, clear = arrange(s['mel'], s['chords'], s['bar'], 1.5 if s['time'][1] == 8 else 1)
            bad = [clear(e, s['mel']), clear(m, s['mel']), clear(fl, fr)]
            lo = min(pitch(n) for x in (e, m, fl) for *_, n in x)
            print(s['slug'], 'range', min((p, n) for p, (_, _, n) in zip(ps, s['mel']))[1], max((p, n) for p, (_, _, n) in zip(ps, s['mel']))[1], 'low', lo, *[f'CLASH{b}' for b in bad if b])
        except Exception as x:
            print('ERR', type(x).__name__, x)
