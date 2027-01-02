"""Ритм: 64 полосы, два окна — короткое (когда ударили) и длинное (что звучит внизу)."""
import numpy as np
SR,H,B=22050,256,64
def melbank(N):
    m=lambda f:2595*np.log10(1+f/700); p=700*(10**(np.linspace(m(30),m(10500),B+2)/2595)-1); f=np.arange(N//2+1)*SR/N; F=np.zeros((B,N//2+1),np.float32)
    for b in range(B):
        a,c,d=p[b],p[b+1],p[b+2]; w=np.minimum((f-a)/(c-a),(d-f)/(d-c)).clip(0)
        if w.sum()<1e-3: w[int(round(c*N/SR))]=1
        F[b]=w/w.sum()
    return F
BK=[(n,melbank(n),(np.hanning(n+1)[:-1]*1024/n).astype(np.float32)) for n in (1024,4096)]
def loud(x):
    n=2205; k=len(x)//n; e=(x[:k*n].reshape(k,n)**2).mean(1); return float(np.sqrt(np.sort(e)[k//2:].mean()+1e-12))
def mel2(x,gain):
    x=x*gain; t=max(1,len(x)//H); out=np.zeros((t,2,B),np.float32)
    for c,(n,F,w) in enumerate(BK):
        p=np.pad(x,(n//2,n)); i=np.arange(t)[:,None]*H+np.arange(n)
        for s in range(0,t,800): out[s:s+800,c]=np.log1p(np.abs(np.fft.rfft(p[i[s:s+800]]*w,axis=1)).astype(np.float32)@F.T*2)
    return out
