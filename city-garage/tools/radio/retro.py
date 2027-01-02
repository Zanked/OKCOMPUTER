from band import *
KIT=40  # щётки
K,S,RS,HH,OH,PH,RD,RB,CR,T1,T2,T3=36,38,37,42,46,44,51,53,49,48,45,41
def swingkit(s,bars,at,v=84,ride=RD,fill=8,back=False,rng=None):
    r=s.rng
    for b in range(bars):
        o=at+b*4
        for k,x in ((0,0),(1,0),(1.5,-12),(2,0),(3,0),(3.5,-12)): s.n('dr',o+k,.3,ride,v-14+x+(8 if k in(1,3) else 0))
        for k in (1,3): s.n('dr',o+k,.2,PH,v-10)
        for k in range(4): s.n('dr',o+k,.2,K,v-34 if not back else (v if k in(0,2) else v-40))
        if back:
            for k in (1,3): s.n('dr',o+k,.2,S,v+10)
        if fill and (b+1)%fill==0:
            for k,d in ((2.5,S),(3,S),(3.5,T1)) if b%2 else ((2,S),(2.5,T1),(3,T2),(3.5,S)): s.n('dr',o+k,.2,d,v+4)
        elif not back and r.random()<.45: s.n('dr',o+r.choice([1.5,2.5,3.5]),.2,S,v-22)
    s.n('dr',at,1,CR,v)
def comp(s,name,ch,v=66,lo=53,rate=.8,style=((0,.4),(1.5,.4),(2.5,.9),(3.5,.4))):
    pv=None
    for c in ch:
        pv=s.voic(c,lo,pv)
        if c[1]>=4: hits=[style[i] for i in range(len(style)) if s.rng.random()<rate] or [style[0]]
        else: hits=[(0,.6)] if s.rng.random()<.6 else [(.5,.6)]
        for h,d in hits:
            for p in pv: s.n(name,c[0]+h,d,p,v,hum=.005)
def four(s,name,ch,v=60,lo=50):
    pv=None
    for c in ch:
        pv=s.voic(c,lo,pv,3)
        for k in range(int(c[1])):
            for i,p in enumerate(pv): s.n(name,c[0]+k+.004*i,.55,p,v+(8 if k%2 else 0),hum=.003)
def trip(s,name,ch,v=62,lo=60):
    """Фортепианные триоли ду-вопа."""
    pv=None
    for c in ch:
        pv=s.voic(c,lo,pv,3)
        for k in range(int(c[1]*3)):
            for p in pv: s.n(name,c[0]+k/3,.28,p,v+(8 if k%3==0 else -6),hum=.004)
def pad(s,name,ch,v=60,lo=55,n=3):
    pv=None
    for c in ch:
        pv=s.voic(c,lo,pv,n)
        for p in pv: s.n(name,c[0],c[1]*.99,p,v,hum=.01)
def stab(s,names,ch,hits,v=100,lo=58):
    for b,d in hits:
        c=[x for x in ch if x[0]<=b+.26<x[0]+x[1]]
        if c:
            for i,p in enumerate(s.voic(c[0],lo)): s.n(names[i%len(names)],b,d,p,v,hum=.004)
def band(s):
    s.inst('bs',32,92); s.inst('dr',KIT,62,drum=True); s.inst('pn',0,46)
