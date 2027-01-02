"""Пиксельные картинки: купюры с жителями, карты, монеты, экран банкомата в покое."""
from mach import *
from PIL import Image,ImageDraw
FL=lambda c:tuple(int(max(0,min(255,round(v)))) for v in c[:3])+(255,)
INK3=(96,86,116)
PEARS=["...o.","..o..",".##..",".###.","#####","#####",".###."]
PEAR10=["......oo.",".....oo..",".........","...###...","...###...","..#####..",".#######.",".#######.",".#######.","..#####.."]
def spr(d,x,y,rw,pal):
    for j,r in enumerate(rw):
        for i,c in enumerate(r):
            if c in pal:d.point((x+i,y+j),fill=FL(pal[c]))
def canvas(w,h,c):
    im=Image.new('RGBA',(w,h),FL(c));d=ImageDraw.Draw(im);u=Ui('00000000',w,h);u.l=im;u.d=d;return im,d,u
def outline(im,c=INK3,keep_bottom=False):
    o=im.copy();w,h=im.size
    for x in range(w):
        for y in range(h):
            if im.getpixel((x,y))[3]==0 and any(0<=x+a<w and 0<=y+b<h and im.getpixel((x+a,y+b))[3] for a,b in((1,0),(-1,0),(0,1),(0,-1))):o.putpixel((x,y),(*c,255))
    return o
