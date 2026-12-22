"""Звуки и музыка всех игр: всё синтезируется здесь (никаких чужих записей и мелодий) и пишется в .ogg.
usage: python3 tools/games/gen_sounds.py [куда положить wav для прослушивания]"""
import numpy as np,os,subprocess,json,sys
HERE=os.path.dirname(os.path.abspath(__file__))+'/';OUT=os.path.abspath(HERE+'../../src/games/resources/assets/retrotech_games')+'/'
SR=44100;R=np.random.RandomState(12)
def T(d):return np.arange(int(d*SR))/SR
def env(n,a=.004,r=.05,curve=4.0):
    """быстрый подъём и спад по экспоненте"""
    t=np.arange(n)/SR;e=np.exp(-t*curve/max(1e-4,n/SR));k=min(n,int(a*SR)) or 1;e[:k]*=np.linspace(0,1,k);k=min(n,int(r*SR)) or 1;e[-k:]*=np.linspace(1,0,k);return e
def phase(f,n):f=np.broadcast_to(np.asarray(f,float),(n,));return np.cumsum(f)/SR
def sine(f,n):return np.sin(2*np.pi*phase(f,n))
def tri(f,n):p=phase(f,n)%1;return 4*np.abs(p-.5)-1
def pulse(f,n,d=.25):
    """прямоугольник без резкого звона: сумма первых гармоник"""
    p=2*np.pi*phase(f,n);f0=float(np.max(f));o=np.zeros(n)
    for k in range(1,14):
        if k*f0>SR*.42:break
        o+=2/(k*np.pi)*np.sin(k*np.pi*d)*np.cos(k*(p-np.pi*d))*np.exp(-k*.06)
    return o
def saw(f,n):
    p=2*np.pi*phase(f,n);f0=float(np.max(f));o=np.zeros(n)
    for k in range(1,24):
        if k*f0>SR*.42:break
        o+=np.sin(k*p)/k
    return o*.6
def noise(n):return R.uniform(-1,1,n)
def lp(x,f,q=.7):return biq(x,f,q,'l')
def hp(x,f,q=.7):return biq(x,f,q,'h')
def bp(x,f,q=2):return biq(x,f,q,'b')
def biq(x,f,q,kind):
    """фильтр; частота может меняться во времени (кусочками по 64 отсчёта)"""
    n=len(x);f=np.broadcast_to(np.asarray(f,float),(n,));y=np.zeros(n);x1=x2=y1=y2=0.
    for s in range(0,n,64):
        w=2*np.pi*min(SR*.45,max(20,f[s]))/SR;c=np.cos(w);a=np.sin(w)/(2*q);a0=1+a
        if kind=='l':b0=(1-c)/2;b1=1-c;b2=b0
        elif kind=='h':b0=(1+c)/2;b1=-(1+c);b2=b0
        else:b0=a;b1=0;b2=-a
        b0/=a0;b1/=a0;b2/=a0;A1=-2*c/a0;A2=(1-a)/a0
        for i in range(s,min(n,s+64)):
            v=x[i];o=b0*v+b1*x1+b2*x2-A1*y1-A2*y2;x2=x1;x1=v;y2=y1;y1=o;y[i]=o
    return y
def mix(d,*parts):
    """(начало в секундах, громкость, сигнал)…"""
    o=np.zeros(int(d*SR))
    for t,g,s in parts:
        i=int(t*SR);m=min(len(s),len(o)-i)
        if m>0:o[i:i+m]+=s[:m]*g
    return o
def bell(f,d,parts=((1,1),(2.0,.45),(3.01,.25),(4.2,.12)),c=5):
    n=int(d*SR);return sum(a*sine(f*k,n)*env(n,.002,.02,c*(1+.35*i)) for i,(k,a) in enumerate(parts))
def blip(f0,f1,d,w=sine,c=4):n=int(d*SR);return w(np.linspace(f0,f1,n),n)*env(n,.003,.012,c)
def room(x,d=.25,g=.18):
    """маленькая комната"""
    d=max(d,.12)
    o=np.concatenate([x,np.zeros(int(d*SR))])
    for t,k in((.013,.6),(.023,.5),(.037,.4),(.053,.3),(.079,.2),(.113,.13)):
        i=int(t*SR);m=min(len(x),len(o)-i);o[i:i+m]+=x[:m]*g*k
    return o
S={}
def click():return mix(.06,(0,.8,blip(1500,1100,.03)),(0,.25,lp(noise(300),5000)*env(300)))
def key():return mix(.1,(0,1,blip(250,150,.07,tri)),(0,.5,bp(noise(500),2600,1.2)*env(500,.001,.004,6)),(.045,.22,bp(noise(400),3400,1.4)*env(400,.001,.004,6)))
def nope():n=int(.09*SR);b=lp(pulse(150,n,.5),900)*env(n,.004,.02,1.5);return mix(.26,(0,.9,b),(.12,.9,b*.9))
def press():
    n=int(.26*SR);t=T(.26);th=sine(120*np.exp(-t*9)+44,n)*env(n,.002,.04,5)
    m=sum(a*sine(f,int(.16*SR))*env(int(.16*SR),.001,.02,7) for f,a in((740,.3),(1190,.2),(1730,.12)));return mix(.3,(0,1.1,th),(0,.55,lp(noise(3200),900)*env(3200,.001,.02,5)),(0,.35,m))
def puff():n=int(.32*SR);return bp(noise(n),np.linspace(1500,500,n),.8)*env(n,.02,.1,4)*1.6
def cream():
    n=int(.42*SR);t=T(.42);w=1+.5*np.sin(2*np.pi*23*t)*np.sin(2*np.pi*3.1*t);a=bp(noise(n),(620+520*t/.42)*w,3)*2.2;g=sine(190+60*np.sin(2*np.pi*17*t)+90*t,n)*.35;e=np.minimum(1,t/.04)*np.minimum(1,(.42-t)/.1);return (a+g)*e
def drop():return mix(.26,*[(t,g,blip(f,f*1.5,.06)) for t,g,f in((0,.9,520),(.055,.8,620),(.1,.75,560),(.15,.9,760))])
def ding():return room(mix(.7,(0,.7,bell(1174.7,.65)),(.05,.45,bell(1760,.6))),.2)
def wrong():
    o=[]
    for t,f,d in((0,311,.16),(.18,261.6,.34)):
        n=int(d*SR);q=T(d);v=saw(f*(1-.05*q/d)*(1+.012*np.sin(2*np.pi*7*q)),n);wah=700+900*np.abs(np.sin(np.pi*q/d));o.append((t,.8,lp(v,wah,2.2)*env(n,.02,.06,1.2)))
    return mix(.56,*o)
def yum():
    o=[]
    for i,t in enumerate((0,.12,.24)):n=int(.075*SR);o.append((t,.9,bp(noise(n),900+250*i,1.4)*env(n,.004,.02,4)*(1+.6*np.sign(np.sin(2*np.pi*70*T(.075)))[:n])))
    n=int(.3*SR);q=T(.3);o.append((.36,.6,voice(np.interp(q,[0,.12,.3],[330,400,300]),[(0,300,900),(.3,280,800)],.3)));return mix(.7,*o)
def voice(f0,form,d,breath=.04):
    """голос: гармоники основного тона, громкость каждой — по двум формантам, которые плывут"""
    n=int(d*SR);t=T(d);f0=np.interp(np.arange(n),np.linspace(0,n-1,len(f0)),f0);ph=2*np.pi*np.cumsum(f0)/SR;ts=[k[0] for k in form];F1=np.interp(t,ts,[k[1] for k in form]);F2=np.interp(t,ts,[k[2] for k in form]);o=np.zeros(n)
    for k in range(1,26):
        f=f0*k;a=np.exp(-((f-F1)/(170+.05*F1))**2)+.6*np.exp(-((f-F2)/(260+.05*F2))**2)+.10*np.exp(-f/1500);o+=a*np.sin(k*ph)*(f<SR*.42)
    o+=breath*bp(noise(n),F2,1.5);e=np.minimum(1,t/.03)*np.minimum(1,(d-t)/.09);return o*e*.5
def meow():d=.52;q=np.linspace(0,1,40);return room(voice(np.interp(q,[0,.18,.45,1],[520,760,720,470]),[(0,420,2100),(.14,820,1900),(.3,900,1350),(.52,480,900)],d,.05),.12,.12)
def angry():
    d=.62;q=np.linspace(0,1,80);f=np.interp(q,[0,.2,.6,1],[430,610,560,360])*(1+.035*np.sin(q*70));return room(voice(f,[(0,500,1900),(.2,1000,1800),(.45,1050,1500),(.62,600,1000)],d,.16)*(1+.35*np.sin(2*np.pi*38*T(d))),.12,.12)
def box():n=int(.16*SR);return mix(.42,(0,1,lp(noise(n),700)*env(n,.002,.03,6)*1.6),(0,.6,blip(170,90,.12)),(.1,.22,bp(noise(int(.14*SR)),np.linspace(1800,3800,int(.14*SR)),1.2)*np.linspace(0,1,int(.14*SR))**2),(.24,.35,bell(1568,.16,c=6)))
def whoosh():n=int(.4*SR);t=T(.4);return bp(noise(n),300+1500*np.sin(np.pi*t/.4)**2,1.1)*np.sin(np.pi*t/.4)**1.5*1.7
def coin():
    c=((1,1),(1.34,.7),(1.79,.5),(2.41,.35),(3.02,.2));return room(mix(.5,(0,.5,bell(2217,.3,c,7)),(.07,.6,bell(2489,.4,c,6))),.12,.12)
def belt():n=int(.6*SR);t=T(.6);r=lp(saw(74+22*np.sin(np.pi*t/.6),n),420)*.7;tick=mix(.6,*[(k*.07+.02,.4,blip(900,600,.012)) for k in range(8)]);return (r+tick*.6+lp(noise(n),500)*.25)*np.sin(np.pi*t/.6)**.6
def engine():
    d=1.5;n=int(d*SR);t=T(d);f=np.interp(t,[0,.3,1.1,1.5],[17,27,34,24]);p=np.cumsum(f)/SR;q=p%1;b=np.exp(-q*7);x=lp(noise(n)*b*1.2+np.sign(np.sin(2*np.pi*p*3))*b*.35,np.interp(t,[0,1,1.5],[500,900,500]),1.2);return x*np.minimum(1,t/.15)*np.minimum(1,(d-t)/.35)*1.3
def horn():
    def b(d):n=int(d*SR);return lp(pulse(466,n,.4)+pulse(587,n,.4)*.9,2400)*np.minimum(1,T(d)/.008)*np.minimum(1,(d-T(d))/.03)*.5
    return room(mix(.36,(0,.8,b(.1)),(.15,.8,b(.17))),.1,.12)
def tick():return mix(.07,(0,.9,blip(1300,1000,.04,c=6)),(0,.3,blip(2600,2100,.02)))
def star():return room(mix(.6,*[(i*.055,.6,bell(f,.42,c=6)) for i,f in enumerate((1318.5,1568,2093))]),.2)
def gold():return room(mix(.75,*[(i*.045,.42,bell(f,.36,c=6)) for i,f in enumerate((1046.5,1174.7,1318.5,1568,1760,2093,2349,2637))]),.25)
def paper():return mix(.18,(0,.9,bp(noise(int(.07*SR)),np.linspace(5200,2600,int(.07*SR)),.9)*env(int(.07*SR),.004,.02,3)),(.07,.7,bp(noise(int(.09*SR)),np.linspace(2600,4600,int(.09*SR)),.9)*env(int(.09*SR),.01,.03,3)))
def shuffle():return mix(.5,*[(i*.075,.8,mix(.07,(0,1,blip(300+70*(i*7%5),200,.05,tri)),(0,.6,bp(noise(500),2200+300*(i%3),1.2)*env(500,.001,.004,6)))) for i in range(6)])
# ---------------------------------------------------------------- ноты
N={'C':0,'D':2,'E':4,'F':5,'G':7,'A':9,'B':11}
def hz(s):k=N[s[0]]+('#' in s)-('b' in s)+12*(int(s[-1])+1);return 440*2**((k-69)/12)
def lead(f,d,vib=.006):
    n=int(d*SR);t=T(d);v=1+vib*np.sin(2*np.pi*5.6*t)*np.minimum(1,np.maximum(0,t-.12)/.15);x=pulse(f*v,n,.25)*.62+sine(f*v,n)*.45;return lp(x,3600)*np.minimum(1,t/.006)*np.interp(t,[0,.05,max(.06,d*.8),max(.07,d)],[1,.72,.55,0])
