"""Writes originals.json: which Mutopia pieces to use, with readable titles. python3 originals.py <mutopia checkout> <list of .ly paths>"""
import json, os, re, sys
MUT, LIST = sys.argv[1:3]
COMPOSER = {'AdamA': 'Adolphe Adam', 'AlkanCV': 'Charles-Valentin Alkan', 'Anonymous': 'Anonymous', 'AscherJ': 'Joseph Ascher', 'BachCPE': 'C. P. E. Bach', 'BachJS': 'Johann Sebastian Bach', 'BeethovenLv': 'Ludwig van Beethoven', 'BendaJA': 'Georg Benda', 'BizetG': 'Georges Bizet', 'BlumenthalJ': 'Jacques Blumenthal', 'BrahmsJ': 'Johannes Brahms', 'BrownCJ': 'C. J. Brown', 'BurgmullerJFF': 'Friedrich Burgmüller', 'ChopinFF': 'Frédéric Chopin', 'ClementiM': 'Muzio Clementi', 'CzernyC': 'Carl Czerny', 'DebussyC': 'Claude Debussy', 'DoonanSC': 'S. C. Doonan', 'DussekJL': 'Jan Ladislav Dussek', 'FieldJ': 'John Field', 'FischerJKF': 'J. K. F. Fischer', 'FrobergerJJ': 'Johann Jakob Froberger', 'GobbaertsL': 'Louis Gobbaerts', 'GriegE': 'Edvard Grieg', 'HandelGF': 'George Frideric Handel', 'HaydnFJ': 'Joseph Haydn', 'HunterC': 'Charles Hunter', 'IlievGK': 'G. K. Iliev', 'JoplinS': 'Scott Joplin', 'Kruetzer': 'Rodolphe Kreutzer', 'KuhlauF': 'Friedrich Kuhlau', 'KumarR': 'R. Kumar', 'LisztF': 'Franz Liszt', 'MagnenatS': 'S. Magnenat', 'Mendelssohn-BartholdyF': 'Felix Mendelssohn', 'MinkusLA': 'Ludwig Minkus', 'MozartWA': 'Wolfgang Amadeus Mozart', 'MuellerAE': 'A. E. Müller', 'MussorgskyM': 'Modest Mussorgsky', 'PachelbelJ': 'Johann Pachelbel', 'PeaseAH': 'Alfred H. Pease', 'PejacsevichD': 'Dora Pejačević', 'PleyelIJ': 'Ignaz Pleyel', 'RachmaninoffS': 'Sergei Rachmaninoff', 'RameauJP': 'Jean-Philippe Rameau', 'Rimsky-KorsakovN': 'Nikolai Rimsky-Korsakov', 'RougetdeLisleCJ': 'Claude Joseph Rouget de Lisle', 'SardainL': 'L. Sardain', 'SatieE': 'Erik Satie', 'ScarlattiD': 'Domenico Scarlatti', 'SchubertF': 'Franz Schubert', 'SchumannR': 'Robert Schumann', 'ScriabinA': 'Alexander Scriabin', 'SidwellA': 'A. Sidwell', 'SousaJP': 'John Philip Sousa', 'Spagnoletti': 'Spagnoletti', 'StanchinskyAV': 'Alexei Stanchinsky', 'StraussJJ': 'Johann Strauss II', 'TchaikovskyPI': 'Pyotr Ilyich Tchaikovsky', 'Traditional': 'Traditional Swedish', 'TurpinT': 'Tom Turpin', 'VerdiG': 'Giuseppe Verdi', 'WanhalJ': 'Johann Baptist Wanhal', 'Yaniewicz': 'Felix Yaniewicz'}
DROP = re.compile(r'giselle|MussorgskyM/(?!.*(promenade-1|castello|great-gate|bydlo|nobm))|variations-automne|complainte|Traviata_Pre|swenska.*\.1\.([7-9]|2\.)|fugue-3-7|BWV-117b|Rimsky/')
# file name -> (title, id, extra subjects, films, also offer the melody alone)
T = {
 'fur_Elise_WoO59': ('Für Elise', 'fur-elise', '', ["Rosemary's Baby (1968)"], 0),
 'moonlight1-a4': ('Moonlight Sonata, 1st movement', 'moonlight-sonata-1', '', ['Immortal Beloved (1994)'], 0),
 'moonlight2-a4': ('Moonlight Sonata, 2nd movement', 'moonlight-sonata-2', '', [], 0),
 'moonlight3-a4': ('Moonlight Sonata, 3rd movement', 'moonlight-sonata-3', '', [], 0),
 'pathetique-1': ('Pathétique Sonata, 1st movement', 'pathetique-1', '', [], 0),
 'pathetique-2': ('Pathétique Sonata, 2nd movement', 'pathetique-2', '', ['Immortal Beloved (1994)'], 1),
 'pathetique-3': ('Pathétique Sonata, 3rd movement', 'pathetique-3', '', [], 0),
 'debussy_Ste_Bergamesq_Clair': ('Clair de lune', 'clair-de-lune', '', ["Ocean's Eleven (2001)", 'Twilight (2008)'], 0),
 'debussy_Arabesque_1': ('Arabesque No. 1', 'arabesque-1', '', [], 0),
 'debussy_Arabesque_2': ('Arabesque No. 2', 'arabesque-2', '', [], 0),
 'gymnopedie_1': ('Gymnopédie No. 1', 'gymnopedie-1', '', ['My Dinner with Andre (1981)'], 1),
 'gymnopedie_2': ('Gymnopédie No. 2', 'gymnopedie-2', '', [], 1),
 'gymnopedie_3': ('Gymnopédie No. 3', 'gymnopedie-3', '', [], 1),
 'no_1': ('Gnossienne No. 1', 'gnossienne-1', '', ['The Painted Veil (2006)', 'Hugo (2011)'], 1),
 'no_2': ('Gnossienne No. 2', 'gnossienne-2', '', [], 0),
 'no_3': ('Gnossienne No. 3', 'gnossienne-3', '', [], 0),
 'Chop-28-4': ('Prelude in E minor, Op. 28 No. 4', 'chopin-prelude-4', '', ['Five Easy Pieces (1970)'], 1),
 'Chop-28-20': ('Prelude in C minor, Op. 28 No. 20', 'chopin-prelude-20', '', [], 0),
 'chopin_nocturne_op9_n2': ('Nocturne in E-flat, Op. 9 No. 2', 'chopin-nocturne-9-2', '', [], 1),
 'chopin_fantaisie-impromptu': ('Fantaisie-Impromptu', 'fantaisie-impromptu', '', [], 0),
 'op-10-12-wfi': ('Revolutionary Étude, Op. 10 No. 12', 'chopin-etude-10-12', '', [], 0),
 'chopin-waltz-op18': ('Grande valse brillante', 'chopin-waltz-18', '', [], 0),
 'bwv-988-aria': ('Goldberg Variations: Aria', 'goldberg-aria', '', ['The Silence of the Lambs (1991)'], 0),
 'wtk1-prelude1': ('Prelude in C major, BWV 846', 'bach-prelude-c', '', ['Bagdad Cafe (1987)'], 0),
 'blue_danube': ('The Blue Danube', 'blue-danube', 'Movies', ['2001: A Space Odyssey (1968)'], 1),
 'entertainer': ('The Entertainer', 'the-entertainer', 'Movies', ['The Sting (1973)'], 0),
 'winners': ('The Easy Winners', 'the-easy-winners', 'Movies', ['The Sting (1973)'], 0),
 'PineappleRag': ('Pineapple Rag', 'pineapple-rag', 'Movies', ['The Sting (1973)'], 0),
 'KV331_3_RondoAllaTurca': ('Rondo alla Turca (Turkish March)', 'turkish-march', '', ['The Truman Show (1998)'], 1),
 'KV331_1_1_tema': ('Sonata K. 331: Theme', 'mozart-k331-theme', '', [], 1),
 'K545-1': ('Sonata in C, K. 545, 1st movement', 'mozart-k545-1', '', [], 1),
 'K545-2': ('Sonata in C, K. 545, 2nd movement', 'mozart-k545-2', '', [], 1),
 'K545-3': ('Sonata in C, K. 545, 3rd movement', 'mozart-k545-3', '', [], 0),
 'Fantasia': ('Fantasia in D minor, K. 397', 'mozart-fantasia-d-minor', '', [], 0),
 'menuet_k2': ('Minuet in F, K. 2', 'mozart-minuet-k2', '', [], 1),
 'SchumannOp15No01': ('Of Foreign Lands and Peoples', 'foreign-lands', '', ["Sophie's Choice (1982)"], 1),
 'SchumannOp15No02': ('A Curious Story', None, '', [], 0), 'SchumannOp15No03': ("Blind Man's Bluff", None, '', [], 0),
 'SchumannOp15No04': ('Pleading Child', None, '', [], 0), 'SchumannOp15No05': ('Happy Enough', None, '', [], 0),
 'SchumannOp15No06': ('An Important Event', None, '', [], 0), 'SchumannOp15No07': ('Träumerei (Dreaming)', 'traumerei', '', [], 1),
 '01MorningPrayer': ('Morning Prayer', None, 'Kids', [], 0), '05MarchOfTheWoodenSoldiers': ('March of the Wooden Soldiers', None, 'Kids', [], 1),
 '11RussianSong': ('Russian Song', None, 'Kids', [], 0), '16OldFrenchSong': ('Old French Song', None, 'Kids', [], 1),
 'dansenapolitaine': ('Neapolitan Dance (Swan Lake)', None, 'Opera', [], 1),
 'Traviata_02': ('La Traviata: Brindisi (Libiamo)', 'libiamo', 'Opera', [], 0),
 'actii': ("Carmen: Entr'acte", 'carmen-entracte', 'Opera', [], 0),
 'Troldtog': ('March of the Trolls', 'march-of-the-trolls', '', [], 0), 'troldhaugen': ('Wedding Day at Troldhaugen', None, '', [], 0),
 'LaRej': ('La Réjouissance (Royal Fireworks)', None, '', [], 1),
 'nobm': ('Night on Bald Mountain', 'night-on-bald-mountain', 'Movies, Disney', ['Fantasia (1940)'], 0),
 'promenade-1': ('Pictures at an Exhibition: Promenade', None, '', [], 1), 'il-vecchio-castello': ('Pictures at an Exhibition: The Old Castle', None, '', [], 0),
 'great-gate': ('Pictures at an Exhibition: The Great Gate of Kiev', None, '', [], 0), 'bydlo': ('Pictures at an Exhibition: Bydlo', None, '', [], 0),
 'TheStarsAndStripesForever': ('The Stars and Stripes Forever', None, '', [], 1), 'blitz': ('Thunder and Lightning Polka', None, '', [], 0),
 'rach-prelude-op3-no2': ('Prelude in C-sharp minor', 'rachmaninoff-prelude-c-sharp-minor', '', [], 0),
 'waltz-op39-15': ('Waltz in A-flat, Op. 39 No. 15', 'brahms-waltz-15', '', [], 1), 'MomentsNo3': ('Moment musical No. 3', 'moment-musical-3', '', [], 1),
 'LiederOhneWorte_-_Op30_No6': ('Venetian Boat Song, Op. 30 No. 6', None, '', [], 1),
 'Lieder-ohne-Worte-Venetianisches-Gondellied-Op19-No6': ('Venetian Boat Song, Op. 19 No. 6', None, '', [], 1),
 'air': ('Air on the G String', None, '', [], 1), 'arioso': ('Arioso', None, '', [], 1),
}
SCH68 = ['', 'Melody', "Soldiers' March", 'Humming Song', 'Chorale', 'Little Piece', 'Poor Orphan', 'Hunting Song', 'The Wild Horseman', 'Folk Song', 'The Happy Farmer', 'Sicilienne', 'Knecht Ruprecht', 'May, Sweet May', 'Little Study', '', 'First Loss', '', "The Reaper's Song", '', '', '', '', '', '', 'Echoes from the Theatre', 'Untitled (No. 26)', '', '', '', '', '', 'Sheherazade', '', '', '', "Italian Sailors' Song"]
BURG = ['', 'Innocence (La Candeur)', 'Arabesque', 'Pastorale', 'The Little Party', 'Innocence', 'Progress', 'The Limpid Stream', 'Gracefulness', 'The Hunt', 'Tender Flower', 'The Wagtail', 'Farewell', 'Consolation', 'Styrienne', 'Ballade', 'Sweet Sorrow', 'The Chatterbox', 'Restlessness']
AMB = {'03': 'Minuet in A minor', '04': 'Minuet in G major', '05': 'Minuet in G minor', '07': 'Minuet in G major (No. 7)', '20a': 'Aria', '22': 'Musette in D major'}

