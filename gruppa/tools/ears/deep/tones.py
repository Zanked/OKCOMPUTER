"""Ноты: три длины окна, три полосы на полутон от C1 (24) до B7. Тот же расчёт, что и в игре (Tones.java)."""
import numpy as np
SR,HOP,LO,SEMI,BINS=22050,512,24,84,252
SIZES=((8192,0,28*3),(4096,28*3,52*3),(2048,52*3,BINS))                # окно, с какой полосы, до какой
def bank(n,a,b):
    W=np.zeros((b-a,n//2+1),np.float32)
    for k in range(a,b):
        f=440*2**((LO+(k-1)/3-69)/12)*n/SR; w=max(1.0,f*0.0125); i0,i1=int(np.ceil(f-w)),int(np.floor(f+w))
        for i in range(max(1,i0),min(n//2,i1)+1): W[k-a,i]=1-abs(i-f)/w
        if W[k-a].sum()<1e-3: W[k-a,int(round(f))]=1
        W[k-a]/=max(1.,W[k-a].sum()**.5)
    return W
BK=[(n,a,b,bank(n,a,b),(np.hanning(n+1)[:-1]*2048/n).astype(np.float32)) for n,a,b in SIZES]
def tones(x,gain):
    x=x*gain; t=max(1,len(x)//HOP); out=np.zeros((t,BINS),np.float32)
    for n,a,b,W,h in BK:
        p=np.pad(x,(n//2,n)); i=np.arange(t)[:,None]*HOP+np.arange(n)
        for s in range(0,t,400): out[s:s+400,a:b]=np.log1p(np.abs(np.fft.rfft(p[i[s:s+400]]*h,axis=1)).astype(np.float32)@W.T*.8)
    return out
