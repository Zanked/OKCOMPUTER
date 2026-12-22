"""Шесть карт «Кото-ралли». usage: python3 tools/games/race_maps.py [draft] coast table snow neon mine orbit"""
from race_world import *
from race_things import *
MAPS={}
def amap(f):MAPS[f.__name__]=f;return f
WY=-.55                                                                       # уровень моря
def post_fence(q,w,c='F6F0FA',cap='FF9AC0',post='FFFFFF',**k):
    for pi,sd,s,a,b in edges(w,**k):
        bx(q,-.08,-.1,-.08,.08,.52,.08,post,o=a);bx(q,-.11,.48,-.11,.11,.60,.11,cap,o=a)
        for y in(.18,.38):q.rod(a+V3(0,y,0),b+V3(0,y,0),.04,flat(c))
def sheet(s,tx,size=12.,n=40,y=0.):
    """большой лист из повторяющейся картинки: море, скатерть; игра сдвигает его за камерой"""
    h,w_=tx.shape[:2]
    for i in range(n):
        for j in range(n):x,z=(i-n/2)*size,(j-n/2)*size;s.poly([(x,y,z),(x+size,y,z),(x+size,y,z+size),(x,y,z+size)],[(0,0),(w_,0),(w_,h),(0,h)],tx,(0,1,0),emi=1,cast=False)
@amap
def coast(draft):
    t=L['coast']();w=World(t,dict(sun=(.62,.86,.28),suncol=(.62,.52,.36),up=(.60,.63,.74),dn=(.50,.50,.56),ao=.55,aor=.9,bounce=.14),draft=draft,seed=7)
    def sea(x,z):a=np.stack([x-10-2.2*np.sin(z/9),z-57-2*np.sin(x/8),-z-114-3*np.sin(x/10)]);return np.log(np.exp(np.clip(a/3,-20,20)).sum(0))*3
    def nat(x,z,m,b):
        hill=(1.2+4.5*smooth((-18-x)/30))*smooth((m-3)/16)*(.75+.35*wave(x,z,1));mt=16*smooth((-84-x)/26);h=b+hill+mt;e=sea(x,z);return np.where(e>-10,h*(1-smooth((e+10)/9))+(-.42-.24*np.maximum(e,-1.))*smooth((e+10)/9),h).clip(-3,30)
    w.land(nat,blend=6.)
    G=[rgb(c) for c in('9ADB6E','8ACF62','7CC25A')];S1,S2,WS=rgb('FBE3AE'),rgb('F3D79C'),rgb('D9B97E')
    def land(x,z,h,ny,m):
        g=wave(x*1.3,z*1.3,2);c=np.where((g>.25)[:,None],G[0],np.where((g>-.25)[:,None],G[1],G[2]));e=sea(x,z)+1.2*(cells(x,z,1.2,5)-.5);sd=e>-4.5;s2=np.where((wave(x*2,z*2,4)>.1)[:,None],S1,S2);c=np.where(sd[:,None],s2,c);c=np.where((h<WY+.32)[:,None],WS,c);c=np.where(((h<WY+.12)&(h>WY-.2))[:,None],rgb('FFFFFF'),c);rock=ny<.80;c=np.where(rock[:,None],np.where((cells(x,h*1.5,1.2,9)>.5)[:,None],rgb('C9B0A4'),rgb('B89C94')),c);return noisy(c,x,z,6,.075,.10)
    asp=lambda x,z,s,l:noisy(flatc('7C7598',len(x)),x,z,5,.07,.09);sand=lambda x,z,s,l:noisy(np.where((np.abs(np.abs(l)-1.15)<.22)[:,None],rgb('E3C084'),rgb('F3D79C')),x,z,5,.06,.10)
    rd=roadway(w,land,asp,surf={SAND:sand},cut=sand)
    # скала-кот с туннелем
    s0=108.;p=t.main;c=p.at(s0);yw=p.yaw(s0)
    def catrock(q):
        K=2.35;st=speck('EFC09A',[-14,10,-7],5,p=.5)
        def hb(x0,y0,z0,x1,y1,z1,tt,**k):q.box(x0*K,y0*K-1.5,z0*K,x1*K,y1*K-1.5,z1*K,F(tt),k=3.2,**k)
        hb(-4.4,0,-2.6,-2.05,3.9,2.6,st);hb(2.05,0,-2.6,4.4,3.9,2.6,st);hb(-4.4,3.0,-2.6,4.4,6.4,2.6,st);hb(-3.9,6.4,-2.2,3.9,7.1,2.2,st);hb(-4.8,1.0,-2.0,-2.05,5.6,2.0,st);hb(2.05,1.0,-2.0,4.8,5.6,2.0,st)
        for f in(-1,1):
            z0,z1=(2.6,2.72);zz=lambda a,b:(min(f*a,f*b),max(f*a,f*b))
            for sg in(-1,1):
                for u in range(4):a=1.35-u*.33;hb(sg*2.8-a,6.9+u*.72,-1.0+u*.12,sg*2.8+a,7.7+u*.72,1.0-u*.12,st) if f>0 else None
                for u in range(3):a=.80-u*.26;z=zz(1.0-u*.12,1.12-u*.12);hb(sg*2.8-a,7.1+u*.6,z[0],sg*2.8+a,7.75+u*.6,z[1],'FF9DB8')
                z=zz(2.6,2.74);hb(sg*2.1-.85,4.35,z[0],sg*2.1+.85,5.75,z[1],'FFF3B0',emi=1.1,cast=False);z=zz(2.7,2.82);hb(sg*2.1-.26,4.35,z[0],sg*2.1+.26,5.75,z[1],'3A2A5C')
                z=zz(2.45,2.62)
                for u in(0,1):hb(sg*3.0 if sg>0 else -6.0,3.0+u*.5,z[0],6.0 if sg>0 else -3.0,3.14+u*.5,z[1],'FFFFFF')
                z=zz(2.6,2.72);hb(sg*2.12-.09,0,z[0],sg*2.12+.09,3.05,z[1],'FFC23A',emi=1.1,cast=False)
            z=zz(2.6,2.95);hb(-.62,3.45,z[0],.62,4.1,z[1],'FF7A9C');z=zz(2.6,2.74);hb(-2.2,3.02,z[0],2.2,3.2,z[1],'FFC23A',emi=1.1,cast=False)
    w.prop('catrock',catrock);w.put('catrock',c[0],c[2],yw,1,c[1])
    # предметы
    for i in range(4):w.prop(f'palm{i}',palm,(.18,.26,.34,.10)[i],i,1.12)
    for i,cc in enumerate(('5AB860','6CC468','FFA8C8','4FAE5A')):w.prop(f'tree{i}',tree,cc,i,1.15)
    for i in range(3):w.prop(f'bush{i}',bush,('5CBA62','6CC86E','5CBA62')[i],i,1,(None,'FFFFFF','FF9AC0')[i]);w.prop(f'flow{i}',flowers,(('FFFFFF','FF9AC0'),('FFE27A','FFFFFF'),('C8A8FF','FF9AC0'))[i],i)
    for i,(a,b) in enumerate((('FFF6EC','F2705A'),('FFE9D2','4A9CE8'),('FFFFFF','FF9A4A'),('FFF0F4','F2705A'))):w.prop(f'house{i}',house,a,b,i,1.25,('5AA6EE','F2A05A','6CC47E','A87CE8')[i])
    for i in range(2):w.prop(f'rock{i}',rock,'D8B8AC',i+2,1.0);w.prop(f'stand{i}',stand,*(('8456E8','6E46CC'),('F2688A','D8486E'))[i],'F4EEFF',i)
    for i in range(3):w.prop(f'fan{i}',watcher,i+1);w.prop(f'umb{i}',umbrella,('FF7AB8','5AB4F2','FFC23A')[i])
    w.prop('light',lighthouse,1.);w.prop('gate',gate,4.9,'КОТО-РАЛЛИ');w.prop('left',arrow_sign,True);w.prop('right',arrow_sign,False)
    for i,cc in enumerate(('FF7AB8','3E9CF2','FFC23A')):w.prop(f'boat{i}',boat,1.15,cc,floor=False)
    for i,(a,b) in enumerate((('FFB52E','FFFFFF'),('FF7AB8','FFF3C8'),('5AB4F2','FFFFFF'))):w.prop(f'ball{i}',catballoon,2.1,a,b,floor=False)
    ramps(w,c='E8C08A',c2='C9986A',mark='FF6EB4')
    q=p.at(3.2);w.put('gate',q[0],q[2],p.yaw(3.2),1,q[1])
    for s,l,n in((-9,-7.2,0),(9,-7.2,1),(22,-7.2,0),(286,-7.0,1),(214,7.0,0)):w.along(f'stand{n}',s%p.len,l,math.pi/2*(-1 if l<0 else 1))
    for s,l in((60,6.0),(70,6.4),(140,-6.0),(196,-6.2),(250,6.4),(262,6.0),(300,-6.5),(388,6.5),(398,6.2)):w.along(f'fan{int(s)%3}',s,l,math.pi/2*(-1 if l<0 else 1))
    corners(w,('left','right'))
    for s,l,i in((12,8.2,0),(26,8.8,1),(40,8.0,2),(54,8.6,3),(345,8.0,1),(360,8.4,2),(374,7.8,0)):w.along(f'palm{i}',s,l,0,1.1)
    for x,z,i in((8.2,-8,0),(8.8,-20,1),(8.4,-34,2),(8.8,-46,0),(-30,53.5,1),(-44,52,2),(-16,54,0)):w.put(f'umb{i}',x,z,w.rnd.uniform(0,6))
    for x,z,k in((17,-86,1.15),):w.put('light',x,z,0,k,-1.4)
    for x,z,i,a in((24,-22,0,.6),(33,-48,1,-.5),(27,14,2,1.),(-10,80,1,2.),(-42,84,0,.4),(40,-10,2,.2),(20,-120,1,1.2)):w.put(f'boat{i}',x,z,a,1,WY-.05)
    for x,y,z,i in((-30,19,-40,0),(6,24,-120,1),(-70,22,20,2),(24,17,-70,1)):w.put(f'ball{i}',x,z,.4*i-.6,1,y)
    for i in range(4):w.scatter([f'house{i}'],3,3.4,17,9,lambda x,z,h,m:h>.9 and sea(x,z)<-14 and w.norm(np.array([x]),np.array([z]))[0,1]>.95,yaw=3.1)
    w.scatter(['tree0','tree1','tree3','tree2'],60,2.6,40,3.6,lambda x,z,h,m:h>.4 and sea(x,z)<-9,yaw=3.1)
    w.scatter(['palm0','palm1','palm2','palm3'],26,2.2,14,4.,lambda x,z,h,m:h>-.25 and sea(x,z)>-14,yaw=3.1)
    w.scatter(['bush0','bush1','bush2'],46,.9,9,2.2,lambda x,z,h,m:h>.3 and sea(x,z)<-6,yaw=3.1)
    w.scatter(['flow0','flow1','flow2'],54,.7,7,1.8,lambda x,z,h,m:h>.2 and sea(x,z)<-6,yaw=3.1)
    w.scatter(['rock0','rock1'],22,1.4,20,4.,lambda x,z,h,m:h>-1.2,yaw=3.1,k=(.6,1.6))
    w.bake(land,rd,lambda q,w:post_fence(q,w))
    # море и препятствия
    r=np.random.RandomState(3);T=np.zeros((64,64,4),np.float32);T[...,:3]=rgb('3EB8E0');T[...,3]=255
    for _ in range(70):y,x,l=r.randint(64),r.randint(64),r.randint(3,11);T[y,(x+np.arange(l))%64,:3]=rgb(('62CCEA','2FA6D4','8EE0F2')[r.randint(3)])
    for _ in range(10):y,x,l=r.randint(64),r.randint(64),r.randint(2,6);T[y,(x+np.arange(l))%64,:3]=rgb('F2FCFF')
    w.solo('sea',sheet,T)
    def crab(q):
        for sg in(-1,1):
            bx(q,sg*.20-.05,.55,-.50,sg*.20+.05,.72,-.40,'F2705A');q.ball(.09,flat('FFFFFF'),n=8,m=5,o=(sg*.20,.76,-.45));bx(q,sg*.20-.035,.72,-.56,sg*.20+.035,.80,-.50,'2A2440')
            q.rod((sg*.45,.32,-.2),(sg*.82,.42,-.42),.07,flat('E85A48'));q.ball(.19,flat('F2705A'),n=8,m=5,o=(sg*.90,.52,-.55));bx(q,sg*.90-.03,.58,-.80,sg*.90+.03,.70,-.62,'F2705A')
            for k in range(3):q.rod((sg*.40,.28,-.1+k*.2),(sg*.80,.02,-.12+k*.26),.045,flat('D84A3C'))
        q.ball(.52,speck('F2705A',[-12,10],3,p=.3),n=12,m=7,sy=.62,o=(0,.36,0));bx(q,-.12,.26,-.52,.12,.31,-.48,'8A2A2A')
    w.solo('crab',crab)
    def surf(q):
        """язык волны: длина 1 вдоль дороги, наступает к −x"""
        tx=tex(16,32,lambda x,y:(*rgb('FFFFFF'),255) if y<3 or (x*5+y*3)%17==0 and y<12 else (*rgb('8EE6F0'),190-y*2));quad(q,[(-1,0,-.5),(-1,0,.5),(0,.02,.5),(0,.02,-.5)],tx,(0,1,0),emi=1,a=.99)
    w.solo('surf',surf)
    b=grad(['3FA2EC','7CC8F8','BCE6FA','F6F2DC'],190);b[176:]=rgb('9AD8F0')
    for q in((70,74,20,1),(205,50,14,2),(330,92,12,3),(455,64,18,4),(560,104,9,5),(640,80,15,6),(770,56,20,7),(880,98,11,8),(130,118,8,9),(720,124,7,10)):puffcloud(b,*q[:3],seed=q[3])
    ridge(b,176,20,'AEDAEC',4,sharp=1.3,shade=.985);w.sky(b,lo=-.05)
    w.write(('D2ECF8',26,96,.62),(1,1,1),far=120)
