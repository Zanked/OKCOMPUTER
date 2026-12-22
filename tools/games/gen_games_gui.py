"""Картинки аддона «Игры» вне самой игры: значки для ParanoidOS, обложка и баннер магазина, дискета (текстура и модель).
Пишет textures/gui/games.png + GamesArt.java, textures/item/disc_*.png + модели предметов."""
import r3
r3.W=600
from kit import *
from uikit import pack
import cakes_scene as C,lids_scene as L,granny_scene as N
from cakes_scene import *
import json,pickle
OUT=REPO+'src/games/resources/assets/retrotech_games/';JAVA=REPO+'src/games/java/com/retrotech/games/client/GamesArt.java';S={}
# ---------------------------------------------------------------- значки 28x28 — как у остальных приложений
def hx(s):return tuple(int(s[i:i+2],16) for i in(0,2,4))
BAYER=[[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]]
def dq(v,x,y,st=8):return max(0,min(255,int(math.floor(v/st+(BAYER[y&3][x&3]+.5)/16)*st)))
def mixt(a,b,t):return tuple(int(round(a[i]+(b[i]-a[i])*t)) for i in range(3))
_a=Image.open(REPO+'src/main/resources/assets/retrotech/textures/gui/os/atlas.png').convert('RGBA')
import re
u,v=map(int,re.search(r'APP_FOOD = new Sprite\((\d+), (\d+)',open(REPO+'src/main/java/com/retrotech/client/os/gen/OsAtlas.java').read()).groups())
SQ=[[_a.getpixel((u+x,v+y))[3]>0 for x in range(28)] for y in range(28)]                                  # та же форма плитки
def tile28(top,bottom):
    im=Image.new('RGBA',(28,28),(0,0,0,0));px=im.load();top,bottom=hx(top),hx(bottom)
    for y in range(28):
        c=mixt(top,bottom,y/27)
        for x in range(28):
            if SQ[y][x]:px[x,y]=(dq(c[0],x,y),dq(c[1],x,y),dq(c[2],x,y),255)
    m=lambda x,y,c,t:px.__setitem__((x,y),(*mixt(px[x,y][:3],c,t),255))
    for x in range(28):
        ys=[y for y in range(28) if SQ[y][x]];m(x,ys[0],(255,)*3,.45);m(x,ys[0]+1,(255,)*3,.15);m(x,ys[-1],(0,0,0),.22)
    for y in range(28):
        xs=[x for x in range(28) if SQ[y][x]];m(xs[0],y,(0,0,0),.12);m(xs[-1],y,(0,0,0),.12)
    return im
def art(rows,pal):
    im=Image.new('RGBA',(max(map(len,rows)),len(rows)),(0,0,0,0))
    for j,r in enumerate(rows):
        for i,ch in enumerate(r):
            if ch in pal:im.putpixel((i,j),(*hx(pal[ch]),255))
    return im
def icon28(top,bottom,motif):
    im=tile28(top,bottom);x,y=(28-motif.width)//2,(28-motif.height)//2;sh=Image.new('RGBA',motif.size,(0,0,0,0));sh.paste((0,0,0,70),(0,0),motif.getchannel('A').point(lambda v:255 if v else 0));im.alpha_composite(sh,(x,y+1));im.alpha_composite(motif,(x,y));return im
