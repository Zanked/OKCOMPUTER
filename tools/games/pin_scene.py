"""«Мурбол»: стол, поле трёх видов, грибки-котики, обжора, аквариум, горка, лапы, шарик и зал вокруг."""
from loafs import *
from pin_layout import *
K=16;px=lambda x:int(round((x-X0)*K));pz=lambda z:int(round((z-Z0)*K));FW,FH=int((X1-X0)*K),int((Z1-Z0)*K)
def fish3(s,x,y,z,yaw=0,k=1,c='FFD23F',d='F29A1F',emi=0):
    for b,q in(((-.24,-.12,-.05,.14,.12,.05),c),((-.16,-.17,-.05,.06,.17,.05),c),((.14,-.05,-.05,.2,.05,.05),d),((.2,-.17,-.05,.28,.17,.05),d),((-.2,.0,-.06,-.14,.06,.06),'4A2A10')):s.box(*[v*k for v in b],flat(q),M=ry(yaw),o=(x,y,z),emi=emi)
# ---------------------------------------------------------------- рисунок поля
def field(kind):
    P=Px(FW,FH);r=random.Random(kind+4)
    def bl(x,y,c,a):
        if 0<=x<FW and 0<=y<FH:q=P.im.getpixel((x,y));P.im.putpixel((x,y),tuple(int(q[i]*(1-a)+rgb(c)[i]*a) for i in range(3))+(255,))
    A,B=(('2A2A78','146A94'),('1A1448','4A2C8C'),('43163A','9A3A30'))[kind]
    for y in range(FH):P.r(0,y,FW,1,np.round(mix(A,B,(y/FH)**1.2)/4)*4)
    if kind==0:                                                              # волны-чешуйки
        for j,y in enumerate(range(0,FH+20,10)):
            for x in range(-10+(j%2)*10,FW+20,20):
                for R_,c in((9,20),(6,14),(3,18)):
                    seen=set()
                    for a in range(0,181,6):seen.add((int(round(x+R_*math.cos(math.radians(a)))),int(round(y-R_*math.sin(math.radians(a))))))
                    for q in seen:bl(*q,'FFFFFF',c/255)
    elif kind==1:                                                            # космос: туманность, звёзды, созвездия
        for _ in range(26):
            cx,cy,R_=r.uniform(0,FW),r.uniform(0,FH),r.uniform(14,40);c=r.choice(('7A3CC8','3C6CE0','C848A8'))
            for y in range(int(cy-R_),int(cy+R_)):
                for x in range(int(cx-R_),int(cx+R_)):
                    d=math.hypot(x-cx,y-cy)/R_
                    if d<1 and (x+y)%2==0:bl(x,y,c,.16*(1-d))
        for _ in range(260):bl(r.randrange(FW),r.randrange(FH),r.choice(('FFFFFF','CFE0FF','FFE9B0')),r.uniform(.3,.9))
        for _ in range(26):
            x,y=r.randrange(4,FW-4),r.randrange(4,FH-4)
            for a,b in((0,0),(1,0),(-1,0),(0,1),(0,-1)):bl(x+a,y+b,'FFFFFF',.8 if a==b else .45)
        for _ in range(9):
            q=[(r.uniform(10,FW-10),r.uniform(20,FH-20))]
            for _ in range(3):a=r.uniform(0,6.28);q.append((q[-1][0]+22*math.cos(a),q[-1][1]+22*math.sin(a)))
            for (x0,y0),(x1,y1) in zip(q,q[1:]):
                for t in range(0,24,2):bl(int(x0+(x1-x0)*t/24),int(y0+(y1-y0)*t/24),'9FB8FF',.45)
                for a in(0,1):
                    for b in(0,1):bl(int(x0)+a,int(y0)+b,'FFFFFF',.8)
    else:                                                                    # вулкан: каменные плитки со светящимися трещинами
        C=[(r.uniform(0,FW),r.uniform(0,FH)) for _ in range(150)];C=np.array(C);yy,xx=np.mgrid[0:FH,0:FW];d=np.sort(np.stack([np.hypot(xx-a,(yy-b)) for a,b in C]),0);e=d[1]-d[0];im=np.asarray(P.im).copy().astype(float);cell=np.argmin(np.stack([np.hypot(xx-a,yy-b) for a,b in C]),0);sh=np.array([r.uniform(.88,1.10) for _ in C])[cell]
        im[...,:3]*=sh[...,None]
        for w,c,a in((3.0,'4A1020',.60),(1.3,'E0602A',.60),(.5,'FFB85A',.65)):m=e<w;im[m,:3]=im[m,:3]*(1-a)+rgb(c)*a
        P.im=Image.fromarray(np.clip(im,0,255).astype('uint8'),'RGBA');P.d=ImageDraw.Draw(P.im)
    def disc(x,z,R_,c):a,b=px(x),pz(z);q=R_*K;P.d.ellipse((a-q,b-q,a+q,b+q),fill=P.c(c))
    Z=(('3A2A86','5A3AB0','7A54D8'),('24407C','2E62B0','4A8CE0'),('6A1E3A','A03044','D85A4A'))[kind];M_=(('0E1C50','16225E'),('120C34','20164E'),('2E0C20','4A1428'))[kind]
    for x,z in BUMP:disc(x,z,1.42,Z[0]);disc(x,z,1.30,Z[1]);disc(x,z,1.08,Z[2])
    disc(*MOON,1.92,M_[0]);disc(*MOON,1.80,'FFD23F');disc(*MOON,1.70,M_[1]);disc(*MOON,1.02,'FFE9A8');disc(*MOON,.94,'FFF6D8')
    a,b=px(MOON[0]),pz(MOON[1])
    for sg in(-1,1):P.d.polygon([(a+sg*5,b-13),(a+sg*14,b-19),(a+sg*14,b-6)],fill=P.c('FFF6D8'))
    for sg in(-1,1):P.r(a+sg*6-1,b-4,3,5,'3A2A5C').p(a+sg*6-1,b-4,'FFFFFF');P.r(a+sg*10-1,b+3,3,2,'FFB0C0')
    P.r(a-1,b+1,3,2,'E8607E').p(a-4,b+4,'3A2A5C').r(a-3,b+5,2,1,'3A2A5C').r(a-1,b+4,3,1,'3A2A5C').p(a,b+3,'3A2A5C').r(a+2,b+5,2,1,'3A2A5C').p(a+4,b+4,'3A2A5C')
    for x,z in LAMPS:disc(x,z,.29,'0E1640')                                   # гнёзда для огней
    for x,z in LANES:disc(x,z,.29,'0E1640')
    for x,z in FISH:disc(x,z+.62,.22,'0E1640')
    for i in range(4):x,z=px(5.41),pz(-1.2-1.5*i);P.d.polygon([(x,z-6),(x+5,z+1),(x-5,z+1)],fill=P.c('8CF2A4'));P.r(x-1,z+1,3,6,'8CF2A4')
    for (x,z),c in(((-5.0,-8.2),'FFD23F'),((-5.0,-9.0),'FFB43C')):x,z=px(x),pz(z);P.d.polygon([(x,z-6),(x+6,z+2),(x-6,z+2)],fill=P.c(c))
    return P.t()