def two_tone():
    """Two-Tone Shoes: биг-бэнд, си-бемоль мажор."""
    s=Song(172,.64,seed=11); band(s); s.inst('gt',26,34)
    for i,(p,v) in enumerate(((65,62),(65,44),(66,44),(66,40))): s.inst('sx%d'%i,p,v)
    s.inst('tp',56,52); s.inst('tb',57,46); s.inst('cl',71,66)
    A='Bb6 G7 | Cm7 F7 | Bb6 G7 | Cm7 F7 | Fm7 Bb7 | Eb6 Ebm6 | Dm7 G7 | Cm7 F7'; A2=A.rsplit('|',2)[0]+'| Cm7 F7 | Bb6'; B='D9 | D9 | G9 | G9 | C9 | C9 | F9 | F13'
    a='r.1 d5.1 f5.1 d5.1 g5.2 f5.2 | r.1 eb5.1 f5.1 eb5.1 d5.2 c5.2 | r.1 d5.1 f5.1 d5.1 g5.2 bb5.2 | a5.1 g5.1 f5.1 eb5.1 d5.3 r.1 | r.1 d5.1 f5.1 ab5.1 g5.2 f5.2 | eb5.1 g5.1 bb5.1 g5.1 gb5.3 eb5.1 | f5.1 d5.1 bb4.1 d5.1 f5.2 b4.2 | c5.1 d5.1 eb5.1 c5.1 bb4.1 r.3'
    b='f#5.3 e5.1 d5.4 | r.2 a4.1 c5.1 f#5.2 a5.2 | b5.3 a5.1 g5.4 | r.2 d5.1 f5.1 b4.2 d5.2 | e5.3 d5.1 c5.4 | r.2 g4.1 bb4.1 e5.2 g5.2 | a5.3 g5.1 f5.4 | eb5.1 d5.1 c5.1 a4.1 f4.4'
    solo='f5.1 g5.1 bb5.1 d6.1 c6.1 bb5.1 g5.2 | r.1 g5.1 a5.1 c6.1 eb6.2 d6.1 c6.1 | bb5.1 a5.1 bb5.1 d6.1 f6.2 d6.2 | c6.1 bb5.1 a5.1 g5.1 f5.1 eb5.1 c5.2 | r.1 c5.1 eb5.1 ab5.1 bb5.1 c6.1 d6.2 | eb6.3 bb5.1 gb5.2 eb5.2 | f5.1 a5.1 d6.1 a5.1 b5.2 g5.2 | g5.1 eb5.1 c5.1 a4.1 bb4.4'
    sx=['sx0','sx1','sx2','sx3']; at=0
    swingkit(s,4,0,fill=4); i=s.chords('Bb6 G7 | Cm7 F7 | Bb6 G7 | Cm7 F13',0); s.walk('bs',i); four(s,'gt',i); stab(s,['tp','tb'],i,[(0,.4),(1.5,1),(4,.4),(5.5,1),(8,.4),(9.5,1),(12,.4),(12.5,.4),(13.5,1.6)],104); at=16
    for k,(p,m,who) in enumerate(((A,a,0),(A2,a,0),(B,b,0),(A2,a,0),(A,solo,1),(B,b,2),(A2,a,3))):
        c=s.chords(p,at); s.walk('bs',c); swingkit(s,8,at,v=84+4*(who==3)); four(s,'gt',c)
        if who==1: s.mel('cl',solo,at,98); comp(s,'pn',c,62); pad(s,'sx1',c,46,55,2)
        else:
            s.mel(sx,m,at,98,harm=c)
            if who==2: stab(s,['tp','tb'],c,[(at+o+x,d) for o in(0,8,16,24) for x,d in((4,.4),(5.5,.5),(6.5,1.2))],104)
            if who==3 or k==1: stab(s,['tp','tb'],c,[(at+x,.45) for x in(3.5,7.5,11.5,15.5,19.5,23.5)]+[(at+28,.4),(at+29.5,1.2)],100 if who==3 else 84)
            if who==0 and k in(0,2): comp(s,'pn',c,54,rate=.5)
        at+=32
    c=s.chords('Bb69',at); stab(s,['tp','tb'],c,[(at,.4),(at+1,2.5)],110); s.mel(sx,'bb4.1 r.1 f5.5',at,100,harm=c); s.n('bs',at,.5,34,96); s.n('bs',at+1,2.5,34,96); s.n('dr',at,.4,S,96); s.n('dr',at+1,2,CR,100); s.n('dr',at+1,1,K,100)
    return s
