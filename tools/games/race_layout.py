"""Трассы «Кото-ралли»: осевые линии, ширина, покрытие, трамплины, срезки, препятствия. Отсюда берут геометрию и картинка
(race_world.py), и сама игра (файлы race/<трасса>.trk). Едем в сторону роста s; x — вправо, z — на зрителя, y — вверх."""
import numpy as np,math,struct,os
from scipy.interpolate import CubicSpline
IDS=('coast','table','snow','neon','mine','orbit')
ROAD,ICE,SAND,GRASS,WOOD=0,1,2,3,4                                            # покрытия
class Path:
    tube=gate=0
    """линия с шагом около единицы: P — точки, T — вперёд, R — вправо, hw — полуширина дороги, wl и wr — докуда пускает стена"""
    def __init__(p,pts,closed=True,verge=1.5,ends=None):
        C=np.array([(*q,2.8)[:4] if len(q)==3 else q[:4] for q in pts],float);p.closed=closed
        D=C if not closed else np.vstack([C,C[:1]]);c=np.r_[0,np.cumsum(np.sqrt(np.hypot(*np.diff(D[:,:2],axis=0).T)))]
        cs=CubicSpline(c,D,bc_type='periodic' if closed else ((1,ends[0]*c[1]),(1,ends[1]*(c[-1]-c[-2]))));u=np.linspace(0,c[-1],6000);q=cs(u);l=np.r_[0,np.cumsum(np.hypot(*np.diff(q[:,:2],axis=0).T))]
        p.len=l[-1];n=p.n=int(round(p.len));p.ds=p.len/n;s=np.arange(n if closed else n+1)*p.ds;w=np.interp(s,l,u);q=cs(w);p.P=q[:,[0,2,1]];p.hw=q[:,3];p.s=s
        d=cs(w,1)[:,:2];d/=np.linalg.norm(d,axis=1)[:,None];p.T=np.stack([d[:,0],0*d[:,0],d[:,1]],1);p.R=np.stack([-d[:,1],0*d[:,0],d[:,0]],1);p.at_=[float(np.interp(k,u,l)) for k in c[:len(C)]]
        m=len(p.s);p.wl=p.hw+verge;p.wr=p.hw+verge;p.surf=np.zeros(m,int);p.open=np.zeros(m,int);p.gap=np.zeros(m,int);p.over=np.zeros(m,int);p.bank=np.zeros(m);p.dy=np.zeros(m)
        a=np.unwrap(np.arctan2(p.T[:,0],-p.T[:,2]));p.k=np.gradient(a)/p.ds if not closed else (np.roll(np.unwrap(np.r_[a,a[0]+round((a[-1]-a[0])/2/np.pi)*2*np.pi])[1:],0)-a)/p.ds
    def rng(p,a,b):
        """номера точек от a до b (по кругу)"""
        if not p.closed:return np.where((p.s>=a)&(p.s<=b))[0]
        a%=p.len;b%=p.len;return np.where((p.s>=a)&(p.s<=b))[0] if a<=b else np.where((p.s>=a)|(p.s<=b))[0]
    def at(p,s,lat=0,up=0):
        i=s/p.ds;m=len(p.s)
        if p.closed:i%=m;a=int(i)%m;b=(a+1)%m
        else:i=min(max(i,0),m-1.001);a=int(i);b=a+1
        t=i-int(i);f=lambda q:q[a]*(1-t)+q[b]*t;return f(p.P)+f(p.R)*lat+np.array([0,up+lat*f(p.bank),0])
    def yaw(p,s):
        i=s/p.ds;m=len(p.s);a=int(i)%m if p.closed else int(min(max(i,0),m-1));T=p.T[a];return math.atan2(-T[0],-T[2])
    def slope(p,s):return (p.at(s+.6)[1]-p.at(s-.6)[1])/1.2
