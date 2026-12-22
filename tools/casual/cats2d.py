"""Плоские пиксельные котики для простых игр: голова любого размера и масти, шапки, надписи."""
import os, sys, math, random
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [HERE + "/../puzzles", HERE + "/../games"]
from uikit import art, outline, G as GL
from kit import rgb, Px
from PIL import Image, ImageDraw
import px as PX, scenes as SC, cat as CT
def tm(t,font='p8'):
    """строка -> маска; у Й и Ё точки не теряются"""
    gs=[(None,(4 if font=='t5' else 8)) if ch==' ' else GL[font,ch] for ch in t];m=Image.new('L',(max(1,sum(a for _,a in gs)),10),0);x=0
    for im,a in gs:
        if im is not None:m.paste(im.getchannel('A'),(x,0))
        x+=a
    bb=m.getbbox();return m.crop((0,0,bb[2] if bb else 1,10))
hx=PX.hx
def pmix(a,b,t):return tuple(round(a[i]+(b[i]-a[i])*t) for i in range(3))+(255,)
PAL=dict(ginger=('F5A04A','FFC27D','D9782A','FFF1DC','C2611C'),cream=('FBE3BE','FFF6E2','E4BE8C','FFFFFF','D8A468'),grey=('98A6C4','BCC8E0','74809E','F2F5FF','5C6888'),black=('4C4474','6C639C','342D56','FFFFFF','2A2348'),
 white=('F8F4FF','FFFFFF','D4C8E4','FFFFFF','C8B8DC'),choco=('9C6A50','BE8C6E','7A4C38','F8E0C6','613A2A'),siam=('F3E0C4','FFF4E0','D6B890','7C5850','7C5850'),blue=('7FB4E8','AED4F8','5A8CC8','F2F8FF','3E6CA8'),star=('5A3CC0','8A68F0','3A2490','B8A4FF','FFE27A'),sil=('241A5C','241A5C','1C1448','241A5C','1C1448'))
