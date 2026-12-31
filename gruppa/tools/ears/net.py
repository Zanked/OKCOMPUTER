import torch,torch.nn as nn,torch.nn.functional as Fn
class Net(nn.Module):
    def __init__(s,c1=12,c2=20,w=56,outs=9,dil=(1,2,4,8,16,1)):
        super().__init__(); s.a=nn.Conv2d(1,c1,3,padding=1); s.b=nn.Conv2d(c1,c2,3,padding=1); s.c=nn.Conv1d(c2*16,w,3,padding=1); s.d=nn.ModuleList(nn.Conv1d(w,w,3,padding=d,dilation=d) for d in dil); s.o=nn.Conv1d(w,outs,1); s.mean=nn.Parameter(torch.zeros(64)); s.dr=nn.Dropout(.1)
    def forward(s,x):                            # x: пачка, время, полосы
        x=(x-s.mean)[:,None]; x=Fn.max_pool2d(Fn.relu(s.a(x)),(1,2)); x=Fn.max_pool2d(Fn.relu(s.b(x)),(1,2))
        x=x.permute(0,1,3,2).flatten(1,2); x=Fn.relu(s.c(x))
        for d in s.d: x=x+Fn.relu(d(s.dr(x)))
        return s.o(x)