def slug(s):
    import unicodedata
    s = unicodedata.normalize('NFKD', s).encode('ascii', 'ignore').decode().lower()
    return re.sub(r'[^a-z0-9]+', '-', s).strip('-')[:60].strip('-')

out, used = {}, set()
for p in open(LIST).read().split():
    if DROP.search(p): continue
    who, name = p.split('/')[1], os.path.basename(p)[:-3]
    if who not in COMPOSER: continue
    s = open(f'{MUT}/{p}', encoding='utf8', errors='replace').read()
    h = lambda k: (re.search(r'^\s*' + k + r'\s*=\s*(?:\\markup\s*)?"([^"]*)"', s, re.M) or [0, ''])[1].strip()
    lic = {'CC0-1.0': 'CC0 1.0', 'CC-BY-4.0': 'CC BY 4.0', 'CC-BY-SA-4.0': 'CC BY-SA 4.0', 'CC-BY-SA-3.0': 'CC BY-SA 3.0'}.get(h('license'))
    if not lic:
        m = re.search(r'Creative Commons Attribution(-ShareAlike)? ([\d.]+)', s)
        lic = m and f"CC BY{'-SA' if m[1] else ''} {m[2]}"
    if not lic: print('no license', p); continue
    title, ident, extra, films, mel = T.get(name, (None, None, '', [], 0))
    if not title:
        m = re.search(r'op68-(\d\d)', name)
        if m: title, mel = SCH68[int(m[1])], m[1] in ('01', '02', '10')
        m = re.match(r'25EF-(\d\d)', name)
        if m: title, mel = BURG[int(m[1])], m[1] in ('01', '02', '03')
        m = re.match(r'anna-magdalena-(\w+)', name)
        if m: title, mel = AMB[m[1]], m[1] in ('04', '05', '22')
        m = re.match(r'Czerny_Op_821_No_0*(\d+)', name)
        if m: title = f'Eight-Bar Exercise No. {m[1]}'
        m = re.match(r'Tschaikowsky-op37\.(\d+)', name)
        if m: title = 'The Seasons: ' + {'1': 'January', '2': 'February', '8': 'August'}[m[1]]
        m = re.match(r'hob-xvi-(\d+)-(i+)-', name)
        if m: title = f'Sonata Hob. XVI:{m[1]}, movement {len(m[2])}'
        m = re.match(r'french-suite-5-(\w+)|bach-french-suite-6-(\w+)', name)
        if m: title = f"French Suite No. {5 if m[1] else 6}: {(m[1] or m[2]).title()}"
        m = re.match(r'rach-prelude23-0?(\d+)', name)
        if m: title = f'Prelude, Op. 23 No. {m[1]}'
        m = re.match(r'Chop-28-(\d+)', name)
        if m: title = f'Prelude, Op. 28 No. {m[1]}'
        m = re.match(r'scriabine-op16-no(\d)', name)
        if m: title = f'Prelude, Op. 16 No. {m[1]}'
        m = re.match(r'sonatine-1-(\w+)', name)
        if m: title = f'Sonatina Op. 20 No. 1: {m[1].title()}'
        m = re.match(r'KV331_1_\d_var(\d)', name)
        if m: title = f'Sonata K. 331: Variation {m[1]}'
        m = re.match(r'traditioner.*\.(\d+)\.(\d+)$', name)
        if m: title = f'Swedish Folk Dance {m[1]}.{m[2]}'
    if not title:
        title = (h('mutopiatitle') or h('title')).replace('Das Wohltemperierte Clavier', 'Well-Tempered Clavier').replace('Praeludium', 'Prelude').replace('Fuga', 'Fugue').replace('“', '').replace('”', '')
        if who == 'BachJS' and not re.search(r'BWV|Clavier|Inven|Sinf', title):
            m = re.search(r'bwv[-_]?0*(\d+\w?)', name, re.I)
            if m: title += f', BWV {m[1]}'
        title = re.sub(r'_$', '', title)
        for a, b in (('a-moll', 'in A minor'), ('f-moll', 'in F minor'), ('c-moll', 'in C minor'), ('A-moll', 'in A minor'), ('As-dur', 'A-flat'), ('Es-dur', 'E-flat'), ('Ges-dur', 'G-flat'), ('B-dur', 'B-flat'), ('Etüde', 'Étude'), ('C-Dur', 'in C major'), ('Ges-Dur', 'in G-flat'), ('As-Dur', 'in A-flat'), ('Nr.', 'No.'), ('in in', 'in'), ('Lied Ohne Worte', 'Song Without Words'), ('Lieder ohne Worte', 'Song Without Words'), ('Lied ohne Worte', 'Song Without Words'), ('EL PERDÓN DE PLOËRMEL', 'El perdón de Ploërmel'), ('3. Satz aus der Sonate in G-Dur', 'Sonata in G, 3rd movement'), ('2. Intermezzo', 'Intermezzo No. 2'), ('Ases Tod', "Åse's Death"), ('Sonate Opus KV', 'Sonata K.')):
            title = title.replace(a, b)
        opus = {'10-02-i': 'Op. 10 No. 2', 'chopin-op-10-09-wfi': 'Op. 10 No. 9', 'chp-10-01-a4': 'Op. 10 No. 1', 'chp-10-05-a4': 'Op. 10 No. 5', 'chopin-op-25-01': 'Op. 25 No. 1', 'a4-PS-chopin-25-02-i': 'Op. 25 No. 2'}.get(name)
        if opus: title += ', ' + opus
        if 'D899' in name or 'D935' in name: title += f", Op. {90 if 'D899' in name else 142} No. {name.split('-')[2]}"
        if who == 'HandelGF':
            title = {'Air': 'Air in B-flat'}.get(title, title)
    y = re.search(r'\b(1[5-9]\d\d|20[012]\d)\b', h('date') + ' ' + ('' if who in ('SchumannR',) and 'Op15' in name else ''))
    span = re.search(r'(1\d\d\d)\s*-\s*(1\d\d\d)', h('date'))      # a composer's life dates, not a year
    bad = who == 'BachJS' or y and y[1] == '1878' and who == 'MozartWA' or span and int(span[2]) - int(span[1]) > 15 or 'c' in h('date')[:2].lower()
    year = {'K545-1': 1788, 'K545-2': 1788, 'K545-3': 1788, 'fur_Elise_WoO59': 1810, 'entertainer': 1902, 'maple': 1899, 'blue_danube': 1867}.get(name) or (int(y[1]) if y and not bad else None)
    genre = {'JoplinS': 'Jazz', 'HunterC': 'Jazz', 'TurpinT': 'Jazz', 'DoonanSC': 'Jazz, Modern', 'SousaJP': 'Marches', 'Traditional': 'Folk', 'KumarR': 'Modern', 'BrownCJ': 'Modern', 'SidwellA': 'Modern', 'IlievGK': 'Modern', 'VerdiG': 'Classical, Opera', 'MinkusLA': 'Classical, Opera', 'BizetG': 'Classical, Opera'}.get(who, 'Classical')
    subj = [x.strip() for x in genre.split(',')] + [x.strip() for x in extra.split(',') if x.strip()] + (['Movies'] if films else [])
    subj = list(dict.fromkeys(subj))
    ident = ident or slug(COMPOSER[who].split()[-1] + ' ' + title)
    k, base = 2, ident
    while ident in used: ident = f'{base}-{k}'; k += 1
    if ident != base: title += f' ({k - 1})'
    used.add(ident)
    out[p] = dict(id=ident, title=title, composer='Christian Petzold (long credited to Bach)' if name in ('anna-magdalena-04', 'anna-magdalena-05') else COMPOSER[who], year=year, subjects=subj, heardIn=films, melody=bool(mel), license=lic,
                  credit=f"Typeset by {h('maintainer') or 'Mutopia contributor'}, Mutopia Project" + (f", {h('footer') or h('id')}" if h('footer') or h('id') else ''))
json.dump(out, open(os.path.dirname(os.path.abspath(__file__)) + '/originals.json', 'w', encoding='utf8'), ensure_ascii=False, indent=1)
print(len(out))