def moon():
    """Moon over Main Street: медленная, труба под сурдиной."""
    s=Song(74,.66,seed=12); band(s); s.inst('st',48,44); s.inst('tp',59,74); s.inst('vb',11,40); s.inst('gt',26,30)
    A='Eb6 | Cm7 | Fm7 | Bb7 | Gm7 C7 | Fm7 | Bb9 | Eb6 Bb7'; B='Abmaj7 | Abm6 | Gm7 | C7b9 | Fm7 | F9 | Fm7 | Bb13'
    a='g4.3 bb4.1 eb5.4 | d5.3 c5.1 g4.4 | ab4.3 c5.1 eb5.3 f5.1 | d5.6 r.2 | bb4.3 d5.1 e5.2 c5.2 | ab4.3 c5.1 f5.3 eb5.1 | d5.2 c5.2 bb4.2 f4.2 | g4.6 r.2'
    b='c5.3 eb5.1 g5.4 | f5.3 eb5.1 cb5.4 | bb4.3 d5.1 f5.4 | e5.2 db5.2 bb4.2 g4.2 | ab4.3 c5.1 eb5.4 | a4.3 c5.1 eb5.2 g5.2 | f5.4 eb5.2 c5.2 | d5.4 bb4.4'
    at=0; i=s.chords('Eb6 Cm7 | Fm7 Bb7',0); pad(s,'st',i,54,58); s.mel('vb','bb5.1 g5.1 eb5.1 bb4.1 c5.1 eb5.1 g5.2 | ab5.1 f5.1 c5.1 ab4.1 bb4.4',0,70); s.walk('bs',i,two=True); at=8
    for p,m in ((A,a),(B,b),(A,a)):
        c=s.chords(p,at); s.walk('bs',c,84,two=True); pad(s,'st',c,54,58); comp(s,'pn',c,52,rate=.5); s.mel('tp',m,at,92)
        for q in range(8):
            o=at+q*4
            for k in range(4): s.n('dr',o+k,.5,RD,52); 
            for k in (1,3): s.n('dr',o+k,.3,S,48)
            s.n('dr',o,.3,K,56)
            if q%2: s.mel('vb','r.5 bb5.1 g5.1 eb5.1' if 'Eb' in p.split('|')[q] else 'r.6 f5.1 ab5.1',o,56)
        at+=32
    c=s.chords('Eb6',at); pad(s,'st',c,56,58,4); s.mel('tp','eb5.8',at,84); s.mel('vb','g4.1 bb4.1 eb5.1 g5.1 bb5.4',at,66); s.n('bs',at,3.8,27,84); return s
