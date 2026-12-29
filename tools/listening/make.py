"""Makes test recordings for Bench.java: piano notes, voices, and both together. Usage: make.py OUT [VOICES]

VOICES is a folder of speech recordings to add to the computer voices.
Needs: apt install fluidsynth fluid-soundfont-gm timgm6mb-soundfont espeak-ng flite ffmpeg; pip install mido numpy scipy
"""
import os, random, subprocess, sys
import mido, numpy as np, scipy.io.wavfile as wf, scipy.signal as sg

R = 44100
out = sys.argv[1]; voices = sys.argv[2] if len(sys.argv) > 2 else None
os.makedirs(out, exist_ok=True)
seed = int(os.environ.get('SEED', 1)); random.seed(seed); np.random.seed(seed)
TEXT = ('No, not that one, the next key. Yes! Very good, keep going. Now play it again a little slower. '
        'Dinner is almost ready, can you come to the kitchen? One, two, three, four. Mum, look what I can do! Oh no, I missed it. '
        'What time are we leaving tomorrow? Right hand first, then the left. Aaah, wow, that was great.')

def run(*a): subprocess.run(a, check=True, capture_output=True)
def load(p):
    run('ffmpeg', '-y', '-v', 'error', '-i', p, '-ac', '1', '-ar', str(R), '/tmp/load.wav')
    x = wf.read('/tmp/load.wav')[1].astype(float); return x / max(1, abs(x).max())
def room(x):
    """A phone's microphone in a room."""
    y = sg.sosfilt(sg.butter(2, [160, 7000], 'band', fs=R, output='sos'), x)
    n = int(.3 * R); ir = np.random.randn(n) * np.exp(-np.arange(n) / (.06 * R)); ir /= np.sqrt((ir ** 2).sum())
    y = y + .3 * sg.fftconvolve(y, ir)[:len(y)]
    return y + np.random.randn(len(y)) * .0006
def save(name, x, level, truth=()):
    wf.write(f'{out}/{name}.wav', R, (np.clip(x / abs(x).max() * level, -1, 1) * 32767).astype(np.int16))
    with open(f'{out}/{name}.txt', 'w') as f:
        for t, notes in truth: f.write(f'{t:.4f} ' + ' '.join(map(str, notes)) + '\n')

def piano(program, font, chords, gap):
    truth, ev, t = [], [], 1.0
    for c in chords:
        v = random.randint(45, 110); start = t + random.uniform(0, .05)
        for m in c:
            q = start + random.uniform(0, .012); ev += [(q, 1, m, v), (q + gap * random.uniform(.6, 1.1), 0, m, 0)]
        truth.append((start, c)); t += gap * random.uniform(.9, 1.2)
    ev.sort(); mid = mido.MidiFile(ticks_per_beat=1000); tr = mido.MidiTrack(); mid.tracks.append(tr); last = 0
    tr.append(mido.MetaMessage('set_tempo', tempo=1000000)); tr.append(mido.Message('program_change', program=program))
    for q, on, m, v in ev:
        k = int(q * 1000); tr.append(mido.Message('note_on' if on else 'note_off', note=m, velocity=v, time=k - last)); last = k
    mid.save('/tmp/p.mid')
    run('fluidsynth', '-ni', '-q', '-g', '0.6', '-r', str(R), '-F', '/tmp/p.wav', f'/usr/share/sounds/sf2/{font}.sf2', '/tmp/p.mid')
    return wf.read('/tmp/p.wav')[1].astype(float).mean(1) / 32768, truth

def sung():
    """Held vowels on the notes of a tune, with a singer's vibrato and slides."""
    x = []; phase = 0
    for m in [60, 62, 64, 65, 67, 67, 64, 60, 62, 64, 62, 60, 69, 67, 65, 64] * 2:
        n = int(R * random.uniform(.35, .7)); t = np.arange(n) / R; base = 440 * 2 ** ((m - 69) / 12)
        cents = random.gauss(0, 20) - 80 * np.exp(-t / .05) + random.uniform(10, 45) * np.sin(2 * np.pi * random.uniform(4.8, 6.2) * t) * np.minimum(1, t / .25)
        f = base * 2 ** (cents / 1200); p = phase + 2 * np.pi * np.cumsum(f) / R; phase = p[-1]
        F = random.choice([(800, 1200, 2700), (400, 2100, 2800), (500, 900, 2500), (320, 2400, 3000)]); y = np.zeros(n)
        for h in range(1, 30):
            a = h ** -1.0 * sum(1 / (1 + ((base * h - c) / 110) ** 2) for c in F) + .02 / h
            if base * h < 9000: y += a * np.sin(h * p)
        x += [y * np.minimum(1, t / random.uniform(.02, .06)) * np.minimum(1, (n / R - t) / .05), np.zeros(int(R * random.uniform(0, .1)))]
    return np.concatenate(x)

talk = {}
for v in ('en-us', 'en-gb+f3', 'es-419+f2', 'en-us+m7'):
    run('espeak-ng', '-v', v, '-s', '150', '-w', '/tmp/v.wav', TEXT); talk['espeak_' + v.replace('+', '_').replace('-', '_')] = load('/tmp/v.wav')
for v in ('slt', 'rms', 'awb'):
    run('flite', '-voice', v, '-t', TEXT, '-o', '/tmp/v.wav'); talk['flite_' + v] = load('/tmp/v.wav')
for f in sorted(os.listdir(voices)) if voices else []: talk['real_' + f.split('.')[0]] = load(f'{voices}/{f}')
for name, x in talk.items():
    group = name.split('_')[0]
    save(f'talk-{group}-{name}-clean', x, .4); save(f'talk-{group}-{name}-room', room(x), .15)
for i in range(4): x = sung(); save(f'sing-made-{i}-clean', x, .4); save(f'sing-made-{i}-room', room(x), .15)

everyone = np.concatenate([x for n, x in talk.items() if not n.startswith('espeak')])
for font, program in (('FluidR3_GM', 0), ('FluidR3_GM', 1), ('TimGM6mb', 0), ('FluidR3_GM', 4)):
    sound = 'electric' if program == 4 else 'piano'
    kinds = {'single': [[random.randint(40, 88)] for _ in range(60)], 'repeat': [[m] for m in (random.randint(48, 79) for _ in range(20)) for _ in range(3)],
             'pair': [[m, m + random.choice([3, 4, 5, 7, 12])] for m in (random.randint(48, 74) for _ in range(40))],
             'triad': [[m, m + random.choice([3, 4]), m + 7] for m in (random.randint(45, 72) for _ in range(40))]}
    for kind, chords in kinds.items():
        for gap in (.3, .8):
            x, truth = piano(program, font, chords, gap); y = room(x); tag = f'{font}{program}_{int(gap * 10)}'
            save(f'{kind}-{sound}-{tag}-clean', x, .4, truth); save(f'{kind}-{sound}-{tag}-room', y, .15, truth)
            if kind == 'single':
                k = random.randrange(len(everyone) - len(x)) if len(everyone) > len(x) else 0
                n = np.resize(everyone[k:k + len(x)], len(x)); save(f'talkover-{sound}-{tag}-room', x / abs(x).max() + .25 * room(n), .2, truth)
