"""Cat speech for the radio: soft meows drawn from harmonics, no recordings. Every host has an own voice."""
import numpy as np
SR=32000
V=dict(m=((330,90,1),(1100,200,.10),(2500,300,.05)), i=((560,110,1),(2700,260,.34),(3700,400,.16)), e=((820,140,1),(2250,240,.42),(3500,400,.16)),
       a=((1150,190,1),(1850,260,.62),(3500,420,.18)), o=((760,130,1),(1250,200,.45),(3200,420,.08)), u=((520,110,1),(980,190,.22),(3000,420,.05)))
def smooth(x): x=np.clip(x,0,1); return x*x*(3-2*x)
def curve(pts,u):
    """Плавная кривая через точки (место, значение)."""
    p=np.array([a for a,_ in pts]); v=np.array([b for _,b in pts],float); i=np.clip(np.searchsorted(p,u,'right')-1,0,len(p)-2)
    return v[i]+(v[i+1]-v[i])*smooth((u-p[i])/(p[i+1]-p[i]))
# слово: гласные по ходу, рисунок высоты, громкость
W=dict(mew=([(0,'m'),(.16,'i'),(.5,'e'),(1,'u')],[(0,.92),(.35,1.12),(1,.9)],.36),
       meow=([(0,'m'),(.14,'i'),(.42,'a'),(.72,'o'),(1,'u')],[(0,.86),(.36,1.14),(1,.76)],.60),
       meoow=([(0,'m'),(.10,'i'),(.34,'a'),(.66,'o'),(1,'u')],[(0,.84),(.3,1.16),(.6,1.05),(1,.70)],.90),
       nya=([(0,'m'),(.18,'i'),(.5,'a'),(1,'a')],[(0,.95),(.4,1.10),(1,1.0)],.37),
       mrrp=([(0,'m'),(.45,'e'),(1,'i')],[(0,.72),(.6,.98),(1,1.18)],.36),
       mrow=([(0,'m'),(.3,'o'),(.6,'a'),(1,'o')],[(0,.80),(.5,1.02),(1,.84)],.50))
HOST=dict(whiskers=dict(f=560,bright=1.0,breath=.030,size=1.0,pace=1.0,vib=.010), ember=dict(f=470,bright=1.25,breath=.042,size=.93,pace=.90,vib=.007),
          mochi=dict(f=610,bright=.62,breath=.040,size=1.03,pace=1.28,vib=.013), biscuit=dict(f=430,bright=.85,breath=.022,size=.88,pace=1.12,vib=.022),
          kitten=dict(f=700,bright=.95,breath=.030,size=1.10,pace=.92,vib=.009), aunt=dict(f=500,bright=.90,breath=.028,size=.96,pace=1.05,vib=.016))
def word(w,host,rng,f=1.0,dur=None,end=1.0,sing=None,vel=1.0):
    """Одно слово. end — куда уходит интонация в конце; sing — точная нота, Гц."""
    h=HOST[host]; vow,pit,d=W[w]; d=(dur if dur else d*h['pace']*rng.uniform(.9,1.14)); n=int(d*SR); u=np.arange(n)/n; t=np.arange(n)/SR
    if sing: f0=sing*curve([(0,.90),(min(.25,.09/d),1),(.8,1),(1,.985)],u)
    else: f0=h['f']*f*curve([(a,b*(1+(end-1)*a)) for a,b in pit],u)*rng.uniform(.97,1.03)
    g=np.cumsum(rng.standard_normal(n)*.0011); g-=np.linspace(g[0],g[-1],n); k=int(.012*SR); g=np.convolve(g,np.ones(k)/k,'same')
    f0=f0*(1+h['vib']*np.sin(2*np.pi*5.6*t+rng.uniform(0,6))*smooth((t-.16)/.2)+np.clip(g,-.012,.012))
    ph=2*np.pi*np.cumsum(f0)/SR; out=np.zeros(n); K=int(min(26,7500/f0.min()))
    P=[a for a,_ in vow]
    def par(j,q): return curve([(a,V[v][j][q]) for a,v in vow],u)
    F=[(par(j,0)*h['size'],par(j,1),par(j,2)) for j in range(3)]
    PW=np.zeros(n)
    for k in range(1,K+1):
        fk=f0*k; A=np.zeros(n)
        for c,b,a in F: A+=a/(1+((fk-c)/(b*2.3))**2)
        A+=.10*np.exp(-fk/900)                                   # основной тон никогда не пропадает: голос тёплый
        A*=np.minimum(1,(1000/np.maximum(fk,1000))**(1.1/h['bright'])); A*=smooth((7200-fk)/1200)
        PW+=A*A; out+=A*np.sin(ph*k+(k*k*.37))
    out/=np.maximum(np.sqrt(PW),PW.max()**.5*.15)**.8                # громкость ровная, когда обертоны проходят мимо гласной
    nz=rng.standard_normal(n+400); S=np.fft.rfft(nz); fr=np.fft.rfftfreq(len(nz),1/SR); S*=np.exp(-((fr-3400)/1700)**2); nz=np.fft.irfft(S,len(nz))[:n]; nz/=nz.std()+1e-9
    at=min(.15,d*.42); rl=min(.24,d*.52); env=smooth(t/at)*smooth((d-t)/rl)
    env*=curve([(0,.7),(.35,1),(1,.7)],u)
    if w=='mrrp': env=env*(1-.26*(.5+.5*np.sin(2*np.pi*23*t))*smooth((1-u)/.35))      # мягкая трель
    o=out/(np.abs(out).max()+1e-9)+nz*h['breath']
    return o*env*vel