def fieldmesh(s,k):s.poly([(X0,0,Z0),(X1,0,Z0),(X1,0,Z1),(X0,0,Z1)],[(0,0),(FW,0),(FW,FH),(0,FH)],field(k),(0,1,0))
# ---------------------------------------------------------------- стенки
def wall(s,pts,h,c,top,side=.16,y0=0,neon=None,body=True):
    pts=[V3(p[0],0,p[1]) for p in pts];N=[]
    for i in range(len(pts)):a=pts[max(0,i-1)];b=pts[min(len(pts)-1,i+1)];d=b-a;d/=np.linalg.norm(d);N.append(V3(-d[2],0,d[0]))
    for i in range(len(pts)-1):
        a,b,n0,n1=pts[i],pts[i+1],N[i]*side,N[i+1]*side;u=V3(0,h,0);o=V3(0,y0,0)
        if body:
            for sg in(-1,1):s.poly([a+sg*n0+u+o,b+sg*n1+u+o,b+sg*n1+o,a+sg*n0+o],[(0,0)]*4,flat(c),sg*(n0+n1),two=True)
            s.poly([a-n0+u+o,b-n1+u+o,b+n1+u+o,a+n0+u+o],[(0,0)]*4,flat(top),(0,1,0),two=True)
        if neon:s.rod(a+u+o+V3(0,.03,0),b+u+o+V3(0,.03,0),.07,flat(neon),emi=1.3,cast=False)
