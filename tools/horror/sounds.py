"""Звуки хоррор-аддона: всё синтезировано здесь, ни одного чужого файла. Запуск: python3 sounds.py [папка для wav]"""
import numpy as np,subprocess,os,sys,json,math
from scipy.signal import butter,sosfilt,sosfiltfilt,fftconvolve,resample
SR=44100;HERE=os.path.dirname(os.path.abspath(__file__));OUT=os.path.join(HERE,'../../src/horror/resources/assets/retrotech_horror/');R=np.random.default_rng(13)
T=lambda s:np.arange(int(s*SR))/SR
nz=lambda s:R.normal(0,1,int(s*SR))
def bp(x,a,b,o=2):return sosfilt(butter(o,[a/(SR/2),min(.99,b/(SR/2))],'band',output='sos'),x)
def lp(x,a,o=2):return sosfilt(butter(o,a/(SR/2),output='sos'),x)
def hp(x,a,o=2):return sosfilt(butter(o,a/(SR/2),'high',output='sos'),x)
def dec(t,k):return np.exp(-t*k)
def at(L,*p):
    o=np.zeros(int(L*SR))
    for s,x in p:i=int(s*SR);n=min(len(x),len(o)-i);o[i:i+n]+=x[:n]
    return o
def rev(x,s=1.6,mix=.35,cut=3000,seed=1):
    r=np.random.default_rng(seed).normal(0,1,int(s*SR))*np.exp(-np.arange(int(s*SR))/SR*5/s);r=lp(r,cut);r/=np.sqrt((r**2).sum());y=fftconvolve(x,r);z=np.zeros(len(y));z[:len(x)]=x;return z*(1-mix)+y*mix
def loop(x,f=1.5):n=int(f*SR);a=np.linspace(0,1,n);y=x[:-n].copy();y[:n]=x[:n]*np.sqrt(a)+x[-n:]*np.sqrt(1-a);return y
def ph(f):return 2*np.pi*np.cumsum(f)/SR
def slow(s,rate,seed):n=int(s*rate)+4;r=np.random.default_rng(seed).normal(0,1,n);return np.interp(np.arange(int(s*SR))/SR*rate,np.arange(n),r)
S={}
def put(n,x,peak=.8,fade=.004):
    x=np.asarray(x,float);x=x-x.mean() if len(x)>SR else x;k=int(fade*SR)
    if fade:x[:k]*=np.linspace(0,1,k);x[-k:]*=np.linspace(1,0,k)
    S[n]=x/np.abs(x).max()*peak
# ---------------- фон
t=T(25.5);put('hum',loop(.5*np.sin(2*np.pi*50*t)+.25*np.sin(2*np.pi*100*t+.4)+.08*np.sin(2*np.pi*150*t)+1.1*lp(nz(25.5),180)*(1+.4*slow(25.5,.4,3))+.10*bp(nz(25.5),400,1400)*(1+.5*slow(25.5,.3,4))),.30,0)
d=sum(a*np.sin(ph(np.full(len(t),f)*(1+.004*slow(25.5,.25,i)))+i)*(1+.5*slow(25.5,.2,i+20)) for i,(f,a) in enumerate(((36.7,1.),(38.9,.8),(55,.5),(73.6,.35),(77.8,.3),(110.6,.12))))
m=sum(np.sin(ph(np.full(len(t),f)+2*slow(25.5,.5,i+40)))*np.clip(slow(25.5,.22,i+50)-.5,0,2)*.10 for i,f in enumerate((233,247,311,466,494)));put('dark',loop(d+3*rev(m,3,.7)[:len(t)]+.5*lp(nz(25.5),120)+.05*bp(nz(25.5),900,2500)*np.clip(slow(25.5,.3,70),0,2)),.55,0)
t=T(21.5);w=nz(21.5);g=1+.6*slow(21.5,.5,5);put('wind',loop(bp(w,180,520)*g+.6*bp(w,520,900)*np.clip(slow(21.5,.6,6),0,3)+.7*lp(w,140)*(1+.4*slow(21.5,.3,7))),.42,0)
def crack(s,n,seed):
    r=np.random.default_rng(seed);x=np.zeros(int(s*SR))
    for i in r.integers(0,len(x)-400,n):k=r.integers(20,300);x[i:i+k]+=r.normal(0,1,k)*np.exp(-np.arange(k)/k*5)*r.random()**2*4
    return x
