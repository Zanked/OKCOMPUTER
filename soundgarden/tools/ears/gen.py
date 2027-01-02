import pickle,random,sys,numpy as np
from multiprocessing import Pool
from scipy.signal import lfilter,butter,sosfilt
from feat import *
K="kick snare tom hat ride crash strum voice bass".split(); SEC=10
BANK=pickle.load(open("bank.pkl","rb")); SUNG=pickle.load(open("sung.pkl","rb"))
KITS=[k for k in BANK if "kick" in BANK[k]]; VAL=("smd",)
GM="g_clean g_blues g_alt g_hard g_punk g_post g_metal".split()
import re
def pit(n): return int(re.search(r"(\d+)",n).group(1))
def shift(x,semi):
    r=2**(semi/12)
    if abs(r-1)<1e-4: return x
    p=np.arange(0,len(x)-1,r); return np.interp(p,np.arange(len(x)),x).astype(np.float32)
def put(b,x,at,g):
    a=int(at*SR)
    if a<0 or a>=len(b): return
    x=x[:len(b)-a]; b[a:a+len(x)]+=x*g
def bq(r,x):
    f=np.exp(r.uniform(np.log(80),np.log(8000))); q=r.uniform(.5,1.6); db=r.uniform(-7,7); A=10**(db/40); w=2*np.pi*f/SR; al=np.sin(w)/(2*q); c=np.cos(w)
    return lfilter([1+al*A,-2*c,1-al*A],[1+al/A,-2*c,1-al/A],x)/1.0
def verb(r,x):
    n=int(r.uniform(.15,1.4)*SR); ir=np.random.default_rng(r.integers(1<<30)).standard_normal(n)*np.exp(-np.arange(n)/(n/5)); ir=sosfilt(butter(1,[200,r.uniform(2500,8000)],"band",fs=SR,output="sos"),ir); ir/=np.sqrt((ir**2).sum()); L=len(x)+n
    return x+r.uniform(.05,.5)*np.fft.irfft(np.fft.rfft(x,L)*np.fft.rfft(ir,L),L)[:len(x)]
# ритмы: шестнадцатые; k бочка s малый h хэт r райд c крэш t том
P=[dict(k="k-----k-k-------",s="----s-------s---",h="h-h-h-h-h-h-h-h-"),dict(k="k-k-----k-k-----",s="----s-------s---",h="h-h-h-h-h-h-h-h-"),dict(k="k---k---k---k---",s="----s-------s---",h="--h---h---h---h-"),
 dict(k="k-------k-k-----",s="--s---s---s---s-",h="h-h-h-h-h-h-h-h-"),dict(k="k-k-k-k-k-k-k-k-",s="--s---s---s---s-",h="h-h-h-h-h-h-h-h-"),dict(k="kkkkkkkkkkkkkkkk",s="----s-------s---",h="h---h---h---h---"),dict(k="k-k-k-k-k-k-k-k-",s="-s-s-s-s-s-s-s-s",h="h-h-h-h-h-h-h-h-"),
 dict(k="k--k--k---k-k---",s="----s-------s---",h="hhhhhhhhhhhhhhhh"),dict(k="k-------------k-",s="--------s-------",h="h---h---h---h---"),dict(k="k--k--k-k--k--k-",s="--------s-------",h="h---h---h---h---"),dict(k="k-kk--k-k-kk--k-",s="----s-------s---",h="h---h---h---h---"),
 dict(k="k-------k-------",s="----s-------s---",h="h-h-h-h-h-h-h-h-"),dict(k="kkk-kkk-kkk-kkk-",s="----s-------s---",h="h---h---h---h---"),dict(k="k-----k---k--k--",s="----s--s-s--s---",h="h-h-h-hhh-h-h-h-"),dict(k="k--k--k-k--k--k-",s="----s-------s---",h="h-hhh-hhh-hhh-hh"),dict(k="",s="",h="h-h-h-h-h-h-h-h-"),dict(k="",s="",h=""),dict(k="k---k---k---k---",s="s-s-s-s-s-s-s-s-",h=""),dict(k="k-------k-------",s="----s-------s---",h=""),dict(k="k-----k-k-------",s="----s-------s---",h="",t="t-t-t-t-t-t-t-t-"),dict(k="k-------k-------",s="",h="",t="t--t--t-t--t--t-"),dict(k="k---k---k---k---",s="",h="",t="tttttttttttttttt"),dict(k="k-----k-----k---",s="----s-------s---",h="",t="--t---t---t---t-")]
