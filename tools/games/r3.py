"""Маленький 3D-рендер для графики аддона «Игры»: сцена из многоугольников с пиксельными текстурами.
Им рисуются иконки и обложки, а bake.py запекает по той же сцене свет в текстуры для игры."""
import numpy as np, math, random, ctypes, os, subprocess, tempfile, hashlib
import cv2
from PIL import Image, ImageDraw, ImageFont
from fontTools.ttLib import TTFont
HERE=os.path.dirname(os.path.abspath(__file__))+'/'
REPO=os.path.abspath(HERE+'../..')+'/'
def clib(name,flags=''):
    """собрать вспомогательный C-код во временную папку"""
    src=open(HERE+name+'.c').read();so=f"{tempfile.gettempdir()}/rt_{name}_{hashlib.md5(src.encode()).hexdigest()[:10]}.so"
    if not os.path.exists(so):subprocess.run(f'gcc -O3 -march=native -ffast-math {flags} -shared -fPIC {HERE}{name}.c -o {so} -lm',shell=True,check=True)
    return ctypes.CDLL(so)
LIB=clib('raster')
W,H=480,320
def rx(a):c,s=math.cos(a),math.sin(a);return np.array([[1,0,0],[0,c,-s],[0,s,c]],float)
def ry(a):c,s=math.cos(a),math.sin(a);return np.array([[c,0,s],[0,1,0],[-s,0,c]],float)
def rz(a):c,s=math.cos(a),math.sin(a);return np.array([[c,-s,0],[s,c,0],[0,0,1]],float)
def rgb(h):return np.array([int(h[i:i+2],16) for i in (0,2,4)],float) if isinstance(h,str) else np.array(h,float)
def mix(a,b,t):return rgb(a)*(1-t)+rgb(b)*t
# ---------------------------------------------------------------- текстуры
def tex(w,h,fn):
    t=np.zeros((h,w,4),np.float32);t[...,3]=255
    for y in range(h):
        for x in range(w):
            c=fn(x,y)
            if c is None:t[y,x,3]=0
            else:t[y,x,:len(c)]=c
    return t
_fl={}
def flat(c):
    k=c if isinstance(c,str) else tuple(np.round(c,2))
    if k not in _fl:_fl[k]=tex(1,1,lambda x,y:rgb(c))
    return _fl[k]
def noise(c,amt,seed=1,n=16):
    r=np.random.RandomState(seed).randint(-1,2,(n,n))*amt;b=rgb(c);return tex(n,n,lambda x,y:b+r[y,x])
def img2tex(im):return np.asarray(im.convert('RGBA')).astype(np.float32).copy()
class Px:
    """рисование текстуры по пикселям"""
    def __init__(s,w,h,c=None):s.w,s.h=w,h;s.im=Image.new('RGBA',(w,h),(0,0,0,0) if c is None else s.c(c));s.d=ImageDraw.Draw(s.im)
    @staticmethod
    def c(c):
        v=rgb(c);return tuple(int(max(0,min(255,round(q)))) for q in v[:3])+((255,) if len(v)<4 else (int(v[3]),))
    def r(s,x,y,w,h,c):s.d.rectangle((x,y,x+w-1,y+h-1),fill=s.c(c));return s
    def p(s,x,y,c):
        if 0<=x<s.w and 0<=y<s.h:s.im.putpixel((x,y),s.c(c))
        return s
    def art(s,x,y,rows,pal):
        for j,r in enumerate(rows):
            for i,ch in enumerate(r):
                if ch in pal:s.p(x+i,y+j,pal[ch])
        return s
    def text(s,x,y,t,c,font='t5',sh=None,center=False):
        m=tmask(t,font);x=x-m.width//2 if center else x
        if sh is not None:s.im.paste(Image.new('RGBA',m.size,s.c(sh)),(x+1,y+1),m)
        s.im.paste(Image.new('RGBA',m.size,s.c(c)),(x,y),m);return s
    def bevel(s,x,y,w,h,b,up=.18,dn=-.16):
        b=rgb(b);s.r(x,y,w,h,b);s.r(x,y,w,1,b+(255-b)*up);s.r(x,y,1,h,b+(255-b)*up*.6);s.r(x,y+h-1,w,1,b*(1+dn));s.r(x+w-1,y,1,h,b*(1+dn*.7));return s
    def t(s):return img2tex(s.im)
