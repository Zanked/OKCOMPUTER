import ctypes as C,numpy as np,math,sys
pass
from PIL import Image
L=C.CDLL(__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'vt.so'));F=C.c_float
class Obj(C.Structure):_fields_=[('nx',C.c_int),('ny',C.c_int),('nz',C.c_int),('g',C.c_void_p),('R',F*9),('T',F*3),('s',F),('tex',C.c_void_p),('tw',C.c_int),('th',C.c_int),('sx0',F),('sy0',F),('sx1',F),('sy1',F),('glow',F)]
class Cam(C.Structure):_fields_=[(n,F*3) for n in('eye','f','r','u')]+[('zoom',F)]+[(n,F*3) for n in('sun','sunc','sky','hor','flo')]+[('sunr',F),('fy',F),('spp',C.c_int),('fade',F)]
lin=lambda c:tuple((max(0,v)/255)**2.2 for v in c)
MATS=[(0,0,0,0,0,0)];MID={}
def mat(c,gl=.55,em=0):
    k=(tuple(int(round(max(0,min(255,v)))) for v in c),gl,em)
    if k not in MID:MID[k]=len(MATS);MATS.append((*lin(k[0]),gl,em,0))
    return MID[k]
SCR=len(MATS);MATS.append((0,0,0,-1,0,0))
def mix(a,b,t):return tuple(a[i]+(b[i]-a[i])*t for i in range(3))
W_=(255,255,255);lit=lambda c,t:mix(c,W_,t);tone=lambda c,k:tuple(v*k for v in c)
def inside(x,y,w,h,r):
    x+=.5;y+=.5
    if not(0<x<w and 0<y<h):return False
    dx=max(r-x,x-(w-r),0);dy=max(r-y,y-(h-r),0);return dx*dx+dy*dy<=r*r+.3
class Vox:
    def __init__(s):s.m={};s.scr=None
    def p(s,x,y,z,c,gl=.55,em=0):s.m[(x,y,z)]=c if isinstance(c,int) else mat(c,gl,em)
    def slab(s,x,y,w,h,r,z0,z1,c,front=1,back=1,gl=.55,shade=.05):
        """Скруглённая плитка; front/back — на сколько рядов утоплена кромка (ступенька)."""
        for z in range(z0,z1):
            i=max(front-(z1-1-z),back-(z-z0),0)
            for a in range(i,w-i):
                for b in range(i,h-i):
                    if inside(a-i,b-i,w-2*i,h-2*i,max(1,r-i)):
                        k=round((b/h-.5)*4)/4*2*shade;q=lit(c,k) if k>0 else tone(c,1+k);s.p(x+a,y+b,z,q,gl)
    def art(s,rows,x,y,z,pal,d=1,flip=False):
        """Рисунок из строк; верхняя строка — верх. z — слой, d — толщина (может быть отрицательной: вглубь)."""
        for j,r in enumerate(rows):
            for i,ch in enumerate(r):
                if ch in pal:
                    c=pal[ch];c=c if isinstance(c[0],(tuple,list)) else (c,)
                    for q in range(abs(d)):s.p(x+(len(r)-1-i if flip else i),y+len(rows)-1-j,z+(q if d>0 else -q),c[0],*(c[1:] or (.55,)))
    def screen(s,x0,y0,w,h,z):
        for a in range(w):
            for b in range(h):s.m[(x0+a,y0+b,z)]=SCR
        s.scr=(x0,y0,x0+w,y0+h)
