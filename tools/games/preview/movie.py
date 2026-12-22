"""Видеозапись игры со звуком (без Minecraft: тот же код, программный рендер). usage: movie.py cakes|lids|granny|courier|bombers|race|tower|pinball <куда.mp4> [ru|en]"""
import subprocess,sys,os,tempfile,numpy as np
H=os.path.dirname(os.path.abspath(__file__))+'/';A=os.path.abspath(H+'../../../src/games/resources/assets/retrotech_games/sounds')+'/';SR=44100
game,out=sys.argv[1:3];lang=sys.argv[3] if len(sys.argv)>3 else 'ru';d=tempfile.mkdtemp();log=d+'/log.txt';v=d+'/v.mp4'
g=subprocess.Popen([H+'run.sh',game+'.Movie',log,lang],stdout=subprocess.PIPE)
subprocess.run(['ffmpeg','-y','-v','error','-f','rawvideo','-pix_fmt','rgb24','-s','480x320','-r','30','-i','-','-vf','scale=960:640:flags=neighbor' if game in('courier','bombers','race','tower','pinball') else 'scale=1440:960:flags=neighbor','-c:v','libx264','-preset','slow' if game=='race' else 'medium','-crf',{'courier':'27','bombers':'29','race':'33','tower':'27','pinball':'30'}.get(game,'24'),'-pix_fmt','yuv420p',v],stdin=g.stdout,check=True);g.wait()
n=float(subprocess.run(['ffprobe','-v','error','-show_entries','format=duration','-of','csv=p=0',v],capture_output=True,text=True).stdout);o=np.zeros(int((n+1)*SR))
_c={}
def snd(k):
    if k not in _c:_c[k]=np.frombuffer(subprocess.run(['ffmpeg','-v','error','-i',A+k+'.ogg','-f','f32le','-ac','1','-ar',str(SR),'-'],capture_output=True).stdout,'<f4')
    return _c[k]
ev=[l.split() for l in open(log)];mus=[(float(e[0]),e[2]) for e in ev if e[1]=='MUSIC']+[(n,'null')]
for (t,k),(t2,_) in zip(mus,mus[1:]):
    if k=='null':continue
    s=snd(game+'/music_'+k.lower());i=int(t*SR);m=int((t2-t+.25)*SR);x=np.tile(s,m//len(s)+1)[:m]*.55;f=int(.25*SR);x[:f]*=np.linspace(0,1,f);x[-f:]*=np.linspace(1,0,f);m=min(m,len(o)-i);o[i:i+m]+=x[:m]
mot=[(float(e[0]),float(e[2]),float(e[3])) for e in ev if e[1]=='MOTOR']
if mot:                                                                    # гул мотора: петля, которая играет быстрее на скорости
    t=np.arange(len(o))/SR;T=[m[0] for m in mot];k=int(.05*SR);sm=lambda x:np.convolve(np.r_[np.full(k,x[0]),x],np.ones(k)/k,'full')[k:k+len(x)]
    idx=np.searchsorted(T,t,'right')-1;vol=sm(np.where(idx<0,0,np.array([m[1] for m in mot])[idx]));pit=sm(np.array([m[2] for m in mot])[np.maximum(idx,0)]);s=snd(game+'/motor');o+=np.interp(np.cumsum(pit)%len(s),np.arange(len(s)+1),np.r_[s,s[0]])*vol
for e in ev:
    if e[1] in('MUSIC','MOTOR'):continue
    s=snd('sfx/'+e[1].lower());p=float(e[3]);x=np.interp(np.arange(0,len(s)-1,p),np.arange(len(s)),s)*float(e[2]);i=int(float(e[0])*SR);m=min(len(x),len(o)-i);o[i:i+m]+=x[:m]
o=np.tanh(o*1.1);w=d+'/a.f32';o[:int(n*SR)].astype('<f4').tofile(w)
subprocess.run(['ffmpeg','-y','-v','error','-i',v,'-f','f32le','-ar',str(SR),'-ac','1','-i',w,'-c:v','copy','-c:a','aac','-b:a','160k','-movflags','+faststart',out],check=True);print(out,round(n,1),'с',os.path.getsize(out)//1024,'KB')