BL='{0}7 | {1}7 | {0}7 | {0}7 | {1}7 | {1}7 | {0}7 | {0}7 | {2}7 | {1}7 | {0}7 | {0}7 {2}7'
def hop():
    """Jukebox Hop: рок-н-ролл на двенадцать тактов, ля мажор, саксофон."""
    s=Song(178,.60,seed=13); s.inst('bs',32,94); s.inst('dr',0,74,drum=True); s.inst('pn',0,56); s.inst('sx',66,84); s.inst('sy',65,44); s.inst('gt',27,70)
    P=BL.format('A','D','E')
    riff='a4.1 c#5.1 e5.1 f#5.1 g5.2 f#5.1 e5.1 | r.1 d5.1 f#5.1 a5.1 f#5.2 d5.2 | a4.1 c#5.1 e5.1 f#5.1 g5.2 a5.2 | r.1 g5.1 f#5.1 e5.1 c#5.2 a4.2 | d5.1 f#5.1 a5.1 b5.1 c6.2 b5.1 a5.1 | r.1 a5.1 f#5.1 d5.1 b4.2 d5.2 | a4.1 c#5.1 e5.1 f#5.1 g5.2 e5.2 | c5.1 c#5.1 e5.1 c#5.1 a4.4 | e5.1 g#5.1 b5.1 g#5.1 e5.2 d5.2 | d5.1 f#5.1 a5.1 f#5.1 d5.2 b4.2 | a4.1 c#5.1 e5.1 a5.1 g5.1 f#5.1 e5.1 c#5.1 | a4.2 r.2 e5.2 g#5.2'
    gtr='e5.1 g5.1 a5.2 e5.1 g5.1 a5.2 | c6.2 a5.1 f#5.1 d5.4 | a5.1 a5.1 g5.1 e5.1 c5.1 c#5.1 a4.2 | r.2 e5.1 g5.1 a5.1 c6.1 c#6.2 | d6.1 c6.1 a5.1 f#5.1 a5.2 d6.2 | c6.1 a5.1 g5.1 f5.1 d5.4 | e5.1 g5.1 a5.1 g5.1 c6.1 a5.1 g5.1 e5.1 | c5.1 c#5.1 e5.2 a4.4 | b5.1 b5.1 g#5.1 e5.1 d5.2 e5.2 | a5.1 a5.1 f#5.1 d5.1 c5.2 d5.2 | e5.1 g5.1 a5.1 c6.1 c#6.2 a5.2 | a5.1 g5.1 e5.1 c#5.1 e5.4'
    def boog(c):
        for b,d,r,q,_ in c:
            lo=33+((r-33)%12)
            for k,x in list(enumerate((0,4,7,9,10,9,7,4)))[:int(d*2)]: s.n('bs',b+k*.5,.45,lo+x-(12 if lo+x>45 else 0),92+(6 if k%2==0 else -4))
    at=0
    for j,(m,w) in enumerate(((riff,'sx'),(riff,'sx'),(gtr,'gt'),(riff,'sx'),(riff,'sx'))):
        c=s.chords(P,at); boog(c); s.mel(w,m,at,102 if w=='sx' else 96)
        if j in(1,4): s.mel('sy',m,at,84,oct=0)
        for b in range(12):
            o=at+b*4
            for k in range(8): s.n('dr',o+k*.5,.2,HH if j!=2 else RD,70+(10 if k%2==0 else -8))
            for k in (1,3): s.n('dr',o+k,.2,S,108)
            for k in (0,2,2.5): s.n('dr',o+k,.2,K,98)
            if b in(3,7): [s.n('dr',o+3+x,.2,S,90) for x in(0,.5)]
            if b==11: [s.n('dr',o+2+x*.5,.2,d,100) for x,d in enumerate((S,T1,T2,S))]
        s.n('dr',at,1,CR,104)
        for bb,d,r,q,_ in c:
            v=s.voic((bb,d,r,q,''),62,None,3)
            for k in range(int(d*2)):
                if k%2 or j==2: [s.n('pn',bb+k*.5,.3,p,72+(8 if k%2 else -8)) for p in v]
        at+=48
    for k,p in ((0,'a4'),(.5,'c#5'),(1,'e5')): s.n('sx',at+k,.4,nn(p),104)
    s.n('sx',at+1.5,2.4,nn('a5'),108); [s.n('pn',at+1.5,2.4,p,90) for p in(57,61,64,67,69)]; s.n('bs',at,.5,33,100); s.n('bs',at+1.5,2.4,33,100); s.n('dr',at+1.5,2,CR,112); s.n('dr',at+1.5,.5,K,110); return s
