"""Small arranger for the radio: chords, bass lines, drums and melodies -> MIDI -> FluidR3 (MIT) -> mono ogg."""
import re,subprocess,numpy as np,mido,soundfile as sf
import os
TMP='/tmp/b%d'%os.getpid(); SR=32000; NOTE=dict(c=0,d=2,e=4,f=5,g=7,a=9,b=11)
Q={'':(0,4,7),'6':(0,4,7,9),'maj7':(0,4,7,11),'maj9':(0,4,7,11,14),'7':(0,4,7,10),'9':(0,4,7,10,14),'13':(0,4,10,14,21),'m':(0,3,7),'m6':(0,3,7,9),'m7':(0,3,7,10),'m9':(0,3,7,10,14),'dim':(0,3,6,9),'m7b5':(0,3,6,10),'7b9':(0,4,7,10,13),'7#5':(0,4,8,10),'sus':(0,5,7,10),'69':(0,4,7,9,14)}
def pc(s): return (NOTE[s[0].lower()]+s.count('#')-s[1:].count('b'))%12
def chord(s):
    m=re.match(r'([A-G][#b]?)(.*)',s); return pc(m[1]),Q[m[2]]
def nn(s):
    m=re.match(r'([a-g])([#b]*)(\d)',s.lower()); return 12*(int(m[3])+1)+NOTE[m[1]]+m[2].count('#')-m[2].count('b')
