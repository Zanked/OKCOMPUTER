import sys;sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__)))
import lm;from lm import *
from cp import pear
from ui import S as Ui,hx
L2=C.CDLL(__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'lp2.so'))
P={'sakura':dict(body=(243,184,204),hi=(252,214,226),b1=(244,112,166),b2=(118,208,238),deep=(196,104,146)),
 'sky':dict(body=(158,198,242),hi=(200,224,250),b1=(84,142,240),b2=(250,142,184),deep=(84,122,196)),
 'honey':dict(body=(246,204,104),hi=(253,228,158),b1=(244,124,84),b2=(108,206,234),deep=(196,136,52)),
 'cream':dict(body=(238,226,204),hi=(250,243,230),b1=(242,132,112),b2=(112,212,166),deep=(176,150,122))}
def M_(c,g=.75,met=0,ro=.06,em=0,tex=-1):return mat(c,g,met,ro,em,tex)
SIL=mat((214,218,230),.9,.55,.12);SID=mat((160,164,180),.9,.5,.16);GLS=mat((22,20,30),1,0,.015);BLK=mat((46,44,56),.6);DRK=mat((34,32,44),.3)
WHT=mat((252,250,248),.8);GLASS=mat((246,251,255),1,0,0,-1);GOLD=mat((250,200,70),.9,.35,.12);WOOD=mat((222,170,112),.5);WOD2=mat((180,126,80),.5)
def g_(c,e=1.15):return mat(c,.2,0,.1,e)
def up(x,y,z,a=0):return T(x,y,z)@rot(-90+a,'x')       # плоскость смотрит вверх, a — наклон к зрителю
def side(x,s=1):return T(x,0,0)@rot(90*s,'y')
def bx(m,x0,y0,z0,x1,y1,z1,mt,b=.8,**k):
    b=min(b,(x1-x0)/2.2,(y1-y0)/2.2,(z1-z0)/2.2);m.slab(x0,y0,x1-x0,y1-y0,b,[(b,z0),(0,z0+b),(0,z1-b),(b,z1)],mt,1,**k)
def pl(m,x,y,w,h,mt,r=.6,d=.35,z=0,n=1):m.slab(x,y,w,h,r,[(0,z-.05),(0,z+d*.5),(d*.6,z+d)],mt,n)     # плоская накладка
def ears_(p):
    """Триангуляция простого многоугольника."""
    q=list(range(len(p)));o=[];A=sum(p[i][0]*p[(i+1)%len(p)][1]-p[(i+1)%len(p)][0]*p[i][1] for i in range(len(p)));q=q if A>0 else q[::-1]
    cr=lambda a,b,c:(b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])
    while len(q)>3:
        for i in range(len(q)):
            a,b,c=q[i-1],q[i],q[(i+1)%len(q)]
            if cr(p[a],p[b],p[c])<=1e-9:continue
            if any(cr(p[a],p[b],p[k])>=-1e-9 and cr(p[b],p[c],p[k])>=-1e-9 and cr(p[c],p[a],p[k])>=-1e-9 for k in q if k not in(a,b,c)):continue
            o.append((a,b,c));q.pop(i);break
        else:break
    return o+[tuple(q)]
def prism(m,poly,x0,x1,mt,cap,b=.8):
    """Профиль [(z,y)] вдоль X со снятой фаской."""
    n=len(poly);A=sum(poly[i][0]*poly[(i+1)%n][1]-poly[(i+1)%n][0]*poly[i][1] for i in range(n));s=1 if A>0 else -1;ins=[]
    for i in range(n):
        a,p,c=np.array(poly[i-1],float),np.array(poly[i],float),np.array(poly[(i+1)%n],float);u=(p-a)/np.linalg.norm(p-a);v=(c-p)/np.linalg.norm(c-p);nu=np.array([-u[1],u[0]])*s;nv=np.array([-v[1],v[0]])*s;k=(nu+nv);ins.append(tuple(p+k*b/max(.5,1+nu@nv)))
    R=[(ins,x0),(poly,x0+b),(poly,x1-b),(ins,x1)]
    for (a,xa),(q,xb) in zip(R,R[1:]):
        for i in range(n):
            j=(i+1)%n;m.quad((xa,a[i][1],a[i][0]),(xa,a[j][1],a[j][0]),(xb,q[j][1],q[j][0]),(xb,q[i][1],q[i][0]),mt[i] if isinstance(mt,list) else mt)
    for x in(x0,x1):
        for a,q,c in ears_(ins):m.tri(*[(x,ins[k][1],ins[k][0]) for k in(a,q,c)],cap)
