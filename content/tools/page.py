"""Builds the listening page: python3 page.py <content dir> <page dir>"""
import json, os, sys
C, P = sys.argv[1:3]
here = os.path.dirname(os.path.abspath(__file__))
cat = json.load(open(C + '/catalog.json'))['songs']
os.makedirs(P + '/data', exist_ok=True)
rows = []
for i in range(0, len(cat), 24):
    with open(f'{P}/data/notes-{i // 24}.json', 'w') as f:
        f.write('[\n' + ',\n'.join(json.dumps(dict(id=s['id'], versions=[{k: v[k] for k in ('name', 'bpm', 'rh', 'lh')} for v in json.load(open(f"{C}/songs/{s['id']}.json"))['versions']]), ensure_ascii=False, separators=(',', ':')) for s in cat[i:i + 24]) + '\n]')
for i, s in enumerate(cat):
    full = json.load(open(f"{C}/songs/{s['id']}.json"))['versions']
    rows.append(dict(id=s['id'], t=s['title'], c=s['composer'], y=s['year'], s=s['subjects'], h=s['heardIn'], f=i // 24, cr=next((v.get('credit') for v in full if v.get('credit')), ''), v=[[v['name'], v['level'], v['hands'], v['seconds'], v['fits61Keys'], v['license'], v['opensAtLesson']] for v in s['versions']]))
dump = lambda n, a: open(f'{P}/data/{n}.json', 'w').write('[\n' + ',\n'.join(json.dumps(x, ensure_ascii=False, separators=(',', ':')) for x in a) + '\n]')
dump('songs', rows); dump('units', json.load(open(C + '/lessons.json'))['units']); dump('wanted', json.load(open(here + '/wanted.json')))