def pluck(f,d):n=int(d*SR);return (tri(f,n)*.7+pulse(f,n,.5)*.16)*env(n,.003,.02,5)
def bass(f,d):n=int(d*SR);return (tri(f,n)*.95+sine(f,n)*.3)*env(n,.004,.03,2.6)
def flute(f,d):n=int(d*SR);t=T(d);v=1+.007*np.sin(2*np.pi*5.1*t)*np.minimum(1,t/.25);return (sine(f*v,n)+.22*sine(2*f*v,n)+.03*bp(noise(n),f*2,2))*np.minimum(1,t/.03)*np.minimum(1,(d-t)/.06)*.7
def fanfare():
    m=[(0,'G4',.12),(.13,'C5',.12),(.26,'E5',.12),(.39,'G5',.22),(.64,'E5',.12),(.77,'G5',.55)];c=[(.77,x,.55) for x in('C4','E4','C5')]
    return room(mix(1.4,*[(t,.55,lead(hz(x),d+.05)) for t,x,d in m],*[(t,.3,pluck(hz(x),d)) for t,x,d in c],(.77,.3,bell(hz('C6'),.6))),.25)
def lose():return room(mix(1.5,*[(t,.6,lead(hz(x),d,.012)) for t,x,d in((0,'E5',.24),(.26,'C5',.24),(.52,'A4',.24),(.80,'F4',.62))],*[(t,.35,bass(hz(x),d)) for t,x,d in((0,'A2',.4),(.52,'F2',.3),(.80,'D2',.6))]),.25)
def song(bpm,beats,tracks,swing=0.0):
    """tracks: [(инструмент, громкость, [(доля, нота, длина)…])]; хвосты нот заворачиваются в начало — петля без щелчка"""
    b=60/bpm;L=int(round(beats*b*SR));o=np.zeros(L)
    def at(q):
        w=int(np.floor(q));f=q-w;return (w+(f if f<.5 else f+swing*(1-f) if swing else f) if not(swing and abs(f-.5)<1e-6) else w+.5+swing*.5)*b
    cache={}
    for ins,g,notes in tracks:
        for q,x,d in notes:
            k=(ins.__name__,x,round(d,3))
            if k not in cache:cache[k]=ins(x if not isinstance(x,str) else hz(x),d*b)
            s=cache[k];i=int(at(q)*SR)%L;m=0
            while m<len(s):
                c=min(len(s)-m,L-i);o[i:i+c]+=s[m:m+c]*g;m+=c;i=0
    return o
def shaker(_,d):n=int(.05*SR);return hp(noise(n),5500)*env(n,.004,.02,5)*.8
def wood(f,d):n=int(.05*SR);return sine(f,n)*env(n,.001,.01,7)
def kick(_,d):n=int(.13*SR);t=T(.13);return sine(95*np.exp(-t*18)+45,n)*env(n,.002,.02,4)
def snare(_,d):n=int(.09*SR);return (bp(noise(n),2100,.8)*1.2+sine(190,n)*.35)*env(n,.001,.02,5)
CH={'C':('C3','G2',('E4','G4','C5')),'F':('F2','C3',('F4','A4','C5')),'G':('G2','D3',('D4','G4','B4')),'Am':('A2','E3',('E4','A4','C5')),'Dm':('D3','A2',('F4','A4','D5')),'Em':('E3','B2',('E4','G4','B4')),'E':('E3','B2',('E4','G#4','B4')),'D':('D3','A2',('D4','F#4','A4')),'Bb':('Bb2','F3',('F4','Bb4','D5')),'A':('A2','E3',('E4','A4','C#5'))}
def play_song(bpm,shift=0):
    """бодрая пекарня: 32 такта 4/4, «ум-па», мелодия с припевом"""
    A=['C','Am','F','G','C','Am','Dm','G'];B=['F','G','Em','Am','F','G','C','C'];C_=['Am','E','F','C','Dm','A','D','G'];prog=A+A[:6]+['G','C']+B+C_
    a1=[(0,'E5',.5),(.5,'G5',.5),(1.5,'E5',.5),(2,'C5',.75),(3,'D5',.5),(3.5,'E5',.5),(4,'C5',1),(5.5,'A4',.5),(6,'C5',.5),(6.5,'D5',.5),(7,'C5',.5),(8,'A4',.5),(8.5,'C5',.5),(9.5,'F5',.5),(10,'E5',.75),(11,'D5',.5),(11.5,'C5',.5),(12,'D5',1.25),(13.5,'B4',.5),(14,'G4',.5),(14.5,'A4',.5),(15,'B4',.5)]
    a2=[(16,'E5',.5),(16.5,'G5',.5),(17.5,'E5',.5),(18,'C5',.75),(19,'D5',.5),(19.5,'E5',.5),(20,'A5',1),(21.5,'G5',.5),(22,'E5',.5),(22.5,'D5',.5),(23,'C5',.5),(24,'F5',.75),(25,'D5',.75),(26,'A4',.5),(26.5,'D5',.5),(27,'F5',.5),(28,'G5',.5),(28.5,'F5',.5),(29,'E5',.5),(29.5,'D5',.5),(30,'B4',1)]
    a3=[(q+32,x,d) for q,x,d in a1]+[(48,'E5',.5),(48.5,'G5',.5),(49.5,'C6',.5),(50,'B5',.5),(50.5,'A5',.5),(51,'G5',.5),(52,'A5',.75),(53,'E5',.75),(54,'C5',1),(56,'D5',.5),(56.5,'E5',.5),(57,'D5',.5),(57.5,'B4',.5),(58,'G4',.5),(58.5,'B4',.5),(59,'D5',.5),(60,'C5',.75),(61,'G4',.5),(61.5,'E5',.5),(62,'C5',1.2)]
    b1=[(64,'A5',1.4),(65.5,'G5',.5),(66,'F5',.5),(66.5,'E5',.5),(67,'F5',.5),(68,'G5',1.4),(69.5,'F5',.5),(70,'E5',.5),(70.5,'D5',.5),(71,'E5',.5),(72,'E5',1),(73.5,'G5',.5),(74,'B5',.75),(75,'G5',.75),(76,'A5',1.4),(77.5,'E5',.5),(78,'C5',1),(80,'F5',.5),(80.5,'F5',.5),(81.5,'A5',.5),(82,'G5',.75),(83,'F5',.75),(84,'G5',.5),(84.5,'G5',.5),(85.5,'B5',.5),(86,'D6',1),(88,'C6',1.4),(89.5,'G5',.5),(90,'E5',.5),(90.5,'G5',.5),(91,'C6',2)]
    c1=[(96,'A4',.5),(96.5,'C5',.5),(97,'E5',.5),(97.5,'A5',1),(99,'E5',.5),(100,'G#4',.5),(100.5,'B4',.5),(101,'E5',.5),(101.5,'G#5',1),(103,'E5',.5),(104,'A4',.5),(104.5,'C5',.5),(105,'F5',.5),(105.5,'A5',1),(107,'F5',.5),(108,'G5',.75),(109,'E5',.75),(110,'C5',1),(112,'D5',.5),(112.5,'F5',.5),(113,'A5',.5),(113.5,'D6',1),(115,'A5',.5),(116,'C#5',.5),(116.5,'E5',.5),(117,'G5',.5),(117.5,'A5',1),(119,'E5',.5),(120,'F#5',.5),(120.5,'A5',.5),(121,'D6',.75),(122,'C6',.5),(122.5,'A5',.5),(123,'F#5',.5),(124,'G5',.5),(124.5,'A5',.5),(125,'B5',.5),(125.5,'D6',.5),(126,'B5',.5),(126.5,'G5',.5)]
    m=2**(shift/12);H=lambda ns:[(q,hz(x)*m,d) for q,x,d in ns];bs,ch,ec=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=CH[c];q=i*4;bs+=[(q,hz(lo)*m,.8),(q+2,hz(fi)*m,.8)]
        if i%8==7:bs+=[(q+3,hz(lo)*m*1.122,.45),(q+3.5,hz(lo)*m*1.26,.45)]
        for k in(1,3):ch+=[(q+k,hz(x)*m,.38) for x in tr]
        if i%2:ch+=[(q+3.5,hz(x)*m,.3) for x in tr[1:]]
    for q,x,d in b1:ec.append((q+.01,hz(x)*m/2,d*.9))
    dr=[(q+k,1,.1) for q in range(0,128) for k in(0,.5)];kk=[(q,1,.2) for q in range(0,128,2)]+[(q+3.5,1,.2) for q in range(4,128,8)];sn=[(q,1,.2) for q in range(1,128,2)];wd=[(q+k,(1250 if k==2.5 else 940)*m,.1) for q in range(0,128,4) for k in(1.5,2.5)]
    return song(bpm,128,[(lead,.30,H(a1+a2+a3+b1+c1)),(flute,.12,ec),(bass,.42,bs),(pluck,.105,ch),(shaker,.05,dr),(kick,.34,kk),(snare,.09,sn),(wood,.07,wd)],swing=.16)
def title_song():
    """уютный вальс для заставки: 32 такта 3/4"""
    prog=['C','Em','F','C','Am','Dm','G','G','C','Em','F','C','Dm','G','C','C','F','G','Em','Am','Dm','G','C','C','F','G','E','Am','Dm','G','C','C']
    m=[(0,'G5',2),(2,'E5',1),(3,'B5',2),(5,'G5',1),(6,'A5',1.5),(7.5,'G5',.5),(8,'F5',1),(9,'E5',2.6),(12,'C5',1),(13,'E5',1),(14,'A5',1),(15,'F5',2),(17,'D5',1),(18,'G5',1.5),(19.5,'F5',.5),(20,'E5',1),(21,'D5',2.6),
       (24,'G5',2),(26,'E5',1),(27,'B5',2),(29,'G5',1),(30,'A5',1),(31,'C6',1),(32,'A5',1),(33,'G5',2.6),(36,'F5',1),(37,'A5',1),(38,'F5',1),(39,'D5',1),(40,'E5',1),(41,'D5',1),(42,'C5',4.5),
       (48,'A5',1),(49,'C6',1),(50,'A5',1),(51,'G5',2),(53,'D5',1),(54,'E5',1),(55,'G5',1),(56,'B5',1),(57,'A5',2.6),(60,'F5',1),(61,'E5',1),(62,'D5',1),(63,'B4',2),(65,'D5',1),(66,'E5',1.5),(67.5,'F5',.5),(68,'E5',1),(69,'C5',2.6),
       (72,'A5',1),(73,'C6',1),(74,'A5',1),(75,'B5',2),(77,'G5',1),(78,'G#5',1),(79,'B5',1),(80,'E6',1),(81,'C6',2.6),(84,'D6',1),(85,'A5',1),(86,'F5',1),(87,'G5',1),(88,'F5',1),(89,'D5',1),(90,'C5',4.5)]
    bs,ch,ar=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=CH[c];q=i*3;bs.append((q,lo,1.6));ch+=[(q+k,x,.7) for k in(1,2) for x in tr]
        if i>=16:ar+=[(q+k*.5,hz(tr[k%3])*2,.45) for k in range(6)]
    return song(104,96,[(flute,.42,m),(bass,.40,bs),(pluck,.10,ch),(pluck,.045,ar),(shaker,.03,[(q+1,1,.1) for q in range(0,96,3)]+[(q+2,1,.1) for q in range(0,96,3)])])
