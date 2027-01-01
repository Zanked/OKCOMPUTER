"""python3 check.py 400 — столько случайных сочетаний одежды. Где мигает на самом деле: для каждой точки снимка две ближние поверхности. Если они почти на одной глубине, смотрят в одну сторону и разного цвета — это мигание."""
import sys
from preview import *
import numpy as np
def flick(items,yaws=(0,35,90,145,180,215,270,325),pitches=(8,-35),eps=.075,S=(150,210),sc=5.6,ang=None,keep=False,hat=False):
    """-> доля мигающих точек, виновные пары"""
    A=atlas(); W,H=S; bad=0; tot=0; who={}; pics=[]
    Q=[]
    for nm,part in items:
        P,N=place(nm,part,ang)
        for q in range(len(P)): Q.append((nm,q,P[q],N[q]/max(1e-9,np.linalg.norm(N[q])),None if part['uv'] is None else part['uv'][q]))
    for pitch in pitches:
        for yaw in yaws:
            a,b=np.radians(yaw),np.radians(pitch); R=np.array([[1,0,0],[0,np.cos(b),-np.sin(b)],[0,np.sin(b),np.cos(b)]])@np.array([[np.cos(a),0,np.sin(a)],[0,1,0],[-np.sin(a),0,np.cos(a)]])
            z=np.full((2,H,W),-1e9); c=np.zeros((2,H,W,3)); I=np.full((2,H,W),-1)
            for i,(nm,q,P,N,uv) in enumerate(Q):
                n=R@N
                V=(P-np.array((0,16,0)))@R.T
                g=np.cross(V[1]-V[0],V[2]-V[0]); g=g if abs(g).sum()>1e-9 else np.cross(V[2]-V[0],V[3]-V[0])
                if n[2]<=1e-3: continue
                for t in ((0,1,2),(0,2,3)):
                    v=V[list(t)]; x=v[:,0]*sc+W/2; y=-v[:,1]*sc+H/2; x0,x1=int(max(0,np.floor(x.min()))),int(min(W-1,np.ceil(x.max()))); y0,y1=int(max(0,np.floor(y.min()))),int(min(H-1,np.ceil(y.max())))
                    D=(y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
                    if x1<x0 or y1<y0 or abs(D)<1e-6: continue
                    gy,gx=np.mgrid[y0:y1+1,x0:x1+1]+.5; w0=((y[1]-y[2])*(gx-x[2])+(x[2]-x[1])*(gy-y[2]))/D; w1=((y[2]-y[0])*(gx-x[2])+(x[0]-x[2])*(gy-y[2]))/D; w2=1-w0-w1
                    ins=(w0>=0)&(w1>=0)&(w2>=0)
                    if not ins.any(): continue
                    zz=w0*v[0,2]+w1*v[1,2]+w2*v[2,2]
                    if uv is not None:
                        k=uv[list(t)]; C=A[np.clip(w0*k[0,1]+w1*k[1,1]+w2*k[2,1],0,A.shape[0]-1).astype(int),np.clip(w0*k[0,0]+w1*k[1,0]+w2*k[2,0],0,A.shape[1]-1).astype(int)]; ins&=C[...,3]>25; C=C[...,:3]
                    else: C=np.broadcast_to(np.array([222,178,148.]),ins.shape+(3,))
                    s=(slice(y0,y1+1),slice(x0,x1+1)); Z0,Z1=z[0][s],z[1][s]
                    f=ins&(zz>Z0); g2=ins&~f&(zz>Z1)
                    # сдвиг
                    for arr,new in ((z,zz),(c,C),(I,np.full(zz.shape,i))):
                        a0,a1=arr[0][s],arr[1][s]; a1[f]=a0[f]; a0[f]=new[f]; a1[g2]=new[g2]
            N0=np.array([R@q[3] for q in Q]); ok=I[1]>=0; cosv=np.where(ok,N0[I[0]][...,2],1)
            d=(z[0]-z[1])*cosv; par=np.where(ok,(N0[I[0]]*N0[I[1]]).sum(-1),0); m=ok&(d<eps)&(par>.995)&(np.abs(c[0]-c[1]).max(-1)>14)&(cosv>.15)
            bad+=m.sum(); tot+=(I[0]>=0).sum()
            for i,j in zip(I[0][m],I[1][m]): k=tuple(sorted((Q[i][0]+str(Q[i][1]),Q[j][0]+str(Q[j][1])))); who[k]=who.get(k,0)+1
            if keep: im=c[0].copy(); im[m]=[255,0,255]; im[I[0]<0]=236; pics.append(Image.fromarray(im.astype('u1')))
    return bad/tot,sorted(who.items(),key=lambda t:-t[1]),pics
import glob, random
from multiprocessing import Pool
N=[f.split('/')[-1][:-4] for f in sorted(glob.glob(M+'meshes/*.bin'))]; B=[n for n in N if n.startswith('bag_')]; S=[n for n in N if n not in('rack','mirror','counter','paper','seller')+tuple(B)]
def bag(n):
    o=read(M+f'meshes/{n}.bin')[2]; out=[('straps',o['straps'])]
    for k in('body','lid','tail'):
        if k in o:
            p=dict(o[k]); q=p['pos']+np.array(p['p'],'f4'); m=np.array([-1,1,-1]); q=q*m+np.array([0,-.2/16,-2.36/16]); p['pos']=q; p['nor']=p['nor']*m; p['p']=(0,0,0); out.append(('body',p))
    return out
def one(a):
    h,t,b,g=a; r=flick(skin()+outfit(h,'h')+outfit(t,'t')+outfit(b,'b')+(bag(g) if g else []),yaws=(0,35,90,145,180,215,270,325),pitches=(8,-35)); return a,r
if __name__=="__main__":
    rnd=random.Random(int(sys.argv[2]) if len(sys.argv)>2 else 1); J=[(rnd.choice(S),rnd.choice(S),rnd.choice(S),rnd.choice(B+[None])) for _ in range(int(sys.argv[1]))]
    bad=[]
    with Pool(2) as p:
        for a,r in p.imap(one,J): bad.append(r[0]); 
        bad=np.array(bad); print('сочетаний',len(J),'среднее %.3f%% худшее %.3f%%'%(bad.mean()*100,bad.max()*100))
        for i in np.argsort(-bad)[:8]: r=one(J[i]); print('%.2f%%'%(r[1][0]*100),r[0],r[1][1][:3])