PAD=art(['....WWW....WWW....','..WWWWWWWWWWWWWW..','.WWWWWWWWWWWWWWWW.','.WWWkWWWWWWWWrWWW.','WWWWkWWWWWWWWWWWWW','WWkkkkkWWWWWyWbWWW','WWWWkWWWWWWWWWWWWW','WWWWkWWWWWWWWgWWWW','WWWWWWWWWWWWWWWWWW','WWWWWwwwwwwwwWWWWW','WWWWwwwwwwwwwwWWWW','WWWw..........wWWW','.WWw..........wWW.'],{'W':'FFFFFF','w':'E8E2F6','k':'6A4FD0','r':'F0506E','y':'FFC02E','b':'4AA6F0','g':'46C07A'})
CAKE=art(['........gg......','.......g........','......rrr.......','.....rRRrr......','.....rrrrr......','..WW..rrr..WW...','.pppppppppppppp.','pPpppppppppppppp','ppppppppppppppPp','ppwpppwppppwpppp','bpwbppwbppbwbppb','bbbbpbbbbpbbbbbb','cccccccccccccccc','bBbbbbbbBbbbbbBb','bbbbbbbbbbbbbbbb','WWWWWWWWWWWWWWWW'],{'g':'5C9A3A','r':'E22B4C','R':'FF9FB2','W':'FFFFFF','p':'FF9CC0','P':'FFD0E2','w':'F07FA8','b':'F2C27C','B':'DDA45C','c':'FFF6E4'})
LIDP=art(['..w..........w..','.wpw........wpw.','.wppw..yy..wppw.','.wWWWWWyyWWWWWw.','..WWWWWWWWWWWW..','.WWWWWWWWWWWWWW.','WWWWWWWWWWWWWWWW','WWkkWWWWWWWWkkWW','WrrWWkWkkWkWWrrW','wwwwwwkwwkwwwwww','WWWWWWWWWWWWWWWW','.vvvvvvvvvvvvvv.'],{'W':'F6F2FF','w':'D3CBEC','p':'FF9DB4','y':'FFC93C','k':'4A3F78','r':'FFA9BE','v':'A79BD0'})
GRAN=art(['....ff...ff.....','....yy...yy.....','....ww...bb.....','..PPPPPPPPPPPP..','..pPpppPppPppp..','..pbbpbbbpbbbp..','..bBbbbbbbbBbb..','..cccccccccccc..','..ssssssssssss..','..sSssssssSsss..','..cccccccccccc..','..kkkkkkkkkkkk..','..kKkkkkkkKkkk..','.WWWWWWWWWWWWWW.'],{'f':'FFE27A','y':'FFB43C','w':'7CC4F2','P':'FFC2DA','p':'FF9CC0','b':'A9E6CB','B':'86D2B0','c':'FFF6E8','s':'FF7F9F','S':'E8688A','k':'8A5638','K':'6E4028','W':'FFFFFF'})
S['APP']=icon28('A98CF6','6A4AD6',PAD);S['DISC_0']=icon28('FFC2D6','F0628E',CAKE);S['DISC_1']=icon28('8F7CE0','4A3A9C',LIDP);S['DISC_2']=icon28('9ADCCB','3F9484',GRAN)
KUR=art(['......oo..oo....','......oPooPo....','......orrrro....','.RRR..okookoWW..','.RwR..owffwoW...','.RRRooooooo.W...','..oooooooooww...','.oo.ooooo..W....','.o..ooooo..W....','....oo.oo..W....','.RRRRRRRRRRRW...','.kkk.......kkk..','.kwk.......kwk..','.kkk.......kkk..'],{'o':'F2A05A','P':'FFB3C6','r':'E8384C','R':'E8384C','w':'FFFFFF','W':'D8D4EA','k':'3A2A4C','f':'FF8FA8'})
S['DISC_3']=icon28('8CE0FF','3E6ED0',KUR)
BMB=art(['..............y...','.............yWy..','...........k..y...','..#.....#..k......','.###...###.k......','.#########.k......','.##########.......','############......','##WW##WW####......','##Wk##Wk####......','#p##pp##p###......','.###########......','..#########.......','...#######........'],{'#':'4A3A8C','W':'FFFFFF','k':'8C6CF0','y':'FFE27A','p':'FF8FA8'})
S['DISC_4']=icon28('FFD98A','F08A34',BMB)
KRT=art(['....oo......oo....','....oPo....oPo....','....RRRRWWRRRR....','....RRRRWWRRRR....','....okkooookko....','....oooowwoooo....','.kkk.oowffwoo.kkk.','.kkkRRRRRRRRRRkkk.','.kKkRyRRWWRRyRkKk.','.kKkRRRRWWRRRRkKk.','.kkkwwwwwwwwwwkkk.','.kkk..........kkk.'],{'o':'F2A05A','P':'FFB3C6','R':'E8384C','W':'FFFFFF','w':'FFFFFF','k':'3A2A4C','K':'B4AED0','y':'FFE27A','f':'FF8FA8'})
S['DISC_5']=icon28('D4F28A','4FA83E',KRT)
TWR=art(['.....oo...oo....','.....oPoooPo....','.wwwwoookooko...','.wwwwoowwfwwo...','.wwwwwooowooo...','..gg...gg.......','..gPgggPg.......','..gkgggkggGGGG..','..gwwfwwggGGGGg.','...gwwwgggGGGg..','.....bb...bb....','.....bPbbbPb....','.BBBBbkbbbkb....','.BBBBbwwfwwbb...','..BBBbbwwwbb....'],{'o':'FBE8CC','w':'FFFFFF','P':'FF9DB8','k':'2A1710','f':'E8607E','g':'98A4BE','G':'727E9C','b':'F2953F','B':'D2712A'})
S['DISC_6']=icon28('FFB48A','D8508C',TWR)
PNB=art(['......WWWW......','....WWWBBBBB....','...WWWBBBBBBB...','..WWWBBBBBBBBB..','..WWBBBBBBBBBB..','..BBBBBBBBBBBb..','..BBBBBBBBBBbb..','...BBBBBBBBbb...','....BBBBBbbb....','......bbbb......','.oo..........oo.','oooodoo..oodoooo','oyoodooWWoodooyo','.oooddoWWoddooo.','...oooWWWWooo...'],{'W':'FFFFFF','B':'B4C2EA','b':'7282B8','o':'F2953F','d':'C8661E','y':'FFE27A'})
S['DISC_7']=icon28('7CC8FF','3A3AB8',PNB)
# ---------------------------------------------------------------- кадры цеха: обложка и широкий баннер
def stage(k,lang):
    s=new();static(s,lang);s.f*=k
    for i,x in enumerate((X1,X2,X3)):
        for a in(-1,1):ear(s,x,MC[i],a,ZF)
    spoon(s);press(s,'flower');claw(s)
    for j,c in enumerate(('choc','pink','mint')):tankfill(s,c,X2+(j-1)*.58)
    for w in'ab':chefpart(s,w,['body','leg_l','leg_r','head','ear_l','ear_r','arm_l','arm_r'],2)
    courierpart(s,['scooter','wheel_f','wheel_b','stem','bar','body','leg_l','leg_r','head','ear_l','ear_r','cap','arm_l','arm_r','bag','tail','tail_tip'],2)
    def at(fn,x,*a,y=BY,m=1):
        q=new();fn(q,*a)
        for P,UV,ti,n,e,al,two,cast in q.polys:s.poly(P*m+np.array([x,y,BZ]),UV,q.tx[ti],n,e,al,two,cast)
    for x,sh,c,d in((X1,'flower',None,None),(X2,'round','pink',None),(X3,'square','choc','cherry')):
        at(pl,x);at(sponge,x,sh)
        if c:at(icing,x,sh,c);at(drips,x,sh,c)
        if d:at(decor,x,sh,d)
    q=new();stream(q,'pink')
    for P,UV,ti,n,e,al,two,cast in q.polys:s.poly(P*np.array([1,.34,1])+np.array([X2,BY+.7,BZ]),UV,q.tx[ti],n,e,al,two,cast)
    at(box,X4,m=.42);at(bow,X4,y=BY+1.22*.42,m=.42)
    from ui_cakes import S as U                                      # мордочки на экранах
    for i,(x,f) in enumerate(((X1,2),(X2,3),(X3,3))):t=img2tex(U[f'FACE_{i*8+f}']);s.poly([(x-.68,3.22,ZF+.01),(x+.68,3.22,ZF+.01),(x+.68,2.74,ZF+.01),(x-.68,2.74,ZF+.01)],[(0,0),(34,0),(34,12),(0,12)],t,(0,0,1),emi=1.1,cast=False)
    s.lamps=LAMPS;s.render(ext=8,ao=.5,aor=.36,bloom=.5);return Image.fromarray(s.img.astype('uint8')).convert('RGBA')