class Scene:
    def __init__(s):s.o=[];s.keep=[]
    def add(s,v,M=np.eye(4),tex=None,glow=1.15,k=1.):
        """M — из координат фигуры (в вокселях) в мир."""
        ks=np.array(list(v.m));mn=ks.min(0);N=ks.max(0)-mn+1;g=np.zeros((N[2],N[1],N[0]),np.uint16)
        for (x,y,z),m in v.m.items():g[z-mn[2],y-mn[1],x-mn[0]]=m
        o=Obj();o.nx,o.ny,o.nz=map(int,N);o.g=g.ctypes.data;R=M[:3,:3];sc=np.linalg.norm(R[:,0]);Rn=R/sc
        o.R[:]=Rn.flatten().tolist();o.s=sc;o.T[:]=(R@mn+M[:3,3]).tolist();o.glow=glow;s.keep.append(g)
        if v.scr and tex is not None:
            t=np.ascontiguousarray((np.asarray(tex.convert('RGB'),np.float32)/255)**2.2);s.keep.append(t);o.tex=t.ctypes.data;o.th,o.tw=t.shape[:2]
            o.sx0,o.sy0,o.sx1,o.sy1=v.scr[0]-mn[0],v.scr[1]-mn[1],v.scr[2]-mn[0],v.scr[3]-mn[1]
        s.o.append(o)
    def render(s,W,H,eye,at,zoom,bg,spp=48,sun=(-.45,.95,.75),floor=0,fade=.0022,sunk=2.1):
        c=Cam();e=np.array(eye,float);f=np.array(at,float)-e;f/=np.linalg.norm(f);r=np.cross(f,(0,1,0));r/=np.linalg.norm(r);u=np.cross(r,f)
        l=lambda q:list(map(float,q));c.eye[:]=l(e);c.f[:]=l(f);c.r[:]=l(r);c.u[:]=l(u);c.zoom=zoom;q=np.array(sun,float);c.sun[:]=l(q/np.linalg.norm(q));c.sunc[:]=[sunk,sunk*.95,sunk*.88]
        h=np.array(lin(bg));c.hor[:]=l(h);c.sky[:]=[.80,.84,.92];c.flo[:]=l(h*.62);c.sunr=.16;c.fy=floor;c.spp=spp;c.fade=fade
        O=(Obj*len(s.o))(*s.o);M=np.array(MATS,np.float32);out=np.zeros((H,W,3),np.float32);L.render(O,len(s.o),M.ctypes.data_as(C.c_void_p),C.byref(c),W,H,out.ctypes.data_as(C.c_void_p))
        x=out*1.0;x=np.where(x>.8,.8+(1-np.exp(-(x-.8)*1.6))*.2,x)
        return Image.fromarray((np.clip(x,0,1)**(1/2.2)*255+.5).astype(np.uint8))
def T(x,y,z):m=np.eye(4);m[:3,3]=(x,y,z);return m
def S_(k):m=np.eye(4);m[:3,:3]*=k;return m
def rot(a,ax):
    a=math.radians(a);c,s=math.cos(a),math.sin(a);m=np.eye(4)
    if ax=='x':m[1:3,1:3]=[[c,-s],[s,c]]
    if ax=='y':m[0,0]=c;m[0,2]=s;m[2,0]=-s;m[2,2]=c
    if ax=='z':m[:2,:2]=[[c,-s],[s,c]]
    return m
# ------------------------------------------------------------------ цвета мода
PAL={"sakura":dict(body=(243,158,194),lid=(248,182,210),b1=(246,118,176),b2=(126,216,240),deep=(214,92,150)),
"sky":dict(body=(126,182,242),lid=(152,204,246),b1=(92,150,244),b2=(252,150,190),deep=(74,120,214)),
"honey":dict(body=(246,190,66),lid=(250,210,104),b1=(247,132,92),b2=(120,214,238),deep=(222,146,46)),
"cream":dict(body=(236,198,154),lid=(243,214,178),b1=(246,150,130),b2=(136,224,170),deep=(206,152,112))}
GL=(26,24,34);KEY=(255,250,248);GREEN=(104,204,122);RED=(240,104,104)
DIG={"1":(".#.","##.",".#.",".#.","###"),"2":("##.","..#",".#.","#..","###"),"4":("#.#","#.#","###","..#","..#"),"7":("###","..#",".#.",".#.",".#."),":":(".","#",".","#",".")}
def digits(v,s,x,y,z,c,flip):
    w=sum(len(DIG[k][0])+1 for k in s)-1;cx=0
    for ch in s:
        for j,r in enumerate(DIG[ch]):
            for i,q in enumerate(r):
                if q=='#':a=cx+i;v.p(x+(w-1-a if flip else a),y+4-j,z,c,.2,1.6)
        cx+=len(DIG[ch][0])+1
EAR=["..##....",".####...",".#####..","#######.","########","########","########"]
EARI=["........","..#.....","..##....","..###...",".#####..",".#####..",".#####.."]
def ears(v,xl,xr,y,z0,z1,P,c,zi):
    """Ушки: xl, xr — левые края; zi — где розовая серединка (слои)."""
    for z in range(z0,z1):
        v.art(EAR,xl,y,z,{'#':lit(c,.08)});v.art(EAR,xr,y,z,{'#':lit(c,.08)},flip=True)
    for z in zi:v.art(EARI,xl,y,z,{'#':P['b1']});v.art(EARI,xr,y,z,{'#':P['b1']},flip=True)
