"""Запекание: каждому многоугольнику сцены — свой кусочек атласа, где цвет уже умножен на свет и тени.
В игре остаётся только нарисовать готовые текстуры: никакого расчёта света, а вид — как на концепте."""
from r3 import *
BK=clib('bake','-fopenmp')
SUN=np.array([-.45,.85,.6]);SUN=SUN/np.linalg.norm(SUN)
LIGHT=dict(suncol=(.52,.46,.36),up=(.67,.65,.72),dn=(.62,.55,.65),ao=.5,aor=.42,soft=.05,bounce=.16)
def cr2(a,b):return a[...,0]*b[...,1]-a[...,1]*b[...,0]
class Atlas:
    """полочная упаковка плиток с каймой в 1 пиксель"""
    def __init__(s,w,h):s.w,s.h=w,h;s.im=np.zeros((h,w,4),np.uint8);s.seen={};s.tiles=[];s.used=0
    def add(s,t):
        k=(t.shape,t.tobytes())
        if k not in s.seen:s.seen[k]=len(s.tiles);s.tiles.append([t,None])
        return s.seen[k]
    def pack(s):
        o=sorted(range(len(s.tiles)),key=lambda i:(-s.tiles[i][0].shape[0],-s.tiles[i][0].shape[1]));sky=[0]*s.w
        # «горизонт»: ставим плитку туда, где она ляжет ниже всего
        import heapq
        for i in o:
            t=s.tiles[i][0];h,w=t.shape[0]+2,t.shape[1]+2;best=None;x=0
            while x+w<=s.w:
                m=max(sky[x:x+w])
                if best is None or m<best[0]:best=(m,x)
                # перескочить за самый высокий столбик
                q=x+w-1
                while sky[q]<m:q-=1
                x=max(x+1,q+1) if m>0 else x+w if best[0]==0 else x+1
                if best[0]==0:break
            y,x=best
            if y+h>s.h:raise SystemExit(f'атлас {s.w}x{s.h} мал')
            for q in range(x,x+w):sky[q]=y+h
            s.im[y+1:y+h-1,x+1:x+w-1]=t;s.im[y,x+1:x+w-1]=t[0];s.im[y+h-1,x+1:x+w-1]=t[-1];s.im[y:y+h,x]=s.im[y:y+h,x+1];s.im[y:y+h,x+w-1]=s.im[y:y+h,x+w-2]
            s.tiles[i][1]=(x+1,y+1)
        s.used=max(sky);return s
def mapping(P,UV,n):
    """как пиксели плитки ложатся на многоугольник: (координаты вершин в пикселях, функция пиксель->мир, функция пиксель->uv картинки)"""
    e=UV-UV[0];A=np.c_[UV,np.ones(len(UV))]
    if np.linalg.matrix_rank(e,tol=1e-3)==2:
        X,res,rk,sv=np.linalg.lstsq(A,P,rcond=None)
        if np.abs(A@X-P).max()<2e-3:return UV,lambda q:np.c_[q,np.ones(len(q))]@X,lambda q:q
    t=max((P[(i+1)%len(P)]-P[i] for i in range(len(P))),key=np.linalg.norm);t=t/np.linalg.norm(t);b=np.cross(n,t)
    if b[1]>0:b=-b
    ar=lambda q:abs(sum(cr2(q[i]-q[0],q[i+1]-q[0]) for i in range(1,len(q)-1)))
    p2=np.c_[(P-P[0])@t,(P-P[0])@b];aw,au=ar(p2),ar(UV);k=float(np.clip(math.sqrt(au/aw) if aw>1e-9 and au>1e-6 else 16,4,40));m=p2*k;o=m.min(0);m=m-o
    def world(q):return P[0]+((q[:,:1]+o[0])/k)*t+((q[:,1:]+o[1])/k)*b
    def uv(q):
        r=np.zeros_like(q);best=np.full(len(q),-1e9)
        for i in range(1,len(P)-1):
            a0,b0,c0=m[0],m[i],m[i+1];d=cr2(b0-a0,c0-a0)
            if abs(d)<1e-9:continue
            v=cr2(q-a0,c0-a0)/d;w=cr2(b0-a0,q-a0)/d;u=1-v-w;inside=np.minimum(np.minimum(u,v),w);z=inside>best;best=np.maximum(best,inside);rr=u[:,None]*UV[0]+v[:,None]*UV[i]+w[:,None]*UV[i+1];r[z]=rr[z]
        return r
    return m,world,uv
def clampin(q,m):
    """пиксели, чей центр чуть вне многоугольника, — к ближайшей точке внутри (иначе по краям ползут чужие тени)"""
    c=m.mean(0);q=q.copy();n=len(m);sg=np.sign(sum(cr2(m[i]-c,m[(i+1)%n]-c) for i in range(n))) or 1
    for _ in range(3):
        for i in range(n):
            a,b=m[i],m[(i+1)%n];d=b-a;l=np.linalg.norm(d)
            if l<1e-6:continue
            nn=np.array([-d[1],d[0]])/l*sg;k=(q-a)@nn-.04;z=k<0;q[z]-=k[z,None]*nn
    return q
