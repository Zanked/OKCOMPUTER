"""Картинки аддона «Игры» вне самой игры: значки для ParanoidOS, обложка и баннер магазина, дискета (текстура и модель).
Пишет textures/gui/games.png + GamesArt.java, textures/item/disc_cakes.png + модель предмета."""
import r3
r3.W=600
from cakes_scene import *
from gen_cakes_ui import pack
import json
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
S['APP']=icon28('A98CF6','6A4AD6',PAD);S['DISC']=icon28('FFC2D6','F0628E',CAKE)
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
    from gen_cakes_ui import S as U                                      # мордочки на экранах
    for i,(x,f) in enumerate(((X1,2),(X2,3),(X3,3))):t=img2tex(U[f'FACE_{i*8+f}']);s.poly([(x-.68,3.22,ZF+.01),(x+.68,3.22,ZF+.01),(x+.68,2.74,ZF+.01),(x-.68,2.74,ZF+.01)],[(0,0),(34,0),(34,12),(0,12)],t,(0,0,1),emi=1.1,cast=False)
    s.lamps=LAMPS;s.render(ext=8,ao=.5,aor=.36,bloom=.5);return Image.fromarray(s.img.astype('uint8')).convert('RGBA')
cx=r3.W//2
def crop(im,k,ox,oy,w,h):x=int(cx+(ox-240)*k-w/2);y=int(160+(oy-160)*k-h/2);return im.crop((x,y,x+w,y+h))
for i,l in enumerate(('ru','en')):                                        # надписи на машинах — на языке игрока
    S[f'COVER_{i}']=crop(stage(.8,l),.8,187,145,132,88);S[f'HERO_{i}']=stage(.66,l).crop((600-420-142,71,600-142,71+128));S[f'THUMB_{i}']=crop(stage(.62,l),.62,316,160,96,56)
# слева баннер темнеет в фиолетовый — под текст
sh=Image.new('RGBA',(210,128),(0,0,0,0))
for y in range(128):
    for x in range(210):t=max(0,min(1,(206-x)/120));t=t*t*(3-2*t);t=math.floor(t*12+(BAYER[y&3][x&3]+.5)/16)/12;sh.putpixel((x,y),(92,66,190,int(255*t*.95)))
S['SHADE']=sh
for i,n in enumerate(('pod-kryshkoy','babushkin-tort','kotik-kurier','gonki')):S[f'SOON_{i}']=Image.open(f'{HERE}art/{n}.png').convert('RGBA')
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
SHELL='F7A9C6'
t=disc(SHELL,'F2688A',TINY);os.makedirs(OUT+'textures/item',exist_ok=True);Image.fromarray(t.clip(0,255).astype('uint8'),'RGBA').save(OUT+'textures/item/disc_cakes.png')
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
os.makedirs(OUT+'models/item',exist_ok=True);json.dump(model,open(OUT+'models/item/disc_cakes.json','w'),indent=1)
# ---------------------------------------------------------------- запись
SZ=512;im,pos,used=pack(S,SZ,SZ);os.makedirs(OUT+'textures/gui',exist_ok=True);im.save(OUT+'textures/gui/games.png')
j=['package com.retrotech.games.client;','','import com.retrotech.client.os.Sprite;','import com.retrotech.games.RetroGames;','import net.minecraft.client.Minecraft;','import net.minecraft.resources.ResourceLocation;','','/** Картинки в textures/gui/games.png. Файл создаёт tools/games/gen_games_gui.py — руками не править. */','final class GamesArt {','    static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(RetroGames.MODID, "textures/gui/games.png");',f'    static final int SIZE = {SZ}, DISC_SHELL = 0x{SHELL};','','    private static Sprite s(int u, int v, int w, int h) {','        return new Sprite(u, v, w, h, TEX, SIZE);','    }','']
for n in S:
    if not n[-1].isdigit():x=pos[n];j.append(f'    static final Sprite {n} = s({x[0]}, {x[1]}, {x[2]}, {x[3]});')
arr=lambda b,k:'{'+', '.join(f's({", ".join(map(str,pos[f"{b}_{i}"]))})' for i in range(k))+'}'
j.append('    /** Кадры будущих игр. */');j.append('    static final Sprite[] SOON = '+arr('SOON',4)+';')
j.append('    /** С русскими и с английскими надписями на машинах. */');j+=[f'    private static final Sprite[] {b} = {arr(b,2)};' for b in('COVER','HERO','THUMB')]
j+=['','    static boolean russian() {','        return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");','    }']
for b in('cover','hero','thumb'):j+=['',f'    static Sprite {b}() {{',f'        return {b.upper()}[russian() ? 0 : 1];','    }']
j+=['','    private GamesArt() {}','}']
os.makedirs(os.path.dirname(JAVA),exist_ok=True);open(JAVA,'w',encoding='utf-8').write('\n'.join(j)+'\n');print('занято',used,'из',SZ)
bg=Image.new('RGBA',(SZ,used+80),(236,236,242,255));bg.alpha_composite(im.crop((0,0,SZ,used)));bg.alpha_composite(Image.open(OUT+'textures/item/disc_cakes.png'),(4,used+8));bg.resize((SZ*3,(used+80)*3),0).save('/tmp/g4/_gui.png')