def walls(s):
    wall(s,OUTER,.75,'5A4AA0','B8A8F8',.12);wall(s,LANE,.6,'5A4AA0','B8A8F8',.09);wall(s,GATE2,.5,'8890C0','E8ECFF',.05);wall(s,GATE,.42,'8890C0','E8ECFF',.05)
    for p in(GATE[0],GATE2[1]):s.frus(.12,.12,0,.62,flat('F4F8FF'),flat('FFFFFF'),n=8,o=(p[0],0,p[1]))
def neon(s,which):
    if which==0:wall(s,OUTER,.75,'','',.12,neon='FFFFFF',body=False)
    else:wall(s,LANE,.6,'','',.09,neon='FFFFFF',body=False)
stt=tex(24,24,lambda x,y:rgb('FFE27A') if (x,y) in((5,5),(4,5),(6,5),(5,4),(5,6),(17,15),(16,15),(18,15),(17,14),(17,16)) else rgb('4A2F9C')*(1.05 if (x+y)%7==0 else 1))
def corners(s):
    for a,b in zip(ARC,ARC[1:]):c0=(X0-.1 if a[0]<0 else X1+.1);s.poly([(a[0],.74,a[1]),(b[0],.74,b[1]),(b[0],.74,Z0-.2),(a[0],.74,Z0-.2)],[(a[0]*8,a[1]*8),(b[0]*8,b[1]*8),(b[0]*8,Z0*8),(a[0]*8,Z0*8)],stt,(0,1,0),two=True)
def cabinet(s):
    """борта: светлые, цвет задаёт игра"""
    WD=tex(16,16,lambda x,y:rgb('D8D0E0')*(1.06 if y%8<4 else .97));T_=flat('FFFFFF')
    for sg in(-1,1):s.box(min(sg*6.0,sg*6.85),-3,Z0-.2,max(sg*6.0,sg*6.85),1.0,Z1+.9,WD,top=T_,k=4)
    s.box(-6.85,-3,Z0-.9,6.85,1.6,Z0-.1,WD,top=T_,k=4);s.box(-6.85,-5,Z1,6.85,1.0,Z1+.9,WD,top=T_,k=4)
def trim(s):
    for sg in(-1,1):s.box(min(sg*6.05,sg*6.25),.98,Z0-.2,max(sg*6.05,sg*6.25),1.08,Z1+.9,flat('F4E9FF'))
    s.box(-6.0,.98,Z1+.02,6.0,1.08,Z1+.2,flat('F4E9FF'));AP=flat('32246E')
    for sg in(-1,1):s.poly([(CX+sg*.95,.5,2.4),(CX+sg*5.35,.5,2.4),(CX+sg*5.35,.5,.95)],[(0,0)]*3,AP,(0,1,0),two=True);s.poly([(CX+sg*.95,.5,2.4),(CX+sg*5.35,.5,.95),(CX+sg*5.35,0,.95),(CX+sg*.95,0,2.4)],[(0,0)]*4,flat('24195A'),(-sg*.3,0,-1),two=True)
    s.poly([(CX-1.0,.02,2.4),(CX+1.0,.02,2.4),(CX+1.3,.02,1.4),(CX-1.3,.02,1.4)],[(0,0)]*4,flat('0A0F30'),(0,1,0),two=True)
