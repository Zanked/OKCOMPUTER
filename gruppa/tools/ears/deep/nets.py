import torch,torch.nn as nn,torch.nn.functional as F
class Rhythm(nn.Module):
    """Кто когда ударил: два спектра -> 9 дорожек, шаг 256."""
    def __init__(s,c1=16,c2=28,c3=32,w=96,outs=9,dil=(1,2,4,8,16,32,1)):
        super().__init__(); s.a=nn.Conv2d(2,c1,3,padding=1); s.b=nn.Conv2d(c1,c2,3,padding=1); s.e=nn.Conv2d(c2,c3,3,padding=1); s.c=nn.Conv1d(c3*8,w,3,padding=1); s.d=nn.ModuleList(nn.Conv1d(w,w,3,padding=d,dilation=d) for d in dil); s.o=nn.Conv1d(w,outs,1); s.mean=nn.Parameter(torch.zeros(2,64),requires_grad=False); s.dr=nn.Dropout(.1)
    def forward(s,x):                                     # пачка, время, 2, 64
        x=(x-s.mean).transpose(1,2)
        for l in (s.a,s.b,s.e): x=F.max_pool2d(F.relu(l(x)),(1,2))
        x=x.permute(0,1,3,2).flatten(1,2); x=F.relu(s.c(x))
        for d in s.d: x=x+F.relu(d(s.dr(x)))
        return s.o(x)
SH=(0,36,57,72,84,-36)
class Notes(nn.Module):
    """Какие ноты звучат: 252 полосы (треть полутона) -> бас, голос, остальные ноты, их начала, аккорд; шаг 512."""
    def __init__(s,c=20,c2=28,w=48,k=6):
        super().__init__(); s.a=nn.Conv2d(len(SH),c,(3,5),padding=(1,1),stride=(1,3)); s.b=nn.Conv2d(c,c2,(3,7),padding=(1,3)); s.g=nn.Conv1d(c2*12,w,3,padding=1); s.g2=nn.Conv1d(w,w,3,padding=4,dilation=4); s.up=nn.Conv1d(w,c2,1)
        s.p=nn.ModuleList([nn.Conv2d(c2,c2,3,padding=(2,1),dilation=(2,1)),nn.Conv2d(c2,c2,(3,5),padding=(1,2)),nn.Conv2d(c2,c2,3,padding=(4,1),dilation=(4,1))]); s.o=nn.Conv2d(c2,4,1); s.h=nn.Parameter(torch.zeros(4,84)); s.none=nn.Conv1d(w,2,1)
        s.q=nn.Conv2d(c2,2,(1,12)); s.qn=nn.Conv1d(w,1,1); s.mean=nn.Parameter(torch.zeros(252),requires_grad=False); s.dr=nn.Dropout(.08)
    def forward(s,x):                                     # пачка, время, 252
        x=x-s.mean; x=torch.stack([F.pad(x,(0,k))[...,k:] if k>0 else F.pad(x,(-k,0))[...,:k] if k<0 else x for k in SH],1)
        x=F.relu(s.a(x)); x=x+0 ; x=F.relu(s.b(x))                            # пачка, c2, время, 84
        B,C,T,_=x.shape; oct_=x.view(B,C,T,7,12).amax(4); hi=x.view(B,C,T,7,12).mean(4); z=torch.cat([oct_[...,:6],hi[...,:6]],3).permute(0,1,3,2).reshape(B,C*12,T)
        z=F.relu(s.g(z)); z=z+F.relu(s.g2(s.dr(z))); x=x+s.up(z)[...,None]
        for l in s.p: x=x+F.relu(l(s.dr(x)))
        o=s.o(x)+s.h[None,:,None]; n=s.none(z)
        ch=x.view(B,C,T,7,12)[:,:,:,1:6].mean(3); ch=s.q(torch.cat([ch,ch[...,:11]],3))   # по кругу двенадцати нот
        return dict(bass=torch.cat([n[:,:1],o[:,0].transpose(1,2)[:,:40]],1),voice=torch.cat([n[:,1:],o[:,1].transpose(1,2)[:,12:72]],1),notes=o[:,2],on=o[:,3],chord=torch.cat([s.qn(z),ch.permute(0,1,3,2).reshape(B,24,T)],1))
if __name__=="__main__":
    import time
    for n,x in ((Rhythm(),torch.zeros(8,689,2,64)),(Notes(),torch.zeros(8,344,252))):
        print(type(n).__name__,sum(p.numel() for p in n.parameters())); t=time.time(); y=n(x); l=y.sum() if torch.is_tensor(y) else sum(v.sum() for v in y.values()); l.backward(); print(time.time()-t)
