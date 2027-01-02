"""Веса сети -> soundgarden_ears.bin: 16 бит на число."""
import sys,struct,numpy as np,torch
from net import *
def fl(f,a):
    a=np.asarray(a,np.float32).ravel(); s=float(np.abs(a).max())/32767 or 1; f.write(struct.pack(">fi",s,a.size)); f.write(np.round(a/s).astype(">i2").tobytes())
n=Net(); n.load_state_dict(torch.load(sys.argv[1])); s={k:v.numpy() for k,v in n.state_dict().items()}
with open(sys.argv[2],"wb") as f:
    f.write(struct.pack(">i",0x45415253)); fl(f,s["mean"]); L=[("a",1),("b",1),("c",1)]+[("d.%d"%i,d.dilation[0]) for i,d in enumerate(n.d)]+[("o",1)]; f.write(struct.pack(">i",len(L)))
    for k,d in L:
        w=s[k+".weight"]; f.write(struct.pack(">iii",w.shape[1],w.shape[0],d))
        fl(f,w if w.ndim==4 else w.transpose(1,2,0)); fl(f,s[k+".bias"])   # 2d: выход,вход,время,полоса; 1d: вход,ядро,выход