def tris_of(scene,solid=True):
    T=[];A=[]
    mean=[(t[...,:3][t[...,3]>100].mean(0) if (t[...,3]>100).any() else np.zeros(3))/255 for t in scene.tx];hole=[(t[...,3]<100).mean()>.02 for t in scene.tx]
    for P,UV,ti,n,emi,a,two,cast in scene.polys:
        if a<1 or not cast or hole[ti]:continue
        for k in range(1,len(P)-1):T.append(P[[0,k,k+1]].ravel());A.append(mean[ti]*(1 if emi else .85))
    return T,A
class Baker:
    def __init__(s,atlas,lamps=(),sun=SUN,**kw):s.at=atlas;s.L=dict(LIGHT,**kw);s.lamps=lamps;s.sun=np.array(sun,float)/np.linalg.norm(sun)
    def occluders(s,*scenes):
        T,A=[],[]
        for q in scenes:t,a=tris_of(q);T+=t;A+=a
        s.T=np.array(T,np.float32).reshape(-1,9).copy();s.A=np.array(A,np.float32).reshape(-1,3).copy();return s.load()
    def load(s):
        """дерево лучей в C одно на всех: строим для того, кто печёт сейчас"""
        Baker.now=s;BK.build(len(s.T),s.T.ctypes.data_as(ctypes.c_void_p));return s
    def shade(s,p,n,ns=24,na=48):
        if Baker.now is not s:s.load()
        c=lambda a:a.ctypes.data_as(ctypes.c_void_p);p=np.asarray(p,np.float32).copy();n=np.asarray(n,np.float32).copy();o=np.zeros((len(p),5),np.float32);sun=s.sun.astype(np.float32).copy();L=s.L
        BK.light(len(p),c(p),c(n),c(sun),ctypes.c_float(L['soft']),ns,ctypes.c_float(L['aor']),na,c(s.A),None,c(o))
        up,dn=np.array(L['up']),np.array(L['dn']);t=(n[:,1:2]+1)/2;amb=(dn+(up-dn)*t)*(1+.07*n[:,2:3]-.05*n[:,0:1]);oc=1-np.clip(o[:,1:2]*1.7,0,1)*L['ao']
        l=amb*oc+np.array(L['suncol'])*np.clip(n@s.sun,0,1)[:,None]*o[:,:1]*(.6+.4*oc)+o[:,2:]*L['bounce']+np.array(L.get('front',(0,0,0)))*np.clip(-n[:,2:3],0,1)*oc
        for (x,y,z,col,r) in s.lamps:
            d=np.array([x,y,z])-p;dd=np.linalg.norm(d,axis=1,keepdims=True);l=l+np.array(col)*(np.clip(1-dd/r,0,1)**2*(np.clip((n*d).sum(1,keepdims=True)/(dd+1e-6),0,1)*.75+.25))*oc
        return l
    def part(s,scene,keep=None):
        """запечь сцену в список (вершины Mx3, плитка, uv в плитке, прозрачность, свечение)"""
        jobs=[];P_,N_=[],[]
        for i,(P,UV,ti,n,emi,a,two,cast) in enumerate(scene.polys):
            if keep is not None and not keep[i]:continue
            P=np.asarray(P,float);UV=np.asarray(UV,float);tx=scene.tx[ti]
            if np.linalg.norm(sum(np.cross(P[k]-P[0],P[k+1]-P[0]) for k in range(1,len(P)-1)))<1e-7:continue
            m,W_,U_=mapping(P,UV,n);u0=np.floor(m.min(0)+2e-3).astype(int);u1=np.maximum(u0+1,np.ceil(m.max(0)-2e-3).astype(int));w,h=u1-u0
            yy,xx=np.mgrid[0:h,0:w];q=np.c_[xx.ravel()+.5+u0[0],yy.ravel()+.5+u0[1]];qi=clampin(q,m);uv=U_(qi) if U_(qi) is not qi else q
            tu=np.floor(uv[:,0]+1e-4).astype(int)%tx.shape[1];tv=np.floor(uv[:,1]+1e-4).astype(int)%tx.shape[0];col=tx[tv,tu]
            jobs.append((P,m-u0,w,h,col,emi,a));
            if a>=1 and not emi:P_.append(W_(qi));N_.append(np.repeat(np.asarray(n,float)[None],len(q),0))
        L=s.shade(np.concatenate(P_),np.concatenate(N_)) if P_ else None;k=0;out=[]
        for P,m,w,h,col,emi,a in jobs:
            c=col[:,:3].copy();al=np.where(col[:,3]>100,255,0) if a>=1 else col[:,3]*a
            if a>=1 and not emi:c=c*L[k:k+w*h];k+=w*h
            elif emi:c=c*emi
            c=np.clip(c,0,255);op=al>0
            if op.all() and (c.max(0)-c.min(0)).max()<=5:t=(np.round(c.mean(0)/3)*3).clip(0,255);tile=np.array([[[*t,al.mean()]]]).round().astype(np.uint8);m=np.full_like(m,.5)
            else:
                if (~op).any() and op.any():c[~op]=c[op].mean(0)
                tile=np.dstack([c.reshape(h,w,3),al.reshape(h,w)]).round().clip(0,255).astype(np.uint8);m=np.clip(m,.03,[w-.03,h-.03])
            out.append((P,s.at.add(tile),m,a<1))
        return out
