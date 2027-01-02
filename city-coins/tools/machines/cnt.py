import numpy as np, shop as SH
import sc2
cnt=lambda q:sum(1 if np.allclose(p[2],p[3]) else 2 for p,*_ in q)
if __name__=='__main__':
    f=lambda *a:cnt(sc2.N(SH.vend2,'red'))
    full=f();print(full);no=lambda *a,**k:None
    for n in('drink3','slice3','crest','keypad','louvre','lines','frame','okt','dec'):
        o=getattr(SH,n);setattr(SH,n,no);print(n,full-f());setattr(SH,n,o)
    for k in range(10):
        def g():
            m=SH.M2();SH.drink3(m,k,0,0,0);return m
        print(SH.DR2[k][1],cnt(sc2.N(g)))
