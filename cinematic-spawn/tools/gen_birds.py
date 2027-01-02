"""Щебет для входа в мир: всё синтезировано, чужих записей нет. Кольцо 11 с, стык не слышен."""
import numpy as np, soundfile as sf, subprocess, sys
R=44100; N=int(R*11); rng=np.random.default_rng(5); out=np.zeros((N,2))
def tone(pts,dur,am=0,fm=0,rate=0,h2=.10,h3=.03):
    """Свист: высота идёт по точкам (доля времени, Гц), на ней мелкая дрожь."""
    n=int(dur*R); t=np.arange(n)/R; u=np.linspace(0,1,n); xs,ys=zip(*pts)
    f=np.exp(np.interp(u,xs,np.log(ys))); k=max(3,int(.004*R)); f=np.convolve(np.pad(f,k,mode='edge'),np.ones(2*k+1)/(2*k+1),'valid')
    f=f*(1+fm*np.sin(2*np.pi*rate*t+rng.uniform(0,6))); ph=2*np.pi*np.cumsum(f)/R
    e=np.minimum(1,t/.006)*np.minimum(1,(dur-t)/.016); e=np.clip(e,0,1); e=np.sin(e*np.pi/2)**1.5*(1-.35*u)
    if am: e=e*(1-am*(.5+.5*np.sin(2*np.pi*rate*t)))
    return (np.sin(ph)+h2*np.sin(2*ph+.4)+h3*np.sin(3*ph))*e
def put(s,at,pan,g,far):
    """Поставить звук: слева-справа, чем дальше, тем глуше и тем больше отзвука."""
    if far>.25:
        a=np.exp(-2*np.pi*(9000-6000*far)/R); y=np.empty_like(s); z=0
        for i,v in enumerate(s): z=v*(1-a)+z*a; y[i]=z
        s=y
    i=int(at*R)
    for c,w in ((0,np.cos((pan+1)*np.pi/4)),(1,np.sin((pan+1)*np.pi/4))):
        d=int((.0005*max(0,pan) if c==0 else .0005*max(0,-pan))*R)
        idx=(i+d+np.arange(len(s)))%N; np.add.at(out[:,c],idx,s*g*w)
def swallow(at,pan,g,far):
    for _ in range(rng.integers(5,10)):                                     # скороговорка ласточки
        b=rng.uniform(3600,5200); d=rng.uniform(.035,.075); k=rng.choice([0,1,2])
        p=[(0,b*1.25),(1,b*.8)] if k==0 else [(0,b*.8),(.5,b*1.3),(1,b)] if k==1 else [(0,b*.9),(1,b*1.35)]
        put(tone(p,d),at,pan,g*rng.uniform(.6,1),far); at+=d+rng.uniform(.012,.05)
    if rng.random()<.6: put(tone([(0,3300),(1,3000)],.19,am=.8,rate=38),at+.02,pan,g*.6,far)
def tit(at,pan,g,far):
    hi=rng.uniform(4300,5000); lo=hi*rng.uniform(.72,.8)                    # синица: «ти-та, ти-та»
    for _ in range(rng.integers(2,5)):
        put(tone([(0,hi*.97),(.3,hi),(1,hi*.99)],.085,h2=.05),at,pan,g,far); at+=.115
        put(tone([(0,lo*1.02),(1,lo)],.115,h2=.06),at,pan,g*.9,far); at+=.175
def sparrow(at,pan,g,far):
    for _ in range(rng.integers(2,6)):
        b=rng.uniform(3000,3900); put(tone([(0,b),(.35,b*1.45),(1,b*.85)],rng.uniform(.06,.10),h2=.22,h3=.08),at,pan,g*rng.uniform(.7,1),far); at+=rng.uniform(.16,.30)
def trill(at,pan,g,far):
    b=rng.uniform(4200,5600)                                                # трель, которая спускается
    for i in range(rng.integers(8,15)):
        put(tone([(0,b*1.12),(1,b*.92)],.038),at,pan,g*(.5+.5*np.sin(min(1,i/5)*np.pi/2)),far); at+=.055; b*=.985
def whistle(at,pan,g,far):
    b=rng.uniform(2300,2900)
    for k in rng.choice([1,1.12,1.26,.89,1.5],size=3,replace=False): d=rng.uniform(.13,.24); put(tone([(0,b*k*.97),(.25,b*k),(1,b*k*rng.uniform(.93,1.06))],d,fm=.006,rate=24,h2=.04),at,pan,g,far); at+=d+.05
K=[swallow,tit,sparrow,trill,whistle]
near=[(.15,swallow,-.5),(.95,tit,.55),(2.1,trill,-.2),(3.0,swallow,.4),(4.1,sparrow,-.7),(5.0,tit,-.35),(6.0,swallow,.1),(6.9,whistle,.6),(7.9,trill,.35),(8.9,swallow,-.45),(9.9,sparrow,.5)]
for t,k,p in near: k(t,p,rng.uniform(.30,.42),.1)
for _ in range(26): K[rng.integers(5)](rng.uniform(0,11),rng.uniform(-1,1),rng.uniform(.05,.12),rng.uniform(.5,.95))
# отзвук открытого места и тихий ветер; всё по кругу, поэтому стыка нет
F=np.fft.rfft(out,axis=0); n=int(.9*R); ir=np.zeros((N,2)); tt=np.arange(n)/R; ir[:n]=rng.normal(size=(n,2))*np.exp(-tt/.16)[:,None]*np.clip(tt/.02,0,1)[:,None]; ir/=np.sqrt((ir**2).sum(0)); wet=np.fft.irfft(F*np.fft.rfft(ir,axis=0),N,axis=0)
w=np.fft.rfft(rng.normal(size=(N,2)),axis=0); fr=np.fft.rfftfreq(N,1/R); w*=(np.clip(fr/120,0,1)/(1+(fr/420)**2))[:,None]; wind=np.fft.irfft(w,N,axis=0); wind/=np.abs(wind).max(); wind*=(.7+.3*np.sin(2*np.pi*2*np.arange(N)/N))[:,None]
mix=out+.20*wet+.035*wind; mix*=.60/np.abs(mix).max()
sf.write('/tmp/birds.wav',mix,R); subprocess.run(['ffmpeg','-y','-loglevel','error','-i','/tmp/birds.wav','-c:a','libvorbis','-q:a','4',sys.argv[1]],check=True)
