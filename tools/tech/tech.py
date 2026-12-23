"""Концепт: компьютер, телефон-раскладушка и фотоаппарат-лисичка в том же виде, что банкомат. Компьютер: единица = 1/32 блока."""
import sys;sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__)))
from cash4 import *
import colorsys
ex.ONE=True
RT=__import__('os').path.dirname(__import__('os').path.abspath(__file__))+'/../../'
G35={"1":(".#.","##.",".#.",".#.","###"),"2":("##.","..#",".#.","#..","###"),"3":("##.","..#",".#.","..#","##."),"4":("#.#","#.#","###","..#","..#"),"5":("###","#..","##.","..#","##."),"6":(".##","#..","###","#.#","###"),"7":("###","..#",".#.",".#.",".#."),"8":("###","#.#","###","#.#","###"),"9":("###","#.#","###","..#","##."),"0":("###","#.#","#.#","#.#","###"),"*":("...","#.#",".#.","#.#","..."),"#":("#.#","###","#.#","###","#.#"),":":(".","#",".","#",".")}
def gl(q,x,y,s,c,k=1):
    for ch in s:
        g=G35[ch]
        for j,r in enumerate(g):
            for i,v in enumerate(r):
                if v=='#':q.R(x+i*k,y+j*k,x+i*k+k-1,y+j*k+k-1,c)
        x+=(len(g[0])+1)*k
def oct8(x0,y0,w,h,r):return [(x0+r,y0),(x0+w-r,y0),(x0+w,y0+r),(x0+w,y0+h-r),(x0+w-r,y0+h),(x0+r,y0+h),(x0,y0+h-r),(x0,y0+r)]
def cut(im,r):
    """Срезает уголки картинки."""
    im=im.copy();w,h=im.size;a=np.asarray(im).copy();yy,xx=np.mgrid[0:h,0:w];k=np.minimum(xx,w-1-xx)+np.minimum(yy,h-1-yy);a[k<r-1.5]=0;return Image.fromarray(a,'RGBA')
def slab(m,x0,y0,w,h,z0,z1,r,mt,front=None,back=None):
    """Плитка со срезанными углами: лицо и спинка — картинки, бока гладкие."""
    o=oct8(x0,y0,w,h,r);m.loft([(o,z0),(o,z1)],mt,None,None)
    if front is not None:paint(m,((x0,y0,z1),(x0+w,y0,z1),(x0+w,y0+h,z1),(x0,y0+h,z1)),cut(front,r*front.width/w))
    if back is not None:paint(m,((x0+w,y0,z0),(x0,y0,z0),(x0,y0+h,z0),(x0+w,y0+h,z0)),cut(back,r*back.width/w))
def coin_on(im,x,y,s=1):
    """Золотая груша в кружке, 26x26 -> s."""
    pi=Image.new('RGBA',(26,26),(0,0,0,0));dp=ImageDraw.Draw(pi);dp.polygon([(8,1),(17,1),(24,8),(24,17),(17,24),(8,24),(1,17),(1,8)],fill=FL((246,202,96)),outline=FL((206,150,54)));dp.line((8,1,17,1),fill=FL((255,240,180)));dp.line((1,8,1,17),fill=FL((255,232,160)));dp.line((1,8,8,1),fill=FL((255,240,180)));pearc(dp,0,0);im.alpha_composite(pi,(x,y))