# ---------------------------------------------------------------- шрифты
def _f(p,sz):t=TTFont(p);return ImageFont.truetype(p,sz),set(t.getBestCmap())
FONTS={'p8':[_f(HERE+'fonts/ps2p_latin.ttf',8),_f(HERE+'fonts/ps2p_cyrillic.ttf',8)],'t5':[_f(HERE+'fonts/t5_latin.ttf',8),_f(HERE+'fonts/t5_cyrillic.ttf',8)]}
_tm={}
def tmask(t,font='p8'):
    k=(t,font)
    if k in _tm:return _tm[k]
    xs=[];x=0
    for ch in t:
        f=next((f for f,cm in FONTS[font] if ord(ch) in cm),FONTS[font][0][0]);w=8 if font=='p8' else int(round(f.getlength(ch)));xs.append((x,ch,f));x+=w
    m=Image.new('L',(max(1,x),9),0);d=ImageDraw.Draw(m);d.fontmode='1'
    for x0,ch,f in xs:d.text((x0,0),ch,font=f,fill=255)
    if font=='t5':
        bb=m.getbbox();m=m.crop((0,0,m.width-1 if m.width>1 else 1,9)) # хвостовой отступ
    _tm[k]=m;return m
# ---------------------------------------------------------------- сцена
class Scene:
    def __init__(s,eye,yaw,pitch,fov):
        s.eye=np.array(eye,float);s.yaw=yaw;s.pitch=pitch;s.R=rx(-pitch)@ry(-yaw);s.f=H/2/math.tan(math.radians(fov)/2)
        s.P=[];s.U=[];s.T=[];s.N=[];s.E=[];s.A=[];s.F=[];s.C=[];s.X=[];s.tx=[];s.tid={};s.polys=[]
        s.lamps=[]
    def _t(s,t):
        k=id(t)
        if k not in s.tid:s.tid[k]=len(s.tx);s.tx.append(np.asarray(t,np.float32))
        return s.tid[k]
    def poly(s,P,UV,t,n=None,emi=0,a=1,two=False,cast=True):
        P=np.array(P,float);UV=np.array(UV,float);ti=s._t(t)
        if n is None:
            n=np.cross(P[1]-P[0],P[2]-P[0])
            if np.linalg.norm(n)<1e-12 and len(P)>3:n=np.cross(P[2]-P[0],P[3]-P[0])
        n=np.array(n,float);n=n/(np.linalg.norm(n)+1e-12)
        s.polys.append((P,UV,ti,n,emi,a,two,cast))
        for k in range(1,len(P)-1):
            s.P.append(P[[0,k,k+1]]);s.U.append(UV[[0,k,k+1]]);s.T.append(ti);s.N.append(n);s.E.append(emi);s.A.append(a);s.F.append(1 if two else 0);s.C.append(cast)
    def tf(s,P,M,o):
        P=np.array(P,float)
        if M is not None:P=P@M.T
        return P+np.array(o,float)
    def box(s,x0,y0,z0,x1,y1,z1,t,top=None,front=None,M=None,o=(0,0,0),k=16,skip='',emi=0,a=1,cast=True,fit=False):
        """k — пикселей на единицу; fit — растянуть текстуру на грань целиком (для front)"""
        top=t if top is None else top;front=t if front is None else front
        F=[('t',[(x0,y1,z0),(x1,y1,z0),(x1,y1,z1),(x0,y1,z1)],[(x0,z0),(x1,z0),(x1,z1),(x0,z1)],top,(0,1,0)),
           ('b',[(x0,y0,z1),(x1,y0,z1),(x1,y0,z0),(x0,y0,z0)],[(x0,z0),(x1,z0),(x1,z1),(x0,z1)],t,(0,-1,0)),
           ('s',[(x0,y1,z1),(x1,y1,z1),(x1,y0,z1),(x0,y0,z1)],[(0,0),(x1-x0,0),(x1-x0,y1-y0),(0,y1-y0)],front,(0,0,1)),
           ('n',[(x1,y1,z0),(x0,y1,z0),(x0,y0,z0),(x1,y0,z0)],[(0,0),(x1-x0,0),(x1-x0,y1-y0),(0,y1-y0)],t,(0,0,-1)),
           ('e',[(x1,y1,z1),(x1,y1,z0),(x1,y0,z0),(x1,y0,z1)],[(0,0),(z1-z0,0),(z1-z0,y1-y0),(0,y1-y0)],t,(1,0,0)),
           ('w',[(x0,y1,z0),(x0,y1,z1),(x0,y0,z1),(x0,y0,z0)],[(0,0),(z1-z0,0),(z1-z0,y1-y0),(0,y1-y0)],t,(-1,0,0))]
        for nm,P,UV,tt,n in F:
            if nm in skip:continue
            UV=np.array(UV,float)*k
            if fit and nm=='s' or fit=='all':h,w=tt.shape[:2];UV=np.array([(0,0),(w,0),(w,h),(0,h)],float)
            n=np.array(n,float);n=n if M is None else M@n
            s.poly(s.tf(P,M,o),UV,tt,n,emi,a,cast=cast)
    def rod(s,p,q,r,t,k=16,up=(0,1,0),**kw):
        """брусок от точки p к q"""
        p=np.array(p,float);q=np.array(q,float);d=q-p;l=np.linalg.norm(d);y=d/l;u=np.array(up,float)
        if abs(y@u)>.95:u=np.array([0,0,1.])
        x=np.cross(y,u);x/=np.linalg.norm(x);z=np.cross(x,y);s.box(-r,0,-r,r,l,r,t,M=np.stack([x,y,z],1),o=p,k=k,**kw)
    def prism(s,pts,y0,y1,side,top=None,bottom=None,M=None,o=(0,0,0),k=16,pts1=None,emi=0,a=1,cast=True,u0=0,vfit=False,smooth=False,topuv=None,two=False):
        """призма по контуру pts [(x,z)...] против часовой при виде сверху (x вправо, z к зрителю); pts1 — контур верха"""
        pts=np.array(pts,float);p1=pts if pts1 is None else np.array(pts1,float);n=len(pts);per=u0
        for i in range(n):
            a0,b0=pts[i],pts[(i+1)%n];a1,b1=p1[i],p1[(i+1)%n];l=max(np.linalg.norm(b0-a0),np.linalg.norm(b1-a1))
            P=[(a1[0],y1,a1[1]),(b1[0],y1,b1[1]),(b0[0],y0,b0[1]),(a0[0],y0,a0[1])]
            hh=side.shape[0] if vfit else (y1-y0)*k
            UV=[(per*k,0),((per+l)*k,0),((per+l)*k,hh),(per*k,hh)];Q=s.tf(P,M,o)
            nn=np.cross(Q[3]-Q[0],Q[1]-Q[0]);
            if np.linalg.norm(nn)<1e-12:nn=np.cross(Q[3]-Q[1],Q[2]-Q[1])
            nn=-nn
            c=np.array([(a0[0]+b0[0]+a1[0]+b1[0])/4-(pts[:,0].mean()+p1[:,0].mean())/2,0,(a0[1]+b0[1]+a1[1]+b1[1])/4-(pts[:,1].mean()+p1[:,1].mean())/2])
            e=np.array([b0[0]+b1[0]-a0[0]-a1[0],0,b0[1]+b1[1]-a0[1]-a1[1]]);out=np.array([-e[2],0,e[0]]) # наружу для выбранного обхода
            out=out if M is None else M@out
            if nn@out<0:nn=-nn
            s.poly(Q,UV,side,nn,emi,a,cast=cast,two=two);per+=l
        for cap,yy,pp,sg in((top,y1,p1,1),(bottom,y0,pts,-1)):
            if cap is None:continue
            c=pp.mean(0);nv=np.array([0,sg,0.]);nv=nv if M is None else M@nv
            for i in range(n):
                a0,b0=pp[i],pp[(i+1)%n]
                P=[(c[0],yy,c[1]),(a0[0],yy,a0[1]),(b0[0],yy,b0[1])];kk=k if topuv is None else topuv[0];ox=0 if topuv is None else topuv[1]
                s.poly(s.tf(P,M,o),[(q[0]*kk+ox,q[2]*kk+ox) for q in P],cap,nv,emi,a,cast=cast,two=two)
    def frus(s,r0,r1,y0,y1,side,top=None,bottom=None,n=12,ph=0,**kw):
        c=lambda r:[(r*math.cos(-(i+ph)/n*2*math.pi),r*math.sin(-(i+ph)/n*2*math.pi)) for i in range(n)]
        # обход: при виде сверху (z к зрителю) против часовой
        s.prism(c(max(r0,1e-4)),y0,y1,side,top,bottom,pts1=c(max(r1,1e-4)),**kw)
    def ball(s,r,t,n=10,m=6,sy=1,y0=-1,y1=1,**kw):
        """шар/купол из поясов; y0..y1 — часть по высоте в долях радиуса"""
        A=np.linspace(math.asin(y0),math.asin(y1),m+1)
        for i in range(m):
            a,b=A[i],A[i+1];s.frus(r*math.cos(a),r*math.cos(b),r*math.sin(a)*sy,r*math.sin(b)*sy,t,n=n,**kw)
    def disc(s,x,y,z,r,t,n=16,a=1,emi=0,k=16,rz_=None,cast=False):
        c=[(x+r*math.cos(i/n*2*math.pi),y,z+(rz_ or r)*math.sin(i/n*2*math.pi)) for i in range(n)]
        s.poly(c,[(q[0]*k,q[2]*k) for q in c],t,(0,1,0),emi,a,cast=cast)
    # ---- котик из мода
    def cat(s,pos,scale=2/32,yaw=0,roll=0,pitch=0,rot={},hide=('lids','parcel','scooter'),T=None,M0=None,only=None):
        base=(np.eye(3) if M0 is None else M0)@ry(yaw)@rz(roll)@rx(pitch)@np.diag([scale,-scale,scale]);pos=np.array(pos,float);out={}
        def cube(M,t,u,v,b):
            x,y,z,w,h,d=b;x1,y1,z1=x+w,y+h,z+d
            F=[([(x,y,z1),(x1,y,z1),(x1,y,z),(x,y,z)],(u+d,v,u+d+w,v+d)),([(x,y1,z),(x1,y1,z),(x1,y1,z1),(x,y1,z1)],(u+d+w,v,u+d+2*w,v+d)),
               ([(x,y,z1),(x,y,z),(x,y1,z),(x,y1,z1)],(u,v+d,u+d,v+d+h)),([(x,y,z),(x1,y,z),(x1,y1,z),(x,y1,z)],(u+d,v+d,u+d+w,v+d+h)),
               ([(x1,y,z),(x1,y,z1),(x1,y1,z1),(x1,y1,z)],(u+d+w,v+d,u+2*d+w,v+d+h)),([(x1,y,z1),(x,y,z1),(x,y1,z1),(x1,y1,z1)],(u+2*d+w,v+d,u+2*d+2*w,v+d+h))]
            C=np.array([x+w/2,y+h/2,z+d/2])@M.T+t
            for P,(a,b0,c,e) in F:
                Q=np.array(P,float)@M.T+t;n=Q.mean(0)-C;s.poly(Q,[(a+1e-3,b0+1e-3),(c-1e-3,b0+1e-3),(c-1e-3,e-1e-3),(a+1e-3,e-1e-3)],T,n)
        def part(nm,M,t,off,r,cubes,kids=()):
            if nm in hide:return
            q=rot.get(nm,(0,0,0));R=rz(r[2]+q[2])@ry(r[1]+q[1])@rx(r[0]+q[0]);t=t+M@np.array(off,float);M=M@R;out[nm]=(M,t)
            if only is None or nm in only:
                for u,v,*b in cubes:cube(M,t,u,v,b)
            for k in kids:part(k[0],M,t,*k[1:])
        head=('head',(0,-10,-.5),(0,0,0),[(64,0,-6,-10,-5.5,12,10,10),(26,47,-3,-4,-6.5,6,3,1)],[('ear_l',(4,-10,-1),(0,0,.22),[(0,42,-2.5,-4,-1,5,4,2)]),('ear_r',(-4,-10,-1),(0,0,-.22),[(0,42,-2.5,-4,-1,5,4,2)]),('cap',(0,-10,0),(0,0,0),[(96,37,-3.5,-2,-4.5,7,2,8),(106,48,-3.5,-1,-7.5,7,1,3)])])
        body=('body',(0,-6,0),(0,0,0),[(64,21,-4.5,-10,-3,9,10,7)],[head,('arm_l',(4.5,-9,-1),(-1.5,0,-.08),[(44,27,-1,0,-1.5,3,8,3)]),('arm_r',(-4.5,-9,-1),(-1.5,0,.08),[(44,27,-2,0,-1.5,3,8,3)]),('bag',(0,-9,3),(0,0,0),[(18,27,-4,-1,0,8,7,5)]),('tail',(0,-1,3.5),(-.35,0,0),[(44,39,-1,-1,0,2,2,7)],[('tail_tip',(0,0,7),(-1,0,0),[(74,39,-1,-1,0,2,2,5)])])])
        sc=('scooter',(0,0,0),(0,0,0),[(0,0,-4,-7,-12,8,2,24),(18,40,-3,-8,8,6,1,5)],[('wheel_f',(0,-3.5,-10),(0,0,0),[(0,27,-1,-3.5,-3.5,2,7,7)]),('wheel_b',(0,-3.5,10),(0,0,0),[(0,27,-1,-3.5,-3.5,2,7,7)]),('stem',(0,-7,-11),(-.2,0,0),[(108,0,-1,-15,-1,2,15,2)],[('bar',(0,-15,0),(0,0,0),[(74,48,-7,-1,-1,14,2,2),(14,47,-10,-1.5,-1.5,3,3,3),(14,47,7,-1.5,-1.5,3,3,3)])])])
        rider=('rider',(0,-7 if 'scooter' not in hide else 0,2 if 'scooter' not in hide else 0),(0,0,0),[],[('leg_l',(2,-6,0),(0,0,0),[(62,39,-1.5,0,-1.5,3,6,3)]),('leg_r',(-2,-6,0),(0,0,0),[(62,39,-1.5,0,-1.5,3,6,3)]),body])
        for p in(sc,rider):part(p[0],base,pos,*p[1:])
        return out
    # ---- рендер
    def _draw(s,idx,eye,R,f,w,h,ortho,mode,zb,alb,nb,eb,lit):
        c=lambda a,t:a.ctypes.data_as(ctypes.c_void_p)
        P=np.asarray(s.P,np.float32)[idx].reshape(-1,9).copy();U=np.asarray(s.U,np.float32)[idx].reshape(-1,6).copy();T=np.asarray(s.T,np.int32)[idx].copy();N=np.asarray(s.N,np.float32)[idx].copy()
        E=np.asarray(s.E,np.float32)[idx].copy();A=np.asarray(s.A,np.float32)[idx].copy();F=np.asarray(s.F,np.int32)[idx].copy()
        off=np.cumsum([0]+[t.size for t in s.tx[:-1]]).astype(np.int32);tw=np.array([t.shape[1] for t in s.tx],np.int32);th=np.array([t.shape[0] for t in s.tx],np.int32);tx=np.concatenate([t.ravel() for t in s.tx]).astype(np.float32)
        ey=np.asarray(eye,np.float32);Rr=np.asarray(R,np.float32).ravel().copy();lit=np.asarray(lit,np.float32)
        LIB.draw(len(T),c(P,0),c(U,0),c(T,0),c(N,0),c(E,0),c(A,0),c(F,0),c(tx,0),c(off,0),c(tw,0),c(th,0),c(ey,0),c(Rr,0),ctypes.c_float(f),w,h,ortho,mode,c(zb,0),c(alb,0),c(nb,0),c(eb,0),c(lit,0))
    def render(s,sun=(-.45,.85,.6),suncol=(.52,.46,.36),up=(.67,.65,.72),dn=(.62,.55,.65),bg=None,ext=9.5,cen=(0,2,-1),soft=.05,q=16,ao=.55,aor=.5,shcol=(1,1,1),bloom=.5,lit=(1,1,1),sm=1400):
        A=np.array(s.A);C=np.array(s.C);op=np.where(A>=1)[0];tr=np.where(A<1)[0]
        n=W*H;zb=np.full(n,1e9,np.float32);alb=np.zeros(n*3,np.float32);nb=np.zeros(n*3,np.float32);eb=np.zeros(n,np.float32)
        s._draw(op,s.eye,s.R,s.f,W,H,0,0,zb,alb,nb,eb,(1,1,1))
        z=zb.reshape(H,W);hit=z<1e8;al=alb.reshape(H,W,3);nn=nb.reshape(H,W,3);em=eb.reshape(H,W)
        yy,xx=np.mgrid[0:H,0:W]+.5;zz=np.where(hit,z,50);V=np.stack([(xx-W/2)/s.f*zz,(H/2-yy)/s.f*zz,-zz],-1);wp=V@s.R+s.eye
        # свет ложится по пикселям текстур, а не гладко
        qp=np.where(np.abs(nn)<.6,np.floor(wp*q)/q+.5/q,wp)
        Ld=np.array(sun,float);Ld/=np.linalg.norm(Ld);r=np.cross([0,1,0],Ld);r/=np.linalg.norm(r);u=np.cross(Ld,r);RL=np.stack([r,u,Ld]);fl=sm/(2*ext);cen=np.array(cen,float)
        zs=np.full(sm*sm,1e9,np.float32);dm=np.zeros(3,np.float32);cs=np.where((A>=1)&C)[0];s._draw(cs,cen,RL,fl,sm,sm,1,1,zs,dm,dm,dm,(1,1,1));zs=zs.reshape(sm,sm)
        lp=(qp+nn*.045-cen)@RL.T;sx=sm/2+lp[...,0]*fl;sy=sm/2-lp[...,1]*fl;dep=-lp[...,2];sh=np.zeros((H,W));m=0
        for i in np.linspace(-1,1,5):
            for j in np.linspace(-1,1,5):
                X=np.clip((sx+i*soft*fl).astype(int),0,sm-1);Y=np.clip((sy+j*soft*fl).astype(int),0,sm-1);sh+=dep-.03<=zs[Y,X];m+=1
        sh/=m
        # затемнение в углах
        if ao>0:
            rs=np.random.RandomState(5);occ=np.zeros((H,W));K=28
            for k in range(K):
                d=rs.normal(size=3);d/=np.linalg.norm(d);d*=aor*(.15+.85*((k+.5)/K));dd=np.where((nn@d)[...,None]<0,-d,d);p=qp+nn*.03+dd;vv=(p-s.eye)@s.R.T;zv=-vv[...,2];zv=np.maximum(zv,.05)
                X=np.clip((W/2+vv[...,0]/zv*s.f).astype(int),0,W-1);Y=np.clip((H/2-vv[...,1]/zv*s.f).astype(int),0,H-1);zc=zz[Y,X];df=zv-zc;occ+=(df>.03)*np.clip(1.6-df/aor,0,1)
            occ=1-np.clip(occ/K*1.55,0,1)*ao
        else:occ=np.ones((H,W))
        up=np.array(up,float);dn=np.array(dn,float);t=(nn[...,1:2]+1)/2;amb=dn+(up-dn)*t;amb=amb*(1+.07*nn[...,2:3]-.05*nn[...,0:1])
        L=amb*occ[...,None]+np.array(suncol)*np.clip((nn@Ld),0,1)[...,None]*sh[...,None]*(.6+.4*occ[...,None])
        for (lx,ly,lz,lc,lr) in s.lamps:
            d=np.array([lx,ly,lz])-qp;dd=np.linalg.norm(d,axis=-1);at=np.clip(1-dd/lr,0,1)**2;nd=np.clip((nn*d).sum(-1)/(dd+1e-6),0,1)*.75+.25;L=L+np.array(lc,float)*(at*nd)[...,None]*occ[...,None]
        col=al*np.where(em[...,None]>0,em[...,None],L)
        s.lum=L
        if bg is None:bg=np.zeros((H,W,3))
        col=np.where(hit[...,None],col,bg);col=np.clip(col,0,255)
        glow=np.where((em>1.0)[...,None]&hit[...,None],col,0).astype(np.float32)
        # прозрачное — от дальнего к ближнему
        if len(tr):
            cn=np.asarray(s.P)[tr].mean(1);o=np.argsort(-np.linalg.norm(cn-s.eye,axis=1),kind='stable');cb=col.astype(np.float32).ravel().copy();s._draw(tr[o],s.eye,s.R,s.f,W,H,0,2,zb,cb,nb,eb,lit);col=cb.reshape(H,W,3).astype(float)
        if bloom>0:
            g=cv2.GaussianBlur(glow,(0,0),3)*.55+cv2.GaussianBlur(glow,(0,0),9)*.75;col=255-(255-np.clip(col,0,255))*(1-np.clip(g*bloom/255,0,.85))
        s.img=np.clip(col,0,255);s.z=z;return s.img
    def scr(s,p):v=(np.array(p,float)-s.eye)@s.R.T;return W/2+v[0]/-v[2]*s.f,H/2-v[1]/-v[2]*s.f
