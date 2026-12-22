"""Предметы, эффекты и декорации «Кото-ралли»: коробки, клубок, мышка, молоко, пылесос, пламя, светофор, гараж, пьедестал."""
from race_karts import *
from bombers_things import bomb,spark as fuse,stage,curtain
from courier_things import vacuum
from courier_scene import soft
SM=16
def boxq(s,c):
    """коробка-сюрприз с лапкой"""
    t=Px(16,16,c);t.r(0,0,16,1,lt(c,.5)).r(0,15,16,1,dk(c,.8)).r(0,0,1,16,lt(c,.4)).r(15,0,1,16,dk(c,.85));t.art(4,4,PAWR,{'#':'FFFFFF'});t=t.t();s.box(-.42,-.42,-.42,.42,.42,.42,t,emi=1.02,fit='all',cast=False);s.box(-.50,-.50,-.50,.50,.50,.50,flat(lt(c,.6)),emi=1.1,a=.26,cast=False)
def fish(s):
    g,d,w='FFD23F','F29A1F','FFF3B0'
    for b,c in(((-.05,-.12,-.24,.05,.12,.14),g),((-.05,-.17,-.16,.05,.17,.06),g),((-.05,-.05,.14,.05,.05,.2),d),((-.05,-.17,.2,.05,.17,.28),d),((-.06,.0,-.2,.06,.06,-.14),'4A2A10'),((-.06,.06,-.12,.06,.11,.04),w)):bx(s,*[v*1.35 for v in b],c,emi=1.03,cast=False)
def yarn(s,c='EDEDF4'):
    k=.44;t=tex(16,16,lambda x,y:rgb(c)*(1.08 if (x+y)%5==0 else .80 if (x+y)%5==2 else 1));s.ball(k,t,n=12,m=8,k=22/k*.5)
    for i,(a,b) in enumerate(((.3,.2),(-.6,.5),(1.2,-.4))):torus(s,k*.985,k*.05,flat(lt(c,.35) if i%2 else dk(c,.72)),n=16,m=4,M=ry(a)@rx(b))
def mouse(s):
    g='A8B2CC';s.ball(.34,flat(g),n=11,m=6,sy=.85,o=(0,.30,.06));s.frus(.27,.06,0,.36,flat(g),flat('FF8FA8'),n=10,M=rx(-math.pi/2),o=(0,.27,-.12))
    for sg in(-1,1):s.frus(.14,.14,-.03,.03,flat('FFB3C6'),flat('FFB3C6'),flat(g),n=9,M=rx(math.pi/2),o=(sg*.20,.58,-.02));bx(s,sg*.10-.03,.36,-.37,sg*.10+.03,.42,-.30,'2A2440');s.frus(.12,.12,0,.06,flat('4A4462'),flat('FFC93C'),n=9,M=rz(-sg*math.pi/2),o=(sg*.26,.12,.14))
    s.rod((0,.55,.10),(0,.74,.10),.03,flat('FFC93C'));torus(s,.10,.035,flat('FFC93C'),n=10,m=4,M=ry(math.pi/2)@rx(math.pi/2),o=(-.10,.82,.10));torus(s,.10,.035,flat('FFC93C'),n=10,m=4,M=ry(math.pi/2)@rx(math.pi/2),o=(.10,.82,.10));s.rod((0,.22,.38),(0,.34,.78),.035,flat('FF9DB8'))
def milk(s):
    """лужа молока: мягкие края из долек"""
    q=random.Random(2);n=18;R=[(.78+.16*math.sin(i*2.1)+q.uniform(-.05,.05)) for i in range(n)];P=lambda k,y:[(R[i]*k*math.cos(-i/n*6.283),y,R[i]*k*math.sin(-i/n*6.283)) for i in range(n)]
    s.poly(P(1.12,.012),[(0,0)]*n,flat('C4D8F2'),(0,1,0),emi=.98,cast=False);s.poly(P(1.02,.018),[(0,0)]*n,flat('FFFFFF'),(0,1,0),emi=.98,cast=False)
    for x,z,r in((.30,-.25,.13),(-.35,.20,.10),(-.05,-.45,.07)):s.poly([(x+r*math.cos(-i/8*6.283),.024,z+r*math.sin(-i/8*6.283)) for i in range(8)],[(0,0)]*8,flat('DCEBFB'),(0,1,0),emi=1,cast=False)