# ---------------------------------------------------------------- «Под крышкой» и «Бабушкин торт»
def lid():return room(mix(.6,(0,.55,bell(1046,.5,((1,1),(1.52,.6),(2.31,.42),(3.14,.22),(4.4,.1)),6)),(0,.5,bp(noise(int(.16*SR)),np.linspace(900,3800,int(.16*SR)),1.1)*np.sin(np.pi*T(.16)/.16)),(0,.25,blip(500,900,.05))),.18,.16)
def shut():return room(mix(.36,(0,.9,blip(240,120,.07,tri)),(0,.5,lp(noise(700),2600)*env(700,.001,.005,6)),(.004,.42,bell(784,.3,((1,1),(1.52,.6),(2.31,.35)),8))),.12,.12)
def giggle():
    o=[]
    for i,f in enumerate((640,760,690,820,720)):o.append((i*.125,.9-.06*i,voice([f*1.12,f,f*.9],[(0,330,2350),(.1,360,2150)],.10,.10)))
    return room(mix(.85,*o),.1,.1)
def yelp():return room(voice(np.interp(np.linspace(0,1,40),[0,.22,.55,1],[600,1180,1050,700]),[(0,420,2200),(.1,900,1900),(.3,700,1500)],.34,.08),.12,.12)
def deskbell():
    b=lambda d:bell(2093,d,((1,1),(2.76,.42),(5.4,.16)),4.5);return room(mix(1.3,(0,.6,b(.5)),(.17,.75,b(1.1)),(0,.25,blip(3200,2600,.01)),(.17,.25,blip(3200,2600,.01))),.25,.16)
def sip():
    n=int(.34*SR);t=T(.34);a=bp(noise(n),900+1700*(t/.34)**2,2.4)*(1+.6*np.sin(2*np.pi*31*t))*np.sin(np.pi*t/.34)**.7*1.4;return mix(.95,(0,.8,a),(.42,.75,voice([330,350,300,260],[(0,760,1250),(.4,650,1100)],.46,.09)))
def switch():
    n=int(.55*SR);t=T(.55);h=(saw(118*np.exp(-t*3.2)+26,n)*.5+sine(236*np.exp(-t*3.2)+40,n)*.4)*np.exp(-t*6);return mix(.65,(0,.9,bp(noise(500),2400,1.2)*env(500,.001,.004,7)),(0,.6,blip(190,90,.06,tri)),(.03,.55,lp(h,900)))
def pop():return mix(.12,(0,1,blip(330,980,.07)),(0,.2,lp(noise(300),4000)*env(300)))
CH.update({'Dm7':('D3','A2',('F4','A4','C5')),'G7':('G2','D3',('F4','A4','B4')),'Cj':('C3','G2',('E4','G4','B4')),'A7':('A2','E3',('G4','C#5','E5')),'Fj':('F2','C3',('E4','A4','C5')),'Fm':('F2','C3',('F4','Ab4','D5')),'Em7':('E3','B2',('G4','B4','D5')),'C6':('C3','G2',('E4','A4','C5'))})
WALK={'Dm7':'D3 F3 A3 G#3','G7':'G2 B2 D3 C#3','Cj':'C3 E3 G3 A3','A7':'A2 C#3 E3 D#3','Fj':'F2 A2 C3 D3','Fm':'F2 Ab2 C3 D3','Em7':'E3 D3 B2 G2','C6':'C3 G2 E3 G2'}
def vibe(f,d):
    d=max(d,.35)*1.5;n=int(d*SR);t=T(d);return (sine(f,n)+.32*sine(3.98*f,n)*np.exp(-t*9)+.16*sine(2*f,n))*(1+.16*np.sin(2*np.pi*5.2*t))*env(n,.003,.06,3.2)*.8
def piano(f,d):n=int(max(d,.2)*SR);return (tri(f,n)*.55+sine(f,n)*.4+sine(2.005*f,n)*.22)*env(n,.003,.03,4.2)
def brush(_,d):n=int(.10*SR);return bp(noise(n),4600,.7)*np.sin(np.pi*T(.10)/.10)**1.4*.9
def ride(_,d):n=int(.16*SR);return hp(noise(n),6800)*env(n,.001,.03,6)*.8+bell(3520,.16,((1,1),(1.47,.7)),9)[:n]*.05
def cafe(bpm,shift=0,calm=False):
    """ночное кафе: свинг, контрабас шагает, вибрафон поёт; 32 такта AABA"""
    A=['Dm7','G7','Cj','A7','Dm7','G7','C6','G7'];A2=A[:6]+['C6','C6'];B=['Fj','Fm','Em7','A7','Dm7','Fm','Cj','G7'];prog=A+A2+B+A2
    a=[(0,'A4',.5),(.5,'C5',.5),(1,'E5',1.2),(2.5,'D5',.5),(3,'C5',.5),(3.5,'A4',.5),(4.5,'B4',.5),(5,'D5',.5),(5.5,'F5',1.2),(7,'E5',.5),(7.5,'D5',.5),(8,'E5',1.4),(9.5,'G5',.5),(10,'B4',1.8),(12,'C#5',.5),(12.5,'E5',.5),(13,'G5',1.2),(14.5,'F5',.5),(15,'E5',.5),(15.5,'C#5',.5),
       (16,'D5',.5),(16.5,'F5',.5),(17,'A5',1.2),(18.5,'G5',.5),(19,'F5',.5),(19.5,'D5',.5),(20.5,'E5',.5),(21,'D5',.5),(21.5,'B4',1.2),(23,'G4',.5),(23.5,'B4',.5)]
    e1=[(24,'C5',1.8),(26.5,'E5',.5),(27,'G4',.5),(27.5,'A4',.5),(28,'G4',2.4)];e2=[(24,'C5',1),(25.5,'G5',.5),(26,'E5',.5),(26.5,'C5',2.4)]
    b=[(0,'A5',1.4),(1.5,'G5',.5),(2,'F5',1),(3,'C5',1),(4,'Ab5',1.4),(5.5,'G5',.5),(6,'F5',1),(7,'D5',1),(8,'G5',1),(9,'E5',.5),(9.5,'B4',1.2),(11,'D5',.5),(11.5,'E5',.5),(12,'C#5',1.4),(13.5,'E5',.5),(14,'A5',1.8),
       (16,'F5',.5),(16.5,'E5',.5),(17,'D5',1.2),(18.5,'A4',.5),(19,'D5',.5),(19.5,'F5',.5),(20,'Ab5',1),(21,'F5',.5),(21.5,'D5',1.2),(23,'C5',.5),(23.5,'B4',.5),(24,'G4',.5),(24.5,'C5',.5),(25,'E5',1.2),(26.5,'G5',1.2),(28,'F5',.5),(28.5,'D5',.5),(29,'B4',.5),(29.5,'G4',1.5)]
    m=2**(shift/12);at=lambda ns,o:[(q+o,hz(x)*m,d) for q,x,d in ns];mel=at(a+e1,0)+at(a+e2,32)+at(b,64)+at(a+e2,96);bs,ch,lo=[],[],[]
    for i,c in enumerate(prog):
        w=WALK[c].split();q=i*4;tr=CH[c][2]
        bs+=[(q,hz(w[0])*m,1.7),(q+2,hz(w[2])*m,1.7)] if calm else [(q+k,hz(w[k])*m,.85) for k in range(4)]
        for t,d in(((0,1.6),(2.5,1.0)) if calm else ((1.5,.4),(3,.3)) if i%2 else ((.5,.35),(2.5,.6))):ch+=[(q+t,hz(x)*m,d) for x in tr]
        if i%4==3:lo+=[(q+2+k*.5,hz(tr[k%3])*2*m,.4) for k in range(4)]
    N_=range(128)
    if calm:return song(bpm,128,[(vibe,.30,mel),(bass,.40,bs),(piano,.10,ch),(brush,.05,[(q,1,.1) for q in N_ if q%2]),(piano,.05,lo)],swing=.3)
    return song(bpm,128,[(vibe,.32,mel),(piano,.05,[(q,f*2,d) for q,f,d in mel if q>=64]),(bass,.42,bs),(piano,.115,ch),(piano,.05,lo),(ride,.10,[(q,1,.1) for q in N_]+[(q+.5,1,.1) for q in N_ if q%2]),(brush,.075,[(q,1,.1) for q in N_ if q%2]),(kick,.16,[(q,1,.2) for q in N_ if q%4==0])],swing=.3)
def bal(f,d):
    """балалайка: звонкий щипок двумя струнами"""
    n=int(max(d,.18)*SR);return (pulse(f*1.002,n,.18)*.42+pulse(f*.998,n,.3)*.34+tri(f,n)*.3)*env(n,.002,.02,5.5)
def harm(f,d):
    """гармошка"""
    n=int(d*SR);t=T(d);x=lp(pulse(f*1.003,n,.36)+pulse(f*.997,n,.42)*.9+saw(f*.5,n)*.25,2300);return x*(1+.10*np.sin(2*np.pi*5.8*t))*np.minimum(1,t/.018)*np.minimum(1,(d-t)/.035)*.42
