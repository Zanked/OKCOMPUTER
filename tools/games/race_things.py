"""Вещи вдоль трасс «Кото-ралли»: деревья, домики, трибуны, указатели, ворота. Каждая рисуется в начале координат, стоит на
земле и смотрит на −z (дорога — туда), 1 единица — примерно две трети карта."""
from kit import *
from uikit import art
V3=lambda *a:np.array(a,float)
N3=np.eye(3)
def lt(c,v=.25):c=rgb(c);return tuple(c+(255-c)*v)
def dk(c,v=.75):return tuple(rgb(c)*v)
def F(c):return flat(c) if isinstance(c,(str,tuple)) or getattr(c,'ndim',3)==1 else c
def bx(s,x0,y0,z0,x1,y1,z1,c,top=None,front=None,**k):s.box(min(x0,x1),min(y0,y1),min(z0,z1),max(x0,x1),max(y0,y1),max(z0,z1),F(c),top=None if top is None else F(top),front=None if front is None else F(front),**k)
def rect4(x0,x1,z0,z1):return [(x1,z1),(x1,z0),(x0,z0),(x0,z1)]
def taper(s,r0,y0,r1,y1,c,top=None,**k):s.prism(rect4(*r0),y0,y1,F(c),F(top or c),pts1=rect4(*r1),**k)
def quad(s,P,t,n=None,emi=0,a=1,cast=False,two=True):
    t=F(t);h,w=t.shape[:2];s.poly(P,[(0,0),(w,0),(w,h),(0,h)],t,n,emi=emi,a=a,two=two,cast=cast)
def sign(txt,c,bg,font='p8',pad=3,edge=None):
    m=tmask(txt,font);p=Px(m.width+2*pad,8+2*pad,bg);p.im.paste(Image.new('RGBA',m.size,p.c(c)),(pad,pad-(1 if font=='p8' else 0)),m)
    if edge:w,h=p.w,p.h;p.r(0,0,w,1,edge).r(0,h-1,w,1,edge).r(0,0,1,h,edge).r(w-1,0,1,h,edge)
    return p.t()
PAWR=['.##.##.','.##.##.','#.....#','#.###.#','.#####.','.#####.','..#.#..']
def paw_t(c,bg,n=11,pad=2):p=Px(n,n,bg);p.art(pad,pad,PAWR,{'#':c});return p.t()
# ---------------------------------------------------------------- зелень
def palm(s,lean=.2,i=0,k=1.,cols=('5CC46A','49B25C','74D478'),trunk=('B9865A','A2734C')):
    q=V3(0,0,0);u=V3(math.sin(lean)*math.cos(i*2.1),1,math.sin(lean)*math.sin(i*2.1));u/=np.linalg.norm(u);pts=[q]
    for j in range(6):pts.append(pts[-1]+(u+V3(u[0]*j*.12,0,u[2]*j*.12))*.62*k)
    for j,(a,b) in enumerate(zip(pts,pts[1:])):s.rod(a,b+(b-a)*.06,(.15-.013*j)*k,flat(trunk[j%2]))
    e=pts[-1];gr=[speck(c,[-14,12],3+i,p=.4) for c in cols]
    for a in range(8):
        an=a/8*6.283+i;dx,dz=math.cos(an),math.sin(an);P=[e+V3(0,.05,0),e+V3(dx*.62,.26,dz*.62)*k*1.15,e+V3(dx*1.18,.10,dz*1.18)*k*1.15,e+V3(dx*1.60,-.36,dz*1.60)*k*1.15];w=[.10,.27,.22,.03];sd=V3(-dz,0,dx)
        for m in range(3):s.poly([P[m]-sd*w[m]*k,P[m]+sd*w[m]*k,P[m+1]+sd*w[m+1]*k,P[m+1]-sd*w[m+1]*k],[(0,0),(8,0),(8,8),(0,8)],gr[(a+m)%3],V3(dx*.3,1,dz*.3),two=True)
    for a in range(3):s.ball(.11*k,flat('8A5A3A'),n=7,m=4,o=e+V3(math.cos(a*2.1+1)*.15,-.09,math.sin(a*2.1+1)*.15)*k)
def tree(s,c='5AB860',i=0,k=1.,trunk='9A6A48'):
    s.frus(.18*k,.14*k,0,1.15*k,flat(trunk),None,n=7)
    for y,R,x,z in((1.3,.88,0,0),(1.95,.70,.18,.05),(1.55,.62,-.52,.1),(1.5,.55,.45,-.2)):s.ball(R*k,speck(c,[-14,14],i,p=.5),n=10,m=6,o=(x*k,y*k,z*k))
