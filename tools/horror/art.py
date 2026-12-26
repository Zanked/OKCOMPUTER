"""Рисунки хоррор-аддона: диск без подписи, меню игры, значок, глазок, помехи, лицо без лица.
   python3 art.py [лучей]   (нужен gcc)"""
import subprocess,sys,os,json,math,copy
import numpy as np
from PIL import Image,ImageDraw,ImageFilter
HERE=os.path.dirname(os.path.abspath(__file__));sys.path.insert(0,HERE)
A=HERE+'/../../src/horror/resources/assets/retrotech_horror';GUI=A+'/textures/gui';IT=A+'/textures/item'
for d in(GUI,IT,A+'/models/item'):os.makedirs(d,exist_ok=True)
rng=np.random.default_rng(13)
# ---------------------------------------------------------------- диск
SH=(42,42,48);LT=(62,62,70);DK=(26,26,31);LAB=(214,210,198)
def disc(signed):
    im=Image.new('RGBA',(64,64));d=ImageDraw.Draw(im);R=lambda x,y,w,h,c:d.rectangle((x,y,x+w-1,y+h-1),fill=c)
    R(0,0,27,28,SH);R(0,0,27,1,LT);R(0,0,1,28,LT);R(0,27,27,1,DK);R(2,2,2,2,DK);R(24,2,2,2,DK)
    R(3,11,22,14,LAB);R(3,11,22,1,(188,184,172));R(3,25,22,1,(120,117,108))                  # наклейка: пустая
    for x,y in((5,14),(6,14),(20,22),(21,23),(12,18)):R(x,y,1,1,(198,192,176))
    R(22,12,3,1,(170,160,140));R(24,13,1,2,(170,160,140))                                  # отогнутый уголок
    R(1,22,1,3,DK);R(26,22,1,3,DK)
    if signed:
        for x,y in((5,19),(6,18),(7,17),(7,18),(7,19),(8,20),(9,19),(10,18),(11,19),(12,20),(13,19),(13,18),(14,17),(15,18),(15,19),(16,20),(17,19),(18,19),(19,18),(20,19),(21,19)):R(x,y,1,1,(96,26,24))
    R(27,0,1,28,DK);R(28,0,3,28,(34,34,40));R(28,0,3,1,LT);R(28,27,3,1,DK)
    R(32,0,28,28,SH);R(32,0,28,1,LT);R(32,0,1,28,LT);R(59,0,1,28,DK);R(32,27,28,1,DK);R(33,22,1,3,DK);R(58,22,1,3,DK)
    for y in range(11,21):
        for x in range(41,51):
            q=math.hypot(x-45.5,y-15.5)
            if q<5.3:R(x,y,1,1,DK if q>4.1 else (120,122,130) if q>1.6 else (58,60,66))
    M=(118,120,128);R(0,32,14,10,M);R(0,32,14,1,(146,148,156));R(0,41,14,1,(84,86,94));R(3,34,2,5,(98,100,108));R(5,34,1,5,(134,136,144));R(8,33,3,7,(20,20,24))
    for x,y in((1,36),(6,38),(12,35),(12,39)):R(x,y,1,1,(112,84,66))                             # ржавчина
    R(0,44,16,4,(34,34,40));R(0,44,16,1,LT);R(16,44,16,4,(100,102,110));return im
disc(0).save(IT+'/disc.png');disc(1).save(IT+'/disc_signed.png')
m=json.load(open(HERE+'/../../src/games/resources/assets/retrotech_games/models/item/disc_cakes.json'));m['credit']='tools/horror/art.py'
for n in('disc','disc_signed'):
    k=copy.deepcopy(m);k['textures']={'0':'retrotech_horror:item/'+n,'particle':'retrotech_horror:item/'+n}
    if n=='disc':k['overrides']=[{'predicate':{'retrotech_horror:signed':1},'model':'retrotech_horror:item/disc_signed'}]
    json.dump(k,open(f'{A}/models/item/{n}.json','w'),indent=1)
# ---------------------------------------------------------------- меню: дом ночью
import sc
subprocess.run(['gcc','-O3','-march=native','-ffast-math','-fopenmp',HERE+'/pt.c','-o',sc.PT,'-lm'],check=True)
q=int(sys.argv[1]) if len(sys.argv)>1 else 200
def night(who,off=0):
    s=sc.house();s.L=[l.replace('5.2000 3.3000 1.3000','0.0000 0.0000 0.0000') for l in s.L] if off else s.L;u=[i for i,l in enumerate(s.L) if l.split()[3]=='2.0420']
    assert len(u)==4,len(u)
    if not who:s.L=[l for i,l in enumerate(s.L) if i not in u]
    # чуть дальше от дома и выше небо: слева сверху место под меню
    s.cam=(1.9,1.35,12.6,.14,.125,1.06);return sc.post(s.go(q,480,320),1.6,(.035,7,(.012,.018,.032)))
