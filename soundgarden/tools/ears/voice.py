"""Много разных «певцов» для обучения: речь, пропетая по нотам."""
import sherpa_onnx,numpy as np,pyworld,pickle,random
from scipy.signal import resample_poly
random.seed(5); rng=np.random.default_rng(5); d="/home/claude/tts/kokoro-en-v0_19/"
t=sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(kokoro=sherpa_onnx.OfflineTtsKokoroModelConfig(model=d+"model.onnx",voices=d+"voices.bin",tokens=d+"tokens.txt",data_dir=d+"espeak-ng-data"),num_threads=2)))
W="light road fire tonight running never away river heart stone falling over window silence burning yellow morning follow sorrow empty city river shadow golden engine summer remember nobody waiting higher colder open broken believe outside again".split()
out=[]
for i in range(110):
    s=" ".join(random.choice(W) for _ in range(random.randint(3,6)))+random.choice([".","!",","])
    x=np.array(t.generate(s,sid=i%11,speed=random.uniform(.75,1.15)).samples,dtype=np.float64); sr=24000
    f,tt=pyworld.harvest(x,sr,f0_floor=70,f0_ceil=500); sp=pyworld.cheaptrick(x,f,tt,sr); ap=pyworld.d4c(x,f,tt,sr)
    k=random.uniform(1,2.1); n=int(len(f)*k); ix=np.minimum((np.arange(n)/k).astype(int),len(f)-1)
    v=f[ix]>0; med=np.median(f[f>0]) if (f>0).any() else 150; base=69+12*np.log2(med/440)+random.uniform(2,10); m=np.zeros(n); a=0; sc=[0,3,5,7,10,12,0,5,7]
    while a<n:
        L=int(rng.uniform(30,140)); m[a:a+L]=base+random.choice(sc)-(5 if random.random()<.5 else 0); a+=L
    m=np.convolve(np.pad(m,(6,6),"edge"),np.ones(13)/13,"valid"); m+=.3*np.sin(np.arange(n)*.005*2*np.pi*5.5)*rng.uniform(0,1.3)
    f2=np.where(v,440*2**((m-69)/12),0.)
    sh=rng.uniform(.88,1.15); fr=np.minimum((np.arange(sp.shape[1])/sh).astype(int),sp.shape[1]-1)
    y=pyworld.synthesize(f2,sp[ix][:,fr].copy(order="C"),ap[ix].copy(order="C"),sr)
    y=resample_poly(y,147,160); y/=np.abs(y).max()+1e-9; out.append(y.astype(np.float32))
pickle.dump(out,open("sung.pkl","wb")); print(len(out),sum(map(len,out))/22050)