def vac(s):
    """робот-пылесос под картом"""
    q=Scene((0,0,0),0,0,40);vacuum(q,1.55,'8C7BD8','B8ACF0','8CF2A4',0)
    for P,UV,ti,n,e,al,two,cast in q.polys:s.poly(P@ry(math.pi).T*1.32,UV,q.tx[ti],ry(math.pi)@n,e,al,two,cast)
def carton(s):
    """картонная коробка вокруг карта: водитель выглядывает сверху"""
    t=tex(16,16,lambda x,y:rgb('D9A568')*(.93 if y%4==3 else 1.0));t2=tex(16,16,lambda x,y:rgb('C08C50')*(.94 if y%4==3 else 1));f=Px(30,10,'D9A568').r(0,4,30,1,'CC9858').art(11,1,PAWR,{'#':'8A5A34'}).r(0,9,30,1,'B98652').t();h=.60;X,Z=.90,1.16
    for sg in(-1,1):
        s.box(min(sg*X,sg*(X-.05)),.03,-Z,max(sg*X,sg*(X-.05)),h,Z,t,top=t2);quad(s,[(sg*(X+.004),h,-sg*-Z),(sg*(X+.004),h,-sg*Z),(sg*(X+.004),.03,-sg*Z),(sg*(X+.004),.03,-sg*-Z)],f,(sg,0,0),two=False)
        s.box(-X,.03,min(sg*Z,sg*(Z-.05)),X,h,max(sg*Z,sg*(Z-.05)),t,top=t2);quad(s,[(-sg*X,h,sg*(Z+.004)),(sg*X,h,sg*(Z+.004)),(sg*X,.03,sg*(Z+.004)),(-sg*X,.03,sg*(Z+.004))],f,(0,0,sg),two=False)
        quad(s,[(sg*X,h,-Z+.06),(sg*X,h,Z-.06),(sg*(X+.40),h-.16,Z-.06),(sg*(X+.40),h-.16,-Z+.06)],t,(sg*.3,1,0));quad(s,[(-X+.05,h,sg*Z),(X-.05,h,sg*Z),(X-.05,h-.14,sg*(Z+.34)),(-X+.05,h-.14,sg*(Z+.34))],t,(0,1,sg*.3))
def spray(s,i):
    """искры из-под колеса: пучок светящихся чёрточек назад и вбок; красятся"""
    q=random.Random(i*7+3)
    for _ in range(8):
        d=V3(q.uniform(-.55,.55),q.uniform(.05,.62),q.uniform(.45,1.0));a=d*q.uniform(.05,.28);b=a+d*q.uniform(.22,.62);r=q.uniform(.016,.034);s.rod(a,b,r,flat('FFFFFF'),emi=1.0,cast=False);s.rod(b,b+d*.10,r*.55,flat('FFFFFF'),emi=1.0,cast=False)
def beam(s):s.rod((0,0,0),(2.2,16,4.5),.035,flat('FF3A4A'),emi=1.2,a=.55,cast=False)
def wave(s):
    """волна «мяу»: два кольца радиуса 1"""
    n=28
    for r0,r1,y0,y1,c,a in((.93,1.,.10,.55,'FFF0B0',.55),(.80,.86,.08,.34,'FF8AD8',.45),(.66,.70,.06,.20,'FFFFFF',.35)):
        for i in range(n):a0,a1=i/n*6.283,(i+1)/n*6.283;s.poly([(r0*math.cos(a0),y0,r0*math.sin(a0)),(r0*math.cos(a1),y0,r0*math.sin(a1)),(r1*math.cos(a1),y1,r1*math.sin(a1)),(r1*math.cos(a0),y1,r1*math.sin(a0))],[(0,0)]*4,flat(c if i%2 else lt(c,.5)),(0,1,0),emi=1.1,a=a,two=True,cast=False)