# ---------------------------------------------------------------- жители: круглые щёки, большой нос, своя одежда у каждой профессии
SK=(240,192,158);SKL=(250,214,186);SKD=(218,162,130);NO=(226,166,134);NOL=(242,190,160);NOD=(198,138,112);BR=(96,66,58)
def villager(k):
    W_,H_=26,26;im=Image.new('RGBA',(W_,H_),(0,0,0,0));d=ImageDraw.Draw(im)            # рисуем со сдвигом на строку вниз: сверху место под контур
    R=lambda x0,y0,x1,y1,c:d.rectangle((x0,y0+1,x1,y1+1),fill=FL(c));p=lambda c,*q:[im.putpixel((x,y+1),FL(c)) for x,y in q]
    ROBE=dict(farmer=(178,126,82),librarian=(246,242,236),butcher=(250,246,240),cleric=(158,112,204),smith=(104,100,122),trader=(84,112,206))[k];L_=lit(ROBE,.3);D_=tone(ROBE,.8)
    # плечи
    R(3,20,22,23,ROBE);R(5,19,20,19,ROBE);R(2,21,2,23,ROBE);R(23,21,23,23,ROBE);R(2,22,4,23,D_);R(21,22,23,23,D_);R(6,19,9,19,L_)
    # голова со скруглёнными углами
    R(7,2,18,18,SK);R(8,1,17,1,SK);R(8,3,17,5,SKL);
    R(18,4,18,18,SKD);R(8,18,17,18,SKD);p(lit(ROBE,.15),(7,19),(18,19))
    # бровь, глаза, щёки, нос
    R(8,7,17,8,BR);p(lit(BR,.18),(8,7),(9,7),(16,7),(17,7))
    EY=(74,170,120)
    for x in(8,16):R(x,9,x+1,10,(255,255,255))
    R(9,9,10,10,EY);R(15,9,16,10,EY);p((38,92,72),(10,10),(15,10));p((214,250,226),(9,9),(16,9))
    p((248,164,152),(8,13),(9,13),(16,13),(17,13),(8,14),(17,14))
    R(11,9,14,18,NO);R(11,9,11,17,NOL);R(14,10,14,18,NOD);R(11,18,14,18,NOD);p(NOL,(12,10),(12,11));p(lit(NOL,.4),(11,16),(12,16));R(9,17,10,17,tone(SK,.8));R(15,17,16,17,tone(SK,.8))
    # руки спрятаны в рукава, как у всех жителей
    ARM=lambda:(R(5,21,20,24,D_),R(5,21,20,21,L_),R(6,22,19,23,ROBE),R(11,22,14,24,tone(ROBE,.72)),R(12,22,13,23,SKD))
    if k=='farmer':                                                        # соломенная шляпа, колосок
        H1,H2,H3=(244,208,110),(222,176,76),(252,230,160);R(8,0,17,2,H1);R(8,0,15,0,H3);R(7,3,18,3,(206,92,84));R(3,4,22,5,H1);R(3,4,20,4,H3);R(4,6,21,6,H2)
        for x in(4,8,12,16,20):p(H2,(x,5))
        R(7,20,8,23,(120,146,206));R(17,20,18,23,(120,146,206));p((250,214,110),(7,21),(18,21))
        for i,(x,y) in enumerate(((23,12),(24,11),(24,13),(23,10),(24,9),(23,14))):p((236,190,80),(x,y))
        R(23,15,23,20,(150,170,90))
    if k=='librarian':                                                     # очки и красная шляпа-книга
        R(6,1,19,3,(206,78,86));R(6,0,19,0,(232,112,112));R(6,4,19,4,(250,244,232));R(7,5,18,5,(224,214,200));R(12,0,13,3,(250,214,110))
        G=(70,64,92)
        for a in(7,14):d.rectangle((a,8,a+4,11),outline=FL(G))
        p(G,(12,9),(13,9));R(8,9,8,10,(255,255,255));R(17,9,17,10,(255,255,255));R(11,19,14,23,(206,78,86));R(12,19,13,20,(232,112,112))
    if k=='butcher':                                                       # белый колпак, красный фартук
        W2=(255,252,248);R(7,1,18,4,W2);R(6,0,10,2,W2);R(15,0,19,2,W2);R(11,0,14,0,W2);R(7,4,18,4,(214,208,220));R(7,5,18,5,(222,96,96));p((226,220,232),(10,2),(15,2),(12,3))
        R(8,20,17,23,(222,96,96));R(8,20,17,20,(240,130,124));R(9,18,9,20,(222,96,96));R(16,18,16,20,(222,96,96))
    if k=='cleric':                                                        # лиловый капюшон, золотая звезда
        C1,C2,C3=(150,104,198),(120,80,170),(184,144,226);R(7,0,18,3,C1);R(9,0,16,0,C3);R(5,2,6,18,C1);R(19,2,20,18,C2);R(7,3,18,3,C2);p(C1,(7,4),(18,4));R(6,1,6,1,C1);R(19,1,19,1,C2);R(12,1,13,2,(255,214,100))
        R(11,19,14,23,(250,206,96));R(11,19,14,19,(255,232,150));p((206,150,50),(14,21),(14,22),(14,23));R(12,21,13,22,(150,104,198))
    if k=='smith':                                                         # сварочные очки, кожаный фартук
        R(7,1,18,3,(92,74,70));R(8,0,17,0,(120,98,90));R(6,3,19,3,(70,62,84))
        for a in(8,14):R(a,2,a+3,5,(202,206,220));R(a+1,3,a+2,4,(110,210,240));p((230,250,255),(a+1,3))
        R(12,3,13,4,(70,62,84));R(8,20,17,23,(172,118,82));R(8,20,17,20,(200,146,104));p((90,64,56),(9,21),(16,21));p((170,130,112),(8,16),(9,16),(16,16),(17,16),(9,17),(16,17))
    if k=='trader':                                                        # синий тюрбан с камнем и плащ
        B1,B2,B3=(84,112,206),(62,84,172),(130,158,238);R(6,0,19,5,B1);R(8,0,16,0,B3);R(6,2,12,2,B3);R(13,3,19,3,B2);R(6,5,19,5,B2);R(12,1,13,3,(255,206,92));p((255,240,180),(12,1));R(5,3,5,17,B1);R(20,3,20,17,B2);R(6,16,6,18,B1);R(19,16,19,18,B2)
        R(5,20,20,20,(250,206,96));p((206,150,50),(8,20),(12,20),(16,20));R(11,21,14,23,B2)
    ARM()
    return outline(im)