def milkshake():
    """Milkshake for Two: ду-воп, хор «у» и «а», саксофон."""
    s=Song(78,.667,seed=14); s.inst('bs',32,84); s.inst('dr',KIT,56,drum=True); s.inst('pn',0,58); s.inst('oo',53,50); s.inst('aa',52,40); s.inst('ld',53,62); s.inst('sx',66,74); s.inst('gt',26,34); s.inst('vb',11,34)
    V='C6 | Am7 | Dm7 | G7'; V2='C6 | Am7 | Dm7 | G7 C6'; B='F6 | Fm6 | C6 | C7 | F6 | D9 | Dm7 | G7'
    a='g4.2 c5.1 e5.1 d5.2 c5.2 | a4.2 c5.1 e5.1 g5.4 | f5.2 e5.1 d5.1 a4.2 d5.2 | b4.2 d5.1 f5.1 e5.1 d5.1 b4.2'
    a2='g5.3 e5.1 d5.2 c5.2 | e5.3 c5.1 a4.4 | d5.2 f5.1 a5.1 g5.2 f5.2 | d5.2 b4.2 c5.4'
    b='a5.3 g5.1 f5.4 | ab5.3 g5.1 f5.4 | g5.3 e5.1 c5.4 | bb4.2 c5.2 e5.2 g5.2 | a5.3 g5.1 f5.4 | f#5.3 e5.1 d5.4 | f5.2 e5.2 d5.2 a4.2 | b4.4 g4.4'
    at=0; c=s.chords(V,0); trip(s,'pn',c,58); s.walk('bs',c,80,two=True); pad(s,'oo',c,58,60); at=16
    plan=((V,a),(V2,a2),(B,b),(V,a),(V2,a2))
    for j,(p,m) in enumerate(plan):
        c=s.chords(p,at); n=len(c); trip(s,'pn',c,56); s.walk('bs',c,82,two=True); pad(s,'aa' if p is B else 'oo',c,58,57)
        s.mel('sx' if p is B else 'ld',m,at,96,oct=0)
        for q in range(n):
            o=at+q*4
            for k in range(12): s.n('dr',o+k/3,.2,HH,44+(8 if k%3==0 else -4))
            for k in(1,3): s.n('dr',o+k,.3,S,70)
            for k in(0,2): s.n('dr',o+k,.3,K,70)
            for k in(1,3): [s.n('gt',o+k,.4,x,58) for x in s.voic(c[q],55,None,3)]
            if q==n-1: [s.n('dr',o+3+k/3,.2,d,66) for k,d in enumerate((S,T1,T2))]
        at+=n*4
    c=s.chords('C6 Am7 | Dm7 G7 | Cmaj9',at); pad(s,'oo',c,60,60); s.walk('bs',c,78,two=True); s.mel('ld','e5.4 c5.4 | d5.4 b4.4 | c5.8',at,92); s.mel('vb','r.8 r.8 c5.1 e5.1 g5.1 b5.1 d6.4',at,64); return s
def boogie():
    """Chrome Bumper Boogie: рояль, фа мажор."""
    s=Song(166,.62,seed=15); s.inst('lh',0,64); s.inst('rh',0,86); s.inst('bs',32,70); s.inst('dr',KIT,60,drum=True)
    P=BL.format('F','Bb','C')
    c1='f5.1 a5.1 c6.1 d6.1 eb6.1 d6.1 c6.1 a5.1 | bb5.1 d6.1 f6.1 d6.1 ab5.2 f5.2 | r.1 c6.1 a5.1 c6.1 d6.1 c6.1 a5.1 f5.1 | g#5.1 a5.1 c6.2 f5.4 | bb5.1 d6.1 f6.1 g6.1 ab6.1 g6.1 f6.1 d6.1 | c#6.1 d6.1 f6.2 bb5.4 | c6.1 a5.1 f5.1 a5.1 c6.1 a5.1 g#5.1 a5.1 | f5.2 eb5.2 c5.2 a4.2 | g5.1 bb5.1 c6.1 e6.1 g6.1 e6.1 c6.2 | f6.1 d6.1 bb5.1 ab5.1 f5.2 d5.2 | f5.1 a5.1 c6.1 a5.1 eb6.1 d6.1 c6.1 a5.1 | f5.2 c5.1 c#5.1 e5.2 g5.2'
    c2='c6.1 c6.1 c6.1 a5.1 c6.1 a5.1 f5.2 | d6.1 d6.1 d6.1 bb5.1 d6.1 bb5.1 ab5.2 | c6.1 c6.1 c6.1 a5.1 c6.1 a5.1 f5.2 | eb6.2 d6.2 c6.2 a5.2 | f6.1 f6.1 d6.1 bb5.1 f6.1 d6.1 bb5.2 | ab6.2 g6.1 f6.1 d6.4 | c6.1 f6.1 c6.1 a5.1 c6.1 f6.1 c6.2 | a5.1 g#5.1 a5.1 c6.1 f5.4 | g6.1 e6.1 c6.1 bb5.1 g5.2 c6.2 | f6.1 d6.1 bb5.1 ab5.1 f5.2 bb5.2 | a5.1 c6.1 f6.1 a6.1 f6.1 c6.1 a5.2 | f5.4 r.4'
    at=0
    for j,m in enumerate((c1,c2,c1,c2,c1)):
        c=s.chords(P,at)
        for b,d,r,q,_ in c:
            lo=41+((r-41)%12); lo-=12 if lo>48 else 0
            for k,x in enumerate((0,12,4,16,7,19,9,21) if j%2 else (0,4,7,9,10,9,7,4)):
                if k<d*2: s.n('lh',b+k*.5,.45,lo+x-(0 if j%2==0 else 12),84+(6 if k%2==0 else -6))
            s.n('bs',b,.9,lo-12+(12 if lo<40 else 0),84)
            if d>=4: s.n('bs',b+2,.9,lo-12+7,78)
        s.mel('rh',m,at,100,harm=None)
        for tok in range(12):                                                # вторая нота в правой руке на сильных долях
            o=at+tok*4; ch=[x for x in c if x[0]<=o][-1]; [s.n('rh',o+k,.4,p,78) for k in((0,) if j%2==0 else (1,3)) for p in s.voic(ch,62,None,2)]
        swingkit(s,12,at,78,ride=HH if j%2==0 else RD,fill=4); at+=48
    [s.n('rh',at+k,.4,nn(p),100) for k,p in((0,'f6'),(.5,'d6'),(1,'c6'),(1.5,'a5'))]; [s.n('rh',at+2,2.5,p,98) for p in(65,69,72,75,77)]; s.n('lh',at+2,2.5,41,98); s.n('bs',at+2,2.5,29,96); s.n('dr',at+2,2,CR,90); return s