def mbox(f,d):return bell(f*2,max(.5,d*1.6),((1,1),(3.0,.25),(5.8,.08)),4.6)
def spoons(_,d):n=int(.035*SR);return (sine(2300,n)*.6+bp(noise(n),3100,2)*.9)*env(n,.001,.006,7)
def kitchen(bpm,shift=0,calm=False):
    """бабушкина кухня: своя плясовая в ля миноре, припев светлеет в мажор; 32 такта 4/4"""
    prog=['Am','Am','E','E','Am','F','E','Am','C','G','Am','E','F','C','E','Am']*2
    a=[(0,'A4',.5),(.5,'B4',.5),(1,'C5',.5),(1.5,'A4',.5),(2,'E5',1),(3,'C5',.5),(3.5,'D5',.5),(4,'E5',.5),(4.5,'D5',.5),(5,'C5',.5),(5.5,'B4',.5),(6,'A4',1),(7,'C5',1),(8,'B4',.5),(8.5,'C5',.5),(9,'D5',.5),(9.5,'B4',.5),(10,'E5',1),(11,'B4',1),(12,'G#4',.5),(12.5,'A4',.5),(13,'B4',.5),(13.5,'D5',.5),(14,'C5',.5),(14.5,'B4',.5),(15,'G#4',1),
       (16,'A4',.5),(16.5,'B4',.5),(17,'C5',.5),(17.5,'E5',.5),(18,'A5',1),(19,'G5',.5),(19.5,'E5',.5),(20,'F5',.5),(20.5,'E5',.5),(21,'D5',.5),(21.5,'C5',.5),(22,'A4',1),(23,'D5',1),(24,'C5',.5),(24.5,'B4',.5),(25,'A4',.5),(25.5,'G#4',.5),(26,'B4',1),(27,'E4',1),(28,'A4',1.5),(30,'A4',.5),(30.5,'E5',.5),(31,'A4',1)]
    b=[(32,'G5',1),(33,'E5',.5),(33.5,'G5',.5),(34,'C6',1),(35,'G5',1),(36,'F5',.5),(36.5,'E5',.5),(37,'D5',1),(38,'B4',.5),(38.5,'D5',.5),(39,'G4',1),(40,'A4',.5),(40.5,'C5',.5),(41,'E5',.5),(41.5,'A5',.5),(42,'G5',1),(43,'E5',1),(44,'G#5',1),(45,'E5',.5),(45.5,'D5',.5),(46,'B4',2),
       (48,'A5',1),(49,'F5',.5),(49.5,'A5',.5),(50,'C6',1),(51,'A5',1),(52,'G5',.5),(52.5,'F5',.5),(53,'E5',1),(54,'C5',1),(55,'E5',1),(56,'D5',.5),(56.5,'C5',.5),(57,'B4',.5),(57.5,'A4',.5),(58,'G#4',.5),(58.5,'B4',.5),(59,'E5',1),(60,'A4',1.5),(62,'A4',1)]
    m=2**(shift/12);at=lambda ns,o,k=1:[(q+o,hz(x)*m*k,d) for q,x,d in ns];one=a+b;bs,ch,tr2=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=CH[c];q=i*4
        if calm:bs+=[(q,hz(lo)*m,1.8),(q+2,hz(fi)*m,1.8)];ch+=[(q+k*.5,hz(tr[(0,1,2,1)[k%4]])*m,.6) for k in range(8)]
        else:bs+=[(q+k,hz((lo,fi)[k//2%2])*m,.7) for k in(0,2)];ch+=[(q+k,hz(x)*m,.32) for k in(1,3) for x in tr]
        if i>=16 and not calm:tr2+=[(q+k*.25,hz(tr[2])*m*(1 if k%2 else 1.0),.16) for k in range(16) if i%4==3]
    if calm:return song(bpm,128,[(mbox,.26,at(one,0)+at(one,64)),(flute,.12,at(b,64,.5)),(bass,.34,bs),(bal,.075,ch)])
    N_=range(128);return song(bpm,128,[(bal,.50,at(one,0)+at(one,64)),(harm,.17,at(b,0,.5)+at(one,64,.5)),(harm,.05,[(i*4+k,hz(x)*m,.4) for i,c in enumerate(prog) for k in(1,3) for x in CH[c][2][:2]]),(bass,.33,bs),(bal,.10,ch),(bal,.05,tr2),(spoons,.09,[(q+k,1,.1) for q in N_ for k in((.5,) if q%4 in(0,2) else (0,.25,.5) if q%8==7 else (0,.5))]),(kick,.19,[(q,1,.2) for q in N_ if q%2==0]),(snare,.05,[(q,1,.2) for q in N_ if q%2])])
# ---------------------------------------------------------------- «Котик-курьер»
def hop():return mix(.2,(0,.8,blip(300,760,.13,tri,3)),(0,.35,blip(600,1500,.10)),(0,.2,bp(noise(1500),1800,1.2)*env(1500)))
def land():n=int(.12*SR);return mix(.16,(0,1,lp(noise(n),520)*env(n,.001,.03,7)*1.6),(0,.6,blip(150,70,.09)),(.01,.15,blip(900,700,.02)))
def skid():n=int(.42*SR);t=T(.42);return bp(noise(n),np.linspace(3000,1700,n),2.2)*np.minimum(1,t/.02)*np.exp(-t*5)*(1+.35*np.sin(2*np.pi*55*t))*1.5
def crash():
    n=int(.22*SR);m=sum(a*sine(f,int(.4*SR))*env(int(.4*SR),.001,.05,6) for f,a in((412,.4),(633,.3),(987,.25),(1471,.18)))
    return room(mix(.6,(0,1,lp(noise(n),np.linspace(5200,500,n))*env(n,.001,.05,4)*1.5),(0,.8,blip(180,55,.2)),(.01,.45,m),(.12,.35,blip(300,140,.18,tri)),(.2,.25,bp(noise(1800),2300,1.5)*env(1800))),.14,.14)
def fishy():return mix(.17,(0,.6,bell(1568,.15,((1,1),(2.0,.35)),7)),(.035,.7,bell(2349,.13,((1,1),(2.0,.3)),7)))
def power():return room(mix(.62,*[(i*.055,.5,pluck(hz(x),.2)) for i,x in enumerate(('C5','E5','G5','C6','E6'))],(.27,.45,bell(2093,.32)),(0,.3,blip(300,1400,.3))),.16)
def turbo():
    d=.85;n=int(d*SR);t=T(d);w=lp(saw(80+240*(t/d)**2,n),np.interp(t,[0,.3,d],[500,2600,900]),1.4)*.6;return (w+bp(noise(n),np.interp(t,[0,.25,d],[500,2400,900]),.9)*1.5)*np.minimum(1,t/.03)*np.minimum(1,(d-t)/.35)
def portal():
    d=1.1;n=int(d*SR);t=T(d);x=sum(sine(f*(1+.9*(t/d)**1.5)*(1+.01*np.sin(2*np.pi*(5+i)*t)),n)*.22 for i,f in enumerate((220,331,440,663)));return room(mix(d,(0,1,(x+bp(noise(n),600+3200*t/d,1.6)*.8)*np.sin(np.pi*t/d)**.8),*[(.35+i*.05,.25,bell(f,.4)) for i,f in enumerate((1318,1760,2093,2637,3136))]),.3,.22)
def bubbles():return mix(.32,*[(t,g,blip(f,f*2.1,d)) for t,g,f,d in((0,.8,240,.09),(.06,.6,380,.06),(.11,.5,520,.05),(.17,.4,700,.05))])
def serve():return room(mix(.75,(0,.5,blip(420,1100,.12)),(.12,.6,bell(hz('G5'),.3)),(.20,.6,bell(hz('C6'),.3)),(.28,.7,bell(hz('E6'),.42)),(.12,.3,bp(noise(1200),3000,1)*env(1200))),.18)
def near():n=int(.26*SR);t=T(.26);return mix(.3,(0,1,bp(noise(n),np.interp(t,[0,.1,.26],[900,4200,1500]),1.4)*np.sin(np.pi*t/.26)**1.2*1.5),(.08,.22,bell(2637,.16)))
def count():return room(mix(.22,(0,.8,pulse(523.25,int(.14*SR),.5)*env(int(.14*SR),.003,.03,2)),(0,.4,sine(1046.5,int(.14*SR))*env(int(.14*SR)))),.1,.1)
def go():return room(mix(.55,*[(0,.4,pulse(hz(x),int(.42*SR),.3)*env(int(.42*SR),.003,.1,2.4)) for x in('C5','E5','G5','C6')],(0,.4,blip(500,1600,.2))),.16)
def chord(c):
    """аккорд: бас внизу и трезвучие около первой октавы"""
    k=N[c[0]];i=1
    if c[1:2] in('b','#'):k+=-1 if c[1]=='b' else 1;i=2
    q=c[i:];tr=[k,k+(3 if q.startswith('m') else 4),k+7]+([k+11] if q=='j' else [k+10] if q.endswith('7') else []);n=sorted(60+(x-60)%12+(12 if (x-60)%12<2 else 0) for x in tr);h=lambda m:440*2**((m-69)/12);b=36+k%12
    if b<40:b+=12
    return h(b),h(b+7),[h(m) for m in n]
def tune(bars,q0=0,m=1.,k=1.):
    """мелодия строкой: такты через |, «нота длина», R — пауза"""
    o=[];q=q0
    for i,b in enumerate(bars.split('|')):
        w=b.split();t=0
        for x,d in zip(w[::2],w[1::2]):
            if x!='R':o.append((q+t,hz(x)*m,float(d)*k))
            t+=float(d)
        assert abs(t%4)<1e-6,(i,b,t);q+=t
    return o
def mar(f,d):n=int(max(.3,d)*SR);return (sine(f,n)+.35*sine(3.93*f,n)*np.exp(-T(max(.3,d))*30)+.12*sine(2*f,n))*env(n,.002,.04,6)
def steel(f,d):n=int(max(.45,d*1.3)*SR);t=np.arange(n)/SR;return (sine(f,n)+.55*sine(2.01*f,n)*np.exp(-t*4)+.28*sine(3.02*f,n)*np.exp(-t*7))*(1+.10*np.sin(2*np.pi*6*t))*env(n,.004,.05,4)*.7
def super_(f,d):
    n=int(d*SR);t=T(d);v=1+.005*np.sin(2*np.pi*5.4*t)*np.minimum(1,np.maximum(0,t-.15)/.2);x=saw(f*.994*v,n)+saw(f*1.006*v,n)+pulse(f*v,n,.4)*.6;return lp(x,np.interp(t,[0,.06,max(.07,d)],[1500,4200,2400]))*np.minimum(1,t/.008)*np.minimum(1,(d-t)/.05)*.5
def sbass(f,d):n=int(d*SR);t=T(d);return (lp(saw(f,n)+pulse(f,n,.5)*.5,np.interp(t,[0,.03,max(.04,d)],[500,1500,320]),1.3)+sine(f,n)*.5)*env(n,.003,.02,1.8)*.8
def pad(f,d):n=int(d*SR);t=T(d);return lp(saw(f*.996,n)+saw(f*1.004,n)+sine(f*.5,n)*.4,900+300*np.sin(2*np.pi*.3*t))*np.minimum(1,t/.25)*np.minimum(1,(d-t)/.25)*.5
def clap(_,d):n=int(.22*SR);t=T(.22);return bp(noise(n),1500,.8)*(np.exp(-t*22)+.7*np.exp(-np.abs(t-.012)*300)+.35*(t<.16)*np.exp(-t*5))*1.4
def hat(_,d):n=int(.035*SR);return hp(noise(n),7500)*env(n,.001,.01,6)
def boom(_,d):n=int(.2*SR);t=T(.2);return sine(140*np.exp(-t*26)+48,n)*env(n,.001,.04,3.4)
CITY=("E5 .5 E5 .25 R .25 G5 .5 E5 .5 C5 .5 D5 .5 E5 .5 G5 .5|D5 .5 R .25 D5 .25 B4 .5 D5 .5 G5 1 R .5 F5 .5|E5 .5 R .25 E5 .25 C5 .5 E5 .5 A5 .5 G5 .5 E5 .5 C5 .5|F5 .75 E5 .25 D5 .5 C5 .5 A4 1 C5 .5 D5 .5|"
 "E5 .5 E5 .25 R .25 G5 .5 E5 .5 C5 .5 D5 .5 E5 .5 G5 .5|D5 .5 R .25 D5 .25 G5 .5 F5 .5 D5 .5 B4 .5 G4 .5 B4 .5|A4 .5 C5 .5 F5 .5 A5 .5 G5 .5 F5 .5 E5 .5 D5 .5|G5 .5 F5 .25 E5 .25 D5 .5 B4 .5 C5 1 R 1",
 "A5 1 C6 .5 A5 .5 F5 1 A5 .5 G5 .5|G5 1 B5 .5 G5 .5 D5 1 F5 .5 E5 .5|G5 .5 E5 .5 B4 .5 E5 .5 G5 1 B5 1|A5 1.5 G5 .25 A5 .25 E5 1 R 1|F5 .5 A5 .5 D5 .5 F5 .5 A5 1 C6 .5 B5 .5|B5 .5 G5 .5 D5 .5 G5 .5 B5 1 D6 .5 B5 .5|C6 .5 G5 .5 E5 .5 G5 .5 C6 1 E6 .5 D6 .5|D6 .5 B5 .5 G5 .5 D5 .5 F5 .5 E5 .5 D5 .5 B4 .5",
 'C G Am F C G F C'.split(),'F G Em Am Dm G C G'.split())
def city(bpm,calm=False):
    """улица днём: самокатная песенка, аккорды на слабую долю"""
    A,B,ca,cb=CITY;prog=ca+ca+cb+ca;mel=tune(A)+tune(A,32)+tune(B,64)+tune(A,96);bs,ch,hi=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);q=i*4;bs+=[(q,lo,.45),(q+1.5,lo,.35),(q+2,fi,.45),(q+3,lo*2,.4),(q+3.5,fi,.35)] if not calm else [(q,lo,1.6),(q+2,fi,1.6)]
        ch+=[(q+k+.5,x,.22) for k in range(4) for x in tr] if not calm else [(q+k,x,.6) for k in(1,3) for x in tr]
        if i>=8:hi+=[(q+k*.5,tr[(0,1,2,1)[k%4]]*2,.3) for k in range(8)]
    Q=range(128)
    if calm:return song(bpm,128,[(mar,.42,mel),(flute,.13,tune(B,64)),(bass,.36,bs),(pluck,.09,ch),(mar,.06,hi),(shaker,.04,[(q+.5,1,.1) for q in Q])],swing=.12)
    return song(bpm,128,[(lead,.30,mel),(mar,.16,mel),(flute,.10,tune(B,64,.5)),(bass,.44,bs),(pluck,.10,ch),(mar,.055,hi),(kick,.34,[(q,1,.1) for q in Q if q%2==0]+[(q+2.5,1,.1) for q in Q if q%4==0]),(snare,.12,[(q,1,.1) for q in Q if q%2]),(shaker,.06,[(q+k,1,.1) for q in Q for k in(0,.5)]),(wood,.05,[(q+k,1100,.1) for q in Q if q%4==0 for k in(.75,1.5,3.25)])],swing=.10)
NEON=("A4 1.5 C5 .5 E5 1.5 D5 .5|C5 1 B4 .5 C5 .5 A4 2|C5 1.5 F5 .5 A5 1.5 G5 .5|F5 1 E5 .5 F5 .5 C5 2|E5 1.5 G5 .5 C6 1.5 B5 .5|G5 1 F5 .5 E5 .5 G5 2|D5 1.5 G5 .5 B5 1.5 A5 .5|G5 .5 F5 .5 E5 .5 D5 .5 B4 1 R 1",
 "A5 1 R .5 A5 .5 C6 .5 A5 .5 F5 .5 A5 .5|B5 1 R .5 B5 .5 D6 .5 B5 .5 G5 .5 B5 .5|C6 1.5 B5 .5 A5 1 E5 1|A5 .5 G5 .5 E5 .5 D5 .5 E5 2|A5 1 R .5 A5 .5 C6 .5 A5 .5 F5 .5 C5 .5|D5 .5 G5 .5 B5 .5 D6 .5 B5 1 G5 1|E6 1.5 D6 .5 C6 1 G5 1|G#5 .5 B5 .5 E6 .5 D6 .5 B5 1 G#5 1",
 'Am Am F F C C G G'.split(),'F G Am Am F G C E'.split())
def neon(bpm,shift=0,rush=False):
    """ночной неон: синтезаторный бас восьмыми, гулкий барабан, широкая мелодия"""
    A,B,ca,cb=NEON;m=2**(shift/12);prog=ca+ca+cb+cb;mel=tune(A,32,m)+tune(B,64,m)+tune(B,96,m);intro=tune(A,0,m*(2 if rush else 1));bs,ar,pd=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);q=i*4;bs+=[(q+k*.5,lo*m*(2 if k in(3,6) else 1),.42) for k in range(8)];st=tr+[tr[0]*2];ar+=[(q+k*.25,st[(0,1,2,3,2,1,2,1)[k%8]]*2*m,.2) for k in range(16)];pd+=[(q,x*m,4) for x in tr]
    Q=range(128);return song(bpm,128,[(super_,.24,mel),(super_ if rush else pluck,.20 if rush else .30,intro),(super_,.07,[(q+.75,f,d) for q,f,d in mel]),(sbass,.40,bs),(pluck,.075,ar),(pad,.075,pd),(boom,.52,[(q,1,.1) for q in Q if rush or q%2==0 or q%8==5]),(clap,.17,[(q,1,.1) for q in Q if q%2]),(hat,.06,[(q+k,1,.1) for q in Q for k in((.5,) if not rush else(.25,.5,.75))])])
def cosmos(bpm):
    """невесомость: перезвон, мягкий фон, редкие удары"""
    A="E5 2 B5 2|D5 3 G5 1|F#5 2 A5 1 D6 1|B5 4|G5 2 E5 1 C6 1|B5 2 G5 2|A5 1.5 F#5 .5 D5 2|E5 4";B="C6 1.5 B5 .5 A5 2|G5 1.5 A5 .5 B5 2|E5 1 G5 1 C6 1 B5 1|A5 4|C6 1.5 D6 .5 E6 2|B5 1.5 D6 .5 G5 2|E5 1 G5 1 E6 1 D6 1|A5 2 F#5 2";ca='Cj G D Em Cj G D Em'.split();cb='Am Em Cj D Am Em Cj D'.split();prog=ca+cb+ca+cb;mel=tune(A)+tune(B,32)+tune(A,64)+tune(B,96);bs,ar,pd=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);q=i*4;bs+=[(q,lo,1.4),(q+1.5,lo,.45),(q+2.5,fi,1.2)];st=tr[:3];ar+=[(q+k*.5,st[(0,1,2,1,2,0,1,2)[k]]*2,.45) for k in range(8)]+([(q+k*.5+.25,st[(2,0,1,2,0,1,2,1)[k]]*4,.25) for k in range(8)] if i>=16 else []);pd+=[(q,x,4) for x in tr]
    Q=range(128);return song(bpm,128,[(vibe,.36,mel),(flute,.12,[(q,f/2,d) for q,f,d in mel if q>=32]),(bell_,.05,[(q+.5,f*2,d) for q,f,d in mel if q>=64]),(sbass,.30,bs),(mar,.11,ar),(pad,.12,pd),(boom,.34,[(q,1,.1) for q in Q if q%4==0]+[(q+2.5,1,.1) for q in Q if q%4==0]),(clap,.08,[(q,1,.1) for q in Q if q%4==2]),(hat,.035,[(q+k,1,.1) for q in Q for k in(0,.5)])])
def bell_(f,d):return bell(f,max(.5,d))
def reef(bpm):
    """морское дно: маримба и стальные барабаны"""
    A="C5 .5 F5 .5 A5 .5 F5 .25 A5 .25 C6 .5 A5 .5 F5 .5 A5 .5|Bb5 .75 A5 .25 G5 .5 F5 .5 D5 1 F5 1|E5 .5 G5 .5 C6 .5 G5 .25 C6 .25 Bb5 .5 G5 .5 E5 .5 G5 .5|A5 .75 G5 .25 F5 .5 C5 .5 F5 1 R 1|C5 .5 F5 .5 A5 .5 F5 .25 A5 .25 C6 .5 A5 .5 F5 .5 A5 .5|D6 .75 C6 .25 A5 .5 F5 .5 A5 1 D5 1|Bb5 .5 D6 .5 G5 .5 Bb5 .5 A5 .5 G5 .5 F5 .5 E5 .5|F5 .5 R .25 F5 .25 E5 .5 G5 .5 F5 1 R 1"
    B="D5 .5 F5 .5 Bb5 1 A5 .5 Bb5 .5 D6 1|C6 .75 Bb5 .25 G5 .5 E5 .5 G5 1 C6 1|A5 .5 C6 .5 E6 1 D6 .5 C6 .5 A5 1|F5 .75 A5 .25 D6 .5 A5 .5 F5 2|G5 .5 Bb5 .5 D6 1 C6 .5 Bb5 .5 A5 .5 G5 .5|E5 .5 G5 .5 C6 1 Bb5 .5 A5 .5 G5 .5 E5 .5|F5 .5 A5 .5 C6 .5 F6 .5 E6 .5 C6 .5 A5 .5 G5 .5|F5 1 C5 .5 F5 .5 F5 1 R 1"
    ca='F Bb C F F Dm Gm C'.split();cb='Bb C Am Dm Gm C F F'.split();prog=ca+ca+cb+ca;mel=tune(A)+tune(A,32)+tune(B,64)+tune(A,96);bs,ch,ar=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);q=i*4;bs+=[(q,lo,.7),(q+1.5,lo,.4),(q+2.5,fi,.45),(q+3,lo,.6)];ch+=[(q+k,x,.25) for k in(.5,1.5,2,3,3.5) for x in tr]
        if i>=8:ar+=[(q+k*.5,tr[(0,2,1,2)[k%4]]*2,.25) for k in range(8)]
    Q=range(128);return song(bpm,128,[(steel,.32,mel),(mar,.16,mel),(bass,.42,bs),(mar,.10,ch),(mar,.055,ar),(kick,.30,[(q,1,.1) for q in Q if q%4==0]+[(q+2.5,1,.1) for q in Q if q%4==0]),(wood,.07,[(q+k,900 if k<2 else 1200,.1) for q in Q if q%4==0 for k in(0,.75,1.5,2.5,3)]),(shaker,.07,[(q+k,1,.1) for q in Q for k in(0,.25,.5,.75)]),(brush,.05,[(q,1,.1) for q in Q if q%4==2])],swing=.06)