VL={1:'farmer',5:'librarian',10:'butcher',20:'cleric',50:'smith',100:'trader'}
def gadget(k):
    """Рисунок на обороте: техника из концепта."""
    im=Image.new('RGBA',(19,19),(0,0,0,0));d=ImageDraw.Draw(im);R=lambda *a,f:d.rectangle(a,fill=FL(f));W=(250,248,244);K=(52,46,66);G=(196,192,206)
    if k=='floppy':
        R(2,2,16,16,f=(92,150,236));R(5,2,13,7,f=G);R(10,3,11,6,f=K);R(4,10,14,16,f=W);R(6,12,12,12,f=G);R(6,14,10,14,f=G);im.putpixel((16,2),(0,0,0,0))
    if k=='mouse':
        d.line((9,0,9,3),fill=FL(K));R(5,4,13,16,f=W);R(6,3,12,3,f=W);R(6,17,12,17,f=G);R(9,4,9,8,f=K);R(5,9,13,9,f=G);R(13,10,13,16,f=G)
    if k=='keyb':
        R(0,5,18,14,f=W);R(0,14,18,15,f=G)
        for y in(7,9):
            for x in range(2,17,2):R(x,y,x,y,f=K)
        R(5,12,13,12,f=K);R(2,12,3,12,f=(110,210,130))
    if k=='phone':
        R(5,1,13,17,f=(250,170,200));R(6,3,12,9,f=K);R(7,4,9,5,f=(110,200,240));R(5,10,13,10,f=(214,120,156))
        for y in(12,14):
            for x in(7,9,11):R(x,y,x,y,f=W)
    if k=='comp':
        R(3,1,15,11,f=W);R(5,3,13,9,f=K);R(6,4,8,4,f=(120,220,240));R(6,6,11,6,f=(140,230,160));R(2,12,16,16,f=G);R(2,12,16,12,f=W);R(9,14,14,14,f=K);R(4,14,4,14,f=(110,210,130))
    if k=='pear':spr(d,5,4,PEAR10,{'#':(255,204,72),'o':(110,190,110)})
    return outline(im)
BILLS=[(1,(120,186,128),'floppy'),(5,(116,150,214),'mouse'),(10,(226,184,84),'keyb'),(20,(230,124,120),'phone'),(50,(92,190,184),'comp'),(100,(164,128,220),'pear')]
def bill_im(n,c,k,back=False):
    w,h=84,36;im,d,u=canvas(w,h,c);lt=FL(lit(c,.74));dk=FL(tone(c,.6));md=FL(lit(c,.3));pt=FL(lit(c,.62));cx,cy=w//2,h//2
    d.rectangle((2,2,w-3,h-3),outline=md);d.rectangle((4,4,w-5,h-5),fill=lt)
    for x in range(5,w-5):
        for y in range(5,h-5):
            if back and (x+y)%6==0 or not back and (x%4==0 and y%4==0):d.point((x,y),fill=pt)
    if not back:
        d.ellipse((cx-15,4,cx+14,h-5),fill=md);d.ellipse((cx-14,5,cx+13,h-6),fill=FL(lit(c,.48)))
        v=villager(VL[n]);im.alpha_composite(v,(cx-13,5))
        d.rectangle((cx-15,h-4,cx+14,h-4),fill=FL(c));d.rectangle((4,h-4,w-5,h-4),fill=FL(c))
    else:
        d.ellipse((cx-13,cy-13,cx+12,cy+12),fill=md);d.ellipse((cx-12,cy-12,cx+11,cy+11),fill=FL(lit(c,.45)));im.alpha_composite(gadget(k),(cx-10,cy-10))
    t=str(n);u.t(16,cy-4,t,dk,True,1,'c');u.t(w-16,cy-4,t,dk,True,1,'c')
    for x,y in((6,6),(w-10,6),(6,h-10),(w-10,h-10)):d.rectangle((x,y,x+3,y+3),fill=md);d.point((x+1,y+1),fill=dk);d.point((x+2,y+2),fill=dk)
    d.rectangle((2,h-3,w-3,h-3),fill=md)
    return im
