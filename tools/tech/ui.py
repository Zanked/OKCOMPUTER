"""Минималистичный интерфейс в стиле самого компьютера: холст 480x320 (x3), шрифт Майнкрафта, поверх — 3D-картинки."""
from PIL import Image,ImageDraw,ImageFilter
import numpy as np,math
RES=__import__('os').path.dirname(__import__('os').path.abspath(__file__))+'/../../src/main/resources/assets/retrotech/textures/gui/os/'
FNT={' ':['...']}
for l in open(__import__('os').path.dirname(__import__('os').path.abspath(__file__))+'/../../tools/puzzles/preview/font.txt',encoding='utf8').read().split('\n'):
    if len(l)>2:FNT[l[0]]=l[2:].split('/')
def low(**k):
    for c,g in k.items():FNT[c]=['']*4+g.split('/')
low(е='.XXX/X...X/XXXXX/X/.XXXX',e='.XXX/X...X/XXXXX/X/.XXXX',a='.XXX/....X/.XXXX/X...X/.XXXX',а='.XXX/....X/.XXXX/X...X/.XXXX',в='XXXX/X...X/XXXX/X...X/XXXX',з='XXXX/....X/.XXX/....X/XXXX',э='XXXX/....X/.XXXX/....X/XXXX',я='.XXXX/X...X/.XXXX/.X..X/X...X',ы='X....X/X....X/XXX..X/X..X.X/XXX..X',ь='X/X/XXXX/X...X/XXXX',ж='X.X.X/X.X.X/.XXX/X.X.X/X.X.X',д='..XX/.X.X/.X.X/.X.X/XXXXX/X...X',л='..XXX/.X..X/.X..X/.X..X/X...X',г='XXXX/X/X/X/X',ч='X...X/X...X/.XXXX/....X/....X',у='X...X/X...X/X...X/.XXXX/....X/XXXX',ю='X..XX/X.X..X/XXX..X/X.X..X/X..XX',м='X...X/XX.XX/X.X.X/X...X/X...X',и='X...X/X..XX/X.X.X/XX..X/X...X',н='X...X/X...X/XXXXX/X...X/X...X',к='X..X/X.X/XX/X.X/X..X',т='XXXXX/..X/..X/..X/..X',п='XXXXX/X...X/X...X/X...X/X...X',о='.XXX/X...X/X...X/X...X/.XXX',с='.XXX/X...X/X/X...X/.XXX',р='XXXX/X...X/X...X/XXXX/X/X',х='X...X/.X.X/..X/.X.X/X...X',ц='X..X/X..X/X..X/X..X/XXXXX/....X',ш='X.X.X/X.X.X/X.X.X/X.X.X/XXXXX',щ='X.X.X/X.X.X/X.X.X/X.X.X/XXXXXX/.....X')
FNT['й']=['','','.X.X','..X']+FNT['и'][4:];FNT['ё']=['','','.X.X','']+FNT['е'][4:];FNT['б']=['','','.XXXX','X','XXXX','X...X','X...X','X...X','.XXX'];FNT['ф']=['','','..X','..X','.XXX','X.X.X','X.X.X','.XXX','..X','..X']
def cap(**k):
    for c,g in k.items():FNT[c]=['','']+g.split('/')