PAW=["..##..##..","..##..##..","##......##","##.####.##","..######..",".########.",".########.","..######.."]
# ---------------------------------------------------------------- 1. котораскладушка
W,Hb,Hl=30,42,40
def flip(col,screen=True):
    P=PAL[col];b=Vox();l=Vox();B,Ld=P['body'],P['lid']
    b.slab(0,0,W,Hb,8,0,6,B)
    # спинка: светлое пузико, дырочки динамика, защёлка батареи
    b.slab(6,5,18,24,8,-1,0,lit(B,.5),0,0)
    for x in range(12,18):b.p(x,32,-1,tone(B,.8))
    for x in(11,14,17):b.p(x,36,-1,P['deep']);b.p(x+1,36,-1,P['deep'])
    b.art(PAW,10,12,-2,{'#':P['b1']})
    # клавиатура на светлой вставке
    b.slab(2,2,W-4,Hb-5,6,5,6,lit(B,.45),0,0)
    for r in range(4):
        for c in range(3):
            k=lit(P['b2'],.25) if r==3 and c!=1 else KEY
            for z,q in((6,tone(k,.93)),(7,k)):b.slab(4+c*8,17-r*4-1,6,3,1 if z==6 else 1,z,z+1,q,0,0,shade=0)
    # лапка: подушечка — «ОК», пальчики — стрелки
    b.slab(10,21,10,7,3,6,8,P['b1'],0,0)
    b.p(12,26,7,lit(P['b1'],.7));b.p(13,26,7,lit(P['b1'],.7));b.p(12,25,7,lit(P['b1'],.7))
    for x,y in((5,25),(9,30),(17,30),(21,25)):b.slab(x,y,4,5 if y==30 else 4,2,6,8,P['b1'],0,0);b.p(x+1,y+3,7,lit(P['b1'],.6))
    b.slab(3,19,5,3,1,6,7,GREEN,0,0);b.slab(22,19,5,3,1,6,7,RED,0,0)
    # шарнир — валик
    R=3
    for y in range(-3,3):
        for z in range(-3,3):
            if (y+.5)**2+(z+.5)**2<=9.6:
                for x in range(7,23):l.p(x,Hb+y,6+z,P['b1'] if 9<=x<21 else P['deep'])
    y0=Hb
    l.slab(0,y0,W,Hl,9,1,6,Ld);ears(l,1,W-9,y0+Hl-4,2,5,P,Ld,(4,2))
    l.slab(2,y0+3,W-4,Hl-5,7,5,6,GL,0,0,gl=1,shade=0)
    if screen:l.screen(4,y0+5,22,28,5)
    for x in range(12,18):l.p(x,y0+35,5,(70,66,84),.3)
    # снаружи — мордочка: окошко с часами, нос, усы
    l.slab(4,y0+17,22,13,6,0,1,lit(Ld,.5),0,0);l.slab(5,y0+18,20,11,5,0,1,GL,0,0,gl=1,shade=0);digits(l,'12:47',7,y0+21,0,P['b2'],True)
    l.art(["###",".#."],14,y0+12,0,{'#':P['deep']});l.art(["#..#..#",".##.##."],12,y0+10,0,{'#':P['deep']})
    for x in(3,W-8):
        l.art(["#####"],x,y0+13,0,{'#':lit(Ld,.8)});l.art(["#####"],x,y0+10,0,{'#':lit(Ld,.8)})
    l.slab(3,y0+6,4,3,1,0,1,P['b1'],0,0);l.slab(W-7,y0+6,4,3,1,0,1,P['b1'],0,0)
    return b,l