def pine(s,k=1.,snow=True,c='3E8C6A',i=0):
    s.frus(.16*k,.13*k,0,.6*k,flat('7A5644'),None,n=6)
    for j,(y,R,h) in enumerate(((.45,1.05,1.1),(1.15,.84,1.0),(1.8,.62,.95),(2.4,.40,.8))):
        s.frus(R*k,.05*k,y*k,(y+h)*k,speck(c,[-12,12],i+j,p=.5),flat(dk(c)),n=8,ph=j*.5)
        if snow:s.frus(R*.80*k,.04*k,(y+h*.24)*k,(y+h+.03)*k,speck('F4FAFF',[-8],i+j,p=.3),None,n=8,ph=j*.5)
def bush(s,c='5CBA62',i=0,k=1.,fl=None):
    q=random.Random(i)
    for a,b,r in((0,0,.55),(.45,.1,.42),(-.42,.15,.40)):s.ball(r*k,speck(c,[-14,14],i,p=.5),n=9,m=5,o=(a*k,r*k*.55,b*k))
    if fl:
        for _ in range(7):t=q.uniform(0,6.28);x,z=.45*math.cos(t),.35*math.sin(t);y=.45+q.uniform(0,.3);bx(s,x-.05,y,z-.05,x+.05,y+.09,z+.05,fl)
def rock(s,c='B9A6B4',i=0,k=1.,flat_=.8,n=9,top=None):
    q=random.Random(i);w=[q.uniform(.82,1.15) for _ in range(n)];t=speck(c,[-14,10],i,p=.5);P=lambda r:[(r*w[j]*math.cos(-j/n*6.283),r*w[j]*math.sin(-j/n*6.283)) for j in range(n)];s.prism(P(.9*k),-.3*k,.45*k*flat_,t,None,pts1=P(.75*k),k=6);s.prism(P(.75*k),.45*k*flat_,.95*k*flat_,t,F(top) if top else t,pts1=P(.42*k),k=6)
def flowers(s,cols=('FFFFFF','FF9AC0','FFE27A'),i=0,n=9,r=.8):
    q=random.Random(i)
    for j in range(n):x,z=q.uniform(-r,r),q.uniform(-r,r);bx(s,x-.02,0,z-.02,x+.02,.14,z+.02,'5CB45E');bx(s,x-.055,.12,z-.055,x+.055,.20,z+.055,q.choice(cols))