cap(Д='..XX/.X.X/.X.X/.X.X/.X.X/XXXXX/X...X',Л='..XXX/.X..X/.X..X/.X..X/.X..X/.X..X/X...X',В='XXXX/X...X/X...X/XXXX/X...X/X...X/XXXX',Б='XXXXX/X/X/XXXX/X...X/X...X/XXXX',Е='XXXXX/X/X/XXX/X/X/XXXXX',У='X...X/X...X/X...X/.XXXX/....X/....X/.XXX',Я='.XXXX/X...X/X...X/.XXXX/..X.X/.X..X/X...X',Г='XXXXX/X/X/X/X/X/X',П='XXXXX/X...X/X...X/X...X/X...X/X...X/X...X',Ф='..X/.XXX/X.X.X/X.X.X/X.X.X/.XXX/..X',И='X...X/X...X/X..XX/X.X.X/XX..X/X...X/X...X',Т='XXXXX/..X/..X/..X/..X/..X/..X',Ь='X/X/X/XXXX/X...X/X...X/XXXX',Ч='X...X/X...X/X...X/.XXXX/....X/....X/....X')
for c,g in {'К':'X...X/X..X/X.X/XX/X.X/X..X/X...X','0':'.XXX/X...X/X..XX/X.X.X/XX..X/X...X/.XXX','1':'..X/.XX/..X/..X/..X/..X/XXXXX','2':'.XXX/X...X/....X/..XX/.X/X...X/XXXXX','3':'.XXX/X...X/....X/..XX/....X/X...X/.XXX','4':'...XX/..X.X/.X..X/X...X/XXXXX/....X/....X','5':'XXXXX/X/XXXX/....X/....X/X...X/.XXX','6':'..XX/.X/X/XXXX/X...X/X...X/.XXX','7':'XXXXX/X...X/....X/...X/..X/..X/..X','T':'XXXXX/..X/..X/..X/..X/..X/..X','F':'XXXXX/X/X/XXX/X/X/X','G':'.XXXX/X/X/X..XX/X...X/X...X/.XXX','Y':'X...X/.X.X/..X/..X/..X/..X/..X','f':'..XX/.X/XXXX/.X/.X/.X/.X','t':'.X/.X/XXX/.X/.X/.X/..X','З':'.XXX/X...X/....X/..XX/....X/X...X/.XXX','[':'XX/X/X/X/X/X/XX',']':'XX/.X/.X/.X/.X/.X/XX'}.items():FNT[c]=['','']+g.split('/')
FNT[',']=['']*7+['X','X','X'];BLD=dict(FNT)
def bl(o,**k):
    for c,g in k.items():BLD[c]=['']*o+g.split('/')