def glow(s,c,r=1.,y=.02):t=soft(c,24,24,.62);s.poly([(-r,y,-r),(r,y,-r),(r,y,r),(-r,y,r)],[(0,0),(24,0),(24,24),(0,24)],t,(0,1,0),emi=1,a=.99,cast=False)
def dot(s):glow(s,'FF3A4A',.55,.03);s.disc(0,.045,0,.15,flat('FF5A6E'),n=10,emi=1.2);s.disc(0,.05,0,.07,flat('FFE0E4'),n=8,emi=1.3)
def target(s,c='FF3A52'):
    """метка на дороге: сюда сейчас прилетит"""
    n=20
    for r0,r1,cc in((.88,1.,c),(.80,.86,'FFFFFF')):
        for i in range(n):
            if i%5==4:continue
            a0,a1=i/n*6.283,(i+1)/n*6.283;s.poly([(r*math.cos(a),.03,r*math.sin(a)) for r,a in((r0,a0),(r0,a1),(r1,a1),(r1,a0))],[(0,0)]*4,flat(cc),(0,1,0),emi=1.15,cast=False)
    t=Px(9,9).art(1,1,PAWR,{'#':c}).t();s.poly([(-.62,.03,-.62),(.62,.03,-.62),(.62,.03,.62),(-.62,.03,.62)],[(0,0),(9,0),(9,9),(0,9)],t,(0,1,0),emi=1.15,cast=False)
def dizzy(s):
    for i in range(4):t=i/4*6.283;star3(s,(.52*math.cos(t),0,.52*math.sin(t)),.95,('FFD23F','FFF0A0')[i%2],M=ry(-t)@rx(math.pi/2)@rx(-math.pi/2) if 0 else None)
def flame(s,c0,c1,c2):
    """пламя из трубы: вдоль +z, у начала координат"""
    M=rx(math.pi/2)
    for r,l,c,e,a in((.105,.62,c0,1.1,.62),(.078,.44,c1,1.3,.80),(.048,.26,c2,1.5,1)):s.frus(r*.75,r,0,.10,flat(c),None,n=8,M=M,emi=e,a=a,cast=False);s.frus(r,.004,.10,.10+l,flat(c),None,n=8,M=M,emi=e,a=a,cast=False)
def puff_(s):s.ball(.5,flat('E4E8F2'),n=9,m=6,emi=1,cast=False);s.ball(.40,flat('FFFFFF'),n=9,m=5,o=(-.06,.15,.06),emi=1.0,cast=False)
def shadow(s):
    """мягкая тень под картом"""
    w,h=24,32;t=np.zeros((h,w,4),np.float32);t[...,:3]=rgb('1A1030');yy,xx=np.mgrid[0:h,0:w]+.5;d=np.maximum(np.abs(xx/w*2-1)*1.0,np.abs(yy/h*2-1)*1.0);e=np.sqrt((xx/w*2-1)**2+(yy/h*2-1)**2);v=np.clip(1.25-np.maximum(d,e*.86)*1.25,0,1);t[...,3]=np.round(np.clip(v*1.5,0,1)*6)/6*118;s.poly([(-.86,.02,-1.24),(.86,.02,-1.24),(.86,.02,1.16),(-.86,.02,1.16)],[(0,0),(w,0),(w,h),(0,h)],t,(0,1,0),emi=1,a=.99,cast=False)
