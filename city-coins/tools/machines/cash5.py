"""Купюры, пачки, монеты и карты: крупные пиксели, цветной край, простой знак вместо портрета — как билеты и карточки в остальных модах."""
import sys;sys.path[:0]=['/home/claude/notes/g36']
from mon3 import *
import mon3
BS,BK,CK=.5,.7433333333333333,.5994397759103642
PAP=(253,246,228)
BILL=[(1,(126,176,120),'leaf'),(5,(112,154,204),'cloud'),(10,(232,178,88),'sun'),(20,(224,124,110),'flower'),(50,(98,182,168),'hill'),(100,(162,128,200),'crown')]
SG=dict(
leaf=("........###","......#####",".....######","....######.","...#######.","...######..","..######...","..####.....",".##........",".#.........","..........."),
cloud=("...........","....###....","...#####...",".########..","##########.","###########","###########",".#########.","...........","..#..#..#..","..........."),
sun=(".....#.....",".#...#...#.","..#.....#..","....###....","...#####...","##.#####.##","...#####...","....###....","..#.....#..",".#...#...#.",".....#....."),
flower=("....###....","...#####...",".##.###.##.","####.#.####","#####o#####","####.#.####",".##.###.##.","...#####...","....###....","...........","..........."),
hill=("...........","......##...",".....####..","..#..#####.",".###.######","#####.#####","######.####","###########","###########","...........","..........."),
crown=("...........","#....#....#","##..###..##","###.###.###","###########","###########",".#########.",".#########.","...........",".#########.","..........."))
DG={'0':'01110 11011 11011 11011 11011 11011 01110','1':'00110 01110 00110 00110 00110 00110 01111','2':'11110 00011 00011 01110 11000 11000 11111','5':'11111 11000 11110 00011 00011 11011 01110'}
def num(im,x,y,s,c,k=1,al='l'):
    d=ImageDraw.Draw(im);w=(len(s)*6-1)*k;x=x if al=='l' else x-w if al=='r' else x-w//2
    for ch in s:
        for j,r in enumerate(DG[ch].split()):
            for i,b in enumerate(r):
                if b=='1':d.rectangle((x+i*k,y+j*k,x+i*k+k-1,y+j*k+k-1),fill=FL(c))
        x+=6*k
def sign(im,x,y,n,c,o):
    for j,r in enumerate(SG[n]):
        for i,ch in enumerate(r):
            if ch!='.':im.putpixel((x+i,y+j),FL(c if ch=='#' else o))