def catT(n,kind='food'):return img2tex(Image.open(f'{REPO}src/main/resources/assets/retrotech/textures/entity/courier_{kind}_{n}.png'))
# ---------------------------------------------------------------- интерфейс
class UI:
    def __init__(s,img):s.im=Image.fromarray(img.clip(0,255).astype('uint8')).convert('RGBA');s.o=Image.new('RGBA',(W,H),(0,0,0,0));s.d=ImageDraw.Draw(s.o);s.d.fontmode='1'
    def flush(s):s.im.alpha_composite(s.o);s.o=Image.new('RGBA',(W,H),(0,0,0,0));s.d=ImageDraw.Draw(s.o);s.d.fontmode='1'
    def rect(s,x,y,w,h,c,a=255):s.d.rectangle((x,y,x+w-1,y+h-1),fill=tuple(int(v) for v in rgb(c))+(a,))
    def text(s,x,y,t,c='FFFFFF',k=1,sh='2A1F48',center=False,right=False,font='p8'):
        s.flush();m=tmask(t,font)
        if k!=1:m=m.resize((m.width*k,m.height*k),0)
        if center:x-=m.width//2
        if right:x-=m.width
        for dx,dy,cc in ([(k,k,sh)] if sh else [])+[(0,0,c)]:s.im.paste(Image.new('RGBA',m.size,tuple(int(v) for v in rgb(cc))+(255,)),(int(x+dx),int(y+dy)),m)
        return m.width
    def panel(s,x,y,w,h,c=(34,24,60,190),e=(255,255,255,70)):
        s.d.rectangle((x+2,y,x+w-3,y+h-1),fill=c);s.d.rectangle((x,y+2,x+1,y+h-3),fill=c);s.d.rectangle((x+w-2,y+2,x+w-1,y+h-3),fill=c);s.d.line((x+2,y,x+w-3,y),fill=e);s.flush()
    def spr(s,x,y,i,k=1):
        e=Image.open(f'{REPO}src/main/resources/assets/retrotech/textures/gui/os/emoji.png').convert('RGBA').crop((i%16*16,i//16*16,i%16*16+16,i//16*16+16));s.paste(e.resize((16*k,16*k),0),x,y)
    def paste(s,im,x,y):s.flush();s.im.alpha_composite(im,(int(x),int(y)))
    def art(s,x,y,rows,pal,k=1):
        s.flush();im=Image.new('RGBA',(max(map(len,rows))*k,len(rows)*k),(0,0,0,0));d=ImageDraw.Draw(im)
        for j,r in enumerate(rows):
            for i,ch in enumerate(r):
                if ch in pal:d.rectangle((i*k,j*k,i*k+k-1,j*k+k-1),fill=tuple(int(v) for v in rgb(pal[ch]))+(255,))
        s.im.alpha_composite(im,(int(x),int(y)))
    def save(s,p,k=3):s.flush();s.im.convert('RGB').resize((W*k,H*k),0).save(p)