MID=lambda p:(248,240,220) if p!='cream' else (150,196,170)
# ---------------------------------------------------------------- компьютер
WALL=dict(cream='g_mint',honey='g_amber',sky='g_ice',rose='g_rose',mint='lagoon')
def osim(n):return Image.open(RT+f'src/main/resources/assets/retrotech/textures/gui/os/idle_{n}.png').convert('RGBA')
def comp_(p='mint',on=1):
    t=TH[p];b,ac=t['b'],t['a'];m=M2();B=E_(b);D=E_(t['d']);S=Ch();mid=MID(p);K=(46,38,36)
    # системный блок: эмалевый короб, рисованный перёд
    box(m,-12.4,0,-12.4,12.4,1.2,8.4,D);ZF=8
    q=Pt(48,12,mid);q.edge(0,0,47,11,mid);q.d.line((1,10,46,10),fill=FL(tone(mid,.86)))
    for i in range(3):q.R(3,3+i*2,14,3+i*2,tone(mid,.55));q.R(3,4+i*2,14,4+i*2,lit(mid,.5))
    q.metal(18,2,36,8,CHR,0);q.R(20,4,34,5,K);q.R(20,4,34,4,(24,18,18));q.R(25,7,29,7,tone(CHR,.6));q.R(33,7,34,7,(120,190,110))
    q.plate(39,2,44,7,BRS,0);q.R(41,4,42,5,ac)
    paint(m,((-12,1.2,ZF),(12,1.2,ZF),(12,7.2,ZF),(-12,7.2,ZF)),q.im)
    def sd(w,h,r):
        q=Pt(w,h,b,3);q.edge(0,0,w-1,h-1,b)
        for i in range(r):q.R(6,3+i*2,20,3+i*2,tone(b,.6));q.R(6,4+i*2,20,4+i*2,lit(b,.35))
        return q.im
    paint(m,((12,1.2,ZF),(12,1.2,-12),(12,7.2,-12),(12,7.2,ZF)),sd(40,12,3));paint(m,((-12,1.2,-12),(-12,1.2,ZF),(-12,7.2,ZF),(-12,7.2,-12)),sd(40,12,3).transpose(0))
    q=Pt(48,12,b,4);q.plate(4,2,16,8,CHR,0);[q.R(6+i*3,4,7+i*3,6,K) for i in range(3)];q.metal(22,3,28,8,CHR,0);q.R(24,5,26,6,K);[q.R(33+i*2,3,33+i*2,8,tone(b,.6)) for i in range(5)];paint(m,((12,1.2,-12),(-12,1.2,-12),(-12,7.2,-12),(12,7.2,-12)),q.im)
    m.quad((-12,7.2,ZF),(12,7.2,ZF),(12,7.2,-12),(-12,7.2,-12),B)
    # монитор: рамка со срезанными углами, сзади горбик
    box(m,-6,7.2,-7,6,8.4,3.4,S);y0,h_,zf=8.4,18.4,6.4;X=11.6;o=oct8(-X,y0,2*X,h_,2);m.loft([(o,-1),(o,zf)],B,None,None)
    o2=oct8(-7.6,y0+2,15.2,11.6,2);fl=tx(Image.new('RGBA',(2,2),FL(b)))
    for i in range(8):j=(i+1)%8;m.quad((*o2[i],-11),(*o2[j],-11),(*o[j],-1),(*o[i],-1),*((fl,UV) if i%2 else (B,)))
    q=Pt(30,23,b,5);q.groove(3,3,25,18)
    for i in range(5):q.R(7,6+i*2,22,6+i*2,tone(b,.58));q.R(7,7+i*2,22,7+i*2,lit(b,.35))
    paint(m,((7.6,y0+2,-11),(-7.6,y0+2,-11),(-7.6,y0+13.6,-11),(7.6,y0+13.6,-11)),cut(q.im,4))
    W_,H_=46,37;q=Pt(W_,H_,b,6);q.edge(0,0,W_-1,H_-1,b);q.d.polygon([(4,1),(W_-5,1),(W_-2,4),(W_-2,H_-5),(W_-5,H_-2),(4,H_-2),(1,H_-5),(1,4)],fill=FL(mid));q.d.line((4,1,W_-5,1),fill=FL(lit(mid,.5)));q.d.line((4,H_-2,W_-5,H_-2),fill=FL(tone(mid,.8)));sx,sy,sw,sh=3,3,40,27;q.R(sx-1,sy-1,sx+sw,sy+sh,tone(mid,.62));q.d.line((sx-1,sy+sh,sx+sw,sy+sh),fill=FL(lit(mid,.6)));q.d.rectangle((sx,sy,sx+sw-1,sy+sh-1),fill=(0,0,0,0))
    q.R(4,33,6,34,ac);q.edge(3,32,7,35,ac);[q.R(29+i*3,32,30+i*3,34,tone(mid,.66)) for i in range(3)];q.R(39,33,40,34,(120,200,110) if on else (120,110,96));u=2*X/W_;v=h_/H_
    q.R(18,32,26,34,BRS);q.edge(18,32,26,34,BRS)
    paint(m,((-X,y0,zf),(X,y0,zf),(X,y0+h_,zf),(-X,y0+h_,zf)),cut(q.im,4))
    a0,a1,c0,c1=-X+sx*u,-X+(sx+sw)*u,y0+h_-(sy+sh)*v,y0+h_-sy*v;g=.55;zz=5.2;R_=E_((74,62,56))
    A_=[(a0,c0),(a1,c0),(a1,c1),(a0,c1)];C_=[(a0+g,c0+g),(a1-g,c0+g),(a1-g,c1-g),(a0+g,c1-g)]
    for i in range(4):j=(i+1)%4;m.quad((*A_[i],zf),(*A_[j],zf),(*C_[j],zz),(*C_[i],zz),R_)
    im=osim(WALL[p]) if on else None
    if im is None:
        im=Image.new('RGBA',(40,27),FL((44,40,42)));d=ImageDraw.Draw(im)
        for i in range(12):d.line((4+i,3,1,6+i) if i<9 else (5+i,3,2,6+i),fill=FL((62,58,60)))
    img(m,a0+g,c0+g,a1-a0-2*g,c1-c0-2*g,zz,im,1.0 if on else 0)
    # клавиатура: клин, клавиши нарисованы
    kx0,kx1,z0,z1,h0,h1=-14.2,7.6,15.4,9.2,1.1,2.7;L=math.hypot(z0-z1,h1-h0);q=Pt(44,13,mid,7);q.edge(0,0,43,12,mid);q.R(1,1,42,11,(66,56,54))
    kc=lambda c:(q.R(c[0],c[1],c[2],c[3],c[4]),q.d.line((c[0],c[1],c[2],c[1]),fill=FL(lit(c[4],.5))),q.d.line((c[0],c[3],c[2],c[3]),fill=FL(tone(c[4],.7))))
    KY=(250,244,226)
    for r in range(3):
        for i in range(10):kc((2+i*4,2+r*3,4+i*4,3+r*3,ac if (r,i)==(0,0) else b if i==9 else KY))
    kc((2,11-0,8,11,b)) if 0 else None
    q.R(1,11,42,11,(66,56,54));[q.R(x,11,y,11,c) for x,y,c in((2,8,b),(10,32,KY),(34,40,b))]
    paint(m,((kx0,h0,z0),(kx1,h0,z0),(kx1,h1,z1),(kx0,h1,z1)),q.im);m.quad((kx0,0,z0),(kx1,0,z0),(kx1,h0,z0),(kx0,h0,z0),B)
    m.quad((kx1,0,z0),(kx1,0,z1),(kx1,h1,z1),(kx1,h0,z0),B);m.quad((kx0,0,z1),(kx0,0,z0),(kx0,h0,z0),(kx0,h1,z1),B);m.quad((kx1,0,z1),(kx0,0,z1),(kx0,h1,z1),(kx1,h1,z1),B)
    # коврик и мышка
    q=Pt(13,13,ac,8);q.edge(0,0,12,12,ac);q.d.rectangle((2,2,10,10),outline=FL(lit(ac,.25)));paint(m,((8.8,.25,15.4),(15.3,.25,15.4),(15.3,.25,8.9),(8.8,.25,8.9)),q.im)
    m.loft([(oct8(-1.5,-2.2,3,4.4,.7),0),(oct8(-1.5,-2.2,3,4.4,.7),1),(oct8(-1.1,-1.8,2.2,3.6,.5),1.6)],E_(mid),None,E_(lit(mid,.2))) if 0 else None
    with m.at(T(12,.25,12.4)@rot(-90,'x')):
        o=oct8(-1.5,-2.2,3,4.4,.8);m.loft([(o,0),(o,1.5)],E_(mid),None,E_(mid));im=Image.new('RGBA',(12,18),FL(lit(mid,.2)));d=ImageDraw.Draw(im);d.line((5,0,5,7),fill=FL(tone(mid,.6)));d.line((6,0,6,7),fill=FL(tone(mid,.75)));d.line((0,8,11,8),fill=FL(tone(mid,.7)));d.rectangle((5,2,6,4),fill=FL(ac))
        img(m,-1.5,-2.2,3,4.4,1.56,cut(im,4.6))
    m.quad((11.8,.3,10.2),(12.2,.3,10.2),(12.2,.3,8),(11.8,.3,8),E_((70,60,58)))
    return m
