"""learn.py rhythm|notes <эпох> <файл> [с чего продолжить]"""
import sys,time,glob,os,numpy as np,torch
from nets import *
sys.path.insert(0,".."); from score import f1,peaks,match
what,ep,out=sys.argv[1],int(sys.argv[2]),sys.argv[3]; torch.manual_seed(1); torch.set_num_threads(int(os.environ.get("TH","2")))
fs=sorted(glob.glob("tr*.npz")); D=[np.load(f) for f in fs]; V=np.load("val.npz"); K=("m","y") if what=="rhythm" else ("t","nf","no","bp","vp","cd","pw"); cat=lambda k:np.concatenate([d[k] for d in D]); X={k:cat(k) for k in K}; n=len(X[K[0]])
f32=lambda a:torch.from_numpy(a.astype(np.float32)/40)
net=Rhythm() if what=="rhythm" else Notes(); net.mean.data[:]=f32(X[K[0]][::23]).mean((0,1))
if len(sys.argv)>4: net.load_state_dict(torch.load(sys.argv[4]))
bs=16; steps=n//bs*ep; lr=float(os.environ.get("LR","3e-3")); opt=torch.optim.AdamW([p for p in net.parameters() if p.requires_grad],lr,weight_decay=1e-4); sch=torch.optim.lr_scheduler.OneCycleLR(opt,lr,steps,pct_start=.15); pw=torch.tensor([3.,3.5,5,3,5,5,3,1,3])[:,None]
bits=lambda a:torch.from_numpy(np.unpackbits(a,-1)[...,:84].astype(np.float32))
def tgt(j,S):
    bp=torch.from_numpy(S["bp"][j].astype(np.int64)); vp=torch.from_numpy(S["vp"][j].astype(np.int64)); cd=torch.from_numpy(S["cd"][j].astype(np.int64))
    b=torch.where((bp>=24)&(bp<64),bp-23,0); v=torch.where((vp>=36)&(vp<96),vp-35,torch.where(vp==0,0,-100)); return b,v,cd
def loss_notes(o,j,S):
    b,v,c=tgt(j,S); nf,no=bits(S["nf"][j]),bits(S["no"][j]); w=torch.full((25,),1.)
    lc=F.cross_entropy(o["chord"],c,reduction="none"); P=torch.from_numpy(S["pw"][j].astype(np.int64))[:,None]; root=torch.logsumexp(torch.stack([o["chord"].log_softmax(1).gather(1,(1+(c-1).clamp(0)%12)[:,None])[:,0],o["chord"].log_softmax(1).gather(1,(13+(c-1).clamp(0)%12)[:,None])[:,0]]),0)
    lc=torch.where((P>0)&(c>0),-root,lc).mean()                       # у квинты терции нет: спрашиваем только основной тон
    return F.cross_entropy(o["bass"],b)+.7*F.cross_entropy(o["voice"],v,ignore_index=-100)+5*F.binary_cross_entropy_with_logits(o["notes"],nf,pos_weight=torch.tensor(2.5))+6*F.binary_cross_entropy_with_logits(o["on"],no,pos_weight=torch.tensor(6.))+.6*lc
def check():
    net.eval(); s=""
    with torch.no_grad():
        if what=="rhythm": p=torch.cat([torch.sigmoid(net(f32(V["m"][i:i+30]))) for i in range(0,300,30)]).transpose(1,2).numpy(); return f1(p,V["y"]/255.)
        q=np.zeros(12)
        for i in range(0,300,30):
            j=slice(i,i+30); o=net(f32(V["t"][j])); b,v,c=tgt(j,V); nf,no=bits(V["nf"][j]),bits(V["no"][j]); pb=o["bass"].argmax(1); pv=o["voice"].argmax(1); pc=o["chord"].argmax(1); pn=torch.sigmoid(o["notes"])>.5
            q+=[((pb==b)&(b>0)).sum(),(b>0).sum(),((pb>0)==(b>0)).sum(),b.numel(),((pv==v)&(v>0)).sum(),(v>0).sum(),(((pc-c)%12==0)&(c>0)&(pc>0)).sum(),(c>0).sum(),(pn&(nf>0)).sum(),pn.sum(),nf.sum(),0]
            po=(torch.sigmoid(o["on"])).numpy(); 
        return "бас %.3f (есть/нет %.3f) голос %.3f основной тон %.3f ноты F %.3f"%(q[0]/q[1],q[2]/q[3],q[4]/q[5],q[6]/q[7],2*q[8]/(q[9]+q[10]))
print(n,"кусков, весов",sum(p.numel() for p in net.parameters()),flush=True); T0=time.time()
for e in range(ep):
    t=time.time(); o=np.random.default_rng(e+len(out)).permutation(n); tot=0; net.train()
    for i in range(0,n-bs+1,bs):
        j=np.sort(o[i:i+bs]); x=f32(X[K[0]][j])
        with torch.autocast('cpu',dtype=torch.bfloat16): y=net(x)
        y=y.float() if torch.is_tensor(y) else {k:v.float() for k,v in y.items()}
        loss=F.binary_cross_entropy_with_logits(y,torch.from_numpy(X["y"][j].astype(np.float32)/255).transpose(1,2),pos_weight=pw) if what=="rhythm" else loss_notes(y,j,X)
        opt.zero_grad(); loss.backward(); torch.nn.utils.clip_grad_norm_(net.parameters(),1.); opt.step(); sch.step(); tot+=loss.item()
        if (i//bs)%50==0: print(e,i,"%.3f %.0f c"%(loss.item(),time.time()-t),flush=True)
    print("==",e,"%.4f"%(tot/(n//bs)),check(),"%.0f c"%(time.time()-t),flush=True); torch.save(net.state_dict(),out)
