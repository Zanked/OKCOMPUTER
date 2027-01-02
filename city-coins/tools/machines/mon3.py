"""Деньги 3: банкомат-стойка с наклонным экраном и автомат с витриной. Единица 1/32 блока, лицо +z. Рисунок плоский, объём — только там, где он виден."""
import sys;sys.path[:0]=['/home/claude/notes/g34','/home/claude/notes/g35','/home/claude/notes/g34/hole']
import veh
from veh import *
import game
W_=(250,245,234);INK_=(62,58,74);DK_=(50,52,66);GL_=(74,80,100)
CO5=['cream','honey','sky','sakura','mint']
ATMC=dict(cream=((238,226,200),(206,112,92)),honey=((236,190,110),(196,112,64)),sky=((142,182,214),(74,120,170)),sakura=((234,170,178),(190,84,100)),mint=((152,206,186),(78,150,132)))
VENC=dict(cream=((238,226,200),(206,112,92)),honey=((236,190,110),(196,112,64)),sky=((142,182,214),(74,120,170)),sakura=((214,106,98),(150,62,62)),mint=((152,206,186),(78,150,132)))
LEAN=math.degrees(math.atan2(6.4,19.))
P0=(9.,30.6);P1=(6.6,41.5);P2=(.2,60.5)                                          # низ панели, сгиб, верх экрана: (глубина, высота)
def on(a,b,x0,t0,x1,t1,d=.0):
    """Прямоугольник на наклонной плоскости между точками профиля a и b: t — путь вдоль неё, d — над ней."""
    L=math.hypot(b[0]-a[0],b[1]-a[1]);uz,uy=(b[0]-a[0])/L,(b[1]-a[1])/L;f=lambda x,t:(x,a[1]+uy*t-uz*d,a[0]+uz*t+uy*d);return [f(x0,t0),f(x1,t0),f(x1,t1),f(x0,t1)]
def slab(m,a,b,x0,t0,x1,t1,d,M,front=None):
    """Плитка, выступающая над наклонной плоскостью: лицо и четыре торца."""
    o=on(a,b,x0,t0,x1,t1,0.);p=on(a,b,x0,t0,x1,t1,d)
    for i in range(4):j=(i+1)%4;m.quad(o[i],o[j],p[j],p[i],M)
    if front is None:m.quad(*p,M)
    else:paint(m,p,front)
def coin_im(w=20,c=(246,202,104),bg=None):
    """Знак банка: восьмигранная монета с листком."""
    im=Image.new('RGBA',(w,w),(0,0,0,0));d=ImageDraw.Draw(im);k=round(w*.3);e=w-1;o=[(k,0),(e-k,0),(e,k),(e,e-k),(e-k,e),(k,e),(0,e-k),(0,k)];d.polygon(o,fill=FL(c),outline=FL(tn(c,.76)))
    d.line((*o[0],*o[1]),fill=FL(lit(c,.6)));d.line((*o[7],*o[0]),fill=FL(lit(c,.6)));d.line((*o[6],*o[7]),fill=FL(lit(c,.4)))
    s=w/20;D=tn(c,.62)
    d.polygon([(6*s,13*s),(6*s,9*s),(9*s,6*s),(13.4*s,5.6*s),(13*s,10*s),(10*s,13*s)],fill=FL(D));d.line((5*s,14.4*s,10.6*s,8.6*s),fill=FL(lit(c,.35)),width=max(1,round(s)));return im