# ---------------------------------------------------------------- телефон
PW,PB,PL=40,66,58
def phim():
    raise NotImplementedError('экран телефона рисует игра')
def base_front(p):
    t=TH[p];b,ac,mid=t['b'],t['a'],MID(p);KY=(252,246,230);q=Pt(PW,PB,b,2);q.edge(0,0,PW-1,PB-1,b);q.R(3,6,36,58,(66,56,54));q.d.line((3,6,36,6),fill=FL((40,32,32)));q.d.rectangle((2,5,37,59),outline=FL(tone(b,.72)));q.d.line((2,59,37,59),fill=FL(lit(b,.4)))
    def key(x,y,w,h,c,s=None,k=None):
        q.R(x,y,x+w-1,y+h-1,c);q.d.line((x,y,x+w-1,y),fill=FL(lit(c,.5)));q.d.line((x,y+h-1,x+w-1,y+h-1),fill=FL(tone(c,.68)))
        if s:gl(q,x+(w-3)//2,y+(h-5)//2,s,k or (74,54,46))
    # верх: софт-клавиши, крестовина, трубки
    key(4,8,9,4,KY);key(27,8,9,4,KY);q.R(7,10,9,10,(120,96,80));q.R(30,10,32,10,(120,96,80))
    key(4,13,9,7,(104,172,104));key(27,13,9,7,(206,74,62))
    for ox,oy,rows in((7,14,("##.","#..","#..","#..","##.")),(29,15,(".###.","#####","#...#"))):
        for j,r in enumerate(rows):
            for i,v in enumerate(r):
                if v=='#':q.R(ox+i,oy+j,ox+i,oy+j,(255,250,236))
    q.metal(14,8,25,19,CHR,0);q.plate(17,11,22,16,BRS,0);q.R(19,13,20,14,(255,236,170))
    for x,y in((19,9),(20,9),(19,18),(20,18),(15,13),(15,14),(24,13),(24,14)):q.R(x,y,x,y,(110,100,96))
    for i,c in enumerate('123456789*0#'):key(4+i%3*11,22+i//3*9,10,8,KY,c)
    q.R(15,62,24,62,tone(b,.6));q.R(15,63,24,63,lit(b,.4));return q.im
def base_back(p):
    t=TH[p];b=t['b'];q=Pt(PW,PB,b,3);q.edge(0,0,PW-1,PB-1,b);q.groove(4,5,34,59);coin_on(q.im,7,14)
    for i in range(3):q.R(12,48+i*3,27,48+i*3,tone(b,.55));q.R(12,49+i*3,27,49+i*3,lit(b,.4))
    return q.im
def lid_in(p):
    t=TH[p];b=t['b'];K=(46,38,36);q=Pt(PW,PL,b,4);q.edge(0,0,PW-1,PL-1,b);q.d.rounded_rectangle((2,2,37,54),3,fill=FL(K));q.d.line((4,2,35,2),fill=FL((24,18,18)));q.d.line((4,54,35,54),fill=FL((92,78,72)));q.R(15,4,24,4,CHR);q.R(15,5,24,5,tone(CHR,.6));q.R(17,50,22,52,(110,96,88));q.R(18,51,21,51,K);return q.im
def lid_out(p,clock='12:47'):
    """Крышка снаружи; картинка в том виде, как её видно на закрытом телефоне: шарнир сверху."""
    t=TH[p];b=t['b'];q=Pt(PW,PL,b,5);q.edge(0,0,PW-1,PL-1,b);q.d.rectangle((3,4,36,27),fill=FL(tone(b,.66)));q.R(4,5,36,28,lit(b,.45));q.R(4,5,35,27,(46,38,36));q.d.line((4,5,35,5),fill=FL((24,18,18)))
    for i in range(6):q.R(22+i//2,6+i*2,24+i//2,7+i*2,(60,50,48)) if 0 else None
    x=5
    for ch in clock:gl(q,x,7,ch,(255,248,226),2 if ch!=':' else 2);x+=7 if ch!=':' else 3
    for i,c in enumerate(((232,110,120),(240,184,76),(120,190,110))):q.R(7+i*5,21,9+i*5,22,c)
    q.metal(3,30,36,31,CHR,0)
    if p:coin_on(q.im,7,31)
    return q.im
def phone(p='mint',ang=16):
    """ang — насколько крышка откинута назад от прямой линии; 180 — закрыт."""
    t=TH[p];b=t['b'];B=E_(lit(b,.06));m=M2();x0=-PW/2;hz=6.2
    slab(m,x0,0,PW,PB-1,0,6,3,B,base_front(p),base_back(p))
    with m.at(T(0,PB,hz)):
        o=[(math.cos(math.radians(30+60*i))*3.6,math.sin(math.radians(30+60*i))*3.6) for i in range(6)]
        with m.at(rot(90,'y')):
            m.loft([(o,-18),(o,-11)],Ch(),Ch(),None);m.loft([(o,-11),(o,11)],B,None,None);m.loft([(o,11),(o,18)],Ch(),None,Ch())
        with m.at((rot(-ang,'x') if ang!=180 else rot(180,'x'))@T(0,0,-hz)):
            slab(m,x0,1,PW,PL,1,6,3,B,lid_in(p),lid_out(p).transpose(Image.ROTATE_180))
            img(m,-14.5,8,29,41,6.06,phim(),1.0)
            with m.at(T(0,0,1)@rot(180,'y')):                                           # глазок камеры снаружи: восьмигранник
                with m.at(T(-10,23.6,0)):
                    o=oct8(-4,-4,8,8,2.4);m.loft([(o,0),(o,1.8)],Br(),None,None);im=Image.new('RGBA',(18,18),FL(BRS));d=ImageDraw.Draw(im);d.line((5,0,12,0),fill=FL(lit(BRS,.5)));d.ellipse((3,3,14,14),fill=FL((40,32,34)));d.ellipse((5,5,12,12),fill=FL((62,74,130)));d.rectangle((6,6,8,8),fill=FL((190,216,250)));d.rectangle((10,10,11,11),fill=FL((120,96,170)));img(m,-4,-4,8,8,1.8,cut(im,5.4))
    return m
# ---------------------------------------------------------------- фотоаппарат
ART=Image.open(RT+'tools/camera/fox_art.png').convert('RGB')
def blue(c):h,s,v=colorsys.rgb_to_hsv(*(k/255 for k in c));return .47<=h<=.64 and s>=.12 and v>=.3
def fox(im,dx=0,dy=0):
    """Рисунок лисички с нынешнего фотоаппарата, теплее на полтона."""
    for v in range(212,256):
        for u in range(15,60):
            c=ART.getpixel((u,v))
            if not blue(c) and not(18<=u<=22 and 244<=v<=252) and 0<=v-212+dy<im.height:im.putpixel((u+dx,v-212+dy),FL(c))
def lens_im():
    im=Image.new('RGBA',(22,22),FL(CHR));d=ImageDraw.Draw(im);d.line((6,0,15,0),fill=FL(lit(CHR,.6)));d.line((6,21,15,21),fill=FL(tone(CHR,.7)))
    for j in range(22):
        for i in range(22):
            c=ART.getpixel((28+i,225+j))
            if (i-10.5)**2+(j-10.5)**2<84:im.putpixel((i,j),FL(c if not blue(c) or (i-10.5)**2+(j-10.5)**2<40 else (60,50,52)))
    return im
def cam(p='mint'):
    t=TH[p];b,ac,mid=t['b'],t['a'],MID(p);m=M2();B=E_(b);S=Ch();W_,H_=64,44;Z0,Z1=-9,9
    def bands(q):
        q.edge(0,0,63,43,mid);q.R(0,0,63,8,b);q.d.line((0,0,63,0),fill=FL(lit(b,.5)));q.R(0,9,63,9,CHR);q.d.line((0,10,63,10),fill=FL(tone(mid,.72)));q.R(0,38,63,43,b);q.R(0,37,63,37,CHR);q.d.line((0,43,63,43),fill=FL(tone(b,.68)))
        for y in range(12,36):
            for x in range(1,63):
                if (x+y)%3==0 and (x-y)%3==0:q.im.putpixel((x,y),FL(tone(mid,.93)))
    q=Pt(64,44,mid,2);bands(q);fox(q.im);q.plate(57,2,61,6,BRS,0);q.R(58,3,60,5,(255,236,170));[q.R(57,30+i*2,61,30+i*2,tone(mid,.62)) for i in range(3)]
    r=Pt(64,44,mid,3);bands(r);r.metal(4,3,14,6,CHR,0);[r.R(47+i*2,3,47+i*2,6,tone(b,.6)) for i in range(5)]
    r.d.rounded_rectangle((5,11,42,36),2,fill=FL(tone(mid,.7)));r.d.rounded_rectangle((4,10,41,35),2,fill=FL((46,38,36)))
    r.metal(46,14,59,27,CHR,0);r.plate(50,18,55,23,BRS,0);r.R(52,20,53,21,(255,236,170))
    for x,y in((52,16),(53,16),(52,25),(53,25),(48,20),(48,21),(57,20),(57,21)):r.R(x,y,x,y,(100,90,88))
    for x,c in((46,(206,74,62)),(54,(104,172,104))):r.R(x,30,x+5,34,c);r.edge(x,30,x+5,34,c)
    slab(m,-32,0,64,44,Z0,Z1,4,B,q.im,r.im)
    # на экране — снимок
    with m.at(rot(180,'y')):
        ph=Image.new('RGBA',(29,20));
        for j in range(20):
            for i in range(29):ph.putpixel((i,j),(*ART.getpixel((81+i,225+j)),255))
        img(m,-26,11.2,32,20,9.06,ph,1.0)
    # ручка с рёбрами и монеткой, объектив
    g=Pt(14,42,b,5);g.edge(0,0,13,41,b)
    for i in range(6):g.R(2,18+i*3,11,18+i*3,tone(b,.66));g.R(2,19+i*3,11,19+i*3,lit(b,.4))
    g.im.alpha_composite(coin_a(0,(246,200,92),True).crop((0,0,26,26)).resize((13,13),0) if 0 else Image.new('RGBA',(1,1)),(0,0))
    d=g.d;d.polygon([(4,4),(9,4),(11,6),(11,11),(9,13),(4,13),(2,11),(2,6)],fill=FL((246,202,96)),outline=FL((206,150,54)));spr(d,4,5,PEARS,{'#':(170,104,28),'o':(100,140,56)})
    slab(m,-31,1,14,42,Z1,Z1+3.4,3,B,g.im)
    LX,LY=7,20;o=oct8(LX-15,LY-15,30,30,8.8);rib=Image.new('RGBA',(12,8))
    for i in range(12):
        for j in range(8):rib.putpixel((i,j),FL(tone(CHR,.74) if i%3==0 else lit(CHR,.4) if i%3==1 else CHR))
    TX=lm.mat(WH,.3,0,.3,0,texture(rib))
    for i in range(8):a,c=o[i],o[(i+1)%8];m.quad((*a,Z1),(*c,Z1),(*c,Z1+7),(*a,Z1+7),TX,(0,1,1,1,1,0,0,0))
    f=Pt(30,30,b,6);f.d.ellipse((2,2,27,27),outline=FL(lit(b,.45)));f.d.arc((2,2,27,27),0,170,fill=FL(tone(b,.7)))
    for a in range(8):k=a*math.pi/4;x,y=round(14.5+12.6*math.cos(k)),round(14.5+12.6*math.sin(k));f.R(x,y,x,y,BRS)
    paint(m,((LX-15,LY-15,Z1+7),(LX+15,LY-15,Z1+7),(LX+15,LY+15,Z1+7),(LX-15,LY+15,Z1+7)),cut(f.im,8.8))
    o=oct8(LX-11,LY-11,22,22,6.4);m.loft([(o,Z1+7),(o,Z1+9.6)],S,None,None);img(m,LX-11,LY-11,22,22,Z1+9.6,cut(lens_im(),6.4))
    # ушки, кнопки, лапки
    for u0,u1 in((27,36),(42,51)):
        w=u1-u0;im=Image.new('RGBA',(w,8),(0,0,0,0));bk=im.copy()
        for v in range(8):
            for u in range(w):
                c=ART.getpixel((u0+u,204+v))
                if not blue(c):im.putpixel((u,v),FL(c));bk.putpixel((w-1-u,v),FL((214,136,40)))
        c_=[[u for u in range(w) if im.getpixel((u,v))[3]] for v in range(8)];top=[v for v in range(8) if c_[v]][0];X0=u0-32
        po=[(X0,44),(X0+w,44),(X0+max(c_[4])+1,44+4),(X0+max(c_[top])+1,52-top),(X0+min(c_[top]),52-top),(X0+min(c_[4]),44+4)]
        for i in (1,2,3,4,5):a,c=po[i],po[(i+1)%6];m.quad((*a,3),(*c,3),(*c,Z1),(*a,Z1),E_((230,150,48)))
        img(m,X0,44,w,8,Z1,im);m.quad((X0+w,44,3),(X0,44,3),(X0,52,3),(X0+w,52,3),lm.mat(WH,.3,0,.3,0,texture(bk)),(0,1,1,1,1,0,0,0))
    box(m,-27,44,-3,-18,46.4,5,Br());box(m,-13,44,-2,-9,45.2,2,E_(ac))
    return m