# ---------------------------------------------------------------- «Бомберы»
def fuse():
    n=int(.55*SR);t=T(.55);cr=np.repeat(R.uniform(.15,1,int(n/260)+1),260)[:n];return mix(.6,(0,.55,blip(330,190,.07,tri)),(.03,.8,hp(bp(noise(n),6200,1.1),3000)*cr*np.minimum(1,t/.03)*np.exp(-t*3.2)*2.2),(.03,.10,sine(2100+500*np.sin(2*np.pi*31*t),n)*np.exp(-t*5)))
def explosion():
    n=int(.8*SR);t=T(.8);e=np.minimum(1,(.8-t)/.12)*np.minimum(1,t/.0025);lo=sine(290*np.exp(-t*13)+58,n)*np.exp(-t*6.5)*.95;body=lp(noise(n),np.interp(t,[0,.04,.3,.8],[6500,3200,900,300]),.8)*np.exp(-t*5.2)*3.4;crumbs=mix(.8,*[(.16+i*.055,.34-.035*i,bp(noise(700),1500+350*(i*5%4),2)*env(700,.001,.006,6)) for i in range(7)])
    return hp(room((np.tanh((lo+body)*1.7)*.8+crumbs*.8)*e,.2,.16),70)
def kickball():n=int(.2*SR);return mix(.3,(0,1,lp(noise(900),900)*env(900,.001,.01,5)*1.4),(0,.8,blip(200,95,.08)),(.03,.45,sine(np.linspace(420,980,n),n)*env(n,.01,.05,3)))
def toss():n=int(.3*SR);t=T(.3);return mix(.32,(0,1,bp(noise(n),np.interp(t,[0,.15,.3],[700,2600,1100]),1.2)*np.sin(np.pi*t/.3)**1.3*1.5),(0,.35,sine(np.interp(t,[0,.3],[320,760]),n)*env(n,.02,.06,2.5)))
def bonk():return room(mix(.26,(0,.9,wood(620,.05)),(0,.7,blip(430,250,.12,tri,5)),(.05,.25,wood(880,.05))),.1,.1)
def thud():n=int(.34*SR);return mix(.4,(0,1.1,sine(95*np.exp(-T(.34)*8)+36,n)*env(n,.001,.05,4)),(0,.9,lp(noise(n),620)*env(n,.001,.05,6)*1.7),(.02,.3,bp(noise(2600),1700,1)*env(2600,.002,.02,6)))
def ovenfire():
    d=1.0;n=int(d*SR);t=T(d);e=np.interp(t,[0,.05,.5,d],[0,1,.75,0]);fl=1+.35*np.sin(2*np.pi*17*t)+.2*np.sin(2*np.pi*29*t);return (lp(noise(n),np.interp(t,[0,.15,d],[500,2600,500]),.9)*2.0+bp(noise(n),900,1.4)*1.2+sine(62,n)*.35)*e*fl*.8
def out():
    n=int(.55*SR);t=T(.55);w=sine(np.interp(t,[0,.12,.55],[900,1250,210])*(1+.02*np.sin(2*np.pi*11*t)),n)*np.minimum(1,t/.02)*np.minimum(1,(.55-t)/.08);return room(mix(.85,(0,.5,w),(0,.5,yelp()[:int(.3*SR)]),(.56,.8,pop()),(.56,.4,puff()[:int(.25*SR)])),.12,.1)
