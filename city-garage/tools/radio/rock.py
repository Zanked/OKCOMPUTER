"""The band of Soundgarden: Bands plays its own songs: the same samples and notes as in the mod, mixed for the radio."""
import subprocess,sys,numpy as np,soundfile as sf
from band import eq,squeeze,reverb
R='../../../../soundgarden/src/main/resources/assets/soundgarden/sounds/'; C={}; SR=32000
def raw(n):
    if n not in C: C[n]=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',R+n.replace('.','/')+'.ogg','-ac','1','-ar',str(SR),'-f','f32le','-'],capture_output=True).stdout,np.float32).astype(float)
    return C[n]
songs={}
for l in open('ev.txt'):
    w=l.split()
    if w[0]=='SONG': cur=songs[w[1]]=(int(w[2]),[])
    else: cur[1].append((int(w[1]),int(w[2]),w[3],float(w[4]),float(w[5]),int(w[6]),int(w[7]),int(w[8]),int(w[9])))
V=[.95,1,.95,.85,1.25]
def mix(name):
    ms,ev=songs[name]; n=int((ms+900)*SR/1000); Z=np.zeros(n)
    for p in range(5):
        E=sorted([e for e in ev if e[0]==p],key=lambda e:e[1]); y=np.zeros(n)
        for i,e in enumerate(E):
            if p!=2 and p!=3 and e[6] in(5,7): continue
            if p==3 and False: continue
            x=raw(e[2])
            if abs(e[3]-1)>1e-4: q=np.arange(0,len(x)-1,e[3]); a=q.astype(int); x=x[a]+(x[a+1]-x[a])*(q-a)
            x=x*e[4]; at=int(e[1]*SR/1000); end=len(x)/SR*1000
            if e[6]!=99:
                if e[5]: end=min(end,e[5])
                if p!=3:
                    for f in E[i+1:]:
                        if f[1]-e[1]>=end: break
                        if f[6]!=99 and f[1]>e[1]+2 and (f[6] in(0,1,2,5) or e[6]<=2 or f[8]==e[8]): end=f[1]-e[1]; break
            m=int(end*SR/1000); x=x[:m+1600].copy()
            if len(x)>m: x[m:]*=np.linspace(1,0,len(x)-m)
            x=x[:max(0,n-at)]; y[at:at+len(x)]+=x
        Z+=y*V[p]
    Z=np.tanh(Z*.8); Z=reverb(Z/np.abs(Z).max(),.10,.7); Z=squeeze(Z/Z.std()*.11,ratio=2.0); Z=eq(Z,45,11000,1); return Z/np.abs(Z).max()*.89
if __name__=='__main__':
    for k in sys.argv[1:]: z=mix(k); sf.write('out/'+k+'.wav',z,SR); print(k,len(z)/SR)