def guides(s):
    for sg in(-1,1):
        wall(s,[G(sg,p) for p in GUIDE],.42,'D8E0F4','FFFFFF',.06);A,B,C_=[G(sg,p) for p in(SA,SB,SC)];cen=((A[0]+B[0]+C_[0])/3,(A[1]+B[1]+C_[1])/3);tr_=[A,B,C_] if sg<0 else [C_,B,A]
        s.prism(tr_,0,.40,flat('FF5CA8'),flat('FF8AC4'),k=8);q=[(cen[0]+(p[0]-cen[0])*.62,cen[1]+(p[1]-cen[1])*.62) for p in tr_];s.prism(q,.40,.46,flat('FFD23F'),flat('FFE27A'))
        for p in(A,B,C_):s.frus(.15,.15,0,.55,flat('FFFFFF'),flat('FF5A6E'),n=8,o=(p[0],0,p[1]))
    for q in NOSE:c=(5.95 if q[0][0]>0 else -5.95) if q[0][0]<0 else LX;s.prism(q if q[1][0]<q[0][0] else q[::-1],0,.36,flat('FF5CA8'),flat('FF8AC4'),k=8);s.frus(.13,.13,0,.48,flat('FFFFFF'),flat('FF5A6E'),n=8,o=(q[1][0],0,q[1][1]))
def rubber(s,sg,out):
    """резинка рогатки: спокойная и растянутая ударом"""
    A,C_=G(sg,SA),G(sg,SC);m=((A[0]+C_[0])/2,(A[1]+C_[1])/2);dx,dz=C_[0]-A[0],C_[1]-A[1];l=math.hypot(dx,dz);n=(dz/l*sg,-dx/l*sg);n=(n[0],n[1]) if n[0]*(-sg)>0 else (-n[0],-n[1]);o=.14
    P=[(A[0]+n[0]*o,A[1]+n[1]*o),(m[0]+n[0]*(o+out),m[1]+n[1]*(o+out)),(C_[0]+n[0]*o,C_[1]+n[1]*o)]
    for a,b in zip(P,P[1:]):s.rod((a[0],.3,a[1]),(b[0],.3,b[1]),.06,flat('FFFFFF'),emi=1.3,cast=False)
# ---------------------------------------------------------------- лапа-флиппер: от оси вправо
def paw(s,co):
    c=COATS[co];F=fur(c['a']);L=1.72;o=V3(0,.12,0)
    def seg(x0,x1,r0,r1,y,cc,f=None):
        n=10;P0=[(x0+r0*math.cos(-t),r0*math.sin(-t)) for t in np.linspace(math.pi/2,3*math.pi/2,n)];P1=[(x1+r1*math.cos(-t),r1*math.sin(-t)) for t in np.linspace(-math.pi/2,math.pi/2,n)];pts=P0+P1
        s.prism(pts,y,y+.46,flat(cc) if f is None else f,flat(cc),o=o,k=12);pts2=[((p[0]-(x0+x1)/2)*.90+(x0+x1)/2,p[1]*.80) for p in pts];s.prism(pts,y+.46,y+.58,flat(cc) if f is None else f,flat(lt(cc,.10)),pts1=pts2,o=o,k=12)
    seg(0,L*.62,.44,.36,0,c['a'],F);seg(L*.66,L*.92,.38,.40,-.005,c['w'])
    for q in(-1,0,1):s.ball(.155,flat(c['w']),n=8,m=5,o=o+V3(L*.92+.30,.30,q*.25))
    for q in(.30,.62):s.box(L*q-.06,.0,-.42,L*q+.06,.592,.42,flat(c['b']),o=o)
    s.frus(.20,.20,.55,.68,flat('FFD23F'),flat('FFE27A'),n=10,o=o)