def mambo():
    """Mambo at the Metro: ля минор, медь и рояль."""
    s=Song(186,0,seed=16); s.inst('bs',32,90); s.inst('dr',0,80,drum=True); s.inst('pn',0,70); s.inst('tp',56,66); s.inst('t2',56,46); s.inst('tb',57,58); s.inst('sx',65,60); s.inst('fl',73,66)
    V='Am7 | D9 | Am7 | D9 | Dm7 | G9 | Cmaj7 | E7b9'; 
    a='r.1 e5.1 a5.1 b5.1 c6.2 b5.1 a5.1 | r.1 f#5.1 a5.1 f#5.1 e5.4 | r.1 e5.1 a5.1 b5.1 c6.2 e6.2 | d6.1 c6.1 a5.1 f#5.1 a5.4 | r.1 d5.1 f5.1 a5.1 c6.2 a5.1 f5.1 | r.1 g5.1 b5.1 a5.1 g5.2 f5.2 | e5.3 g5.1 b5.2 g5.2 | g#5.1 b5.1 d6.1 b5.1 g#5.2 e5.2'
    f='a5.1 c6.1 e6.1 a6.1 g6.2 e6.1 c6.1 | d6.3 c6.1 a5.4 | r.2 a5.1 c6.1 d6.1 e6.1 g6.2 | f#6.1 e6.1 d6.1 c6.1 a5.4 | f6.1 e6.1 d6.1 a5.1 c6.2 d6.2 | b5.1 d6.1 g6.1 f6.1 d6.4 | e6.1 d6.1 c6.1 b5.1 g5.2 c6.2 | b5.1 g#5.1 f5.1 d5.1 e5.4'
    def rhythm(c,at,bars,hot):
        for b,d,r,q,_ in c:                                                  # тумбао
            lo=33+((r-33)%12); lo-=12 if lo>43 else 0
            s.n('bs',b+1.5,1.4,lo+7 if lo+7<48 else lo-5,92); s.n('bs',b+3,1.4,lo,94)
            v=s.voic((b,d,r,q,''),60,None,3); lowp=v[0]-12
            for k in range(8):                                               # монтуно
                P=[lowp,v[0]+12] if k in(0,3,6) else [v[1]] if k in(1,4,7) else [v[2]]
                [s.n('pn',b+k*.5,.42,p,84 if k in(0,3,6) else 70,hum=.004) for p in P]
        for b in range(bars):
            o=at+b*4
            for k in range(8): s.n('dr',o+k*.5,.2,{0:64,1:64,2:62,3:64,4:64,5:64,6:63,7:63}[k],74+(16 if k in(2,6,7) else -10))
            for k in (0,2): s.n('dr',o+k,.2,56,76 if hot else 58)
            for k in (.5,1,2.5,3): s.n('dr',o+k,.2,56 if hot else 69,56)
            for k in ((0,1.5,3) if b%2==0 else (1,2)): s.n('dr',o+k,.2,75,78)
            if (b+1)%8==0: [s.n('dr',o+2+k*.5,.2,d,92) for k,d in enumerate((66,66,65,65))]
    at=0; c=s.chords('Am7 | D9 | Am7 | D9',0); rhythm(c,0,4,False); at=16
    for j,(w,m) in enumerate((('tp',a),('tp',a),('fl',f),('sx',a),('tp',a))):
        c=s.chords(V,at); rhythm(c,at,8,j in(1,4)); s.mel([w,'t2','tb'] if w=='tp' else w,m,at,102,harm=c if w=='tp' else None)
        if j in(2,3): stab(s,['tb','t2'],c,[(at+x+o,.4) for o in(0,8,16,24) for x in(5.5,6.5,7)],88,55)
        if j==4: stab(s,['sx'],c,[(at+x,.5) for x in(3.5,11.5,19.5,27.5)],92,60)
        at+=32
    c=s.chords('Am6',at); stab(s,['tp','t2','tb'],c,[(at,.4),(at+1.5,.4),(at+3,.5)],112); s.n('bs',at,.5,33,98); s.n('bs',at+3,.6,33,104); [s.n('dr',at+k,.3,d,108) for k,d in((0,66),(1.5,65),(3,CR),(3,K))]; return s
