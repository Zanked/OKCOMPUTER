"""Экспорт автоматов в мод: четырёхугольники, запечённая тень, отсечение невидимого, поиск мерцания, предпросмотр."""
import sys,struct,hashlib;sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__)))
import lm,ctypes as C,numpy as np,math
from PIL import Image
IMGS=[];IH={}
def texture(im,key=None):
    im=im.convert('RGBA');h=(im.size,hashlib.md5(im.tobytes()).digest())
    if h not in IH:IH[h]=len(IMGS);IMGS.append(im.copy())
    return IH[h]
lm.texture=texture
import kit;kit.texture=texture
from kit import *
from kit import MF,mw
A=C.CDLL(__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'aux.so'))
def info(i):return RK[i]
RK={}
def mats():
    for k,i in lm.KEYS.items():RK[i]=k
def snap(o,e=.13):
    """Почти совпавшие точки контура (крошечная фаска) сливаются в одну."""
    o=[tuple(p) for p in o];n=len(o);r=list(o)
    for i in range(n):
        j=(i+1)%n
        if math.hypot(o[i][0]-o[j][0],o[i][1]-o[j][1])<e:r[i]=r[j]=((o[i][0]+o[j][0])/2,(o[i][1]+o[j][1])/2)
    return r
class M2(lm.Mesh):
    """Как Mesh, но хранит четырёхугольники и части с опорной точкой."""
    def __init__(s):s.M=[np.eye(4)];s.P={'body':dict(q=[],piv=(0,0,0))};s.cur='body'
    def part(s,name,piv=(0,0,0)):
        class X:
            def __enter__(q):q.o=s.cur,s.M;s.cur=name;s.P.setdefault(name,dict(q=[],piv=piv));s.M=[T(*[-c for c in piv])]
            def __exit__(q,*a):s.cur,s.M=q.o
        return X()
    def add(s,p,m,uv=None):
        G=s.M[-1];s.P[s.cur]['q'].append(([G[:3,:3]@np.array(x,float)+G[:3,3] for x in p],m,uv))
    def tri(s,a,b,c,m,uv=None):s.add((a,b,c,c),m)
    def quad(s,a,b,c,d,m,uv=None):s.add((a,b,c,d),m,uv)
    def cap(s,p,m):
        p=[x for i,x in enumerate(p) if sum((x[k]-p[i-1][k])**2 for k in range(3))>1e-9]
        if len(p)<3:return
        n=len(p);v=[np.array(x,float) for x in p];c=sum(v)/n
        nr=np.zeros(3)
        for i in range(n):nr+=np.cross(v[i]-c,v[(i+1)%n]-c)
        nr/=np.linalg.norm(nr)+1e-12
        if all(np.cross(v[(i+1)%n]-v[i],v[(i+2)%n]-v[(i+1)%n])@nr>-1e-6 for i in range(n)):
            i=1
            while i<n-1:
                if i+2<=n-1:s.add((p[0],p[i],p[i+1],p[i+2]),m);i+=2
                else:s.add((p[0],p[i],p[i+1],p[i+1]),m);i+=1
        else:
            for i in range(n):s.add((tuple(c),p[i],p[(i+1)%n],p[(i+1)%n]),m)
    def loft(s,rings,m,cap0=None,cap1=None):
        n=len(rings[0][0]);rings=[(snap(o),z) for o,z in rings]
        for i in range(len(rings)-1):
            (a,za),(b,zb)=rings[i],rings[i+1];mm=m[i] if isinstance(m,(list,tuple)) else m
            for j in range(n):
                k=(j+1)%n;s.quad((*a[j],za),(*a[k],za),(*b[k],zb),(*b[j],zb),mm)
        for c,(o,z) in((cap0,rings[0]),(cap1,rings[-1])):
            if c is not None:s.cap([(*q,z) for q in o],c)
    def cylx(s,x0,x1,y,z,r,m,cap,n=10,bev=.5):
        with s.at(T(x0,y,z)@rot(90,'y')@rot(90,'z')):s.loft([(circ(r-bev,n),0),(circ(r,n),bev),(circ(r,n),x1-x0-bev),(circ(r-bev,n),x1-x0)],[cap,m,cap],cap,cap)
    def pic(s,x,y,w,h,z,m):s.quad((x,y,z+.1),(x+w,y,z+.1),(x+w,y+h,z+.1),(x,y+h,z+.1),m,(0,1,1,1,1,0,0,0))