def clip(a):
    seed,val=a; r=np.random.default_rng(seed); random.seed(int(seed)); n=SEC*SR; T=int(np.ceil(n/H)); Y=np.zeros((T,len(K)),np.float32)
    ch=lambda l:l[int(r.integers(len(l)))]
    kits=[k for k in KITS if val==0 or k in VAL] if seed>=400000 and not val else [k for k in KITS if (k in VAL)==val]; kit=BANK[ch(kits)]; full=BANK["smd"] if val else BANK[ch(["rk","rkoh","swd","mj_close"])]
    def lab(t,k,v=1):
        i=int(round(t*SR/H))
        for d,q in ((0,1.),(-1,.6),(1,.6)):
            if 0<=i+d<T: Y[i+d,k]=max(Y[i+d,k],q*v)
    bpm=np.exp(r.uniform(np.log(68),np.log(215))); st=60/bpm/4
    if bpm>165 and r.random()<.7: st=60/bpm/4*1.0
    sw=r.uniform(.1,.33) if r.random()<.12 else 0; t0=-r.uniform(0,16)*st; jit=r.uniform(.001,.008)
    D=np.zeros(n,np.float32); pk={k:[ch(kit.get(k) or full[k]) for _ in range(3)] for k in("kick","snare","tom","hat","open","ride","crash")}; tr={k:r.uniform(-2.5,2.5) if r.random()<.4 else 0 for k in pk}; tr["tom"]=0
    g=dict(kick=r.uniform(.6,1.2),snare=r.uniform(.5,1.1),tom=r.uniform(.5,1.),hat=np.exp(r.uniform(np.log(.06),np.log(.45))),ride=np.exp(r.uniform(np.log(.06),np.log(.4))),crash=r.uniform(.2,.7)); g["open"]=g["hat"]
    synth=r.random()<.13
    if synth:                                    # электронные барабаны
        q=np.arange(int(.5*SR))/SR; f0,dp=r.uniform(42,62),r.uniform(2,9); pk["kick"]=[("",(np.sin(2*np.pi*(f0*q+dp*(1-np.exp(-q*r.uniform(25,60)))))*np.exp(-q*r.uniform(5,16))).astype(np.float32))]
        ns=r.standard_normal(len(q)); pk["snare"]=[("",((.5*np.sin(2*np.pi*r.uniform(160,230)*q)*np.exp(-q*22)+.5*sosfilt(butter(1,r.uniform(900,2500),"high",fs=SR,output="sos"),ns)*np.exp(-q*r.uniform(10,26)))).astype(np.float32))]
        hh=sosfilt(butter(3,7000,"high",fs=SR,output="sos"),ns); pk["hat"]=[("",(hh*np.exp(-q*60)).astype(np.float32))]; pk["open"]=[("",(hh*np.exp(-q*12)).astype(np.float32))]
    nodr=r.random()<.05; bars=int(n/SR/(st*16))+2; pat=ch(P); cym=ch(["hat","hat","ride","open","crash"]); at=lambda b,s:t0+(b*16+s+(sw*2 if s%4==2 else 0))*st
    hits=[]
    def hit(b,s,k,v): hits.append((at(b,s)+r.normal(0,jit),k,v))
    if not nodr:
      for b in range(bars):
        if b%4==0 and r.random()<.6: pat=ch(P); cym=ch(["hat","hat","ride","open","crash"])
        fill=r.random()<.27
        for s in range(16):
            if fill and s>=8: continue
            if pat["k"] and pat["k"][s]=="k" or r.random()<.02: hit(b,s,"kick",r.uniform(.75,1))
            if pat["s"] and pat["s"][s]=="s": hit(b,s,"snare",r.uniform(.8,1))
            elif r.random()<.02: hit(b,s,"snare",r.uniform(.12,.3))
            if pat.get("t") and pat["t"][s]=="t": hit(b,s,"tom",r.uniform(.55,1))
            if pat["h"] and pat["h"][s]=="h" and st*2>.08: hit(b,s,cym,r.uniform(.55,1) if cym!="crash" else r.uniform(.5,.8))
        if b%4==0 and r.random()<.6: hit(b,0,"crash",1)
        if fill:
            for s in range(8,16):
                if r.random()<.75: hit(b,s,ch(["snare","tom","tom","tom","kick"]),r.uniform(.6,1))
    for t,k,v in hits:
        x=ch(pk[k])[1]
        if k=="tom": x=ch(kit.get("tom") or full["tom"])[1]
        if tr[k]: x=shift(x,tr[k])
        put(D,x,t,g[k]*v); 
        if v>.35 and -.02<t<SEC: lab(max(0,t),{"kick":0,"snare":1,"tom":2,"hat":3,"open":3,"ride":4,"crash":5}[k])
    if r.random()<.6: D=verb(r,D)
    if r.random()<.6: D=np.tanh(D*r.uniform(1,4))
    # гитары и бас
    G=np.zeros(n,np.float32); L=np.zeros(n,np.float32); Bs=np.zeros(n,np.float32); root=40+int(r.integers(12)); prog=[root+int(ch([0,3,5,7,8,10,-2,2])) for _ in range(4)]
    gt=BANK[ch(GM)]; ng=r.random(); br=[ch(["D-D-D-D-D-D-D-D-","D---D---D---D---","D--D--D---D-D---","DxxDxxDxDxxDxxDx","D-DUDUDUD-DUDUDU","xxxxDxxxxxxxDxxx","D---------------","x-x-x-x-x-x-x-x-","DDDDDDDDDDDDDDDD","D-----D-D-----D-"]) for _ in range(2)]
    be=ch([None,None,"R-R-R-R-R-R-R-R-","R-----R-R---R---","R---------------"]); gl=r.uniform(.6,1); bt=BANK[ch(["b_clean","b_drive"])]
    near=lambda l,m,w=6: min(l,key=lambda q:abs(pit(q[0])-m)+r.random()*w*.3)
    for b in range(bars):
        for h in (0,1):
            p=prog[(b*2+h)%4]; p=40+(p-40)%12; pa=br[(b//4)%2]
            for s in range(h*8,h*8+8):
                t=at(b,s)+r.normal(0,jit); c=pa[s]
                nx=next((q for q in range(1,17) if pa[(s+q)%16]!="-"),16)*st
                if ng<.82 and c!="-":
                    q=near(gt["chug" if c=="x" else "chord"],p,1); x=shift(q[1],p-pit(q[0]))[:int((nx+.03)*SR)]; put(G,x,t,.5*gl)
                    if 0<=t<SEC and c!="x": lab(t,6)
                if (be or pa)[s]!="-":
                    m=28+(p-40)%12; q=near(bt["note"],m,1); nb=next((q2 for q2 in range(1,17) if (be or pa)[(s+q2)%16]!="-"),16)*st; put(Bs,shift(q[1],m-pit(q[0]))[:int(nb*.95*SR)],t,.55); 
                    if 0<=t<SEC: lab(t,8)
        if r.random()<.35:                       # соло и мелодия
            lt=BANK[ch(GM)]; s=0
            while s<16:
                d=int(ch([1,1,2,2,3,4,6])); m=root+12+int(ch([0,3,5,7,10,12,15,17,19])); q=near(lt["note"],m,3); put(L,shift(q[1],m-pit(q[0]))[:int(d*st*SR)],at(b,s),.35); s+=d
    if r.random()<.25:                           # клавиши, синтезаторы, духовые
        q=np.arange(int(2.2*SR))/SR; kind=int(r.integers(4))
        for b in range(bars):
            for h in range(0,16,int(ch([4,8,8,16,2]))):
                p=prog[(b*2+h//8)%4]+12; x=np.zeros(len(q))
                for iv in (0,7,12,16): 
                    f=440*2**((p+iv-69)/12); ph=2*np.pi*f*q
                    x+=np.sin(ph)*np.exp(-q*3)+.4*np.sin(2*ph)*np.exp(-q*5) if kind==0 else ((f*q)%1-.5)*np.exp(-q*.6) if kind==1 else np.sign(np.sin(ph))*.5*np.exp(-q*1.5) if kind==2 else sum(np.sin(k*ph+.3*np.sin(2*np.pi*5*q))/k for k in range(1,7))*(1-np.exp(-q*18))
                put(L,(x*.11).astype(np.float32)[:int((h or 4)*st*SR+2000)],at(b,h),1)
    # голос
    Vo=np.zeros(n,np.float32)
    if r.random()<.6:
        t=r.uniform(0,3)-1; mode=r.random()
        while t<SEC:
            if mode<.72:
                x=SUNG[int(r.integers(len(SUNG)))]; x=x[int(r.uniform(0,.3)*len(x)):]
                if mode<.25: x=np.tanh(x*r.uniform(3,14))*.8
            elif mode<.88: x=np.concatenate([ch(BANK["man"]["note"])[1][:int(r.uniform(.2,1.2)*SR)] for _ in range(int(r.integers(1,5)))]); x=shift(x,r.uniform(-4,6))
            else: x=np.concatenate([ch(BANK["ork"][ch(["vowels","dipthongs","misc"])])[1][:int(r.uniform(.25,1.3)*SR)] for _ in range(int(r.integers(1,5)))]); x=shift(x,r.uniform(-7,3))
            put(Vo,x,max(t,0),1)
            a=int(max(t,0)*SR); e=np.convolve(np.abs(x),np.ones(1500)/1500,"same"); on=e>.045*e.max()/max(e.max(),1e-6)*e.max()+.01
            for j in range(a//H,min(T,(a+len(x))//H)):
                q=j*H-a
                if 0<=q<len(on) and on[q]: Y[j,7]=1
            t+=len(x)/SR+(r.uniform(.05,.7) if r.random()<.75 else r.uniform(1,4))
        if r.random()<.7: Vo=verb(r,Vo)
    rms=lambda x:np.sqrt((x**2).mean()+1e-9); mix=np.zeros(n)
    for x,l in ((D,r.uniform(-8,3)),(G,r.uniform(-11,2)),(Bs,r.uniform(-9,2)),(L,r.uniform(-14,0)),(Vo,r.uniform(-8,2))):
        if rms(x)<2e-4: continue
        for _ in range(2): x=bq(r,x)
        mix+=x/rms(x)*10**(l/20)
    if rms(mix)<1e-3: mix=r.standard_normal(n)*.01; Y[:]=0
    for _ in range(2): mix=bq(r,mix)
    mix/=rms(mix); dr=np.exp(r.uniform(np.log(.08),np.log(.95))); mix=np.tanh(mix*dr)/dr
    if r.random()<.25: mix=sosfilt(butter(4,r.uniform(5000,10000),"low",fs=SR,output="sos"),mix)
    X=mel(mix.astype(np.float32)+r.standard_normal(n)*1e-4)+np.float32(0)
    X=X[:T]; return np.pad(X,((0,T-len(X)),(0,0))).astype(np.float16),(Y*255).astype(np.uint8)
if __name__=="__main__":
    n,val,out,s0=int(sys.argv[1]),sys.argv[2]=="1",sys.argv[3],int(sys.argv[4])
    with Pool(2) as p: R=p.map(clip,[(s0+i,val) for i in range(n)],4)
    np.savez(out,x=np.stack([a for a,_ in R]),y=np.stack([b for _,b in R])); print(R[0][0].shape,np.stack([b for _,b in R]).mean((0,1))/255)