# ---------------------------------------------------------------- грибок
def bumpbase(s,c,on=1.3):s.frus(.98,.98,0,.12,flat('FFFFFF'),flat('FFFFFF'),n=18);s.frus(.72,.72,.12,.45,flat(c),None,n=18,emi=on);s.frus(.94,.94,.45,.62,flat('F4E9FF'),flat(lt(c,.2)),n=18)
def bumphead(s,co,look):chead(s,rx(-.62),(0,1.06-.62,.02),co,1.42,look)
# ---------------------------------------------------------------- обжора
def glutbase(s):s.prism(sup_(2.0,1.15,22,.6),0,.5,flat('4A2F9C'),flat('6A48C8'));s.prism([(-1.9,-.5),(1.9,-.5),(0,-1.6)][::1],0,.5,flat('4A2F9C'),flat('6A48C8'),two=True)
from loafs import sup as sup_
Mh=rx(-.50)
def glut(s,open_):
    """голова; o — её середина"""
    chead(s,Mh,(0,0,0),'ginger',2.75,'open' if open_ else 'happy')
    if not open_:return
    mo=Mh@V3(0,-.62,.96)
    for r,c,d,e in((.66,'6A2A3A',0,1),(.54,'2A0F1E',.02,1)):s.poly([mo+Mh@V3(q[0],q[1]*.82,d) for q in sup_(r,r,18,.8)],[(0,0)]*18,flat(c),Mh@V3(0,0,1),emi=e,two=True,cast=False)
    s.poly([mo+Mh@V3(q[0],q[1]*.45-.24,.03) for q in sup_(.34,.34,12,.9)],[(0,0)]*12,flat('FF7A9C'),Mh@V3(0,0,1),emi=1,two=True,cast=False)
    for sg in(-1,1):s.poly([mo+Mh@V3(sg*.36+a,.46+b,.035) for a,b in((-.10,0),(.10,0),(0,-.22))],[(0,0)]*3,flat('FFFFFF'),Mh@V3(0,0,1),emi=1,two=True,cast=False)
# ---------------------------------------------------------------- рыбки-мишени
FC_=('FF8A3C','FF5A8C','FFB52E','3EA6F2')
def slot(s):s.box(-.36,0,-.10,.36,.07,.10,flat('0E1640'))
def target(s,i):
    t=Px(12,12,'FFF6E4');t.art(1,3,['..####...#','.######.##','#k#######.','.######.##','..####...#'],{'#':FC_[i],'k':'2A1F48'});t.r(0,0,12,1,'FFFFFF').r(0,11,12,1,'D8C8B8');s.box(-.34,0,-.07,.34,.80,.07,flat('F0E0D0'),front=t.t(),fit=True,M=rx(-.25),o=(0,.05,0))
# ---------------------------------------------------------------- аквариум
def bowlbase(s):s.frus(.88,.74,0,.35,flat('FFD23F'),flat('E0962A'),n=16)
def glass(s):
    o=V3(0,1.18,0);s.ball(.94,flat('3E9CF2'),n=18,m=9,y0=-.95,y1=.30,o=o,a=.50,emi=1.0,cast=False);s.ball(1.02,flat('CFF4FF'),n=18,m=10,y0=-.98,y1=.72,o=o,a=.22,emi=1.1,cast=False);s.disc(0,o[1]+.29,0,.90,flat('9CE4FF'),n=18,a=.55,emi=1.1);s.frus(.71,.77,.74,.86,flat('FFFFFF'),None,n=18,o=o,two=True)