def flipM(ang):return T(0,Hb,6)@rot(ang,'x')@T(0,-Hb,-6)      # 0 — разложен в линию, 180 — закрыт
# ---------------------------------------------------------------- 2. слайдер «Мороженое»
def slider(col):
    P=PAL[col];a=Vox();b=Vox();w,h=28,46;waf=(232,176,112)
    a.slab(0,0,w,h,6,0,4,waf)                                       # низ — вафля
    for (x,y,z) in list(a.m):
        if z in(0,3) or x in(0,w-1) or y in(0,h-1):
            if (x+y)%6==0 or (x-y)%6==0:a.p(x,y,z,(204,140,80))
            elif (x+y)%6==1:a.p(x,y,z,(246,200,140))
    a.slab(1,1,w-2,20,5,4,5,lit(waf,.35),0,0)
    for r in range(4):
        for c in range(3):
            k=lit(P['b1'],.15) if r==3 and c!=1 else KEY
            for z,q in((5,tone(k,.92)),(6,k)):a.slab(3+c*8,15-r*4,6,3,1,z,z+1,q,0,0,shade=0)
    # верх — глазурь с потёками, посередине слой сливок
    b.slab(0,0,w,h,6,5,6,(255,246,236),0,0);b.slab(2,2,w-4,h-4,5,4,5,lit(P['body'],.35),0,0)
    for x in(6,20):
        for y in range(4,h-4):b.p(x,y,3,P['deep'] if y%2 else P['b1']);b.p(x+1,y,3,P['b1'])
    b.art(PAW,9,h-13,3,{'#':P['b1']});b.slab(0,0,w,h,6,6,10,P['body'],1,0)
    for x,n in((3,2),(4,3),(5,2),(10,1),(11,2),(12,1),(18,3),(19,4),(20,3),(24,1)):
        for j in range(n):b.p(x,-1-j,7,P['body']);b.p(x,-1-j,8,P['body'])
    b.slab(2,3,w-4,h-5,5,9,10,GL,0,0,gl=1,shade=0);b.screen(3,14,22,28,9)
    for x in range(11,17):b.p(x,43,9,(70,66,84),.3)
    b.art(["#.#.#","#####",".###.","..#.."] if 0 else [".#.#.","#...#",".###.","#####"],11,7,10,{'#':P['b1']})
    for x in(4,20):b.slab(x,8,4,2,1,10,11,lit(P['b2'],.1),0,0)
    # посыпка на боках и сзади
    rnd=np.random.RandomState(4);cs=[P['b2'],P['b1'],(255,255,255),(255,214,90),(150,226,150)]
    for i in range(26):
        x,y=rnd.randint(3,w-4),rnd.randint(4,h-5);c=cs[i%5]
        a.p(x,y,-1,c);a.p(x+(i%2),y+1-(i%2),-1,c)
    a.slab(3,h-13,10,9,3,-1,0,(255,246,236),0,0);a.slab(5,h-11,6,5,2,-2,-1,GL,0,0,gl=1);a.p(7,h-8,-2,(120,190,255),1,.6)
    return a,b
# ---------------------------------------------------------------- 3. моноблок «Лапка»
def mono(col):
    P=PAL[col];v=Vox();w,h=28,44
    v.slab(0,0,w,h,7,0,6,P['body']);ears(v,1,w-9,h-3,1,5,P,P['body'],(4,1))
    v.slab(1,1,w-2,h-2,6,5,6,GL,0,0,gl=1,shade=0);v.screen(3,12,22,28,5)
    for x in range(11,17):v.p(x,41,5,(70,66,84),.3)
    v.art([".#.#.","#...#",".###.","#####","#####"],11,4,5,{'#':(P['b1'],.3,1.3)})
    for x in(4,5,6):v.p(x,6,5,(96,92,112),.3)
    v.art(["#.","##","#."],21,5,5,{'#':(96,92,112)})
    # сзади — камера-лапка: большой глазок и четыре пальчика
    y=22
    v.slab(3,y-2,22,20,7,-1,0,lit(P['body'],.5),0,0)
    v.slab(8,y,12,9,4,-3,-1,P['b1'],0,1);v.slab(11,y+2,6,5,2,-3,-2,GL,0,0,gl=1,shade=0);v.p(12,y+5,-3,(150,210,255),1,.8);v.p(13,y+5,-3,(90,120,190),1)
    for i,(x,q) in enumerate(((4,y+7),(9,y+11),(15,y+11),(20,y+7))):v.slab(x,q,4,5,2,-3,-1,P['b1'] if i!=2 else (255,244,190),0,0)
    # хвостик-петля для брелока
    pts=[(w+i,5) for i in range(4)]+[(w+5,6),(w+6,7),(w+7,8),(w+7,9),(w+8,10),(w+8,11),(w+8,12),(w+7,13),(w+7,14),(w+6,15),(w+5,16),(w+5,17),(w+6,18)]
    for i,(x,y) in enumerate(pts):
        for dx in(0,1):
            for dy in(0,1):
                for z in(2,3):v.p(x+dx,y+dy,z,P['deep'] if i>=len(pts)-2 else P['body'])
    # кнопки сбоку
    for q in(26,27,28,29,32,33):v.p(-1,q,2,P['b1']);v.p(-1,q,3,P['b1'])
    return v
S='/tmp/jw/s/'
def scr(n):return Image.open(S+n+'.png').convert('RGB')
def home():
    im=Image.open('/tmp/jw/ic/i13_ic_phone.jpg').convert('RGB');return im.crop((471,109,810,547)).resize((372,480),Image.LANCZOS)