INK=hx('3A2214');INKC=hx('2A1F48')
def khead(co='ginger',rx_=13,ry_=10.5,look='open',eye=None,ear=1.0,stripes=True,ink=None,patch=None):
    """возвращает (картинка с контуром, cx, cy)"""
    A,Lt,Dk,Bl,St=[hx(c) for c in PAL[co]];W0,H0=int(rx_*2+8),int(ry_*2+22);im=Image.new('RGBA',(W0,H0),(0,0,0,0));p=im.load();cx,cy=W0/2,H0-ry_-3
    e=int(round(7.5*ear*rx_/13));earc=hx('FFA2B8') if co!='sil' else hx(PAL['sil'][3])
    for sg in(-1,1):                                                          # уши-треугольники
        bx=cx+sg*(rx_*.60)
        for y in range(e+6):
            half=(y+1)*.62*(rx_/13)**.2;yy=int(cy-ry_*.62-e+y);x0=bx+sg*(e+3-y)*.18
            for x in range(int(round(x0-half)),int(round(x0+half))):
                if 0<=x<W0 and 0<=yy<H0:p[x,yy]=(St if co=='siam' else A)
            hh=(y-3)*.42
            if 3<=y<e+3:
                for x in range(int(round(x0-hh)),int(round(x0+hh))):p[x,yy]=earc
    for y in range(H0):
        for x in range(W0):
            dx,dy=(x+.5-cx)/rx_,(y+.5-cy)/ry_;q=abs(dx)**2.3+abs(dy)**2.3
            if q<=1:l=dx*.55+dy*.85;p[x,y]=Lt if l<-.62 else Dk if l>.66 else A
    icx,icy=int(cx),int(cy)
    def P(x,y,c):
        if 0<=x<W0 and 0<=y<H0 and p[x,y][3]:p[x,y]=c
    def R(x,y,w,h,c):
        for j in range(h):
            for i in range(w):P(x+i,y+j,c)
    if patch:
        for y in range(H0):
            for x in range(icx+2,W0):
                if y<cy+1 and p[x,y] in(A,Lt,Dk):p[x,y]=hx(patch)
    for y in range(H0):                                                       # мордочка
        for x in range(W0):
            if ((x+.5-cx)/(rx_*.46))**2+((y+.5-(cy+ry_*.52))/(ry_*.44))**2<=1:P(x,y,Bl)
    if stripes and co not in('siam','white','sil'):
        t=int(cy-ry_);R(icx-1,t,2,max(3,int(ry_*.32)),St);[R(icx+d,t+1,1,max(2,int(ry_*.22)),St) for d in(-4,3)]
        for d in(0,3):R(int(cx-rx_),icy+d,2,1,St);R(int(cx+rx_)-2,icy+d,2,1,St)
    if co=='star':
        for x,y in((-8,-5),(7,-6),(9,3),(-10,3),(-4,-7),(3,-8)):P(icx+int(x*rx_/13),icy+int(y*ry_/10.5),hx('FFFFFF'))
    big=rx_>=12;ew,eh=(3,5) if big else (3,4) if rx_>=10 else (2,3);off=int(round(rx_*.52));E=hx('24160F') if co not in('black','star') else hx('140E28')
    if co!='sil':
        for sg in(-1,1):
            x0=icx-off-ew//2 if sg<0 else icx+off-ew//2-(0 if W0%2 else 0);y0=icy-eh//2-1;x0-=0 if sg<0 else 1
            if look in('open','wink') and not(look=='wink' and sg>0):
                if eye:R(x0-1,y0,ew+1,eh,hx(eye));R(x0,y0,ew-1,eh,E)
                else:R(x0,y0,ew,eh,E)
                P(x0,y0,hx('FFFFFF'));P(x0+(1 if ew>2 else 0),y0,hx('FFFFFF'));P(x0+ew-1,y0+eh-1,hx('8A5A4A'))
            elif look in('happy','wink'):
                c=hx(eye) if eye else E;m=y0+eh//2
                for d,yy in((-1,1),(0,0),(1,-1),(2,0),(3,1)):P(x0+d,m+yy,c)
            elif look=='sleep':
                c=hx(eye) if eye else E;m=y0+eh//2
                for d,yy in((-1,0),(0,1),(1,1),(2,1),(3,0)):P(x0+d,m+yy,c)
        ny=int(cy+ry_*.27);R(icx-1,ny,2,1,hx('E8607E'));m=ny+2;M=hx('6A2A2A') if co!='siam' else hx('2A1710')
        if look in('happy','wink'):[P(icx+d,m+yy,M) for d,yy in((-4,0),(-3,1),(-2,1),(-1,0),(0,0),(1,1),(2,1),(3,0))];R(icx-1,m+1,2,2,hx('E8607E'))
        else:[P(icx+d,m+yy,M) for d,yy in((-3,0),(-2,1),(-1,0),(0,0),(1,1),(2,0))]
        ch=int(rx_*.78);[R(icx+sg*ch-(1 if sg>0 else 1),icy+int(ry_*.22),2,2,hx('FF9DB0')) for sg in(-1,1)]
    o=outline(im,'3A2214' if ink is None else ink);return o,int(cx)+1,int(cy)+1
def onto(base,im,x,y):base.alpha_composite(im,(int(x),int(y))) if x>=0 and y>=0 else base.paste(im,(int(x),int(y)),im)
class Zoom:
    """ImageDraw, у которого все размеры отсчитываются от точки (x, y) и умножаются на k"""
    def __init__(s,d,x,y,k):s.d,s.x,s.y,s.k=d,x,y,k
    def m(s,q):
        q=list(q);q=q if isinstance(q[0],(tuple,list)) else list(zip(q[::2],q[1::2]));return [(int(round(s.x+(a-s.x)*s.k)),int(round(s.y+(b-s.y)*s.k))) for a,b in q]
    def __getattr__(s,n):
        def f(q,*a,**kw):
            q=s.m(q)
            if n in('rectangle','ellipse','pieslice','arc'):(x0,y0),(x1,y1)=q;q=[(min(x0,x1),min(y0,y1)),(max(x0,x1),max(y0,y1))]
            return getattr(s.d,n)(q,*a,**kw)
        return f