put('static',loop(hp(nz(5.5),700)*.5*(1+.25*slow(5.5,9,8))+crack(5.5,260,9)+.25*np.sign(np.sin(2*np.pi*60*T(5.5)))*.4),.5,0)
put('crt',loop(sum(np.sin(2*np.pi*60*k*T(5.5))/k for k in(1,2,3,5,7))*.25+.12*hp(nz(5.5),3000)+.10*np.sin(2*np.pi*3130*T(5.5))*(1+.3*slow(5.5,4,2))),.30,0)
put('fridge',loop(np.sin(2*np.pi*50*T(5.5))+.5*np.sin(2*np.pi*100*T(5.5)+1)+.25*np.sin(2*np.pi*200*T(5.5))+.5*lp(nz(5.5),300)),.32,0)
# радио: свой медленный вальс через старый динамик
def tone(f,s,k=2.2):t=T(s);w=1+.0025*np.sin(2*np.pi*5*t);return (np.sin(ph(f*w))+.45*np.sin(ph(2*f*w))+.2*np.sin(ph(3*f*w)))*dec(t,k)*np.minimum(1,t*60)
N=lambda n:440*2**((n-69)/12);B=.52;mel=[(0,76,2),(2,74,1),(3,72,2),(5,69,1),(6,71,2),(8,72,1),(9,69,3),(12,72,2),(14,71,1),(15,69,2),(17,65,1),(18,64,2),(20,68,1),(21,69,3),(24,76,2),(26,77,1),(27,76,2),(29,72,1),(30,74,2),(32,72,1),(33,69,3),(36,68,2),(38,69,1),(39,71,2),(41,68,1),(42,69,3),(45,64,3)]
ch=[(45,57,60,64),(45,57,60,64),(41,57,60,65),(41,57,60,65),(38,57,62,65),(38,57,62,65),(40,56,59,64),(45,57,60,64),(45,57,60,64),(41,57,60,65),(38,57,62,65),(41,57,60,65),(40,56,59,64),(40,56,59,64),(45,57,60,64),(45,57,60,64)]
L=48*B;x=np.zeros(int((L+2)*SR))
for b,n,l in mel:i=int(b*B*SR);q=tone(N(n),l*B+.9,1.5);x[i:i+len(q)]+=q[:len(x)-i]
for i,c in enumerate(ch):
    for j,ns in enumerate(((c[0],),c[1:],c[1:])):
        for n in ns:k=int((i*3+j)*B*SR);q=tone(N(n),.8,4)*(.55 if j==0 else .22);x[k:k+len(q)]+=q[:len(x)-k]