bl(4,ш='X..X..X/X..X..X/X..X..X/X..X..X/XXXXXXX',щ='X..X..X/X..X..X/X..X..X/X..X..X/XXXXXXXX/.......X',ж='X..X..X/.X.X.X/..XXX/.X.X.X/X..X..X',м='X....X/XX..XX/X.XX.X/X....X/X....X',ю='X..XXX/X.X...X/XXX...X/X.X...X/X..XXX',ы='X.....X/X.....X/XXXX..X/X...X.X/XXXX..X',я='.XXXXX/X....X/.XXXXX/.X...X/X....X',д='..XXX/.X..X/.X..X/.X..X/XXXXXX/X....X',и='X....X/X..XXX/X.X..X/XX...X/X....X',к='X...X/X..X/XXX/X..X/X...X')
bl(2,ф='...X/...X/.XXXXX/X..X..X/X..X..X/.XXXXX/...X/...X',Ф='...X/.XXXXX/X..X..X/X..X..X/X..X..X/.XXXXX/...X',й='..XX//X....X/X..XXX/X.X..X/XX...X/X....X',Д='...XXX/..X..X/..X..X/..X..X/.X...X/XXXXXXX/X.....X',Ш='X..X..X/X..X..X/X..X..X/X..X..X/X..X..X/X..X..X/XXXXXXX',М='X.....X/XX...XX/X.X.X.X/X..X..X/X.....X/X.....X/X.....X',Ж='X..X..X/X..X..X/.X.X.X/..XXX/.X.X.X/X..X..X/X..X..X')
CIR=lambda d:[(lambda q:int(d/2) if q<0 else max(0,math.ceil(d/2-math.sqrt(q)-.5)))((d/2)**2-(i+.5-d/2)**2) for i in range((d+1)//2)]
INK,MUT,SOFT,LINE,SIDE,BLUE,GREEN,RED,ORG,BG='1D1D1F','86868B','B4B4BA','E6E6EB','F3F3F6','0A7AFF','34C759','FF3B30','FF9500','FFFFFF'
def hx(c,a=255):return c if isinstance(c,tuple) else tuple(int(c[i:i+2],16) for i in(0,2,4))+(a,)
COR={1:[1],2:[2,1],3:[3,1,1],4:[4,2,1,1],5:[5,3,2,1,1]}
def corner(r,h):
    if r in COR:return COR[r]
    o=[]
    for i in range(r):dy=i+.5-r;o.append(max(0,math.ceil(r-math.sqrt(r*r-dy*dy)-.5)))
    return o
def pic3(n,shadow=.34):
    a=np.asarray(Image.open(f'/tmp/g9/{n}.png').convert('RGBA')).astype(float);h,w=a.shape[:2];al=a[...,3]/255;mx=a[...,:3].max(-1);dark=((mx<60)&(al<.985))|(mx<10)
    Y,X=np.mgrid[0:h,0:w];f=np.clip((h-Y)/(h*.09),0,1)*np.clip(X/(w*.12),0,1)*np.clip((w-X)/(w*.12),0,1);al=np.where(dark,np.clip(al-.10,0,1)*shadow*f,al);a[...,:3]=np.where(dark[...,None],np.array([30,30,60.]),a[...,:3]);a[...,3]=al*255;return Image.fromarray(a.round().astype(np.uint8))
class S:
    def __init__(s,bg='F5F5F7',W=480,H=320):s.W,s.H=W,H;s.big=Image.new('RGBA',(W*3,H*3),hx(bg)) if isinstance(bg,str) else bg.convert('RGBA').resize((W*3,H*3),0);s.new()
    def new(s):s.l=Image.new('RGBA',(s.W,s.H),(0,0,0,0));s.d=ImageDraw.Draw(s.l);s.dirty=False
    def flush(s):
        if s.dirty:s.big.alpha_composite(s.l.resize((s.W*3,s.H*3),0));s.new()
    def rows(s,x,y,w,h,r,c,cor=15):
        c=hx(c);s.dirty=True
        if c[3]<255:s.flush();s.dirty=True
        p=CIR(h) if r>=h//2 and h>2 else corner(min(r,h//2),h) if r else []
        for j in range(h):
            k=min(j,h-1-j);q=p[k] if k<len(p) else 0;top=j<h/2;a=q if cor&(1 if top else 4) else 0;b=q if cor&(2 if top else 8) else 0;s.d.line((x+a,y+j,x+w-1-b,y+j),fill=c)
        if c[3]<255:s.flush()
    def box(s,x,y,w,h,r,c,e=None,cor=15):
        if e:s.rows(x,y,w,h,r,e,cor);s.rows(x+1,y+1,w-2,h-2,max(0,r-1),c,cor)
        else:s.rows(x,y,w,h,r,c,cor)
    def shadow(s,x,y,w,h,r=6,a=60,blur=22,dy=8):
        s.flush();m=Image.new('L',(s.W,s.H),0);ImageDraw.Draw(m).rounded_rectangle((x,y+dy//2,x+w-1,y+h+dy//2),r,fill=a);o=Image.new('RGBA',(s.W,s.H),(20,20,50,0));o.putalpha(m.filter(ImageFilter.GaussianBlur(blur/3)));s.l=o;s.d=ImageDraw.Draw(o);s.dirty=True;s.flush()
    def tw(s,t,b=False,k=1):return sum((max(len(q) for q in (BLD if b else FNT)[c])+1+(1 if b else 0)) for c in t)*k-k
    def t(s,x,y,t,c=INK,b=False,k=1,al='l'):
        w=s.tw(t,b,k);x=x-w//2 if al=='c' else x-w if al=='r' else x;c=hx(c);s.dirty=True
        for ch in t:
            g=(BLD if b else FNT)[ch]
            for j,r in enumerate(g):
                for i,v in enumerate(r):
                    if v=='X':s.d.rectangle((x+i*k,y+j*k,x+(i+(1 if b else 0))*k+k-1,y+j*k+k-1),fill=c)
            x+=(max(len(q) for q in g)+1+(1 if b else 0))*k
        return x
    def btn(s,x,y,w,h,t,c=BLUE,tc='FFFFFF',b=True):s.box(x,y,w,h,h//2,c);s.t(x+w//2,y+h//2-4,t,tc,b,al='c')
    def pill(s,x,y,w,k,c=BLUE,h=3,bg='E6E6EB'):
        s.box(x,y,w,h,h//2,bg)
        if k>0:s.box(x,y,max(h,int(w*k)),h,h//2,c)
    def img(s,im,x,y,w,shadow=.34,crop=None):
        """3D-картинка: x,y,w в единицах холста"""
        s.flush();im=pic3(im,shadow) if isinstance(im,str) else im
        if crop:im=im.crop(tuple(int(v*im.width) for v in crop))
        h=round(w*3*im.height/im.width);im=im.resize((w*3,h),Image.LANCZOS);o=Image.new('RGBA',s.big.size,(0,0,0,0));o.paste(im,(round(x*3),round(y*3)));s.big.alpha_composite(o)
    def pix(s,n,cx,by,sh=True,sc='1E2A50',a=34):
        """пиксельная 3D-картинка: cx — середина, by — низ"""
        i=Image.open(f'/tmp/g9/p_{n}.png');w,h=i.size;x=cx-w//2;s.flush()
        if sh:
            q=int(w*.40);r=max(2,w//22)
            for k in range(-r,r+1):m=int(q*math.sqrt(max(0,1-(k/(r+.5))**2)));o=Image.new('RGBA',(m*2,1),hx(sc,a));s.l.alpha_composite(o,(cx-m,by-1+k)) if m else None
            s.dirty=True;s.flush()
        s.l.alpha_composite(i,(x,by-h));s.dirty=True
    def lights(s,x,y):
        for i,c in enumerate(('FF5F57','FEBC2E','28C840')):s.box(x+i*10,y,7,7,3,c)
    def art(s,x,y,rows,c):
        s.dirty=True
        for j,r in enumerate(rows):
            for i,v in enumerate(r):
                if v!='.':s.d.point((x+i,y+j),fill=hx(c))
    def save(s,p):s.flush();s.big.convert('RGB').save(p)
I=dict(home=['....#....','...###...','..#####..','.#######.','#########','.#######.','.###.###.','.###.###.','.###.###.'],book=['.###.###.','#########','####.####','####.####','####.####','####.####','####.####','.###.###.','....#....'],
 story=['.#######.','#########','#..#..#.#','#########','.#######.','..##.....','..#......'],rule=['#########','#.......#','#.#####.#','#.......#','#.####..#','#.......#','#.###...#','#.......#','#########'],
 game=['..#...#..','.#######.','##.###.##','#...##.##','##.###.##','#########','##.....##'],play=['##....','####..','######','######','####..','##....'],spk=['...#...','..##.#.','####..#','####..#','####..#','..##.#.','...#...'],
 tick=['......#','.....##','#...##.','##.##..','.###...','..#....'],chev=['#..','.#.','..#','.#.','#..'],back=['..#','.#.','#..','.#.','..#'],ear=['..###..','.#...#.','#.....#','#.....#','##...##','##...##','##...##'],mic=['.###.','.###.','.###.','#.#.#','#...#','.###.','..#..','.###.'],star=['...#...','..###..','#######','.#####.','.##.##.','##...##'],
 lock=['..###..','.#...#.','.#...#.','#######','#######','#######','#######'],flag=['######.','######.','#######','######.','######.','#......','#......','#......'])