def octa_(d,x0,y0,x1,y1,k,f,o=None):d.polygon([(x0+k,y0),(x1-k,y0),(x1,y0+k),(x1,y1-k),(x1-k,y1),(x0+k,y1),(x0,y1-k),(x0,y0+k)],fill=FL(f),outline=FL(o or f))
def bill_a(n,c,k,back=False):
    w,h=68,32;im=Image.new('RGBA',(w,h),FL(c));d=ImageDraw.Draw(im);R=lambda a,b,e,f,q:d.rectangle((a,b,e,f),fill=FL(q));pa=mix(PAP,c,.12);D=tn(c,.55)
    R(0,0,w-1,0,lit(c,.45));R(0,0,0,h-1,lit(c,.3));R(0,h-1,w-1,h-1,tn(c,.76));R(w-1,0,w-1,h-1,tn(c,.82));R(3,3,w-4,h-4,pa);R(3,3,w-4,3,tn(pa,.93))
    if not back:
        R(3,3,26,h-4,mix(PAP,c,.42));R(27,3,27,h-4,tn(mix(PAP,c,.42),.9));octa_(d,5,6,24,25,6,c,D);d.line((11,6,18,6),fill=FL(lit(c,.4)));d.line((5,12,11,6),fill=FL(lit(c,.4)));sign(im,9,10,k,(255,252,240),lit((240,196,96),.2))
        s=str(n);num(im,46,8,s,D,2 if n<100 else 1,'c') if n<100 else num(im,46,8,s,D,2,'c');q=mix(pa,c,.45);R(32,25,42,26,q);R(45,25,49,26,q);R(52,25,60,26,q)
    else:
        q=mix(pa,c,.28)
        for y in range(5,h-5,4):
            for x in range(5+(y//4%2)*3,w-5,6):R(x,y,x+1,y+1,q)
        octa_(d,24,6,43,25,6,mix(PAP,c,.42),c);sign(im,28,10,k,D,c)
        for x in(13,55):R(x-10 if n>99 else x-7,10,x+9 if n>99 else x+7,20,pa);num(im,x,12,str(n),D,1,'c')
    return im
WHs=lambda m,p,im:m.quad(*p,mat(WH,.3,0,.3,0,texture(im)),UV)
def plate(m,x,y,z,f,b,c):
    """Тонкая пластинка с двумя рисунками и цветными торцами."""
    WHs(m,((-x,-y,z),(x,-y,z),(x,y,z),(-x,y,z)),f);WHs(m,((x,-y,-z),(-x,-y,-z),(-x,y,-z),(x,y,-z)),b)
    for p,k in((((-x,y,z),(x,y,z),(x,y,-z),(-x,y,-z)),1.08),(((-x,-y,-z),(x,-y,-z),(x,-y,z),(-x,-y,z)),.66),(((x,-y,z),(x,-y,-z),(x,y,-z),(x,y,z)),.84),(((-x,-y,-z),(-x,-y,z),(-x,y,z),(-x,y,-z)),.84)):WHs(m,p,Image.new('RGBA',(2,2),FL(tn(c,k) if k<1 else lit(c,.2))))
def bill5(i):
    m=M2();n,c,k=BILL[i];plate(m,20,9.4,.42,bill_a(n,c,k),bill_a(n,c,k,1),c);return m
def pack5(i):
    m=M2();n,c,k=BILL[i];x,y,z=20,9.4,2.73
    D=tn(c,.55);pa=mix(PAP,c,.12)
    def face(flip):
        """Бумажная лента с печатью — на месте знака, число рядом целиком; сзади всё зеркально, чтобы лента сошлась по кругу."""
        im=bill_a(n,c,k);d=ImageDraw.Draw(im);O=lambda a:a if not flip else 67-a
        d.rectangle((3,3,64,28),fill=FL(pa));d.line((3,3,64,3),fill=FL(tn(pa,.93)));a,b=sorted((O(4),O(25)));d.rectangle((a,0,b,31),fill=FL((252,247,234)));d.line((a,0,a,31),fill=FL((255,255,250)));d.line((b,0,b,31),fill=FL((214,202,178)));d.line((b+1,3,b+1,28),fill=FL(tn(pa,.8)));u=a+1;octa_(d,u,6,u+19,25,6,c,D);d.line((u+6,6,u+13,6),fill=FL(lit(c,.4)));d.line((u,12,u+6,6),fill=FL(lit(c,.4)));sign(im,u+4,10,k,(255,252,240),lit((240,196,96),.2))
        q=O(45);num(im,q+(1 if not flip else 0),8,str(n),D,2,'c');e=mix(pa,c,.45)
        for g,h in((-13,-3),(0,4),(7,15)):d.rectangle((q+g,25,q+h,26),fill=FL(e))
        return im
    WHs(m,((-x,-y,z),(x,-y,z),(x,y,z),(-x,y,z)),face(0));WHs(m,((x,-y,-z),(-x,-y,-z),(-x,y,-z),(x,y,-z)),face(1))
    def L(w,b):
        im=Image.new('RGBA',(w,8));d=ImageDraw.Draw(im)
        for j in range(8):d.line((0,j,w,j),fill=FL(tn(mix(PAP,c,(.5,.1)[j%2]),.94-.02*j)))
        if b:d.rectangle((4,0,25,7),fill=FL((234,226,208)))
        return im
    e=L(68,1);WHs(m,((-x,y,z),(x,y,z),(x,y,-z),(-x,y,-z)),e);WHs(m,((-x,-y,-z),(x,-y,-z),(x,-y,z),(-x,-y,z)),e);s=L(32,0);WHs(m,((x,-y,z),(x,-y,-z),(x,y,-z),(x,y,z)),s);WHs(m,((-x,-y,-z),(-x,-y,z),(-x,y,z),(-x,y,-z)),s);return m
COIN=dict(coin_1c=(1,(222,146,104),19.05),coin_5c=(5,(176,184,198),21.21),coin_10c=(10,(222,226,234),17.91),coin_25c=(25,(242,198,98),24.26))
def coin_a(v,c,back):
    im=Image.new('RGBA',(22,22),(0,0,0,0));d=ImageDraw.Draw(im);octa_(d,0,0,21,21,6,c,tn(c,.74))
    for a,b in(((6,0),(15,0)),((0,6),(6,0)),((0,15),(0,6))):d.line((*a,*b),fill=FL(lit(c,.55)))
    octa_(d,3,3,18,18,4,lit(c,.22),tn(c,.82));D=tn(c,.5)
    if back:sign(im,6,6,'leaf',D,c)
    else:num(im,11,8 if v>9 else 7,str(v),D,1,'c')
    return im
def coin5(n):
    v,c,mm=COIN[n];m=M2();r=mm*.1/2/.1685;z=1.3;k=r*6/11;WHs(m,((-r,-r,z),(r,-r,z),(r,r,z),(-r,r,z)),coin_a(v,c,0));WHs(m,((r,-r,-z),(-r,-r,-z),(-r,r,-z),(r,r,-z)),coin_a(v,c,1));e=r*.985;s=r*5/11;o=[(-s,-e),(s,-e),(e,-s),(e,s),(s,e),(-s,e),(-e,s),(-e,-s)]
    for i in range(8):
        a,b=o[i],o[(i+1)%8];ny=-(b[0]-a[0])/math.hypot(b[0]-a[0],b[1]-a[1]);q=tn(c,.82+.14*ny);im=Image.new('RGBA',(4,3));[im.putpixel((x,y),FL(tn(q,(.9 if x%2 else 1.05)))) for x in range(4) for y in range(3)]
        m.quad((a[0],a[1],z),(a[0],a[1],-z),(b[0],b[1],-z),(b[0],b[1],z),mat(WH,.3,0,.3,0,texture(im)),(0,0,0,1,1,1,1,0))
    return m
F35={'A':'.#.#.####.##.#','B':'##.#.###.#.###.','C':'.###..#..#...##','D':'##.#.##.##.###.','E':'####..##.#..###','G':'.###..#.##.#.##','I':'###.#..#..#.###','K':'#.##.###.#.##.#','L':'#..#..#..#..###','N':'##.#.##.##.##.#','O':'####.##.##.####','R':'##.#.###.#.##.#','S':'.###...#...###.'}
F35['P']='##.#.###.#..#..';F35['A']='.#.#.#####.##.#';F35['S']='.###...#...###.'
def t35(im,x,y,s,c,al='l'):
    if al=='r':x-=len(s)*4-1
    for ch in s:
        for i,b in enumerate(F35[ch]):
            if b=='#':im.putpixel((x+i%3,y+i//3),FL(c))
        x+=4
B57={'C':'01110 11011 11000 11000 11000 11011 01110','O':'01110 11011 11011 11011 11011 11011 01110','I':'11110 01100 01100 01100 01100 01100 11110','N':'10001 11001 11101 11111 10111 10011 10001'}
def t57(im,x,y,s,c):
    d=ImageDraw.Draw(im)
    for ch in s:
        for j,r in enumerate(B57[ch].split()):
            for i,b in enumerate(r):
                if b=='1':d.point((x+i,y+j),fill=FL(c))
        x+=6 if ch!='I' else 5
CARD=dict(classic=((106,162,214),'CLASSIC'),gold=((238,190,92),'GOLD'),black=((72,68,84),'BLACK'),sakura=((238,156,174),'PINK'))
def card_a(k,back):
    c,t=CARD[k];w,h=56,36;im=Image.new('RGBA',(w,h),FL(c));d=ImageDraw.Draw(im);R=lambda a,b,e,f,q:d.rectangle((a,b,e,f),fill=FL(q));W=(255,252,242)
    if not back:
        d.polygon([(30,0),(w,0),(w,h),(14,h)],fill=FL(lit(c,.13)));d.polygon([(44,0),(w,0),(w,h),(28,h)],fill=FL(lit(c,.24)))
        t57(im,5,4,'COIN',W);t35(im,5,13,'BANK',lit(c,.7));im.alpha_composite(coin_im(12),(39,4));R(5,20,13,26,(240,200,108));R(5,20,13,20,(255,232,166));R(5,26,13,26,(190,146,66));R(9,21,9,25,(196,152,70));R(5,23,13,23,(196,152,70))
        for g in range(4):
            for i in range(3 if g<3 else 4):R(17+g*8+i*2-(g==3)*1,23,17+g*8+i*2-(g==3)*1,24,W)
        t35(im,50,28,t,W,'r')
    else:
        R(0,5,w-1,11,(52,48,60) if k!='black' else (36,34,44));R(5,16,37,21,(252,247,234));[R(7+i*5,18,9+i*5,18,(170,160,176)) for i in range(6)];R(40,16,48,21,(255,253,246));R(42,18,46,19,(92,84,104));R(5,26,24,26,lit(c,.45));R(5,29,18,29,lit(c,.45));im.alpha_composite(coin_im(8,(246,206,112)),(42,25))
    d.line((1,0,w-2,0),fill=FL(lit(c,.5)));d.line((0,1,0,h-2),fill=FL(lit(c,.32)));d.line((1,h-1,w-2,h-1),fill=FL(tn(c,.72)));d.line((w-1,1,w-1,h-2),fill=FL(tn(c,.82)))
    for x,y in((0,0),(w-1,0),(0,h-1),(w-1,h-1)):im.putpixel((x,y),(0,0,0,0))
    return im
def card5(k):
    m=M2();c=CARD[k][0];x,y,z=14.28,9.03,.5;WHs(m,((-x,-y,z),(x,-y,z),(x,y,z),(-x,y,z)),card_a(k,0));WHs(m,((x,-y,-z),(-x,-y,-z),(-x,y,-z),(x,y,-z)),card_a(k,1));i=.5;j=.08
    for p,q in((((-x+i,y-j,z),(x-i,y-j,z),(x-i,y-j,-z),(-x+i,y-j,-z)),1.0),(((-x+i,-y+j,-z),(x-i,-y+j,-z),(x-i,-y+j,z),(-x+i,-y+j,z)),.64),(((x-j,-y+i,z),(x-j,-y+i,-z),(x-j,y-i,-z),(x-j,y-i,z)),.82),(((-x+j,-y+i,-z),(-x+j,-y+i,z),(-x+j,y-i,z),(-x+j,y-i,-z)),.82)):WHs(m,p,Image.new('RGBA',(2,2),FL(tn(c,q))))
    return m
IT={}
for i,(n,_,_2) in enumerate(BILL):IT[f'bill_{n}']=((lambda i=i:bill5(i)),BK);IT[f'pack_{n}']=((lambda i=i:pack5(i)),BK)
for n in COIN:IT[n]=((lambda n=n:coin5(n)),.337)
for n in CARD:IT['card_'+n]=((lambda n=n:card5(n)),CK)
def quads(m):
    ex.mats();o=[]
    for p,mt_,u in m.P['body']['q']:
        p=np.array(p,float);n=np.cross(p[1]-p[0],p[2]-p[1]);n/=np.linalg.norm(n);o.append((p,n,np.ones(4),mt_,u))
    return o
if __name__=='__main__':
    s=Image.new('RGB',(1720,1240),(150,150,156));K=6
    for i,b in enumerate(BILL):
        for q in(0,1):s.paste(bill_a(*b,q).resize((68*K,32*K),0),((i%2)*860+q*420+8,i//2*200+8))
    for i,k in enumerate(CARD):
        for q in(0,1):a=card_a(k,q).resize((56*K,36*K),0);s.paste(a,(i*350+8,620+q*226),a)
    for i,k in enumerate(COIN):
        for q in(0,1):a=coin_a(*COIN[k][:2],q).resize((132,132),0);s.paste(a,(i*290+q*140+8,1090),a)
    s.save('/tmp/m/cash.png');print({n:len(f().P['body']['q'])*2 for n,(f,_) in IT.items()})