def tube(m,pts,r,mt,n=6):
    p=[np.array(q,float) for q in pts];rg=[];pu=None
    for i,q in enumerate(p):
        d=(p[min(i+1,len(p)-1)]-p[max(i-1,0)]);d/=np.linalg.norm(d);h=np.array([0,0,1.]) if abs(d[2])<.9 else np.array([1.,0,0]);u=np.cross(d,h) if pu is None else pu-d*(pu@d);u/=np.linalg.norm(u);pu=u;v=np.cross(d,u);rg.append([tuple(q+r*(math.cos(2*math.pi*(j+.5)/n)*u+math.sin(2*math.pi*(j+.5)/n)*v)) for j in range(n)])
    for a,b in zip(rg,rg[1:]):
        for j in range(n):k=(j+1)%n;m.quad(a[j],a[k],b[k],b[j],mt)
    m.cap(rg[0],mt);m.cap(rg[-1],mt)
kit.tube=tube
# ------------------------------------------------ обработка
SMALL=1.5
def nrmq(p):
    n=np.cross(p[1]-p[0],p[2]-p[0])+np.cross(p[2]-p[0],p[3]-p[0]);l=np.linalg.norm(n);return n/l if l>1e-7 else None
def area(p):return (np.linalg.norm(np.cross(p[1]-p[0],p[2]-p[0]))+np.linalg.norm(np.cross(p[2]-p[0],p[3]-p[0])))/2
def tris(qs):
    a=np.zeros(len(qs)*2,TRI);k=0
    for p,m,uv in qs:
        for i,j in((1,2),(2,3)):
            e1,e2=p[i]-p[0],p[j]-p[0];n=np.cross(e1,e2);l=np.linalg.norm(n)
            if l<1e-9:continue
            a[k]['a']=p[0];a[k]['e1']=e1;a[k]['e2']=e2;a[k]['n']=n/l;a[k]['m']=m;k+=1
    return a[:k].copy()
def cent(p):
    c=(p[0]+p[2])/2;return c,[c,(p[0]+p[1]+p[2])/3,c,(p[0]+p[2]+p[3])/3]
TRUST=set();FLATM=set()        # материалы без затенения по углам: большие плоскости с вырезами
ONE=False
HC={}
def holes(qs):
    """Непрозрачные куски картинок с дырками: свет не проходит сквозь стенку только потому, что в ней есть окошко."""
    o=[];mt=lm.mat((201,200,200));mats()
    for p,m,uv in qs:
        k=RK[m][5]
        if uv is None or k<0 or IMGS[k].getextrema()[3][0]==255:continue
        if k not in HC:
            a=np.asarray(IMGS[k])[:,:,3]>0;a=a.copy();h,w=a.shape;L_=[]
            while a.any():
                y,x=np.argwhere(a)[0];x1=x
                while x1<w and a[y,x1]:x1+=1
                y1=y
                while y1<h and a[y1,x:x1].all():y1+=1
                a[y:y1,x:x1]=False;L_.append((x/w,y/h,x1/w,y1/h))
            HC[k]=L_
        A_,B_,O=np.linalg.lstsq(np.column_stack([np.array(uv).reshape(4,2),np.ones(4)]),np.array(p),rcond=None)[0]
        for x0,y0,x1,y1 in HC[k]:o.append(([O+A_*u+B_*v for u,v in((x0,y1),(x1,y1),(x1,y0),(x0,y0))],mt,None))
    return o
