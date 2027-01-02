"""Каждая видимая сторона — лицом наружу, невидимые грани выкинуть: лучи со всех сторон снаружи."""
import sys;sys.path[:0]=['/home/claude/notes/g35','/home/claude/notes/g36']
from mon3 import *
import twoside
from twoside import probe,cn
def rays(k=700000):
    r=np.random.default_rng(4);c=r.uniform((-150,.5,-150),(150,170,150),(k,3));c=c[(np.abs(c[:,0])>25)|(np.abs(c[:,2])>17)|(c[:,1]>64)]
    f=r.uniform((-40,2,22),(40,95,110),(k//2,3));c=np.concatenate([c,f]);q=r.uniform((-24,0,-14),(24,64,16),(len(c),3));q[-k//2:]=r.uniform((-20,4,-3),(20,62,13),(k//2,3));d=q-c;return c,d/np.linalg.norm(d,axis=1)[:,None]
def fix(Q):
    o,d=rays();Q=list(Q)
    for it in range(4):
        f,b,h=probe(Q,o,d);A=[i for i in range(len(Q)) if b[i]>2]
        if not A:break
        for i in A:
            p,n,sh,m,u=Q[i];u=UV if u is None else u
            z=([p[3],p[2],p[1],p[0]],-np.array(n),np.array(sh)[[3,2,1,0]],m,tuple(np.array(u).reshape(4,2)[[3,2,1,0]].ravel()))
            Q.append(z)
    f,b,h=probe(Q,o,d);keep=[i for i,z in enumerate(Q) if f[i]>1 or RK[z[3]][4]<0];return Q,keep,int(b.sum())
def make(f,ks,rays_=640):
    """Все расцветки: выправленные стороны и общий набор видимых граней."""
    V=[]
    for k in ks:V.append(bake3(f(k).P['body']['q'],floor=-1e-3,rad=11.,rays=rays_))
    R=[fix(v) for v in V];K=sorted(set().union(*[set(r[1]) for r in R]));assert len({len(r[0]) for r in R})==1,[len(r[0]) for r in R]
    out=[[r[0][i] for i in K] for r in R];print(f.__name__,'граней',len(V[0]),'->',len(K),'треугольников',cn(out[0]),'изнанка',[r[2] for r in R],flush=True);return out
if __name__=='__main__':
    from con import view,T,rot
    import con;con.BG=(255,0,255);P=[]
    for f in(atm,vend):
        q=make(f,['sky'],48)[0]
        for a,e in((25,(0,60,95)),(-30,(0,50,85)),(150,(0,90,85))):P.append(view([(q,1/32,rot(a,'y'))],e,(0,33,0),40,620,620))
    O=Image.new('RGB',(1860,1240))
    for i,p in enumerate(P):O.paste(p,(i%3*620,i//3*620))
    O.save('/tmp/m/t.png')
