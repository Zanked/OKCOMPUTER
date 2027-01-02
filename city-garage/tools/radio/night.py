from band import *
from retro import comp,pad,K,S,RS,HH,OH,RD
def beat(s,bars,at,kind=0,v=78):
    for b in range(bars):
        o=at+b*4; L=(((0,1.5,2.5),(0,2.5,3.5)),((0,2.75),(0,1.5,2.5)),((0,2),(0,.5,2.5)))[kind][b%2]
        for k in L: s.n('dr',o+k,.3,K,v+10,hum=.006)
        for k in(1,3): s.n('dr',o+k+.02,.3,S if kind!=1 else RS,v,hum=.006)
        for k in range(8): s.n('dr',o+k*.5,.2,HH if not(k==7 and b%4==3) else OH,v-28+(10 if k%2==0 else 0),hum=.01)
        if b%4==3: s.n('dr',o+3.75,.1,S,v-26)
def bass(s,ch,v=86):
    for b,d,r,q,_ in ch:
        lo=28+((r-28)%12); s.n('bs',b,min(1.4,d*.8),lo,v)
        if d>=4: s.n('bs',b+1.5,.45,lo+(7 if lo<36 else -5),v-14); s.n('bs',b+2.5,1.3,lo,v-6)
def ep(s,ch,v=66,lo=54,roll=.012,sec=True):
    pv=None
    for c in ch:
        pv=s.voic(c,lo,pv)
        for i,p in enumerate(pv): s.n('ep',c[0]+i*roll,min(2.3,c[1]*.9),p,v,hum=.006)
        if sec and c[1]>=4:
            for p in pv[1:]: s.n('ep',c[0]+2.5,1.3,p,v-12,hum=.006)
def tune(bpm,seed,prog,mels,lead,kind,extra=None,swing=.57,inst2=None):
    s=Song(bpm,swing,seed=seed); s.inst('bs',33,84); s.inst('dr',0,50,drum=True); s.inst('ep',4,74); s.inst('ld',lead,62); s.inst('pd',89,26)
    if inst2: s.inst('vb',inst2,40)
    at=0; c=s.chords(prog,0); ep(s,c,62); pad(s,'pd',c,46,58); at=len(prog.split('|'))*4
    for i,m in enumerate(mels):
        c=s.chords(prog,at); n=len(prog.split('|')); ep(s,c,66); bass(s,c); pad(s,'pd',c,44,58)
        if i!=len(mels)//2 or len(mels)<4: beat(s,n,at,kind)
        if m: s.mel('vb' if inst2 and i%2 else 'ld',m,at,84)
        if extra and i%2==0: s.mel('vb' if inst2 else 'ep',extra,at,56)
        at+=n*4
    c=s.chords(prog.split('|')[0],at); ep(s,c,58,sec=False); s.n('bs',at,3,28+((c[0][2]-28)%12),74); return s
def window():   # Window Seat
    P='Dm9 | G13 | Cmaj9 | Am9 | Dm9 | G13 | Cmaj9 | C69'
    a='r.2 f5.1 e5.1 c5.2 a4.2 | b4.3 a4.1 e4.4 | r.2 g4.1 b4.1 d5.2 e5.2 | c5.3 b4.1 g4.4 | r.2 f5.1 g5.1 a5.2 f5.2 | e5.3 d5.1 b4.4 | g4.2 b4.1 d5.1 e5.4 | d5.2 a4.2 g4.4'
    b='a5.2 f5.2 e5.1 d5.1 c5.2 | r.2 b4.2 d5.2 e5.2 | g5.3 e5.1 d5.2 b4.2 | c5.6 r.2 | f5.1 e5.1 d5.1 c5.1 a4.4 | r.2 b4.1 d5.1 f5.2 e5.2 | e5.2 d5.2 b4.2 g4.2 | a4.4 g4.4'
    return tune(78,31,P,[a,b,a,b],24,0,inst2=11)
