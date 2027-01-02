"""Обе сети -> soundgarden_ears2.bin: имя, масштаб, 16 бит на число."""
import sys,struct,numpy as np,torch
a=torch.load(sys.argv[1]); b=torch.load(sys.argv[2]); L=[]
for p,s in (("r",a),("n",b)):
    for k,v in s.items():
        v=v.numpy()
        if k.endswith("weight") and v.ndim==3: v=v.transpose(1,2,0)      # свёртка по времени: вход, ядро, выход
        L.append((p+"."+k,v.ravel()))
with open(sys.argv[3],"wb") as f:
    f.write(struct.pack(">ii",0x45415232,len(L)))
    for k,v in L:
        q=k.encode(); s=float(np.abs(v).max())/32767 or 1.; f.write(struct.pack(">H",len(q))+q+struct.pack(">fi",s,v.size)+np.round(v/s).astype(">i2").tobytes())
print(len(L),"массивов")