def purr(d,rng,vel=.10):
    n=int(d*SR); t=np.arange(n)/SR; z=rng.standard_normal(n); S=np.fft.rfft(z); fr=np.fft.rfftfreq(n,1/SR); S*=np.exp(-((fr-240)/170)**2); z=np.fft.irfft(S,n); z/=z.std()
    r=24+2*np.sin(2*np.pi*.5*t); p=(.5+.5*np.sin(2*np.pi*np.cumsum(r)/SR))**2.2
    return z*p*smooth(t/.25)*smooth((d-t)/.35)*vel
def put(o,x,at,g=1):
    i=int(at*SR); j=min(len(o),i+len(x)); o[i:j]+=x[:j-i]*g
def room(x,rng,wet=.16,d=.22):
    n=int(d*SR); ir=rng.standard_normal(n)*np.exp(-np.arange(n)/SR/(d/5)); k=12; ir=np.convolve(ir,np.ones(k)/k,'same'); ir/=np.sqrt((ir**2).sum())
    N=len(x)+n; y=np.fft.irfft(np.fft.rfft(x,N)*np.fft.rfft(ir,N),N)[:len(x)]; return x+y*wet
EN=dict(mew='mew',meow='meow',meoow='meooow',nya='nya',mrrp='mrrp',mrow='mrow',purr='prrr')
RU=dict(mew='мью',meow='мяу',meoow='мяу-у',nya='ня',mrrp='мрр',mrow='мроу',purr='мур-р')
import re
def speak(text,host,seed):
    """Речь по английскому тексту: предложения, запятые, вопросы и восклицания те же, слов втрое меньше, темп спокойный. -> звук, (en, ru)"""
    rng=np.random.default_rng(seed); h=HOST[host]; out=np.zeros(int(60*SR)); at=.05; E=[];R=[]
    for s in re.findall(r'[^.!?]+[.!?]+',text):
        mark=s.strip()[-1]; parts=[p for p in re.split(r'[,:;]',s.strip()[:-1]) if p.strip()]; e=[];r=[]; prev=None
        for pi,p in enumerate(parts):
            syl=max(1,len(re.findall(r'[aeiouy]+',p.lower()))); n=max(1,round(syl/3.1)); last=pi==len(parts)-1; pe=[];pr=[]
            for i in range(n):
                fin=last and i==n-1
                if fin: w='mrow' if mark=='?' and rng.random()<.4 else rng.choice(['meow','meoow','meow']) if n>1 or syl>2 else 'mew'
                elif i==n-1: w=rng.choice(['meow','mrow','nya'])
                else:
                    w=rng.choice(['mew','nya','mrrp','meow','mrow'],p=[.28,.22,.20,.18,.12])
                    if w==prev: w={'mew':'nya','nya':'mrow','mrrp':'mew','meow':'mew','mrow':'nya'}[w]
                prev=w
                # мелодия фразы: начало выше, к концу ниже; вопрос уходит вверх
                arc=1.10-.18*(i+.5)/n-.05*pi; arc*=1.05 if mark=='!' else 1
                end=1.34 if fin and mark=='?' else .92 if fin and mark=='.' else 1.0
                x=word(w,host,rng,arc,end=end,vel=.92 if not fin else 1); put(out,x,at); at+=len(x)/SR+rng.uniform(.02,.07)*h['pace']-.05
                pe.append(EN[w]); pr.append(RU[w])
            at+=.17*h['pace']; e.append(' '.join(pe)); r.append(' '.join(pr))
        es=', '.join(e)+mark; rs=', '.join(r)+mark
        if host=='mochi' and rng.random()<.5:
            put(out,purr(.9,rng,.13),at); at+=.7; es+=' Prrr.'; rs+=' Мур-р.'
        E.append(es[0].upper()+es[1:]); R.append(rs[0].upper()+rs[1:]); at+=.30*h['pace']
    o=room(out[:int((at+.15)*SR)],rng); return o/np.abs(o).max()*.8,' '.join(E),' '.join(R)
def song(notes,host,seed,words=None):
    """Коты поют: [(начало с, длина с, нота midi)], хор из трёх голосов."""
    rng=np.random.default_rng(seed); T=max(a+d for a,d,_ in notes)+.6; o=np.zeros(int(T*SR))
    for j,(a,d,m) in enumerate(notes):
        for k,(c,g) in enumerate(((1,1),(1.006,.5),(.994,.5))): put(o,word((words or ['nya'])[j%len(words or [1])],host,rng,dur=d,sing=440*2**((m-69)/12)*c),a+k*.012,g)
    o=room(o,rng,.25,.4); return o/np.abs(o).max()*.8
if __name__=='__main__':
    import soundfile as sf,pyworld as pw,scipy.signal as ss
    T="DJ Whiskers here. If you are driving right now, look at the road. If there is a sheep on the road, it can see you too."
    for h in HOST:
        x,e,r=speak(T,h,3); sf.write(f'out/v_{h}.wav',x,SR)
        f,_=pw.harvest(x,SR,f0_floor=150,f0_ceil=1500); v=f[f>0]; S=np.abs(np.fft.rfft(x)); fr=np.fft.rfftfreq(len(x),1/SR); e2=ss.sosfiltfilt(ss.butter(2,20,fs=SR,output='sos'),np.abs(x)); pk=ss.find_peaks(e2,height=e2.max()*.25,distance=SR//20)[0]
        print(h,'dur %.1f f0 %d (%d-%d) centroid %d syll/s %.1f attack %.1f'%(len(x)/SR,np.median(v),*np.percentile(v,[5,95]),(S*S*fr).sum()/(S*S).sum(),len(pk)/(len(x)/SR),np.diff(e2).max()*SR/e2.max()),'|',e[:90])
