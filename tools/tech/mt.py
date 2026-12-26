"""Поверхности: эмаль, дерево, хром, латунь — светлая кромка, тёплая тень, рисунок деталей поверх объёма."""
import sys;sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__)))
from pix import *
import pix
KIND={};PMASK={};PAINT={}                                             # рисованные плоскости: материал -> картинка, на неё тоже ложится тень
def K_(c,k='e'):
    m=lm.mat(tuple(c),{'e':.31,'w':.32,'c':.33,'b':.34,'p':.35}[k],0,.3,0);KIND[m]=k;return m
def dirs2(n):
    x,y,z=n;return .80*x*x+(1.05 if y>0 else .55)*y*y+(.97 if z>0 else .86)*z*z
def bake2(qs,floor=-1e6,den=1.,rays=128,rad=11.,ao_w=.78):
    out=ex.process(qs,floor=floor);cm=(CMat*len(lm.MATS))(*[CMat(*q) for q in lm.MATS])
    for i in range(len(cm)):cm[i].tex=-1
    t=ex.tris([q for q in qs if nrmq(q[0]) is not None and (q[2] is None or q[1] in PAINT)]);f=C.POINTER(C.c_float)
    def ao(P,N,rays=rays):
        P=np.array(P,np.float32);N=np.array(N,np.float32);a=np.zeros(len(P),np.float32);e=np.zeros(len(P),np.int32)
        ex.A.probe(t.ctypes.data_as(C.c_void_p),len(t),cm,P.ctypes.data_as(f),N.ctypes.data_as(f),len(P),rays,C.c_float(rad),C.c_float(floor),a.ctypes.data_as(f),e.ctypes.data_as(C.POINTER(C.c_int)));return a
    G={};res=[]
    for q in out:
        p,n,sh,m,u=q;k=RK[m]
        if m in PAINT:
            im=np.asarray(PAINT[m]).astype(float);h,w=im.shape[:2];q4=[np.array(x,float) for x in p];uv=np.array(u).reshape(4,2)
            G_=np.linalg.lstsq(np.column_stack([uv,np.ones(4)]),np.array(q4),rcond=None)[0];A_,B_,O=G_
            pts=[O+A_*((x+.5)/w)+B_*((y+.5)/h)+n*.03 for y in range(h) for x in range(w)];a=ao(pts,[n]*len(pts),640).reshape(h,w);a=np.where(a<.03,.35,a);a=a if m not in PMASK or not PMASK[m].any() else a[tuple(nd.distance_transform_edt(~PMASK[m],return_distances=False,return_indices=True))];a=nd.gaussian_filter(a,1.1,mode='nearest')
            oc=(1-ao_w*.85*(1-np.clip(a*1.06,0,1)))[:,:,None];im=im.copy();im[:,:,:3]*=dirs2(n)*oc**np.array([.86,1.,1.14]);T_=lm.mat(WH,.4,0,.3,0,texture(Image.fromarray(np.clip(im,0,255).astype(np.uint8),'RGBA')));res.append((p,n,np.ones(4),T_,u));continue
        if u is not None or k[4]!=0:
            if u is not None and k[4]==0:old=.845+.155*n[1]+(.075*n[2] if n[2]>0 else .1*n[2])-.045*abs(n[0]);sh=np.clip(np.array(sh)/old*dirs2(n),0,1)
            res.append((p,n,sh,m,u));continue
        G.setdefault((m,*np.round(n,2),round(float(np.array(p[0])@n),2)),[]).append(q)
    for key_,L_ in G.items():
        m=key_[0];kd=KIND.get(m,'e');n=np.array(L_[0][1]);col=np.array(RK[m][0],float)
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
        pts=[(U*(xs[y,x]/den)+V*(ys[y,x]/den)+n*(d+.03)) for y in range(h) for x in range(w)];a=ao(pts,[n]*len(pts)).reshape(h,w);good=mask&(a>.03)
        if not good.any():a[:]=.8
        else:idx=nd.distance_transform_edt(~good,return_distances=False,return_indices=True);a=a[tuple(idx)]
        occ=ao_w*(1-np.clip(a*1.06,0,1));M=np.pad(mask,1)
        up,dn,lf,rt=[mask&~s for s in(M[2:,1:-1],M[:-2,1:-1],M[1:-1,:-2],M[1:-1,2:])]
        big=min(1.,min(w,h)/7);lv=np.ones((h,w))
        k={'e':(.11,-.09,.05),'w':(.13,-.12,.05),'c':(.10,-.12,.04),'b':(.14,-.12,.05),'p':(.05,-.04,.02)}[kd];side_=abs(n[1])<.75
        lv+=big*(k[0]*up+k[1]*dn+k[2]*(lf|rt)) if side_ else big*k[0]*.6*(up|dn|lf|rt)
        in2=mask&~(up|dn|lf|rt);M2_=np.pad(in2,1);u2=in2&~M2_[2:,1:-1];lv+=big*k[0]*.3*u2*(1 if side_ else .5)
        yy=(np.arange(h)+.5)/h;
        if side_ and h>6:lv+=(.05*(yy-.5))[:,None]
        c3=np.array(col)[None,None]*np.ones((h,w,1))
        II,JJ=np.meshgrid((np.arange(w)+i0+int(abs(d)*7))%256,(np.arange(h)+j0+int(abs(d)*3))%256)
        if kd=='w':
            long_=h>=w if side_ else False;A,B=(II,JJ) if long_ else (JJ,II)       # волокна вдоль длинной стороны
            g=1.1*pix.G1[(A*5)%256,(B//7+A*3)%256]+.8*pix.G1[(A*3+9)%256,(B//13+A)%256]+.35*pix.G1[A,B]
            lv+=.050*g;hue=.05*pix.G1[(A*7+3)%256,(B//9)%256];c3=c3*(1+np.dstack([hue*.5,hue*0,-hue*1.6]))
        elif kd=='e':lv+=.011*pix.G2[JJ,II]+.012*pix.G4[JJ,II]
        elif kd=='p':lv+=.012*pix.G1[JJ,II]+.012*pix.G2[JJ,II]
        elif kd in 'cb':
            q=(yy if h>1 else np.array([.6]));band=np.interp(q,[0,.18,.36,.5,.62,.8,1],[-.20,-.05,.02,-.12,.10,.14,.04])
            if side_ and h>=3:lv+=band[:,None]
            lv+=.012*pix.G1[JJ,II]
        lum=np.clip(lv*dirs2(n),0,1.25);rgb=c3*lum[:,:,None]
        sh_=(1-occ)[:,:,None];rgb=rgb*(sh_**np.array([.86,1.,1.14]))                      # тень тёплая, а не серая
        im=np.zeros((h,w,4),np.uint8);im[:,:,:3]=np.clip(rgb,0,255);im[:,:,3]=255
        T_=lm.mat(WH,.4,0,.3,0,texture(Image.fromarray(im[::-1],'RGBA')))
        for (q,p) in zip(L_,P2):
            uv=[]
            for x in p:uv+=[(x[0]-i0)/w,1-(x[1]-j0)/h]
            res.append((q[0],q[1],np.ones(4),T_,tuple(uv)))
    ex.mats();return res