def emote_():return mix(.24,(0,.8,blip(620,900,.07,tri,3)),(.085,.9,blip(820,1250,.09,tri,3)),(.085,.25,blip(1640,2500,.07)))
def sleigh(_,d):n=int(.09*SR);return (hp(noise(n),5200)*.5+sum(sine(f,n) for f in(4310,5170,6230,6980))*.16)*env(n,.002,.02,4)
def sax(f,d):n=int(d*SR);t=T(d);v=1+.006*np.sin(2*np.pi*5.3*t)*np.minimum(1,np.maximum(0,t-.1)/.15);return lp(saw(f*v,n)+pulse(f*v,n,.3)*.6,np.interp(t,[0,.04,max(.05,d)],[900,2800,1700]),1.1)*np.minimum(1,t/.012)*np.minimum(1,(d-t)/.04)*.6
BOMB=("D5 .5 R .25 D5 .25 F5 .5 A5 .5 D5 .5 F5 .5 A5 1|G5 .5 F5 .5 E5 .5 F5 .5 D5 1 A4 1|Bb4 .5 R .25 Bb4 .25 D5 .5 G5 .5 Bb5 .5 A5 .5 G5 .5 F5 .5|A5 .75 G5 .25 F5 .5 E5 .5 D5 1 R 1|F5 .5 R .25 F5 .25 D5 .5 F5 .5 Bb5 .5 A5 .5 F5 .5 D5 .5|E5 .5 G5 .5 C6 .5 Bb5 .5 G5 1 E5 1|C#5 .5 E5 .5 G5 .5 E5 .5 A5 1 G5 .5 E5 .5|A5 .5 G5 .5 F5 .5 E5 .5 C#5 1 A4 1",
 "A5 1.5 C6 .5 A5 1 F5 1|G5 1.5 E5 .5 C5 1 G5 1|F5 .5 A5 .5 D6 1 C6 .5 A5 .5 F5 1|Bb5 1 A5 .5 G5 .5 F5 1 D5 1|A5 1.5 C6 .5 F6 1 C6 1|E6 .5 D6 .5 C6 .5 G5 .5 E5 1 G5 1|D6 1 Bb5 .5 G5 .5 F5 .5 G5 .5 Bb5 1|A5 .5 E5 .5 C#5 .5 E5 .5 A5 1 R 1",
 'Dm Dm Gm Dm Bb C A A'.split(),'F C Dm Bb F C Bb A'.split())
def bombers(bpm,kind,shift=0):
    """своя тема «Бомберов» в ре миноре: крадучись на заставке, маршем на арене, синтезаторами в неоне и в спешке"""
    A,B,ca,cb=BOMB;m=2**(shift/12);prog=ca+ca+cb+ca;mel=tune(A,0,m)+tune(A,32,m)+tune(B,64,m)+tune(A,96,m);hi=tune(B,64,m*.5);bs,ch,ar,pd=[],[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);q=i*4;lo*=m;fi*=m;tr=[x*m for x in tr]
        if kind=='calm':bs+=[(q,lo,.5),(q+1,fi,.5),(q+2,lo*2,.5),(q+3,fi,.5)];ch+=[(q+k,x,.25) for k in(.5,1.5,2.5) for x in tr[1:]]
        elif kind=='play':bs+=[(q,lo,.45),(q+.75,lo,.2),(q+1,fi,.4),(q+2,lo,.45),(q+2.75,lo,.2),(q+3,fi,.4),(q+3.5,lo*2,.3)];ch+=[(q+k,x,.22) for k in(.5,1.5,2.5,3.25,3.5) for x in tr]
        else:bs+=[(q+k*.5,lo*(2 if k in(3,6) else 1),.40) for k in range(8)];st=tr+[tr[0]*2];ar+=[(q+k*.25,st[(0,2,1,3,2,1,3,2)[k%8]]*2,.18) for k in range(16)];pd+=[(q,x,4) for x in tr]
        if i>=8 and kind=='play':ar+=[(q+k*.5,tr[(2,0,1,0)[k%4]]*2,.25) for k in range(8)]
    Q=range(128);roll=[(q+k,1,.1) for q in Q if q%32==31 for k in(0,.25,.5,.75)]
    if kind=='calm':return song(bpm,128,[(pluck,.34,mel),(vibe,.15,[(q,f/2,d) for q,f,d in mel]),(flute,.12,hi),(bass,.40,bs),(pluck,.09,ch),(brush,.07,[(q,1,.1) for q in Q if q%2]),(wood,.06,[(q+k,760,.1) for q in Q if q%4==0 for k in(1.5,3.5)]),(shaker,.04,[(q+.5,1,.1) for q in Q])],swing=.30)
    if kind=='play':return song(bpm,128,[(lead,.28,mel),(sax,.13,[(q,f/2,d) for q,f,d in mel if q>=32]),(flute,.10,hi),(bass,.44,bs),(pluck,.11,ch),(mar,.07,ar),(kick,.36,[(q,1,.1) for q in Q if q%2==0]+[(q+.75,1,.1) for q in Q if q%4==2]),(snare,.13,[(q,1,.1) for q in Q if q%2]+roll),(shaker,.055,[(q+k,1,.1) for q in Q for k in(0,.5)]),(wood,.05,[(q+k,980,.1) for q in Q if q%4==0 for k in(.75,2.25,3.75)])],swing=.10)
    return song(bpm,128,[(super_,.24,mel),(super_,.07,[(q+.5,f,d) for q,f,d in mel]),(lead,.10,[(q,f*2,d) for q,f,d in mel if q>=64]),(sbass,.40,bs),(pluck,.075,ar),(pad,.07,pd),(boom,.50,[(q,1,.1) for q in Q if kind=='rush' or q%2==0 or q%8==5]),(clap,.17,[(q,1,.1) for q in Q if q%2]+roll),(hat,.06,[(q+k,1,.1) for q in Q for k in((.25,.5,.75) if kind=='rush' else(.5,))])])
SNOW=("G5 .5 B5 .5 D6 1 B5 .5 A5 .5 G5 1|E5 .5 G5 .5 B5 1 G5 2|C6 .5 B5 .5 A5 .5 G5 .5 E5 1 C5 1|D5 .5 F#5 .5 A5 .5 C6 .5 B5 1 A5 1|G5 .5 B5 .5 D6 1 E6 .5 D6 .5 B5 1|G5 .5 E5 .5 G5 .5 B5 .5 E6 2|C6 1 A5 .5 C6 .5 E6 .5 D6 .5 C6 .5 A5 .5|D6 .5 C6 .5 A5 .5 F#5 .5 G5 1 R 1",
 "E6 1 D6 .5 C6 .5 G5 1 E5 1|D6 1 B5 .5 G5 .5 D5 1 G5 1|C6 .5 A5 .5 E5 .5 A5 .5 C6 1 B5 .5 A5 .5|G5 1 B5 .5 E6 .5 D6 1 B5 1|E6 .5 C6 .5 G5 .5 C6 .5 E6 1 G6 1|D6 .5 B5 .5 G5 .5 B5 .5 D6 2|A5 .5 D6 .5 F#6 .5 D6 .5 A5 1 F#5 1|A5 .5 B5 .5 C6 .5 A5 .5 D6 1 R 1",'G Em C D G Em Am D'.split(),'C G Am Em C G D D'.split())
def snow(bpm):
    """каток: колокольчики, бубенцы и скрипучий бас; мелодия своя"""
    A,B,ca,cb=SNOW;prog=ca+ca+cb+ca;mel=tune(A)+tune(A,32)+tune(B,64)+tune(A,96);bs,ch,ar=[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);q=i*4;bs+=[(q,lo,.6),(q+1.5,lo,.3),(q+2,fi,.6),(q+3,lo*2,.4)];ch+=[(q+k,x,.25) for k in(1,3) for x in tr]
        if i>=8:ar+=[(q+k*.5,tr[(0,1,2,1)[k%4]]*2,.3) for k in range(8)]
    Q=range(128);return song(bpm,128,[(bell_,.17,mel),(lead,.17,[(q,f/2,d) for q,f,d in mel]),(flute,.11,tune(B,64,.5)),(bass,.42,bs),(pluck,.11,ch),(mbox,.045,ar),(sleigh,.11,[(q+k,1,.1) for q in Q for k in(0,.5)]),(kick,.30,[(q,1,.1) for q in Q if q%2==0]),(snare,.08,[(q,1,.1) for q in Q if q%2]),(wood,.05,[(q+k,1300,.1) for q in Q if q%4==0 for k in(.5,2.5)])],swing=.08)
# ---------------------------------------------------------------- «Кото-ралли»
def sparkle():return mix(.34,*[(i*.035,.55-.05*i,blip(f,f*1.25,.07,pulse,6)) for i,f in enumerate((880,1320,1980,2640))],(0,.35,hp(noise(int(.2*SR)),6000)*env(int(.2*SR),.002,.05,5)))
def slam():n=int(.55*SR);return room(mix(.6,(0,1.2,sine(120*np.exp(-T(.55)*7)+32,n)*env(n,.001,.08,3.6)),(0,1.1,lp(noise(n),np.linspace(1400,260,n))*env(n,.001,.08,5)*1.9),(.05,.25,mix(.3,*[(k*.05,.8,wood(520+90*(k%3),.05)) for k in range(5)]))),.16,.16)
def splash():n=int(.42*SR);t=T(.42);return mix(.5,(0,1,bp(noise(n),np.interp(t,[0,.06,.42],[700,2600,900]),.8)*np.minimum(1,t/.008)*np.exp(-t*8)*2),(.05,.4,blip(520,1100,.07)),(.12,.3,blip(700,1500,.06)),(.19,.25,blip(620,1250,.06)))
def zap():n=int(.4*SR);t=T(.4);return room(mix(.42,(0,.7,pulse(1500*np.exp(-t*5)+260,n,.3)*env(n,.002,.05,2.6)),(0,.4,sine((2400*np.exp(-t*6)+500)*(1+.06*np.sin(2*np.pi*46*t)),n)*env(n,.002,.05,3))),.12,.12)
def vacuum_():
    d=1.3;n=int(d*SR);t=T(d);f=np.interp(t,[0,.45,1.0,d],[70,205,215,120]);return (lp(saw(f,n)+saw(f*2.01,n)*.4,np.interp(t,[0,.45,d],[500,2400,1100]),1.2)*.5+bp(noise(n),np.interp(t,[0,.45,d],[500,1800,900]),.9)*.8)*np.minimum(1,t/.06)*np.minimum(1,(d-t)/.4)
def honk():
    def b(d):n=int(d*SR);t=T(d);return lp(pulse(392*(1+.02*np.exp(-t*30)),n,.35)+pulse(494,n,.35)*.8,2600)*np.minimum(1,t/.006)*np.minimum(1,(d-t)/.02)*.5
    return room(mix(.3,(0,.8,b(.07)),(.11,.9,b(.13))),.1,.1)
def ring_noise(n,f0,f1,seed=5):
    """шум, который повторяется без шва: нужные частоты собраны сразу кольцом"""
    r=np.random.RandomState(seed);k=np.fft.rfftfreq(n,1/SR);a=np.exp(-((np.log2(np.maximum(k,1)/np.sqrt(f0*f1)))/(np.log2(f1/f0)/2))**2);x=np.fft.irfft(a*np.exp(2j*np.pi*r.rand(len(k))),n);return x/np.abs(x).max()
def motor():
    """мотор карта: секунда, которая крутится по кругу"""
    n=SR;t=T(1.);p=(t*46)%1;q=(t*23)%1;x=np.exp(-p*5)*np.sin(2*np.pi*p*2.2)+.5*np.exp(-q*6)*np.sin(2*np.pi*q*4.1)+sum(a*np.sin(2*np.pi*f*t) for f,a in((46,.5),(92,.35),(138,.22),(184,.12),(276,.07)));x=np.fft.irfft(np.fft.rfft(x)*np.exp(-(np.fft.rfftfreq(n,1/SR)/900)**2),n);return x+.22*ring_noise(n,300,1100)*(.6+.4*np.sin(2*np.pi*23*t))
