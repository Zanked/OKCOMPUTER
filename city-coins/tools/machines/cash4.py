"""Купюры, пачки, монеты и карты в тёплом виде: рисунок на бумаге, геометрии почти нет."""
import sys;sys.path[:0]=['/home/claude/notes/g22','/home/claude/notes/g21','/home/claude/notes/g20','/home/claude/notes/g13']
from v3 import *
import money as OLD
from money import BS,BK,CK
from art import villager,gadget,VL,PEARS,PEAR10,canvas,spr,Ui
PAP=(253,245,222)
BILL=[(1,(116,172,112),'floppy'),(5,(112,146,196),'mouse'),(10,(222,166,72),'keyb'),(20,(214,104,92),'phone'),(50,(84,172,158),'comp'),(100,(154,114,192),'pear')]
_R=np.random.RandomState(3);NZ=_R.uniform(-1,1,(64,96))
def bill_a(n,c,k,back=False):
    w,h=84,36;im,d,u=canvas(w,h,c);pa=mix(PAP,c,.20);dk=tone(c,.52);cx,cy=w//2,h//2;R=lambda x0,y0,x1,y1,q:d.rectangle((x0,y0,x1,y1),fill=FL(q));P=lambda x,y,q:im.putpixel((x,y),FL(q))
    d.line((0,0,w-1,0),fill=FL(lit(c,.42)));d.line((0,0,0,h-1),fill=FL(lit(c,.30)));d.line((0,h-1,w-1,h-1),fill=FL(tone(c,.76)));d.line((w-1,0,w-1,h-1),fill=FL(tone(c,.84)))
    R(3,3,w-4,h-4,tone(c,.82));R(4,4,w-5,h-5,pa)                                        # бумага вдавлена в цветную рамку
    d.rectangle((6,6,w-7,h-7),outline=FL(mix(pa,c,.45)))
    for x in range(8,w-8):                                                             # водяные знаки: ромбики, а на обороте волны
        for y in range(8,h-8):
            if (not back and (x+y)%8==0 and (x-y)%8==0) or (back and (y+int(1.6*math.sin(x*.42)))%4==0):P(x,y,mix(pa,c,.26))
    for x,y,fx,fy in((4,4,1,1),(w-5,4,-1,1),(4,h-5,1,-1),(w-5,h-5,-1,-1)):                 # уголки с завитком
        for a,b in((0,0),(1,0),(2,0),(3,0),(4,0),(5,0),(0,1),(0,2),(0,3),(0,4),(0,5),(1,1),(2,2),(3,1),(1,3),(3,2),(2,3)):P(x+a*fx,y+b*fy,c)
        P(x+fx,y+fy,BRS);P(x+2*fx,y+2*fy,lit(BRS,.4))
    if not back:
        d.ellipse((cx-15,3,cx+14,h-4),fill=FL(tone(BRS,.86)));d.ellipse((cx-14,4,cx+13,h-5),fill=FL(lit(BRS,.25)));d.ellipse((cx-13,5,cx+12,h-6),fill=FL(mix(pa,c,.55)));d.ellipse((cx-12,6,cx+11,h-9),fill=FL(mix(pa,c,.40)))
        im.alpha_composite(villager(VL[n]),(cx-13,5));R(cx-15,h-5,cx+14,h-4,tone(c,.82));R(cx-12,h-5,cx+11,h-5,tone(c,.7))
    else:
        d.ellipse((cx-13,cy-13,cx+12,cy+12),fill=FL(tone(BRS,.86)));d.ellipse((cx-12,cy-12,cx+11,cy+11),fill=FL(lit(BRS,.25)));d.ellipse((cx-11,cy-11,cx+10,cy+10),fill=FL(mix(pa,c,.45)));im.alpha_composite(gadget(k),(cx-10,cy-10))
    if n>99:
        for x in(5,w-8):R(x,cy-6,x+2,cy+5,pa)                                            # длинному числу тесно: рамка расступается
    for x in(16,w-16):u.t(x+1,cy-3,str(n),FL(lit(pa,.7)),True,1,'c');u.t(x,cy-4,str(n),FL(dk),True,1,'c')
    a=np.asarray(im).astype(float).copy();a[:,:,:3]*=(1+.012*NZ[:h,:w])[:,:,None]*(1.02-.05*np.arange(h)[:,None,None]/h);return Image.fromarray(np.clip(a,0,255).astype(np.uint8),'RGBA')