def process(qs,floor=-1e6,ao_w=.62,rays=128):
    """-> [(p,normal,shade4,mat,uv)] с правильной стороной наружу и без спрятанных граней."""
    mats();qs=[q for q in qs if nrmq(q[0]) is not None and area(q[0])>.004]
    t=tris([q for q in qs if q[2] is None or RK[q[1]][5]<0 or IMGS[RK[q[1]][5]].getextrema()[3][0]==255]+holes(qs));cm=(CMat*len(lm.MATS))(*[CMat(*q) for q in lm.MATS]);P=[];N=[]
    for i in range(len(cm)):
        k=RK[i];cm[i].tex=-1
        if k[5]>=0 and IMGS[k[5]].getextrema()[3][0]<255:cm[i].emit=-1          # наклейка с прозрачными местами не прячет то, что под ней
    for p,m,uv in qs:
        n=nrmq(p);c,g=cent(p)                                # точки берём на самих треугольниках: грань бывает чуть изогнутой
        s=[c]+[x+(g[i]-x)*.12 for i,x in enumerate(p)]+[x+(g[i]-x)*.015 for i,x in enumerate(p)]+[(p[i]+p[(i+1)%4])/2*.9+g[1 if i<2 else 3]*.1 for i in range(4)]
        for sg in(1,-1):
            for x in s:P.append(x+n*sg*.004);N.append(n*sg)
    # тень в углах: точка чуть сдвинута к середине грани
    for p,m,uv in qs:
        n=nrmq(p);c,g=cent(p)
        for sg in(1,-1):
            for i,x in enumerate(p):
                d=g[i]-x;l=np.linalg.norm(d);P.append(x+d*min(.45,1.4/max(l,1e-6))+n*sg*.004);N.append(n*sg)
    P=np.array(P,np.float32);N=np.array(N,np.float32);ao=np.zeros(len(P),np.float32);es=np.zeros(len(P),np.int32);f=C.POINTER(C.c_float)
    k=len(qs)
    def go(t,a,b):A.probe(t.ctypes.data_as(C.c_void_p),len(t),cm,P[a:b].ctypes.data_as(f),N[a:b].ctypes.data_as(f),b-a,rays,C.c_float(9),C.c_float(floor if floor>-1e5 else 1e9),ao[a:b].ctypes.data_as(f),es[a:b].ctypes.data_as(C.POINTER(C.c_int)))
    go(t,0,k*26);t2=tris([q for q in qs if q[2] is None]);go(t2 if len(t2) else t,k*26,len(P))        # наклейки не отбрасывают тень на то, к чему приклеены
    es=es[:k*26].reshape(k,2,13).sum(2);mid=ao[:k*26].reshape(k,2,13)[:,:,0];ao=ao[k*26:].reshape(k,2,4);out=[]
    for i in range(k):                                       # вершины, утонувшие в соседней детали, не темнят всю грань
        for sg in(0,1):
            a=ao[i,sg];g=a>.1;f=a[g].mean() if g.any() else mid[i,sg];a[~g]=f;ao[i,sg]=np.maximum(a,min(.6,mid[i,sg]*.6))
    for i,(p,m,uv) in enumerate(qs):
        n=nrmq(p);key=RK[m];glass=key[4]<0;glow=key[4]>0
        sides=[int(es[i,0]*1.5+4<es[i,1])] if glass or (uv is not None) else [s for s in(0,1) if es[i,s]>=4]
        if m in TRUST and sides:sides=[0]                          # сторона известна заранее
        if uv is not None and max(es[i])<4:sides=[]
        if ONE and len(sides)==2 and uv is None and not glass:sides=[0 if es[i,0]>=es[i,1] else 1]   # оболочка с рисованным лицом: изнанку не видно
        for s in sides:
            if s==0:q,nn,u,a=p,n,uv,ao[i,0]
            else:q,nn,a=[p[0],p[3],p[2],p[1]],-n,ao[i,1][[0,3,2,1]];u=uv and (uv[0],uv[1],uv[6],uv[7],uv[4],uv[5],uv[2],uv[3])
            if len(p)==4 and np.allclose(p[2],p[3]) and s==1:q=[p[0],p[2],p[1],p[1]];a=ao[i,1][[0,2,1,1]];u=uv and (*uv[0:2],*uv[4:6],*uv[2:4],*uv[2:4])
            d=.845+.155*nn[1]+(.075*nn[2] if nn[2]>0 else .10*nn[2])-.045*abs(nn[0]) if nn[1]>=0 else .845+.24*nn[1]+.05*nn[2]-.045*abs(nn[0])
            if key[2]>0:d+=.10*nn[1]-.03
            if m in FLATM:a=np.ones(4)
            elif min(np.linalg.norm(q[1]-q[0]),np.linalg.norm(q[2]-q[1]))<.6:a=np.maximum(a,.82)   # тонкие кромки издалека рассыпались на тёмный пунктир
            sh=np.clip(d*(1-ao_w*(1-np.clip(a*1.08,0,1))),0,1)
            if glow:sh=np.full(4,1. if uv is not None else min(1.,.9+.1*nn[1]+(.04*nn[2] if nn[1]<.9 else 0)-.05*abs(nn[0])))   # лампочки чуть гранёные, а не плоские пятна
            if glass:sh=np.full(4,1.)
            out.append((q,nn,sh,m,u))
    return out