n_=int(L*SR);x[:len(x)-n_]+=x[n_:];x=x[:n_];wow=np.arange(n_)+90*np.sin(2*np.pi*np.arange(n_)/SR*round(L*.7)/L);x=np.interp(wow%n_,np.arange(n_),x);x=np.tanh(bp(np.tile(x,2),420,2600)[n_:]*1.6);put('radio',x+.03*bp(nz(L),500,4000)[:n_]+.10*bp(crack(L,150,4),600,5000)[:n_],.42,0)
# ---------------- голос: свой, без слов, только интонация
V=dict(a=(760,1250,2600),o=(480,860,2500),e=(520,1850,2550),i=(300,2250,3000),u=(320,680,2400),l=(380,1300,2700),n=(280,1400,2500),m=(250,1100,2300),h=(600,1500,2600),s=(3500,5200,7000),t=(2500,4000,5500),k=(900,1700,2600),_=(400,1200,2400))
def say(seq,f0=118,seed=1,breath=.10,trem=.02):
    s=sum(d for _,d,_,_ in seq);n=int(s*SR);r=np.random.default_rng(seed);F=np.zeros((3,n));A=np.zeros(n);P=np.zeros(n);Nn=np.zeros(n);i=0
    for c,d,p,a in seq:
        k=min(int(d*SR),n-i);un=c in'hstk';F[:,i:i+k]=np.array(V[c])[:,None];A[i:i+k]=0 if un else a;P[i:i+k]=p;Nn[i:i+k]=a*(.8 if un else breath) if c!='_' else 0;i+=k
    sm=lambda x,ms:np.convolve(np.pad(x,(int(ms*SR/1000),)*2,'edge'),np.ones(int(ms*SR/1000)*2+1)/(int(ms*SR/1000)*2+1),'valid')
    F=np.array([sm(f,28) for f in F]);A=sm(A,18);P=sm(P,40);Nn=sm(Nn,14);f=f0*P*(1+trem*np.interp(np.arange(n)/SR*7,np.arange(int(s*7)+4),r.normal(0,1,int(s*7)+4)));q=(ph(f)/(2*np.pi))%1;src=(np.where(q<.6,3*(q/.6)**2-2*(q/.6)**3,0)-.3)*A;src=np.diff(src,prepend=0)*22+r.normal(0,1,n)*Nn;o=np.zeros(n);B_=128
    st=np.zeros((3,2))
    for a in range(0,n,B_):
        e=min(n,a+B_)
        y=np.zeros(e-a)
        for j,(bw,gn) in enumerate(((90,1.),(120,.6),(180,.3))):
            fr=F[j,a];rr=math.exp(-math.pi*bw/SR);c1=2*rr*math.cos(2*math.pi*fr/SR);c2=-rr*rr;g0=(1-rr)*math.sqrt(1-2*rr*math.cos(4*math.pi*fr/SR)+rr*rr);y1,y2=st[j];z=src[a:e]*g0*gn;out=np.empty(e-a)
            for m_ in range(e-a):y0=z[m_]+c1*y1+c2*y2;out[m_]=y0;y2=y1;y1=y0
            st[j]=(y1,y2);y+=out
        o[a:e]=y
    return o
line=lambda x:np.tanh(bp(x,330,3100,3)/np.abs(bp(x,330,3100,3)).max()*2.4)
allo=[('a',.16,1.1,1),('l',.09,1.15,.7),('o',.34,1.35,1),('_',.12,1,0)];who=[('k',.05,1,.6),('t',.05,1,.7),('o',.18,1.2,1),('_',.05,1,0),('e',.14,1.05,.9),('t',.05,1,.6),('o',.36,.86,.9),('_',.1,1,0)]
no=[('n',.10,1,.7),('e',.16,1.,1),('_',.03,1,0),('n',.08,.95,.7),('a',.15,1.05,1),('t',.05,1,.6),('o',.40,.75,.9),('_',.1,1,0)];end=[('m',.12,.9,.6),('i',.20,.95,.9),('n',.10,.9,.6),('e',.16,.9,.9),('_',.08,1,0),('u',.20,.85,.9),('_',.05,1,0),('h',.10,1,.3),('o',.18,.8,.9),('i',.5,.6,.7),('_',.1,1,0)]
put('voice_allo',line(say(allo,120,1)),.6);put('voice_who',line(say(who,118,2)),.6);put('voice_you',line(rev(say(allo+[('_',.2,1,0)]+who,64,3,.35,.06),.8,.3)),.6);put('voice_no',line(rev(say(no,62,4,.4,.05),.8,.3)),.6);put('voice_long',line(rev(say(end,58,5,.5,.07),1.2,.35)),.6)
back=say(who+allo,70,6,.4,.05)[::-1];put('voice_back',rev(back,1.5,.45),.55)
def whisper(seed,s=4.):
    r=np.random.default_rng(seed);q=[];l=0
    while l<s:c='aoeiuhsmnlt'[r.integers(11)];d=.05+.12*r.random();q.append((c,d,1,.0));l+=d
    n=int(l*SR)+10;x=np.zeros(n);i=0
    for c,d,_,_ in q:
        k=int(d*SR);z=r.normal(0,1,k);y=sum(bp(z,f*.9,f*1.12,1)*g for f,g in zip(V[c],(1,.8,.5)));x[i:i+k]+=y*np.hanning(k)*(.4+r.random());i+=k
    return x[:int(s*SR)]