CARDS=dict(classic=((92,164,240),(170,212,252)),gold=((246,196,80),(255,230,150)),black=((52,48,66),(96,90,116)),sakura=((250,150,186),(255,206,222)))
def card_im(k,back=False):
    c,l=CARDS[k];w,h=68,43;im,d,u=canvas(w,h,c);W=(255,255,255)
    if back:
        for x in range(w):
            for y in range(h):
                if (x+y)%9<1:im.putpixel((x,y),FL(mix(c,l,.25)))
        d.rectangle((0,6,w,13),fill=FL((36,32,46)));d.rectangle((0,6,w,6),fill=FL((64,58,78)))
        d.rectangle((6,19,42,26),fill=FL((250,248,244)))
        for x in range(8,40,3):d.point((x,22+(x//3)%2),fill=FL((120,112,150)))
        d.rectangle((46,19,60,26),fill=FL((255,255,255)));[d.rectangle((48+i*4,22,49+i*4,23),fill=FL((90,80,110))) for i in range(3)]
        d.rectangle((6,33,32,34),fill=FL(l));d.rectangle((6,37,22,37),fill=FL(l));spr(d,54,30,PEAR10,{'#':W,'o':W});return im
    for x in range(w):
        for y in range(h):
            if 44<x+y*.9<62 or 66<x+y*.9<70:im.putpixel((x,y),FL(mix(c,l,.45)))
    u.t(5,4,'МОНЕТА',FL(W),False,1,'l')
    for r in(2,4,6):d.arc((28-r,21-r,28+r,21+r),-50,50,fill=FL(W))
    for g in range(4):
        for q in range(3):d.rectangle((5+g*11+q*3,30,6+g*11+q*3,31),fill=FL(W))
    d.rectangle((5,36,24,37),fill=FL(l));spr(d,55,27,PEAR10,{'#':W,'o':W});return im
COINS=dict(coin_1c=(1,(222,132,84),19.05),coin_5c=(5,(190,196,212),21.21),coin_10c=(10,(212,218,232),17.91),coin_25c=(25,(228,232,244),24.26))
def coin_im(v,c,back=False):
    im=Image.new('RGBA',(26,26),(0,0,0,0));d=ImageDraw.Draw(im);u=Ui('00000000',26,26);u.l=im;u.d=d;dk=FL(tone(c,.5))
    if back:
        k=tone(c,.62)
        for j,r in enumerate(PEAR10):
            for i,q in enumerate(r):
                if q!='.':d.rectangle((4+i*2,3+j*2,5+i*2,4+j*2),fill=FL(k))
    else:u.t(13,5,str(v),dk,True,1,'c');spr(d,11,15,PEARS,{'#':tone(c,.66),'o':tone(c,.66)})
    return im
SGB=(250,250,252);SIN=(44,38,62)
def idle(ac,f):
    """Экран в покое, 128x96: шапка с грушей и карта, которая уходит в щель. Кадры f = 0..5."""
    im,d,u=canvas(128,96,SGB);L_=FL
    d.rectangle((0,0,127,12),fill=L_((238,236,244)));d.rectangle((0,13,127,13),fill=L_((222,218,232)));spr(d,6,3,PEARS,{'#':ac,'o':(110,190,110)})
    d.rectangle((15,5,56,6),fill=L_((196,190,210)));d.rectangle((15,8,40,8),fill=L_((214,208,226)))
    for i in range(3):d.rectangle((127-9-i*6,6,127-7-i*6,8),fill=L_(ac if i==0 else (196,190,210)))
    y=(20,22,27,34,41,46)[f];c=64
    d.rounded_rectangle((c-20,y,c+19,y+25),3,fill=L_(ac));d.rectangle((c-20,y+4,c+19,y+8),fill=L_(SIN));d.rectangle((c-15,y+13,c-8,y+18),fill=L_((255,214,110)));d.rectangle((c+4,y+17,c+14,y+17),fill=L_((255,255,255)));d.rectangle((c+4,y+20,c+10,y+20),fill=L_(lit(ac,.5)))
    d.rectangle((c-30,57,c+29,80),fill=L_(SGB));d.rounded_rectangle((c-28,54,c+27,57),1,fill=L_(SIN))
    for i in range(4):
        w=7-2*i;a=66+i*2+(f%2)
        d.rectangle((c-w,a,c+w-1,a+1),fill=L_(ac))
    for i in range(3):d.rectangle((c-9+i*7,85,c-6+i*7,88),fill=L_(ac if i==f//2 else (222,216,232)))
    return im
if __name__=='__main__':
    s=Image.new('RGB',(84*5*2+20,(36*6+6)*5),(236,232,240))
    for i,(n,c,k) in enumerate(BILLS):
        for b in(0,1):s.paste(bill_im(n,c,k,b).resize((420,180),0),(b*430,i*185))
    s.save('/tmp/dn/bills.png')
    s=Image.new('RGB',(4*350,3*230+4*2*100),(236,232,240))
    for i,k in enumerate(CARDS):
        for b in(0,1):s.paste(card_im(k,b).resize((340,215),0),(i*350,b*225))
    for i,k in enumerate(COINS):
        for b in(0,1):q=coin_im(*COINS[k][:2],b).resize((156,156),0);s.paste(q,(i*350+b*170,460),q)
    for f in range(6):s.paste(idle(P['sky']['b1'],f).resize((230,172),0),(f*233,640))
    s.save('/tmp/dn/cards.png')
