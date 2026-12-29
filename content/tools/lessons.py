"""Builds content/lessons.json and checks that every song only uses what has been taught by then.
   python3 lessons.py <content dir>"""
import json, os, re, sys
from notation import chord_notes, chords, melody, named, pitch, put
OUT = sys.argv[1]; HERE = os.path.dirname(os.path.abspath(__file__))
cat = {s['id']: s for s in json.load(open(OUT + '/catalog.json'))['songs']}
DUR = {4: 'whole', 3: 'dotted-half', 2: 'half', 1.5: 'dotted-quarter', 1: 'quarter', .75: 'dotted-eighth', .5: 'eighth', .25: 'sixteenth'}
units, known = [], dict(R=set(), L=set(), ideas=set())
bad = []
def drill(text, where):
    kind, body = text.strip().split(' ', 1)
    bar = {'3': 3, '6': 3}.get(kind[-1], 4)
    time = {'3': [3, 4], '6': [6, 8]}.get(kind[-1], [4, 4])
    rh, lh = [], []
    if kind == 'LC':
        n = len(body.split('|'))
        for t, d, c in chords(body, [i * 4 for i in range(n)], 4, n * 4, where):
            sp = chord_notes(c)
            best = min((sorted(put(p[0], low) for p in sp) for low in range(46, 58)), key=lambda v: (abs(v[0] - 52), v[-1]))
            lh += [[t, d, named(x, sp)] for x in best]
    elif kind == 'B':
        a, b = body.split('//'); rh, lh = melody(a, bar, 0, where)[0], melody(b, bar, 0, where)[0]
    elif kind[0] == 'L': lh = melody(body, bar, 0, where)[0]
    else: rh = melody(body, bar, 0, where)[0]
    return dict(bpm=60 if len(units) < 3 else 72, time=time, rh=rh, lh=lh)
def check(what, v, first):
    for hand, h in (('R', v['rh']), ('L', v['lh'])):
        miss = {pitch(n) for *_, n in h} - {pitch(n) for n in known[hand]}
        if miss: bad.append(f"{what}: {hand} hand has untaught {sorted({n for *_, n in h if pitch(n) in miss}, key=pitch)}")
    ideas = {DUR.get(d) for h in (v['rh'], v['lh']) for _, d, _ in h} - {None}
    if '%d/%d' % tuple(v['time']) not in ('2/4', '3/8', '4/4'): ideas.add('%d/%d' % tuple(v['time']))
    miss = ideas - known['ideas']
    if miss: bad.append(f'{what}: untaught {sorted(miss)}')
free, steps, linked = False, [], {}
for line in open(HERE + '/lessons.txt', encoding='utf8'):
    line = line.rstrip('\n')
    if not line or line[0] == '#': continue
    f = [x.replace('\0', '|').strip() for x in line[2:].replace('\\|', '\0').split('|')]
    if line[0] == '=':
        units.append(dict(number=len(units) + 1, title=f[0], about=f[1], lessons=[])); continue
    title, goal, teach, dr, songs = f
    assert len(title) <= 25, title
    hand, notes, ideas = None, [], []
    for tok in teach.split():
        if re.match(r'[RL]:', tok): hand, tok = tok[0], tok[2:]
        if re.match(r'[A-G][#b]?\d$', tok): known[hand].add(tok); notes.append(dict(hand='right' if hand == 'R' else 'left', note=tok))
        else: known['ideas'].add(tok); ideas.append(tok)
    if 'originals' in ideas: free = True
    n = sum(len(u['lessons']) for u in units) + 1
    steps.append((n, units[-1]['number'], {k: {pitch(x) if k != 'ideas' and x != 'chords' else x for x in known[k]} for k in known}))
    drills = []
    for i, d in enumerate(x for x in dr.split(';;') if x.strip()):
        v = drill(d, f'{title} drill {i + 1}'); check(f'{title} drill {i + 1}', v, 0); drills.append(dict(title=f'Drill {i + 1}', **v))
    refs = []
    for s in songs.split():
        s = s.split('!')[0]; sid, ver = s.split('/')
        e = next(v for v in cat[sid]['versions'] if v['name'] == ver)
        full = next(v for v in json.load(open(f'{OUT}/songs/{sid}.json'))['versions'] if v['name'] == ver)
        linked[s] = min(n, linked.get(s, n))
        if not free: check(f'{title} -> {s}', full, 0)
        refs.append(dict(song=sid, version=ver, title=cat[sid]['title'], level=e['level']))
    units[-1]['lessons'].append(dict(id=f"lesson-{n:02}", number=n, title=title, goal=goal, newNotes=notes, newIdeas=ideas,
        cableRecommended=units[-1]['number'] >= 6, drills=drills, songs=refs))
# When does each song version open? As soon as everything in it has been taught and its level suits the unit.
CAP = {1: 1, 2: 2, 3: 2, 4: 3, 5: 3, 6: 4, 7: 5, 8: 5, 9: 5}
last = [l for l in units[-1]['lessons']]
BY_LEVEL = {**{i: last[0]['number'] for i in range(1, 5)}, 5: last[1]['number'], 6: last[2]['number'], 7: last[4]['number'], 8: last[5]['number'], 9: last[5]['number'], 10: last[5]['number']}
catalog = json.load(open(OUT + '/catalog.json', encoding='utf8'))
for s in catalog['songs']:
    full = {v['name']: v for v in json.load(open(f"{OUT}/songs/{s['id']}.json", encoding='utf8'))['versions']}
    for v in s['versions']:
        x = full[v['name']]
        need = {h: {pitch(nm) for *_, nm in x[k]} for h, k in (('R', 'rh'), ('L', 'lh'))}
        ideas = {DUR.get(d) for k in ('rh', 'lh') for _, d, _ in x[k]} - {None}
        if '%d/%d' % tuple(v['time']) not in ('2/4', '3/8', '4/4'): ideas.add('%d/%d' % tuple(v['time']))
        if v['hands'] == 2: ideas.add('both')
        if v['hasChords']: ideas.add('chords')
        ok = [n0 for n0, u, k in steps if v['level'] <= CAP[u] and need['R'] <= k['R'] and need['L'] <= k['L'] and ideas <= k['ideas'] | ({'chords'} & (k['L'] | k['R']))]
        at = min(ok, default=BY_LEVEL[v['level']])
        v['opensAtLesson'] = min(at, linked.get(f"{s['id']}/{v['name']}", at))
json.dump(catalog, open(OUT + '/catalog.json', 'w', encoding='utf8'), ensure_ascii=False, indent=1)
first = {}
for s in catalog['songs']: first.setdefault(min(v['opensAtLesson'] for v in s['versions']), []).append(s['id'])
for l in (l for u in units for l in u['lessons']): l['newSongs'] = first.get(l['number'], [])
opened = [sum(v['opensAtLesson'] <= n0 for s in catalog['songs'] for v in s['versions']) for n0, *_ in steps]
print('song versions open at each lesson', opened)
print(len(units), 'units', n, 'lessons', sum(len(l['songs']) for u in units for l in u['lessons']), 'song links', sum(len(l['drills']) for u in units for l in u['lessons']), 'drills')
print('\n'.join(bad) or 'every song and drill only uses what was taught')
json.dump(dict(passMark=80, units=units), open(OUT + '/lessons.json', 'w', encoding='utf8'), ensure_ascii=False, indent=1)
sys.exit(bool(bad))