tx=lambda im:lm.mat(WH,.3,0,.3,0,texture(im));UV=(0,1,1,1,1,0,0,0)
WHs=lambda m,p,im:m.quad(*p,tx(im),UV)
def bill4(i):
    """Лист с лёгким изгибом: три полоски на сторону."""
    m=M2();n,c,k=BILL[i];a,b=tx(bill_a(n,c,k)),tx(bill_a(n,c,k,1));W_,H_=84*BS,36*BS;y=H_/2;N_=3;Z=lambda q:1.0*math.sin(math.pi*q)-.5;t=.05
    for j in range(N_):
        u0,u1=j/N_,(j+1)/N_;x0,x1=-W_/2+W_*u0,-W_/2+W_*u1;z0,z1=Z(u0),Z(u1)
        m.quad((x0,-y,z0+t),(x1,-y,z1+t),(x1,y,z1+t),(x0,y,z0+t),a,(u0,1,u1,1,u1,0,u0,0));m.quad((x1,-y,z1-t),(x0,-y,z0-t),(x0,y,z0-t),(x1,y,z1-t),b,(1-u1,1,1-u0,1,1-u0,0,1-u1,0))
    return m
def edges(w,c,seed):
    """Торец пачки: слои бумаги."""
    im=Image.new('RGBA',(w,10));R=np.random.RandomState(seed)
    for y in range(10):
        q=mix(PAP,c,(.55,.12,.4,.08,.5,.15,.35,.1,.55,.2)[y]);s=0
        for x in range(w):
            if R.rand()<.06:s=1-s
            im.putpixel((x,y),FL(tone(q,(.86 if s else .92)-.02*y)))
    return im
def pack4(i):
    m=M2();n,c,k=BILL[i];W_,H_=84*BS,36*BS;x,y,z=W_/2,H_/2,2.73
    def band(im):
        im=im.copy();d=ImageDraw.Draw(im);d.rectangle((9,0,17,35),fill=FL((250,244,230)));d.line((9,0,9,35),fill=FL((255,253,246)));d.line((17,0,17,35),fill=FL((206,190,160)));d.line((18,0,18,35),fill=(*FL(tone(mix(PAP,c,.3),.72))[:3],255));d.rectangle((9,16,17,19),fill=FL(c));d.line((9,16,17,16),fill=FL(lit(c,.35)));return im
    WHs(m,((-x,-y,z),(x,-y,z),(x,y,z),(-x,y,z)),band(bill_a(n,c,k)));bk=band(bill_a(n,c,k,1).transpose(0)).transpose(0);WHs(m,((x,-y,-z),(-x,-y,-z),(-x,y,-z),(x,y,-z)),bk)
    L=edges(84,c,i+3);dd=ImageDraw.Draw(L);dd.rectangle((9,0,17,9),fill=FL((226,216,196)));dd.line((9,0,17,0),fill=FL((244,236,220)))
    WHs(m,((-x,y,z),(x,y,z),(x,y,-z),(-x,y,-z)),Image.eval(L,lambda v:v));WHs(m,((-x,-y,-z),(x,-y,-z),(x,-y,z),(-x,-y,z)),L.transpose(1))
    S_=edges(36,c,i+20);WHs(m,((x,-y,z),(x,-y,-z),(x,y,-z),(x,y,z)),S_);WHs(m,((-x,-y,-z),(-x,-y,z),(-x,y,z),(-x,y,-z)),S_)
    return m
