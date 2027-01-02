import numpy as np
N="kick snare tom hat ride crash strum voice bass".split()
def peaks(a,th,gap=4):
    r=[]; 
    for i in np.nonzero(a>=th)[0]:
        lo,hi=max(0,i-2),i+3
        if a[i]>=a[lo:hi].max() and (not r or i-r[-1]>=gap): r.append(i)
        elif r and i-r[-1]<gap and a[i]>a[r[-1]]: r[-1]=i
    return r
def match(d,t,w=4):
    u=set(); h=0
    for q in t:
        c=[(abs(x-q),x) for x in d if x not in u and abs(x-q)<=w]
        if c: u.add(min(c)[1]); h+=1
    return h
def f1(p,Y,ths=(.35,.45,.55,.65,.75,.85)):
    s=""
    for k,n in enumerate(N):
        b=(0,0)
        if n=="voice":
            for th in ths: a=p[...,k]>th; t=Y[...,k]>.5; b=max(b,(2*(a&t).sum()/max(1,a.sum()+t.sum()),th))
        else:
            for th in ths:
                h=d=t=0
                for c in range(len(p)):
                    P=peaks(p[c,:,k],th); T=peaks(Y[c,:,k],.99,2) if n!="snare" else peaks(Y[c,:,k],.99,2); h+=match(P,T); d+=len(P); t+=len(T)
                b=max(b,(2*h/max(1,d+t),th))
        s+=" %s %.2f@%.2f"%(n,*b)
    return s
