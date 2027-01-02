"""Все сырые звуки -> 22050 моно, в один файл."""
import glob,os,re,random,subprocess,pickle,numpy as np
from multiprocessing import Pool
random.seed(3); SR=22050
def load(f,sec=2.6):
    x=np.frombuffer(subprocess.run(["ffmpeg","-v","error","-t",str(sec+1),"-i",f,"-ac","1","-ar",str(SR),"-f","f32le","-"],capture_output=True).stdout,np.float32)
    if len(x)<200: return None
    a=np.abs(x); m=a.max()
    if m<1e-5: return None
    i=max(0,int(np.argmax(a>m*.06))-int(.001*SR)); x=x[i:i+int(sec*SR)].copy(); n=min(len(x),600); x[-n:]*=np.linspace(1,0,n); return (x/np.abs(x).max()).astype(np.float32)
S="/home/claude/snd/"; T="/home/claude/snd2/"; A="/home/claude/okcomputer/soundgarden/src/main/resources/assets/soundgarden/sounds/"
J=[] # (набор, вид, файл)
def add(kit,kind,fs,n):
    fs=sorted(fs); random.shuffle(fs); J.extend((kit,kind,f) for f in fs[:n])
g=lambda p: glob.glob(p,recursive=True)
M=S+"DrumGizmo.MuldjordKit/DrumGizmo/MuldjordKit/Samples/"
def mj(d,mics):  return [f for f in g(M+d+"/*.flac") if any(f.endswith("-"+m+".flac") for m in mics)]
for kit,am in (("mj_close",0),("mj_room",1)):
    o=["OHL","OHR"] if not am else ["AmbL","AmbR"]
    add(kit,"kick",mj("KdrumR",["KdrumR"] if not am else o)+mj("KdrumL",["KdrumL"] if not am else o),16); add(kit,"snare",mj("Snare",["Snare_top"] if not am else o),20)
    for t in("Tom1","Tom2","Tom3","Tom4"): add(kit,"tom",mj(t,[t] if not am else o),6)
    add(kit,"hat",mj("HihatClosed",["Hihat","OHL"] if not am else o),14); add(kit,"open",mj("HihatOpen",["OHL"] if not am else o),8)
    add(kit,"ride",mj("RideR",["RideR","OHR"])+mj("RideRBell",["OHR"]),14); add(kit,"crash",mj("CrashL",o)+mj("CrashR",o)+mj("China",o),16)
R=S+"karoryfer.big-rusty-drums/Samples/"
for kit,mic in (("rk","sn|kick|oh"),("rkoh","oh")):
    q=lambda d,m: [f for f in g(R+d+"/**/*.wav")+g(R+d+"/**/*.flac") if re.search("/(%s)/"%m,f)]
    add(kit,"kick",q("kick_24","kick" if kit=="rk" else "oh"),16); add(kit,"snare",q("snare_14/center","top|sn" if kit=="rk" else "oh")+q("snare_14/rimshot","oh"),20)
    for t in ("tom_14","tom_15","tom_18"): add(kit,"tom",q(t,"oh|close|tom" if kit=="rk" else "oh"),7)
    add(kit,"hat",q("hihat_14/cl","oh|hh|hat"),14); add(kit,"open",q("hihat_14/open","oh|hh")+q("hihat_14/ho","oh|hh"),10); add(kit,"ride",q("ride_22","oh|rd"),14); add(kit,"crash",q("crash_17","oh")+q("china_18","oh")+q("crash_sizzle_17","oh"),18)
V=S+"virtuosity_drums/Samples/"
for m in ("mid","oh"):
    h=lambda d,mm=m: g(V+mm+"/"+d+"/*")
    add("vd_"+m,"kick",h("kick","kickmic")+h("kick"),6); add("vd_"+m,"snare",[f for f in h("snare","snaremic")+h("snare") if "cross" not in f],10); add("vd_"+m,"tom",h("ltom")+h("htom"),8); add("vd_"+m,"hat",[f for f in h("hh") if "closed" in f],6); add("vd_"+m,"open",[f for f in h("hh") if re.search("open|half",f)],4); add("vd_"+m,"ride",h("ride"),4); add("vd_"+m,"crash",h("crash"),6)
D=T+"SMDrums/Samples/"; c=lambda p:[f for f in g(D+"**/*.wav") if re.search(p,f)]
add("smd","kick",c("Kik_Stereo"),14); add("smd","snare",c("Snare6|Snr_Str|RimShot"),40); add("smd","tom",c("Toms_Stereo"),14); add("smd","hat",c("Hat Tight|Hat, Loose|Clsd#2"),30); add("smd","open",c("Hat, Open"),14); add("smd","ride",c("Ride 17|Ride 20"),40); add("smd","crash",c("Crash 1|China"),50)
W=T+"karoryfer.swirly-drums/Samples/"; c=lambda p:[f for f in g(W+"*/*.wav") if re.search(p,f.split("/")[-2])]
add("swd","kick",c("kick_buzz|marching|cajon"),40); add("swd","snare",c("snare_(edge|main|dig)")+g(T+"karoryfer.frankensnare/**/*.flac"),110); add("swd","tom",c("^tom"),50); add("swd","hat",c("hat_(closed|tight|quarter)"),40); add("swd","open",c("hat_(open|half|sizz)"),30); add("swd","ride",c("ride"),16); add("swd","crash",c("crash|china|splash"),50)
for t in ("clean","blues","alt","hard","punk","post","metal"): 
    for k,p in (("chord","[du][0-9]*"),("chug","c[0-9]*"),("note","n[0-9]*"),("mute","m[0-9]*")): add("g_"+t,k,g(A+f"guitar/{t}/{p}.ogg"),99)
for t in("clean","drive"): add("b_"+t,"note",g(A+f"bass/{t}/n*.ogg"),99); add("b_"+t,"mute",g(A+f"bass/{t}/m*.ogg"),99)
for k in ("vowels","dipthongs","misc"): add("ork",k,[f for f in g(f"/home/claude/vox/orks/samples/{k}/*") if "inhale" not in f],99)
add("man","note",[f for f in g("/home/claude/vox/hv/data/voices/martin/notes/exports/mono/*.wav") if not re.search("bend|ko",f)],99); add("man","vowel",g("/home/claude/vox/hv/data/voices/martin/voyels/exports/mono/*.wav"),99)
def one(j): return j,load(j[2])
if __name__=="__main__":
    out={}
    with Pool(2) as p:
        for (k,d,f),x in p.imap_unordered(one,J,8):
            if x is not None: out.setdefault(k,{}).setdefault(d,[]).append((os.path.basename(f),x))
    pickle.dump(out,open("bank.pkl","wb"))
    for k,v in out.items(): print(k,{d:len(l) for d,l in v.items()})