def bowlfish(s):fish3(s,-.1,0,.42,.2,1.8,emi=1.1);fish3(s,.25,-.4,-.38,3.0,1.3,'FF8A5C','E0603C',emi=1.1)
# ---------------------------------------------------------------- горка
NR=len(RAMP)
def ramprails(s):
    P=[V3(*p) for p in RAMP];st=2
    for i in range(0,NR-1,st):
        j=min(NR-1,i+st)
        for sg in(-1,1):a,b=side(i,sg*RAMP_W),side(j,sg*RAMP_W);s.rod((a[0],P[i][1]+.16,a[1]),(b[0],P[j][1]+.16,b[1]),.055,flat('F4F8FF'))
    for i in range(14,NR-2,10):
        for sg in(-1,1):
            q=side(i,sg*RAMP_W)
            if P[i][1]>.7:s.rod((q[0],0,q[1]),(q[0],P[i][1]+.1,q[1]),.045,flat('B8C0E0'))
def rampfloor(s):
    for i in range(0,NR-1,2):
        j=min(NR-1,i+2);a,b,c,d=side(i,-RAMP_W),side(j,-RAMP_W),side(j,RAMP_W),side(i,RAMP_W);y0,y1=RAMP[i][1]+.02,RAMP[j][1]+.02;s.poly([(a[0],y0,a[1]),(b[0],y1,b[1]),(c[0],y1,c[1]),(d[0],y0,d[1])],[(0,0)]*4,flat('7CE4FF'),(0,1,0),emi=1.05,a=.42,two=True,cast=False)
def chevron(s):
    """жёлтая галочка на горке, остриём к −z"""
    for sg in(-1,1):s.poly([V3(sg*.40,0,.12),V3(0,0,-.16),V3(0,0,-.32),V3(sg*.40,0,-.04)],[(0,0)]*4,flat('FFFFFF'),(0,1,0),emi=1.4,two=True,cast=False)
# ---------------------------------------------------------------- шарик и мелочи
def ball(s,r=R):
    n,m=18,12;ld=V3(-.30,.72,.62);ld/=np.linalg.norm(ld);vw=V3(0,.82,.57);P=lambda i,j:V3(math.cos(-math.pi/2+math.pi*j/m)*math.cos(2*math.pi*i/n),math.sin(-math.pi/2+math.pi*j/m),math.cos(-math.pi/2+math.pi*j/m)*math.sin(2*math.pi*i/n))
    for i in range(n):
        for j in range(3,m):
            q=[P(i,j),P(i+1,j),P(i+1,j+1),P(i,j+1)];nn=sum(q)/4;nn/=np.linalg.norm(nn);e=float(nn@vw);l=float(nn@ld);c=mix('3E4A80','A8B6E0',max(0,min(1,(e-.1)/.75)));c=mix(c,'F2F6FF',max(0,min(1,(l-.62)/.3)));c=rgb('FFFFFF') if l>.955 else c
            if .28<e<.42:c=mix(c,'FF8AC4',.45)
            s.poly([v*r for v in q],[(0,0)]*4,flat(np.round(c/6)*6),nn,emi=1.0,two=True)