def gear(im,name,x,y,k=1):
    """шапка поверх картинки im: x — середина головы, y — линия лба, k — во сколько раз крупнее"""
    g=Image.new('RGBA',im.size,(0,0,0,0));d=Zoom(ImageDraw.Draw(g),x,y,k);c=lambda q:hx(q);R=lambda x0,y0,ww,hh,q:d.rectangle((x0,y0,x0+ww-1,y0+hh-1),fill=c(q))
    if name=='bow':
        for sg in(-1,1):d.polygon([(x+6,y-1),(x+6+sg*5,y-5),(x+6+sg*5,y+2)],fill=c('FF5C8A'));R(x+6+sg*3-(1 if sg>0 else 0),y-2,1,2,'C83A66')
        R(x+5,y-3,3,3,'FFB0C8')
    elif name=='cap':
        d.pieslice((x-9,y-9,x+8,y+7),180,360,fill=c('3E9CF2'));R(x-9,y-2,18,2,'2A78C8');R(x+4,y-1,10,2,'2A78C8');R(x-3,y-7,4,3,'FFFFFF');R(x-6,y-6,2,1,'8CCBFF')
    elif name=='chef':
        for dx,dy,r in((-6,-8,5),(5,-8,5),(0,-11,6)):d.ellipse((x+dx-r,y+dy-r,x+dx+r,y+dy+r),fill=c('FFFFFF'))
        R(x-8,y-7,16,6,'F4EEFA');R(x-8,y-2,16,1,'D8CCE8');[R(x+q,y-10,1,4,'DCD2EA') for q in(-4,1,5)]
    elif name=='pirate':
        d.polygon([(x-14,y),(x-9,y-8),(x-2,y-11),(x+1,y-11),(x+8,y-8),(x+13,y),(x+6,y-2),(x-7,y-2)],fill=c('3A2A5C'));d.line([(x-13,y-1),(x-7,y-3),(x+6,y-3),(x+12,y-1)],fill=c('FFD23F'))
        R(x-2,y-9,4,3,'FFFFFF');R(x-1,y-6,2,1,'FFFFFF');d.point([(x-1,y-8)],fill=c('3A2A5C'));d.point([(x+1,y-8)],fill=c('3A2A5C'))
    elif name=='wizard':
        d.polygon([(x-9,y),(x+8,y),(x+3,y-13),(x+7,y-18),(x-1,y-15)],fill=c('4E38C8'));d.rectangle((x-13,y-1,x+12,y+1),fill=c('3A2898'));R(x-9,y-4,17,2,'FFD23F');[d.point([(x+a,y+b)],fill=c('FFE27A')) for a,b in((-3,-8),(-4,-8),(-2,-8),(-3,-9),(-3,-7),(2,-11),(3,-6))]
    elif name=='crown':
        R(x-9,y-4,18,5,'FFC23A')
        for q in(-9,-3,3):d.polygon([(x+q,y-4),(x+q+5,y-4),(x+q+2,y-10),(x+q+3,y-10)],fill=c('FFC23A'))
        R(x-9,y-4,18,1,'FFE890');R(x-9,y,18,1,'D88A1E');[R(x+q,y-3+1,2,2,z) for q,z in((-7,'F2455A'),(-1,'3E9CF2'),(5,'3EBE6E'))];[d.point([(x+q,y-11)],fill=c('FFF3B0')) for q in(-7,-1,5)]
    elif name=='tiara':
        R(x-7,y-3,14,3,'FFD98A');d.polygon([(x-4,y-3),(x+3,y-3),(x,y-9),(x-1,y-9)],fill=c('FFD98A'));R(x-1,y-6,2,2,'FF5C8A');[R(x+q,y-5,1,2,'FFD98A') for q in(-6,5)]
    elif name=='feather':
        d.pieslice((x-10,y-10,x+9,y+8),180,360,fill=c('E8455E'));R(x-12,y-2,24,3,'C2304A');d.polygon([(x+3,y-4),(x+9,y-14),(x+14,y-13),(x+11,y-7),(x+5,y-3)],fill=c('FFFFFF'));d.line([(x+4,y-4),(x+12,y-12)],fill=c('C8D4F0'))
    im.alpha_composite(outline(g,'2A1F48').crop((1,1,g.width+1,g.height+1)));return im