def spotsh(s):t=soft('1A1030',16,16,.7);s.poly([(-.5,.02,-.5),(.5,.02,-.5),(.5,.02,.5),(-.5,.02,.5)],[(0,0),(16,0),(16,16),(0,16)],t,(0,1,0),emi=1,a=.6,cast=False)
def bubble(s):
    s.ball(1.45,flat('BFF0FF'),n=14,m=9,o=(0,.62,0),emi=1.05,a=.22,cast=False);torus(s,1.45,.035,flat('FFFFFF'),n=24,m=4,o=(0,.62,0),emi=1.1,a=.5,cast=False)
    for a,b,w in((-.52,.50,.26),(-.70,.28,.14)):s.box(a*1.45-w*.7,.62+b*1.45,.95,a*1.45+w*.7,.62+b*1.45+w*.55,1.0,flat('FFFFFF'),emi=1.1,a=.8,cast=False)
def loops(s):
    """нитки, опутавшие карт; красятся"""
    for i,(a,b,r,y) in enumerate(((.2,.25,.92,.45),(1.3,-.30,1.0,.38),(2.3,.15,.86,.62),(.8,.05,.78,.80))):torus(s,r,.028,flat('FFFFFF' if i%2 else 'D8D8E2'),n=20,m=4,M=ry(a)@rx(b),o=(0,y,0),emi=1.0,cast=False)
def lightbox(s):
    """светофор: три лампы на перекладине"""
    bx(s,-1.55,-.42,-.16,1.55,.42,.16,'2E2650',top='4A3E7A');bx(s,-1.62,.38,-.20,1.62,.48,.20,'FFC93C')
    for x in(-1,0,1):
        for z in(-1,1):s.frus(.30,.30,0,.05,flat('5A5080'),flat('17122E'),n=14,M=rx(z*math.pi/2),o=(x*.98,0,z*.16))
    for sg in(-1,1):s.rod((sg*1.1,.45,0),(sg*1.1,.95,0),.05,flat('5A5080'))
    s.ball(.52,flat('F2455A'),n=12,m=8,o=(-1.1,1.40,0));s.ball(.52,flat('FFC23A'),n=12,m=8,o=(1.1,1.40,0))
def lamp(s):
    for z in(-1,1):s.frus(.25,.20,0,.06,flat('FFFFFF'),flat('FFFFFF'),n=12,M=rx(z*math.pi/2),o=(0,0,z*.20),emi=1.0,cast=False)