def fog():
    """Harbor Fog: медленный минор, тенор-саксофон."""
    s=Song(68,.66,seed=17); band(s); s.inst('sx',66,86); s.inst('gt',26,40); s.inst('vb',11,34); s.inst('st',48,30)
    A='Dm9 | Bb9 | Em7b5 | A7b9 | Dm9 | Gm7 | Em7b5 A7b9 | Dm6'; B='Gm7 | C9 | Fmaj7 | Bbmaj7 | Em7b5 | A7b9 | Dm9 | A7#5'
    a='a4.1 d5.1 f5.1 e5.4 r.1 | d5.2 ab4.1 bb4.1 c5.4 | g4.1 bb4.1 d5.1 e5.3 d5.2 | c#5.2 bb4.2 g4.1 e4.3 | a4.1 d5.1 f5.1 a5.4 r.1 | g5.2 f5.1 d5.1 bb4.4 | bb4.2 g4.2 a4.1 c#5.1 e5.2 | d5.6 r.2'
    b='bb4.3 d5.1 f5.4 | e5.2 d5.2 bb4.1 g4.3 | a4.3 c5.1 e5.4 | d5.2 f5.2 a5.4 | g5.3 e5.1 bb4.4 | a4.2 c#5.2 e5.2 g5.2 | f5.4 e5.2 d5.2 | c#5.4 a4.4'
    at=0; c=s.chords('Dm9 | A7#5',0); s.walk('bs',c,80); comp(s,'pn',c,50,rate=.5); s.mel('vb','d6.1 a5.1 f5.1 e5.1 d5.4 | c#6.1 a5.1 f5.1 c#5.1 a4.4',0,60); at=8
    for p,m in ((A,a),(B,b),(A,a)):
        c=s.chords(p,at); s.walk('bs',c,84); comp(s,'pn',c,50,rate=.55); pad(s,'st',c,42,57); s.mel('sx',m,at,94,leg=.98)
        for q in range(8):
            o=at+q*4
            for k,x in((0,0),(1,4),(1.5,-10),(2,0),(3,4),(3.5,-10)): s.n('dr',o+k,.4,RD,50+x)
            for k in(1,3): s.n('dr',o+k,.3,PH,46)
            for k in(0,2): s.n('dr',o+k,.5,S,34)
            if q%4==3: s.mel('gt','r.4 a4.1 d5.1 e5.2',o,64)
        at+=32
    c=s.chords('Dm9',at); comp(s,'pn',c,50,rate=1,style=((0,3.5),)); s.mel('sx','d5.2 e5.6',at,84); s.n('bs',at,3.8,26,82); s.mel('vb','f5.1 a5.1 e6.6',at,54); return s
