"""Пиксельная поверхность: у каждой плоскости своя картинка 32 точки на блок — зерно, мягкие тени от деталей, темнее к краям."""
import sys;sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__)))
from money import *
import ex,colorsys
from scipy import ndimage as nd
ex.ATL=(1024,1024)
SOL=set()                                                    # материалы-картинки, которые тоже отбрасывают тень
def mute(c,s=.62,v=.88):
    h,a,b=colorsys.rgb_to_hsv(*[max(0,min(255,x))/255 for x in c[:3]]);q=[x*255 for x in colorsys.hsv_to_rgb(h,a*s,b*v)];return tuple(x*.95+y*.05 for x,y in zip(q,(120,104,80)))
def mute_im(im,s=.62,v=.88,grain=.03,seed=1):
    a=np.asarray(im.convert('RGBA')).astype(float).copy();R=np.random.RandomState(seed);cs={}
    for y in range(a.shape[0]):
        for x in range(a.shape[1]):
            k=tuple(a[y,x,:3]);cs.setdefault(k,mute(k,s,v));a[y,x,:3]=cs[k]
    a[:,:,:3]*=1+R.uniform(-grain,grain,a.shape[:2])[:,:,None];return Image.fromarray(np.clip(a,0,255).astype(np.uint8),'RGBA')
def dirs(n):
    x,y,z=n;return .72*x*x+(1. if y>0 else .5)*y*y+(.88 if z>0 else .8)*z*z
FN=R0=np.random.RandomState(7)
G1=R0.uniform(-1,1,(256,256));G2=np.kron(R0.uniform(-1,1,(128,128)),np.ones((2,2)));G3=np.kron(R0.uniform(-1,1,(64,128)),np.ones((4,2)));G4=np.kron(R0.uniform(-1,1,(32,32)),np.ones((8,8)))
def grain(i,j,k,wood=0):
    """Зерно по координатам точки — соседние грани не рвут рисунок."""
    i,j=(i+k*37)%256,(j+k*91)%256
    if wood:return .5*G1[j,i]+1.3*G3[i%256,(j)%256]+.6*G2[j,i]
    return .55*G1[j,i]+.7*G2[j,i]+.6*G3[j,i]+.45*G4[j,i]
def bake(qs,floor=-1e6,den=1.,amp=.021,edge=.13,rays=96,ao_w=.75,rad=9.,wood=()):
    """quads -> quads с картинками. den — точек на единицу модели."""
    out=ex.process(qs,floor=floor);cm=(CMat*len(lm.MATS))(*[CMat(*q) for q in lm.MATS])
    for i in range(len(cm)):cm[i].tex=-1
    t=ex.tris([q for q in qs if nrmq(q[0]) is not None and (q[2] is None)]);f=C.POINTER(C.c_float)
    def ao(P,N):
        P=np.array(P,np.float32);N=np.array(N,np.float32);a=np.zeros(len(P),np.float32);e=np.zeros(len(P),np.int32)
        ex.A.probe(t.ctypes.data_as(C.c_void_p),len(t),cm,P.ctypes.data_as(f),N.ctypes.data_as(f),len(P),rays,C.c_float(rad),C.c_float(floor),a.ctypes.data_as(f),e.ctypes.data_as(C.POINTER(C.c_int)));return a
    G={};res=[]
    for q in out:
        p,n,sh,m,u=q;k=RK[m]
        if u is not None or k[4]!=0:
            if u is not None and k[4]==0:d=dirs(n);old=.845+.155*n[1]+(.075*n[2] if n[2]>0 else .1*n[2])-.045*abs(n[0]);sh=np.clip(np.array(sh)/old*d,0,1)
            res.append((p,n,sh,m,u));continue
        G.setdefault((m,*np.round(n,2),round(float(np.array(p[0])@n),2)),[]).append(q)
    for key,L_ in G.items():
        m=key[0];n=np.array(L_[0][1]);col=RK[m][0]
        if abs(n[1])>.75:U=np.array([1.,0,0])
        else:U=np.cross((0,1.,0),n);U/=np.linalg.norm(U)
        U=U-n*(U@n);U/=np.linalg.norm(U);V=np.cross(n,U)
        P2=[np.array([[x@U,x@V] for x in map(np.array,q[0])])*den for q in L_];A2=np.concatenate(P2);i0,j0=np.floor(A2.min(0)+1e-3).astype(int);i1,j1=np.ceil(A2.max(0)-1e-3).astype(int);w,h=max(1,i1-i0),max(1,j1-j0)
        d=float(np.array(L_[0][0][0])@n);mask=np.zeros((h,w),bool);xs,ys=np.meshgrid(np.arange(w)+i0+.5,np.arange(h)+j0+.5)
        for p in P2:
            a=sum(p[i][0]*p[(i+1)%4][1]-p[(i+1)%4][0]*p[i][1] for i in range(4));p=p if a>0 else p[::-1];s=np.ones((h,w),bool)
            for i in range(4):
                c,e=p[i],p[(i+1)%4]
                if np.hypot(*(e-c))>1e-6:s&=((e[0]-c[0])*(ys-c[1])-(e[1]-c[1])*(xs-c[0]))>=-.35*np.hypot(*(e-c))
            mask|=s
        if not mask.any():mask[:]=True
        pts=[(U*(xs[y,x]/den)+V*(ys[y,x]/den)+n*(d+.03)) for y in range(h) for x in range(w)];a=ao(pts,[n]*len(pts)).reshape(h,w)
        good=mask&(a>.03)
        if not good.any():a[:]=.8
        else:idx=nd.distance_transform_edt(~good,return_distances=False,return_indices=True);a=a[tuple(idx)]
        light=1-ao_w*(1-np.clip(a*1.06,0,1));dist=nd.distance_transform_edt(np.pad(mask,1))[1:-1,1:-1]
        big=min(1,min(w,h)/10);lv=1-edge*big*np.where(dist<=1.01,1,np.where(dist<=2.1,.55,np.where(dist<=3.2,.28,np.where(dist<=4.3,.1,0))))
        II,JJ=(np.arange(w)+i0),(np.arange(h)+j0);g=np.array([[grain(int(i),int(j),int(abs(d)*3)+int(n[0]*2+n[2]*5+9),m in wood) for i in II] for j in JJ])
        am=amp*(1.8 if m in wood else 1)*(1 if max(col)>70 else .7);lum=light*lv*(1+am*g)*dirs(n);warm=np.array([1,.995,.975])
        im=np.zeros((h,w,4),np.uint8);im[:,:,:3]=np.clip(np.array(col)[None,None]*lum[:,:,None]*(warm if max(col)>70 else 1),0,255);im[:,:,3]=255
        T_=lm.mat(WH,.4,0,.3,0,texture(Image.fromarray(im[::-1],'RGBA')));ex.mats()
        for (q,p) in zip(L_,P2):
            uv=[]
            for x in p:uv+=[(x[0]-i0)/w,1-(x[1]-j0)/h]
            res.append((q[0],q[1],np.ones(4),T_,tuple(uv)))
    ex.mats();return res