def scr_blank():return Image.new('RGBA',(8,6),FL((250,243,224)))
def atm(k='sky',scr=None):
    c,a=ATMC[k];m=M2();B=E_(c);X=14.;box(m,-15,0,-13,15,1.8,10.6,E_(tn(c,.62)))
    PR=[(-12,1.8),(9,1.8),P0,P1,P2,(-2.6,62.6),(-12,62.6)];ZB=Z_(c)
    n=len(PR)
    for i in range(1,n-1):                                                       # корпус одной лентой: перед, панель, экран, кромка, верх
        p,q=PR[i],PR[i+1]
        if i in(1,2,3):continue
        m.quad((-X,p[1],p[0]),(X,p[1],p[0]),(X,q[1],q[0]),(-X,q[1],q[0]),B)
    # лицо тумбы: дверца с замком и решёткой
    q=Pt(56,58,c);q.edge(0,0,55,57,c);q.groove(5,5,49,51);q.R(44,25,46,29,(206,212,222));q.R(45,27,45,28,DK_)
    for y in range(3):q.R(12,40+y*3,36,40+y*3,tn(c,.66));q.R(12,41+y*3,36,41+y*3,lit(c,.45))
    paint(m,[(-X,1.8,9),(X,1.8,9),(X,P0[1],9),(-X,P0[1],9)],q.im)
    # панель: клавиши слева, щель купюр и щель карты справа
    q=Pt(56,22,c,2);q.edge(0,-1,55,22,c);x0,y0=3,1;q.R(x0-1,y0-1,x0+16,y0+20,tn(c,.72));q.R(x0,y0,x0+15,y0+19,DK_)
    for r in range(4):
        for i in range(3):
            u=((216,96,84),(240,196,96),(112,184,124))[i] if r==3 else (246,242,232);X_,Y_=x0+1+i*5,y0+1+r*5-(r>0)*0;q.R(X_,Y_,X_+3,Y_+3,u);q.R(X_,Y_+3,X_+3,Y_+3,tn(u,.72));q.R(X_,Y_,X_+3,Y_,lit(u,.5))
    q.R(28,13,51,19,tn(c,.72));q.R(28,12,51,18,(214,218,226));q.R(28,12,51,12,(240,243,248));q.R(30,15,46,16,(34,34,44));q.R(48,14,49,16,(120,214,140))
    L=math.hypot(P1[0]-P0[0],P1[1]-P0[1]);paint(m,on(P0,P1,-X,0,X,L),q.im)
    q=Pt(52,11,(206,212,222));q.edge(0,0,51,10,(206,212,222));q.R(3,3,48,7,(34,34,44));q.R(3,3,48,3,(18,18,26));q.R(3,8,48,8,(238,242,248));slab(m,P0,P1,-1.2,5.9,12.4,10.6,1.0,E_((178,186,200)),q.im)
    # экран в тёмной рамке
    LS=math.hypot(P2[0]-P1[0],P2[1]-P1[1]);q=Pt(56,40,c,3);q.edge(0,0,55,41,c);F_=(48,46,58);d=q.d
    d.polygon([(5,1),(50,1),(52,3),(52,36),(50,38),(5,38),(3,36),(3,3)],fill=FL(F_));d.line((5,1,50,1),fill=FL((30,28,38)));d.line((5,38,50,38),fill=FL((92,92,110)));d.line((5,39,50,39),fill=FL(lit(c,.5)));paint(m,on(P1,P2,-X,0,X,LS),q.im)
    scr=scr or scr_blank();m.quad(*on(P1,P2,-10.4,2.3,10.4,17.9,.12),mat(WH,.3,0,.3,1.02,texture(scr)),UV)
    # полочка: скошенные углы
    o=[(-15,9),(-15,13),(-12.6,15.6),(12.6,15.6),(15,13),(15,9)];y0,y1=28.4,30.4
    for i in range(5):(x,z),(u,w)=o[i],o[i+1];m.quad((x,y0,z),(u,y0,w),(u,y1,w),(x,y1,z),B)
    m.cap([(x,y1,z) for x,z in o],E_(lit(c,.18)));m.cap([(x,y0,z) for x,z in o],ZB)
    # бока одним рисунком: кант по краю, лист-монета, решётка
    w,h=48,126;ar=Image.new('L',(w,h),0);Q=[((z+12)*2,(62.6-y)*2) for z,y in PR];ImageDraw.Draw(ar).polygon(Q,fill=255);mk=np.asarray(ar)>0;e1=nd.binary_erosion(mk,iterations=5);e2=nd.binary_erosion(e1);e3=nd.binary_erosion(e2)
    q=Pt(w,h,c,5);A_=np.asarray(q.im).copy();A_[e1&~e2]=FL(tn(c,.76));A_[e2&~e3]=FL(lit(c,.5));im=Image.fromarray(A_);d=ImageDraw.Draw(im)
    for y in range(5):d.line((12,96+y*3,32,96+y*3),fill=FL(tn(c,.62)));d.line((12,97+y*3,32,97+y*3),fill=FL(lit(c,.4)))
    uv=lambda z,y:((z+12)/24,(62.6-y)/63)
    T_=mat(WH,.21,0,.3,0,texture(im))
    for s in(-1,1):
        V=[(s*X,y,z) for z,y in PR];U_=[uv(z,y) for z,y in PR]
        for i,j,e,f in((0,1,2,6),(2,3,4,6),(4,5,6,6)):
            I=[i,j,e,f];I=I if s<0 else [I[1],I[0],I[3],I[2]] if e!=f else [I[1],I[0],I[2],I[2]]
            m.quad(*[V[v] for v in I],T_,tuple(x for v in I for x in U_[v]))
    q=Pt(56,122,c,4);q.groove(4,4,50,116);q.R(10,30,45,62,tn(c,.93))
    for i in range(8):q.R(13,34+i*3,42,34+i*3,tn(c,.62));q.R(13,35+i*3,42,35+i*3,lit(c,.4))
    paint(m,[(X,1.8,-12),(-X,1.8,-12),(-X,62.6,-12),(X,62.6,-12)],q.im);return m
