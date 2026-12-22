"""Видеозапись игры со звуком (без Minecraft: тот же код, программный рендер). usage: movie.py cakes|lids|granny|courier|bombers <куда.mp4> [ru|en]"""
import subprocess,sys,os,tempfile,numpy as np
H=os.path.dirname(os.path.abspath(__file__))+'/';A=os.path.abspath(H+'../../../src/games/resources/assets/retrotech_games/sounds')+'/';SR=44100
game,out=sys.argv[1:3];lang=sys.argv[3] if len(sys.argv)>3 else 'ru';d=tempfile.mkdtemp();log=d+'/log.txt';v=d+'/v.mp4'
g=subprocess.Popen([H+'run.sh',game+'.Movie',log,lang],stdout=subprocess.PIPE)
subprocess.run(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-s','480x320','-r','30','-i','-','-vf','scale=960:640:flags=neighbor' if game in('courier','bombers') else 'scale=1440:960:flags=neighbor','-c:v','libx264','-preset','medium','-crf',{'courier':'27','bombers':'29'}.get(game,'24'),'-pix_fmt','yuv420p',v],stdin=g.stdout,check=True);g.wait()
n=float(subprocess.run(['ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',v],capture_output=True,text=True).stdout);o=np.zeros(int((n+1)*SR))
_c={}
def snd(k):
    if k not in _c:_c[k]=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',A+k+'.ogg','-f','f32le','-ac','1','-ar',str(SR),'-'],capture_output=True).stdout,'<f4')
    return _c[k]
ev=[l.split() for l in open(log)];mus=[(float(e[0]),e[2]) for e in ev if e[1]=='MUSIC']+[(n,'null')]
for (t,k),(t2,_) in zip(mus,mus[1:]):
    if k=='null':continue
    s=snd(game+'/music_'+k.lower());i=int(t*SR);m=int((t2-t+.25)*SR);x=np.tile(s,m//len(s)+1)[:m]*.55;f=int(.25*SR);x[:f]*=np.linspace(0,1,f);x[-f:]*=np.linspace(1,0,f);m=min(m,len(o)-i);o[i:i+m]+=x[:m]
for e in ev:
    if e[1]=='MUSIC':continue
    s=snd('sfx/'+e[1].lower());p=float(e[3]);x=np.interp(np.arange(0,len(s)-1,p),np.arange(len(s)),s)*float(e[2]);i=int(float(e[0])*SR);m=min(len(x),len(o)-i);o[i:i+m]+=x[:m]
o=np.tanh(o*1.1);w=d+'/a.f32';o[:int(n*SR)].astype('<f4').tofile(w)
subprocess.run(['ffmpeg','-y','-v','error','-i',v,'-f','f32le','-ar',str(SR),'-ac','1','-i',w,'-c:v','copy','-c:a','aac','-b:a','160k','-movflags','+faststart',out],check=True);print(out,round(n,1),'с',os.path.getsize(out)//1024,'KB')