def ball(m,x,y,z,rx,ry,rz,mt,n=10,k=6,a0=-90,a1=90):
    R=[]
    for i in range(k+1):a=math.radians(a0+(a1-a0)*i/k);R.append(([(x+rx*math.cos(a)*math.cos(2*math.pi*(j+.5)/n),-z+rz*math.cos(a)*math.sin(2*math.pi*(j+.5)/n)) for j in range(n)],y+ry*math.sin(a)))
    with m.at(rot(-90,'x')):m.loft(R,mt,mt if a0>-90 else None,mt if a1<90 else None)
def tube(m,pts,r,mt,n=8):
    """Гнутая трубка по точкам."""
    p=[np.array(q,float) for q in pts];rg=[];pu=None
    for i,q in enumerate(p):
        d=(p[min(i+1,len(p)-1)]-p[max(i-1,0)]);d/=np.linalg.norm(d);h=np.array([0,0,1.]) if abs(d[2])<.9 else np.array([1.,0,0]);u=np.cross(d,h) if pu is None else pu-d*(pu@d);u/=np.linalg.norm(u);pu=u;v=np.cross(d,u);rg.append([q+r*(math.cos(2*math.pi*(j+.5)/n)*u+math.sin(2*math.pi*(j+.5)/n)*v) for j in range(n)])
    for a,b in zip(rg,rg[1:]):
        for j in range(n):k=(j+1)%n;m.quad(a[j],a[k],b[k],b[j],mt)
    for a,q in((rg[0],p[0]),(rg[-1],p[-1])):
        for j in range(n):m.tri(q,a[j],a[(j+1)%n],mt)
# ------------------------------------------------ пиксельные картинки
def cv(w,h,bg=None):
    u=Ui('000000',w,h)
    if bg:u.d.rectangle((0,0,w,h),fill=hx(bg) if isinstance(bg,str) else (*bg,255))
    return u
def rows(im,r,x,y,pal):
    for j,l in enumerate(r):
        for i,c in enumerate(l):
            if c in pal and 0<=x+i<im.width and 0<=y+j<im.height:im.putpixel((x+i,y+j),(*map(int,pal[c]),255))
def pict(m,x,y,w,h,z,im,key,em=0,gl=.4,ro=.08):m.pic(x,y,w,h,z,mat(WH,gl,0,ro,em,texture(im,key)))
MF={}
for q in """A .####. ##..## ##..## ###### ##..## ##..## ##..##
B #####. ##..## ##..## #####. ##..## ##..## #####.
C .##### ##.... ##.... ##.... ##.... ##.... .#####
D #####. ##..## ##..## ##..## ##..## ##..## #####.
E ###### ##.... ##.... #####. ##.... ##.... ######
G .##### ##.... ##.... ##.### ##..## ##..## .#####
H ##..## ##..## ##..## ###### ##..## ##..## ##..##
I ## ## ## ## ## ## ##
K ##..## ##.##. ####.. ###... ####.. ##.##. ##..##
L ##.... ##.... ##.... ##.... ##.... ##.... ######
M ##...## ###.### ####### ##.#.## ##...## ##...## ##...##
N ##..## ###.## ###### ##.### ##..## ##..## ##..##
O .####. ##..## ##..## ##..## ##..## ##..## .####.
P #####. ##..## ##..## #####. ##.... ##.... ##....
R #####. ##..## ##..## #####. ####.. ##.##. ##..##
S .##### ##.... ##.... .####. ....## ....## #####.
T ###### ..##.. ..##.. ..##.. ..##.. ..##.. ..##..
U ##..## ##..## ##..## ##..## ##..## ##..## .####.
V ##..## ##..## ##..## ##..## ##..## .####. ..##..
X ##..## ##..## .####. ..##.. .####. ##..## ##..##
Y ##..## ##..## ##..## .####. ..##.. ..##.. ..##..
Z ###### ....## ...##. ..##.. .##... ##.... ######""".split('\n'):
    c,*g=q.split();MF[c]=g
mw=lambda t:sum(4 if c==' ' else len(MF[c][0])+1 for c in t)-1
def sign(w,h,t,bg,fg,sh,k=1,edge=None,icon=None):
    """Вывеска: крупные буквы с тенью."""
    from PIL import ImageDraw
    f=lambda c:tuple(int(v) for v in c)+(255,);im=Image.new('RGBA',(w,h),f(bg));d=ImageDraw.Draw(im)
    if edge:d.rectangle((0,0,w-1,h-1),outline=f(edge))
    L_=t if isinstance(t,list) else [t];hh=len(L_)*9*k-2*k;y=(h-hh)//2
    for q in L_:
        assert mw(q)*k<=w-4,(q,mw(q)*k,w)
        for o,c in((k,sh),(0,fg)):
            x=(w-mw(q)*k)//2+o
            for ch in q:
                if ch==' ':x+=4*k;continue
                for b,r in enumerate(MF[ch]):
                    for a,v in enumerate(r):
                        if v=='#':d.rectangle((x+a*k,y+o+b*k,x+a*k+k-1,y+o+b*k+k-1),fill=f(c))
                x+=(len(MF[ch][0])+1)*k
        y+=9*k
    return im