cx=r3.W//2
def crop(im,k,ox,oy,w,h):x=int(cx+(ox-240)*k-w/2);y=int(160+(oy-160)*k-h/2);return im.crop((x,y,x+w,y+h))
for i,l in enumerate(('ru','en')):                                        # надписи на машинах — на языке игрока
    S[f'COVER_{i}']=crop(stage(.8,l),.8,187,145,132,88);S[f'HERO_{i}']=stage(.66,l).crop((600-420-142,71,600-142,71+128));S[f'THUMB_{i}']=crop(stage(.62,l),.62,316,160,96,56)
# ---- вечернее кафе и кухня: надписей в кадре нет, картинка одна на оба языка
def put(s,fn,p,k=(1,1,1),M=np.eye(3)):
    q=C.new();fn(q)
    for P,UV,ti,n,e,al,two,cast in q.polys:s.poly((P*np.array(k,float))@M.T+np.array(p,float),UV,q.tx[ti],M@n,e,al,two,cast)
def shot(m,s,k,**kw):s.f*=k;s.lamps=m.LAMPS;s.render(ext=9,sun=m.SUNL,suncol=m.LIGHT_['suncol'],up=m.LIGHT_['up'],dn=m.LIGHT_['dn'],ao=.5,aor=.36,**kw);return Image.fromarray(s.img.astype('uint8')).convert('RGBA')
def lids(k,eye=None,yaw=0,pitch=None):
    s=L.new()
    if eye:s.eye=np.array(eye,float);s.R=rx(-pitch)@ry(-yaw)
    L.static(s);[L.bulbs(s,q) for q in range(4)];L.matre(s,L.BOD+L.HED+['arm_l','arm_r'],2);D=dict(L.DISH);up={1:'happy',10:'happy'};show={4:'tar',8:'fish',12:'don',15:'sun'}
    for i in range(18):
        x,z=L.cell(i%6,i//6);p=(x,0,z);put(s,L.plate0,p);f=up.get(i,'sleep');lid=lambda q:(dome(q),lear(q,-1),lear(q,1),lface(q,f))
        if i in up:
            for r0,c in((.70,'FFE27A'),(.63,'FFF6C8')):s.disc(x,.056+(.7-r0)*.05,z,r0,flat(c),n=20,emi=1.02)
            put(s,L.plate0,(x,.06,z));put(s,D['cup'],(x,.12,z));sg=1 if i==1 else -1;put(s,lid,(x+sg*.08,1.25,z-.2),M=rz(sg*.24)@rx(-.30))
        elif i in show:put(s,D[show[i]],(x,.065,z))
        else:put(s,lid,(x,.055,z))
    return shot(L,s,k,cen=(0,0,-.5),bloom=.75)
def granny(k,eye=None,yaw=0,pitch=None):
    s=N.new()
    if eye:s.eye=np.array(eye,float);s.R=rx(-pitch)@ry(-yaw)
    N.all_(s);N.granny(s,N.BOD+N.HED+['arm_l','arm_r'],2);put(s,N.fish,(.35,3.98,N.ZW+.1))
    def cake(fl,p,k,top=False):
        for i,f in enumerate(fl):put(s,lambda q:N.layer(q,f),(p[0],p[1]+i*(N.LH+N.CH)*k[1],p[2]),k);put(s,N.cream,(p[0],p[1]+(i*(N.LH+N.CH)+N.LH)*k[1],p[2]),k)
        if top:put(s,N.topping,(p[0],p[1]+(len(fl)*(N.LH+N.CH)-.02)*k[1],p[2]),k)
    cake(('van','straw','mint','choc'),(N.CP[0],N.CP[1]+.28,N.CP[2]),(1,1,1),True)
    for x,fl in zip(N.SX,(('lem','choc','straw','blue'),('van','mint','lem','straw'),('van','straw','choc','lem'))):cake(fl,(x,N.SY[0]+.05,N.ZW+.4),(.434,.7,.434))
    put(s,lambda q:(dome(q,N.GK,N.GC),lear(q,-1,N.GK,N.GC),lear(q,1,N.GK,N.GC),lface(q,'peek',N.GK)),(N.QP[0],1.12,N.QP[2]),M=ry(-.22));return shot(N,s,k,cen=(0,1.5,-1),bloom=.5)
def cut(im,x,y,w,h):return im.crop((x,y,x+w,y+h))
S['COVER_2']=cut(lids(.72),246,112,132,88);S['HERO_2']=cut(lids(.62),52,66,420,128);S['THUMB_2']=cut(lids(.52),262,120,96,56)
S['COVER_3']=cut(granny(.74),228,82,132,88);S['HERO_3']=cut(granny(.66),84,86,420,128);S['THUMB_3']=cut(granny(.52),240,104,96,56)
# ---- неоновая улица «Котика-курьера»
import courier_things as K
def courier(m,k,x0=0.,fx=2.2,things=(('block',-1,-6.5),('long',1,-13)),order=(0,1,2,3)):
    q=K.new();q.f*=k
    def add(g,o):
        for P,UV,ti,n,e,a,two,cast in g.polys:q.poly(P+np.array(o,float),UV,g.tx[ti],n,e,a,two,cast)
    for i,v in enumerate(order):
        g=K.new();K.SEG[m](g,v);a=K.new();K.mirror(g,a);b=K.new();K.road_neon(b)
        for z in(a,g,b):add(z,(0,0,6-16*i))
    for kind,l,z in things:g=K.new();K.thing(kind,m)(g);add(g,(l*2.2,0,z))
    for i in range(4):g=K.new();K.fish(g);add(g,(fx,.75,-2.4-i*1.5))
    q.cat((x0,.0,-1.2),scale=1.6/32,T=catT('ginger','food'),hide=('lids','parcel'),yaw=.12,roll=-.06,rot={'head':(.02,-.5,.06)});sk=np.clip(K.SKY[m](),0,255);y0=K.HZ-105;w=r3.W;o=(K.SW-w)//2;bg=cv2.warpAffine(sk.astype(np.float32),np.float32([[k,0,w/2-(o+w/2)*k],[0,k,160-(y0+160)*k]]),(w,320),flags=cv2.INTER_NEAREST,borderMode=cv2.BORDER_REPLICATE)
    q.lamps=[(x0,1.3,.4,(.7,.66,.66),2.8)];q.render(bg=bg,ext=24,cen=(0,2,-14),bloom=.6,**{a:b for a,b in K.LIGHTS[m].items() if a in('sun','suncol','up','dn','ao','aor')});return Image.fromarray(np.clip(q.img,0,255).astype('uint8')).convert('RGBA')
_k=courier('neon',.92);S['COVER_4']=cut(_k,212,92,132,88);S['HERO_4']=cut(courier('neon',1.0,1.5,-.2,(('block',1,-7),('long',0,-14),('low',-1,-9))),66,84,420,128);S['THUMB_4']=cut(courier('neon',.70),238,116,96,56)
# ---- сад «Бомберов» в разгар битвы
import bombers_things as Q
def bombers(k,ox=0.,oz=0.):
    s=Q.nw();s.f*=k;s.eye=s.eye+np.array([ox,0,oz]);Q.arena_garden(s);r=random.Random(12);bx,bz=1,0
    def put(q,o=(0,0,0),M=np.eye(3),m=1):Q.put(s,q,o,M,m)
    keep={(6,4),(3,4),(4,4),(5,4),(7,4),(8,4),(6,2),(6,3),(6,5),(6,6),(2,6),(8,2),(9,6),(2,2),(4,6),(10,4),(7,8),(0,4),(4,2),(3,8),(2,7),(8,3),(9,7),(2,3),(3,6),(1,6),(9,2),(8,6),(10,6)}
    for y in range(9):
        for x in range(11):
            if y%2 and x%2 or min(x,10-x)+min(y,8-y)<=1 or(x,y) in keep or r.random()<.2:continue
            q=Q.nw();Q.crate(q,'garden',(x+y)%2);put(q,(x-5,0,y-4))
    for dx,dz,n,a in((-1,0,3,math.pi),(1,0,2,0),(0,-1,2,math.pi/2),(0,1,2,-math.pi/2)):
        for i in range(1,n+1):q=Q.nw();Q.blast(q,'garden','e' if i==n else 'h');put(q,(bx+dx*i,0,bz+dz*i),ry(a),1.08)
    q=Q.nw();Q.blast(q,'garden','c');put(q,(bx,0,bz),m=1.15);T=rx(-.52)
    for x,z,i in((-1,2,0),(5,0,1),(2,4,2),(-5,0,3)):
        q=Q.nw();Q.bomb(q,Q.SEATC[i]);[Q.tailp(q,Q.SEATC[i],j) for j in range(3)];p=Q.nw();Q.spark(p,0);Q.put(q,p,Q.TAILP[3]);put(q,(x,0,z),T,1.1);q=Q.nw();Q.dashring(q,Q.SEATC[i]);put(q,(x,0,z))
    up={'arm_l':(-2.75,0,.12),'arm_r':(-2.75,0,-.12)};run=lambda k:{'leg_l':(.8*k,0,0),'leg_r':(-.8*k,0,0),'arm_l':(-.8*k,0,0),'arm_r':(.8*k,0,0),'head':(0,-.25*k,0)}
    for x,z,i,yaw,rot,hat_ in((-3,2,0,.75,run(1),2),(3,-2,1,.1,up,0),(4,2,2,-.65,run(-1),9),(-3,-2,3,.35,{'arm_l':(-2.6,0,.5)},6)):
        q=Q.nw();Q.disc(q,i);put(q,(x,0,z));s.cat((x,0,z),scale=2.05/32,yaw=math.pi+yaw,T=catT(Q.COATS[i],('food','games','tools','food')[i]),hide=('lids','parcel','scooter')+(('cap',) if hat_ else ()),rot=rot,M0=T);H=T@ry(math.pi+yaw)
        if hat_:h=Q.nw();Q.hat(h,hat_);put(h,tuple(np.array((x,0,z))+H@np.array((0,26,.5))*2.05/32),H@ry(math.pi),2.05/32)
        if rot is up:q=Q.nw();Q.bomb(q,Q.SEATC[1]);put(q,tuple(np.array((x,0,z))+T@np.array((0,1.72,0))),T)
    for x,z,i in((-1,-2,1),(-2,4,0),(5,3,2)):q=Q.nw();Q.item(q,i);put(q,(x,.5,z),rx(-.8))
    for _ in range(24):q=Q.nw();Q.plank(q,'garden');put(q,(bx+r.uniform(-3.6,2.8),r.uniform(.5,1.7),bz+r.uniform(-2.4,2.4)),ry(r.uniform(0,6))@rx(r.uniform(0,6)))
    s.lamps=[(bx,1.2,bz,(1.0,.55,.18),3.2)];s.render(ext=13,cen=(0,0,-1),sm=2200,bloom=.4,**{a:b for a,b in Q.BL['garden'].items() if a!='bounce'});return Image.fromarray(np.clip(s.img,0,255).astype('uint8')).convert('RGBA')
S['COVER_5']=cut(bombers(.86),196,92,132,88);w5=r3.W;S['HERO_5']=cut(bombers(1.12,-.6),(w5-420)//2,92,420,128);S['THUMB_5']=cut(bombers(.62),206,112,96,56)
# ---- свора «Кото-ралли»: кадры самой игры, их снимает проверочная программа race.Poster
def pic(n,x,y,w,h):return cut(Image.open(f'{HERE}art/art_race_{n}.png').convert('RGBA'),x,y,w,h)
S['COVER_6']=pic('cover',174,132,132,88);S['HERO_6']=pic('hero',42,120,420,128);S['THUMB_6']=pic('thumb',192,142,96,56)
for g,q in(('tower',7),('pinball',8)):
    for n in('cover','hero','thumb'):
        x,y,w,h={'cover':(174,116,132,88),'hero':(30,96,420,128),'thumb':(192,132,96,56)}[n];S[f'{n.upper()}_{q}']=cut(Image.open(f'{HERE}art/art_{g}_{n}.png').convert('RGBA'),x,y,w,h)
# слева баннер темнеет — под текст; у каждой игры своим цветом
for i,c in enumerate(((92,66,190),(60,46,128),(38,104,92),(52,28,112),(34,92,48),(30,76,140),(138,60,120),(42,36,104))):
    sh=Image.new('RGBA',(210,128),(0,0,0,0))
    for y in range(128):
        for x in range(210):t=max(0,min(1,((206-x)/120 if i<5 else (182-x)/104)));t=t*t*(3-2*t);t=math.floor(t*12+(BAYER[y&3][x&3]+.5)/16)/12;sh.putpixel((x,y),(*c,int(255*t*.95)))
    S[f'SHADE_{i}']=sh
# ---------------------------------------------------------------- дискета: 2 пикселя на единицу модели
def disc(shell,label,motif):
    b=rgb(shell);p=Px(64,64);dk=b*.80;lt=b+(255-b)*.5
    def face(x,y,front):
        p.r(x,y,28,28,b);p.r(x,y,28,1,lt);p.r(x,y,1,28,b+(255-b)*.28);p.r(x,y+27,28,1,dk);p.r(x+27,y,1,28,b*.88)
        p.r(x+1,y+22,1,3,dk);p.r(x+26,y+22,1,3,dk)
        if front:
            p.r(x+3,y+11,22,15,b*.86);p.r(x+3,y+11,22,14,'FFFBF2');p.r(x+3,y+11,22,2,label);p.r(x+3,y+11,22,1,rgb(label)+(255-rgb(label))*.4)
            p.im.alpha_composite(motif,(x+14-motif.width//2,y+14))
            p.r(x+2,y+2,2,2,b*.7);p.r(x+24,y+2,2,2,b*.7)
        else:
            for yy in range(28):
                for xx in range(28):
                    d=math.hypot(xx-13.5,yy-15.5)
                    if d<5.2:p.p(x+xx,y+yy,'E4E8F2' if d<4.4 else dk)
                    if d<1.6:p.p(x+xx,y+yy,'8A90A8')
            p.r(x+15,y+17,2,2,'8A90A8')
    face(0,0,True);face(32,0,False)
    m=rgb('D3D8E6');p.r(0,32,14,10,m);p.r(0,32,14,1,m+(255-m)*.6);p.r(0,41,14,1,m*.86);p.r(8,33,3,7,'575172');p.r(3,34,2,5,m*.9);p.r(5,34,1,5,m*1.05)          # шторка
    p.r(0,44,16,4,b*.92);p.r(0,44,16,1,lt);p.r(16,44,16,4,m*.95);return p.t()
TINY=art(['.....g......','....g.......','...rr.......','W..rrr..W...'.replace('...','...',1),'pppppppppppp','pPppppppppPp','bpbbppbbpbpb','cccccccccccc','bbbbbbbbbbbb'],{'g':'5C9A3A','r':'E22B4C','W':'E9E0F2','p':'FF9CC0','P':'FFD0E2','b':'F2C27C','c':'FFF1DC'})
TINYL=art(['.w........w.','wpw..yy..wpw','.WWWWyyWWWW.','WWWWWWWWWWWW','WkkWWWWWWkkW','rWWkWkkWkWWr','WWWWWWWWWWWW','vvvvvvvvvvvv'],{'W':'EDE8FA','w':'CFC6EA','p':'FF9DB4','y':'FFC93C','k':'4A3F78','r':'FFA9BE','v':'A79BD0'})
TINYG=art(['...f..f.....','...w..b.....','.pppppppppp.','.PpPppPppPp.','.bbbbbbbbbb.','.cccccccccc.','.ssssssssss.','.cccccccccc.','.kkkkkkkkkk.'],{'f':'FFB43C','w':'7CC4F2','b':'A9E6CB','p':'FF9CC0','P':'FFD0E2','c':'FFF1DC','s':'FF7F9F','k':'8A5638'})
TINYK=art(['.....oo..oo.','.....orrrro.','RRR..okooko.','RwR..owffwoW','RRRooooooo.W','..ooooooo.W.','...oooo...W.','.RRRRRRRRRW.','kkk......kkk'],{'o':'F2A05A','r':'E8384C','R':'E8384C','w':'FFFFFF','W':'8A84A8','k':'3A2A4C','f':'FF8FA8'})
TINYB=art(['.........y..','........yWy.','..#....#.y..','..##..##k...','..######.k..','.##w##w##k..','.##k##k##...','.########...','..######....'],{'#':'4A3A7A','w':'FFFFFF','k':'8C6CF0','y':'FFD23F','W':'FFFFFF'})
TINYR=art(['...o....o...','...RRWWRR...','...okooko...','...oowwoo...','kk.RRRRRR.kk','kkRRRWWRRRkk','kkyRRWWRRykk','kkwwwwwwwwkk','kk........kk'],{'o':'F2A05A','R':'E8384C','W':'FFFFFF','w':'D8D4EA','k':'3A2A4C','y':'FFC93C'})
TINYT=art(['..o...o.....','..oPooP.....','..okook.ww..','..owwoowwww.','.gg..gg.....','.gPggPg.....','.gkgkgGGGg..','..gwwggGGg..'],{'o':'F2953F','P':'FF9DB8','k':'2A1710','w':'FFF1DC','g':'98A4BE','G':'727E9C'})
TINYP=art(['....WBBB....','...WWBBBB...','...WBBBBb...','...BBBBbb...','....BBbb....','oo........oo','oyodo..odoyo','.ooWWooWWoo.','...WW..WW...'],{'W':'FFFFFF','B':'B4C2EA','b':'7282B8','o':'F2953F','d':'C8661E','y':'FFE27A'})
DISCS={'cakes':('F7A9C6','F2688A',TINY),'lids':('9A86E0','5B48B0',TINYL),'granny':('7CC8B4','E8606E',TINYG),'courier':('5C8CE8','FF9A3C',TINYK),'bombers':('F7B04A','5B48B0',TINYB),'race':('F25A62','3A2A4C',TINYR),'tower':('F28A5C','8A4CC0',TINYT),'pinball':('4A6CE0','FF6EB4',TINYP)}
os.makedirs(OUT+'textures/item',exist_ok=True)
for n,(sh_,lb,mo) in DISCS.items():Image.fromarray(disc(sh_,lb,mo).clip(0,255).astype('uint8'),'RGBA').save(OUT+f'textures/item/disc_{n}.png')
F=lambda u0,v0,u1,v1:{'uv':[u0/4,v0/4,u1/4,v1/4],'texture':'#0'}
def body(x0,y0,x1,y1,cut):
    u=lambda x,y:((x-1)*2,(15-y)*2);a,b=u(x0,y1),u(x1,y0);f={'south':F(a[0],a[1],b[0],b[1]),'north':F(32+(15-x1)*2,a[1],32+(15-x0)*2,b[1])}
    if 'u' in cut:f['up']=F(0,44,16,45)
    if 'd' in cut:f['down']=F(0,47,16,48)
    if 'w' in cut:f['west']=F(0,44,4,48)
    if 'e' in cut:f['east']=F(0,44,4,48)
    return {'from':[x0,y0,7.25],'to':[x1,y1,8.75],'faces':f}
model={'credit':'tools/games/gen_games_gui.py','texture_size':[64,64],'textures':{'0':'retrotech_games:item/disc_cakes','particle':'retrotech_games:item/disc_cakes'},'gui_light':'front',
 'elements':[body(1.5,1,14.5,15,'ud'),body(1,1.5,1.5,14.5,'wud'),body(14.5,1.5,15,14.5,'eud'),
  {'from':[4.5,10.2,7.1],'to':[11.5,15.15,8.9],'faces':{'south':F(0,32,14,42),'north':F(14,32,0,42),'up':F(16,44,30,46),'down':F(16,46,30,48),'west':F(16,44,18,48),'east':F(16,44,18,48)}}],
 'display':{'gui':{'rotation':[8,-22,3],'translation':[0,0,0],'scale':[1.02,1.02,1.02]},'ground':{'rotation':[0,0,0],'translation':[0,2,0],'scale':[.5,.5,.5]},'fixed':{'rotation':[0,180,0],'scale':[1,1,1]},'head':{'rotation':[0,180,0],'translation':[0,13,7],'scale':[1,1,1]},
  'thirdperson_righthand':{'rotation':[0,0,0],'translation':[0,3,1],'scale':[.55,.55,.55]},'firstperson_righthand':{'rotation':[0,-18,6],'translation':[-.6,4.2,0],'scale':[.36,.36,.36]}}}
os.makedirs(OUT+'models/item',exist_ok=True)
for n in DISCS:model['textures']={'0':f'retrotech_games:item/disc_{n}','particle':f'retrotech_games:item/disc_{n}'};json.dump(model,open(OUT+f'models/item/disc_{n}.json','w'),indent=1)
# ---------------------------------------------------------------- запись
SZ=1024;im,pos,used=pack(S,SZ,SZ);os.makedirs(OUT+'textures/gui',exist_ok=True);im.save(OUT+'textures/gui/games.png')
j=['package com.retrotech.games.client;','','import com.retrotech.client.os.Sprite;','import com.retrotech.games.RetroGames;','import net.minecraft.client.Minecraft;','import net.minecraft.resources.ResourceLocation;','','/** Картинки в textures/gui/games.png. Файл создаёт tools/games/gen_games_gui.py — руками не править. */','final class GamesArt {','    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroGames.MODID, "textures/gui/games.png");',f'    static final int SIZE = {SZ};','','    private static Sprite s(int u, int v, int w, int h) {','        return new Sprite(u, v, w, h, TEX, SIZE);','    }','']
for n in S:
    if not n[-1].isdigit():x=pos[n];j.append(f'    static final Sprite {n} = s({x[0]}, {x[1]}, {x[2]}, {x[3]});')
arr=lambda b,k:'{'+', '.join(f's({", ".join(map(str,pos[f"{b}_{i}"]))})' for i in range(k))+'}'
j.append('    /** По играм: значок на стол, цветная тень под текст баннера. */');j+=[f'    static final Sprite[] {b} = {arr(b,8)};' for b in('DISC','SHADE')]
j.append('    /** 0 и 1 — «Фабрика» с русскими и с английскими надписями на машинах, дальше — остальные игры. */');j+=[f'    private static final Sprite[] {b} = {arr(b,9)};' for b in('COVER','HERO','THUMB')]
j+=['','    static boolean russian() {','        return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");','    }']
j+=['','    private static int at(int game) {','        return game > 0 ? game + 1 : russian() ? 0 : 1;','    }']
for b in('cover','hero','thumb'):j+=['',f'    static Sprite {b}(int game) {{',f'        return {b.upper()}[at(game)];','    }']
j+=['','    private GamesArt() {}','}']
os.makedirs(os.path.dirname(JAVA),exist_ok=True);open(JAVA,'w',encoding='utf-8').write('\n'.join(j)+'\n');print('занято',used,'из',SZ)
bg=Image.new('RGBA',(SZ,used+80),(236,236,242,255));bg.alpha_composite(im.crop((0,0,SZ,used)))
for i,n in enumerate(DISCS):bg.alpha_composite(Image.open(OUT+f'textures/item/disc_{n}.png'),(4+i*70,used+8))
bg.save('/tmp/rt_gui.png')