def disc1(s,c,a,n=12):s.disc(0,0,0,1,flat(c),n=n,a=a,emi=1.0)
def lampon(s):s.disc(0,.02,0,.24,flat('FFFFFF'),n=12,emi=1.3);
def lampdot(s):s.disc(0,.028,-.05,.11,flat('FFFFFF'),n=10,emi=1.4)
def coil(s):s.frus(.26,.26,0,.07,flat('D8E0F4'),flat('F4F8FF'),n=10,M=rx(math.pi/2),o=(0,.34,0))
def plunger(s):s.box(-.25,.05,0,.25,.62,.18,flat('FF5A6E'));s.rod((0,.34,.18),(0,.34,1.5),.09,flat('B8C0E0'))
# ---------------------------------------------------------------- зал
def hall(s):
    YF=-11;R_=random.Random(8);s.poly([(-40,YF,-46),(40,YF,-46),(40,YF,16),(-40,YF,16)],[(-160,-184),(160,-184),(160,64),(-160,64)],tex(16,16,lambda x,y:rgb('1C1440')*(1.10 if (x+y)%8==0 else 1)),(0,1,0),cast=False,emi=1)
    for _ in range(150):
        x,z=R_.uniform(-26,26),R_.uniform(-34,10);c=R_.choice(('FF5CA8','5AE0FF','FFD23F','8456E8','3EBE6E'));a=R_.uniform(0,6);M=ry(a);o=V3(x,YF+.03,z);t=R_.randrange(3);c=mix(c,'1C1440',.30)
        if t==0:s.poly([o+M@V3(p,0,q) for p,q in((-.8,-.5),(.8,-.5),(0,.9))],[(0,0)]*3,flat(c),(0,1,0),emi=1,two=True,cast=False)
        elif t==1:s.disc(x,YF+.03,z,.62,flat(c),n=12,emi=1);s.disc(x,YF+.05,z,.36,flat('1C1440'),n=12,emi=1)
        else:
            for i in range(3):s.poly([o+M@V3(i*.9+p,0,q+(i%2)*.5) for p,q in((0,0),(.9,.5 if i%2==0 else -.5),(.9,.8 if i%2==0 else -.2),(0,.3))],[(0,0)]*4,flat(c),(0,1,0),emi=1,two=True,cast=False)
    for a in((-16.6,'2F6FA8','1C4A5C','8CF2A4',((2.0,-9,'FFD23F',1.0),(-1.5,-7,'FF6EB4',1.0),(3.6,-4.4,'5AE0FF',.8),(1.2,-2.0,'FF9A3C',.8))),(16.6,'A8743A','4C1C5C','FF9A3C',((-2.4,-9.4,'5AE0FF',1.0),(1.0,-7.6,'8CF2A4',1.0),(-3.4,-4.9,'FF6EB4',.8),(-1.0,-2.4,'FFD23F',.8)))):cab(s,*a)
def cab(s,x0,c,f,neon_,bs):
    """сосед: корпус, светящееся поле и пара грибочков"""
    o=V3(x0,-.9,.4);B=lambda *a,**k:s.box(*a,o=o,cast=False,**k)
    for sg in(-1,1):B(min(sg*6.0,sg*6.85),-3,-16,max(sg*6.0,sg*6.85),1.0,3.4,flat(dk(c,.9)),top=flat(c))
    B(-6.85,-3,-16.9,6.85,1.5,-16,flat(dk(c,.8)),top=flat(c));B(-6.85,-5,2.6,6.85,1,3.5,flat(dk(c,.8)),top=flat(c))
    t=tex(32,32,lambda x,y:rgb(f)*(1.18 if (x-16)**2+(y-16)**2<40 else 1.08 if (x+y)%16<2 else 1));s.poly([o+V3(*p) for p in((-6,0,-16),(6,0,-16),(6,0,2.6),(-6,0,2.6))],[(0,0),(96,0),(96,149),(0,149)],t,(0,1,0),cast=False,emi=.62)
    for sg in(-1,1):s.rod(o+V3(sg*5.8,.6,-15.8),o+V3(sg*5.8,.6,2.4),.09,flat(neon_),emi=1.05,cast=False)
    for bx_,bz_,cc,r in bs:s.frus(r,r,0,.5,flat(cc),None,n=14,o=o+V3(bx_,0,bz_),emi=.95,cast=False);s.frus(r*1.2,r*1.1,.5,.7,flat('F4E9FF'),flat(lt(cc,.3)),n=14,o=o+V3(bx_,0,bz_),emi=.8,cast=False)
    for i in range(16):q=random.Random(i+int(x0));s.disc(o[0]+q.uniform(-5,5),o[1]+.03,o[2]+q.uniform(-14,2),.24,flat(q.choice(('FFD23F','5AE0FF','FF6EB4','8CF2A4'))),n=10,emi=1.02)