# ---------------------------------------------------------------- автомат
BAG=[(224,96,88),(240,168,84),(136,186,104),(104,156,212),(112,196,184),(166,126,200),(244,208,104),(226,132,96)]
BOT=[(104,156,212),(224,104,96),(140,190,110),(206,220,232),(166,126,200),(240,168,84),(92,140,204),(150,196,104)]
COLX=(-15.8,-9.1,-2.4,4.3);SH=(13.,24.,35.,46.);WX0,WX1,WY_0,WY_1=-19.5,8.,13.,56.5
def bag_im(c,k):
    """Пакетик: фольга с заломами и крупный кружок или квадрат — без надписей."""
    q=Pt(12,14,c);q.R(0,0,0,13,lit(c,.4));q.R(11,0,11,13,tn(c,.78));q.R(1,12,10,12,tn(c,.84));q.R(2,0,2,2,lit(c,.3));q.R(8,0,8,1,tn(c,.86));w=(255,250,238);d=q.d
    if k%4==0:d.ellipse((3,4,8,9),fill=FL(w));q.R(5,6,6,7,c)
    elif k%4==1:q.R(3,4,8,9,w);q.R(4,7,7,8,tn(c,.9))
    elif k%4==2:d.polygon([(5,3),(9,7),(6,10),(2,6)],fill=FL(w))
    else:q.R(2,5,9,6,w);q.R(2,8,9,8,w)
    return q.im
def bag(m,x,y,i):
    c=BAG[i];z0,z1=3.2,7.4;P=paint;P(m,[(x-2.6,y,z1),(x+2.6,y,z1),(x+2.4,y+6.4,z1-.2),(x-2.4,y+6.4,z1-.2)],bag_im(c,i));S=E_(tn(c,.86));T_=E_(lit(c,.25))
    m.quad((x-2.4,y+6.4,z1-.2),(x+2.4,y+6.4,z1-.2),(x+2.5,y+8.2,5.2),(x-2.5,y+8.2,5.2),T_)
    m.quad((x+2.6,y,z1),(x+2.6,y,z0),(x+2.5,y+8.2,5.2),(x+2.4,y+6.4,z1-.2),S);m.quad((x-2.6,y,z0),(x-2.6,y,z1),(x-2.4,y+6.4,z1-.2),(x-2.5,y+8.2,5.2),S)
def bot(m,x,y,i):
    """Бутылочка: три грани спереди, плечи, светлая этикетка лентой, тёмная крышка."""
    c=BOT[i];w=(255,250,238);r=2.35;F=[(-r,4.),(-1.2,6.9),(1.2,6.9),(r,4.)];y1,y2,y3=y+5.4,y+6.9,y+8.6;N_=[(-1.0,4.6),(-.6,5.9),(.6,5.9),(1.0,4.6)]
    q=Pt(14,11,c);q.R(0,3,13,7,w);q.R(0,8,13,8,tn(c,.8));q.R(0,10,13,10,tn(c,.74));d=q.d
    if i%4==0:d.ellipse((5,3,8,6),fill=FL(c))
    elif i%4==1:d.polygon([(5,6),(7,4),(9,6)],fill=FL(c));q.R(6,6,8,6,c)
    elif i%4==2:q.R(5,4,8,4,c);q.R(5,6,8,6,c)
    else:q.R(6,4,7,6,c);q.R(5,5,8,5,c)
    im=q.im;T_=mat(WH,.21,0,.3,0,texture(im));u=(0,.27,.73,1)
    for j in range(3):
        a,b=F[j],F[j+1];p,s=N_[j],N_[j+1];m.quad((x+a[0],y,a[1]),(x+b[0],y,b[1]),(x+b[0],y1,b[1]),(x+a[0],y1,a[1]),T_,(u[j],1,u[j+1],1,u[j+1],0,u[j],0))
        m.quad((x+a[0],y1,a[1]),(x+b[0],y1,b[1]),(x+s[0],y2,s[1]),(x+p[0],y2,p[1]),Z_(lit(c,.22)));m.quad((x+p[0],y2,p[1]),(x+s[0],y2,s[1]),(x+s[0],y3,s[1]),(x+p[0],y3,p[1]),Z_((70,74,90)))
    m.quad(*[(x+a,y3,z) for a,z in N_],Z_((110,116,134)))