@amap
def table(draft):
    t=L['table']();w=World(t,dict(sun=(.55,.86,.32),suncol=(.60,.48,.34),up=(.66,.62,.68),dn=(.56,.50,.56),ao=.5,aor=1.0,bounce=.18),draft=draft,seed=11,margin=30,k_far=4);w.under='B98452'
    CX,CZ=-9.,-9.;AX,AZ=88.,74.                                                  # стол: середина и половина размера
    def milk(x,z):return np.hypot((x+19.5)/9.5,(z-17.5)/5.2)+.16*wave(x*4,z*4,2)
    def nat(x,z,m,b):h=np.zeros_like(x)-.12;e=np.maximum(np.abs(x-CX)-AX,np.abs(z-CZ)-AZ);return np.where(e>0,-60.,h)
    w.pit=(3.2,2.4);w.land(nat,blend=3.)
    w.skip=lambda x,z,h:h.max()<-20
    GN=[rgb(c) for c in('FFFFFF','FAC4CE','F28AA0')]
    def land(x,z,h,ny,m):
        a=(np.floor(x/2.4).astype(int)&1)+(np.floor(z/2.4).astype(int)&1);c=np.where((a==0)[:,None],GN[0],np.where((a==1)[:,None],GN[1],GN[2]));c=c*(1+.03*((np.floor(x*6)+np.floor(z*6))%2)[:,None]);k=milk(x,z);c=np.where((k<1)[:,None],np.where((k>.90)[:,None],rgb('E8E2F4'),rgb('FDFBFF')),c);lace=np.maximum(np.abs(x-CX)-AX,np.abs(z-CZ)-AZ);c=np.where((lace>-2.2)[:,None],np.where((((x+z)*1.3).astype(int)%2==0)[:,None],rgb('FFFFFF'),rgb('F6E6EE')),c);return c
    CHO=rgb('8A5A44')
    def choc(x,z,s,l):
        u=(s*6)%12;v=((l+20)*6)%12;c=np.where(((u<1)|(v<1))[:,None],CHO*.80,np.where(((u<2)|(v<2))[:,None],CHO*1.13,CHO));c=noisy(c,x,z,6,.05,.06);n=cells(s,l,5,3);col=np.array([rgb(q) for q in('FF8FC0','FFE27A','8CE0FF','FFFFFF','A8F0B0')])[(cells(s,l,5,8)*4.99).astype(int)];return np.where((n<.022)[:,None],col,c)
    def waf(x,z,s,l):u=(s*5)%5;v=((l+20)*5)%5;return noisy(np.where(((u<1)|(v<1))[:,None],rgb('C98A48'),rgb('EDB868')),x,z,6,.05,.08)
    cream=lambda x,z,h,ny,m:noisy(np.where((((x+z)*2).astype(int)%2==0)[:,None],rgb('FFF4E4'),rgb('F8E8D8')),x,z,5,.03,.08)
    rd=roadway(w,cream,choc,line='FFF0DC',kerb=('F2455A','FFFFFF'),cut=waf,pad=('FF6EB4','FFE27A'),start=('FFFFFF','5A3426'))
    # сладости
    def bigcake(q):
        y=cake(q,(0,0,0),'round',5.6,(('s',7,'van'),('c',3,'van'),('s',7,'red'),('c',3,'pink'),('s',6,'van')),'pink',True,6,True,None,3,7,ice_h=.25)
        y2=cake(q,(0,y-.05,0),'round',3.6,(('s',6,'choc'),('c',2,'van'),('s',6,'choc')),'van',True,6,False,None,5,6,ice_h=.2);r=y-.05+y2
        for a,b in ring(4.6,12,.3):berry(q,(a,y,b),3.8)
        for i,(a,b) in enumerate(ring(2.4,9)):rosette(q,(a,r,b),('FF9CC0','FFF6EE')[i%2],3.6)
        for a,b,c in((-.9,.2,'7CC4F2'),(0,-.6,'FFE27A'),(.95,.2,'9FE3C4')):candle(q,(a,r,b),c,5.2)
    def macs(q,cs,k=4.6):
        for i,c in enumerate(cs):macaron(q,(.10*k*math.sin(i*2.2),i*.21*k,.08*k*math.cos(i*1.7)),c,k)
    def cup(q,k=1.3,c='5AB4F2'):
        q.frus(1.5*k,1.75*k,0,.14*k,flat('FFFFFF'),flat('F4EEF8'),n=18);q.frus(.70*k,1.10*k,.12*k,1.75*k,tex(24,8,lambda x,y:rgb(c) if y in(1,2) else rgb('FFFFFF')*(1 if x%12<6 else .97)),None,n=18,k=5/k);q.frus(1.10*k,1.02*k,1.75*k,1.76*k,flat('FFFFFF'),None,n=18);q.disc(0,1.62*k,0,1.02*k,flat('B5683A'),n=18);q.frus(1.02*k,1.05*k,1.60*k,1.76*k,flat('E8E0EC'),None,n=18);torus(q,.46*k,.11*k,flat('FFFFFF'),n=12,m=5,M=rx(math.pi/2),o=(1.15*k,.95*k,0))
    def arch(q,c='FF8AC0'):
        M=rx(math.pi/2);R,r=5.3,1.05;torus(q,R,r,speck('EDB56E',[-14,10],3),n=26,m=10,M=M,o=(0,1.0,0),k=5);torus(q,R,r*1.05,flat(c),n=26,m=12,M=M,o=(0,1.0,.05),arc=(0,6));h=random.Random(2)
        for i in range(90):
            a=h.uniform(0,6.283);b=h.uniform(.35,2.6);v=V3((R+r*1.07*math.cos(b))*math.cos(a),r*1.07*math.sin(b),(R+r*1.07*math.cos(b))*math.sin(-a));n=V3(math.cos(b)*math.cos(a),math.sin(b),-math.cos(b)*math.sin(a));x=np.cross(n,[.3,.9,.2]);x/=np.linalg.norm(x);z=np.cross(x,n);an=h.uniform(0,3);x2=x*math.cos(an)+z*math.sin(an);z2=np.cross(x2,n);q.box(-.20,-.02,-.065,.20,.07,.065,flat(['FFD23F','FFFFFF','6FC6F8','8EE37F','8456E8'][i%5]),M=M@np.stack([x2,n,z2],1),o=V3(0,1.0,.05)+M@v)
    def sugar(q,i=0):
        sg=tex(8,8,lambda x,y:rgb('FFFFFF') if (x*5+y*3)%7 else rgb('E6E0F2'))
        for a,b,c in((-.42,0,0),(.42,0,.06),(0,.8,.03))[:3-i%2]:q.box(-.40,b,-.40,.40,b+.78,.40,sg,M=ry(c*3),o=(a,0,0),k=10)
    def spoon(q):
        c='D6DCEC';q.prism([(x*.95,z*1.5) for x,z in circ(1.0,16)],.02,.16,flat(dk(c,.86)),flat(c));q.prism([(x*.76,z*1.26) for x,z in circ(1.0,16)],.16,.17,flat(c),flat('F2F5FC'));bx(q,-.17,.02,1.4,.17,.20,5.6,c,top='EEF1FA');bx(q,-.30,.02,5.0,.30,.22,6.1,c,top='EEF1FA')
    def carton(q):
        """пакет молока, упавший набок"""
        M=ry(.35)@rz(math.pi/2-.02);f=Px(24,40,'FFFFFF').r(0,0,24,9,'5AB4F2').r(0,34,24,6,'5AB4F2');f.art(8,14,PAWR,{'#':'5AB4F2'});f=f.t();q.box(-2.2,-3.6,-2.2,2.2,3.6,2.2,f,top=flat('FFFFFF'),M=M,o=(0,2.3,0),fit=True);q.prism(rect4(-2.2,2.2,-2.2,2.2),3.6,5.2,flat('5AB4F2'),None,pts1=rect4(-2.2,2.2,-.1,.1),M=M,o=(0,2.3,0));q.box(-2.2,5.1,-.12,2.2,6.0,.12,flat('FFFFFF'),M=M,o=(0,2.3,0))
    def jar(q,c='F2455A',i=0):
        q.frus(1.5,1.6,0,.3,flat('EAF4FA'),None,n=14);q.frus(1.6,1.6,.3,2.6,flat(c),None,n=14);q.frus(1.6,1.3,2.6,3.0,flat('EAF4FA'),None,n=14);q.frus(1.45,1.45,3.0,3.6,tex(16,4,lambda x,y:rgb('F28AA0') if (x//2+y//2)%2 else rgb('FFFFFF')),flat('FAC4CE'),n=14);quad(q,[(1.0,2.2,-1.62),(-1.0,2.2,-1.62),(-1.0,.9,-1.62),(1.0,.9,-1.62)],Px(16,10,'FFF8EC').art(5,2,['.#.#..','######','######','.####.','..##..'],{'#':c}).t(),(0,0,-1),two=False)
    def teapot(q,c='8CD0E8'):
        q.ball(2.6,flat(c),n=16,m=9,sy=.82,o=(0,2.2,0));q.frus(1.3,1.0,4.2,4.5,flat('FFFFFF'),flat(c),n=14);q.ball(.36,flat('FFD23F'),n=8,m=5,o=(0,4.8,0));q.rod((2.2,1.8,0),(3.9,3.9,0),.42,flat(c));torus(q,1.15,.26,flat('FFFFFF'),n=12,m=6,M=rx(math.pi/2),o=(-2.9,2.4,0))
        for i in range(8):a=i/8*6.283;q.ball(.30,flat('FFFFFF' if i%2 else 'FF9AC0'),n=7,m=4,o=(2.55*math.cos(a),2.2,2.55*math.sin(a)))
    w.prop('cake',bigcake);w.prop('arch',arch,floor=False);w.prop('spoon',spoon);w.prop('carton',carton);w.prop('teapot',teapot)
    for i,cs in enumerate((('F7A8C8','A8E3C4','FFDF80'),('C4B1F5','F7A8C8'),('A8E3C4','FFDF80','F7A8C8','C4B1F5'))):w.prop(f'macs{i}',macs,cs)
    for i,c in enumerate(('5AB4F2','FF8AC0')):w.prop(f'cup{i}',cup,1.4,c)
    for i,c in enumerate(('FF9CC0','9FE3C4','FFF3DC')):w.prop(f'cc{i}',lambda q,c:cupcake(q,(0,0,0),c,4.4),c)
    for i,c in enumerate(('7CC4F2','FF8AC0','FFE27A','9FE3C4')):w.prop(f'cand{i}',lambda q,c:candle(q,(0,0,0),c,3.6),c)
    w.prop('straw',lambda q:berryd(q,(0,0,0),3.0,rz(.25)@rx(.15)));w.prop('blue',lambda q:blue(q,(0,0,0),3.0));w.prop('cook',lambda q:fishc(q,(0,0,0),3.4));w.prop('sund',lambda q:sundae(q,(0,0,0),5.6));w.prop('pud',lambda q:pudding(q,(0,0,0),5.2));w.prop('tart',lambda q:tart(q,(0,0,0),5.0));w.prop('don0',lambda q:donut(q,(0,0,0),'FF9CC0',5.2));w.prop('don1',lambda q:donut(q,(0,0,0),'8A5A44',5.2))
    for i in range(2):w.prop(f'sug{i}',sugar,i);w.prop(f'jar{i}',jar,('F2455A','F2A03C')[i])
    for i in range(3):w.prop(f'fan{i}',watcher,i+4,'E8B06A')
    w.prop('gate',gate,4.7,'КОТО-РАЛЛИ','8456E8','F2455A',2.8,1.1);w.prop('left',arrow_sign,True,'F2688A','FFF6EC');w.prop('right',arrow_sign,False,'F2688A','FFF6EC')
    def leg(q):q.frus(1.0,.95,0,6,tex(16,16,lambda x,y:rgb('F2455A') if (x+y)//4%2 else rgb('FFFFFF')),None,n=10,k=4)
    w.prop('leg',leg);ramps(w,c='F2BE74',c2='D8934E',mark='FF6EB4');p=t.main
    q=p.at(3.2);w.put('gate',q[0],q[2],p.yaw(3.2),1,q[1])
    for s in(60,250):q=p.at(s);w.put('arch',q[0],q[2],p.yaw(s),1,q[1])
    w.put('cake',26,-30,0,1.15);w.put('teapot',-54,-24,.5,1.);w.put('spoon',-27,-10,1.2);w.put('spoon',14,14,-.5);w.put('cup0',14,-26,.6);w.put('cup1',-44,14,2.);w.put('sund',12,-42,0);w.put('jar0',-14,-32,.3);w.put('jar1',30,4,-.4,1.2)
    # пакет лежит у молочной реки горлышком к ней
    c1=t.paths[1];q=c1.at(31);best=None
    for sd in(-1,1):
        for l in np.arange(4.,16.,.25):
            u=c1.at(31,sd*l);d=min(w.near([u[0]+a],[u[2]+b],True)[0][0] for a in(-2.4,0,2.4) for b in(-2.4,0,2.4))
            if d>.5 and (best is None or l<best[0]):best=(l,sd,u)
    l,sd,u=best;w.put('carton',u[0],u[2],math.atan2(-(q[2]-u[2]),q[0]-u[0])+math.pi-.35,.62)
    w.pillars('leg',10.)
    corners(w,('left','right'),off=1.4)
    for s in np.arange(16,408,9.5):
        i=int(s/p.ds)%len(p.s)
        if p.over[i]:continue
        sd=1 if int(s/9.5)%2 else -1;q=p.at(s,sd*(p.wl[i]+.75));m=w.near([q[0]],[q[2]],True)[0][0]
        if m>.4:w.put(f'cand{int(s)%4}',q[0],q[2],0,1)
    for n,c,m0,m1,sep in((['cc0','cc1','cc2'],22,2.2,26,5.5),(['macs0','macs1','macs2'],24,2.0,20,5.),(['don0','don1','tart','pud','sund'],22,2.4,30,6.),(['jar0','jar1','cup0','cup1','teapot'],13,6,34,9),(['straw'],34,1.1,14,3.2),(['blue'],30,.9,12,2.6),(['cook','spoon'],14,1.8,22,5.),(['sug0','sug1'],20,1.0,12,3.),(['fan0','fan1','fan2'],16,.9,3.2,4.)):w.scatter(n,c,m0,m1,sep,lambda x,z,h,m:abs(x-CX)<AX-5 and abs(z-CZ)<AZ-5 and milk(np.array([x]),np.array([z]))[0]>1.1,yaw=3.1)
    def cane(q,w):
        """ограждение: карамельные трости"""
        st=tex(8,8,lambda x,y:rgb('F2455A') if (x+y)%8<4 else rgb('FFFFFF'))
        for pi,sd,s,a,b in edges(w,step=2.2):q.rod(a+V3(0,.16,0),b+V3(0,.16,0),.15,st,k=8)
    # края скатерти
    def hem(q):
        t_=tex(16,16,lambda x,y:GN[(x//8)%2+(y//8)%2]);H_=9
        for a,b,n in(((CX-AX,CZ+AZ),(CX+AX,CZ+AZ),(0,0,1)),((CX+AX,CZ+AZ),(CX+AX,CZ-AZ),(1,0,0)),((CX+AX,CZ-AZ),(CX-AX,CZ-AZ),(0,0,-1)),((CX-AX,CZ-AZ),(CX-AX,CZ+AZ),(-1,0,0))):
            l=math.hypot(b[0]-a[0],b[1]-a[1]);m=int(l//12)
            for i in range(m):u=lambda k:(a[0]+(b[0]-a[0])*k/m,a[1]+(b[1]-a[1])*k/m);P,Q=u(i),u(i+1);q.poly([(P[0],-.12,P[1]),(Q[0],-.12,Q[1]),(Q[0],-H_,Q[1]),(P[0],-H_,P[1])],[(0,0),(40,0),(40,30),(0,30)],t_,n,two=True)
    q=w.M.new();hem(q);w.extra.append(q)
    # бабушка смотрит на гонку из-за стола
    def granny(q):
        import race_things;GS=1.15;pt=q.cat((0,-22,0),scale=GS,yaw=0,T=CATS['grey'],hide=('lids','parcel','scooter','cap','bag','leg_l','leg_r','tail'),rot={'body':(.10,0,0),'head':(.10,0,.03)},only=['body','head','ear_l','ear_r']);M,o=pt['head'];sc=tex(8,8,lambda x,y:rgb('FFFFFF') if (x%4==1 and y%4==1) else rgb('E2455C'));B=lambda *a:q.box(*a[:6],F(a[6]),M=M,o=o,k=1)
        B(-6.5,-11,-4.6,6.5,-8.6,5.1,sc)
        for sx in(-1,1):B(min(sx*6.0,sx*6.7),-9,-4.6,max(sx*6.0,sx*6.7),-.6,5.1,sc);B(min(sx*2,sx*6.7),-.8,-5.4,max(sx*2,sx*6.7),.5,-3.4,sc)
        B(-6.5,-9,4.6,6.5,1,5.3,sc);B(-1.6,-.6,-6.4,1.6,1.4,-4.6,'F2566B')
        for sx in(-1,1):
            a,b=sorted((sx*1.2,sx*4.9))
            for u in((a,-7.9,b,-7.3),(a,-3.6,b,-3.0),(a,-7.9,a+.6,-3.0),(b-.6,-7.9,b,-3.0)):B(u[0],u[1],-6.2,u[2],u[3],-5.75,'E8A93A')
        B(-1.3,-6.3,-6.2,1.3,-5.7,-5.75,'E8A93A')
        for sg in(-1,1):q.box(-2.2,-.2,-7.5,2.2,2.4,0,flat('98A2B8'),o=(sg*11,0,0),k=3);q.box(-2.4,-.3,-9.5,2.4,2.5,-7.0,flat('F4F6FC'),o=(sg*11,0,0));[q.box(u-.75,-.35,-10.6,u+.75,1.9,-9.4,flat('F4F6FC'),o=(sg*11,0,0)) for u in(-1.6,0,1.6)]
    w.prop('granny',granny,lamps=[(4,12,-24,(.42,.36,.30),46)],floor=False);w.put('granny',CX+AX+1.5,-34,math.pi/2,1,0.)
    w.bake(land,rd,cane)
    def paw(q):
        """лапа бабушки: ладонь на дороге, рука уходит вверх"""
        fur=tex(16,16,lambda x,y:rgb('98A2B8')*(.92 if (x*3+y*5)%13==0 else 1.05 if (x*7+y)%11==0 else 1));bx(q,-1.25,.05,-1.0,1.25,1.05,1.2,'F4F6FC')
        for u in(-.82,0,.82):bx(q,u-.38,.05,-1.65,u+.38,.85,-.95,'F4F6FC')
        st=tex(16,24,lambda x,y:rgb('98A2B8')*(.78 if y%6<2 else .94 if (x*3+y*5)%13==0 else 1.03));q.rod((0,.7,.8),(0,9,3.4),1.0,st,k=4)
        kn=tex(16,16,lambda x,y:rgb('D8446A')*(.84 if (x+(y//2)*4)%8<2 else 1.08 if y%4==0 else 1));q.rod((0,8.0,3.05),(0,30,10.6),1.55,kn,k=4);q.rod((0,7.6,2.92),(0,9.0,3.38),1.75,tex(8,8,lambda x,y:rgb('F8E8EC')*(.90 if x%2 else 1)),k=4)
    w.solo('paw',paw)
    # кухня вокруг
    b=grad(['F2D49C','FBE4BC','FBE4BC','F6D8A8'],250)
    for x in range(960):
        if x//24%2:b[:182,x]*=.965
    P=Px(960,250);im=Image.fromarray(np.clip(b,0,255).astype('uint8')).convert('RGBA');P.im.paste(im);P.d=ImageDraw.Draw(P.im)
    P.r(0,182,960,4,'8A5A3C');P.r(0,186,960,64,'B9825A')
    for x in range(0,960,32):P.r(x,186,1,64,'9A6A48')
    def window(x,y,wd,h):
        P.r(x-4,y-4,wd+8,h+8,'FFFFFF')
        for j in range(h):P.r(x,y+j,wd,1,mix('6FBEF8','E6F6FF',min(1,j/(h*.7))))
        P.r(x+8,y+12,18,4,'FFFFFF').r(x+12,y+9,10,3,'FFFFFF').r(x+wd-34,y+22,22,4,'FFFFFF')
        for i in range(wd):P.r(x+i,y+h-int(14+5*math.sin(i/9)),1,int(14+5*math.sin(i/9)),'A6DC8A');P.r(x+i,y+h-int(8+3*math.sin(i/6+2)),1,int(8+3*math.sin(i/6+2)),'82C870')
        P.r(x+wd//2-2,y,4,h,'FFFFFF').r(x,y+h//2-2,wd,4,'FFFFFF').r(x-10,y+h+4,wd+20,5,'E6D8D0')
        for i in range(wd+16):
            for j in range(9):P.p(x-8+i,y-12+j,'FFFFFF' if (i//4+j//4)%2 else '5AA6EE')
    window(90,40,92,86);window(560,40,92,86)
    P.r(250,30,130,110,'6FC4B2').r(246,26,138,6,'8ADCCA')
    for y in(62,98,134):P.r(250,y,130,5,'8ADCCA')
    for i,c in enumerate(('FFFFFF','9CC8FF','F4AFB6','FFFFFF','FFE27A','9FE3C4')):x=262+i%3*42;y=36+i//3*36;P.d.ellipse((x,y,x+24,y+24),fill=P.c(c));P.d.ellipse((x+5,y+5,x+19,y+19),fill=P.c('FFFBF2'))
    P.d.ellipse((432,44,484,96),fill=P.c('E8606E'));P.d.ellipse((438,50,478,90),fill=P.c('FFFBF2'));P.d.line((458,70,458,56),fill=P.c('3A2A5C'),width=3);P.d.line((458,70,468,74),fill=P.c('3A2A5C'),width=3)
    P.r(690,34,86,152,'EAF0F8').r(690,34,86,3,'FFFFFF').r(690,92,86,3,'B8C4D8').r(698,60,4,24,'9AA6BC').r(698,104,4,34,'9AA6BC').r(724,52,12,12,'F2566B').r(742,58,10,10,'FFD23F').r(728,110,20,14,'8CD0E8')
    P.r(820,96,110,90,'4FA595').r(814,90,122,8,'F0C795').r(850,60,30,30,'8A94B0').r(845,56,40,6,'A8B0C8')
    for i in range(4):P.r(826+i*26,106,22,74,'5FB5A5')
    b=np.asarray(P.im.convert('RGB')).astype(float);w.sky(b,lo=-.30)
    w.write(('F8DCC0',44,130,.45),(1,.97,.93),far=150)
@amap
def snow(draft):
    t=L['snow']();w=World(t,dict(sun=(-.55,.72,.42),suncol=(.60,.46,.40),up=(.60,.62,.80),dn=(.52,.50,.66),ao=.5,aor=1.0,bounce=.16),draft=draft,seed=21);w.under='8A94B8';p=t.main
    lakeP=p.P[p.rng(262,338)]
    def lake(x,z):return np.hypot((x+52)/22,(z+22)/34)
    def nat(x,z,m,b):
        rim=np.maximum.reduce([smooth((x-78)/30),smooth((-62-x)/26),smooth((-84-z)/26),smooth((z-44)/26)]);h=b+(1.0+3.4*wave(x*.7,z*.7,1)+2.4)*smooth((m-3)/18)+(12+6*wave(x*.8,z*.8,3))*rim;return h
    w.land(nat,blend=6.)
    S=[rgb(c) for c in('F6FAFF','E6F0FC','D2E2F6')]
    def land(x,z,h,ny,m):
        g=wave(x*1.2,z*1.2,2)+.5*wave(x*3,z*3,5);c=np.where((g>.12)[:,None],S[0],np.where((g>-.45)[:,None],S[1],S[2]));rock=ny<.74;c=np.where(rock[:,None],np.where((cells(x,h*1.4,1.1,9)>.5)[:,None],rgb('8C90B4'),rgb('9CA2C4')),c);return noisy(c,x,z,6,.035,.09)
    asp=lambda x,z,s,l:noisy(flatc('7E84A8',len(x)),x,z,5,.06,.09)
    def packed(x,z,s,l):
        """укатанный снег"""
        a=np.abs(np.abs(l)-1.1)<.30;c=np.where(a[:,None],rgb('B4C4E2'),rgb('CCD9F0'));return noisy(c,x,z,5,.05,.10)
    def ice(x,z,s,l):
        n=np.sin(x*.9+1.7*np.sin(z*.6))+np.sin(z*1.1+1.3*np.sin(x*.7));cr=np.abs(n)<.05;c=np.where((n>.9)[:,None],rgb('C8F0FC'),np.where((n>-.3)[:,None],rgb('A4DEF6'),rgb('8CCEF0')));c=np.where(cr[:,None],rgb('E8FBFF'),c);return noisy(c,x,z,5,.05,.05)
    rd=roadway(w,land,packed,line='F2688A',kerb=('3E9CF2','FFFFFF'),surf={ICE:ice},cut=ice,pad=('FF7A3C','FFE27A'),dash=False,start=('FFFFFF','2A3A6A'))
    # предметы
    for i in range(4):w.prop(f'pine{i}',pine,(1.5,1.9,1.2,1.6)[i],True,('3E8C6A','35805F','4A9A78','3E8C6A')[i],i)
    def snowman(q,i=0):
        for y,r in((.42,.55),(1.12,.40),(1.62,.29)):q.ball(r,flat('F8FBFF'),n=10,m=6,o=(0,y,0))
        for sg in(-1,1):
            bx(q,sg*.10-.035,1.66,-.30,sg*.10+.035,1.74,-.25,'2A2440');q.rod((sg*.34,1.2,0),(sg*.85,1.5,-.1),.035,flat('8A5E44'))
            q.prism([(u*.10,v*.05) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))],1.84,2.06,flat('F8FBFF'),None,pts1=[(u*.01,v*.01) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))],o=(sg*.17,0,0))
        q.prism([(.05,.05),(.05,-.05),(-.05,-.05),(-.05,.05)],0,.34,flat('FF9A3C'),None,pts1=[(.005,.005),(.005,-.005),(-.005,-.005),(-.005,.005)],M=rx(-math.pi/2),o=(0,1.62,-.27));q.frus(.33,.33,1.30,1.42,flat(('F2455A','3E9CF2','3EBE6E')[i%3]),None,n=10)
    def chalet(q,i=0):
        lg=tex(16,16,lambda x,y:rgb(('B07A50','A06A5A','8E6A50')[i%3])*(.80 if y%4==3 else 1.06 if y%4==0 else 1));q.box(-1.7,-1.4,-1.3,1.7,1.9,1.3,lg,k=8)
        wn=Px(24,14).r(3,3,5,6,'FFE27A').r(5,3,1,6,'8A5A3C').r(3,6,5,1,'8A5A3C').r(16,3,5,6,'FFE27A').r(18,3,1,6,'8A5A3C').r(16,6,5,1,'8A5A3C').r(10,4,4,10,'7A4A34').t()
        for zz,sg in((-1.31,-1),(1.31,1)):quad(q,[(-sg*1.7,1.9,zz),(sg*1.7,1.9,zz),(sg*1.7,0,zz),(-sg*1.7,0,zz)],wn,(0,0,sg),emi=1.0,two=False)
        q.prism(rect4(-2.05,2.05,-1.7,1.7),1.9,3.4,flat('F4F9FF'),None,flat('8A5E44'),pts1=rect4(-2.0,2.0,-.05,.05));bx(q,.8,2.5,.2,1.25,3.7,.65,'B8A0A0',top='F4F9FF');bx(q,-2.05,1.84,-1.72,2.05,1.96,-1.64,'8A5E44');bx(q,-2.05,1.84,1.64,2.05,1.96,1.72,'8A5E44')
    def icecave(q,W=3.4,l=7.):
        """ледяная арка-тоннель"""
        n=9;t_=speck('A8DCF6',[-14,14,24],4,p=.5)
        for z0 in np.arange(-l/2,l/2-.1,l/4):
            z1=z0+l/4;w_=random.Random(int(z0*10))
            for i in range(n):
                a0,a1=math.pi*i/n,math.pi*(i+1)/n;P=lambda a,r,z:(r*math.cos(a),r*math.sin(a)*1.05-.3,z);r0,r1=W,W+1.5+w_.uniform(-.3,.4);v=[P(a0,r0,z0),P(a1,r0,z0),P(a1,r0,z1),P(a0,r0,z1)];q.poly(v,[(0,0),(12,0),(12,12),(0,12)],t_,-(np.array(v).mean(0)*[1,1,0]),two=True);v=[P(a0,r1,z0),P(a1,r1,z0),P(a1,r1,z1),P(a0,r1,z1)];q.poly(v,[(0,0),(16,0),(16,16),(0,16)],flat('F2F8FF'),np.array(v).mean(0)*[1,1,0],two=True)
                for z_,sg in((z0,-1),(z1,1)):q.poly([P(a0,r0,z_),P(a1,r0,z_),P(a1,r1,z_),P(a0,r1,z_)],[(0,0),(8,0),(8,8),(0,8)],t_,(0,0,sg),two=True)
            for i in range(3):a=math.pi*(.25+.25*i);x,y=W*math.cos(a),W*math.sin(a)*1.05-.3;q.frus(.02,.16,-.8,0,flat('D8F4FF'),None,n=5,o=(x,y,z0+l/8))
    def crystal(q,i=0):
        h=random.Random(i)
        for _ in range(4):a=h.uniform(0,6.28);d=h.uniform(0,.5);k=h.uniform(.7,1.5);q.frus(.26*k,.20*k,0,1.0*k,flat('8CD8F6'),None,n=5,M=rz(h.uniform(-.35,.35))@rx(h.uniform(-.35,.35)),o=(d*math.cos(a),-.1,d*math.sin(a)));M=rz(0)
        q.frus(.34,.26,-.1,1.7,flat('B8ECFC'),None,n=5);q.frus(.26,.01,1.7,2.3,flat('E8FBFF'),None,n=5)
    def igloo(q):
        q.ball(1.7,tex(16,16,lambda x,y:rgb('EAF4FF')*(.88 if y%5==4 or (x+(y//5)*4)%8==7 else 1)),n=14,m=6,y0=0,k=5);q.box(-.7,0,-2.3,.7,1.1,-1.2,flat('DCEBFA'));bx(q,-.45,0,-2.32,.45,.85,-2.30,'2A3A6A')
    def banner(q,c='F2455A',c2='FFFFFF'):
        for x in(-1.4,1.4):q.rod((x,0,0),(x,2.0,0),.06,flat('8A84A8'))
        tt=Px(28,10,c);tt.art(3,2,PAWR,{'#':c2}).art(18,2,PAWR,{'#':c2});quad(q,[(1.4,1.95,-.03),(-1.4,1.95,-.03),(-1.4,.95,-.03),(1.4,.95,-.03)],tt.t(),(0,0,-1),two=False);quad(q,[(-1.4,1.95,.03),(1.4,1.95,.03),(1.4,.95,.03),(-1.4,.95,.03)],flat(dk(c)),(0,0,1),two=False)
    for i in range(3):w.prop(f'sman{i}',snowman,i);w.prop(f'hut{i}',chalet,i);w.prop(f'fan{i}',watcher,i+2,'B07A50')
    for i in range(2):w.prop(f'cry{i}',crystal,i+3);w.prop(f'rock{i}',rock,'9CA2C4',i+5,1.1,.8,9,'F4F9FF');w.prop(f'stand{i}',stand,*(('3E7CD8','3468BC'),('F2455A','D83A50'))[i],'F4F9FF',i+3);w.prop(f'ban{i}',banner,('F2455A','3E9CF2')[i])
    w.prop('cave',icecave);w.prop('igloo',igloo);w.prop('gate',gate,4.9,'КОТО-РАЛЛИ','3E7CD8','F2455A');w.prop('left',arrow_sign,True);w.prop('right',arrow_sign,False);w.prop('lamp',lampost,'5A5278','FFE9A8')
    ramps(w,c='D8ECFA',c2='A8CCE8',mark='F2455A');q=p.at(3.2);w.put('gate',q[0],q[2],p.yaw(3.2),1,q[1])
    for s,l,n in((-10,7.3,0),(10,7.3,1),(24,7.3,0),(226,-7.6,1),(250,8.4,0),(262,8.8,1)):w.along(f'stand{n}',s%p.len,l,math.pi/2*(-1 if l<0 else 1))
    c1=t.paths[1]
    for s in(24,33,42,51,60,69,78,86):q=c1.at(s);w.put('cave',q[0],q[2],c1.yaw(s),1,q[1])
    for s,l in((60,-6),(84,6.2),(128,-6),(170,-6.2),(196,6.6),(300,8.6),(310,8.8),(348,-6),(388,6)):w.along(f'fan{int(s)%3}',s,l,math.pi/2*(-1 if l<0 else 1))
    for s in np.arange(30,420,31.):
        i=int(s/p.ds)%len(p.s);sd=1 if int(s)%2 else -1;q=p.at(s,sd*(p.wl[i]+.8))
        if w.near([q[0]],[q[2]],True)[0][0]>.4:w.put('lamp',q[0],q[2],p.yaw(s)+math.pi/2*sd,1)
    corners(w,('left','right'))
    for s in(110,160,205,280,330,365):
        i=int(s/p.ds);q=p.at(s,-(p.wl[i]+1.4))
        if w.near([q[0]],[q[2]],True)[0][0]>.8:w.put(f'ban{int(s)%2}',q[0],q[2],p.yaw(s)-math.pi/2)
    w.put('igloo',-58,-24,1.6,1.2);w.put('igloo',-60,-12,1.9,.9)
    gentle=lambda x,z:w.norm(np.array([x]),np.array([z]))[0,1]
    for i in range(3):w.scatter([f'hut{i}'],4,3.4,16,9,lambda x,z,h,m:gentle(x,z)>.94,yaw=3.1)
    w.scatter(['pine0','pine1','pine2','pine3'],150,2.0,40,3.0,lambda x,z,h,m:gentle(x,z)>.72,yaw=3.1)
    w.scatter(['cry0','cry1'],16,1.2,10,4.5,None,yaw=3.1);w.scatter(['sman0','sman1','sman2'],14,1.2,8,5.,lambda x,z,h,m:gentle(x,z)>.93,yaw=3.1);w.scatter(['rock0','rock1'],26,1.6,26,4.5,None,yaw=3.1,k=(.7,1.8))
    def bank(q,w):
        """снежный вал вдоль дороги с красными вешками"""
        for n,(pi,sd,s,a,b) in enumerate(edges(w,step=2.6)):
            d=b-a;l=math.hypot(d[0],d[2]);side=V3(-d[2]/l,0,d[0]/l)*.30
            for u in(-1,1):q.poly([a+V3(0,.42,0),b+V3(0,.42,0),b+side*u+V3(0,-.12,0),a+side*u+V3(0,-.12,0)],[(0,0)]*4,flat('F4F9FF'),side*u+V3(0,.25,0),two=True)
            if n%3==0:bx(q,-.05,.3,-.05,.05,1.05,.05,'F2455A',o=a);bx(q,-.055,.7,-.055,.055,.88,.055,'FFFFFF',o=a)
    w.bake(land,rd,bank)
    def ball(q):q.ball(1.05,speck('F2F8FF',[-22,-10,4],5,p=.55),n=14,m=9,k=6);[q.box(-.10,-.10,.92,.10,.10,1.10,flat('B07A50'),M=ry(a)@rx(b_)) for a,b_ in((0,.3),(1.7,-.5),(3.4,.9),(4.6,-.2))]
    w.solo('snowball',ball)
    b=grad(['1E2A6A','3A4C9A','6E7CC4','B49AD0','F0B4C4','FCD8C8'],200);stars(b,260,4,.55)
    X=np.arange(960)/960*2*np.pi;yy=np.arange(200)[:,None]
    for k,(c,y0,am,wd) in enumerate((('5CF2B8',118,13,24),('8CF2E0',136,9,16),('C48CF2',100,10,18))):
        cy=y0+am*np.sin(X*2+k*1.7)+am*.5*np.sin(X*5+k);d=(cy-yy)/wd;g=np.where(d>0,np.exp(-d*1.3),np.exp(d*7))*(.34+.16*np.sin(X*9+k*2)+.10*np.sin(X*31+k));g=np.floor(np.clip(g,0,1)*8)/8;b=b*(1-g[...,None])+rgb(c)*g[...,None]
    ridge(b,192,34,'8A92C8',3,snow='F4E8F4',sharp=1.0,shade=.90);ridge(b,197,18,'A8AEDA',9,snow='FFF4F6',sharp=1.0,shade=.93);w.sky(b,lo=-.05)
    w.write(('DCD6EE',30,104,.66),(.97,.96,1.04),far=125)
NEON=dict(CY='5CE8F2',MG='FF6EB4',YE='FFE27A',GR='8CF2A4',VI='B08CFF')
@amap
def neon(draft):
    CY,MG,YE,GR,VI=[NEON[k] for k in('CY','MG','YE','GR','VI')];t=L['neon']();w=World(t,dict(sun=(.3,1,.4),suncol=(.16,.13,.22),up=(.62,.54,.84),dn=(.50,.36,.66),ao=.5,aor=1.1,bounce=.12),draft=draft,seed=31,k_land=6,k_far=2);w.under='2A2250';p=t.main
    TX=-22.                                                                    # здесь ходит поезд
    def nat(x,z,m,b):return np.zeros_like(x)-.02+np.where(np.maximum(np.abs(x)-104,np.abs(z+28)-92)>0,-3.,0)
    w.land(nat,blend=3.)
    def land(x,z,h,ny,m):
        a=((np.floor(x/2).astype(int)+np.floor(z/2).astype(int))&1)==0;c=np.where(a[:,None],rgb('3E3570'),rgb('362E64'));g=(np.abs(((x+1)%4)-1)<.09)|(np.abs(((z+1)%4)-1)<.09);c=np.where(g[:,None],rgb('51478C'),c);n=wave(x*2,z*2,3);c=np.where((n>.42)[:,None],c*.72+rgb('5A2A7A')*.28,c)
        r=np.abs(x-TX);c=np.where((r<2.0)[:,None],rgb('2A2450'),c);c=np.where(((r<1.7)&((z%1.2)<.45))[:,None],rgb('4A4080'),c);c=np.where((np.abs(r-.95)<.10)[:,None],rgb('8C86C8'),c);return noisy(c,x,z,5,.06,.06)
    def asp(x,z,s,l):
        c=flatc('4A4080',len(x));n=wave(x*2.6,z*2.6,1)+.6*wave(x*6,z*6,4);c=np.where((n>.55)[:,None],rgb('7A4A96'),np.where((n<-.75)[:,None],rgb('3A5A9A'),c));return noisy(c,x,z,5,.07,.08)
    def alley(x,z,s,l):u=(np.floor(s*1.6)+np.floor((l+20)*1.6)).astype(int)&1;return noisy(np.where((u==0)[:,None],rgb('6A4A86'),rgb('5C4078')),x,z,5,.06,.08)
    rd0=roadway(w,land,asp,line='D8F4FF',kerb=(MG,'5A2A7A'),cut=alley,pad=('1E6A8C','5CF2FF'),start=('FFFFFF','1A1238'),kper=2.)
    def rd(pi,s,l,x,z):
        C=rd0(pi,s,l,x,z);i=np.clip(np.round(s/t.paths[pi].ds).astype(int),0,len(t.paths[pi].s)-1);hw=t.paths[pi].hw[i];al=np.abs(l);C[((al>hw-.24)&(al<hw-.11))&(pi==0),4]=1
        k=(al>hw)&(al<=hw+.40)&(pi==0);C[k,:3]=np.where((l[k]<0)[:,None],rgb(MG),rgb(CY));C[k,4]=1;q=(pi==0)&(np.abs(x-TX)<2.2)&(np.abs(z-21)<6);C[q&(al<hw),:3]=np.where((((x[q&(al<hw)]+z[q&(al<hw)])*2).astype(int)%2==0)[:,None],rgb('FFD23F'),rgb('2A2450'));q2=q&(np.abs(np.abs(x-TX)-.95)<.12);C[q2,:3]=rgb('B8B4E8');return C
    # город
    def facade(c,seed,W_,H_):
        h=random.Random(seed);P=Px(W_,H_,c);b_=rgb(c)
        for y in range(H_):
            if y%5==4:P.r(0,y,W_,1,b_*.76)
        for y in range(1,H_-2,5):
            for x in range(1,W_-1,3):
                u=h.random();cc=h.choice(['FFD978','FFB86B','8CE8FF','FF9CD6','C9B4FF']) if u<.36 else b_*1.35 if u<.66 else None
                if cc is not None:P.r(x,y,2,2,cc)
        return P.t()
    def tower(q,c,seed,wd,dp,h,e,top=0,k=4):
        for (ax,az,bx_,bz,n,l) in((-wd,-dp,wd,-dp,(0,0,-1),2*wd),(wd,-dp,wd,dp,(1,0,0),2*dp),(wd,dp,-wd,dp,(0,0,1),2*wd),(-wd,dp,-wd,-dp,(-1,0,0),2*dp)):
            t_=facade(c,seed+int(n[0]*3+n[2]*5),int(l*k),int(h*k));P=[(bx_,h,bz),(ax,h,az),(ax,0,az),(bx_,0,bz)];q.poly(P,[(0,0),(t_.shape[1],0),(t_.shape[1],t_.shape[0]),(0,t_.shape[0])],t_,n,emi=.92 if n[2]<0 else .74 if n[0] else .62)
        q.poly([(-wd,h,-dp),(wd,h,-dp),(wd,h,dp),(-wd,h,dp)],[(0,0)]*4,flat(rgb(c)*.6),(0,1,0),emi=1)
        for x in(-wd,wd):
            for z in(-dp,dp):bx(q,x-.09,0,z-.09,x+.09,h,z+.09,e,emi=1.15,cast=False)
        for a_ in((-wd,-dp,wd,-dp),(-wd,dp,wd,dp),(-wd,-dp,-wd,dp),(wd,-dp,wd,dp)):bx(q,min(a_[0],a_[2])-.09,h-.06,min(a_[1],a_[3])-.09,max(a_[0],a_[2])+.09,h+.12,max(a_[1],a_[3])+.09,e,emi=1.2,cast=False)
        if top==0:
            for sg in(-1,1):q.prism([(u*.9,v*.5) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))],h,h+1.9,flat(rgb(c)*1.5),None,pts1=[(u*.05,v*.05) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))],o=(sg*wd*.6,0,0),emi=1)
        elif top==1:bx(q,-.07,h,-.07,.07,h+3,.07,'5A4C96',emi=1);q.ball(.18,flat('FF5A78'),n=6,m=4,o=(0,h+3.1,0),emi=1.3)
        else:
            t_=paw_t('FFFFFF',e,15,4);quad(q,[(1.8,h+3.9,0),(-1.8,h+3.9,0),(-1.8,h+.3,0),(1.8,h+.3,0)],t_,(0,0,-1),emi=1.1);bx(q,-.1,h,-.02,.1,h+.4,.1,'5A4C96',emi=1)
    NW=['2B2358','33246A','232A62','3A2260','1F2C58']
    for i in range(9):h=(13,18,24,10,16,21,28,12,19)[i];w.prop(f'tow{i}',tower,NW[i%5],i*17,(3.0,2.6,3.4,3.6,2.4,3.2,2.8,4.0,3.0)[i],(3.0,3.4,2.8,3.0,2.6,3.0,3.2,3.2,3.6)[i],h,(CY,MG,VI,YE,GR)[i%5],i%3,floor=False)
    def shop(q,i=0):
        c=(MG,CY,YE,GR)[i%4];wall=NW[(i+1)%5];q.box(-2.2,0,-1.2,2.2,3.0,1.2,flat(rgb(wall)*1.15),emi=.9);wn=Px(40,14,'FFE9C8')
        for j,cc in enumerate(('F2688A','5AB4F2','8ED37F','FFB43C','B48CF0','F2688A','5AB4F2')):wn.r(2+j*5,14-6-(j*3)%5,4,6+(j*3)%5,cc)
        wn.r(0,0,40,1,'FFFFFF').r(19,0,2,14,wall);quad(q,[(1.9,1.7,-1.22),(-1.9,1.7,-1.22),(-1.9,.25,-1.22),(1.9,.25,-1.22)],wn.t(),(0,0,-1),emi=1.0,two=False);name=('РЫБА','КАФЕ','СУШИ','МУР-БАР')[i%4];quad(q,[(1.8,2.85,-1.24),(-1.8,2.85,-1.24),(-1.8,1.95,-1.24),(1.8,1.95,-1.24)],sign(name,c,'1A1238',edge=c),(0,0,-1),emi=1.12,two=False);bx(q,-2.3,1.74,-1.9,2.3,1.86,-1.2,c,emi=1.0,cast=False)
    def vsign(q,i=0):
        txt=('КИНО','24/7','МУР','КОТО')[i%4];c=(MG,YE,CY,GR)[i%4];q.rod((0,0,0),(0,5.4,0),.10,flat('5A4C96'),emi=1);n=len(txt);P=Px(12,n*9+3,'1A1238')
        for j,ch in enumerate(txt):P.text(2,2+j*9,ch,c,'p8')
        P.r(0,0,12,1,c).r(0,n*9+2,12,1,c).r(0,0,1,n*9+3,c).r(11,0,1,n*9+3,c);tt=P.t();h_=n*.95
        for sg in(-1,1):quad(q,[(-sg*.62,5.4,sg*.06),(sg*.62,5.4,sg*.06),(sg*.62,5.4-h_,sg*.06),(-sg*.62,5.4-h_,sg*.06)],tt,(0,0,sg),emi=1.12,two=False)
    def holo(q):
        """светящийся котик над крышами"""
        P=['..##.......##..','.#..#.....#..#.','.#...#####...#.','.#...........#.','#.............#','#...##...##...#','#...##...##...#','#......#......#','#....#.#.#....#','.#....#.#....#.','..###########..'];tt=Px(15,11).art(0,0,P,{'#':'8CF2FF'}).t();tt[...,3]=np.where(tt[...,3]>0,215,0);quad(q,[(-4,7,0),(4,7,0),(4,0.4,0),(-4,0.4,0)],tt,(0,0,1),emi=1.1,a=.99);bx(q,-1.2,0,-.6,1.2,.35,.6,'4A4080',emi=1)
    def stall(q,i=0):
        c=(MG,YE,CY)[i%3];bx(q,-1.1,0,-.5,1.1,.85,.5,'8A5E84',top='C9A2D8');[bx(q,x-.05,.8,-.5,x+.05,2.0,-.4,'5A4C96') for x in(-1.05,1.05)];tt=tex(16,4,lambda x,y:rgb(c) if x//2%2 else rgb('FFFFFF'));q.poly([(-1.3,2.1,.6),(1.3,2.1,.6),(1.3,1.75,-.9),(-1.3,1.75,-.9)],[(0,0),(16,0),(16,4),(0,4)],tt,(0,1,-.2),two=True,emi=.95)
        for j in range(5):q.ball(.15,flat(('FFB43C','F2688A','8ED37F')[(i+j)%3]),n=7,m=4,o=(-.8+j*.4,.97,0))
        q.ball(.13,flat('FFE9A8'),n=7,m=4,o=(0,1.65,-.3),emi=1.2,cast=False)
    def garland(q,W=3.0):
        for sg in(-1,1):q.rod((sg*W,0,0),(sg*W,4.2,0),.08,flat('5A4C96'),emi=1)
        for i in range(12):x=-W+2*W*(i+.5)/12;y=4.1-.7*(1-(x/W)**2);q.ball(.14,flat((YE,MG,CY,GR)[i%4]),n=6,m=4,o=(x,y,0),emi=1.2,cast=False)
    for i in range(4):w.prop(f'shop{i}',shop,i,floor=False);w.prop(f'vs{i}',vsign,i,floor=False)
    for i in range(3):w.prop(f'stall{i}',stall,i);w.prop(f'fan{i}',watcher,i+1,'5A4C96')
    for i in range(2):w.prop(f'stand{i}',stand,*(('5A2A8C','4A2276'),('1E5A8C','1A4A74'))[i],'8C7AD0',i+7)
    w.prop('garl',garland,floor=False);w.prop('holo',holo,floor=False);w.prop('gate',gate,5.0,'КОТО-РАЛЛИ','1A1238',MG,3.0,1.2,1.12,CY,CY);w.prop('left',arrow_sign,True,MG,'1A1238',.55,1.12);w.prop('right',arrow_sign,False,MG,'1A1238',.55,1.12)
    def leg(q):q.box(-.55,0,-.55,.55,6,.55,flat('3A3068'));[bx(q,sg*.56-.03,0,-.12,sg*.56+.03,6,.12,VI,emi=1.1,cast=False) for sg in(-1,1)]
    w.prop('leg',leg);ramps(w,c='3A5A9A',c2='2A3A7A',mark=CY,emi=1.25);q=p.at(3.2);w.put('gate',q[0],q[2],p.yaw(3.2),1,q[1]);w.pillars('leg',12.,1.5)
    for s,l,n in((-10,-7.4,0),(12,-7.4,1),(26,-7.4,0),(300,-7.4,1),(420,7.4,0)):w.along(f'stand{n}',s%p.len,l,math.pi/2*(-1 if l<0 else 1))
    c1=t.paths[1]
    for s in(14,20,26,32,38):w.along('garl',s,0,0,1,1,y='road')
    for i,(s,l) in enumerate(((13,3.9),(17,-3.9),(23,3.9),(29,-3.9),(35,3.9),(41,-3.9),(46,3.9))):
        q=c1.at(s,l)
        if w.near([q[0]],[q[2]])[0][0]>1.1:w.along(f'stall{i%3}',s,l,math.pi/2*(-1 if l<0 else 1),1,1)
    corners(w,('left','right'))
    nr=lambda x,z:abs(x-TX)>5.5
    for s in np.arange(34,446,9.):
        i=int(s/p.ds)%len(p.s)
        for sd in(-1,1):
            q=p.at(s,sd*(p.wl[i]+2.3))
            if p.over[i] or w.near([q[0]],[q[2]],True)[0][0]<1.9 or not nr(q[0],q[2]):continue
            u=w.rnd.randrange(9)
            if any(math.hypot(q[0]-a[1],q[2]-a[3])<4.6 for a in w.places):continue
            w.put(f'shop{u%4}' if u<5 else f'vs{u%4}',q[0],q[2],p.yaw(s)+math.pi/2*sd)
    for s in(150,176,208,232):q=p.at(s,9);w.put('holo',q[0],q[2],p.yaw(s)+math.pi,1.2,q[1]+2.)
    w.scatter([f'tow{i}' for i in range(9)],74,5.2,46,8.4,lambda x,z,h,m:nr(x,z) and abs(x)<100 and -116<z<60,yaw=.0,k=(.9,1.25))
    w.scatter(['fan0','fan1','fan2'],18,.9,2.6,4.5,lambda x,z,h,m:nr(x,z),yaw=3.1)
    def rail(q,w):
        for pi,sd,s,a,b in edges(w,step=2.4):
            c=(MG if sd<0 else CY) if pi==0 else YE;bx(q,-.08,-.3,-.08,.08,.44,.08,'4A4080',o=a);q.rod(a+V3(0,.46,0),b+V3(0,.46,0),.055,flat(c),emi=1.15,cast=False);q.rod(a+V3(0,.20,0),b+V3(0,.20,0),.03,flat(rgb(c)*.6),emi=1.0,cast=False)
    w.lamps=[]
    w.bake(land,rd,rail)
    def train(q):
        """вагон: 8 единиц вдоль z"""
        side=Px(64,20,'E8ECFA').r(0,13,64,3,MG).r(0,16,64,4,'3A3068')
        for x in range(4,60,9):side.r(x,4,6,6,'FFE9A8')
        side=side.t();q.box(-1.25,.35,-4,1.25,3.0,4,flat('C8CCE8'))
        for sg in(-1,1):quad(q,[(sg*1.27,3.0,sg*4),(sg*1.27,3.0,-sg*4),(sg*1.27,.35,-sg*4),(sg*1.27,.35,sg*4)],side,(sg,0,0),emi=1.0,two=False)
        for z,sg in((-4.02,-1),(4.02,1)):quad(q,[(-sg*1.25,3.0,z),(sg*1.25,3.0,z),(sg*1.25,.35,z),(-sg*1.25,.35,z)],Px(20,20,'E8ECFA').r(3,4,14,6,'2A2450').r(4,5,5,4,'8CE8FF').r(11,5,5,4,'8CE8FF').r(2,14,3,3,'FFF3B0').r(15,14,3,3,'FFF3B0').r(0,18,20,2,MG).t(),(0,0,sg),emi=1.05,two=False)
        for sg in(-1,1):q.prism([(u*.35,v*.25) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))],3.0,3.6,flat('E8ECFA'),None,pts1=[(u*.03,v*.03) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))],o=(sg*.7,0,-3.4))
        for z in(-2.8,-1.6,1.6,2.8):bx(q,-1.05,0,z-.4,1.05,.6,z+.4,'2A2450')
    w.solo('train',train)
    def barrier(q):
        """шлагбаум с огнями у переезда"""
        bx(q,-.18,0,-.18,.18,1.5,.18,'4A4080');bx(q,-.42,1.5,-.12,.42,1.85,.12,'1A1238');[q.ball(.13,flat('FF3A5A'),n=8,m=5,o=(sg*.24,1.67,-.14),emi=1.3) for sg in(-1,1)]
    w.solo('barrier',barrier)
    def shutter(q):
        """закрытые ворота рынка"""
        tt=Px(40,24,'5A2A8C')
        for y in range(0,24,3):tt.r(0,y,40,1,'7A3CB4').r(0,y+2,40,1,'44206C')
        tt.art(16,8,PAWR,{'#':YE});quad(q,[(-2.4,2.9,0),(2.4,2.9,0),(2.4,0,0),(-2.4,0,0)],tt.t(),(0,0,1),emi=1.0)
    w.solo('shutter',shutter);w.solo('garlgate',garland,2.6)
    b=grad(['0E0830','1E1056','4A1A82','A03498','FF6E9E'],200);stars(b,330,3,.62);cx,cy,R=300,176,50;yy,xx=np.mgrid[0:200,0:960];sun=(xx-cx)**2+(yy-cy)**2<R*R
    for sg in(-1,1):ax=cx+sg*31;sun|=(yy>cy-R-16)&(yy<cy-R+33)&(np.abs(xx-ax-sg*(cy-R+33-yy)*.16)<(yy-(cy-R-16))*.42)
    tq=np.clip((yy-(cy-R-17))/(2*R+17),0,1)[...,None];sc=rgb('FFE27A')*(1-tq)+rgb('FF3F96')*tq;st=(yy>cy+2)&(((yy-cy)%9)<1+(yy-cy)/16);b=np.where((sun&~st)[...,None],sc,b)
    for sg in(-1,1):
        for dx in range(-7,8):dy=int((dx/7)**2*-4);b[cy-16-dy-1:cy-14-dy,cx+sg*22+dx]=rgb('B0306E')
    for a_,c_ in((-4,0),(-3,1),(-2,1),(-1,0),(0,-1),(1,0),(2,1),(3,1),(4,0)):b[cy-7+c_:cy-5+c_,cx+a_]=rgb('B0306E')
    h=random.Random(8);x=0
    while x<960:
        wd=h.randint(14,34);hh=h.randint(18,62);c=rgb(NW[h.randrange(5)])*.8;b[200-hh:,x:x+wd]=c
        for yw in range(200-hh+3,198,5):
            for xw in range(x+2,min(958,x+wd-2),4):
                if h.random()<.34:b[yw:yw+2,xw:xw+2]=rgb(h.choice(['FFD978','8CE8FF','FF9CD6','C9B4FF']))*.8
        x+=wd+h.randint(0,3)
    w.sky(b,lo=-.03);w.write(('3A1E68',24,100,.62),(.86,.80,1.02),far=120)
LAVA=-4.3
@amap
def mine(draft):
    t=L['mine']();w=World(t,dict(sun=(.5,.8,.35),suncol=(.46,.35,.30),up=(.60,.53,.74),dn=(.66,.43,.42),ao=.6,aor=1.1,bounce=.22),draft=draft,seed=41);w.under='6A4A3A';p=t.main
    LK=((-19,-26,8.5,9.5),(-54,-23,8,9),(-20,8,13,12),(12,5,6.5,11),(6,-26,7,7),(-38,-52,8,6))
    def lake(x,z):return np.min(np.stack([np.hypot((x-a)/c,(z-b)/d) for a,b,c,d in LK]),0)+.18*wave(x*2.4,z*2.4,3)
    def nat(x,z,m,b):
        wall=smooth((m-2.2)/9)*(5.5+2.6*wave(x*1.5,z*1.5,1))+smooth((m-16)/16)*(8+4*wave(x,z,2));k=lake(x,z);h=b+.4+wall;return np.where(k<1.25,h+(np.minimum(h,LAVA-2.2)-h)*smooth((1.25-k)/.30),h)
    w.pit=(2.4,9.);w.canyon=LAVA-2.;w.land(nat,blend=4.5)
    R=[rgb(c) for c in('6E5A78','5E4C6A','4E4060')]
    def land(x,z,h,ny,m):
        g=wave(x*1.6,h*2+z*1.6,2);c=np.where((g>.2)[:,None],R[0],np.where((g>-.3)[:,None],R[1],R[2]));st=(np.floor(h*1.1+wave(x*2,z*2,7)*1.3).astype(int)&1)==0;c=np.where((ny<.8)[:,None],np.where(st[:,None],rgb('7A5E74'),rgb('5C4866')),c);hot=np.clip((LAVA+1.9-h)/2.0,0,1);c=lerp3(c,rgb('F2703C'),hot*.75);o=cells(x,h*2+z,4.4,11);c=np.where((o>.9935)[:,None],rgb('5CE8F2'),np.where((o<.005)[:,None],rgb('FFD23F'),c));return noisy(c,x,z,6,.08,.10)
    def dirt(x,z,s,l):a=np.abs(np.abs(l)-1.15)<.24;return noisy(np.where(a[:,None],rgb('8A6E72'),rgb('9C8082')),x,z,5,.08,.12)
    def planks(x,z,s,l):u=(s*1.6)%1;c=np.where((u<.10)[:,None],rgb('5E4234'),np.where(((np.floor(s*1.6).astype(int))%3==0)[:,None],rgb('A87850'),rgb('B8865A')));c=np.where((np.abs(np.abs(l)-2.0)<.08)[:,None],rgb('6A4A3A'),c);return noisy(c,s,l,6,.06,.10)
    rd=roadway(w,land,dirt,line='FFE9C8',kerb=('F2A83C','3A3048'),surf={4:planks},cut=planks,pad=('F2453A','FFE27A'),start=('FFFFFF','3A3048'),dash=False)
    def crystals(q,c,i=0,k=1.):
        h=random.Random(i);b_=rgb(c)
        for _ in range(5):
            a=h.uniform(0,6.28);d=h.uniform(.1,.6)*k;u=h.uniform(.7,1.7)*k;M=rz(h.uniform(-.45,.45))@rx(h.uniform(-.45,.45));o=(d*math.cos(a),-.1,d*math.sin(a));q.frus(.20*u,.16*u,0,1.0*u,flat(tuple(b_*.9)),None,n=5,M=M,o=o,emi=.95);q.frus(.16*u,.01,1.0*u,1.45*u,flat(tuple(b_+(255-b_)*.45)),None,n=5,M=M,o=o,emi=1.05)
        q.frus(.30*k,.24*k,-.1,2.0*k,flat(c),None,n=5,emi=1.0);q.frus(.24*k,.01,2.0*k,2.7*k,flat(tuple(b_+(255-b_)*.5)),None,n=5,emi=1.1)
    for i,c in enumerate(('5CE8F2','FF6EB4','8CF2A4','FFC23A')):w.prop(f'cry{i}',crystals,c,i,1.15)
    wd=tex(16,16,lambda x,y:rgb('9A6E4C')*(.80 if x%5==4 else 1.06 if x%5==0 else 1))
    def frame(q,W=4.6,H=4.4):
        """крепь: столбы, балка и фонарь"""
        for sg in(-1,1):bx(q,sg*W-.28,-.6,-.28,sg*W+.28,H,.28,wd);q.rod((sg*W,H-1.3,0),(sg*(W-1.3),H,0),.16,wd)
        bx(q,-W-.5,H,-.34,W+.5,H+.55,.34,wd);q.rod((0,H,0),(0,H-.5,0),.03,flat('3A3048'));bx(q,-.20,H-1.0,-.20,.20,H-.5,.20,'FFE27A',emi=1.2);bx(q,-.24,H-.52,-.24,.24,H-.42,.24,'3A3048')
    def cart(q,load=True):
        bx(q,-.72,.35,-.95,.72,1.15,.95,'7A7C98',top='3A3048');bx(q,-.80,1.08,-1.03,.80,1.20,1.03,'9AA0B8')
        for sg in(-1,1):
            for z in(-.6,.6):q.frus(.26,.26,0,.12,flat('3A3452'),flat('8A8CA8'),n=10,M=rz(-sg*math.pi/2),o=(sg*.60,.26,z))
        if load:
            h=random.Random(4)
            for i in range(9):q.box(-.2,-.2,-.2,.2,.2,.2,flat(('5CE8F2','FFD23F','FF6EB4','8A7A9A')[i%4]),M=ry(h.uniform(0,3))@rx(h.uniform(0,3)),o=(h.uniform(-.45,.45),1.2+h.uniform(0,.25),h.uniform(-.7,.7)),emi=1.0 if i%4<3 else 0)
    def barrel(q,c='E2455A'):
        q.frus(.42,.48,0,.55,flat(c),None,n=10);q.frus(.48,.42,.55,1.1,flat(c),flat(dk(c)),n=10)
        for y in(.18,.86):q.frus(.47,.47,y,y+.09,flat('3A3048'),None,n=10)
        quad(q,[(.24,.80,-.50),(-.24,.80,-.50),(-.24,.32,-.50),(.24,.32,-.50)],paw_t('FFE27A',c,9,1),(0,0,-1),two=False)
    def tower(q):
        for a in(-1,1):
            for b_ in(-1,1):q.rod((a*1.3,-1,b_*1.3),(a*.9,5.4,b_*.9),.14,wd)
        for y in(1.4,3.4):
            for sg in(-1,1):q.rod((-1.15,y,sg*1.15),(1.15,y+.9,sg*1.1),.09,wd);q.rod((sg*1.15,y,-1.15),(sg*1.1,y+.9,1.15),.09,wd)
        bx(q,-1.4,5.3,-1.4,1.4,5.6,1.4,wd);q.prism(rect4(-1.7,1.7,-1.7,1.7),7.4,8.6,flat('7A4A5E'),None,flat('4A3048'),pts1=rect4(-.05,.05,-.05,.05));[bx(q,a*1.2-.08,5.6,b_*1.2-.08,a*1.2+.08,7.4,b_*1.2+.08,wd) for a in(-1,1) for b_ in(-1,1)];bx(q,-.25,6.3,-.25,.25,6.8,.25,'FFE27A',emi=1.2);fan(q,(.6,5.6,-.6),'grey','tools',1)
    def shroom(q,c='5CE8F2',k=1.):
        for x,z,u in((0,0,1.),(.55,.2,.6),(-.45,.3,.7)):q.frus(.12*u*k,.10*u*k,0,.75*u*k,flat('E8DCF0'),None,n=7,o=(x*k,0,z*k));q.ball(.42*u*k,flat(c),n=10,m=4,sy=.7,y0=0,o=(x*k,.70*u*k,z*k),emi=.95)
    def lamp(q):q.rod((0,0,0),(0,2.2,0),.10,wd);q.rod((0,2.1,0),(0,2.1,-.7),.07,wd);bx(q,-.17,1.55,-.87,.17,1.98,-.53,'FFE27A',emi=1.2);bx(q,-.20,1.96,-.90,.20,2.05,-.50,'3A3048')
    def dyno(q):
        for i,(x,y) in enumerate(((-.17,.16),(.17,.16),(0,.44))):q.frus(.16,.16,-.45,.45,flat('F2453A'),flat('FFD8C8'),flat('FFD8C8'),n=8,M=rx(math.pi/2),o=(x,y,0))
        bx(q,-.36,.05,-.08,.36,.64,.08,'3A3048')
    w.prop('frame',frame,floor=False);w.prop('cartp',cart);w.prop('tower',tower);w.prop('lamp',lamp);w.prop('dyno',dyno);w.prop('gate',gate,4.4,'КОТО-РАЛЛИ','7A3A4A','F2A83C',2.9,1.1,0,'FFD23F','FFE27A')
    for i,c in enumerate(('E2455A','3E8CD8')):w.prop(f'bar{i}',barrel,c)
    for i,c in enumerate(('5CE8F2','C48CF2')):w.prop(f'shr{i}',shroom,c,1.3)
    for i in range(3):w.prop(f'rock{i}',rock,('6E5A78','7A5E74','5E4C6A')[i],i+8,1.2,1.1);w.prop(f'fan{i}',watcher,i+3,'9A6E4C')
    for i in range(2):w.prop(f'stand{i}',stand,*(('9A6E4C','835B40'),('7A4A5E','683E50'))[i],'C9A27A',i+5)
    w.prop('left',arrow_sign,True,'3A3048','FFC23A',.55,.9);w.prop('right',arrow_sign,False,'3A3048','FFC23A',.55,.9)
    def leg(q):
        for x in(-.8,.8):bx(q,x-.18,0,-.18,x+.18,6,.18,wd)
        for y in(1.2,3.2):q.rod((-.8,y,0),(.8,y+1.4,0),.10,wd)
    w.prop('leg',leg);ramps(w,c='B8865A',c2='7A5238',mark='FFE27A');q=p.at(3.2);w.put('gate',q[0],q[2],p.yaw(3.2),1,q[1]);w.pillars('leg',8.,1.6)
    for s in(32,38,44,102,108,114,120,308,314,320):q=p.at(s);w.put('frame',q[0],q[2],p.yaw(s),1,q[1])
    c1=t.paths[1]
    for s in(12,60):q=c1.at(s);w.put('frame',q[0],q[2],c1.yaw(s),.72,q[1])
    for s,l,n in((-11,-7.,0),(10,7.,1),(150,-7,0),(352,7,1)):w.along(f'stand{n}',s%p.len,l,math.pi/2*(-1 if l<0 else 1))
    corners(w,('left','right'),off=1.4)
    for s in np.arange(20,410,17.):
        i=int(s/p.ds)%len(p.s);sd=1 if int(s/17)%2 else -1;q=p.at(s,sd*(p.wl[i]+.7))
        if p.over[i] or w.near([q[0]],[q[2]],True)[0][0]<.3 or w.h(np.array([q[0]]),np.array([q[2]]))[0]<q[1]-1:continue
        w.put('lamp',q[0],q[2],p.yaw(s)+math.pi/2*sd)
    for x,z in((-66,-70),(30,20),(-8,-48),(-70,10)):w.put('tower',x,z,w.rnd.uniform(0,6))
    dry=lambda x,z,h,m:h>LAVA+.6
    w.scatter(['cry0','cry1','cry2','cry3'],64,1.3,22,3.6,dry,yaw=3.1,k=(.6,1.5));w.scatter(['rock0','rock1','rock2'],50,1.2,26,3.8,dry,yaw=3.1,k=(.6,2.0));w.scatter(['shr0','shr1'],30,1.0,9,3.,dry,yaw=3.1);w.scatter(['bar0','bar1','cartp','dyno'],30,.9,5,3.4,dry,yaw=3.1);w.scatter(['fan0','fan1','fan2'],12,.9,2.8,5.,dry,yaw=3.1)
    h=w.rnd;w.lamps=[(a,LAVA+1.2,b_,(.95,.42,.14),max(c,d)+7) for a,b_,c,d in LK]
    def ropes(q,w):
        for pi,sd,s,a,b in edges(w,step=2.4):
            bx(q,-.11,-.4,-.11,.11,.72,.11,wd,o=a);bx(q,-.13,.66,-.13,.13,.76,.13,'F2A83C',o=a);m=(a+b)/2+V3(0,.36,0)
            for u,v in((a+V3(0,.58,0),m),(m,b+V3(0,.58,0))):q.rod(u,v,.045,flat('C9A27A'))
    w.bake(land,rd,ropes)
    r=np.random.RandomState(4);T=np.zeros((48,48,4),np.float32);T[...,:3]=rgb('F2602E');T[...,3]=255
    for _ in range(46):y,x,l=r.randint(48),r.randint(48),r.randint(3,9);T[y,(x+np.arange(l))%48,:3]=rgb(('FF9A3C','FFC23A','D8452A','FFE27A')[r.randint(4)])
    w.solo('lava',sheet,T,10.,24)
    def geyser(q):
        """столб лавы: рисуется растянутым вверх"""
        for r0,r1,y0,y1,c,e in((1.05,.70,0,1.2,'F2602E',1.05),(.70,.55,1.2,3.0,'FF9A3C',1.1),(.55,.85,3.0,3.7,'FFC23A',1.2)):q.frus(r0,r1,y0,y1,flat(c),flat('FFE27A'),n=9,emi=e,cast=False)
        for i in range(7):a=i/7*6.283;q.ball(.24,flat(('FFC23A','FF9A3C')[i%2]),n=6,m=4,o=(1.0*math.cos(a),3.3+.3*(i%3),1.0*math.sin(a)),emi=1.2,cast=False)
    w.solo('geyser',geyser)
    def vent(q):
        """жерло на дороге: видно, где рванёт"""
        n=10
        for i in range(n):a0,a1=i/n*6.283,(i+1)/n*6.283;q.poly([(1.15*math.cos(a0),.02,1.15*math.sin(a0)),(1.15*math.cos(a1),.02,1.15*math.sin(a1)),(0,.02,0)],[(0,0)]*3,flat('4A3044' if i%2 else '5A3A4C'),(0,1,0),emi=1,cast=False,two=True)
        for i in range(5):a=i/5*6.283+.3;q.poly([(.95*math.cos(a-.16),.03,.95*math.sin(a-.16)),(.95*math.cos(a+.16),.03,.95*math.sin(a+.16)),(0,.03,0)],[(0,0)]*3,flat('FF9A3C'),(0,1,0),emi=1.1,cast=False,two=True)
    w.solo('vent',vent);w.solo('cart',cart)
    b=grad(['0E0A24','1E1238','3A1A4A','6A2A4E','A8443E','E87A3C'],200);stars(b,160,9,.5)
    for i,(x,y,k) in enumerate(((80,120,22),(260,96,30),(430,130,18),(610,104,28),(800,124,24),(900,86,18),(520,72,20))):puffcloud(b,x,y,k,('6A3A5A','5A2E50','3E2044'),i)
    ridge(b,196,44,'3A2040',5,sharp=1.1,shade=.86);ridge(b,199,20,'2A1834',12,sharp=1.1,shade=.86)
    for cx in(180,690):                                                        # вулкан дымит
        for y in range(120,199):wd_=int((y-118)*.75)+5;b[y,cx-wd_:cx+wd_]=rgb('4A2444' if y%7 else '5A2E4C')
        for y in range(120,178):u=int(2+1.2*math.sin(y*.4));b[y,cx-u+int(3*math.sin(y*.15)):cx+u+int(3*math.sin(y*.15))]=rgb('FF9A3C' if y%5 else 'FFE27A')
        b[116:121,cx-5:cx+6]=rgb('FFC23A')
    w.sky(b,lo=-.05);w.write(('5A2A48',24,92,.62),(1.0,.90,.92),far=112)
@amap
def orbit(draft):
    CY,MG,YE,GR,VI=[NEON[k] for k in('CY','MG','YE','GR','VI')];t=L['orbit']();w=World(t,dict(sun=(-.45,1,.45),suncol=(.52,.48,.48),up=(.62,.62,.82),dn=(.46,.40,.66),ao=.45,aor=1.0,bounce=.10),draft=draft,seed=51,k_road=11);w.under='3A3E78';p=t.main
    w.land(lambda x,z,m,b:np.full_like(x,-40.));w.H[:]=-40;w.skip=lambda x,z,h:True;w.ground=lambda x,z:0.
    def land(x,z,h,ny,m):return flatc('5A629C',len(x))
    def deck(x,z,s,l):
        u=(s*.5)%1;v=((l+20)*.5)%1;c=np.where(((u<.05)|(v<.05))[:,None],rgb('5C669E'),np.where(((np.floor(s*.5)+np.floor((l+20)*.5)).astype(int)&1==0)[:,None],rgb('8892C8'),rgb('7E88BE')));bolt=(np.abs(u-.12)<.03)&(np.abs(v-.12)<.03);c=np.where(bolt[:,None],rgb('5C669E'),c);return noisy(c,x,z,6,.04,.05)
    tube=lambda x,z,s,l:np.where(((np.floor(s*1.2)).astype(int)&1==0)[:,None],rgb('8456E8'),rgb('5A3AC8'))
    rd0=roadway(w,lambda x,z,h,ny,m:flatc('4E5690',len(x)),deck,line='FFFFFF',kerb=(CY,CY),cut=tube,pad=(MG,'FFF0FC'),start=('FFFFFF','2A2E5C'),dash=True)
    def rd(pi,s,l,x,z):
        C=rd0(pi,s,l,x,z);q=t.paths[pi];i=np.clip(np.round(s/q.ds).astype(int),0,len(q.s)-1);hw=q.hw[i];al=np.abs(l);k=(al>hw)&(al<=hw+.40)&(pi==0);op=np.where(l<0,(q.open[i]&1)>0,(q.open[i]&2)>0);C[k,:3]=np.where(op[k][:,None],np.where(((s[k]*1.).astype(int)%2==0)[:,None],rgb('FF5A6E'),rgb('FFE27A')),np.where((l[k]<0)[:,None],rgb(MG),rgb(CY)));C[k,4]=1;return C
    def aster(q,i=0,c='8A7A9E',k=1.):
        """астероид с кратерами; верх плоский"""
        h=random.Random(i);n,m=9,6;V=[[None]*n for _ in range(m+1)]
        for j in range(m+1):
            a=math.pi*(j/m-.5)
            for u in range(n):t_=u/n*2*math.pi;R=k*h.uniform(.82,1.12) if 0<j<m else k*.8;V[j][u]=V3(R*math.cos(a)*math.cos(t_)*1.2,R*math.sin(a)*.85,R*math.cos(a)*math.sin(t_))
        tt=speck(c,[-16,12],i,p=.45)
        for j in range(m):
            for u in range(n):
                P=[V[j+1][u],V[j+1][(u+1)%n],V[j][(u+1)%n],V[j][u]];nn=np.cross(P[2]-P[0],P[1]-P[3]);ce=sum(P)/4;nn=nn if nn@ce>0 else -nn;q.poly(P,[(0,0),(8,0),(8,8),(0,8)],tt,nn,two=True)
        for _ in range(3):a=h.uniform(0,6.28);r_=k*.55;q.frus(.20*k,.14*k,0,.05*k,flat(dk(c,.72)),flat(dk(c,.60)),n=8,M=rz(-1.0*math.cos(a))@rx(1.0*math.sin(a)),o=(r_*math.cos(a)*1.25,k*.52,r_*math.sin(a)))
    def ufo(q,k=1.,c='E8ECF6'):
        q.frus(1.5*k,.7*k,0,.36*k,flat('C9CFE8'),flat(c),flat('7A82A8'),n=14);q.frus(.9*k,1.5*k,-.26*k,0,flat('9AA2C8'),None,flat('5C6490'),n=14);fan(q,(0,.30*k,0),'cream','games',1,1.1/32*k)
        for i in range(8):t_=i/8*6.283;q.box(1.3*k*math.cos(t_)-.1*k,-.02*k,1.3*k*math.sin(t_)-.1*k,1.3*k*math.cos(t_)+.1*k,.14*k,1.3*k*math.sin(t_)+.1*k,flat((YE,MG,CY)[i%3]),emi=1.2,cast=False)
        q.ball(.86*k,flat('A8E8F8'),n=10,m=5,o=(0,.36*k,0),y0=0,a=.30,emi=1,cast=False)
    def sat(q,k=1.):
        M=rz(.25);q.box(-.3*k,-.3*k,-.4*k,.3*k,.3*k,.4*k,flat('E8D9A0'),M=M);pn=tex(16,8,lambda X,Y:rgb('3E62C8')*(1.35 if X%4==0 or Y%4==0 else 1))
        for sg in(-1,1):a,b_=sorted((sg*.4*k,sg*2.2*k));q.box(a,-.45*k,-.03,b_,.45*k,.03,pn,M=M,k=8/k)
        q.frus(.05*k,.5*k,.3*k,.6*k,flat('FFFFFF'),flat('D8DCEC'),n=10,M=M)
    def hoop(q,R=5.0,c=CY):
        n=20;P=[(R*math.cos(i/n*2*math.pi),R*math.sin(i/n*2*math.pi)+.6,0) for i in range(n+1)]
        for a,b_ in zip(P,P[1:]):q.rod(a,b_,.17,flat(c),emi=1.15,cast=False)
        for i in range(0,n,5):u=P[i];q.box(u[0]-.40,u[1]-.40,-.32,u[0]+.40,u[1]+.40,.32,flat('4A5088'),top=flat('7A82BC'));bx(q,u[0]-.16,u[1]-.16,.30,u[0]+.16,u[1]+.16,.36,YE,emi=1.15,cast=False);bx(q,u[0]-.16,u[1]-.16,-.36,u[0]+.16,u[1]+.16,-.30,YE,emi=1.15,cast=False)
    def module(q,i=0):
        """отсек станции"""
        c=('E8ECF6','F6E9D0')[i%2];q.frus(1.5,1.5,-3,3,flat(c),flat('B8C0DC'),flat('B8C0DC'),n=14,M=rx(math.pi/2));[q.frus(1.62,1.62,a,a+.25,flat((MG,CY)[i%2]),None,n=14,M=rx(math.pi/2)) for a in(-2.2,1.9)]
        for a in(-.9,.6):q.ball(.42,flat('FFE9A8'),n=8,m=4,o=(1.30,.55,a),emi=1.1);q.ball(.42,flat('FFE9A8'),n=8,m=4,o=(-1.30,.55,a),emi=1.1)
        pn=tex(16,8,lambda X,Y:rgb('3E62C8')*(1.35 if X%4==0 or Y%4==0 else 1))
        for sg in(-1,1):a,b_=sorted((sg*1.5,sg*5.6));q.box(a,-.05,-1.0,b_,.05,1.0,pn,k=5)
        bx(q,-.06,1.5,-.06,.06,3.0,.06,'B8C0DC');q.ball(.16,flat('FF5A78'),n=6,m=4,o=(0,3.05,0),emi=1.3)
    def rocket(q):
        q.frus(.9,1.1,0,2.6,flat('F4F6FC'),None,n=12);q.frus(1.1,.8,2.6,4.2,flat('F4F6FC'),None,n=12);q.frus(.8,.05,4.2,5.8,flat('F2455A'),None,n=12);q.ball(.42,flat('8CE0FF'),n=8,m=5,o=(0,3.0,-.85));q.frus(.7,.9,-.5,0,flat('5A6090'),None,flat('2A2E5C'),n=12)
        for i in range(4):q.prism([(.1,.9),(.1,2.0),(-.1,2.0),(-.1,.9)],-.6,.4,flat('F2455A'),None,pts1=[(.1,.9),(.1,1.0),(-.1,1.0),(-.1,.9)],M=ry(i*math.pi/2+.78))
    def astro(q,i=0):
        aster(q,i+60,('8A7A9E','9A829A','7C7296')[i%3],1.25);fan(q,(0,.92,0),COATS[(i+1)%4],KN[i%3],i%3,1.5/32);q.ball(.52,flat('CFEFFF'),n=12,m=7,o=(0,2.06,-.02),a=.24,emi=1.1,cast=False)
    for i in range(4):w.prop(f'ast{i}',aster,i+3,('8A7A9E','9A829A','7C7296','A08AA0')[i],(1.6,2.4,1.1,3.4)[i],floor=False)
    w.prop('ufo0',ufo,1.1,floor=False);w.prop('ufo1',ufo,.8,'FFD8EC',floor=False);w.prop('sat',sat,1.3,floor=False);w.prop('hoop0',hoop,5.0,CY,floor=False);w.prop('hoop1',hoop,5.0,MG,floor=False);w.prop('rocket',rocket,floor=False)
    for i in range(2):w.prop(f'mod{i}',module,i,floor=False)
    for i in range(3):w.prop(f'astro{i}',astro,i,floor=False)
    w.prop('gate',gate,4.6,'КОТО-РАЛЛИ','2A2E5C',MG,3.0,1.1,1.05,YE,'FFFFFF');w.prop('left',arrow_sign,True,MG,'2A2E5C',.55,1.1,floor=False);w.prop('right',arrow_sign,False,MG,'2A2E5C',.55,1.1,floor=False)
    ramps(w,c='8892C8',c2='5C669E',mark=MG,emi=1.2);q=p.at(3.2);w.put('gate',q[0],q[2],p.yaw(3.2),1,q[1])
    for s,n in((18,1),(84,0),(160,1),(294,0),(366,1)):q=p.at(s+4);w.put(f'hoop{n}',q[0],q[2],p.yaw(s+4),1,q[1])
    n=len(p.s);k=np.convolve(np.r_[p.k[-4:],p.k,p.k[:4]],np.ones(9)/9,'valid')
    for i in range(0,n,7):                                                      # щиты снаружи поворотов, где есть борт
        if abs(k[i])>1/22. and not p.gap[i]:
            sd=-1 if k[i]>0 else 1
            if p.open[i]&(1 if sd<0 else 2):continue
            q=p.at(p.s[i],sd*(p.wl[i]+.75));w.put('left' if k[i]<0 else 'right',q[0],q[2],p.yaw(p.s[i])+math.pi-sd*.35,1,q[1]-.3)
    def ring(q,c='8456E8'):
        """кольцо кротовой норы: светящийся обод"""
        n=16;P=[(2.3*math.cos(i/n*2*math.pi),1.0+2.3*math.sin(i/n*2*math.pi),0) for i in range(n+1)]
        for a,b_ in zip(P,P[1:]):q.rod(a,b_,.085,flat(c),emi=1.15,cast=False)
    for i,c in enumerate(('8456E8','FF8AD8','5CE8F2')):w.prop(f'ring{i}',ring,c,floor=False)
    c1=t.paths[1]
    for i,s in enumerate(np.arange(9,c1.len-6,2.6)):q=c1.at(s);w.put(f'ring{i%3}',q[0],q[2],c1.yaw(s),1,q[1])
    h=w.rnd;done=[]
    def free(x,z,y,r_):
        d=np.hypot(w.S[:,0]-x,w.S[:,2]-z);j=(d<r_+w.Wl+1.2)&(np.abs(w.S[:,1]-y)<r_+3.6);return not j.any() and all((x-a)**2+(z-b_)**2+(y-c)**2>(r_+d_+1)**2 for a,b_,c,d_ in done)
    for names,cnt,r_,lo,hi in ((['astro0','astro1','astro2'],26,1.6,-.6,.8),(['ast0','ast1','ast2'],58,2.6,-4,5),(['ast3'],16,4.2,-9,6),(['mod0','mod1'],9,5.6,-3,5),(['sat'],8,3.,2,8),(['ufo0','ufo1'],10,2.,1.5,6),(['rocket'],4,3.,-3,3)):
        c_=0
        for _ in range(cnt*60):
            if c_>=cnt:break
            i=h.randrange(n);sd=h.choice((-1,1));d=p.wl[i]+r_+h.uniform(1.4,4 if names[0]=='astro0' else 26);q=p.at(p.s[i],sd*d);y=q[1]+h.uniform(lo,hi)
            if not free(q[0],q[2],y,r_):continue
            done.append((q[0],q[2],y,r_));c_+=1;w.put(h.choice(names),q[0],q[2],p.yaw(p.s[i])+math.pi/2*sd if names[0]=='astro0' else h.uniform(0,6),1,y)
    def rail(q,w):
        for pi,sd,s,a,b in edges(w,step=2.4,off=.05,paths=(0,)):
            c=MG if sd<0 else CY;bx(q,-.09,-.4,-.09,.09,.46,.09,'5A629C',o=a);q.rod(a+V3(0,.48,0),b+V3(0,.48,0),.06,flat(c),emi=1.15,cast=False);q.rod(a+V3(0,.22,0),b+V3(0,.22,0),.035,flat('FFFFFF'),emi=1.0,cast=False)
    w.bake(land,rd,rail)
    w.solo('meteor',aster,5,'B07A6A',1.0)
    def tail(q):
        q.frus(.9,.05,.4,3.6,flat('FF9A3C'),None,n=9,emi=1.1,a=.75,cast=False);q.frus(.6,.04,.4,2.4,flat('FFE27A'),None,n=9,emi=1.2,a=.9,cast=False)
    w.solo('meteor_tail',tail)
    def portal(q,c='8456E8',c2='FF8AD8',c3='5A3AC8',c4='FFFFFF'):
        """вход в кротовую нору"""
        n=20
        for r0,r1,cc,z in((2.5,2.1,c2,0),(2.1,1.6,c,.05),(1.6,1.0,c3,.10),(1.0,.0,c4,.15)):
            for i in range(n):a0,a1=i/n*6.283,(i+1)/n*6.283;P=[(r0*math.cos(a0),1.4+r0*math.sin(a0)*.92,z),(r0*math.cos(a1),1.4+r0*math.sin(a1)*.92,z),(r1*math.cos(a1),1.4+r1*math.sin(a1)*.92,z),(r1*math.cos(a0),1.4+r1*math.sin(a0)*.92,z)];q.poly(P,[(0,0)]*4,flat(cc if (i//2)%2 else tuple(rgb(cc)*.82)),(0,0,1),emi=1.1,two=True,cast=False)
    w.solo('portal',portal);w.solo('portal_off',portal,'3A3E78','5C669E','2A2E62','1A1C48')
    from courier_things import orb as _o
    H_=270;b=grad(['0A0A2E','121046','1E1660','2E1E78','241868','141046'],H_);stars(b,1150,8,1.);yy,xx=np.mgrid[0:H_,0:960]
    for cx,cy,sx_,sy_,c,a_,sd in((130,110,170,60,'8A3AC8',.60,1),(420,150,190,60,'2E7AC8',.5,2),(290,190,170,46,'E05AA8',.42,3),(660,120,150,60,'C84A9A',.45,6),(860,170,170,60,'2E7AC8',.45,7)):
        rr=np.random.RandomState(sd);no=np.zeros((H_,960),np.float32)
        for u in(8,16,32):no+=cv2.resize(rr.rand(H_//u+2,960//u+2).astype(np.float32),(960,H_),interpolation=cv2.INTER_CUBIC)*u/32
        dx=(xx-cx+480)%960-480;v=np.floor(np.clip((no/no.max()-.38)*2.1,0,1)*np.exp(-((dx/sx_)**2+((yy-cy)/sy_)**2))*a_*7)/7;b=b*(1-v[...,None])+rgb(c)*v[...,None]
    def ball(b,cx,cy,R,c,bands=()):
        d=np.hypot(xx-cx,yy-cy);m=d<R;nx,ny=(xx-cx)/R,(yy-cy)/R;nz=np.sqrt(np.clip(1-nx**2-ny**2,0,1));l=np.floor(np.clip(nx*-.5+ny*-.6+nz*.62,0,1)*6)/6;base=np.ones((H_,960,3))*rgb(c)
        for y0,y1,cc in bands:z_=(ny+.10*nx+.03*np.sin(nx*9)>y0)&(ny+.10*nx+.03*np.sin(nx*9)<y1);base=np.where(z_[...,None],rgb(cc),base)
        return np.where(m[...,None],base*(.42+.72*l)[...,None],b)
    def ringq_(b,cx,cy,back):
        rot=-.24;X=(xx-cx)*math.cos(rot)+(yy-cy)*math.sin(rot);Y=-(xx-cx)*math.sin(rot)+(yy-cy)*math.cos(rot)
        for a_,b_,wd_,cl in((88,20,.055,'FFE9C0'),(78,18,.04,'C88AE0'),(98,22,.03,'8CC8FF')):u=(np.abs(np.hypot(X/a_,Y/b_)-1)<wd_)&((Y<0) if back else (Y>=0));b[u]=rgb(cl)*(.75 if back else 1)
    X0,Y0,R0=470,82,46;ringq_(b,X0,Y0+7,True)
    for sg in(-1,1):ax=X0+sg*31;e=(yy>Y0-R0-17)&(yy<Y0-24)&(np.abs(xx-ax+sg*((Y0-24)-yy)*-.12)<(yy-(Y0-R0-17))*.46);b[e]=rgb('F2A65A');e=(yy>Y0-R0-7)&(yy<Y0-27)&(np.abs(xx-ax)<(yy-(Y0-R0-7))*.30);b[e]=rgb('FFB3C6')
    b=ball(b,X0,Y0,R0,'FFC46E',((-.62,-.42,'F2A04A'),(-.2,.02,'FFD98A'),(.34,.55,'F2A04A'),(.72,.86,'E8883C')))
    for sg in(-1,1):
        for dx in range(-6,7):dy=int((dx/6)**2*-4);b[Y0-5+dy:Y0-3+dy,X0+sg*17+dx]=rgb('6A3A2A')
        b[Y0+3:Y0+6,X0+sg*28-3:X0+sg*28+4]=rgb('FF8FA8')
    for a_,c_ in((-4,0),(-3,1),(-2,1),(-1,0),(0,-1),(1,0),(2,1),(3,1),(4,0)):b[Y0+4+c_:Y0+6+c_,X0+a_]=rgb('6A3A2A')
    ringq_(b,X0,Y0+7,False);b=ball(b,170,96,22,'FFE27A',((-.3,-.05,'E8C050'),(.3,.5,'E8C050')));b=ball(b,790,110,30,'5AB4F2',((-.5,-.1,'7CD88A'),(.2,.5,'7CD88A')));b=ball(b,640,60,13,'FF9AC0',((-.2,.2,'FFC0D8'),))
    w.sky(b,lo=-.50);w.write(('241C6C',34,130,.45),(1,1,1.04),far=150)
if __name__=='__main__':
    a=sys.argv[1:];d='draft' in a
    for n in [q for q in a if q!='draft'] or MAPS:MAPS[n](d)