class Song:
    def __init__(s,bpm,swing=.0,beats=4,seed=1):
        s.bpm,s.swing,s.beats=bpm,swing,beats; s.ev={}; s.rng=np.random.default_rng(seed); s.len=0; s.prog={}
    def t(s,b):
        """Доля -> секунды, со свингом на слабых восьмых."""
        i=int(np.floor(b)); f=b-i
        if s.swing: f=f*2*s.swing if f<=.5 else s.swing+(f-.5)*2*(1-s.swing)
        return (i+f)*60/s.bpm
    def inst(s,name,prog,vol=100,pan=64,drum=False,bend=0): s.prog[name]=(prog,vol,pan,drum); s.ev.setdefault(name,[])
    def n(s,name,b,d,p,v,hum=.008):
        a=s.t(b)+abs(s.rng.normal(0,hum)); e=s.t(b+d)-.012; s.ev[name].append((a,max(a+.04,e),int(p),int(np.clip(v+s.rng.normal(0,4),12,126)))); s.len=max(s.len,e)
    def chords(s,prog,at=0):
        """'Bb6 | Cm7 F7 | ...' -> [(доля, длина, основа, ноты, имя)]"""
        o=[]; b=at
        for bar in prog.split('|'):
            c=bar.split()
            if not c: continue
            for x in c: r,q=chord(x); o.append((b,s.beats/len(c),r,q,x)); b+=s.beats/len(c)
        return o
    def mel(s,names,txt,at=0,v=96,oct=0,harm=None,leg=.94):
        """Мелодия: 'd5.1 f5.1 r.2' (длина в восьмых). harm — аккорды, под которые подстроить ещё голоса."""
        b=at; names=[names] if isinstance(names,str) else names
        for tok in txt.replace('|',' ').split():
            a,d=tok.rsplit('.',1) if tok.count('.')==1 else (tok.split('.')[0],tok.split('.',1)[1]); d=float(d)/2
            if a!='r':
                p=nn(a)+12*oct; acc=6 if b%1==0 else 0; s.n(names[0],b,d*leg,p,v+acc)
                if harm and len(names)>1:
                    c=[x for x in harm if x[0]<=b+.26 and b+.26<x[0]+x[1]]
                    if c:
                        pcs={(c[0][2]+q)%12 for q in c[0][3]}; low=p-1; k=1
                        while k<len(names) and low>p-16:
                            if low%12 in pcs and p-low>1: s.n(names[k],b,d*leg,low,v-10); k+=1; low-=2
                            low-=1
            b+=d
        return b
    def voic(s,c,lo,prev=None,n=4):
        """Аккорд без основы, голоса рядом с прошлыми."""
        q=c[3]; pcs=[(c[2]+x)%12 for x in (q[1:] if len(q)>3 else q)][:n]; base=[lo+((p-lo)%12) for p in pcs]; best=None
        for k in range(-1,len(base)+1):
            b=sorted(base); 
            for _ in range(abs(k)):
                b=sorted(b[1:]+[b[0]+12]) if k>0 else sorted([b[-1]-12]+b[:-1])
            cost=sum(abs(x-y) for x,y in zip(b,prev)) if prev else abs(np.mean(b)-lo-6)
            if min(b)<lo-4 or max(b)>lo+20: cost+=40
            if best is None or cost<best[0]: best=(cost,b)
        return best[1]
    def walk(s,name,ch,v=92,lo=28,hi=48,two=False):
        """Шагающий бас: основа, ноты аккорда, подход к следующей основе."""
        p=lo+((ch[0][2]-lo)%12)
        for i,(b,d,r,q,_) in enumerate(ch):
            nx=ch[(i+1)%len(ch)][2]; root=min((x for x in range(lo,hi+1) if x%12==r),key=lambda x:abs(x-p)); tones=[x for x in range(lo,hi+1) if (x-r)%12 in {y%12 for y in q}]
            goal=min((x for x in range(lo,hi+1) if x%12==nx),key=lambda x:abs(x-root)); m=int(round(d)); cur=root
            if two:
                s.n(name,b,min(d,2)*.9,root,v)
                if d>=4: s.n(name,b+2,1.8,min(tones,key=lambda x:abs(x-root-7)),v-6)
                p=root; continue
            for k in range(m):
                if k==0: x=root
                elif k==m-1: x=goal+(1 if (goal<=cur or goal>=hi-1) and goal+1<=hi else -1); x=x if lo-1<=x<=hi+1 else goal+1
                else:
                    c=[y for y in tones if y!=cur and abs(y-cur)<=7]; c.sort(key=lambda y:abs(y-(cur+(goal-cur)*.5))+s.rng.uniform(0,5)); x=c[0] if c else root
                s.n(name,b+k,.92,x,v+(4 if k%2==0 else -2)); cur=x
            p=cur
    def render(s,path,post,tail=1.6,gain=.55):
        """Каждый инструмент отдельно, сведение здесь."""
        L=int((s.len+tail)*SR); mix=np.zeros(L); lev={}
        for name,(prog,vol,pan,drum) in s.prog.items():
            E=s.ev[name]
            if not E: continue
            mf=mido.MidiFile(ticks_per_beat=960); tr=mido.MidiTrack(); mf.tracks.append(tr); ch=9 if drum else 0
            tr.append(mido.MetaMessage('set_tempo',tempo=500000)); tr.append(mido.Message('program_change',program=prog,channel=ch,time=0)); q=[]
            for a,e,p,v in E: q+=[(a,1,p,v),(e,0,p,0)]
            q.sort(key=lambda x:(x[0],x[1])); at=0
            for a,on,p,v in q:
                k=int(a*1920); tr.append(mido.Message('note_on' if on else 'note_off',note=p,velocity=v,channel=ch,time=max(0,k-at))); at=max(at,k)
            mf.save(TMP+'.mid'); subprocess.run(['fluidsynth','-ni','-q','-r',str(SR),'-g','.6','-R','0','-C','0','-F',TMP+'.wav','/usr/share/sounds/sf2/FluidR3_GM.sf2',TMP+'.mid'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
            x,_=sf.read(TMP+'.wav'); x=x.mean(1); x=x[:L]; w=x[np.abs(x)>.002*np.abs(x).max()]; r=np.sqrt((w**2).mean())+1e-9
            # инструменты ровняем по громкости, vol — доля в общем звуке
            y=x/r*.1*(vol/100); mix[:len(y)]+=y; lev[name]=round(20*np.log10(np.sqrt((y**2).mean())+1e-9),1)
        y=post(mix); y=y/np.abs(y).max()*.89; fade=int(tail*.6*SR); y[-fade:]*=np.linspace(1,0,fade)**1.5
        sf.write(path+'.wav',y,SR); return len(y)/SR,lev
def eq(x,lo,hi,soft=2):
    X=np.fft.rfft(x); f=np.fft.rfftfreq(len(x),1/SR)+1e-6; X/=np.sqrt(1+(lo/f)**(2*soft)); X/=np.sqrt(1+(f/hi)**(2*soft)); return np.fft.irfft(X,len(x))
def squeeze(x,th=.12,ratio=3.0,rel=.18):
    """Мягкий компрессор, как у старых станций."""
    h=int(.005*SR); e=np.sqrt(np.convolve(x*x,np.ones(h*4)/(h*4),'same')); e=e[::h]; g=np.minimum(1,(np.maximum(e,1e-6)/th)**(1/ratio-1)); o=np.zeros_like(g); c=1; k=np.exp(-.005/rel)
    for i,v in enumerate(g): c=min(v,1-(1-c)*k) if v>=c else v; o[i]=c
    return x*np.interp(np.arange(len(x)),np.arange(len(o))*h,o)
def reverb(x,wet,d,seed=5,lo=250,hi=3800):
    rng=np.random.default_rng(seed); n=int(d*SR); ir=rng.standard_normal(n)*np.exp(-np.arange(n)/SR/(d/6.9)); ir=eq(ir,lo,hi); ir/=np.sqrt((ir**2).sum()); N=len(x)+n
    return x+wet*np.fft.irfft(np.fft.rfft(x,N)*np.fft.rfft(ir,N),N)[:len(x)]
def old(x):
    """Ламповый приёмник и пластинка: узкая полоса, тепло, лёгкое плавание и редкий треск."""
    x=x/np.abs(x).max(); x=reverb(x,.20,.9); x=squeeze(x/x.std()*.11); x=np.tanh(x*2.6)/2.6+.05*(np.tanh(x*2.6)**2); x=eq(x-x.mean(),130,4300,3)
    t=np.arange(len(x))/SR; w=t+.0009*np.sin(2*np.pi*.55*t)+.00012*np.sin(2*np.pi*6.3*t); x=np.interp(w,t,x); rng=np.random.default_rng(len(x)); s=x.std()
    hiss=eq(rng.standard_normal(len(x)),900,5200); x=x+hiss/hiss.std()*s*.011
    for i in rng.integers(0,len(x)-400,int(len(x)/SR*1.6)): k=rng.integers(20,90); x[i:i+k]+=rng.standard_normal(k)*np.exp(-np.arange(k)/(k/4))*s*rng.uniform(.10,.38)
    return x
def lofi(x):
    x=x/np.abs(x).max(); x=reverb(x,.22,1.3); x=squeeze(x/x.std()*.11,ratio=2.4); x=np.tanh(x*2)/2; X=np.fft.rfft(x); f=np.fft.rfftfreq(len(x),1/SR); X*=1+1.0*(f*f/(f*f+900**2)); X*=1-.25/(1+(f/170)**4); x=np.fft.irfft(X,len(x)); x=eq(x,45,6600,2)
    t=np.arange(len(x))/SR; w=t+.0013*np.sin(2*np.pi*.4*t)+.0004*np.sin(2*np.pi*1.7*t+1); x=np.interp(w,t,x); rng=np.random.default_rng(len(x)+1); s=x.std()
    h=eq(rng.standard_normal(len(x)),300,2600); x=x+h/h.std()*s*.016
    for i in rng.integers(0,len(x)-400,int(len(x)/SR*3)): k=rng.integers(15,60); x[i:i+k]+=rng.standard_normal(k)*np.exp(-np.arange(k)/(k/4))*s*rng.uniform(.05,.2)
    return x