COIN=dict(coin_1c=(1,(224,134,84),19.05),coin_5c=(5,(178,182,190),21.21),coin_10c=(10,(222,222,226),17.91),coin_25c=(25,(246,200,92),24.26))
def coin_a(v,c,back):
    """Восьмигранная монетка, как на вывеске банкомата."""
    im=Image.new('RGBA',(26,26),(0,0,0,0));d=ImageDraw.Draw(im);o=[(8,0),(17,0),(25,8),(25,17),(17,25),(8,25),(0,17),(0,8)];d.polygon(o,fill=FL(c),outline=FL(tone(c,.74)))
    for a,b,k in((0,1,.55),(7,0,.5),(6,7,.42),(1,2,.2)):d.line((*o[a],*o[b]),fill=FL(lit(c,k)))
    q=[(9,3),(16,3),(22,9),(22,16),(16,22),(9,22),(3,16),(3,9)];d.polygon(q,fill=FL(lit(c,.10)),outline=FL(tone(c,.80)))
    for a,b in((3,4),(4,5),(2,3)):d.line((*q[a],*q[b]),fill=FL(lit(c,.42)))
    dk=tone(c,.48)
    if back:
        for j,r in enumerate(PEAR10):
            for i,ch in enumerate(r):
                if ch!='.':
                    x,y=8+i,8+j;im.putpixel((x,y),FL(dk))
        for x,y in((10,14),(10,15),(11,12)):im.putpixel((x,y),FL(tone(c,.72)))
    else:
        u=Ui('00000000',26,26);u.l=im;u.d=d;u.t(13,6,str(v),FL(dk),True,1,'c')
        for x in(9,12,15):d.rectangle((x,17,x+1,18),fill=FL(tone(c,.68)))
    return im
def coin4(n):
    v,c,mm=COIN[n];m=M2();r=mm*.1/2/.1685;k=26/25*r;z=1.3;WHs(m,((-r,-r,z),(r,-r,z),(r,r,z),(-r,r,z)),coin_a(v,c,0));WHs(m,((r,-r,-z),(-r,-r,-z),(-r,r,-z),(r,r,-z)),coin_a(v,c,1))
    e=r*.985;s=r*(4.6/13);o=[(-s,-e),(s,-e),(e,-s),(e,s),(s,e),(-s,e),(-e,s),(-e,-s)]
    for i in range(8):
        a,b=o[i],o[(i+1)%8];nx,ny=(a[1]-b[1])*-1,(b[0]-a[0])*-1;l=math.hypot(nx,ny);ny/=l;nx/=l;q=tone(c,.80+.16*ny)
        im=Image.new('RGBA',(5,3));[im.putpixel((x,y),FL(tone(q,(.92 if x%2 else 1.05)))) for x in range(5) for y in range(3)]
        m.quad((a[0],a[1],z),(a[0],a[1],-z),(b[0],b[1],-z),(b[0],b[1],z),tx(im),(0,0,0,1,1,1,1,0))
    return m
CARD4=dict(classic=((96,158,214),(178,212,240)),gold=((240,188,80),(255,228,150)),black=((64,54,54),(110,94,90)),sakura=((238,146,162),(254,208,212)))
def card_a(k,back):
    import art
    o=art.CARDS[k];art.CARDS[k]=CARD4[k]
    try:im=art.card_im(k,back)
    finally:art.CARDS[k]=o
    c,l=CARD4[k];w,h=im.size;d=ImageDraw.Draw(im)
    if not back:                                                                       # чип и блик по краю
        X,Y=5,15;d.rectangle((X,Y,X+10,Y+8),fill=FL(BRS));d.rectangle((X,Y,X+10,Y+8),outline=FL(tone(BRS,.72)));d.line((X+1,Y+1,X+9,Y+1),fill=FL(lit(BRS,.5)));d.line((X+5,Y+1,X+5,Y+7),fill=FL(tone(BRS,.72)));d.line((X+1,Y+4,X+9,Y+4),fill=FL(tone(BRS,.72)))
    d.line((1,0,w-2,0),fill=FL(lit(c,.45)));d.line((0,1,0,h-2),fill=FL(lit(c,.3)));d.line((1,h-1,w-2,h-1),fill=FL(tone(c,.72)));d.line((w-1,1,w-1,h-2),fill=FL(tone(c,.82)))
    for x,y in((0,0),(w-1,0),(0,h-1),(w-1,h-1)):im.putpixel((x,y),(0,0,0,0))
    return im