def zfight(name,qs,lim=.085):
    """Почти совпавшие параллельные грани разного цвета — будут мерцать."""
    from collections import defaultdict
    g=defaultdict(list)
    for i,(p,n,sh,m,u) in enumerate(qs):g[tuple(np.round(n,2)+0.)].append(i)
    bad=[]
    for n,L_ in g.items():
        n=np.array(n);n=n/np.linalg.norm(n);a=np.array([1.,0,0]) if abs(n[0])<.7 else np.array([0,1.,0]);U=np.cross(n,a);U/=np.linalg.norm(U);V=np.cross(n,U)
        D=[(qs[i][0][0]@n,i) for i in L_];D.sort()
        for x in range(len(D)):
            for y in range(x+1,len(D)):
                if D[y][0]-D[x][0]>lim:break
                i,j=D[x][1],D[y][1]
                if qs[i][3]==qs[j][3] and qs[i][4] is None:continue
                P=[np.array([[q@U,q@V] for q in qs[k][0]]) for k in(i,j)]
                if ov(P[0],P[1])>.03:bad.append((round(D[y][0]-D[x][0],3),i,j,np.round(np.mean(qs[j][0],0),1).tolist(),RK[qs[i][3]][0],RK[qs[j][3]][0]))
    if bad:print('  !! мерцание',name,len(bad));[print('    ',b) for b in bad[:12]]
    return bad
def ov(a,b):
    def ccw(p):
        s=sum(p[i][0]*p[(i+1)%len(p)][1]-p[(i+1)%len(p)][0]*p[i][1] for i in range(len(p)));return p if s>0 else p[::-1]
    a,b=ccw(a),ccw(b);o=[tuple(x) for x in a]
    for i in range(4):
        c,d=b[i],b[(i+1)%4]
        if np.hypot(*(d-c))<1e-6:continue
        f=lambda q:(d[0]-c[0])*(q[1]-c[1])-(d[1]-c[1])*(q[0]-c[0]);r=[]
        for k in range(len(o)):
            p,q=o[k],o[(k+1)%len(o)];fp,fq=f(p),f(q)
            if fp>=0:r.append(p)
            if fp*fq<0:t=fp/(fp-fq);r.append((p[0]+t*(q[0]-p[0]),p[1]+t*(q[1]-p[1])))
        o=r
        if not o:return 0
    return abs(sum(o[i][0]*o[(i+1)%len(o)][1]-o[(i+1)%len(o)][0]*o[i][1] for i in range(len(o)))/2)
# ------------------------------------------------ атлас
ATL=(512,256);WPX=(2.5,2.5)
class Atlas:
    def __init__(s):s.im=Image.new('RGBA',ATL,(0,0,0,0));s.im.paste((255,255,255,255),(0,0,6,6));s.pos={}
    def pack(s,ids):
        gl=glass();todo=[('glass',gl)]+[(i,IMGS[i]) for i in ids];todo.sort(key=lambda q:-q[1].height);x,y,h=8,0,0
        for k,im in todo:
            w,hh=im.size
            if x+w+2>ATL[0]:x=0;y+=h;h=0
            if y+hh+2>ATL[1]:raise SystemExit('атлас полон')
            b=Image.new('RGBA',(w+2,hh+2));b.paste(im,(1,1));b.paste(im.crop((0,0,w,1)),(1,0));b.paste(im.crop((0,hh-1,w,hh)),(1,hh+1));b.paste(b.crop((1,0,2,hh+2)),(0,0));b.paste(b.crop((w,0,w+1,hh+2)),(w+1,0));s.im.paste(b,(x,y));s.pos[k]=(x+1,y+1,w,hh);x+=w+2;h=max(h,hh+2)
        print('атлас',y+h,'строк из',ATL[1])
def glass():
    im=Image.new('RGBA',(32,48),(226,242,255,26))
    for y in range(48):
        for x in range(32):
            k=x+y*.8
            if 15<=k<21 or 24<=k<26:im.putpixel((x,y),(255,255,255,70))
    return im
def tiny(q0):
    """Мелкие детали, которые издалека не рисуются: деталь мелкая, только если мелкая целиком, иначе в ней видны дырки."""
    par=list(range(len(q0)));see={}
    def f(i):
        while par[i]!=i:par[i]=par[par[i]];i=par[i]
        return i
    for i,q in enumerate(q0):
        for x in q[0]:
            k=tuple(np.round(np.array(x),2)+0.)
            if k in see:par[f(i)]=f(see[k])
            else:see[k]=i
    G={}
    for i in range(len(q0)):G.setdefault(f(i),[]).append(i)
    o=[False]*len(q0)
    for g in G.values():
        p=np.concatenate([np.array(q0[i][0]) for i in g]);e=np.sort(p.max(0)-p.min(0))[::-1]
        if e[0]<2.6 or e[1]<.75 and e[0]<14:
            for i in g:o[i]=True
    return o
