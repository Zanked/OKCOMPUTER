"""«Под крышкой»: вечернее кафе, стол с крышками-котиками, сладости, метрдотель и воришка (единица = 16 пикселей)."""
from kit import *
EYE,YAW,PITCH,FOV=(-.28,4.95,6.75),0,-.522,47.5
SUNL=(-.4,1,.5);LIGHT_=dict(suncol=(.46,.38,.28),up=(.60,.56,.70),dn=(.55,.48,.66),ao=.5,aor=.40,bounce=.16)
ZW=-6.4;TX,TZ0,TZ1=4.3,-2.5,2.42;FY=-2.2;WX=14
LAMPS=[(-2.6,3.0,-1.5,(.36,.25,.12),4.6),(2.6,3.0,-1.5,(.36,.25,.12),4.6),(0,1.7,-2.0,(.25,.2,.14),2.2),(-4.2,1.4,2.0,(.25,.2,.16),2.2),(-9.2,1.6,-4.6,(.42,.16,.34),4.2),(9.2,1.0,-4.4,(.40,.27,.12),4.4)]
def new():return Scene(EYE,YAW,PITCH,FOV)
def cell(c,r,cols=6,rows=3):return (c-(cols-1)/2)*1.38,(r-(rows-1)/2)*1.5-.02
WIN=[(-5.1,-2.3,1.0,3.3),(2.3,5.1,1.0,3.3)]
def night(seed,moon):
    v=Px(48,40);r=random.Random(seed)
    for y in range(40):v.r(0,y,48,1,mix('2B2A6B','9A6FC4',min(1,y/34)))
    for _ in range(26):v.p(r.randrange(48),r.randrange(22),r.choice(['FFFFFF','FFE9A8','C9C4FF']))
    if moon:
        for y in range(-5,6):
            for x in range(-5,6):
                if x*x+y*y<=27 and (x-3)**2+(y+2)**2>20:v.p(33+x,9+y,'FFF2B8')
    for x,h,w in((0,13,10),(10,17,9),(19,11,11),(30,16,9),(39,12,9)):
        v.r(x,40-h,w,h,'473A7E')
        for k in range(w//2):v.r(x+k,40-h-1-k,w-2*k,1,'5B4A97')
        for a in range(2,w-3,4):
            for b in range(3,h-3,5):v.r(x+a,40-h+b,2,3,'FFD978' if r.random()<.7 else '6A5AA8')
    return v.t()
NBULB=26;BULB=('FFE08A','FF9CC0','9FE3FF','B6F5B0')
def wire():return [(-7+14*k/NBULB,2.86-.62*abs(math.sin(k/NBULB*3*math.pi)),-5.3) for k in range(NBULB+1)]
def quadw(s,x0,x1,y0,y1,t,z=ZW,step=3):
    n=max(1,round((x1-x0)/step))
    for i in range(n):
        a,b=x0+(x1-x0)*i/n,x0+(x1-x0)*(i+1)/n;s.poly([(a,y1,z),(b,y1,z),(b,y0,z),(a,y0,z)],[(a*16,-y1*16),(b*16,-y1*16),(b*16,-y0*16),(a*16,-y0*16)],t,(0,0,1),cast=False)
def chair(s,x,z,yaw,c='8A6BC9'):
    M=ry(yaw);o=(x,FY,z);w=flat('6B4A86');s.box(-.42,.78,-.42,.42,.92,.42,flat(c),M=M,o=o)
    for a in(-1,1):
        for b in(-1,1):s.box(a*.36-.05,0,b*.36-.05,a*.36+.05,.78,b*.36+.05,w,M=M,o=o)
    s.box(-.42,.92,-.42,-.32,1.9,-.32,w,M=M,o=o);s.box(.32,.92,-.42,.42,1.9,-.32,w,M=M,o=o);s.box(-.42,1.45,-.42,.42,1.95,-.33,flat(c),M=M,o=o)
def cafe_table(s,x,z,c,seed):
    o=(x,FY,z);s.frus(.45,.38,0,.08,flat('5A4378'),flat('6B5290'),n=14,o=o);s.frus(.09,.09,.08,1.32,METAL2,None,n=10,o=o);ck=tex(16,16,lambda X,Y:rgb('FFFFFF') if (X//4+Y//4)%2 else rgb(c));s.frus(.98,.98,1.32,1.42,flat(rgb(c)*.9),ck,n=20,o=o)
    s.prism([(1.0*math.cos(-i/20*2*math.pi),1.0*math.sin(-i/20*2*math.pi)) for i in range(20)],1.12,1.36,ck,None,o=o)
    p=(x+.1,FY+1.42,z+.05);s.frus(.13,.10,0,.05,METAL,flat('E8ECF6'),n=10,o=p);candle(s,(p[0],p[1]+.05,p[2]),'FF9CC0',1.25)
    s.frus(.12,.17,0,.2,flat('FFFFFF'),flat('7A4530'),n=10,o=(x-.45,FY+1.42,z+.3));s.frus(.24,.27,0,.03,flat('FFFFFF'),flat('F1EAF6'),n=12,o=(x-.45,FY+1.42,z+.3))
def plant(s,x,z,k=1.0,seed=1):
    o=(x,FY,z);s.frus(.38*k,.52*k,0,.8*k,tex(8,8,lambda X,Y:rgb('E08A5C')*(1.06 if Y in(1,2) else .97 if X%4==0 else 1)),flat('5A4030'),n=12,o=o);s.frus(.56*k,.56*k,.8*k,.92*k,flat('F0A070'),flat('5A4030'),n=12,o=o);r=random.Random(seed)
    lf=tex(8,8,lambda X,Y:rgb('4FA88A')*(1.18 if X==3 or X==4 else 1.0 if (X+Y)%5 else .9))
    for i in range(13):
        a=i/13*6.283+r.uniform(-.2,.2);t=r.uniform(.25,.95);l=r.uniform(1.1,2.0)*k;M=ry(a)@rx(-t)
        s.poly(s.tf([(-.05*k,0,0),(.05*k,0,0),(.24*k,l*.55,0),(0,l,0),(-.24*k,l*.55,0)],M,(x,FY+.86*k,z)),[(3,8),(5,8),(8,4),(4,0),(0,4)],lf,M@np.array([0,0,1.]),two=True)
def neon(s,x,y,c1='FF8FD0',c2='9FE3FF'):
    """неоновая вывеска: мордочка с усами и луна"""
    z=ZW+.16;h=rgb(c1);r=.035
    def ln(pts,c,cl=False):
        q=pts+([pts[0]] if cl else [])
        for a,b in zip(q,q[1:]):s.rod((x+a[0],y+a[1],z),(x+b[0],y+b[1],z),r,flat(c),emi=1.12,cast=False)
    s.box(x-1.35,y-1.1,ZW,x+1.35,y+1.25,ZW+.06,flat('3E2F78'))
    ln([(-.75,.35),(-.85,1.0),(-.4,.68),(.4,.68),(.85,1.0),(.75,.35),(.78,-.2),(.5,-.6),(-.5,-.6),(-.78,-.2)],c1,True)
    for a in(-1,1):
        ln([(a*.42,.12),(a*.30,.24),(a*.18,.12)],c2);ln([(a*.62,-.14),(a*1.12,-.04)],c2);ln([(a*.62,-.26),(a*1.12,-.34)],c2)
    ln([(-.2,-.26),(-.1,-.36),(0,-.22),(.1,-.36),(.2,-.26)],'FFE27A')
def room(s):
    wl=tex(32,32,lambda x,y:rgb('9A8CDC') if (x//8)%2 else rgb('9082D2'));lo=tex(16,16,lambda x,y:rgb('7766BA')*(.86 if x%8==7 or y%16==15 else 1.08 if x%8==0 else 1));FLR=tex(32,32,lambda x,y:rgb('7A5C9C')*(1.0 if (x//16+y//16)%2 else .86))
    for x in range(-WX,WX,4):
        for z0,z1 in((ZW,-3),(-3,0),(0,3),(3,6)):s.poly([(x,FY,z0),(x+4,FY,z0),(x+4,FY,z1),(x,FY,z1)],[(x*16,z0*16),((x+4)*16,z0*16),((x+4)*16,z1*16),(x*16,z1*16)],FLR,(0,1,0),cast=False)
    quadw(s,-WX,WX,FY,.5,lo);xs=[-WX]+[v for w in WIN for v in w[:2]]+[WX]
    for i in range(0,len(xs),2):quadw(s,xs[i],xs[i+1],.5,7,wl)
    for x0,x1,y0,y1 in WIN:quadw(s,x0,x1,.5,y0,wl);quadw(s,x0,x1,y1,7,wl)
    for x in range(-WX,WX,4):s.box(x,.44,ZW,x+4,.62,ZW+.12,flat('F2B45A'),skip='nb')
    fr=flat('F6EEF8');cu=tex(8,16,lambda x,y:rgb('F2688A')*(1.05 if x%4<2 else .9))
    for (x0,x1,y0,y1),sd,mo in zip(WIN,(3,8),(0,1)):
        s.poly([(x0,y1,ZW-.12),(x1,y1,ZW-.12),(x1,y0,ZW-.12),(x0,y0,ZW-.12)],[(0,0),(48,0),(48,40),(0,40)],night(sd,mo),(0,0,1),emi=1.0,cast=False);m=(x0+x1)/2
        for b in((x0-.12,y0-.12,x0+.04,y1+.12),(x1-.04,y0-.12,x1+.12,y1+.12),(x0,y1-.04,x1,y1+.12),(x0-.2,y0-.18,x1+.2,y0+.04),(m-.04,y0,m+.04,y1),(x0,(y0+y1)/2-.04,x1,(y0+y1)/2+.04)):s.box(b[0],b[1],ZW-.05,b[2],b[3],ZW+.12,fr)
        for sx,xx in((-1,x0),(1,x1)):
            for k in range(4):s.box(min(xx,xx-sx*(.62-.13*k)),y1-.15-.6*(k+1)*.9,ZW+.13,max(xx,xx-sx*(.62-.13*k)),y1+.15-.6*k*.9,ZW+.2,cu)
        s.box(x0-.25,y1+.1,ZW+.1,x1+.25,y1+.2,ZW+.24,flat('F2B45A'))
    p=wire()
    for a,b in zip(p,p[1:]):s.rod(a,b,.018,flat('3A2F63'),cast=False)
    s.box(-1.75,2.35,ZW,1.75,2.47,ZW+.5,WOODL)
    for x,c in((-1.35,'FF9CC0'),(-.45,'9FE3C4'),(.45,'FFD56B'),(1.35,'9CC8FF')):s.frus(.2,.2,2.47,2.95,flat(c),flat(c),n=10,o=(x,0,ZW+.26));s.frus(.23,.23,2.95,3.04,flat('F6EEF8'),flat('FFFFFF'),n=10,o=(x,0,ZW+.26))
    neon(s,-9.2,2.1);plant(s,-6.6,-5.4,1.25,3);plant(s,6.7,-5.5,1.1,5)
    for x,c,sd in((-9.4,'FFB3CE',1),(9.4,'A9D8F0',2)):cafe_table(s,x,-3.6,c,sd);chair(s,x-1.6,-3.7,math.pi/2,'B07FD6');chair(s,x+1.6,-3.6,-math.pi/2,'B07FD6')
    s.box(7.9,FY,ZW,11.6,.0,ZW+1.0,tex(32,16,lambda x,y:rgb('5E4A9E')*(.84 if x%16==15 or y==15 else 1.08 if x%16==0 or y==0 else 1)),top=flat('F2B45A'))        # буфет с чашками
    s.box(7.9,1.35,ZW,11.6,1.47,ZW+.6,WOODL)
    for i,c in enumerate(('FFFFFF','FF9CC0','9FE3C4','FFE27A','FFFFFF')):
        x=8.3+i*.7;s.frus(.15,.21,1.47,1.74,flat(c),flat('F1EAF6'),n=10,o=(x,0,ZW+.3));s.frus(.15,.21,0,.27,flat(('FFE27A','FFFFFF','9CC8FF','FF9CC0','9FE3C4')[i]),flat('F1EAF6'),n=10,o=(x,0,ZW+.55))
def table(s):
    cl=tex(16,16,lambda x,y:rgb('FFFFFF') if (x//8+y//8)%2==0 and x//8==0 else rgb('F6C2D0') if (x//8+y//8)%2==0 else rgb('FBE2EA'))
    s.box(-TX,-.12,TZ0,TX,0,TZ1,cl,k=16,skip='b')
    hem=tex(16,16,lambda x,y:None if y>=13+[0,1,2,2,2,2,1,0][x%8] else rgb('F2A0B8') if y>=11 else (rgb('FFFFFF') if (x//8+y//8)%2 else rgb('FBE2EA')))
    for i in range(4):
        a,b=-TX+i*TX/2,-TX+(i+1)*TX/2;e0=.01 if i==0 else 0;e1=.01 if i==3 else 0;s.poly([(a-e0,-.02,TZ1+.03),(b+e1,-.02,TZ1+.03),(b+e1,-1,TZ1+.06),(a-e0,-1,TZ1+.06)],[((a+TX)*16,0),((b+TX)*16,0),((b+TX)*16,16),((a+TX)*16,16)],hem,(0,0,1),two=True)
    for sx in(-1,1):s.poly([(sx*TX*1.002,-.02,TZ0),(sx*TX*1.002,-.02,TZ1),(sx*(TX+.05),-1,TZ1),(sx*(TX+.05),-1,TZ0)],[(0,0),(80,0),(80,16),(0,16)],hem,(sx,0,0),two=True)
    wd=flat('5A3F7A')
    for sx in(-1,1):
        for z in(TZ0+.35,TZ1-.35):s.box(sx*(TX-.4)-.13,FY,z-.13,sx*(TX-.4)+.13,-.1,z+.13,wd)
def bulbs(s,k,cx=0):
    for i,p in enumerate(wire()):
        if 0<i<NBULB and i%4==k:s.ball(.10,flat(BULB[k]),n=7,m=4,o=(p[0],p[1]-.13,p[2]),emi=1.08,cast=False)
def static(s):room(s);table(s)
# ---------------------------------------------------------------- сладости: начало координат — на тарелке
def pretzel(s,k=1):
    c=flat('C9793F');h=flat('EDB274');P=[(-.19,.27),(-.10,.14),(.0,.0),(.13,-.15),(.26,-.25),(.38,-.20),(.43,-.03),(.36,.15),(.20,.28),(0,.32),(-.20,.28),(-.36,.15),(-.43,-.03),(-.38,-.20),(-.26,-.25),(-.13,-.15),(.0,.0),(.10,.14),(.19,.27)]
    Y=[.20,.15,.10]+[.09]*13+[.20,.21,.21]
    for i in range(len(P)-1):
        a,b=P[i],P[i+1];d=np.array([b[0]-a[0],0,b[1]-a[1]]);d=d/np.linalg.norm(d)*.02;p=np.array([a[0]*k,Y[i]*k,a[1]*k]);q=np.array([b[0]*k,Y[i+1]*k,b[1]*k]);s.rod(p-d,q+d,.062*k,c,up=(0,1,.01));s.box(-.034*k,.058*k,-.034*k,.034*k,.07*k,.034*k,h,o=(p+q)/2,M=ry(math.atan2(d[0],d[2])))
    r=random.Random(2)
    for i in range(3,16):a=P[i];s.box(-.02*k,(Y[i]+.055)*k,-.02*k,.02*k,(Y[i]+.095)*k,.02*k,flat('FFFFFF'),o=(a[0]*k+r.uniform(-.03,.03)*k,0,a[1]*k+r.uniform(-.03,.03)*k))
def croissant(s,k=1):
    for i in range(9):
        t=(i-4)/4;a=t*1.25;r=(.19-.115*abs(t)**1.3)*k;x=.40*math.sin(a)*k;z=(.30-.40*math.cos(a))*k+.02;c='E39A4A' if i%2 else 'F3BC6E';s.ball(r,flat(c),n=9,m=6,sy=.95,o=(x,r*.9,z),M=ry(-a))
def skewer(s,k=1):
    s.rod((-.46*k,.17*k,.06*k),(.44*k,.17*k,-.06*k),.022*k,WOODL)
    for x,c in((-.26,'9FDCA8'),(0,'FFF6EE'),(.26,'FF9CC0')):s.ball(.155*k,speck(c,[-8,6],3,n=6,p=.3),n=10,m=7,o=(x*k,.16*k,-x*.133*k))
def pie(s,k=1):
    cr=tex(4,4,lambda x,y:rgb('E3A55C')*(1.08 if x%4<2 else .92));s.frus(.32*k,.42*k,0,.2*k,cr,flat('C93A56'),n=16,k=26/k);s.frus(.44*k,.40*k,.18*k,.26*k,flat('F0BC78'),None,n=16)
    for q in(-.2,0,.2):s.box(-.36*k*math.cos(q*2),.21*k,(q-.045)*k,.36*k*math.cos(q*2),.265*k,(q+.045)*k,flat('F3C586'));s.box((q-.045)*k,.215*k,-.36*k*math.cos(q*2),(q+.045)*k,.28*k,.36*k*math.cos(q*2),flat('E9B06A'))
    for a,b in((-.1,.1),(.1,-.1),(.1,.1),(-.1,-.1)):s.ball(.05*k,flat('E24A66'),n=6,m=4,o=(a*k,.22*k,b*k))
def lolly(s,k=1):
    s.rod((0,.02*k,.30*k),(0,.18*k,-.06*k),.026*k,flat('FFFFFF'));f=[(x*k,z*k) for x,z in heart(.33,22)];M=rx(.62);s.prism(f,-.055*k,.055*k,flat('E03E62'),speck('FF5C80',[10,-6],3,p=.2),M=M,o=(0,.27*k,-.12*k));s.prism([(x*.55,z*.55) for x,z in f],.055*k,.075*k,flat('FF9CB4'),flat('FFB4C6'),M=M,o=(0,.27*k,-.12*k))
def roll(s,k=1):
    """рулетик: две дольки спиралькой"""
    def sw(c1,c2):
        def f(x,y):
            dx,dy=x-7.5,y-7.5;d=math.hypot(dx,dy);a=math.atan2(dy,dx)/(2*math.pi);return rgb(c1) if (d/3.1+a)%1<.62 else rgb(c2)
        return tex(16,16,f)
    for x,z,a,c in((-.17,.06,.35,'8A5638'),(.18,-.05,-.3,'8A5638')):s.prism(circ(.235*k,16),-.10*k,.10*k,flat(c),sw(c,'FFF3E0'),flat(c),M=ry(a)@rx(math.pi/2-.18),o=(x*k,.235*k,z*k),topuv=(16/(.235*k)/2,8))
    berry(s,(.02*k,0,.30*k),.75*k)
def goldfish(s,k=1):
    M=ry(.35);f=[(x*k,z*k) for x,z in FISH][::-1];s.prism(f,0,.12*k,flat('E0A01E'),speck('FFD23F',[14,-8],3),M=M);s.prism([(x*.8,z*.72) for x,z in f],.12*k,.135*k,flat('FFF1A8'),flat('FFE27A'),M=M);s.box(.2*k,.13*k,-.07*k,.27*k,.155*k,0,flat('6A3A10'),M=M)
    s.prism([(-.09*k+(.085 if i%2==0 else .038)*k*math.sin(-i*math.pi/5),(.085 if i%2==0 else .038)*k*math.cos(-i*math.pi/5)) for i in range(10)],.135*k,.155*k,flat('E89A1E'),flat('FFFFFF'),M=M)
def coffee(s,k=1):
    c=flat('FFFFFF');s.frus(.28*k,.34*k,0,.045*k,flat('9CC8FF'),flat('CDE4FF'),n=18);s.frus(.15*k,.25*k,.045*k,.36*k,tex(12,8,lambda x,y:rgb('FFFFFF') if y<5 else rgb('9CC8FF')),flat('6B3E26'),n=16,k=22/k);s.frus(.255*k,.255*k,.34*k,.375*k,c,None,n=16);s.disc(0,.365*k,0,.21*k,swirl_t('8A5638',16),k=8/(.21*k),cast=True)
    M=ry(-.5);s.box(.22*k,.13*k,-.03*k,.38*k,.18*k,.03*k,c,M=M);s.box(.33*k,.13*k,-.03*k,.385*k,.31*k,.03*k,c,M=M);s.box(.22*k,.27*k,-.03*k,.38*k,.315*k,.03*k,c,M=M)
    s.prism([(x*.3*k,z*.3*k) for x,z in heart(.4,14)],.366*k,.374*k,flat('FFF3DC'),flat('FFF3DC'))
def bellp(s,k=1):
    g=lambda f:flat(np.minimum(255,rgb('F2C24E')*f));s.frus(.34*k,.32*k,0,.07*k,flat('7A4A6A'),flat('8E5A7C'),n=16)
    A=np.linspace(0,math.pi/2,6)
    for i in range(5):a,b=A[i],A[i+1];s.frus(.28*k*math.cos(a),.28*k*math.cos(b),.08*k+.24*k*math.sin(a),.08*k+.24*k*math.sin(b),g((.9,1.02,1.1,1.14,1.16)[i]),None,n=16)
    s.frus(.05*k,.05*k,.31*k,.37*k,g(1.1),None,n=8);s.ball(.065*k,flat('FF6E8C'),n=8,m=5,o=(0,.41*k,0));s.frus(.31*k,.31*k,.07*k,.10*k,g(.95),None,n=16)
DISH=[('cup',lambda s:cupcake(s,(0,0,0),k=.95)),('don',lambda s:donut(s,(0,0,0),k=1.12,c='B48CF0')),('mac',lambda s:macarons(s,(0,0,0),k=.95)),('pud',lambda s:pudding(s,(0,0,0),k=1.05)),
 ('fish',lambda s:fishc(s,(0,0,0),k=1.05,a=.35)),('sli',lambda s:slicec(s,(0,0,0),k=1.0,a=.5)),('sun',lambda s:sundae(s,(0,0,0),k=1.0)),('tar',lambda s:tart(s,(0,0,0),k=1.1)),
 ('pre',lambda s:pretzel(s,1.12)),('cro',lambda s:croissant(s,1.05)),('ske',lambda s:skewer(s,1.02)),('pie',lambda s:pie(s,1.0)),('lol',lambda s:lolly(s,1.05)),('rol',lambda s:roll(s,1.05)),
 ('cup2',lambda s:cupcake(s,(0,0,0),'9FE3C4',.95)),('don2',lambda s:donut(s,(0,0,0),k=1.12,c='8A5038')),('sli2',lambda s:slicec(s,(0,0,0),k=1.0,a=.5,c='choc')),('mac2',lambda s:macarons2(s,.95)),
 ('gold',lambda s:goldfish(s,1.1)),('cof',lambda s:coffee(s,1.12)),('bell',lambda s:bellp(s,1.12))]
def macarons2(s,k=1):
    for (a,b,y),c in zip(((-.17,.09,0),(.17,.09,0),(0,-.17,0),(0,.01,.2)),('B9824E','D9A66C','7A4A32','FFF0D8')):macaron(s,(a*k,y*k,b*k),c,1.05*k)
# ---------------------------------------------------------------- крышка: k=.98, начало координат — центр ободка
def deco_l(s):
    """свечи на подносе: украшает стол, пока крышек мало"""
    s.frus(.62,.70,0,.05,flat('E8ECF6'),flat('F6F2FA'),n=20);s.frus(.52,.52,.05,.055,flat('D9CBE6'),flat('E6DCF0'),n=20)
    for x,z,c,k in((-.20,.10,'FF9CC0',2.1),(.22,.16,'9FE3C4',1.55),(.05,-.22,'FFE27A',2.7)):s.frus(.12,.10,.05,.11,flat('F2C24E'),flat('FFD98A'),n=10,o=(x,0,z));candle(s,(x,.10,z),c,k)
def deco_r(s):
    """ваза с тюльпанами"""
    v=tex(16,16,lambda x,y:rgb('FFFFFF') if y in(5,6) else rgb('8FB8F4')*(1.08 if x%8==1 else .95 if x%8==6 else 1))
    for a,b,c,d in((.20,.30,0,.10),(.30,.34,.10,.34),(.34,.18,.34,.58),(.18,.24,.58,.72)):s.frus(a,b,c,d,v,None,n=14,k=18)
    s.disc(0,.70,0,.20,flat('4A5A88'),n=14,cast=True);r=random.Random(4);g=flat('5DAE6A')
    for i,c in enumerate(('FF6E94','FFD23F','FF9CC0','FFFFFF','F2566B','B48CF0')):
        a=i/6*6.283+.3;l=r.uniform(.16,.34);h=r.uniform(1.12,1.42);p=np.array([math.cos(a)*l,h,math.sin(a)*l]);s.rod((math.cos(a)*.08,.66,math.sin(a)*.08),p,.018,g);cc=rgb(c)
        s.frus(.055,.115,0,.10,flat(cc*.92),None,n=8,o=p);s.frus(.115,.085,.10,.24,flat(cc),flat(cc*.7),n=8,o=p)
        for q in range(4):t=q/4*6.283;s.frus(.045,.004,.22,.30,flat(np.minimum(255,cc*1.06)),None,n=5,o=p+[.062*math.cos(t),0,.062*math.sin(t)])
    for i in range(5):
        a=i/5*6.283+.7;M=ry(a)@rx(-.75);s.poly(s.tf([(-.03,0,0),(.03,0,0),(.08,.30,0),(0,.62,0),(-.08,.30,0)],M,(0,.66,0)),[(0,0)]*5,g,M@np.array([0,0,1.]),two=True)
def plate0(s):plate(s,(0,0,0),1)
# ---------------------------------------------------------------- котики
MA=dict(pos=(0,-1.02,-3.2),yaw=math.pi,scale=2.9/32);TP=dict(pos=(-4.78,-1.02,.50),yaw=math.pi+.9,scale=2.5/32)
BOD=['body','leg_l','leg_r','tail','tail_tip'];HED=['head','ear_l','ear_r']
def matre(s,only,face=0):
    pt=s.cat(MA['pos'],scale=MA['scale'],yaw=MA['yaw'],T=eyes(CATS['tuxedo'],face,'F2F0E8'),hide=('lids','parcel','scooter','cap','bag'),rot={'arm_l':(-.95,0,.5),'arm_r':(-.95,0,-.5),'head':(.12,0,.05)},only=only)
    if 'head' in only:hat(s,pt)
    if 'body' in only:
        M,t=pt['body']
        for sx in(-1,1):s.box(min(0,sx*2.6),-9.6,-3.9,max(0,sx*2.6),-7.6,-3.0,flat('F2566B'),M=M@rz(sx*.12),o=t,k=1)
        s.box(-.7,-9.4,-4.1,.7,-7.8,-3.0,flat('FF8296'),M=M,o=t,k=1)
    return pt
def masked(face=0):
    """кот в чёрной маске: 0 хитрый, 1 моргает, 2 хихикает, 3 испугался"""
    T=CATS['grey'].copy();mk=rgb('4A3F78');ey=[(x,y) for x in(76,77,82,83) for y in(13,14,15)]
    for u0,u1 in((74,86),(64,74),(86,108)):
        for y in range(12,17):
            for x in range(u0,u1):
                if not(u0==74 and y>=16 and 77<x<83):T[y,x,:3]=mk
    dk,yl=rgb('1E1730'),rgb('FFE27A')
    if face==0:
        for x,y in ey:T[y,x,:3]=yl if y<15 and x in(76,82) else dk
        for x,y in((76,13),(82,13)):T[y,x,:3]=255
    elif face==1:
        for x,y in((76,15),(77,15),(82,15),(83,15)):T[y,x,:3]=yl
    elif face==2:
        for x,y in((75,15),(76,14),(77,14),(78,15),(81,15),(82,14),(83,14),(84,15)):T[y,x,:3]=yl
    else:
        for x in(75,76,77,82,83,84):
            for y in(12,13,14,15):T[y,x,:3]=255
        for x in(76,83):
            for y in(13,14):T[y,x,:3]=dk
    return T
def thief(s,only,face=0):return s.cat(TP['pos'],scale=TP['scale'],yaw=TP['yaw'],T=masked(face),hide=('lids','parcel','scooter','cap','bag'),rot={'arm_r':(-.45,0,0),'arm_l':(-.1,0,0),'head':(.15,-.25,.12)},only=only)
