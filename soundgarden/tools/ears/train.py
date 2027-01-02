import sys,time,glob,numpy as np,torch
from net import *
from score import f1
torch.set_num_threads(2); torch.manual_seed(1)
fs=sorted(glob.glob(sys.argv[1])); ep=int(sys.argv[2]); out=sys.argv[3]
X=np.concatenate([np.load(f)["x"] for f in fs]); Y=np.concatenate([np.load(f)["y"] for f in fs]); v=np.load("val.npz"); VX=torch.tensor(v["x"].astype(np.float32)); VY=v["y"]/255.
net=Net(); net.mean.data[:]=torch.tensor(X[::9].astype(np.float32).mean((0,1))); print(len(X),"кусков, весов",sum(p.numel() for p in net.parameters()),flush=True)
if len(sys.argv)>4: net.load_state_dict(torch.load(sys.argv[4]))
bs=16; steps=len(X)//bs*ep; opt=torch.optim.AdamW(net.parameters(),2e-3,weight_decay=1e-4); sch=torch.optim.lr_scheduler.OneCycleLR(opt,3e-3,steps,pct_start=.15)
pw=torch.tensor([3.,4,5,3,5,5,3,1,3])[:,None]
for e in range(ep):
    t=time.time(); o=np.random.default_rng(e).permutation(len(X)); tot=0; net.train()
    for i in range(0,len(o)-bs+1,bs):
        j=np.sort(o[i:i+bs]); x=torch.tensor(X[j].astype(np.float32)); y=torch.tensor(Y[j].astype(np.float32)/255).transpose(1,2)
        loss=Fn.binary_cross_entropy_with_logits(net(x),y,pos_weight=pw); opt.zero_grad(); loss.backward(); torch.nn.utils.clip_grad_norm_(net.parameters(),1.); opt.step(); sch.step(); tot+=loss.item()
    net.eval()
    with torch.no_grad(): p=torch.sigmoid(net(VX)).transpose(1,2).numpy()
    print(e,"%.4f"%(tot/(len(o)//bs)),f1(p,VY),"%.0f c"%(time.time()-t),flush=True); torch.save(net.state_dict(),out)