SUN=("D5 .5 G5 .5 B5 .75 A5 .25 G5 .5 D5 .5 E5 .5 G5 .5|F#5 .75 D5 .25 A4 .5 D5 .5 F#5 1 A5 .5 F#5 .5|G5 .5 B5 .5 E6 .75 D6 .25 B5 .5 G5 .5 A5 .5 B5 .5|C6 .75 B5 .25 A5 .5 G5 .5 E5 1 R 1|D5 .5 G5 .5 B5 .75 A5 .25 G5 .5 D5 .5 E5 .5 G5 .5|F#5 .5 A5 .5 D6 1 C6 .5 B5 .5 A5 .5 F#5 .5|E5 .5 G5 .5 C6 .5 E6 .5 D6 .5 C6 .5 B5 .5 A5 .5|A5 .5 B5 .5 A5 .5 F#5 .5 D5 1 R 1",
 "B5 1 G5 .5 E5 .5 B5 .5 A5 .5 G5 1|C6 1 G5 .5 E5 .5 C6 .5 B5 .5 A5 1|D6 .75 B5 .25 G5 .5 D5 .5 G5 .5 B5 .5 D6 1|A5 1 F#5 .5 D5 .5 A5 .5 B5 .5 C6 1|B5 1 G5 .5 E5 .5 E6 .5 D6 .5 B5 1|C6 1 E6 .5 C6 .5 G5 .5 A5 .5 B5 1|A5 .5 C6 .5 E6 .5 C6 .5 A5 .5 B5 .5 C6 .5 D6 .5|D6 1.5 C6 .5 B5 .5 A5 .5 F#5 1",
 'G D Em C G D C D'.split(),'Em C G D Em C Am D'.split())
NIGHT=("A4 .5 C5 .5 E5 .5 A5 .5 G5 .75 E5 .25 D5 1|E5 .5 D5 .5 C5 .5 D5 .5 E5 1 R 1|F5 .5 A5 .5 C6 .75 A5 .25 G5 .5 F5 .5 E5 1|D5 .5 G5 .5 B5 .75 G5 .25 D5 1 R 1|A4 .5 C5 .5 E5 .5 A5 .5 C6 .75 B5 .25 A5 1|G5 .5 E5 .5 C5 .5 E5 .5 G5 1 E5 1|F5 .75 E5 .25 D5 .5 C5 .5 A4 .5 C5 .5 F5 1|E5 1 G#5 1 B5 1 R 1",
 "C6 1 A5 .5 F5 .5 C6 .5 D6 .5 C6 1|B5 1 G5 .5 D5 .5 B5 .5 C6 .5 D6 1|E6 1.5 D6 .5 C6 .5 B5 .5 A5 1|G5 1 E5 .5 G5 .5 C6 1 B5 .5 A5 .5|A5 .5 C6 .5 F6 .75 E6 .25 D6 .5 C6 .5 A5 1|B5 .5 D6 .5 G6 .75 F6 .25 E6 .5 D6 .5 B5 1|G#5 .5 B5 .5 E6 1 D6 .5 B5 .5 G#5 1|E5 .5 F#5 .5 G#5 .5 A5 .5 B5 1 R 1",
 'Am Am F G Am C F E'.split(),'F G Am C F G E E'.split())
ROCK=("E5 .25 R .25 E5 .25 R .25 G5 .5 E5 .5 B5 1 A5 .5 G5 .5|E5 .25 R .25 E5 .25 R .25 D5 .5 E5 .5 B4 1 R 1|G5 .25 R .25 G5 .25 R .25 B5 .5 G5 .5 D6 1 B5 .5 G5 .5|A5 .5 C#6 .5 E6 1 C#6 .5 A5 .5 E5 1|E5 .25 R .25 E5 .25 R .25 G5 .5 E5 .5 B5 1 D6 .5 B5 .5|E6 1 D6 .5 B5 .5 G5 1 E5 1|C6 .5 B5 .5 A5 .5 G5 .5 E5 1 G5 1|F#5 .5 A5 .5 D6 1 A5 .5 F#5 .5 D5 1",
 "E6 1 C6 .5 G5 .5 E5 1 G5 1|F#6 1 D6 .5 A5 .5 F#5 1 A5 1|G6 1.5 F#6 .5 E6 1 B5 1|G5 .5 B5 .5 E6 .5 G6 .5 F#6 1 E6 1|E6 1 C6 .5 G5 .5 C6 1 E6 1|D6 1 A5 .5 F#5 .5 A5 1 D6 1|B5 .5 D6 .5 G6 1 D6 .5 B5 .5 G5 1|F#5 .5 A5 .5 B5 1 D#6 1 R 1",
 'Em Em G A Em Em C D'.split(),'C D Em Em C D G B'.split())
STAR=("G5 1.5 E5 .5 C5 1 E5 1|B5 1.5 G5 .5 E5 1 G5 1|A5 1 C6 1 A5 .5 G5 .5 F5 1|G5 1 D5 1 G5 .5 A5 .5 B5 1|C6 1.5 B5 .5 G5 1 E5 1|B5 1.5 A5 .5 G5 1 B4 1|C5 .5 E5 .5 A5 1 C6 1 B5 .5 A5 .5|G5 2 D5 1 R 1",
 "A5 .5 C6 .5 F6 1 E6 .5 C6 .5 A5 1|B5 .5 D6 .5 G6 1 F6 .5 D6 .5 B5 1|E6 1.5 D6 .5 C6 1 G5 1|C6 1 A5 .5 E5 .5 A5 1 C6 1|D6 1 C6 .5 A5 .5 F5 1 A5 1|B5 1 A5 .5 G5 .5 D5 1 G5 1|E5 .5 G5 .5 C6 .5 E6 .5 G6 1 E6 1|C6 2 R 2",
 'C Em F G C Em Am G'.split(),'F G C Am Dm G C C'.split())
FROST=("A5 .5 C6 .5 F6 1 C6 .5 A5 .5 F5 1|G5 .5 C6 .5 E6 1 C6 .5 G5 .5 E5 1|F5 .5 A5 .5 D6 1 C6 .5 A5 .5 F5 1|D5 .5 F5 .5 Bb5 1 A5 .5 G5 .5 F5 1|A5 .5 C6 .5 F6 .75 E6 .25 D6 .5 C6 .5 A5 1|G5 .5 E5 .5 G5 .5 C6 .5 E6 1 C6 1|D6 .5 C6 .5 Bb5 .5 A5 .5 G5 .5 F5 .5 D5 1|E5 .5 G5 .5 C6 .5 Bb5 .5 G5 1 R 1",
 "D6 1.5 C6 .5 Bb5 1 F5 1|E6 1.5 D6 .5 C6 1 G5 1|F6 1 C6 .5 A5 .5 F5 1 A5 1|D6 1 A5 .5 F5 .5 D5 1 F5 1|G5 .5 Bb5 .5 D6 1 C6 .5 Bb5 .5 G5 1|G5 .5 C6 .5 E6 1 D6 .5 C6 .5 Bb5 1|A5 .5 C6 .5 F6 1 A6 .5 F6 .5 C6 1|G5 .5 A5 .5 Bb5 .5 G5 .5 C6 1 R 1",
 'F C Dm Bb F C Bb C'.split(),'Bb C F Dm Gm C F C'.split())
def crunch(f,d):
    """гитарный аккорд: квинта с хрипотцой"""
    n=int(d*SR);t=T(d);x=saw(f,n)+saw(f*1.5,n)*.8+saw(f*2.003,n)*.5;return lp(np.tanh(x*2.2),2200)*np.minimum(1,t/.004)*np.interp(t,[0,.05,max(.06,d)],[1,.7,.25])*np.minimum(1,(d-t)/.02)*.6
def rally(bpm,theme,kind,shift=0):
    """гоночная: 32 такта A A B A, бас бежит восьмыми"""
    A,B,ca,cb=theme;m=2**(shift/12);prog=ca+ca+cb+ca;mel=tune(A,0,m)+tune(A,32,m)+tune(B,64,m)+tune(A,96,m);bs,ch,off,ar,pw,hold=[],[],[],[],[],[]
    for i,c in enumerate(prog):
        lo,fi,tr=chord(c);lo*=m;fi*=m;tr=[x*m for x in tr];q=i*4
        bs+=[(q+k*.5,(lo,lo*2,lo,lo*2,fi,lo*2,lo,fi)[k],.42) for k in range(8)] if kind!='calm' else [(q,lo,1.4),(q+2,fi,1.4)]
        off+=[(q+k+.5,x,.24) for k in range(4) for x in tr];ch+=[(q+k,x,.6) for k in(0,1.5,3) for x in tr];hold+=[(q,x,3.9) for x in tr];pw+=[(q+k,lo*2,d) for k,d in((0,.9),(1,.4),(1.5,.9),(2.5,.4),(3,.9))]
        if i>=8:ar+=[(q+k*.25,tr[(0,1,2,1)[k%4]]*2,.22) for k in range(16)]
    Q=range(128);four=[(q,1,.1) for q in Q];two=[(q,1,.1) for q in Q if q%2];eight=[(q+k,1,.1) for q in Q for k in(0,.5)];roll=[(q+k*.25,1,.1) for q in(30,62,94,126) for k in range(8)];kk=[(q,1,.1) for q in Q if q%2==0]+[(q+.5,1,.1) for q in Q if q%4==2]
    if kind=='calm':return song(bpm,128,[(mar,.36,mel),(flute,.13,tune(B,64,m)),(bass,.36,bs),(pluck,.09,off),(mbox,.03,ar[::2]),(shaker,.05,eight),(kick,.16,[(q,1,.1) for q in Q if q%4==0])],swing=.06)
    if kind=='sun':return song(bpm,128,[(lead,.31,mel),(mar,.14,mel),(bal,.10,tune(B,64,m*.5)),(bass,.44,bs),(pluck,.115,off),(pluck,.045,ar),(kick,.38,kk),(snare,.15,two+roll),(shaker,.065,eight),(clap,.05,two)])
    if kind=='dash':return song(bpm,128,[(super_,.24,mel),(lead,.14,mel),(sbass,.30,bs),(pluck,.09,off),(pluck,.07,ar),(boom,.44,four),(clap,.10,two+roll),(hat,.10,[(q+.5,1,.1) for q in Q]+eight)])
    if kind=='night':return song(bpm,128,[(super_,.24,mel),(flute,.09,tune(B,64,m)),(sbass,.32,bs),(pad,.055,hold),(pluck,.075,ar),(boom,.42,four),(clap,.11,two),(hat,.11,[(q+.5,1,.1) for q in Q]),(snare,.07,roll)])
    if kind=='rock':return song(bpm,128,[(lead,.29,mel),(super_,.11,mel),(crunch,.15,pw),(sbass,.27,bs),(kick,.42,kk),(snare,.20,two+roll),(ride,.07,four),(wood,.05,[(q+k,900,.1) for q in Q if q%4==0 for k in(.5,1.75,3.5)])])
    if kind=='star':return song(bpm,128,[(steel,.27,mel),(super_,.07,mel),(pad,.075,hold),(bass,.40,bs),(bell_,.035,ar[::2]),(pluck,.055,ar),(boom,.36,four),(hat,.10,[(q+.5,1,.1) for q in Q]),(clap,.08,two)])
    return song(bpm,128,[(bell_,.15,mel),(lead,.23,[(q,f/2,d) for q,f,d in mel]),(bass,.42,bs),(pluck,.11,off),(mbox,.04,ar[::2]),(sleigh,.10,eight),(kick,.36,kk),(snare,.12,two+roll)])