def swirl(s):
    """труба кротовой норы вокруг карта: полосы закручены"""
    n,m=16,6;L=26.;R=2.5
    for j in range(m):
        z0,z1=6-L*j/m,6-L*(j+1)/m;t0,t1=j*.55,(j+1)*.55
        for i in range(n):
            if i%4>1:continue
            a0,a1=i/n*6.283,(i+1)/n*6.283;P=[(R*math.cos(a+t),1+R*math.sin(a+t),z) for a,t,z in((a0,t0,z0),(a1,t0,z0),(a1,t1,z1),(a0,t1,z1))];s.poly(P,[(0,0)]*4,flat(('8456E8','FF8AD8','5CE8F2','C8A0FF')[(i//4+j)%4]),(0,1,0),emi=1.1,a=.42,two=True,cast=False)
def cup(s):
    """кубок; красится в золото, серебро, бронзу"""
    f=s.frus;f(.34,.30,0,.10,flat('4A3E7A'),flat('5A4E8A'),n=12);f(.24,.10,.10,.24,flat(B2),None,n=12);f(.08,.08,.24,.44,flat(B0),None,n=10);f(.12,.36,.44,.70,flat(B1),None,n=14);f(.36,.42,.70,1.06,flat(B0),None,n=14);f(.42,.42,1.06,1.14,flat(B1),flat(B2),n=14)
    for sg in(-1,1):torus(s,.17,.045,flat(B0),n=12,m=5,M=rx(math.pi/2),o=(sg*.46,.86,0))
    star3(s,(0,.72,.40),1.3,'FFFFFF',M=rx(0) if 0 else None)
def pointer(s):s.prism([(.17,.17),(.17,-.17),(-.17,-.17),(-.17,.17)],0,.30,flat(B0),flat(B1),None,pts1=[(.24,.24),(.24,-.24),(-.24,-.24),(-.24,.24)],emi=1.05,cast=False);s.prism([(.01,.01),(.01,-.01),(-.01,-.01),(-.01,.01)],-.26,0,flat(B2),None,None,pts1=[(.17,.17),(.17,-.17),(-.17,-.17),(-.17,.17)],emi=1.0,cast=False)
def pedestal(s):
    """пьедестал для трёх картов"""
    st=lambda c:tex(16,16,lambda x,y:rgb(c)*(1.12 if y<2 else .88 if y>13 else 1))
    for x,h,c,n in((0,1.15,'FFC93C','1'),(-2.45,.74,'C8D0E4','2'),(2.45,.44,'E0A070','3')):
        s.box(x-1.16,0,-1.30,x+1.16,h,1.30,st(c),top=flat(rgb(c)*1.08),k=7);t=tmask(n,'p8');a=np.zeros((9,t.width,4),np.float32);a[...,:3]=255;a[...,3]=np.asarray(t);k=.075;w=t.width*k;y=h/2-.04;s.poly([(x-w/2,y+.34,1.312),(x+w/2,y+.34,1.312),(x+w/2,y-.34,1.312),(x-w/2,y-.34,1.312)],[(0,0),(t.width,0),(t.width,9),(0,9)],a,(0,0,1),emi=1.05,cast=False)
def garage(s):
    """гараж: круг-подставка, стена с полками, колёса, инструменты, неоновая лапа"""
    fl=tex(32,32,lambda x,y:rgb('6A5CA0') if (x//16+y//16)%2 else rgb('5C4F90'));[s.poly([(x,0,-4.2),(x+9.6,0,-4.2),(x+9.6,0,9),(x,0,9)],[(0,0),(77,0),(77,106),(0,106)],fl,(0,1,0)) for x in(-14.4,-4.8,4.8)]
    br=tex(16,16,lambda x,y:rgb('8A5A9C')*(.80 if y%5==4 or (x+(y//5%2)*4)%8==7 else 1.05 if (x*3+y*7)%13==0 else 1));[quad(s,[(x,8.0,-4.2),(x+9.6,8.0,-4.2),(x+9.6,0,-4.2),(x,0,-4.2)],np.tile(br,(8,10,1))[:,:154],(0,0,1),cast=True) for x in(-14.4,-4.8,4.8)]
    bx(s,-14.4,0,-4.2,14.4,.26,-4.08,'3A2E62');bx(s,-14.4,2.94,-4.2,14.4,3.02,-4.12,'FFC93C',emi=1.02)
    # ворота
    dr=tex(16,16,lambda x,y:rgb('C8D0E4')*(.84 if y%4==3 else 1.04 if y%4==0 else 1));s.box(-6.6,0,-4.25,-3.6,2.7,-4.1,dr,k=6);bx(s,-6.75,2.7,-4.25,-3.45,2.86,-4.02,'3A2E62');[bx(s,x,0,-4.25,x+.15,2.8,-4.02,'3A2E62') for x in(-6.75,-3.6)]
    # окно с ночным городом
    w=Px(56,34,'2A1E5C');q=random.Random(4)
    for i in range(9):x=i*7-2;h=q.randint(8,22);w.r(x,34-h,6,h,('3A2A7A','4A3490')[i%2]);[w.p(x+1+q.randrange(4),34-h+2+q.randrange(max(1,h-4)),('FFE27A','8CE8FF','FF9AD0')[j%3]) for j in range(5)]
    w.d.ellipse((38,3,48,13),fill=w.c('FFF0C0'));quad(s,[(3.1,3.0+.9,-4.09),(6.2,3.0+.9,-4.09),(6.2,2.05,-4.09),(3.1,2.05,-4.09)],w.t(),(0,0,1),emi=1.05)
    for b in((3.0,3.88,6.3,4.0),(3.0,1.95,6.3,2.07),(2.98,1.95,3.12,4.0),(6.18,1.95,6.32,4.0),(4.60,2.0,4.70,3.95)):bx(s,b[0],b[1],-4.12,b[2],b[3],-3.98,'F4EEFF')
    # полка с колёсами и банками краски
    for y in(1.05,2.05):bx(s,-2.7,y,-4.1,2.3,y+.10,-3.5,'9A6E4C')
    for i,x in enumerate((-2.2,-1.35,-.5,.35)):
        u=Scene((0,0,0),0,0,40);wheel(u,(1,2,3,4)[i])
        for P,UV,ti,n,e,al,two,cast in u.polys:s.poly((P*np.array([.28,.36,.36]))@ry(math.pi/2).T+V3(x,1.51,-3.72),UV,u.tx[ti],ry(math.pi/2)@n,e,al,two,cast)
    for i,c in enumerate(('FF5068','4AACFF','FFC23A','4AD07E','9866F8')):x=-2.4+i*.5;s.frus(.18,.18,2.15,2.50,flat('E8ECF6'),flat(c),n=10,o=(x,0,-3.78));s.frus(.185,.185,2.22,2.40,flat(c),None,n=10,o=(x,0,-3.78))
    fan(s,(1.55,2.15,-3.75),'grey','tools',1,1.1/32) if 'fan' in globals() else None
    # лапа из неона
    for j,r in enumerate(PAWR):
        for i,ch in enumerate(r):
            if ch=='#':bx(s,-.63+i*.18,4.62-j*.18,-4.10,-.63+i*.18+.15,4.62-j*.18+.15,-4.02,'FF8AD8',emi=1.2,cast=False)
    for a,b in(((-1.0,4.95),(1.0,4.95)),((1.0,4.95),(1.0,3.22)),((1.0,3.22),(-1.0,3.22)),((-1.0,3.22),(-1.0,4.95))):s.rod((*a,-4.06),(*b,-4.06),.045,flat('5CE8F2'),emi=1.2,cast=False)
    # стопка шин, ящик, конусы
    for k in range(3):torus(s,.40,.17,flat('3A3354' if k%2 else '4A4268'),n=14,m=6,o=(4.6,.17+k*.30,-3.0))
    s.box(5.6,0,-3.6,6.9,.55,-2.9,flat('E2455A'),top=flat('F2707F'),k=8);bx(s,5.55,.55,-3.65,6.95,.72,-2.85,'F2455A');bx(s,6.0,.72,-3.32,6.5,.86,-3.18,'C8D0E4')
    for x,z in((-3.1,-2.7),(3.3,-3.2)):s.frus(.30,.30,0,.05,flat('FF8A3C'),flat('FF8A3C'),n=4,ph=.5,o=(x,0,z));s.frus(.17,.03,.05,.62,tex(8,12,lambda x,y:rgb('FFFFFF') if 3<y%10<7 else rgb('FF8A3C')),flat('FF8A3C'),n=10,o=(x,0,z))
def turntable(s):
    f=tex(16,16,lambda x,y:rgb('8C6CF0') if (x//8+y//8)%2 else rgb('7C5CE0'));s.frus(1.75,1.75,0,.16,flat('4A3490'),f,n=32,k=7);s.frus(1.84,1.84,.03,.10,flat('FFC93C'),None,n=32,emi=1.05,cast=False)
    for i in range(16):t=i/16*6.283;bx(s,1.80*math.cos(t)-.05,.04,1.80*math.sin(t)-.05,1.80*math.cos(t)+.05,.12,1.80*math.sin(t)+.05,('FFE27A','FF8AD8','5CE8F2')[i%3],emi=1.25,cast=False)