def rocket():
    """Radio Rocket: рокабилли, ми мажор, эхо на гитаре."""
    s=Song(196,.58,seed=18); s.inst('bs',32,96); s.inst('dr',KIT,60,drum=True); s.inst('gt',27,88); s.inst('ec',27,26); s.inst('ac',25,42); s.inst('pn',0,34)
    P=BL.format('E','A','B')
    r1='e4.1 g#4.1 b4.1 c#5.1 d5.2 c#5.1 b4.1 | c#5.1 e5.1 g5.1 e5.1 c#5.2 a4.2 | e4.1 g#4.1 b4.1 c#5.1 d5.2 e5.2 | g5.1 g#5.1 e5.1 d5.1 b4.4 | a4.1 c#5.1 e5.1 f#5.1 g5.2 f#5.1 e5.1 | r.1 c#5.1 e5.1 a5.1 g5.2 e5.2 | b4.1 d5.1 e5.1 g5.1 g#5.2 e5.2 | d5.1 b4.1 g#4.1 b4.1 e4.4 | b4.1 d#5.1 f#5.1 a5.1 f#5.2 d#5.2 | a4.1 c#5.1 e5.1 g5.1 e5.2 c#5.2 | e5.1 d5.1 b4.1 g#4.1 a4.1 a#4.1 b4.2 | e4.2 b4.2 d#5.2 f#5.2'
    r2='b5.1 g5.1 e5.1 b5.1 g5.1 e5.1 b5.1 g5.1 | a5.1 g5.1 e5.1 a5.1 g5.1 e5.1 c#5.2 | e5.1 g5.1 g#5.1 b5.1 e6.2 d6.1 b5.1 | g#5.2 e5.2 r.4 | c#6.1 a5.1 e5.1 c#6.1 a5.1 e5.1 c#6.1 a5.1 | g5.2 e5.2 c#5.2 a4.2 | b5.1 g#5.1 e5.1 b5.1 d6.2 b5.2 | g5.1 g#5.1 e5.2 b4.4 | f#5.1 a5.1 b5.1 d#6.1 b5.2 a5.2 | e5.1 g5.1 a5.1 c#6.1 a5.2 g5.2 | g#5.1 b5.1 d6.1 b5.1 g#5.1 e5.1 d5.1 b4.1 | e5.4 r.4'
    at=0
    for j,m in enumerate((r1,r2,r1,r2,r1)):
        c=s.chords(P,at)
        for b,d,r,q,_ in c:                                                  # слэп: нота и щелчок
            lo=28+((r-28)%12)
            for k,x in((0,0),(1,7),(2,9 if s.rng.random()<.5 else 0),(3,7)):
                if k<d: s.n('bs',b+k,.7,lo+x,98)
            for k in range(int(d)): s.n('dr',b+k+.5,.1,31,74); s.n('dr',b+k,.1,RS,46)
            v=s.voic((b,d,r,q,''),55,None,3)
            for k in range(int(d*2)): [s.n('ac',b+k*.5+.01*i,.3,p,58+(14 if k%2 else -4),hum=.002) for i,p in enumerate(v)]
            if j%2: [s.n('pn',b+k,.3,p+12,62) for k in(1,3) if k<d for p in v]
            for k in(1,3):
                if k<d: s.n('dr',b+k,.3,S,88)
            for k in(0,2):
                if k<d: s.n('dr',b+k,.3,K,84)
        s.mel('gt',m,at,100); s.mel('ec',m,at+.42,84); at+=48
    [s.n('gt',at,3,p,100) for p in(52,56,59,61,66)]; s.n('bs',at,2.5,28,104); s.n('dr',at,2,CR,92); return s
ALL=dict(two_tone=two_tone,moon=moon,hop=hop,milkshake=milkshake,boogie=boogie,mambo=mambo,fog=fog,rocket=rocket)
if __name__=='__main__':
    import sys
    for k,f in ALL.items():
        if len(sys.argv)>1 and k not in sys.argv[1:]: continue
        print(k,f().render('out/'+k,old))
