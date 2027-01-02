"""Рисует одежду на игроке: z-буфер, те же шкурки и свет, что в игре."""
import numpy as np
from mesh import read, HOME
from PIL import Image
M = HOME + '/'
ATL=[None]
def atlas():
    if ATL[0] is None: ATL[0]=np.asarray(Image.open(M+'textures/block/cloth.png').convert('RGBA')).astype(float)
    return ATL[0]
BONE=dict(head=(0,24,0),hat=(0,24,0),**{'in':(0,24,0)},body=(0,24,0),hips=(0,24,0),tail=(0,24,0),straps=(0,24,0),larm=(5,22,0),rarm=(-5,22,0),lleg=(1.9,12,0),rleg=(-1.9,12,0))
def place(name,part,ang=None):
    p=part['pos']*16+np.array(part['p'],'f4')*(16 if name in('tail',) else 0); n=part['nor']
    if ang and name in ang:
        a=np.radians(ang[name]); c,s=np.cos(a),np.sin(a); R=np.array([[1,0,0],[0,c,-s],[0,s,c]]); p=p@R.T; n=n@R.T
    return p+np.array(BONE[name]),n
def skin(ang=None):
    """Голый игрок 64×64-манекен: ящики."""
    out=[]
    for nm,(w,h,d),(x0,y0,z0) in (('head',(8,8,8),(-4,0,-4)),('body',(8,12,4),(-4,-12,-2)),('larm',(4,12,4),(-1,-10,-2)),('rarm',(4,12,4),(-3,-10,-2)),('lleg',(4,12,4),(-2,-12,-2)),('rleg',(4,12,4),(-2,-12,-2))):
        a=np.array([x0,y0,z0],float); b=a+[w,h,d]
        F=[]
        for ax in range(3):
            for s in (0,1):
                u,v=[i for i in range(3) if i!=ax]; q=np.zeros((4,3)); q[:,ax]=(a,b)[s][ax]
                q[:,u]=[a[u],b[u],b[u],a[u]]; q[:,v]=[a[v],a[v],b[v],b[v]]; n=np.zeros(3); n[ax]=1 if s else -1; F.append((q,n))
        pos=np.array([f[0] for f in F])/16; out.append((nm,dict(p=(0,0,0),pos=pos,nor=np.array([f[1] for f in F]),uv=None,n=6)))
    return out
def draw(items,size=(300,420),yaw=25,pitch=8,scale=11,center=(0,16,0),bg=(236,232,224),ang=None,ss=2,world=None):
    W,H=size[0]*ss,size[1]*ss; col=np.ones((H,W,3))*np.array(bg); zb=np.full((H,W),-1e9); A=atlas(); scale*=ss
    a,b=np.radians(yaw),np.radians(pitch); Ry=np.array([[np.cos(a),0,np.sin(a)],[0,1,0],[-np.sin(a),0,np.cos(a)]]); Rx=np.array([[1,0,0],[0,np.cos(b),-np.sin(b)],[0,np.sin(b),np.cos(b)]]); R=Rx@Ry
    L1=np.array([.2,1,.7]);L1/=np.linalg.norm(L1);L2=np.array([-.2,1,-.7]);L2/=np.linalg.norm(L2)
    for nm,part in items:
        P,N=place(nm,part,ang) if world is None else world(nm,part)
        V=(P-np.array(center))@R.T; n2=N@R.T
        for q in range(len(P)):
            l=min(1,.4+.6*(max(0,N[q]@L1)+max(0,N[q]@L2)))
            uv=part['uv'][q] if part['uv'] is not None else None
            for tri in ((0,1,2),(0,2,3)):
                v=V[q][list(tri)]; x=v[:,0]*scale+W/2; y=-v[:,1]*scale+H/2
                x0,x1=int(max(0,np.floor(x.min()))),int(min(W-1,np.ceil(x.max()))); y0,y1=int(max(0,np.floor(y.min()))),int(min(H-1,np.ceil(y.max())))
                D=(y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
                if x1<x0 or y1<y0 or abs(D)<1e-6: continue
                gy,gx=np.mgrid[y0:y1+1,x0:x1+1]+.5; w0=((y[1]-y[2])*(gx-x[2])+(x[2]-x[1])*(gy-y[2]))/D; w1=((y[2]-y[0])*(gx-x[2])+(x[0]-x[2])*(gy-y[2]))/D; w2=1-w0-w1
                ins=(w0>=-1e-6)&(w1>=-1e-6)&(w2>=-1e-6); z=w0*v[0,2]+w1*v[1,2]+w2*v[2,2]; s=zb[y0:y1+1,x0:x1+1]; ok=ins&(z>s)
                if not ok.any(): continue
                if uv is not None:
                    t=uv[list(tri)]; U=np.clip((w0*t[0,0]+w1*t[1,0]+w2*t[2,0]),0,A.shape[1]-1).astype(int); Vv=np.clip((w0*t[0,1]+w1*t[1,1]+w2*t[2,1]),0,A.shape[0]-1).astype(int); c=A[Vv,U]; ok&=c[...,3]>25; c=c[...,:3]
                else: c=np.broadcast_to(np.array([222,178,148.]),ok.shape+(3,))
                s[ok]=z[ok]; col[y0:y1+1,x0:x1+1][ok]=c[ok]*l
    return Image.fromarray(col.clip(0,255).astype('u1')).resize(size,Image.LANCZOS)
def outfit(name,kinds='htb'):
    w,h,o=read(M+f'meshes/{name}.bin'); K=dict(h=('head','in'),t=('body','larm','rarm','tail'),b=('hips','lleg','rleg')); return [(k,o[k]) for g in kinds for k in K[g] if k in o]
def sheet(ims,cols,path):
    w,h=ims[0].size; r=(len(ims)+cols-1)//cols; S=Image.new('RGB',(w*cols,h*r)); [S.paste(i,(k%cols*w,k//cols*h)) for k,i in enumerate(ims)]; S.save(path,quality=90)
