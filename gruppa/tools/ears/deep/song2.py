"""Учебные «песни» по 8 с, где известно всё: каждый удар, нота, аккорд и слог."""
import sys,pickle,re,numpy as np
from multiprocessing import Pool
from scipy.signal import lfilter,butter,sosfilt
sys.path.insert(0,".."); from mel2 import mel2,loud; from tones import tones
SR=22050; SEC=8; N=SEC*SR; T1,T2=N//256,N//512
src=open("../gen.py").read(); exec(src[src.index("P=[dict("):src.index("def clip(a)")])
P+=[dict(k="k---k---k---k---",s="----s-------s---",h="h-h-h-h-h-h-h-h-"),dict(k="k---k---k---k---",s="----s-------s---",h="----------------"),dict(k="k---k-k-k---k---",s="----s-------s---",h="h---h---h---h---"),dict(k="k-------k-k-----",s="----s-------s--s",h="h-hhh-hhh-hhh-hh"),dict(k="k-k---k-k-k---k-",s="--s---s---s---s-",h="h-h-h-h-h-h-h-h-"),dict(k="k---k---k---k---",s="--s---s---s---s-",h="")]
BANK=pickle.load(open("../bank.pkl","rb")); GM,GK=pickle.load(open("gm.pkl","rb")); SUNG=pickle.load(open("sungp.pkl","rb"))
OWN={k:{int(re.search(r"(\d+)",n)[1]):x for n,x in BANK[k]["note"]} for k in BANK if k.startswith(("g_","b_")) and "note" in BANK[k]}
KITS=[k for k in BANK if "kick" in BANK[k]]; VALK={"smd"}; VALG={"kit16","kit40"}
def bq(r,x,lo=80,hi=8000,d=7):
    f=np.exp(r.uniform(np.log(lo),np.log(hi))); q=r.uniform(.5,1.6); db=r.uniform(-d,d); A=10**(db/40); w=2*np.pi*f/SR; al=np.sin(w)/(2*q); c=np.cos(w)
    return lfilter([1+al*A,-2*c,1-al*A],[1+al/A,-2*c,1-al/A],x)/(1+al/A)*(1+al/A)
def shift(x,s):
    if abs(s)<1e-3: return x
    p=np.arange(0,len(x)-1,2**(s/12)); return np.interp(p,np.arange(len(x)),x).astype(np.float32)
def verb(r,x,lo=.15,hi=1.4,mix=(.05,.5)):
    n=int(r.uniform(lo,hi)*SR); ir=r.standard_normal(n)*np.exp(-np.arange(n)/(n/5)); ir=sosfilt(butter(1,[200,r.uniform(2500,8000)],"band",fs=SR,output="sos"),ir); ir/=np.sqrt((ir**2).sum()); L=len(x)+n
    return x+r.uniform(*mix)*np.fft.irfft(np.fft.rfft(x,L)*np.fft.rfft(ir,L),L)[:len(x)]
def put(b,x,at,g):
    a=int(at*SR)
    if a<0: x=x[-a:]; a=0
    if a>=len(b) or not len(x): return
    x=x[:len(b)-a]; b[a:a+len(x)]+=x*g
def cut(x,d,f=.012):
    n=min(len(x),max(200,int(d*SR))); x=x[:n].copy(); k=min(n,int(f*SR)); x[-k:]*=np.linspace(1,0,k); return x
def tone(bank,m):
    k=min(bank,key=lambda q:abs(q-m)); return shift(bank[k],m-k)