def card4(k):
    m=M2();c=CARD4[k][0];s=.42;x,y,z=68*s/2,43*s/2,.5;WHs(m,((-x,-y,z),(x,-y,z),(x,y,z),(-x,y,z)),card_a(k,0));WHs(m,((x,-y,-z),(-x,-y,-z),(-x,y,-z),(x,y,-z)),card_a(k,1))
    i=s;j=.08
    for p,q in((((-x+i,y-j,z),(x-i,y-j,z),(x-i,y-j,-z),(-x+i,y-j,-z)),.98),(((-x+i,-y+j,-z),(x-i,-y+j,-z),(x-i,-y+j,z),(-x+i,-y+j,z)),.62),(((x-j,-y+i,z),(x-j,-y+i,-z),(x-j,y-i,-z),(x-j,y-i,z)),.8),(((-x+j,-y+i,-z),(-x+j,-y+i,z),(-x+j,y-i,z),(-x+j,y-i,-z)),.8)):WHs(m,p,Image.new('RGBA',(2,2),FL(tone(c,q))))
    return m
IT={}
for i,(n,_,_2) in enumerate(BILL):IT[f'bill_{n}']=((lambda i=i:bill4(i)),BK);IT[f'pack_{n}']=((lambda i=i:pack4(i)),BK)
for n in COIN:IT[n]=((lambda n=n:coin4(n)),.337)
for n in CARD4:IT['card_'+n]=((lambda n=n:card4(n)),CK)
def quads(m):
    ex.mats();o=[]
    for p,mt_,u in m.P['body']['q']:
        p=np.array(p,float);n=np.cross(p[1]-p[0],p[2]-p[1]);n/=np.linalg.norm(n);o.append((p,n,np.ones(4),mt_,u))
    return o
def M7():
    from sc2 import room,comp,label,cloth
    img_=cloth();ex.mats();c_=lm.mat(WH,.3,0,.3,0,texture(img_));ex.mats();o=np.ones(4)
    ct=[([np.array(p,float) for p in((-2.6,0,-.6+i*.25),(-2.6,0,-.35+i*.25),(2.6,0,-.35+i*.25),(2.6,0,-.6+i*.25))],np.array((0,1.,0)),o,c_,(0,i/14,0,(i+1)/14,1,(i+1)/14,1,i/14)) for i in range(14)]
    X=lambda a:rot(a,'x');Y=lambda a:rot(a,'y');S=S_;L=[room(),(ct,1,T(0,.915,1.0))];q=lambda n:quads(IT[n][0]())
    for i in range(6):L.append((q(f'bill_{BILL[i][0]}'),BK/32,T(-1.42+i%3*1.02,1.42 if i<3 else 1.13,.95+(i//3)*.42)@X(-16)@Y((5,-3,3,-4,4,-2)[i])@S(1.02)))
    for k,x,z,a in((5,-1.12,2.0,14),(50,-.36,2.06,-9)):L.append((q(f'pack_{k}'),BK/32,T(x,.99,z)@Y(a)@X(-90)@S(.8)))
    for n,x in zip(COIN,(.36,.64,.90,1.2)):L.append((q(n),.337/32,T(x,.91+COIN[n][2]*.1/2/16*2.1,2.0)@X(-12)@Y(12 if x<.8 else -8)@S(2.1)))
    for i,n in enumerate(CARD4):L.append((q('card_'+n),CK/32,T((1.62,2.24)[i%2]-.02,(1.47,1.14)[i//2],(.95,1.37)[i//2])@X(-14)@Y((6,-6,5,-7)[i])@S(1.06)))
    return comp(L,(.3,2.1,4.5),(.3,1.2,1.3),46)
if __name__=='__main__':
    from cnt import cnt
    print({n:cnt(quads(f())) for n,(f,_) in IT.items()});M7().save('/tmp/dn/M7.png')
    s=Image.new('RGB',(84*10+30,36*30+30),(230,226,216))
    for i,b in enumerate(BILL):
        for q in(0,1):s.paste(bill_a(*b,q).resize((420,180),0),(q*430,i*185))
    s.save('/tmp/dn/b4.png');s=Image.new('RGB',(1400,640),(230,226,216))
    for i,k in enumerate(CARD4):
        for q in(0,1):a=card_a(k,q).resize((340,215),0);s.paste(a,(i*350,q*225),a)
    for i,k in enumerate(COIN):
        for q in(0,1):a=coin_a(*COIN[k][:2],q).resize((156,156),0);s.paste(a,(i*350+q*170,465),a)
    s.save('/tmp/dn/c4.png')