a=night(0);b=night(1);n=night(0,1);a.save(GUI+'/menu.png')
pa,pb=np.asarray(a).astype(int),np.asarray(b).astype(int);df=np.abs(pa-pb).max(2)
lum=pa.max(2);ys,xs=np.where(lum>200);x0,x1,y0,y1=xs.min()-1,xs.max()+2,ys.min()-1,ys.max()+2;print('окно',x0,y0,x1,y1)
o=np.zeros((320,480,4),np.uint8);o[y0:y1,x0:x1,:3]=pb[y0:y1,x0:x1];o[y0:y1,x0:x1,3]=255;Image.fromarray(o).save(GUI+'/menu_who.png');o[y0-14:y1+14,x0-14:x1+14,:3]=np.asarray(n)[y0-14:y1+14,x0-14:x1+14];o[y0-14:y1+14,x0-14:x1+14,3]=255;Image.fromarray(o).save(GUI+'/menu_off.png')
# ---------------------------------------------------------------- лист: обложка, значок, белый символ
sh=Image.new('RGBA',(256,256));cx,cy=(x0+x1)//2,(y0+y1)//2
cov=b.crop((cx-99,cy-46,cx+99,cy+86)).resize((132,88),Image.LANCZOS);sh.paste(cov,(0,0))
tile=Image.open(HERE+'/../../src/games/resources/assets/retrotech_games/textures/gui/games.png').convert('RGBA').crop((742,831,770,859));al=np.asarray(tile)[...,3]
ic=np.zeros((28,28,4),np.uint8);t=np.linspace(0,1,28)[:,None,None];ic[...,:3]=np.array((44,50,70))*(1-t)+np.array((14,16,24))*t;ic[0,:,:3]=(70,78,102);ic[-2:,:,:3]=(9,10,15);ic[...,3]=al;ic=Image.fromarray(ic)
d=ImageDraw.Draw(ic);R=lambda x,y,w,h,c:d.rectangle((x,y,x+w-1,y+h-1),fill=c)
R(7,5,14,18,(150,146,134));R(7,22,14,1,(92,90,84));R(8,6,12,16,(246,208,120));R(8,6,12,3,(255,230,160));B=(16,14,18)
R(11,15,6,7,B);R(10,16,1,6,B);R(17,16,1,6,B);R(12,10,5,5,B);R(13,9,5,4,B);R(13,14,3,2,B);R(8,13,3,1,(150,146,134));R(18,13,2,1,(150,146,134));R(13,6,2,3,(150,146,134))
sh.paste(ic,(140,0));g=Image.new('RGBA',(28,28));d=ImageDraw.Draw(g);W=(255,255,255)
d.rectangle((7,5,20,22),outline=W+(255,));d.rectangle((8,6,19,21),fill=W+(70,));d.rectangle((11,15,16,21),fill=W+(255,));d.rectangle((10,16,17,21),fill=W+(255,));d.rectangle((12,10,16,15),fill=W+(255,));d.rectangle((13,9,17,12),fill=W+(255,));sh.paste(g,(140,32));sh.save(GUI+'/horror.png')
# ---------------------------------------------------------------- глазок: круг, края темнее и чуть теплее
y,x=np.mgrid[0:320,0:480];r=np.hypot(x-239.5,y-159.5);k=np.clip((r-104)/44,0,1);k=k*k*(3-2*k);rim=np.exp(-((r-143)/3.5)**2)*(.35+.65*np.clip((-(x-240)-(y-160))/200+.4,0,1))
e=np.zeros((320,480,4));e[...,0]=70*rim;e[...,1]=60*rim;e[...,2]=46*rim;e[...,3]=255*np.maximum(k,.05);e[r>147,3]=255
Image.fromarray(e.clip(0,255).astype(np.uint8)).save(GUI+'/eye.png')
# ---------------------------------------------------------------- снег
n=rng.random((256,256));n=.55*n+.45*np.roll(n,1,1);row=rng.random((256,1))*.35+.75;v=np.clip((n-.5)*1.9+.42,0,1)*row
Image.fromarray((np.stack([v*.96,v,v*.98,np.ones_like(v)*.95],2).clip(0,1)*255).astype(np.uint8),'RGBA').save(GUI+'/noise.png')
# ---------------------------------------------------------------- он: близко, лица нет
N=128;h=Image.new('L',(N,N),0);d=ImageDraw.Draw(h);d.rectangle((30,78,98,128),fill=30);d.rectangle((14,84,32,128),fill=22);d.rectangle((96,84,114,128),fill=22)
f=Image.new('L',(N,N),0);d=ImageDraw.Draw(f);d.rectangle((40,18,88,68),fill=112);d.rectangle((40,18,88,24),fill=34);d.rectangle((40,18,46,34),fill=34);d.rectangle((82,18,88,34),fill=34)
f=f.rotate(-13,center=(64,74),resample=2).filter(ImageFilter.GaussianBlur(3));h=h.filter(ImageFilter.GaussianBlur(3));v=np.maximum(np.asarray(f,float),np.asarray(h,float))
v*=(1-.55*np.clip((np.mgrid[0:N,0:N][0]-34)/44,0,1)*(np.asarray(f)>40));sm=sum(np.roll(v,k*3,1)*w for k,w in((-2,.1),(-1,.2),(0,.4),(1,.2),(2,.1)));sm*=1-.35*(np.arange(N)%3==0)[:,None]
o=np.stack([sm,sm*.98,sm*.92,np.clip(sm*4,0,255)],2);Image.fromarray(o.clip(0,255).astype(np.uint8)).save(GUI+'/him.png')
# ---------------------------------------------------------------- запасное лицо, если скин не прочитался
s=Image.new('RGBA',(64,64));p=s.load()
for y in range(8,16):
    for x in range(8,16):
        k=.86-.025*(y-10)+.015*((x*7+y*13)%3);p[x,y]=tuple(int(c*k) for c in(196,160,136))+(255,) if y>9 and not(y==10 and x in(8,15)) else (30,24,22,255)
s.save(GUI+'/noface.png')