put('whisper',loop(sum(np.roll(rev(whisper(20+i,9.5),1.2,.4)[:int(9.5*SR)],i*9000)*(1-.2*i) for i in range(3)),1.2),.45,0)
def breath(s,f=1.):t=T(s);e=np.sin(np.pi*np.minimum(1,t/(s*.42)))**2*(t<s*.42)+.8*np.sin(np.pi*np.clip((t-s*.5)/(s*.46),0,1))**2;x=nz(s);return e*(bp(x,500*f,1500*f)+.6*bp(x,1900*f,3400*f)*(t<s*.42)+.3*lp(x,300))
put('breath',breath(3.0),.5);q=line(np.concatenate([breath(2.7,.8),breath(3.1,.75),breath(2.9,.8)]));put('line_breath',q+.05*R.normal(0,1,len(q)),.5)
# ---------------- шаги и дом
def step(seed,hard=1.):r=np.random.default_rng(seed);t=T(.26);h=np.sin(ph(95*np.exp(-t*9)+48))*dec(t,28);c=bp(r.normal(0,1,len(t)),700,2600)*dec(t,75)*.7*hard;s=bp(r.normal(0,1,len(t)),1500,5000)*np.exp(-((t-.07)/.03)**2)*.16*hard;return h*.9+c+s
for i in range(4):put(f'step{i+1}',rev(step(30+i),.5,.22,4000),.55)
for i in range(3):put(f'rug{i+1}',lp(step(40+i,.3),900),.45)
put('line_steps',line(at(6.4,*[(.3+i*.72,rev(step(50+i),.9,.45)) for i in range(7)]))*np.linspace(.35,1,len(T(6.4)))+.02*nz(6.4),.55)
def creak(s,a,b,seed,rough=.5):
    r=np.random.default_rng(seed);n=int(s*SR);t=np.arange(n)/SR;f=np.interp(t/s,np.linspace(0,1,9),np.linspace(a,b,9)*(1+rough*r.normal(0,.35,9)));p=ph(f)/(2*np.pi);im=np.diff(np.floor(p),prepend=0)*(.5+r.random(n));x=sum(g*bp(im,q*.96,q*1.05,1) for q,g in((420,1),(910,.9),(1480,.7),(2350,.45),(3300,.25)));x=x/np.abs(x).max()*1.1;return x*np.minimum(1,t*14)*np.minimum(1,(s-t)*9)*(1+.4*np.interp(t,np.linspace(0,s,14),r.normal(0,1,14)))