def write(path,machines_parts,scale,atl):
    """machines_parts: {часть: (piv, [квады по цветам])}"""
    V=len(next(iter(machines_parts.values()))[1]);b=bytearray(b'ARC1');b+=struct.pack('>ii',V,len(machines_parts))
    for n,(piv,vs) in machines_parts.items():
        q0=vs[0];nq=len(q0)
        for v in vs:assert len(v)==nq,(n,[len(v) for v in vs])
        s=n.encode();b+=struct.pack('>H',len(s))+s+struct.pack('>3f',*[c*scale for c in piv])+struct.pack('>i',nq)
        P=np.array([[x for x in q[0]] for q in q0],float).reshape(-1)*scale if nq else np.zeros(0);b+=P.astype('>f4').tobytes();b+=np.array([q[1] for q in q0],float).reshape(-1).astype('>f4').tobytes()
        b+=bytes([int(round(x*255)) for q in q0 for x in q[2]])
        fl=[];sm=tiny(q0)
        for q in q0:
            e=RK[q[3]][4];p=np.array(q[0]);ext=np.sort(p.max(0)-p.min(0))[::-1];fl.append((1 if e>0 else 0)|(2 if e<0 else 0)|(4 if sm[len(fl)] else 0))
        b+=bytes(fl)
        for v in vs:
            col=[];uv=[]
            for q in v:
                k=RK[q[3]];c=[int(max(0,min(255,round(x)))) for x in k[0]];col.append(c[0]<<16|c[1]<<8|c[2])
                if k[4]<0:x,y,w,h=atl.pos['glass'];u=(0,1,1,1,1,0,0,0) if q[4] is None else q[4]
                elif k[5]>=0:x,y,w,h=atl.pos[k[5]];u=q[4]
                else:uv+=[WPX[0],WPX[1]]*4;continue
                uv+=[z for i in range(4) for z in(x+u[2*i]*w,y+u[2*i+1]*h)]
            b+=np.array(col,dtype='>i4').tobytes()+np.array(uv,dtype='>f4').tobytes()
    open(path,'wb').write(b);return len(b)
RQ=np.dtype([('x','4f4'),('y','4f4'),('z','4f4'),('u','4f4'),('w','4f4'),('c','(4,3)f4'),('mode','i4')])
class Seen:
    """Предпросмотр как в игре."""
    def __init__(s,atl,scale):s.a=atl;s.k=scale;s.L=[]
    def add(s,qs,Mx=np.eye(4),tint=None,bright=1.):
        """Mx — в блоках; вершины в единицах модели."""
        o=np.zeros(len(qs),RQ);R,t=Mx[:3,:3],Mx[:3,3]
        for i,(p,n,sh,m,u) in enumerate(qs):
            k=RK[m];P=np.array(p)*s.k@R.T+t;o[i]['x']=P[:,0];o[i]['y']=P[:,1];o[i]['z']=P[:,2];c=np.array(k[0],float)/255
            if tint is not None:c=c*np.array(tint)/255
            o[i]['c']=(sh if k[4]>0 else sh*bright)[:,None]*c[None];o[i]['mode']=1 if k[4]<0 else 0
            if k[4]<0:x,y,w,h=s.a.pos['glass'];uv=(0,1,1,1,1,0,0,0) if u is None else u
            elif k[5]>=0:x,y,w,h=s.a.pos[k[5]];uv=u
            else:o[i]['u']=2.5;o[i]['w']=2.5;continue
            o[i]['u']=[x+uv[2*j]*w for j in range(4)];o[i]['w']=[y+uv[2*j+1]*h for j in range(4)]
        s.L.append(o)
    def shot(s,W,H,eye,at,fov=70,bg=(196,206,222),ss=2):
        q=np.concatenate(s.L).copy();e=np.array(eye,float);f=np.array(at,float)-e;f/=np.linalg.norm(f);r=np.cross(f,(0,1,0));r/=np.linalg.norm(r);u=np.cross(r,f)
        X_=q['x']-e[0];Y=q['y']-e[1];Z=q['z']-e[2];q['x']=X_*r[0]+Y*r[1]+Z*r[2];q['y']=X_*u[0]+Y*u[1]+Z*u[2];q['z']=X_*f[0]+Y*f[1]+Z*f[2]
        w,h=W*ss,H*ss;zb=np.zeros((h,w),np.float32);im=np.ones((h,w,3),np.float32)*np.array(bg,np.float32)/255;tx=np.ascontiguousarray(np.asarray(s.a.im));g=C.POINTER(C.c_float)
        A.rast(q.ctypes.data_as(C.c_void_p),len(q),tx.ctypes.data_as(C.c_void_p),tx.shape[1],tx.shape[0],w,h,C.c_float(math.tan(math.radians(fov/2))),zb.ctypes.data_as(g),im.ctypes.data_as(g))
        return Image.fromarray((np.clip(im,0,1)*255+.5).astype(np.uint8)).resize((W,H),Image.BOX)
