# renders the three songs with human-like timing after a 4 beat run-up, with an instrument/seed not used in tuning
import re,random,subprocess,mido,numpy as np,scipy.signal as sg,scipy.io.wavfile as wf,os
random.seed(5);np.random.seed(5);os.makedirs('wav2',exist_ok=True)
src=open('../app/src/main/java/com/nahueltaibo/pianoteacher/poc/Song.java').read()
bodies=[''.join(re.findall(r'"([^"]*)"',b.split(',',1)[1])) for b in src.split('new Song(')[1:]]
for i,b in enumerate(bodies):
    t=4.;ev=[]
    for s in b.split():
        n,l=s.split(':');l=float(l);o=t+random.gauss(0.01,.03);v=random.randint(50,95)
        for m in n.split('+'):
            q=o+random.uniform(0,.02);ev+=[(q,1,int(m),v),(q+l*.9,0,int(m),0)]
        t+=l
    ev.sort();m=mido.MidiFile(ticks_per_beat=1000);tr=mido.MidiTrack();m.tracks.append(tr);tr.append(mido.MetaMessage('set_tempo',tempo=1000000));tr.append(mido.Message('program_change',program=1));last=0
    for q,on,n,v in ev:
        k=int(q*1000);tr.append(mido.Message('note_on' if on else 'note_off',note=n,velocity=v,time=k-last));last=k
    m.save('/tmp/s.mid');subprocess.run(['fluidsynth','-ni','-q','-g','0.6','-r','44100','-F','/tmp/s.wav','/usr/share/sounds/sf2/FluidR3_GM.sf2','/tmp/s.mid'],check=True,capture_output=True)
    r,x=wf.read('/tmp/s.wav');x=x.astype(float).mean(1);x/=abs(x).max();x*=.4
    y=sg.sosfilt(sg.butter(2,[220,7000],'band',fs=r,output='sos'),x);ir=np.random.randn(int(.3*r))*np.exp(-np.arange(int(.3*r))/(.06*r));ir/=np.sqrt((ir**2).sum());y=y+.35*sg.fftconvolve(y,ir)[:len(y)];y*=.3;y+=np.random.randn(len(y))*np.sqrt((y**2).mean())*.1
    for c,w in(('clean',x),('phone',y)):wf.write(f'wav2/song{i}-{c}.wav',r,(np.clip(w,-1,1)*32767).astype(np.int16))