class Layout:
    def __init__(t,id_,loop,cuts=(),**k):
        m=k.get('scale',1.);z=lambda P:[(q[0]*m,q[1]*m,*q[2:]) for q in P];t.id=id_;t.main=Path(z(loop),True,k.get('verge',1.5));t.paths=[t.main];t.k=k;p=t.main
        for c in cuts:                                                       # срезка: уходит с дороги у отметки a (на la вбок) и возвращается у b
            a,b,la,lb,h=c['a'],c['b'],c['la'],c['lb'],c.get('hw',1.7);e=lambda s,l:(*p.at(s,l)[[0,2,1]],h);T=lambda s,k:np.array([-math.sin(p.yaw(s)),-math.cos(p.yaw(s)),p.slope(s),0])*k
            q=Path([e(a,la),*[(*w[:3],w[3] if len(w)>3 else h) for w in z(c['pts'])],e(b,lb)],False,c.get('verge',.7),(T(a,c.get('ka',1.)),T(b,c.get('kb',1.))));q.a,q.b=a,b;q.tube=c.get('tube',0);q.gate=c.get('gate',0);t.paths.append(q)
        for w,path,a,b,v in k.get('zones',()):
            p=t.paths[path];i=p.rng(a,b);{'surf':p.surf,'open':p.open,'gap':p.gap,'over':p.over}[w][i]=v
        for path,side,a,b,v in k.get('walls',()):p=t.paths[path];i=p.rng(a,b);w=p.wl if side<0 else p.wr;w[i]=p.hw[i]+v
        t.boxes=k.get('boxes',());t.fish=k.get('fish',());t.pads=k.get('pads',());t.ramps=k.get('ramps',());t.haz=k.get('haz',());t.grav=k.get('grav',1.);t.start=k.get('start',0.)
    def check(t):
        p=t.main;r=1/max(1e-9,np.abs(p.k).max());print(f'{t.id}: длина {p.len:.0f}, самый крутой радиус {r:.1f}, по высоте {p.P[:,1].min():.1f}..{p.P[:,1].max():.1f}, уклон до {np.abs(np.diff(p.P[:,1])).max():.2f}, поле {np.ptp(p.P[:,0]):.0f}x{np.ptp(p.P[:,2]):.0f}')
        n=len(p.s)
        for q in t.paths[1:]:print(f'   срезка {q.a:.0f}→{q.b:.0f}: по дороге {(q.b-q.a)%p.len:.0f}, напрямик {q.len:.0f}, радиус {1/max(1e-9,np.abs(q.k).max()):.1f}',[(r[1],round(q.len)) for r in t.ramps if t.paths[r[0]] is q],'дыры',q.s[q.gap>0][[0,-1]] if q.gap.any() else '')
        for i in range(n):
            if abs(p.k[i])>1/7.6 and abs(p.k[i])>=abs(p.k[i-1]) and abs(p.k[i])>=abs(p.k[(i+1)%n]):print(f'   крутой поворот s={p.s[i]:.0f} радиус {1/abs(p.k[i]):.1f}')
        D=np.hypot(p.P[:,None,0]-p.P[None,:,0],p.P[:,None,2]-p.P[None,:,2]);w=np.maximum(p.wl,p.wr);gap=np.abs(p.s[:,None]-p.s[None]);gap=np.minimum(gap,p.len-gap);near=(D<w[:,None]+w[None]+1.0)&(gap>22)&(np.abs(p.P[:,None,1]-p.P[None,:,1])<2.6);i,j=np.where(near)
        if len(i):k=np.argmin(D[i,j]);print('   дорога рядом с собой: s=%.0f и s=%.0f, %.1f'%(p.s[i[k]],p.s[j[k]],D[i[k],j[k]]),'всего',len(i)//2)
    def plot(t,f,k=8):
        import cv2
        p=t.main;lo=p.P.min(0)-14;hi=p.P.max(0)+14;S=lambda q:(int((q[0]-lo[0])*k),int((q[2]-lo[2])*k));im=np.full((int((hi[2]-lo[2])*k),int((hi[0]-lo[0])*k),3),60,np.uint8)
        for j,q in enumerate(t.paths):
            n=len(q.s)
            for i in range(n if q.closed else n-1):
                e=(i+1)%n;c=[(150,130,130),(235,220,160),(150,210,240),(110,190,110),(90,130,180)][q.surf[i]] if not q.gap[i] else (30,30,30)
                for w0,w1,cc in((q.wl,q.wr,(90,130,90) if not q.open[i] else (60,60,90)),(q.hw,q.hw,c)):cv2.fillPoly(im,[np.array([S(q.P[i]-q.R[i]*w0[i]),S(q.P[i]+q.R[i]*w1[i]),S(q.P[e]+q.R[e]*w1[e]),S(q.P[e]-q.R[e]*w0[e])])],cc)
        for j,q in enumerate(t.paths):
            for s in np.arange(0,q.len,10):
                a=q.at(s);cv2.circle(im,S(a),2,(255,255,255),-1)
                if s%20==0:cv2.putText(im,f'{s:.0f}'+('' if j==0 else 'ab'[j-1]),S(q.at(s,q.hw[0]+2.5)),0,.42,(255,255,255),1);cv2.putText(im,f'{a[1]:.1f}',S(q.at(s,-q.hw[0]-4.5)),0,.32,(200,200,90),1)
        for r in t.ramps:cv2.circle(im,S(t.paths[r[0]].at(r[1],r[2])),8,(255,90,255),2)
        for r in t.pads:cv2.circle(im,S(t.paths[r[0]].at(r[1],r[2])),6,(0,220,255),2)
        for r in t.boxes:cv2.line(im,S(t.paths[r[0]].at(r[1],-2)),S(t.paths[r[0]].at(r[1],2)),(255,200,0),3)
        for h in t.haz:cv2.circle(im,S(t.paths[h.get('path',0)].at(h['s'],h.get('lat',0))),10,(0,0,255),2)
        cv2.putText(im,'START',S(p.at(0,-3)),0,.5,(0,255,255),2);cv2.imwrite(f,im)
    def save(t,f):
        """файл .trk: всё, что нужно самой игре (Course.java читает в том же порядке)"""
        b=bytearray(b'RTK1');F=lambda *v:b.extend(struct.pack('>%df'%len(v),*map(float,v)));B=lambda *v:b.extend(struct.pack('>%db'%len(v),*map(int,v)));I=lambda *v:b.extend(struct.pack('>%di'%len(v),*map(int,v)))
        F(t.grav);B(len(t.paths))
        for q in t.paths:
            B(q.closed,getattr(q,'tube',0),getattr(q,'gate',0));I(len(q.s));F(q.ds,getattr(q,'a',0),getattr(q,'b',q.len))
            for i in range(len(q.s)):F(*q.P[i],q.R[i][0],q.R[i][2],q.hw[i],q.wl[i],q.wr[i],q.bank[i]);B(q.surf[i],q.open[i],q.gap[i],q.over[i])
        I(len(t.ramps))
        for p,s,lat,w,l,h in t.ramps:B(p);F(s,lat,w,l,h)
        I(len(t.pads))
        for p,s,lat in t.pads:B(p);F(s,lat)
        X=[(p,s,lat) for p,s,*ls in t.boxes for lat in (ls or (-1.8,-.6,.6,1.8))];I(len(X))
        for p,s,lat in X:B(p);F(s,lat)
        X=[(p,s0+i*1.7,l0+(l1-l0)*(i/max(1,n-1))) for p,s0,l0,l1,n in t.fish for i in range(n)];I(len(X))
        for p,s,lat in X:B(p);F(s,lat)
        I(len(t.haz))
        for h in t.haz:B(('cross','slam','roll','wave').index(h['type']),h.get('path',0),h.get('kind',0));F(h['s'],h.get('s1',h['s']),h.get('lat',0),h.get('amp',0),h.get('r',.7),h.get('v',0),h.get('len',0));I(h['period'],h.get('phase',0))
        os.makedirs(os.path.dirname(f),exist_ok=True);open(f,'wb').write(b);return len(b)
L={}
def track(id_,**k):L[id_]=lambda:Layout(id_,**k)
track('coast',scale=1.3,loop=[(0,0,0,2.9),(0,-26,0,2.9),(-1,-50,.4,2.9),(-9,-68,1.4,2.9),(-26,-75,2.4,2.8),(-42,-68,3.6,2.8),(-50,-52,4.8,2.8),(-43,-37,5.4,2.8),(-29,-31,5.2,2.8),(-22,-19,4.4,2.8),(-28,-6,3.4,2.8),(-44,-2,2.4,2.8),(-56,8,1.2,2.8),(-54,25,.4,2.8),(-38,34,0,3.0),(-18,36,0,3.0),(-3,29,0,3.0)],
 cuts=[dict(a=312,b=410,la=-1.6,lb=-1.6,hw=2.0,pts=[(-30,24,-.1),(-8,17,-.1)])],
 zones=[('surf',1,6,66,SAND),('gap',1,37,42,1),('surf',0,336,376,SAND)],ramps=[(1,33.2,0,3.0,2.6,.7),(0,252,1.4,2.0,2.4,.75)],pads=[(0,34,-1.2),(0,203,.9),(0,298,-1.0)],
 boxes=[(0,72),(0,168),(0,270),(0,362)],fish=[(0,14,1.2,1.2,6),(0,100,-1.4,-1.8,6),(0,176,1.5,0,5),(0,232,1.7,1.7,5),(0,312,0,1.4,5),(1,16,0,0,5),(1,46,0,.4,4),(0,388,-1.2,-1.2,5)],
 haz=[dict(type='cross',s=346,amp=3.6,r=.62,period=420,phase=0,kind=0),dict(type='cross',s=356,amp=3.6,r=.62,period=500,phase=160,kind=0),dict(type='cross',path=1,s=26,amp=1.7,r=.6,period=360,kind=0),dict(type='wave',s=338,s1=374,amp=3.4,period=660,kind=1)])
track('table',scale=1.15,loop=[(0,0,0,2.7),(0,-22,0,2.7),(5,-40,0,2.7),(20,-49,0,2.7),(37,-44,0,2.7),(44,-29,0,2.7),(38,-14,.6,2.7),(24,-8,2.4,2.6),(8,-9,3.7,2.6),(-10,-12,3.4,2.6),(-25,-20,1.6,2.7),(-36,-34,.2,2.7),(-52,-35,0,2.7),(-60,-22,0,2.7),(-53,-8,0,2.7),(-38,-4,0,2.7),(-27,8,0,2.7),(-32,23,0,2.7),(-23,35,0,2.7),(-8,33,0,2.8),(0,18,0,2.8)],
 cuts=[dict(a=304,b=392,la=-1.5,lb=-1.4,hw=1.7,pts=[(-19,4,0),(-14,21,0)],kb=1.5)],
 zones=[('gap',1,25,36,1),('over',0,150,196,1)],ramps=[(1,22.2,0,2.8,2.6,.95),(0,90,-1.2,1.9,2.3,.8),(0,262,1.2,1.9,2.3,.8)],pads=[(0,34,1.1),(0,190,0),(0,240,-1.1),(0,372,1.2)],
 boxes=[(0,58),(0,136),(0,228),(0,346)],fish=[(0,8,-1.2,-1.2,6),(0,78,1.5,1.7,6),(0,160,0,0,6),(0,204,1.2,-1.2,6),(0,282,-1.6,0,5),(1,10,0,0,3),(1,41,0,0,3),(0,356,1.4,1.7,5)],
 haz=[dict(type='slam',s=106,amp=1.5,r=1.35,period=520,phase=0,kind=2),dict(type='slam',s=122,amp=1.5,r=1.35,period=520,phase=260,kind=2),dict(type='slam',s=326,amp=1.5,r=1.35,period=600,phase=120,kind=2)])
track('snow',scale=1.08,loop=[(0,0,0,2.8),(0,-20,.6,2.8),(6,-38,2.2,2.8),(22,-46,4.2,2.7),(36,-38,6.0,2.7),(38,-22,7.4,2.7),(50,-12,8.6,2.7),(64,-20,9.6,2.8),(66,-38,10.0,2.8),(54,-56,9.6,2.8),(34,-66,8.0,2.9),(12,-68,6.0,2.9),(-10,-62,4.2,3.0),(-28,-50,2.8,3.4),(-40,-34,2.0,4.0),(-42,-14,1.6,4.0),(-34,4,1.0,3.2),(-36,20,.6,2.8),(-24,32,.2,2.8),(-8,28,0,2.8),(0,15,0,2.8)],
 cuts=[dict(a=212,b=334,la=-1.6,lb=-1.6,hw=1.9,pts=[(-6,-52,4.4),(-20,-34,2.6),(-34,-16,1.6)])],
 zones=[('surf',0,268,336,ICE),('surf',1,8,96,ICE)],ramps=[(0,238,0,5.0,3.4,1.25),(0,118,1.3,1.9,2.4,.8),(1,56,0,3.0,2.4,.7)],pads=[(0,24,1.1),(0,96,-1.0),(0,184,1.2),(0,392,0)],
 boxes=[(0,50),(0,146),(0,226),(0,350)],fish=[(0,10,-1.2,-1.2,5),(0,72,1.5,1.5,5),(0,126,-1.6,-1.0,6),(0,200,0,0,6),(0,280,2.4,-2.4,7),(0,310,-2.4,1.5,6),(1,24,0,0,5),(1,70,0,0,5),(0,378,-1.5,-1.5,5)],
 haz=[dict(type='roll',s=162,s1=234,lat=-1.2,amp=.7,r=1.0,v=11,period=620,phase=0,kind=3),dict(type='roll',s=162,s1=234,lat=1.3,amp=.7,r=1.0,v=11,period=620,phase=310,kind=3),dict(type='roll',s=62,s1=14,lat=1.0,amp=.9,r=.85,v=9,period=760,phase=300,kind=3)])
track('neon',loop=[(0,0,0,3.0),(0,-30,0,3.0),(0,-58,0,3.0),(10,-74,0,3.0),(28,-76,0,3.0),(42,-66,.4,3.0),(45,-46,2.4,3.0),(44,-26,4.2,3.0),(34,-12,4.6,3.0),(16,-9,4.6,3.0),(-8,-10,4.6,3.0),(-26,-14,4.2,3.0),(-36,-27,3.0,3.0),(-35,-44,1.4,3.0),(-42,-58,.4,3.0),(-58,-58,0,3.0),(-66,-44,0,3.0),(-65,-20,0,3.0),(-62,4,0,3.0),(-50,18,0,3.0),(-30,21,0,3.0),(-10,20,0,3.0)],
 cuts=[dict(a=248,b=350,la=-1.6,lb=-1.6,hw=1.6,gate=1,pts=[(-41,-36,1.2),(-53,-38,.3)])],
 zones=[('over',0,120,262,1)],ramps=[(0,268,-1.3,1.9,2.4,.8),(0,60,1.4,1.9,2.4,.8)],pads=[(0,20,0),(0,46,-1.2),(0,128,1.1),(0,152,-1.1),(0,216,0),(0,330,1.2),(0,360,-1.2),(1,30,0)],
 boxes=[(0,76),(0,170),(0,286),(0,386)],fish=[(0,30,1.3,1.3,6),(0,96,1.8,1.8,6),(0,180,-1.5,1.5,7),(0,232,1.5,0,5),(1,14,0,0,4),(1,38,0,0,5),(0,304,-1.7,-1.7,6),(0,418,-1.4,-1.4,6)],
 haz=[dict(type='cross',s=404,amp=62,r=1.5,v=34,len=26,period=900,phase=100,kind=4)])
track('mine',scale=1.15,loop=[(0,0,0,2.5),(0,-18,0,2.5),(-7,-34,-.8,2.5),(-22,-40,-1.8,2.5),(-34,-30,-2.6,2.5),(-32,-14,-3.0,2.5),(-42,-2,-3.0,2.5),(-57,-8,-1.8,2.5),(-61,-24,0,2.5),(-52,-40,1.8,2.5),(-46,-55,3.0,2.5),(-30,-62,3.8,2.5),(-12,-56,4.4,2.5),(4,-46,4.6,2.5),(16,-34,4.0,2.5),(28,-22,2.8,2.5),(26,-4,1.6,2.5),(33,12,.8,2.5),(24,26,.2,2.5),(8,27,0,2.5),(0,15,0,2.5)],
 cuts=[dict(a=280,b=384,la=1.4,lb=1.4,hw=1.6,pts=[(16,-14,3.0),(16,9,1.3)],kb=1.5)],
 zones=[('gap',0,226,230,1),('gap',1,30,41,1),('surf',0,176,300,WOOD),('surf',1,4,70,WOOD),('over',0,196,292,1)],ramps=[(0,222.6,0,4.6,2.8,.8),(1,27.4,0,2.8,2.5,.95),(0,322,-1.1,1.8,2.3,.75)],pads=[(0,22,-1),(0,128,1),(0,212,0),(0,352,-1.0)],
 boxes=[(0,46,-1.5,-.5,.5,1.5),(0,154,-1.5,-.5,.5,1.5),(0,252,-1.5,-.5,.5,1.5),(0,366,-1.5,-.5,.5,1.5)],fish=[(0,8,1.1,1.1,5),(0,62,-1.4,-1.4,6),(0,112,1.4,1.4,6),(0,170,0,0,5),(0,238,-1.2,1.2,6),(0,306,1.3,1.3,5),(1,10,0,0,4),(1,48,0,0,5)],
 haz=[dict(type='slam',s=74,amp=1.2,r=1.15,period=420,phase=0,kind=5),dict(type='slam',s=88,amp=1.2,r=1.15,period=420,phase=210,kind=5),dict(type='slam',s=336,amp=1.2,r=1.15,period=480,phase=100,kind=5),dict(type='cross',s=140,amp=30,r=.95,v=15,len=2,period=560,phase=0,kind=6),dict(type='cross',s=390,amp=30,r=.95,v=15,len=2,period=640,phase=300,kind=6)])
track('orbit',scale=1.05,loop=[(0,0,0,2.8),(0,-24,0,2.8),(4,-46,1.0,2.8),(20,-60,3.0,2.8),(39,-56,5.0,2.8),(47,-38,6.4,2.8),(38,-22,7.2,2.8),(20,-18,7.4,2.8),(2,-20,7.4,2.8),(-18,-22,7.0,2.8),(-32,-34,5.4,2.8),(-34,-52,3.6,2.8),(-48,-64,2.4,2.8),(-64,-56,1.6,2.8),(-66,-38,1.0,2.8),(-61,-23,.6,2.8),(-56,-7,.2,2.8),(-50,9,0,2.8),(-36,20,0,2.8),(-19,24,0,2.8),(-5,20,0,2.8),(0,9,0,2.8)],
 cuts=[dict(a=46,b=164,la=1.5,lb=1.5,hw=1.6,tube=1,pts=[(16,-46,3.6),(26,-33,5.8)])],grav=.5,
 zones=[('gap',0,174,184,1),('gap',0,316,322,1),('open',0,66,146,2),('open',0,192,216,2),('open',0,232,288,1),('open',0,304,330,3),('open',0,342,364,1),('over',0,0,424,1)],ramps=[(0,170.6,0,5.2,3.0,.95),(0,312.6,0,5.2,2.8,.75),(0,120,-1.4,1.8,2.4,.7)],pads=[(0,18,0),(0,84,1.2),(0,160,0),(0,294,0),(0,366,1.0)],
 boxes=[(0,30),(0,108),(0,230),(0,336)],fish=[(0,60,-1.4,-1.4,5),(0,92,1.5,1.5,5),(0,128,1.4,0,5),(0,180,-1.2,1.2,6),(0,246,-1.5,-1.5,6),(0,292,0,0,5),(1,16,0,0,6),(0,372,1.4,1.4,5)],
 haz=[dict(type='slam',s=138,amp=1.5,r=1.35,period=460,phase=0,kind=7),dict(type='slam',s=262,amp=1.5,r=1.35,period=520,phase=100,kind=7),dict(type='slam',s=276,amp=1.5,r=1.35,period=520,phase=360,kind=7),dict(type='slam',s=356,amp=1.5,r=1.35,period=480,phase=240,kind=7)])
if __name__=='__main__':
    import sys
    R=os.path.dirname(os.path.abspath(__file__))+'/../../src/games/resources/assets/retrotech_games/race/'
    for i in sys.argv[1:] or IDS:t=L[i]();t.check();print('   файл',t.save(R+i+'.trk')//1024,'КБ');os.path.isdir('/tmp/rc') and t.plot(f'/tmp/rc/{i}.png')