GLY='0123456789$.x-+!¢VXD'
def glyphs():
    """Знаки для ценников и экранчика; порядок GLY — тот же, что в игре (client/mesh/Signs)."""
    a='### #.# #.# #.# ###|.#. ##. .#. .#. ###|##. ..# .#. #.. ###|##. ..# .#. ..# ##.|#.# #.# ### ..# ..#|### #.. ##. ..# ##.|.## #.. ### #.# ###|### ..# .#. .#. .#.|### #.# ### #.# ###|### #.# ### ..# ##.|.#. ### #.. ### ..# ### .#.|. . . . #|... #.# .#. #.# ...|... ... ### ... ...|... .#. ### .#. ...|# # # . #|.#. ### #.. #.. #.. ### .#.|........# .......## #.....##. ##...##.. .##.##... ..###.... ...#.....|##...## ###.### .#####. ..###.. .#####. ###.### ##...##|######### .#######. ..#####.. ...###... ....#....'
    return {c:g.split() for c,g in zip(GLY,a.split('|'))}
def coil_im():
    """Пружины полки: по дужке перед каждым товаром."""
    w=int((WX1-WX0)*2);im=Image.new('RGBA',(w,6),(0,0,0,0));a,b=FL((206,212,224)),FL((150,158,176))
    for x in COLX:
        X=int(round((x-WX0)*2))
        for i in range(-3,3):im.putpixel((X+i,0),a)
        for u in(-5,4):im.putpixel((X+u+(1 if u<0 else -1),1),a if u<0 else b);[im.putpixel((X+u,y),a if u<0 else b) for y in range(2,6)]
    return im