def screenc(m,x,y,w,h,P_,im,key,fr=2.2,d=2.4,em=1.05,mt=None):
    """Кинескоп как у компьютера: светлая рамка, скос внутрь, выпуклая грань стекла. z=0 — поверхность корпуса."""
    ml=mt or M_(P_['hi']);X,Y,W,H=x-fr,y-fr,w+2*fr,h+2*fr;o=lambda i,z:(rrect(W-2*i,H-2*i,max(.3,1.6-i*.3),1,X+W/2,Y+H/2),z)
    m.loft([o(0,-.1),o(0,d-.5),o(.5,d)],ml,None,None);m.loft([o(.5,d),o(fr*.55,d)],ml);m.loft([o(fr*.55,d),o(fr+.7,.62)],BLK);m.pic(x,y,w,h,.5,GLS);pict(m,x+.6,y+.6,w-1.2,h-1.2,.6,im,key,em,1,.015)
def key(m,x,y,w,h,c,z=0,ht=1.5,em=0):m.slab(x,y,w,h,.7,[(0,z),(0,z+ht*.55),(.45,z+ht)],mat(c,.9,0,.06,em),1)
def dome(m,x,y,r,c,em=.35,z=0):m.disc(x,y,[(r*1.25,z-.05),(r*1.2,z+.5),(r,z+.7)],SIL,14);m.disc(x,y,[(r*.92,z+.6),(r*.85,z+1.5),(r*.5,z+2)],mat(c,.95,0,.05,em),14)
def stick(m,x,y,c,h=6.5,tilt=(0,0),z=0):
    m.disc(x,y,[(2.7,z-.05),(2.5,z+.6),(1.3,z+.9)],BLK,12)
    with m.at(T(x,y,z)@rot(tilt[0],'x')@rot(tilt[1],'y')):
        m.disc(0,0,[(.55,.5),(.5,h)],SIL,8)
        with m.at(T(0,0,h+1.2)@rot(90,'x')):ball(m,0,0,0,1.9,1.9,1.9,M_(c,.95),10,6)
def vents(m,x,y,n,w,c,dy=1.7,z=.04):
    for i in range(n):m.pic(x,y+i*dy,w,.75,z,mat(tone(c,.62),.2));m.pic(x,y+i*dy-.28,w,.28,z,mat(lit(c,.6),.3))
def floppy(m,x,y,P_,z=0,led=GREEN):
    pl(m,x,y,12,5,M_(P_['hi']),.5,.4,z);m.pic(x+1.2,y+2.6,9.6,.9,z+.42,DRK);bx(m,x+4.7,y+1.5,z+.3,x+7.3,y+3,z+.9,SIL,.2);m.pic(x+1.3,y+.9,1.2,.7,z+.42,g_(led,1.3))
def coin(m,x,y,P_,z=0):
    """Монетоприёмник: щель светится."""
    pl(m,x,y,8,11,SIL,.9,.5,z);pl(m,x+.9,y+4.6,6.2,5.5,GLS,.5,.2,z+.45);m.pic(x+3.5,y+5.6,1,3.5,z+.68,g_((255,196,84),1.6));pl(m,x+1.4,y+1,5.2,2.6,BLK,.4,.15,z+.45)
def sticker(m,x,y,c,z=.05):m.pic(x,y,5,3,z,WHT);m.pic(x+1,y+1,1,1,z+.1,mat(c));m.pic(x+2,y+1,2,1,z+.1,mat((150,150,156)))
def band(m,x0,z0,x1,z1,y,h=.9,mt=None):bx(m,x0-.35,y,z0-.35,x1+.35,y+h,z1+.35,mt or SIL,.3)
def lamps(m,x0,y,x1,n,cs,r=.85,z=0,em=1.3):
    for i in range(n):m.disc(x0+(x1-x0)*i/max(1,n-1),y,[(r,z-.05),(r*.9,z+.5),(r*.5,z+.8)],g_(cs[i%len(cs)],em),8)