CLIMB=("F5 .5 A5 .5 C6 .75 A5 .25 G5 .5 F5 .5 C5 1|D5 .5 F5 .5 Bb5 .75 A5 .25 G5 1 F5 1|E5 .5 G5 .5 C6 .75 Bb5 .25 A5 .5 G5 .5 E5 1|F5 .5 G5 .5 A5 .5 C6 .5 A5 1 R 1|F5 .5 A5 .5 C6 .75 D6 .25 C6 .5 A5 .5 F5 1|D5 .5 F5 .5 Bb5 .5 D6 .5 C6 .5 Bb5 .5 G5 1|C6 .75 Bb5 .25 A5 .5 G5 .5 E5 .5 F5 .5 G5 1|A5 .5 G5 .5 F5 1.5 R 1.5",
 "D6 1 A5 .5 F5 .5 A5 .5 D6 .5 C6 1|Bb5 1 G5 .5 D5 .5 G5 .5 Bb5 .5 A5 1|G5 1 C6 .5 E6 .5 D6 .5 C6 .5 Bb5 1|A5 .5 C6 .5 F6 1 E6 .5 C6 .5 A5 1|D6 1 A5 .5 F5 .5 D5 .5 F5 .5 A5 1|Bb5 .5 D6 .5 F6 1 D6 .5 Bb5 .5 G5 1|C6 .5 E6 .5 G6 1 E6 .5 C6 .5 Bb5 1|A5 .5 G5 .5 E5 .5 G5 .5 C5 1 R 1",
 'F Bb C F F Bb C F'.split(),'Dm Gm C F Dm Bb C C'.split())
PURR=("C5 .25 R .25 Eb5 .5 G5 .5 C5 .5 Bb5 .75 G5 .25 F5 1|Eb5 .25 R .25 F5 .5 G5 .5 Bb5 .5 C6 1 R 1|Ab5 .5 C6 .5 Eb6 .75 C6 .25 Bb5 .5 Ab5 .5 F5 1|G5 .5 B5 .5 D6 .75 B5 .25 G5 1 R 1|C5 .25 R .25 Eb5 .5 G5 .5 C6 .5 Eb6 .75 D6 .25 C6 1|Bb5 .5 G5 .5 Eb5 .5 G5 .5 Bb5 1 G5 1|Ab5 .5 G5 .5 F5 .5 Eb5 .5 F5 .5 Ab5 .5 C6 1|B5 .5 G5 .5 D5 .5 G5 .5 B5 1 R 1",
 "Eb6 1 C6 .5 Ab5 .5 C6 .5 Eb6 .5 C6 1|D6 1 Bb5 .5 F5 .5 Bb5 .5 D6 .5 Bb5 1|G5 .5 Bb5 .5 Eb6 1 D6 .5 Bb5 .5 G5 1|C6 1.5 G5 .5 Eb5 .5 G5 .5 C6 1|Ab5 .5 C6 .5 F6 .75 Eb6 .25 C6 .5 Ab5 .5 F5 1|Bb5 .5 D6 .5 F6 1 D6 .5 Bb5 .5 F5 1|Eb6 .5 D6 .5 C6 .5 Bb5 .5 Ab5 .5 G5 .5 F5 1|G5 .5 B5 .5 D6 .5 F6 .5 D6 1 R 1",
 'Cm Eb Ab G Cm Eb Fm G'.split(),'Ab Bb Eb Cm Fm Bb Ab G'.split())
# ---------------------------------------------------------------- «Мурбол»
def flip():return mix(.09,(0,.9,blip(210,120,.04,tri)),(0,.5,bp(noise(500),1900,1.2)*env(500,.001,.004,7)),(.03,.25,bp(noise(400),2800,1.4)*env(400,.001,.004,7)))
def bump():return room(mix(.34,(0,.9,blip(520,980,.09,pulse,3)*.5),(0,.7,blip(170,80,.10)),(.02,.4,bell(1318.5,.26,c=7))),.1,.12)
def sling():return mix(.16,(0,.8,blip(760,300,.10,tri)),(0,.5,bp(noise(700),2300,1.1)*env(700,.001,.01,6)),(0,.5,blip(150,80,.07)))
def target():return room(mix(.42,(0,.6,blip(340,160,.05,tri)),(.03,.55,bell(1046.5,.3,c=6)),(.09,.5,bell(1568,.3,c=6))),.12,.12)
def launch():n=int(.5*SR);t=T(.5);return mix(.6,(0,.9,blip(120,60,.10)),(0,.5,bp(noise(n),500+2600*(t/.5)**.6,1.3)*np.sin(np.pi*(t/.5)**.5)**1.2),(.02,.35,sine(180+520*(t/.5)**.7+14*np.sin(2*np.pi*31*t),n)*np.exp(-t*7)))
def drain():return room(mix(1.0,*[(i*.12,.55,blip(f,f*.86,.16,tri,3)) for i,f in enumerate((523,466,415,349,294,233))],(.70,.5,blip(130,60,.2))),.2,.16)
def rampup():return room(mix(.7,*[(i*.045,.42,bell(f,.3,c=7)) for i,f in enumerate((784,880,1046.5,1174.7,1318.5,1568,1760,2093))],(0,.25,bp(noise(int(.4*SR)),np.linspace(700,3600,int(.4*SR)),1.4)*np.sin(np.pi*T(.4)/.4))),.2,.14)
def jackpot():
    o=[(t,.5,lead(hz(x),d)) for t,x,d in((0,'C5',.09),(.10,'E5',.09),(.20,'G5',.09),(.30,'C6',.09),(.40,'G5',.09),(.50,'C6',.09),(.60,'E6',.50))]+[(.60,.28,pluck(hz(x),.5)) for x in('C4','E4','G4','C5')]+[(.60+i*.06,.22,bell(f,.4,c=6)) for i,f in enumerate((2093,2637,3136,2637,3136,4186))];return room(mix(1.4,*o),.25)
SFX=dict(click=click,key=key,nope=nope,press=press,puff=puff,cream=cream,drop=drop,ding=ding,wrong=wrong,yum=yum,box=box,whoosh=whoosh,coin=coin,belt=belt,engine=engine,horn=horn,tick=tick,star=star,fanfare=fanfare,lose=lose,paper=paper,shuffle=shuffle,gold=gold,meow=meow,angry=angry,
 lid=lid,shut=shut,giggle=giggle,yelp=yelp,bell=deskbell,sip=sip,switch=switch,pop=pop,
 jump=hop,land=land,slide=skid,crash=crash,fish=fishy,power=power,turbo=turbo,portal=portal,bubble=bubbles,serve=serve,near=near,count=count,go=go,
 fuse=fuse,boom=explosion,kick=kickball,toss=toss,bonk=bonk,thud=thud,oven=ovenfire,out=out,emote=emote_,
 spark=sparkle,slam=slam,splash=splash,zap=zap,vacuum=vacuum_,honk=honk,
 flip=flip,bump=bump,sling=sling,target=target,launch=launch,drain=drain,ramp=rampup,jackpot=jackpot)
LOUD=dict(click=.35,key=.5,nope=.45,press=.85,puff=.4,cream=.5,drop=.55,ding=.5,wrong=.55,yum=.65,box=.6,whoosh=.4,coin=.45,belt=.35,engine=.55,horn=.4,tick=.4,star=.5,fanfare=.6,lose=.6,paper=.4,shuffle=.55,gold=.45,meow=.6,angry=.65,lid=.45,shut=.5,giggle=.55,yelp=.6,bell=.5,sip=.5,switch=.6,pop=.5,
 jump=.45,land=.45,slide=.35,crash=.7,fish=.4,power=.5,turbo=.55,portal=.6,bubble=.45,serve=.55,near=.35,count=.4,go=.5,
 fuse=.35,boom=.85,kick=.5,toss=.4,bonk=.5,thud=.6,oven=.6,out=.6,emote=.4,
 spark=.4,slam=.8,splash=.5,zap=.4,vacuum=.5,honk=.4,
 flip=.45,bump=.55,sling=.5,target=.5,launch=.6,drain=.55,ramp=.5,jackpot=.6)
DRIVE=dict(title=1.2,play=2.6,rush=2.6,neon=2.4,space=1.8,sea=2.4,snow=2.2,rally=1.4,drive=2.6,dash=2.6,mine=2.6,tower=1.6,pinball=2.4)                                      # мягкое сжатие: барабаны не заглушают мелодию
MUSIC={'cakes':dict(title=lambda:title_song(),play=lambda:play_song(126),rush=lambda:play_song(156,2)),
 'lids':dict(title=lambda:cafe(92,0,True),play=lambda:cafe(122),rush=lambda:cafe(150,2)),
 'granny':dict(title=lambda:kitchen(84,0,True),play=lambda:kitchen(104),rush=lambda:kitchen(132,2)),
 'courier':dict(title=lambda:city(108,True),play=lambda:city(136),rush=lambda:neon(158,2,True),neon=lambda:neon(122),space=lambda:cosmos(112),sea=lambda:reef(118)),
 'bombers':dict(title=lambda:bombers(112,'calm'),play=lambda:bombers(140,'play'),neon=lambda:bombers(132,'neon'),rush=lambda:bombers(164,'rush',2),snow=lambda:snow(136)),
 'race':dict(rally=lambda:rally(118,SUN,'calm'),drive=lambda:rally(152,SUN,'sun'),dash=lambda:rally(172,SUN,'dash',2),neon=lambda:rally(148,NIGHT,'night'),mine=lambda:rally(154,ROCK,'rock'),space=lambda:rally(140,STAR,'star'),snow=lambda:rally(150,FROST,'frost')),
 'tower':dict(tower=lambda:rally(100,CLIMB,'calm'),play=lambda:rally(128,CLIMB,'sun'),rush=lambda:rally(156,CLIMB,'dash',2),space=lambda:rally(116,CLIMB,'star')),
 'pinball':dict(pinball=lambda:rally(126,PURR,'night'),rush=lambda:rally(152,PURR,'dash',2))}
def save(x,path,peak,q,wav=None):
    x=x-x.mean();x=x/(np.abs(x).max()+1e-9)*peak;x=np.tanh(x*1.1)/1.1 if peak>.6 else x;p=(np.clip(x,-1,1)*32767).astype('<i2').tobytes()
    a=['ffmpeg','-y','-v','error','-f','s16le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a',str(q),'-map_metadata','-1','-fflags','+bitexact','-flags:a','+bitexact',path]
    os.makedirs(os.path.dirname(path),exist_ok=True);subprocess.run(a,input=p,check=True)
    if wav:os.makedirs(os.path.dirname(wav),exist_ok=True);subprocess.run(['ffmpeg','-y','-v','error','-f','s16le','-ar',str(SR),'-ac','1','-i','-',wav],input=p,check=True)
def music(a):
    R.seed(12);g,n,w=a;x=MUSIC[g][n]();x=x/np.abs(x).max();x=np.tanh(x*DRIVE[n]);p=f'{OUT}sounds/{g}/music_{n}.ogg';save(x,p,.55,3,w and f'{w}/{g}_{n}.wav');return g,n,round(len(x)/SR,2),os.path.getsize(p)
if __name__=='__main__':
    from multiprocessing import Pool
    w=sys.argv[1] if len(sys.argv)>1 else None;js={};tot=0
    for n,f in SFX.items():
        p=f'{OUT}sounds/sfx/{n}.ogg';save(f(),p,LOUD[n],4,w and f'{w}/{n}.wav');js['sfx.'+n]={'sounds':['retrotech_games:sfx/'+n]};tot+=os.path.getsize(p)
    for g,n,sec,size in Pool().map(music,[(g,n,w) for g in MUSIC for n in MUSIC[g]],1):js[f'{g}.music_{n}']={'sounds':[{'name':f'retrotech_games:{g}/music_{n}','stream':True}]};tot+=size;print(g,n,sec,'с',size//1024,'KB')
    p=OUT+'sounds/race/motor.ogg';save(motor(),p,.6,4,w and f'{w}/motor.wav');js['race.motor']={'sounds':['retrotech_games:race/motor']};tot+=os.path.getsize(p)
    json.dump(js,open(OUT+'sounds.json','w'),indent=2);print('звуков',len(js),'всего',tot//1024,'KB')
