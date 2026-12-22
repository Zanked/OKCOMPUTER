"""«Башня котиков»: крыши, городок, хватайка, облака и всё, что встречается в небе."""
from loafs import *
def tiles(c,seed=1):
    r=np.random.RandomState(seed).uniform(.92,1.08,(8,8));return tex(32,32,lambda x,y:rgb(c)*(.72 if y%8==7 else 1.16 if y%8==0 else 1)*(.84 if (x+(y//8%2)*4)%8==0 else 1)*r[y//8*2%8,(x+(y//8%2)*4)//8%8])
def gable(s,x0,x1,z0,z1,y,rh,c,wall='F3DCC0',over=.35,k=8):
    """двускатная крыша, конёк вдоль x"""
    t=tiles(c,int(abs(x0*7))%50);zm=(z0+z1)/2
    for sg,ze in((1,z1),(-1,z0)):
        e=ze+sg*over;yl=y-rh*over/abs(ze-zm);LL=math.hypot(rh+y-yl,e-zm);s.poly([(x0-over,y+rh,zm),(x1+over,y+rh,zm),(x1+over,yl,e),(x0-over,yl,e)],[(x0*k,0),(x1*k,0),(x1*k,LL*k),(x0*k,LL*k)],t,V3(0,abs(ze-zm),sg*rh),two=True)
    for x in(x0,x1):s.poly([(x,y+rh,zm),(x,y,z1),(x,y,z0)],[(0,0)]*3,flat(wall),(1 if x>(x0+x1)/2 else -1,0,0),two=True)
    s.box(x0-over,y+rh-.05,zm-.12,x1+over,y+rh+.10,zm+.12,flat(rgb(c)*.86))
def win(s,x,y,z,w=.55,h=.75,on=True):
    f=flat('FFF6EA');s.box(x-w/2-.08,y-.08,z,x+w/2+.08,y+h+.08,z+.05,f);s.box(x-w/2,y,z+.04,x+w/2,y+h,z+.07,flat('FFD978' if on else '6A86B8'),emi=1.12 if on else .9,cast=False)
    s.box(x-.03,y,z+.06,x+.03,y+h,z+.09,f);s.box(x-w/2,y+h/2-.03,z+.06,x+w/2,y+h/2+.03,z+.09,f);s.box(x-w/2-.14,y-.18,z,x+w/2+.14,y-.08,z+.18,flat('E8C8B0'))
BR=tex(16,16,lambda x,y:rgb('E8B49A') if y%4==3 or (x+(y//4%2)*4)%8==7 else rgb('C46E58')*(1.06 if ((x+(y//4%2)*4)//8+y//4)%3==0 else 1))
RY=-1.55
def pillow(s,c,c2,a=1.55,b=1.0,h=.42,y=-.36):
    t=tex(16,16,lambda x,y:rgb(c2) if (x//4+y//4)%4==0 and x%4 in(1,2) and y%4 in(1,2) else rgb(c))
    for q0,q1,y0,y1 in((.80,1,0,.4),(1,1,.4,.6),(1,.80,.6,1)):s.prism(sup(a*q0,b*q0,20,.45),y0*h,y1*h,t,flat(c),None,pts1=sup(a*q1,b*q1,20,.45),o=(0,y,0),k=9)
    for x in(-1,1):
        for z in(-1,1):s.ball(.10,flat('FFD23F'),n=6,m=4,o=V3(0,y,0)+V3(x*a*.98,h*.5,z*b*.98))
def chimney(s,bottom=-7):
    """труба под подушкой: верх подушки в y = 0.06"""
    s.box(-1.25,bottom,-.75,1.25,-.56,.75,BR,k=10);s.box(-1.42,-.56,-.92,1.42,-.34,.92,flat('F4DCC8'),top=flat('FFEEDD'))
def roof(s):
    gable(s,-14,14,-2.3,2.3,RY-1.89,1.75,'D9605A',over=.4,k=7)
def vane(s):
    r=flat('5A4A6C');s.rod((0,0,0),(0,1.35,0),.035,r);s.rod((-.34,.95,0),(.34,.95,0),.025,r);s.ball(.07,flat('FFD23F'),n=6,m=4,o=(0,.95,0))
    g,d='FFD23F','F29A1F'
    for b,c in(((-.24,-.12,-.05,.14,.12,.05),g),((-.16,-.17,-.05,.06,.17,.05),g),((.14,-.05,-.05,.2,.05,.05),d),((.2,-.17,-.05,.28,.17,.05),d),((-.2,.0,-.06,-.14,.06,.06),'4A2A10')):s.box(*[v*1.7 for v in b],flat(c),M=ry(.25),o=(0,1.5,0))
WC=('F6DCC0','F2C8B8','E4D4EC','CFE0EC','FBE6C8','E8C4CC');RC=('D9605A','5E86C8','8A64B8','D98A4A','4E9E90','C2587E')
def town(s,row):
    z,y0,n,sp=((-11,-3.4,15,3.9),(-19,-2.0,19,4.2),(-30,-.4,25,4.6))[row];rnd=random.Random(5+row)
    for i in range(n):
        x=(i-(n-1)/2)*sp+rnd.uniform(-.6,.6);w=rnd.uniform(2.7,3.7);h=y0+rnd.uniform(-1.3,1.1)
        if row==0 and abs(x)<1.5:h-=.6
        wc,rc=rnd.choice(WC),rnd.choice(RC);d=3.2;s.box(x-w/2,-11 if row<2 else -9,z-d/2,x+w/2,h,z+d/2,flat(wc),skip='nb');gable(s,x-w/2,x+w/2,z-d/2,z+d/2,h,rnd.uniform(1.1,1.9),rc,wc,k=6)
        for yy in(h-1.15,h-2.5):
            for q in(-1,0,1):
                if w>3 or q:win(s,x+q*w*.29,yy,z+d/2,.55,.75,rnd.random()<.62)
        if rnd.random()<.6:s.box(x+w*.2,h+.4,z-.3,x+w*.2+.5,h+2.1,z+.2,BR,k=8)
def hub(s):
    gm,gd=flat('FFC23A'),flat('E0962A');s.rod((0,.2,0),(0,9,0),.055,flat('6A5A8C'));s.frus(.34,.44,-.12,.12,gd,gm,n=12,o=(0,.12,0));s.frus(.44,.20,.12,.34,gm,gm,n=12,o=(0,.12,0));s.ball(.13,flat('FF5A6E'),n=8,m=6,o=(0,.52,0))
def claw(s,sg):
    gm,gd=flat('FFC23A'),flat('E0962A')
    for z in(-.5,.5):
        A=[(sg*.25,.06,z*.5),(sg*1.02,-.22,z),(sg*1.02,-1.07,z*1.5),(sg*.82,-1.52,z*1.55)]
        for p,q in zip(A,A[1:]):s.rod(p,q,.065,gm)
        for p in A[1:]:s.ball(.095,gd,n=8,m=5,o=p)
def balloon(s,c,c2):
    """воздушный шар-котик"""
    A=np.linspace(-1.15,math.pi/2,9);S=((1,1),(1,-1),(-1,-1),(-1,1))
    for i in range(8):s.frus(math.cos(A[i]),math.cos(A[i+1]),math.sin(A[i]),math.sin(A[i+1]),flat(c if i%2 else c2),None,n=14)
    for sg in(-1,1):s.prism([(q*.26,w*.16) for q,w in S],.70,1.22,flat(c),None,pts1=[(sg*.12+q*.02,w*.02) for q,w in S],o=(sg*.55,0,0));s.box(sg*.34-.07,.08,.73,sg*.34+.07,.30,.95,flat('3A2A5C'))
    s.box(-.07,-.06,.83,.07,.02,1.03,flat('FF8FA8'));s.box(-.22,-1.62,-.22,.22,-1.3,.22,flat('C98F55'))
    for a in(-1,1):
        for b in(-1,1):s.rod((a*.2,-1.3,b*.2),(a*.36,-.88,b*.36),.015,flat('8A6A4A'))
def ufo(s):
    s.frus(.5,1.3,-.25,0,flat('8C94C8'),None,n=16);s.frus(1.3,.6,0,.22,flat('B8C0E8'),flat('B8C0E8'),n=16);s.ball(.6,flat('8CF0C8'),n=12,m=4,y0=0,o=(0,.2,0),emi=1.05)
    for i in range(8):a=i/8*2*math.pi;s.ball(.09,flat(('FFE27A','FF7AB8')[i%2]),n=6,m=4,o=(1.05*math.cos(a),-.02,1.05*math.sin(a)),emi=1.3)
    s.box(-.22,.30,.42,-.10,.46,.58,flat('2A1F48'));s.box(.10,.30,.42,.22,.46,.58,flat('2A1F48'))
def satellite(s):
    s.box(-.3,-.35,-.3,.3,.35,.3,flat('E8ECF8'));t=tex(16,8,lambda x,y:rgb('9CC8FF') if x%5==0 or y%4==0 else rgb('2E5CC8'))
    for sg in(-1,1):s.box(min(sg*.4,sg*1.8),-.28,-.03,max(sg*.4,sg*1.8),.28,.03,t,k=9);s.rod((sg*.3,0,0),(sg*.42,0,0),.05,flat('8C94B0'))
    s.frus(.02,.3,.35,.5,flat('FFFFFF'),None,n=10,two=True);s.rod((0,.35,0),(0,.75,0),.02,flat('FF5A6E'))
def billboard(s,fn,w,h,k,emi=1.0):
    """плоская картинка k пикселей на единицу, лицом к +z"""
    im=np.zeros((h,w,4),np.float32);fn(im);s.poly([(-w/2/k,h/2/k,0),(w/2/k,h/2/k,0),(w/2/k,-h/2/k,0),(-w/2/k,-h/2/k,0)],[(0,0),(w,0),(w,h),(0,h)],im,(0,0,1),emi=emi,two=True,cast=False)
def cloudpic(seed,cols):
    def f(b):
        H,W=b.shape[:2];k=W/5.2;cx,cy=W*.5,H*.80;C=[(cx+k*x*1.02,cy-k*y,k*q) for x,y,q in((-1.7,.15,.55),(-1.0,.5,.8),(-.1,.85,1.0),(.8,.5,.85),(1.6,.2,.6))];r=random.Random(seed);C=[(x+r.uniform(-.2,.2)*k,y+r.uniform(-.12,.12)*k,q*r.uniform(.9,1.1)) for x,y,q in C];yy,xx=np.mgrid[0:H,0:W];hh=np.full((H,W),-9.)
        for x,y,q in C:d=(xx-x)**2+(yy-y)**2;hh=np.where(d<q*q,np.maximum(hh,(y-yy)/q*.6+np.sqrt(np.maximum(0,q*q-d))/q*.5+(cy-y)/k*.18),hh)
        m=(hh>-5)&(yy<=cy+k*.22)
        for v,c in((-9,cols[2]),(.18,cols[1]),(.52,cols[0])):b[m&(hh>v),:3]=rgb(c);b[m,3]=255
    return f
def moonpic(b):
    H,W=b.shape[:2]
    for y in range(H):
        for x in range(W):
            X,Y=(x+.5-W/2)/(W/2),(y+.5-H*.54)/(W/2);e=any(abs(X-sg*.50)<(Y+1.0)*.42+.02 and -1.02<Y<-.45 for sg in(-1,1))
            if X*X+Y*Y<.86 or e:l=X*.5+Y*.8;c=rgb('FFFBE4') if l<-.35 else rgb('FFF0B8') if l<.5 else rgb('F0D890');b[y,x]=(*c,255)
            for a,q,r in((.42,.42,.10),(-.52,.38,.07),(.05,.62,.08),(.58,-.05,.06)):
                if (X-a)**2+(Y-q)**2<r*r:b[y,x]=(*rgb('EBD48C'),255)
    p=lambda x,y,w,h,c:b.__setitem__((slice(y,y+h),slice(x,x+w)),(*rgb(c),255));u=W//32;cx,cy=W//2,int(H*.54)
    for sg in(-1,1):p(cx+sg*7*u-u-(u if sg<0 else 0),cy-3*u,3*u,1*u,'5A4668');p(cx+sg*7*u-2*u,cy-2*u,u,u,'5A4668');p(cx+sg*7*u+2*u,cy-2*u,u,u,'5A4668');p(cx+sg*10*u-u,cy+2*u,3*u,2*u,'FFB8B0')
    p(cx-u,cy+u,2*u,u,'E8808E');p(cx-3*u,cy+3*u,2*u,u,'5A4668');p(cx+u,cy+3*u,2*u,u,'5A4668');p(cx-u,cy+2*u,2*u,u,'5A4668')
def planetpic(cs,ring=None):
    def f(b):
        H,W=b.shape[:2];cx,cy=W/2,H/2;r=H*.42
        for y in range(H):
            for x in range(W):
                X,Y=x+.5-cx,y+.5-cy
                if X*X+Y*Y<=r*r:l=(X*.6+Y*.8)/r;c=rgb(cs[0] if int((Y+.35*X+100)//(r*.38))%2 else cs[1]);b[y,x]=(*(c+(255-c)*.28 if l<-.55 else c*.72+rgb('2A1A5C')*.28 if l>.45 else c),255)
        if ring:
            for t in range(3600):
                a=t/10*math.pi/180;x=r*1.75*math.cos(a);y=r*.42*math.sin(a)-x*.28
                if math.sin(a)<0 and x*x+y*y<r*r:continue
                for q in range(3):
                    X,Y=int(cx+x),int(cy+y)+q
                    if 0<=X<W and 0<=Y<H:b[Y,X]=(*rgb(ring[q]),255)
    return f
def sunpic(b):
    H,W=b.shape[:2];yy,xx=np.mgrid[0:H,0:W];d=np.hypot(xx+.5-W/2,yy+.5-H/2)/(W/2);b[...,:3]=rgb('FFF0B8');b[...,3]=np.round(np.clip(1-d,0,1)**1.6*170/14)*14;m=d<.24;b[m]=(*rgb('FFF6D0'),255)
SKY=['FFD79A','FFC890','FFB490','F896A4','F08CB0','D07CBC','B868BE','9A5EBA','7A52B4','6247A6','4A3C96','3A3288','2E2A78','262468','1E1E5A','18194E','131544','10123C','0E1036','0C0E32','0C0E32','0B0D2E','0B0D2E','0A0C2A']
SKY_H=170.
def skystrip(s,z=0,w=150):
    """вечернее небо снизу вверх: от заката до космоса, ровными полосами"""
    n=len(SKY)-1;C=np.array([rgb(c) for c in SKY]);m=150;h=SKY_H/m;last=None
    for i in range(m):
        t=(i/m)**.92*n;k=min(n-1,int(t));c=np.round((C[k]*(1-(t-k))+C[k+1]*(t-k))/4)*4;s.poly([(-w/2,(i+1)*h,z),(w/2,(i+1)*h,z),(w/2,i*h,z),(-w/2,i*h,z)],[(0,0)]*4,flat(c),(0,0,1),emi=1,two=True,cast=False)
