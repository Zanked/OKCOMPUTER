"""Сборка сеток мода «Деньги» и предпросмотр."""
import pickle,time,sys
from money import *
import ex
def flat(q):
    """Предметы: лицо и оборот одинаково яркие."""
    o=[]
    for p,n,sh,m,u in q:
        if abs(n[2])>.9:sh=np.clip(np.array(sh)/max(1e-6,(.92 if n[2]>0 else .745)),0,1)
        o.append((p,n,sh,m,u))
    return o
def make(names=None):
    R={};ids=set()
    for n,(f,k,cols) in list(DEF.items())+[(a,(b[0],b[1],[None])) for a,b in IT.items()]:
        if names and n not in names:continue
        t=time.time();vs=[f(c) for c in cols];parts={};item=n in IT
        for pn in vs[0].P:
            pr=[process(v.P[pn]['q'],floor=(-1e6 if item else -1e-3)) for v in vs]
            if item:pr=[flat(q) for q in pr]
            if len({len(x) for x in pr})>1:print('  разное число граней',n,[len(x) for x in pr])
            parts[pn]=(vs[0].P[pn]['piv'],pr);zfight(n,pr[0])
        for piv,pr in parts.values():
            for v in pr:
                for q in v:
                    if RK[q[3]][5]>=0:ids.add(RK[q[3]][5])
        R[n]=dict(k=k,parts=parts);print(n,{a:len(b[1][0]) for a,b in parts.items()},round(time.time()-t,1),flush=True)
    a=Atlas();a.pack(sorted(ids));return R,a
def look(R,a,items,eye,at,fov=40,W=900,H=700,ss=2,bg=(196,206,222)):
    s=None
    for n,v,M in items:
        if s is None:s=Seen(a,1)
        s.k=R[n]['k']/32;s.add(R[n]['parts']['body'][1][v],M)
    return s.shot(W,H,eye,at,fov,ss=ss,bg=bg)
if __name__=='__main__':
    R,a=make(sys.argv[1:]);a.im.save('/tmp/dn/atlas.png');pickle.dump((R,a,dict(RK),ex.IMGS),open('/tmp/dn/m.pkl','wb'))
