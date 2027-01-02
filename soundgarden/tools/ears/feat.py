import numpy as np
SR,N,H,B=22050,1024,256,64
def melbank():
    m=lambda f:2595*np.log10(1+f/700); p=700*(10**(np.linspace(m(30),m(10500),B+2)/2595)-1); f=np.arange(N//2+1)*SR/N; F=np.zeros((B,N//2+1),np.float32)
    for b in range(B):
        a,c,d=p[b],p[b+1],p[b+2]; w=np.minimum((f-a)/(c-a),(d-f)/(d-c)).clip(0)
        if w.sum()<1e-3: w[int(round(c*N/SR))]=1
        F[b]=w/w.sum()
    return F
F=melbank(); W=np.hanning(N+1)[:-1].astype(np.float32)
def loud(x):                                     # громкость песни: среднее по громкой половине кусков в 0.1 с
    n=2205; k=len(x)//n; e=(x[:k*n].reshape(k,n)**2).mean(1); return float(np.sqrt(np.sort(e)[k//2:].mean()+1e-12))
def mel(x):
    x=x*(.1/loud(x)); x=np.pad(x,(N//2,N)); m=(len(x)-N)//H; i=np.arange(m)[:,None]*H+np.arange(N)
    return np.log1p(np.abs(np.fft.rfft(x[i]*W,axis=1)).astype(np.float32)@F.T*2).astype(np.float32)
