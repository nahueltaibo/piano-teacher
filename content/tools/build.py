"""Builds content/songs/*.json and content/catalog.json.

  python3 build.py <mutopia checkout> <converted midi dir> <output dir>
"""
import glob, json, os, sys
from notation import arrange, load, pitch
from score import ORDER, dump, features, from_midi, summary, top_line

MUT, MIDI, OUT = sys.argv[1:4]
HERE = os.path.dirname(os.path.abspath(__file__))
META = json.load(open(HERE + '/originals.json', encoding='utf8'))
def fit(rows, ys, ridge=.15):
    """Least squares with a small ridge, solved by elimination."""
    n = len(rows[0])
    a = [[sum(r[i] * r[j] for r in rows) + (ridge if i == j and i else 0) for j in range(n)] + [sum(r[i] * y for r, y in zip(rows, ys))] for i in range(n)]
    for i in range(n):
        p = max(range(i, n), key=lambda r: abs(a[r][i])); a[i], a[p] = a[p], a[i]
        for r in range(n):
            if r != i:
                f = a[r][i] / a[i][i]
                a[r] = [x - f * y for x, y in zip(a[r], a[i])]
    return [a[i][n] / a[i][i] for i in range(n)]


songs = {}
def song(slug, **k):
    return songs.setdefault(slug, dict(id=slug, **k, versions=[]))


for t in load(HERE + '/tunes.txt'):
    e, m, fl, fr, clear = arrange(t['mel'], t['chords'], t['bar'], 1.5 if t['time'][1] == 8 else 1)
    for a, b in ((e, t['mel']), (m, t['mel']), (fl, fr)):
        assert not clear(a, b), (t['slug'], clear(a, b))
    mine = t['composer'] == 'Written for this app'
    s = song(t['group'], title=t['title'], composer=t['composer'], year=t['year'], subjects=t['subjects'], heardIn=t['heard'])
    base = {k: t[k] for k in ('bpm', 'time', 'key', 'pickup', 'chords')}
    credit = dict(source='Written for this app' if mine else 'Arranged for this app', license='Yours')
    for name, r, l in (('Melody', t['mel'], []), ('Easy', t['mel'], e), ('Medium', t['mel'], m), ('Full', fr, fl)):
        s['versions'].append(dict(name=name, **base, rh=r, lh=sorted(l, key=lambda x: (x[0], pitch(x[2]))), **credit))

LICENSE = {'CC0-1.0': 'CC0 1.0', 'CC-BY-4.0': 'CC BY 4.0', 'CC-BY-SA-4.0': 'CC BY-SA 4.0'}
skipped = []
for p, meta in META.items():
    files = sorted(glob.glob(f"{MIDI}/{p[4:-3].replace('/', '__')}/*.mid*"), key=lambda f: (len(f), f))
    v = from_midi(files[0]) if files else None
    if not v:
        skipped.append(p); continue
    n = len(v['rh']) + len(v['lh'])
    length = max(x[0] + x[1] for x in v['rh'] + v['lh']) * 60 / v['bpm']
    if length > 900 or len(files) > 3:
        skipped.append(p); continue
    s = song(meta['id'], title=meta['title'], composer=meta['composer'], year=meta['year'], subjects=meta['subjects'], heardIn=meta['heardIn'])
    for h in meta['heardIn']:
        if h not in s['heardIn']: s['heardIn'].append(h)
    for x in meta['subjects']:
        if x not in s['subjects']: s['subjects'].append(x)
    credit = dict(source='Mutopia Project', sourceFile=p, license=meta['license'], credit=meta['credit'])
    if meta.get('melody') and not s['versions']:
        r = top_line(v['rh'])
        s['versions'].append(dict(name='Melody', **{**v, 'rh': r, 'lh': []}, **credit, changed='Top notes of the right hand only'))
    s['versions'].append(dict(name='Original', **v, **credit))

# levels: fit the features to pieces whose usual difficulty is well known, then score everything
anchors = json.load(open(HERE + '/level-anchors.json'))
index = {f"{s['id']}/{v['name']}": v for s in songs.values() for v in s['versions']}
missing = [k for k in anchors if k not in index]
rows = [(features(index[k]), y) for k, y in anchors.items() if k in index]
w = fit([r for r, _ in rows], [y for _, y in rows])
score = lambda v: sum(a * b for a, b in zip(w, features(v)))
err = {k: round(score(index[k]) - y, 1) for k, y in anchors.items() if k in index}
dump(HERE + '/level-weights.json', w)
for s in songs.values():
    s['versions'].sort(key=lambda v: ORDER.index(v['name']))
    prev = 0
    for v in s['versions']:
        key = f"{s['id']}/{v['name']}"
        lv = anchors.get(key) or round(score(v))
        lv = min(10, max(lv, prev, 1, 2 if v['lh'] else 1))
        v['level'] = prev = lv

os.makedirs(OUT + '/songs', exist_ok=True)
for f in glob.glob(OUT + '/songs/*.json'): os.remove(f)
catalog = []
for s in sorted(songs.values(), key=lambda s: (s['versions'][0]['level'], s['title'])):
    catalog.append({**{k: s[k] for k in ('id', 'title', 'composer', 'year', 'subjects', 'heardIn')}, 'versions': [summary(v) for v in s['versions']]})
    dump(f"{OUT}/songs/{s['id']}.json", {**{k: s[k] for k in ('id', 'title', 'composer', 'year')},
         'versions': [{k: x for k, x in v.items() if x is not None} for v in s['versions']]}, separators=(',', ':'))
dump(OUT + '/catalog.json', dict(songs=catalog), indent=1)
print(len(catalog), 'songs', len(index), 'versions', 'skipped', skipped, 'missing anchors', missing)
print('anchor errors', {k: e for k, e in err.items() if abs(e) >= 1.5})
