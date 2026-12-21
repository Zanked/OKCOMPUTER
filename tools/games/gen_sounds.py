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
SFX=dict(click=click,key=key,nope=nope,press=press,puff=puff,cream=cream,drop=drop,ding=ding,wrong=wrong,yum=yum,box=box,whoosh=whoosh,coin=coin,belt=belt,engine=engine,horn=horn,tick=tick,star=star,fanfare=fanfare,lose=lose,paper=paper,shuffle=shuffle,gold=gold,meow=meow,angry=angry,
 lid=lid,shut=shut,giggle=giggle,yelp=yelp,bell=deskbell,sip=sip,switch=switch,pop=pop)
LOUD=dict(click=.35,key=.5,nope=.45,press=.85,puff=.4,cream=.5,drop=.55,ding=.5,wrong=.55,yum=.65,box=.6,whoosh=.4,coin=.45,belt=.35,engine=.55,horn=.4,tick=.4,star=.5,fanfare=.6,lose=.6,paper=.4,shuffle=.55,gold=.45,meow=.6,angry=.65,lid=.45,shut=.5,giggle=.55,yelp=.6,bell=.5,sip=.5,switch=.6,pop=.5)
DRIVE=dict(title=1.2,play=2.6,rush=2.6)                                      # мягкое сжатие: барабаны не заглушают мелодию
MUSIC={'cakes':dict(title=lambda:title_song(),play=lambda:play_song(126),rush=lambda:play_song(156,2)),
 'lids':dict(title=lambda:cafe(92,0,True),play=lambda:cafe(122),rush=lambda:cafe(150,2)),
 'granny':dict(title=lambda:kitchen(84,0,True),play=lambda:kitchen(104),rush=lambda:kitchen(132,2))}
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
    json.dump(js,open(OUT+'sounds.json','w'),indent=2);print('звуков',len(js),'всего',tot//1024,'KB')