MAJ,MIN,POW=(0,4,7),(0,3,7),(0,7)
def song(a):
    seed,val=a; r=np.random.default_rng(seed); ch=lambda l:l[int(r.integers(len(l)))]
    Y=np.zeros((T1,9),np.float32); nf=np.zeros((T2,84),bool); no=np.zeros((T2,84),bool); bp=np.zeros(T2,np.uint8); vp=np.zeros(T2,np.uint8); cd=np.zeros(T2,np.uint8)
    def lab(t,k):
        i=int(round(t*SR/256))
        for d,q in ((0,1.),(-1,.6),(1,.6)):
            if 0<=i+d<T1: Y[i+d,k]=max(Y[i+d,k],q)
    def note(t,d,m):
        i,j=int(round(t*SR/512)),int(round((t+d)*SR/512))
        if 24<=m<108 and j>0 and i<T2: nf[max(0,i):max(i+1,j),m-24]=1; (i>=0) and no.__setitem__((slice(i,i+1),m-24),True)
    bpm=np.exp(r.uniform(np.log(66),np.log(220))); st=15/bpm; sw=r.uniform(.1,.33) if r.random()<.12 else 0; t0=-r.uniform(0,16)*st; jit=r.uniform(.001,.009); bars=int(SEC/(st*16))+2
    at=lambda b,s:t0+(b*16+s+(sw*2 if s%4==2 else 0))*st
    # ------------------------------------------------ барабаны
    D=np.zeros(N,np.float32); kit=dict()
    if r.random()<.55: q=ch([k for k in KITS if (k in VALK)==val]); kit.update(BANK[q]); full=BANK["smd" if val else ch(["rk","rkoh","swd","mj_close"])]; src1={k:[x for _,x in (kit.get(k) or full[k])] for k in("kick","snare","tom","hat","open","ride","crash")}
    else: src1={k:GK[ch([k for k in GK if (k in VALG)==val])][k] for k in("kick","snare","tom","hat","open","ride","crash")}
    g2=GK[ch([k for k in GK if (k in VALG)==val])]; pk={k:[ch(src1[k]) for _ in range(3)] for k in src1}; tr={k:r.uniform(-3,3) if r.random()<.4 else 0 for k in pk}
    if r.random()<.25:                                                       # малый с хлопком или со вторым малым
        e=ch(g2["clap"] if r.random()<.5 else g2["snare"])*r.uniform(.3,1); pk["snare"]=[np.pad(x,(0,max(0,len(e)-len(x))))[:max(len(e),len(x))]+np.pad(e,(0,max(0,len(x)-len(e)))) for x in pk["snare"]]
    if r.random()<.14: pk["snare"]=g2["side"] if r.random()<.5 else g2["clap"]; tr["snare"]=0
    if r.random()<.35:                                                       # «закрытый» зал восьмидесятых
        z=int(r.uniform(.12,.3)*SR); pk["snare"]=[verb(r,np.pad(x,(0,3000)),.5,1.2,(.6,2.5))[:z] for x in pk["snare"]]
    g=dict(kick=r.uniform(.6,1.2),snare=r.uniform(.4,1.1),tom=r.uniform(.5,1.1),hat=np.exp(r.uniform(np.log(.05),np.log(.5))),ride=np.exp(r.uniform(np.log(.05),np.log(.4))),crash=r.uniform(.15,.7)); g["open"]=g["hat"]*r.uniform(.8,1.4)
    pat=ch(P); cyms=["hat","hat","hat","ride","open","crash"]; cym=ch(cyms); hits=[]; hit=lambda b,s,k,v:hits.append((at(b,s)+r.normal(0,jit),k,v)); nodr=r.random()<.05; tomy=r.random()<.25
    for b in range(0 if nodr else bars):
        if b%4==0 and r.random()<.6: pat=ch(P); cym=ch(cyms)
        fill=r.random()<(.45 if tomy else .22); f0=ch([8,8,12,4])
        for s in range(16):
            if fill and s>=f0: continue
            if pat["k"] and pat["k"][s]=="k" or r.random()<.02: hit(b,s,"kick",r.uniform(.7,1))
            if pat["s"] and pat["s"][s]=="s": hit(b,s,"snare",r.uniform(.75,1))
            elif r.random()<.04: hit(b,s,"snare",r.uniform(.08,.3))
            if pat.get("t") and pat["t"][s]=="t": hit(b,s,"tom",r.uniform(.55,1))
            if pat["h"] and pat["h"][s]=="h" and st*2>.08: hit(b,s,"open" if cym=="hat" and r.random()<.08 else cym,r.uniform(.5,1) if cym!="crash" else r.uniform(.5,.9))
        if b%4==0 and r.random()<.6: hit(b,0,"crash",1)
        if fill:
            for s in range(f0,16):
                if r.random()<.75: hit(b,s,ch(["snare","tom","tom","tom","tom","kick"]),r.uniform(.6,1))
    toms=sorted(src1["tom"],key=lambda x:np.argmax(np.abs(np.fft.rfft(x[:8192],8192))[:200])); 
    for t,k,v in hits:
        x=ch(toms) if k=="tom" else ch(pk[k])
        if tr[k]: x=shift(x,tr[k])
        put(D,x,t,g[k]*v)
        if v>.35 and -.02<t<SEC: lab(max(0,t),{"kick":0,"snare":1,"tom":2,"hat":3,"open":3,"ride":4,"crash":5}[k])
    if r.random()<.6: D=verb(r,D)
    if r.random()<.6: D=np.tanh(D*r.uniform(1,5))
    # ------------------------------------------------ гармония
    key=int(r.integers(12)); mi=r.random()<.55; sc=(0,2,3,5,7,8,10) if mi else (0,2,4,5,7,9,11); blues=r.random()<.2; prog=[]; L=int(ch([8,8,16,16,4]))
    for _ in range(8):
        i=ch([0,0,3,4,5,2,6]); ro=(key+sc[i])%12; th=(sc[(i+2)%7]-sc[i])%12; prog.append((ro,0 if th==4 else 1))
        if r.random()<.1: prog[-1]=((key+int(r.integers(12)))%12,int(r.integers(2)))
    pw=r.random(); tracks=[]; power=pw<.45
    def chord_at(b,s): return prog[((b*16+s)//L)%(4 if L>4 else 8)]
    for b in range(bars):
        for s in range(0,16,4 if L==4 else 8):
            i,j=int(at(b,s)*SR/512),int(at(b,s+(4 if L==4 else 8))*SR/512); ro,q=chord_at(b,s); cd[max(0,i):max(0,j)]=1+ro+q*12
    def track(kind,src,lev,amp):
        """kind: strum, arp, riff, keys, pad, lead"""
        z=np.zeros(N,np.float32); pa=[ch(["D-D-D-D-D-D-D-D-","D---D---D---D---","D--D--D---D-D---","DxxDxxDxDxxDxxDx","D-DDDDDDD-DDDDDD","xxxxDxxxxxxxDxxx","D---------------","x-x-x-x-x-x-x-x-","DDDDDDDDDDDDDDDD","D-----D-D-----D-","--D---D---D---D-","D-------D-------"]) for _ in range(2)]
        ba=int(ch([0,0,12])) ; riff=[(s,int(ch([1,1,2,2,2,3,4])),int(ch([0,0,0,3,5,7,7,10,12,2]))) for s in range(0,16)]
        for b in range(bars):
            s=0
            if kind in("strum","keys"):
                p=pa[(b//4)%2]
                for s in range(16):
                    if p[s]=="-": continue
                    d=next((q for q in range(1,17) if p[(s+q)%16]!="-"),16)*st; ro,q=chord_at(b,s); t=at(b,s)+r.normal(0,jit); mute=p[s]=="x" and kind=="strum"; base=40+(ro-4)%12+ba
                    iv=(0,7,12) if power else ((0,7,12,15 if q else 16,19) if r.random()<.6 else (0,15-12 if q else 4,7,12)); iv=iv if not mute else (0,7)[:2 if power else 1]; sp=r.uniform(.0,.012) if kind=="strum" else r.uniform(0,.004); dd=min(d,.09 if mute else 2.3)
                    for i,v in enumerate(iv): put(z,cut(tone(src,base+v),dd),t+i*sp,.5 if not mute else .6); (not mute or i==0) and note(t,dd,base+v)
                    if kind=="strum" and not mute and 0<=t<SEC: lab(t,6)
            elif kind=="pad":
                for s in range(0,16,max(4,L if L<16 else 16)):
                    ro,q=chord_at(b,s); t=at(b,s); d=max(4,L)*st
                    for v in (0,7,12,15 if q else 16): m=48+ro+v; x=tone(src,m); x=np.tile(x[int(.3*len(x)):],3) if d>2.2 else x; put(z,cut(x,d,.08),t,.3); note(t,d,m)
            elif kind=="arp":
                for s in range(0,16,ch([1,2,2])):
                    ro,q=chord_at(b,s); v=(0,7,12,15 if q else 16,19)[(s*3+b)%5]; m=52+(ro-4)%12+v-12*(ba==0); t=at(b,s)+r.normal(0,jit); d=st*ch([2,4,6]); put(z,cut(tone(src,m),d),t,.6); note(t,d,m)
            else:
                while s<16:
                    _,d,v=riff[s]; 
                    if kind=="lead": d=int(ch([1,1,2,2,3,4,6])); ro=key; m=64+key+sc[v%7]+ch([0,0,12])-(12 if r.random()<.3 else 0); m=m if m<90 else m-12
                    else: ro,_=chord_at(b,s); m=40+(ro-4)%12+v+ba
                    if r.random()<.88: t=at(b,s)+r.normal(0,jit); x=tone(src,m); put(z,cut(x,d*st*ch([1,.9,.6])),t,.7); note(t,d*st*.9,m)
                    s+=d
        if amp: z=sosfilt(butter(1,90,"high",fs=SR,output="sos"),z); z=np.tanh(z*np.exp(r.uniform(np.log(2),np.log(40)))); z=sosfilt(butter(2,r.uniform(3000,6000),"low",fs=SR,output="sos"),z)
        if r.random()<.4: z=verb(r,z)
        tracks.append((z,lev))
    gm=lambda *n: ch(GM[ch(n)])
    gk=r.random()
    if gk<.92:
        el=r.random()<.72
        src=(gm("clean","jazz","muted","steel") if el else gm("steel","nylon","clean","jazz")) 
        track(ch(["strum","strum","strum","riff","arp"]),src,r.uniform(-9,2),el and r.random()<.8)
        if r.random()<.45:
            own=r.random()<.6; track(ch(["riff","lead","arp","lead"]),OWN[ch([k for k in OWN if k[0]=="g"])] if own else gm("clean","steel","over","dist","jazz"),r.uniform(-13,0),not own and r.random()<.5)
        if r.random()<.2: track("strum",gm("clean","steel"),r.uniform(-12,0),r.random()<.6)
    if r.random()<.35: track(ch(["keys","keys","arp","pad","pad","lead"]),gm("piano","epiano","epiano2","organ","rorgan","strings","synstr","square","saw","saw5","pad","brass","choir","sax","trumpet"),r.uniform(-14,0),r.random()<.1)
    # ------------------------------------------------ бас
    Bs=np.zeros(N,np.float32)
    if r.random()<.93:
        src=OWN[ch(["b_clean","b_drive"])] if r.random()<.3 else gm("fing","pick","pick","fretl","slap1","slap2","sb1","sb2","abass"); be=[ch(["R-R-R-R-R-R-R-R-","R-----R-R---R---","R---------------","RRRRRRRRRRRRRRRR","R--R--R---R-R---","R---R---R---R---","R-RR--R-R-RR--R-"]) for _ in range(2)]; walk=ch([0,0,.25,.6]); busy=[int(ch([0,7,12,5,3,10,-2,2])) for _ in range(16)]
        for b in range(bars):
            p=be[(b//2)%2]
            for s in range(16):
                if p[s]=="-": continue
                d=next((q for q in range(1,17) if p[(s+q)%16]!="-"),16)*st*ch([1,1,.9,.6]); ro,_=chord_at(b,s); m=28+(ro-4)%12+(busy[s] if r.random()<walk else 0); m=m+12 if m<27 else m; t=at(b,s)+r.normal(0,jit); d=min(d,2.3)
                put(Bs,cut(tone(src,m),d),t,.6); i,j=int(round(t*SR/512)),int(round((t+d)*SR/512)); bp[max(0,i):max(0,j)]=m
                if 0<=t<SEC: lab(t,8)
        if r.random()<.35: Bs=np.tanh(Bs*r.uniform(2,10))
    # ------------------------------------------------ голос
    Vo=np.zeros(N,np.float32)
    if r.random()<.62:
        t=r.uniform(0,3)-1; mode=r.random()
        while t<SEC:
            f=None
            if mode<.74: x,f=ch(SUNG); z=r.uniform(0,.3); x=x[int(z*len(x)):]; f=f[int(z*len(f)):]; x=np.tanh(x*r.uniform(3,14))*.8 if mode<.2 else x
            elif mode<.86: x=shift(np.concatenate([ch(BANK["man"]["note"])[1][:int(r.uniform(.2,1.2)*SR)] for _ in range(int(r.integers(1,5)))]),r.uniform(-4,6))
            else: x=shift(np.concatenate([ch(BANK["ork"][ch(["vowels","dipthongs","misc"])])[1][:int(r.uniform(.25,1.3)*SR)] for _ in range(int(r.integers(1,5)))]),r.uniform(-7,3))
            t=max(t,0); put(Vo,x,t,1); a=int(t*SR); e=np.convolve(np.abs(x),np.ones(1500)/1500,"same"); on=e>.045*e.max()+.01
            for j in range(a//256,min(T1,(a+len(x))//256)):
                q=j*256-a
                if 0<=q<len(on) and on[q]: Y[j,7]=1
            for j in range(a//512,min(T2,(a+len(x))//512)):
                q=j*512-a
                if 0<=q<len(on) and on[q]: w=int(q/220.5); vp[j]=255 if f is None or w>=len(f) else int(round(f[w])) if f[w]>0 else 0
            t+=len(x)/SR+(r.uniform(.05,.7) if r.random()<.75 else r.uniform(1,4))
        if r.random()<.7: Vo=verb(r,Vo)
    rms=lambda x:np.sqrt((x**2).mean()+1e-9); mix=np.zeros(N)
    for x,l in [(D,r.uniform(-9,3)),(Bs,r.uniform(-9,2)),(Vo,r.uniform(-8,2))]+tracks:
        if rms(x)<2e-4: continue
        for _ in range(2): x=bq(r,x)
        mix+=x/rms(x)*10**(l/20)
    if rms(mix)<1e-3: mix=r.standard_normal(N)*.01; Y[:]=0; nf[:]=no[:]=False; bp[:]=vp[:]=cd[:]=0
    for _ in range(2): mix=bq(r,mix)
    mix/=rms(mix); dr=np.exp(r.uniform(np.log(.08),np.log(1.3))); mix=np.tanh(mix*dr)/dr
    if r.random()<.25: mix=sosfilt(butter(4,r.uniform(5000,10000),"low",fs=SR,output="sos"),mix)
    mix=(mix+r.standard_normal(N)*1e-3).astype(np.float32); gn=.1/loud(mix); q8=lambda a:(a*40).clip(0,255).round().astype(np.uint8)
    if not tracks and not bp.any(): cd[:]=0
    return q8(mel2(mix,gn)),q8(tones(mix,gn)),(Y*255).astype(np.uint8),np.packbits(nf,1),np.packbits(no,1),bp,vp,cd,np.uint8(power),mix if seed<0 else 0
if __name__=="__main__":
    n,val,out,s0=int(sys.argv[1]),sys.argv[2]=="1",sys.argv[3],int(sys.argv[4])
    import os
    with Pool(int(os.environ.get("W","2"))) as p: R=p.map(song,[(s0+i,val) for i in range(n)],8)
    np.savez(out,**{k:np.stack([x[i] for x in R]) for i,k in enumerate("m t y nf no bp vp cd pw".split())})