FACE={'cat':["..........","..#....#..","..#....#..","p...##...p",".........."],'bear':["..........","..#....#..","....##....","...#..#...",".........."],'chick':["..........","..#....#..","....oo....","p...oo...p",".........."],'frog':["..........",".##....##.",".##....##.","p........p","..######.."],'bun':["..........","..#....#..","....pp....","p...#....p",".........."],'peng':["..........","..#....#..","....oo....","p........p",".........."]}
PL={'cat':((168,200,240),'cat'),'cat2':((252,240,222),'cat'),'cat3':((198,176,240),'cat'),'chick':((252,216,104),'chick'),'capy':((196,146,102),'bear'),'bun':((250,200,214),'bun'),'frog':((156,220,164),'frog'),'peng':((112,146,196),'peng'),'star':((255,206,72),'cat')}
def plush(m,x,y,z,s,k,yaw=0,rx=0,rz=0):
    c,f=PL[k];mt=M_(c,.25,0,.4);e=M_(tone(c,.86),.25,0,.4);w=M_(lit(c,.55),.25,0,.4)
    with m.at(T(x,y,z)@rot(yaw,'y')@rot(rx,'x')@rot(rz,'z')@S_(s)):
        bx(m,-2.6,0,-2,2.6,3.6,2,mt,1);pl(m,-1.5,.7,3,2.2,w,.6,.25,2);bx(m,-3.8,2.8,-2.9,3.8,8.8,2.9,mt,1.3)
        im=Image.new('RGBA',(10,5),(0,0,0,0));rows(im,FACE[f],0,0,{'#':(52,40,56),'p':(244,140,160),'o':(246,150,60)});pict(m,-3.2,3.7,6.4,3.4,2.95,im,'f'+f,0,.2)
        for q in(-1,1):
            if f=='bun':bx(m,q*1.9-.8,8.4,-.7,q*1.9+.8,13,.7,mt,.5)
            elif f in('bear','peng','frog'):ball(m,q*2.6,8.7,0,1.3,1.3,1,e if f=='bear' else mt,8,4)
            elif f=='cat':
                for a in(-.8,.8):pass
                m.loft([]) if False else None
                p=[(q*3.6,8,-.9),(q*1,8.4,-.9),(q*2.9,10.8,-.3)];r=[(a,b,.9 if i<2 else .3) for i,(a,b,_) in enumerate(p)];m.tri(*p,mt);m.tri(*r,mt)
                for i in range(3):j=(i+1)%3;m.quad(p[i],p[j],r[j],r[i],mt)
            bx(m,q*3-1,.8,.6,q*3+1,3,2.8,mt,.6);bx(m,q*1.7-1.1,-.3,.9,q*1.7+1.1,1.6,3.3,mt,.6)
def render(parts,W,H,eye,at,zoom,bg,spp,sun=(-.5,.8,1.),sunk=.98,sunr=.12,sky=(.60,.64,.73),flo=None,fade=.0022,fy=0,den=3):
    A=[]
    for me,Mx in parts:
        n=len(me.t);a=np.zeros(n,TRI);R,t=Mx[:3,:3],Mx[:3,3];p=np.array([q[:3] for q in me.t])@R.T+t;a['a']=p[:,0];a['e1']=p[:,1]-p[:,0];a['e2']=p[:,2]-p[:,0];q=np.cross(a['e1'],a['e2']);l=np.linalg.norm(q,axis=1,keepdims=True);a['n']=q/(l+1e-12);a['uv']=[q[4] for q in me.t];a['m']=[q[3] for q in me.t];A.append(a[l[:,0]>1e-9])
    A=np.concatenate(A);c=Cam();e=np.array(eye,float);f=np.array(at,float)-e;f/=np.linalg.norm(f);r=np.cross(f,(0,1,0));r/=np.linalg.norm(r);u=np.cross(r,f);l=lambda q:list(map(float,q))
    c.eye[:]=l(e);c.f[:]=l(f);c.r[:]=l(r);c.u[:]=l(u);c.zoom=zoom;q=np.array(sun,float);c.sun[:]=l(q/np.linalg.norm(q));c.sunc[:]=[sunk,sunk*.95,sunk*.88];h=np.array(lin(bg));c.hor[:]=l(h);c.sky[:]=l(sky);c.flo[:]=l(h*.62 if flo is None else np.array(lin(flo)));c.sunr=sunr;c.fy=fy;c.spp=spp;c.fade=fade
    m=(CMat*len(MATS))(*[CMat(*q) for q in MATS]);x=(CTex*max(1,len(TEX)))(*[CTex(t.ctypes.data,t.shape[1],t.shape[0]) for t in TEX]);o=np.zeros((H,W,3),np.float32)
    L2.render(A.ctypes.data_as(C.c_void_p),len(A),m,x,C.byref(c),W,H,o.ctypes.data_as(C.c_void_p));o=np.where(o>.8,.8+(1-np.exp(-(o-.8)*1.6))*.2,o);o=(np.clip(o,0,1)**(1/2.2)*255+.5).astype(np.uint8);print('  полигонов',len(A),flush=True)
    if den:
        import cv2;o=cv2.fastNlMeansDenoisingColored(o,None,den,den,5,15)
    return Image.fromarray(o)