# ---------------------------------------------------------------- строения
def house(s,c='FFF6EC',r='F2705A',i=0,k=1.,sh='5AA6EE'):
    wn=Px(24,18,c)
    for x in(3,16):wn.r(x,4,5,6,'4A6A9A').r(x,4,5,1,'FFFFFF').r(x+1,5,1,4,'BFE8FF').r(x+3,5,1,4,'BFE8FF').r(x-1,10,7,1,'B9825A').r(x-1,4,1,6,sh).r(x+5,4,1,6,sh).r(x,9,5,1,'FF8FB4')
    wn.r(10,8,4,10,'9A5A3C').r(11,9,2,3,'FFE6A8');wn=wn.t();sd=Px(18,18,c).r(6,4,5,6,'4A6A9A').r(6,4,5,1,'FFFFFF').r(7,5,1,4,'BFE8FF').r(9,5,1,4,'BFE8FF').t()
    H=1.9*k;s.box(-1.3*k,-1.2,-1.0*k,1.3*k,H,1.0*k,flat(c));n=.01
    quad(s,[(1.3*k,H,-1.0*k-n),(-1.3*k,H,-1.0*k-n),(-1.3*k,0,-1.0*k-n),(1.3*k,0,-1.0*k-n)],wn,(0,0,-1),two=False)
    for sg in(-1,1):quad(s,[(sg*(1.3*k+n),H,sg*1.0*k),(sg*(1.3*k+n),H,-sg*1.0*k),(sg*(1.3*k+n),0,-sg*1.0*k),(sg*(1.3*k+n),0,sg*1.0*k)],sd,(sg,0,0),two=False)
    rt=tex(16,16,lambda x,y:rgb(r)*(.84 if y%4==3 else 1.05 if y%4==0 else 1)*(.95 if (x+(y//4)*5)%8==0 else 1));s.prism(rect4(-1.5*k,1.5*k,-1.25*k,1.25*k),H,H+1.05*k,rt,None,flat(dk(r,.6)),pts1=rect4(-1.35*k,1.35*k,-.04,.04));bx(s,.6*k,H+.3*k,.1*k,.95*k,H+1.25*k,.45*k,'F4E0D0',top='8A6A5C')
def lighthouse(s,k=1.,c='F2455A'):
    rock(s,'C8A0A0',3,2.9*k,.5,11)
    for j in range(6):s.frus((.95-.075*j)*k,(.875-.075*j)*k,(1.0+j*1.0)*k,(2.0+j*1.0)*k,flat(c if j%2 else 'FFFFFF'),None,n=12)
    y=7.0*k;s.frus(.80*k,.80*k,y,y+.15*k,flat('3A3458'),flat('3A3458'),flat('3A3458'),n=12);s.frus(.42*k,.42*k,y+.15*k,y+.85*k,flat('FFF3B0'),None,n=10,emi=1.2);s.frus(.62*k,.05*k,y+.85*k,y+1.5*k,flat(c),None,flat(dk(c)),n=12)
def umbrella(s,c='FF7AB8',c2='FFFFFF',i=0):
    s.rod((0,0,0),(.12,1.5,0),.035,flat('F4EEF8'));n=10;e=V3(.12,1.55,0)
    for a in range(n):t0,t1=a/n*6.283,(a+1)/n*6.283;s.poly([e+V3(0,.22,0),e+V3(1.05*math.cos(t1),-.18,1.05*math.sin(t1)),e+V3(1.05*math.cos(t0),-.18,1.05*math.sin(t0))],[(0,0)]*3,flat(c if a%2 else c2),V3(math.cos((t0+t1)/2)*.4,1,math.sin((t0+t1)/2)*.4),two=True)
    bx(s,-.9,.02,.3,.0,.07,1.7,'5AB4F2',top=tex(8,8,lambda x,y:rgb('5AB4F2') if x%4<2 else rgb('FFFFFF')));bx(s,.35,.02,.5,.65,.30,.8,'FFD23F')
def crate(s,i=0,k=.8):
    t=tex(16,16,lambda a,b:rgb('D69A5C')*(1.12 if a in(0,1,14,15) or b in(0,1,14,15) else .74 if a in(2,13) or b in(2,13) else 1.08 if abs(a-b)<2 else .95));s.box(-k/2,0,-k/2,k/2,k,k/2,t,k=16/k)
# ---------------------------------------------------------------- зрители
KN=('food','games','tools');COATS=('ginger','grey','cream','tuxedo')
POSE=({'leg_r':(0,0,0),'arm_l':(-2.75,0,.2),'arm_r':(-2.75,0,-.2),'body':(0,0,0),'head':(0,0,0)},{'leg_r':(0,0,0),'arm_l':(-2.6,0,.5),'arm_r':(-.3,0,-.2),'body':(0,0,0),'head':(0,-.2,.1)},{'leg_r':(0,0,0),'arm_l':(-.6,0,0),'arm_r':(-2.6,0,-.4),'body':(0,0,0),'head':(0,.2,-.1)})
def fan(s,p,coat,kind,pose,k=1.3/32,yaw=0.):s.cat(p,scale=k,yaw=yaw,T=catT(coat,kind),hide=('lids','parcel','scooter','bag'),rot=dict(POSE[pose],tail=(0,.35,0)))
def stand(s,c='8456E8',c2='6E46CC',top='F4EEFF',i=0,rows=3,seats=6):
    """трибуна: лицом к −z"""
    W=seats*.55+.4
    for j in range(rows):bx(s,-W,0,.3+j*.85,W,.45+j*.52,1.2+j*.85,(c,c2)[j%2],top=top)
    q=random.Random(i)
    for j in range(rows):
        for a in range(seats):
            if q.random()<.12:continue
            fan(s,(-W+.75+a*(2*W-1.5)/(seats-1)+q.uniform(-.1,.1),.45+j*.52,.75+j*.85),q.choice(COATS),q.choice(KN),q.randrange(3),yaw=q.uniform(-.25,.25))
    for x,cc in((-W+.1,'FF5A78'),(W-.1,'FFC94A')):s.rod((x,.4,.3+rows*.85),(x,3.4,.3+rows*.85),.05,flat('FFFFFF'));s.poly([(x,3.4,.3+rows*.85),(x+1.0,3.1,.3+rows*.85),(x,2.8,.3+rows*.85)],[(0,0)]*3,flat(cc),(0,0,-1),two=True)
def watcher(s,i=0,stool='D69A5C'):q=random.Random(i*7+3);s.box(-.42,0,-.42,.42,.30,.42,flat(stool));fan(s,(0,.30,0),COATS[i%4],KN[i%3],i%3,1.45/32)
# ---------------------------------------------------------------- гоночное
def gate(s,W,txt,c='8456E8',c1='F2455A',H=2.7,k=1.1,emi=0,ball='FFD23F',tc='FFFFFF'):
    """ворота над дорогой: W — от середины до столба"""
    for sg in(-1,1):
        n=int((H+k)/.75)+1
        for j in range(n):bx(s,sg*W-.19,j*.75-.4,-.19,sg*W+.19,min(H+k,(j+1)*.75-.4),.19,c1 if j%2 else 'FFFFFF')
        s.ball(.30,flat(ball),n=10,m=6,o=(sg*W,H+k+.22,0))
    t=sign(txt,tc,c,pad=4);b=F(c);s.box(-W-.2,H,-.16,W+.2,H+k,.16,b)
    for sg in(-1,1):quad(s,[(-sg*(W+.2),H+k,sg*.165),(sg*(W+.2),H+k,sg*.165),(sg*(W+.2),H,sg*.165),(-sg*(W+.2),H,sg*.165)],t if True else b,(0,0,sg),emi=emi,two=False)
    m=20
    for i in range(m):
        x=-W-.2+i*(2*W+.4)/m;w=(2*W+.4)/m
        for y,q in((H-.16,0),(H+k,1)):bx(s,x,y,-.17,x+w,y+.16,.17,'FFFFFF' if (i+q)%2 else '2A2440')
def arrow_sign(s,left=True,c='F2455A',bg='FFFFFF',h=.55,emi=0):
    """щит с шевронами на повороте; смотрит на −z"""
    p=Px(24,10,bg)
    for q in(1,9,17):
        for y in range(10):d=y if y<5 else 9-y;x=q+(4-d if left else d);p.r(x,y,3,1,c)
    for x in(-.75,.75):bx(s,x-.05,0,-.05,x+.05,h+.1,.05,'8A84A8')
    bx(s,-1.05,h,-.05,1.05,h+.88,.05,dk(bg,.7));quad(s,[(1.05,h+.88,-.06),(-1.05,h+.88,-.06),(-1.05,h,-.06),(1.05,h,-.06)],p.t(),(0,0,-1),emi=emi,two=False);quad(s,[(-1.05,h+.88,.06),(1.05,h+.88,.06),(1.05,h,.06),(-1.05,h,.06)],flat(dk(bg,.8)),(0,0,1),two=False)
def tires(s,c='F2F0F8',n=3,i=0):
    for j in range(n):s.frus(.34,.34,j*.24,j*.24+.23,flat(c if (j+i)%2 else '3A3452'),flat(dk(c if (j+i)%2 else '3A3452',.8)),n=10);s.frus(.17,.17,j*.24+.231,j*.24+.235,flat('2A2440'),flat('2A2440'),n=8)
def flagpole(s,c='FF5A78',h=2.6):s.rod((0,0,0),(0,h,0),.045,flat('FFFFFF'));s.poly([(0,h,0),(.95,h-.28,0),(0,h-.58,0)],[(0,0)]*3,flat(c),(0,0,-1),two=True)
def lampost(s,c='5A5278',g='FFF3B0'):s.rod((0,0,0),(0,2.6,0),.06,flat(c));s.rod((0,2.6,0),(0,2.75,-.8),.05,flat(c));s.box(-.16,2.55,-1.0,.16,2.70,-.6,flat(g),emi=1.15)
def catballoon(s,k,c,c2):
    A=np.linspace(-1.15,math.pi/2,9)
    for i in range(8):s.frus(k*math.cos(A[i]),k*math.cos(A[i+1]),k*math.sin(A[i]),k*math.sin(A[i+1]),flat(c if i%2 else c2),None,n=14)
    pr=lambda sg:[(sg*k*.12+q*.02,w*.02) for q,w in((1,1),(1,-1),(-1,-1),(-1,1))]
    for sg in(-1,1):s.prism([(q*k*.26,w*k*.16) for q,w in((1,1),(1,-1),(-1,-1),(-1,1))],k*.70,k*1.22,flat(c),None,pts1=pr(sg),o=V3(sg*k*.55,0,0))
    z=k*.93
    for sg in(-1,1):s.box(sg*.34*k-.07*k,.08*k,z-.2*k,sg*.34*k+.07*k,.30*k,z+.02*k,flat('3A2A5C'))
    s.box(-.07*k,-.06*k,z-.1*k,.07*k,.02*k,z+.10*k,flat('FF8FA8'));s.box(-.22*k,-1.62*k,-.22*k,.22*k,-1.3*k,.22*k,flat('C98F55'))
    for a in(-1,1):
        for b in(-1,1):s.rod(V3(a*.2*k,-1.3*k,b*.2*k),V3(a*.36*k,-.88*k,b*.36*k),.015*k,flat('8A6A4A'))
def boat(s,k=1.,c='FF7AB8'):
    s.prism(rect4(-.5*k,.5*k,-1.0*k,.9*k),0,.38*k,flat('FFFFFF'),flat('E8C08A'),pts1=rect4(-.6*k,.6*k,-1.25*k,1.0*k));s.box(-.62*k,.30*k,-1.0*k,.62*k,.40*k,1.0*k,flat(c));s.rod(V3(0,.3*k,0),V3(0,3.0*k,0),.05*k,flat('9A6A48'))
    for a,cc in((1,c),(-1,'FFFFFF')):s.poly([V3(0,2.9*k,-.05*a),V3(0,.55*k,1.25*a*k),V3(0,.55*k,.08*a)],[(0,0)]*3,flat(cc),V3(1,0,0),two=True,emi=.96)
# ---------------------------------------------------------------- картинки неба
def grad(cols,h,w=960,q=5):
    n=len(cols)-1;t=np.linspace(0,1,h)*n;C=np.array([rgb(c) for c in cols]);i=np.minimum(t.astype(int),n-1);g=C[i]*(1-(t-i))[:,None]+C[i+1]*(t-i)[:,None];g=np.round(g/q)*q;return np.repeat(g[:,None],w,1)
def puffcloud(b,cx,cy,k,cols=('FFFFFF','EAF4FF','C8DCF4'),seed=1):
    """пухлое облако из кругов с плоским низом; по кругу, без шва"""
    h,w=b.shape[:2];C=[(k*x,cy-k*y,k*q) for x,y,q in((-1.7,.15,.55),(-1.0,.5,.8),(-.1,.85,1.0),(.8,.5,.85),(1.6,.2,.6))];yy,xx=np.mgrid[0:h,0:w];xx=(xx-cx+w/2)%w-w/2;hh=np.full((h,w),-9.)
    for x,y,q in C:d=(xx-x)**2+(yy-y)**2;hh=np.where(d<q*q,np.maximum(hh,(y-yy)/q*.6+np.sqrt(np.maximum(0,q*q-d))/q*.5+(cy-y)/k*.18),hh)
    base=cy+k*.22;m=(hh>-5)&(yy<=base)
    for v,c in((-9,cols[2]),(.18,cols[1]),(.52,cols[0])):b[m&(hh>v)]=rgb(c)
def ridge(b,y0,amp,c,seed=1,snow=None,sharp=1.,shade=.9):
    """гряда гор на горизонте: периодическая, с гранями"""
    h,w=b.shape[:2];r=random.Random(seed);x=np.arange(w)/w*2*np.pi;f=sum(r.uniform(.4,1)/n**.8*np.abs(np.sin(x*n/2*2/2+r.uniform(0,6)))**sharp for n in(3,5,8,13,21));f=(f-f.min())/(f.max()-f.min());top=(y0-amp*f).astype(int);g=np.gradient(f)
    for i in range(w):
        t=max(0,top[i]);b[t:,i]=rgb(c)*(1 if g[i]<=0 else shade)
        if snow and f[i]>.45:s=int((f[i]-.45)*amp*.8)+1;b[t:t+s,i]=rgb(snow)*(1 if g[i]<=0 else .93)
def stars(b,n,seed=1,upto=1.):
    r=random.Random(seed);h,w=b.shape[:2]
    for _ in range(n):
        x,y=r.randrange(w),int(r.random()*h*upto);v=r.choice([150,200,255]);b[y,x]=np.maximum(b[y,x],np.array([v,v*.95,255])*r.uniform(.5,1))
        if r.random()<.10:
            for d in((0,1),(1,0),(0,-1),(-1,0)):
                if 0<=y+d[0]<h:b[y+d[0],(x+d[1])%w]=np.maximum(b[y+d[0],(x+d[1])%w],150)