thud=lambda f=70,k=14,s=.5,c=.5:(lambda t:np.sin(ph(f*(1+.8*np.exp(-t*40))))*dec(t,k)+c*bp(nz(s),200,1600)*dec(t,45))(T(s))
click=lambda f=2200,s=.05:(lambda t:(np.sin(2*np.pi*f*t)+.6*np.sin(2*np.pi*f*1.53*t)+bp(nz(s),1200,6000)*.8)*dec(t,130))(T(s))
put('door_open',rev(at(1.5,(0,click(1500)),(.05,thud(110,40,.2,.8)*.6),(.12,creak(1.2,46,120,3)*1.2)),.8,.25),.6);put('door_close',rev(at(1.0,(0,creak(.42,110,60,4)*.7),(.42,thud(74,16,.5)*1.3),(.46,click(1300)*.9)),.8,.28),.7);put('slam',rev(at(1.1,(0,thud(55,8,.9,1.)*1.5),(.005,click(900,.08)),(.03,bp(nz(.4),100,900)*dec(T(.4),14))),1.6,.4),.9)
put('locked',rev(at(.7,(0,thud(140,50,.15,1)*.6),(.03,click(1100)),(.16,thud(130,50,.15,1)*.7),(.19,click(1000)),(.27,click(1350)*.5)),.6,.2),.55);put('switch',at(.14,(0,click(2600)),(.022,click(1700)*.7)),.4)
for i,(a,b,s) in enumerate(((30,55,1.4),(70,34,1.1),(22,30,2.0))):put(f'creak{i+1}',rev(creak(s,a,b,60+i,.8),2.,.5,1800),.42)
put('bed',rev(at(1.4,(0,lp(nz(.7),700)*np.hanning(int(.7*SR))),(.25,creak(.5,70,45,8)*.8),(.7,creak(.4,40,60,9)*.5)),.4,.2),.45)
put('knock',rev(at(2.2,*[(a,thud(62,13,.5,.9)*g) for a,g in((0,.8),(.28,.9),(.55,1),(1.05,1.1),(1.28,1.2))]),1.4,.4),.85);put('tap',rev(at(1.6,*[(a,(np.sin(2*np.pi*2900*T(.12))+.6*np.sin(2*np.pi*4300*T(.12)))*dec(T(.12),70)*g+click(3300,.12)*.3*g) for a,g in((0,.7),(.33,.8),(.66,1))]),.8,.3),.4)
put('key',rev(at(.6,*[(a,sum(np.sin(2*np.pi*f*T(.25)+f)*dec(T(.25),24) for f in(3100+d,4700+d,6900))) for a,d in((0,0),(.07,240),(.17,-160))]),.4,.2),.35);put('fridge_open',at(.6,(0,thud(130,40,.2,.5)*.6),(.02,bp(nz(.35),700,3000)*dec(T(.35),16)*.4),(.18,at(.3,(0,click(3600)*.25),(.09,click(3900)*.2)))),.5);put('fridge_close',rev(at(.5,(0,thud(85,18,.4,.8)),(.03,click(3300)*.2)),.4,.2),.6)
# телефон: звонок с двумя чашками
t=T(2.0);ham=(np.sin(2*np.pi*22*t)>0);bell=np.zeros(len(t));last=0
for i in np.flatnonzero(np.diff(ham.astype(int))!=0):
    if i>1.35*SR:break
    q=T(.6);f=(1080,1290)[last%2];last+=1;y=sum(g*np.sin(2*np.pi*f*r_*q+r_)*dec(q,k) for r_,g,k in((1,1,7),(2.76,.5,12),(5.4,.22,22)));n=min(len(y),len(bell)-i);bell[i:i+n]+=y[:n]
