"""FluidR3 (MIT) -> отдельные ноты и удары, 22050 моно."""
import mido,subprocess,pickle,os,numpy as np
from multiprocessing import Pool
SF="/usr/share/sounds/sf2/FluidR3_GM.sf2"; SR=22050
PR=dict(nylon=24,steel=25,jazz=26,clean=27,muted=28,over=29,dist=30, fing=33,pick=34,fretl=35,slap1=36,slap2=37,sb1=38,sb2=39,abass=32, piano=0,epiano=4,epiano2=5,organ=16,rorgan=18,strings=48,synstr=50,square=80,saw=81,saw5=86,pad=88,brass=61,sax=65,trumpet=56,choir=52,harps=6)
RNG=lambda n: (28,62) if n in("fing","pick","fretl","slap1","slap2","sb1","sb2","abass") else (40,88)
def rend(args):
    name,bank,prog,notes,dur,vel=args; m=mido.MidiFile(ticks_per_beat=480); t=mido.MidiTrack(); m.tracks.append(t); t.append(mido.MetaMessage("set_tempo",tempo=500000)); ch=9 if bank else 0
    t.append(mido.Message("program_change",channel=ch,program=prog)); T=lambda s:int(s*960)
    for n in notes: t.append(mido.Message("note_on",channel=ch,note=n,velocity=vel,time=T(.1))); t.append(mido.Message("note_off",channel=ch,note=n,velocity=0,time=T(dur))); t.append(mido.Message("note_off",channel=ch,note=n,velocity=0,time=T(.4)))
    f=f"/tmp/gm_{name}_{vel}"; m.save(f+".mid"); subprocess.run(["fluidsynth","-q","-ni","-R","0","-C","0","-g","0.5","-r",str(SR),"-F",f+".wav",SF,f+".mid"],capture_output=True)
    x=np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",f+".wav","-ac","1","-f","f32le","-"],capture_output=True).stdout,np.float32); os.remove(f+".wav"); out=[]; st=dur+.5
    for i,n in enumerate(notes):
        a=int((.1+i*st)*SR)-20; y=x[a:a+int((dur+.35)*SR)].copy(); p=np.abs(y).max() if len(y) else 0
        if p>1e-4: out.append((n,(y/p).astype(np.float32)))
    return name,vel,out
if __name__=="__main__":
    J=[(k,0,p,list(range(RNG(k)[0],RNG(k)[1]+1,2)),2.4,v) for k,p in PR.items() for v in ((70,112) if p<40 else (100,))]
    D={"kick":[35,36],"snare":[38,40],"clap":[39],"side":[37],"tom":[41,43,45,47,48,50],"hat":[42,44],"open":[46],"ride":[51,59,53],"crash":[49,57,52,55]}
    alln=[n for l in D.values() for n in l]; J+=[(f"kit{p}",1,p,alln,1.8,v) for p in (0,8,16,24,25,32,40,48) for v in (80,118)]
    B={};K={}
    with Pool(2) as P:
        for name,vel,out in P.imap_unordered(rend,J):
            if name.startswith("kit"):
                for k,l in D.items(): K.setdefault(name,{}).setdefault(k,[]).extend(y for n,y in out if n in l)
            else: B.setdefault(name,[]).append({n:y for n,y in out})
    pickle.dump((B,K),open("gm.pkl","wb")); print({k:[len(q) for q in v] for k,v in B.items()}); print({k:{a:len(b) for a,b in v.items()} for k,v in K.items()})