def vend(k='sky'):
    c,a=VENC[k];m=M2();B=E_(c);X,Z1,ZB=23.,12.,-14.;Y0_,Y1_=4.,62.;K=(56,58,72);D=E_(K)
    box(m,-22,2.4,-13,22,Y0_,11,E_(tn(K,.85)))
    for s in(-1,1):box(m,min(s*21,s*15),0,-12,max(s*21,s*15),2.4,10,E_(tn(K,.7)))
    # корпус со срезанными рёбрами
    q=2.5;pl=[(X-q,Z1),(X,Z1-q),(X,ZB),(-X,ZB),(-X,Z1-q),(-X+q,Z1)];CH=Z_(lit(c,.16))
    for i in(0,4):(x,z),(u,w)=pl[i],pl[i+1];m.quad((x,Y0_,z),(u,Y0_,w),(u,Y1_-1.5,w),(x,Y1_-1.5,z),CH)
    top=[(X-q-1,Z1-1.6),(X-1.6,Z1-q-1),(X-1.6,ZB),(-X+1.6,ZB),(-X+1.6,Z1-q-1),(-X+q+1,Z1-1.6)]
    for i in range(6):
        if i==2:continue
        (x,z),(u,w),(e,g),(f,h)=pl[i],pl[(i+1)%6],top[(i+1)%6],top[i];m.quad((x,Y1_-1.5,z),(u,Y1_-1.5,w),(e,Y1_,g),(f,Y1_,h),Z_(lit(c,.3)))
    m.cap([(x,Y1_,z) for x,z in top],E_(lit(c,.12)));m.quad((-X,Y0_,Z1-q),(X,Y0_,Z1-q),(X,Y0_,ZB),(-X,Y0_,ZB),D)
    # бок: полоса и большая бутылочка силуэтом
    w,h=int((Z1-q-ZB)*2),int((Y1_-1.5-Y0_)*2);p=Pt(w,h,c,6);d=p.d;L=lit(c,.45)
    d.polygon([(0,74),(w,52),(w,62),(0,84)],fill=FL(mix(c,W_,.55)));d.polygon([(0,88),(w,66),(w,69),(0,91)],fill=FL(mix(c,W_,.55)))
    d.polygon([(16,30),(20,24),(20,17),(28,17),(28,24),(32,30),(32,58),(30,60),(18,60),(16,58)],fill=FL(W_));d.rectangle((19,12,29,16),fill=FL(a));d.rectangle((16,36,32,50),fill=FL(a));d.ellipse((20,39,28,47),fill=FL(W_));d.line((18,31,18,34),fill=FL(tn(W_,.86)));p.edge(0,-1,w-1,h-1,c)
    for y in range(4):p.R(10,98+y*3,w-11,98+y*3,tn(c,.62));p.R(10,99+y*3,w-11,99+y*3,lit(c,.4))
    for s in(-1,1):
        im=p.im if s<0 else p.im.transpose(0);v=[(s*X,Y0_,ZB),(s*X,Y0_,Z1-q),(s*X,Y1_-1.5,Z1-q),(s*X,Y1_-1.5,ZB)];paint(m,v if s<0 else [v[1],v[0],v[3],v[2]],im)
    p=Pt(int(X*4),int((Y1_-1.5-Y0_)*2),c,7);p.groove(5,5,85,108);p.R(14,20,77,60,tn(c,.92))
    for i in range(11):p.R(18,24+i*3,73,24+i*3,tn(c,.6));p.R(18,25+i*3,73,25+i*3,lit(c,.4))
    paint(m,[(X,Y0_,ZB),(-X,Y0_,ZB),(-X,Y1_-1.5,ZB),(X,Y1_-1.5,ZB)],p.im);m.quad((X,Y1_-1.5,ZB),(-X,Y1_-1.5,ZB),(-X+1.6,Y1_,ZB),(X-1.6,Y1_,ZB),Z_(lit(c,.3)))   # по скосу крыши, без уголков наружу
    # лицо одной гранью: окно и лоток вырезаны
    xa,xb=-X+q,X-q;w,h=int(round((xb-xa)*2)),int(round((Y1_-1.5-Y0_)*2));GX=lambda x:int(round((x-xa)*2));GY=lambda y:int(round((Y1_-1.5-y)*2));p=Pt(w,h,c,3);d=p.d;p.edge(-1,0,w,h-1,c)
    x0,x1,y0,y1=GX(WX0),GX(WX1),GY(WY_1),GY(WY_0);d.polygon([(x0-1,y0-3),(x1,y0-3),(x1+2,y0-1),(x1+2,y1),(x1,y1+2),(x0-1,y1+2),(x0-3,y1),(x0-3,y0-1)],fill=FL(K));d.line((x0-1,y1+3,x1,y1+3),fill=FL(lit(c,.5)));d.line((x0-1,y0-3,x1,y0-3),fill=FL(tn(K,.7)))
    TX0,TX1,TY0,TY1=11.5,19.5,7.,17.;u0,u1,v0,v1=GX(TX0),GX(TX1),GY(TY1),GY(TY0);d.rectangle((u0-2,v0-2,u1+1,v1+1),fill=FL(K));d.line((u0-2,v1+2,u1+1,v1+2),fill=FL(lit(c,.5)));d.rectangle((x0,y0,x1-1,y1-1),fill=(0,0,0,0));d.rectangle((u0,v0,u1-1,v1-1),fill=(0,0,0,0))
    paint(m,[(xa,Y0_,Z1),(xb,Y0_,Z1),(xb,Y1_-1.5,Z1),(xa,Y1_-1.5,Z1)],p.im)
    # лоток
    I=Z_((38,38,50));I2=Z_((66,68,84));z=5.
    m.quad((TX0,TY0,z),(TX1,TY0,z),(TX1,TY1,z),(TX0,TY1,z),I);m.quad((TX0,TY0,Z1),(TX1,TY0,Z1),(TX1,TY0,z),(TX0,TY0,z),I2);m.quad((TX0,TY0,Z1),(TX0,TY0,z),(TX0,TY1,z),(TX0,TY1,Z1),Z_((52,54,68)));m.quad((TX1,TY0,z),(TX1,TY0,Z1),(TX1,TY1,Z1),(TX1,TY1,z),Z_((52,54,68)));m.quad((TX0,TY1,z),(TX1,TY1,z),(TX1,TY1,Z1),(TX0,TY1,Z1),I)
    p=Pt(16,9,(176,196,212));p.edge(0,0,15,8,(176,196,212));p.R(2,2,3,5,(226,238,246));p.R(5,7,10,7,(130,146,164));paint(m,[(TX0,TY1-4.6,11.2),(TX1,TY1-4.6,11.2),(TX1,TY1,10.6),(TX0,TY1,10.6)],p.im)
    # витрина
    z=-2.;BK=(82,90,112);p=Pt(55,87,BK);[p.R(x,0,x,86,tn(BK,.93)) for x in range(6,55,7)];p.R(0,0,54,3,(250,246,226));p.R(0,4,54,5,mix(BK,(255,250,226),.45));paint(m,[(WX0,WY_0,z),(WX1,WY_0,z),(WX1,WY_1,z),(WX0,WY_1,z)],p.im)
    S=Z_((104,112,134));m.quad((WX0,WY_0,Z1),(WX0,WY_0,z),(WX0,WY_1,z),(WX0,WY_1,Z1),S);m.quad((WX1,WY_0,z),(WX1,WY_0,Z1),(WX1,WY_1,Z1),(WX1,WY_1,z),S);m.quad((WX0,WY_1,z),(WX1,WY_1,z),(WX1,WY_1,Z1),(WX0,WY_1,Z1),Z_((236,234,220)))
    CI=coil_im();lip=Pt(55,3,(150,158,178));lip.R(0,0,54,0,(206,212,226));lip.R(0,2,54,2,(98,104,124))
    for x in COLX:X_=int((x-WX0)*2);lip.R(X_-3,1,X_+2,1,(255,214,120))
    for r,y in enumerate(SH):
        zf=8.6 if r else Z1;m.quad((WX0,y,zf),(WX1,y,zf),(WX1,y,z),(WX0,y,z),Z_((128,136,158)))
        if r:paint(m,[(WX0,y-1.5,8.6),(WX1,y-1.5,8.6),(WX1,y,8.6),(WX0,y,8.6)],lip.im)
        paint(m,[(WX0,y,8.3),(WX1,y,8.3),(WX1,y+3.,8.3),(WX0,y+3.,8.3)],CI)
        for i,x in enumerate(COLX):(bot if r<2 else bag)(m,x,y,(i+4*(r%2)))
    m.quad(*[(x,y,Z1-.5) for x,y in((WX0,WY_0),(WX1,WY_0),(WX1,WY_1),(WX0,WY_1))],GLASS,UV)
    # панель: экранчик со стрелкой, шесть кнопок, монетоприёмник, карта
    p=Pt(17,66,K);p.edge(0,0,16,65,K);p.R(2,3,14,19,(26,34,36));p.R(2,3,14,3,(16,20,22));g=(132,224,150)
    for i in range(3):p.R(6+i,10+i,10-i,10+i,g)                                                     # стрелка: ждёт, пока выберут
    for r in range(3):
        for i in range(2):X_,Y_=3+i*6,23+r*6;p.R(X_,Y_,X_+4,Y_+4,(214,218,228));p.R(X_,Y_,X_+4,Y_,(244,246,250));p.R(X_,Y_+4,X_+4,Y_+4,(142,148,166))
    p.R(3,43,13,47,(176,182,196));p.R(3,43,13,43,(222,226,236));p.R(4,45,12,45,(30,30,40));p.R(3,51,9,59,(176,182,196));p.R(3,51,9,51,(222,226,236));p.R(6,53,6,57,(30,30,40));p.R(11,52,13,54,(236,196,96));p.R(11,57,13,58,(226,104,92))
    P2=p.im.resize((34,132),0);d2=ImageDraw.Draw(P2);DG=glyphs()                                     # на клавишах: минус, плюс и сколько штук сразу
    for i,s in enumerate(('-','+','1','4','8','16')):
        w=sum(len(DG[ch][0])+1 for ch in s)-1;X_=6+i%2*12+5-(w+1)//2;Y_=46+i//2*12+(2 if s not in '-+' else 2)
        for ch in s:
            for b,row in enumerate(DG[ch]):
                for a_,v in enumerate(row):
                    if v=='#':d2.point((X_+a_,Y_+b),fill=FL((60,60,76)))
            X_+=len(DG[ch][0])+1
    x0,x1,y0,y1=11.4,19.8,22.4,55.4;z=Z1+.9;paint(m,[(x0,y0,z),(x1,y0,z),(x1,y1,z),(x0,y1,z)],P2)
    for a_,b_ in(((x0,y0),(x1,y0)),((x1,y0),(x1,y1)),((x1,y1),(x0,y1)),((x0,y1),(x0,y0))):m.quad((*a_,Z1),(*b_,Z1),(*b_,z),(*a_,z),D)
    return m
def flat(m):
    """Те же грани без запекания — для быстрого просмотра."""
    ex.mats();return m
def baked(f,ks):
    """Свет одинаков для всех расцветок: печём каждую, порядок граней совпадает."""
    o=[bake3(f(k).P['body']['q'],floor=-1e-3,rad=11.,rays=96) for k in ks];assert len({len(q) for q in o})==1;return o