put('ring',rev(bell,.9,.25),.6);put('ring_low',rev(resample(bell,int(len(bell)*1.5)),1.6,.4),.6);put('pickup',at(.35,(0,click(900,.08)),(.10,click(1500)*.7),(.12,line(nz(.2))*.12)),.5);put('hangup',at(.3,(0,thud(180,45,.15,1)),(.05,click(1200))),.5);put('beep',np.concatenate([np.sin(2*np.pi*425*T(.35)),np.zeros(int(.35*SR))]),.25)
put('dial',at(4.4,*[(i*.60+j*.055,click(700+30*j,.03)*(.7 if j else 1)) for i,n in enumerate((1,3,1,3,1,3,7)) for j in range(n)]),.4)
# ---------------- испуг и настроение
t=T(2.6);clus=sum(np.sign(np.sin(ph(np.full(len(t),f)*(1+.012*np.sin(2*np.pi*(6+i)*t)))))*.2 for i,f in enumerate((311,330,466,494,659,698,932,988)));put('sting',rev(np.tanh((bp(clus,250,6500)*2+bp(nz(2.6),900,7000)*1.1*dec(t,5)+1.6*np.sin(ph(46*np.ones(len(t))))*dec(t,2.5))*dec(t,1.9)*np.minimum(1,t*220)*1.6),1.8,.3),.95)
t=T(3.);put('boom',rev(np.sin(ph(34+40*np.exp(-t*7)))*dec(t,1.7)+.35*lp(nz(3.),160)*dec(t,2.5),2.4,.45,900),.85);x=rev(at(2.4,(0,sum(np.sin(2*np.pi*f*T(1.2))*dec(T(1.2),4) for f in(196,207.6,293.7,311)))),2.6,.7);put('swell',(x[::-1])[int(.4*SR):],.6)
put('burst',at(.7,(0,(hp(nz(.55),500)+crack(.55,60,3))*np.minimum(1,T(.55)*300)*(1-T(.55)/.56)),(0,np.sign(np.sin(2*np.pi*55*T(.5)))*.5*dec(T(.5),6))),.6);put('flick',at(.5,*[(a,bp(crack(.09,18,int(a*100)+1),900,7000)) for a in(0,.07,.21,.30)]),.4)
b=lambda f,k,s:np.sin(ph(f*(1+.6*np.exp(-T(s)*30))))*dec(T(s),k);put('heart',at(.62,(0,b(52,17,.3)),(.24,b(44,19,.3)*.75)),.8);put('text',click(1500,.02),.12);put('close',rev(at(1.6,(0,lp(crack(.3,40,5),1200)),(0,b(40,4,1.4))),1.5,.4),.7)
# ---------------- телефон и компьютер вне игры
bx=lambda n,s=1.6,k=3.2:(lambda t:(np.sin(ph(N(n)*np.ones(len(t))))+.35*np.sin(ph(N(n)*3.01*np.ones(len(t))))*dec(t,6)+.15*np.sin(ph(N(n)*5.4*np.ones(len(t))))*dec(t,14))*dec(t,k))(T(s))
tune=[(0,81),(.42,79),(.86,75.6),(1.36,76),(1.9,72.5),(2.5,69)];r_=at(4.6,*[(a,bx(n)) for a,n in tune]);r_=np.interp(np.arange(len(r_))*(1-.03*np.arange(len(r_))/len(r_)),np.arange(len(r_)),r_);put('ring_you',np.tanh(rev(r_,1.2,.3)*1.4),.6)
put('mail',(rev(at(1.2,(0,bx(76,1.2,4)),(.12,bx(77,1.,4)),(.3,bx(71,.9,4))),1.4,.5)[::-1])[int(.5*SR):],.45);put('msg',rev(at(.8,(0,bx(63,.7,7)),(.09,bx(64,.7,7)*.9),(0,click(500,.06)*.4)),.9,.35),.5);put('shutter_near',rev(breath(1.6)[:int(.7*SR)],1.,.4),.35)
def main():
    d=OUT+'sounds/';os.makedirs(d,exist_ok=True);j={};tot=0
    for n,x in S.items():
        f=d+n+'.ogg';p=subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','3',f],input=np.clip(x,-1,1).astype('<f4').tobytes());assert p.returncode==0;tot+=os.path.getsize(f);j[n]=dict(sounds=[dict(name='retrotech_horror:'+n,stream=len(x)>6*SR)])
        if not len(x)>6*SR:j[n]['sounds'][0].pop('stream')
    json.dump(j,open(OUT+'sounds.json','w'),indent=1);print(len(S),'звуков',tot>>10,'КБ')
if __name__=='__main__':main()