def train():    # Last Train Lights
    P='Ebmaj9 | Dm7 G7#5 | Cm9 | Bb9 | Abmaj9 | Gm7 | Fm9 | Bb13'
    a='g5.3 f5.1 d5.2 bb4.2 | c5.2 a4.2 b4.2 eb5.2 | d5.3 eb5.1 g5.4 | r.2 f5.2 d5.2 c5.2 | eb5.3 c5.1 bb4.2 g4.2 | bb4.2 d5.2 f5.4 | g5.2 eb5.2 c5.2 ab4.2 | bb4.4 g4.4'
    b='r.4 bb4.1 d5.1 f5.2 | f5.2 d5.2 b4.4 | r.2 g4.1 bb4.1 d5.2 eb5.2 | f5.3 d5.1 bb4.4 | r.2 eb5.1 g5.1 bb5.2 g5.2 | f5.3 d5.1 bb4.4 | ab4.1 c5.1 eb5.1 g5.1 f5.4 | r.2 d5.2 c5.2 bb4.2'
    return tune(82,32,P,[a,b,a,b],73,1)
def rain():     # Rain Check
    P='Am9 | Fmaj9 | Dm9 | E7b9'
    a='r.2 e5.1 g5.1 b5.2 a5.2 | g5.3 e5.1 c5.4 | r.2 f5.1 e5.1 c5.2 a4.2 | b4.2 d5.2 g#4.4'
    b='c5.2 b4.1 a4.1 g4.2 e4.2 | a4.2 c5.2 e5.2 g5.2 | f5.3 e5.1 d5.2 a4.2 | g#4.2 b4.2 d5.4'
    return tune(74,33,P,[a,b,None,a,b,a],11,2)
def milk():     # Warm Milk
    P='Fmaj9 | Em7 A7b9 | Dm9 | G9 | Gm9 | C9 | Fmaj9 | F69'
    a='a4.2 c5.2 e5.3 d5.1 | d5.2 b4.2 bb4.2 g4.2 | a4.2 d5.2 f5.3 e5.1 | d5.2 b4.2 a4.4 | bb4.2 d5.2 f5.3 d5.1 | e5.2 c5.2 bb4.4 | a4.2 g4.1 a4.1 c5.4 | r.8'
    b='r.2 e5.1 g5.1 a5.2 g5.2 | e5.2 d5.2 c#5.2 bb4.2 | a5.3 f5.1 e5.2 d5.2 | f5.2 d5.2 b4.4 | r.2 f5.1 a5.1 bb5.2 a5.2 | g5.3 e5.1 d5.4 | c5.2 e5.2 a5.4 | g5.4 f5.4'
    return tune(70,34,P,[a,b,a],11,0,swing=.6)
def signals():  # Sleeping Signals
    P='Bbmaj9 | Am7 D7b9 | Gm9 | C13 | Fm9 | Bb13 | Ebmaj9 | F13'
    a='d5.3 f5.1 a5.4 | g5.2 e5.2 eb5.2 c5.2 | bb4.3 d5.1 f5.4 | e5.2 d5.2 a4.4 | ab4.3 c5.1 eb5.4 | d5.2 f5.2 g5.4 | bb4.2 d5.2 g5.2 f5.2 | eb5.2 d5.2 c5.4'
    b='r.4 a4.1 c5.1 d5.2 | c5.3 a4.1 f#4.4 | r.4 f5.2 d5.2 | e5.3 a4.1 bb4.4 | r.4 g5.2 eb5.2 | f5.2 d5.2 ab4.4 | g5.3 f5.1 d5.2 bb4.2 | c5.4 a4.4'
    return tune(76,35,P,[a,b,a,b],24,1,inst2=11)
ALL=dict(window=window,train=train,rain=rain,milk=milk,signals=signals)
if __name__=='__main__':
    for k,f in ALL.items(): d,l=f().render('out/'+k,lofi); print(k,round(d,1),{a:float(b) for a,b in l.items()})
