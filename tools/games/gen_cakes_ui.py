"""Картинки интерфейса «Фабрики тортов»: шрифты, значки заказов, клавиши пульта, мордочки машин, частицы, логотип.
Пишет один атлас cakes/ui.png и координаты в Art.java (чтобы весь интерфейс рисовался одним вызовом)."""
from cakes_scene import *
from paw import paw_sprite
import time
OUT=REPO+'src/games/resources/assets/retrotech_games/textures/cakes/ui.png';JAVA=REPO+'src/games/java/com/retrotech/games/cakes/Art.java'
INK='3A2A5C';S={}
def art(rows,pal):
    im=Image.new('RGBA',(max(map(len,rows)),len(rows)),(0,0,0,0))
    for j,r in enumerate(rows):
        for i,ch in enumerate(r):
            if ch in pal:im.putpixel((i,j),Px.c(pal[ch]))
    return im
def outline(im,c=INK,pad=1):
    b=Image.new('RGBA',(im.width+2*pad,im.height+2*pad),(0,0,0,0));b.paste(im,(pad,pad));a=np.asarray(b).copy();al=a[...,3]>0;p=np.pad(al,1);n=p[:-2,1:-1]|p[2:,1:-1]|p[1:-1,:-2]|p[1:-1,2:];a[n&~al]=[int(v) for v in rgb(c)]+[255];return Image.fromarray(a,'RGBA')
def crop(im):return im.crop(im.getbbox())
S['WHITE']=Image.new('RGBA',(4,4),(255,255,255,255))
# ---------------------------------------------------------------- шрифты: у заглавных Й и Ё точки — над строкой
CHARS=[chr(c) for c in range(33,127)]+[chr(c) for c in range(0x410,0x450)]+list('Ёё«»—…№×')
def glyph(ch,f):
    if f=='p8' and ch in'ЙЁ':
        m=Image.new('L',(8,10),0);m.paste(tmask('И' if ch=='Й' else 'Е','p8').crop((0,0,8,8)),(0,2))
        for x in((1,2,4,5) if ch=='Ё' else (2,3,4)):m.putpixel((x,0),255)
        if ch=='Й':m.putpixel((1,0),0)
        return m,8
    m=tmask(ch,f);o=Image.new('L',(8 if f=='p8' else m.width,10),0);o.paste(m.crop((0,0,o.width,9 if f=='t5' else 8)),(0,1 if f=='t5' else 2));return o,(8 if f=='p8' else m.width+1)
G={}
for f in('p8','t5'):
    for ch in CHARS:
        m,adv=glyph(ch,f);im=Image.new('RGBA',m.size,(255,255,255,0));im.putalpha(m);G[f,ch]=(im,adv)
# ---------------------------------------------------------------- заказы: 27 тортов в двух размерах
def order(sh,c,d):
    def f(q):pl(q);sponge(q,sh);icing(q,sh,c);drips(q,sh,c);decor(q,sh,d)
    return f
COMB=[(a,b,c) for a in SHAPE for b in CREAM for c in DECOR]
def same(ims):
    bb=[i.getbbox() for i in ims];b=(min(q[0] for q in bb),min(q[1] for q in bb),max(q[2] for q in bb),max(q[3] for q in bb));return [i.crop(b) for i in ims]
big=same([icon(order(*k),64,1.95,.42,pitch=-.5) for k in COMB]);small=same([icon(order(*k),26,1.92,.42,pitch=-.62) for k in COMB])
for i in range(27):S[f'ORDER_{i}']=big[i];S[f'TAG_{i}']=small[i]
# ---------------------------------------------------------------- клавиши пульта
def keyicon(k):
    f={'round':lambda q:cake(q,(0,0,0),'round',r=.8,body=(('s',7,'van'),),plate=False),'square':lambda q:cake(q,(0,0,0),'square',r=.72,body=(('s',7,'choc'),),plate=False),'flower':lambda q:cake(q,(0,0,0),'flower',r=.86,body=(('s',7,'lem'),),plate=False),
       'pink':lambda q:rosette(q,(0,0,0),CR['pink'],4),'choc':lambda q:rosette(q,(0,0,0),'8E5640',4),'mint':lambda q:rosette(q,(0,0,0),CR['mint'],4),
       'berry':lambda q:berryd(q,(0,0,0),3.4),'cherry':lambda q:cherry(q,(-.1,0,0),3.4),'star':lambda q:star3(q,(0,0,0),4)}[k]
    a={'round':(1.9,.15,-.75),'square':(1.95,.15,-.75),'flower':(1.95,.15,-.75),'pink':(1.6,.52,-.3),'choc':(1.6,.52,-.3),'mint':(1.6,.52,-.3),'berry':(1.55,.62,-.35),'cherry':(1.6,.66,-.2),'star':(1.55,.6,-.1)}[k]
    return icon(f,20,a[0],a[1],pitch=a[2])
KEYS=SHAPE+CREAM+DECOR;ki=[keyicon(k) for k in KEYS]
for i,k in enumerate(ki):S[f'KEY_{i}']=k
# ---------------------------------------------------------------- мордочки машин: 34x12, три цвета свечения
FACES=('ok','blink','work','happy','sad','wow','left','right')
def face(kind,g):
    p=Px(34,12);m=17;b=rgb(g)
    def mouth():p.r(m-3,6,1,2,b).r(m-2,8,2,1,b).r(m,6,1,2,b).r(m+1,8,2,1,b).r(m+3,6,1,2,b)
    ey={'ok':[(m-10,3,3,5),(m+7,3,3,5)],'blink':[(m-11,6,5,1),(m+6,6,5,1)],'work':[(m-11,4,5,2),(m+6,4,5,2)],'happy':[(m-11,5,1,2),(m-10,4,1,1),(m-9,3,2,1),(m-7,4,1,1),(m-6,5,1,2),(m+5,5,1,2),(m+6,4,1,1),(m+7,3,2,1),(m+9,4,1,1),(m+10,5,1,2)],
        'sad':[(m-10,2,1,1),(m-9,3,1,1),(m-8,4,1,1),(m-9,5,1,1),(m-10,6,1,1),(m+9,2,1,1),(m+8,3,1,1),(m+7,4,1,1),(m+8,5,1,1),(m+9,6,1,1)],'wow':[(m-11,2,5,6),(m+6,2,5,6)],'left':[(m-12,3,3,5),(m+5,3,3,5)],'right':[(m-8,3,3,5),(m+9,3,3,5)]}[kind]
    for q in ey:p.r(*q,b)
    if kind=='wow':p.r(m-10,3,2,2,'FFFFFF').r(m+7,3,2,2,'FFFFFF').r(m-1,7,3,3,b).r(m,8,1,1,'2E2748')
    elif kind=='sad':p.r(m-2,7,4,1,b).r(m-3,8,1,1,b).r(m+2,8,1,1,b).r(m-7,6,1,2,'8CC8FF').r(m-7,8,1,1,'BFE4FF')
    else:mouth()
    p.r(m-14,8,3,1,rgb('FF7A9C')*.8).r(m+12,8,3,1,rgb('FF7A9C')*.8);return p.im
for i,g in enumerate(('FFD36E','FF9CC8','8CE8F2')):
    for j,k in enumerate(FACES):S[f'FACE_{i*len(FACES)+j}']=face(k,g)
# ---------------------------------------------------------------- мелочи интерфейса
HRT=['.##.##.','#######','#######','.#####.','..###..','...#...']
S['HEART']=art(['.oo.##.','oww####','ow#####','.#####.','..###..','...#...'],{'#':'FF566E','o':'FF7F92','w':'FFC2CC'});S['HEART_OFF']=art(HRT,{'#':'6A5790'})
S['HEART_L']=art(['.##....','###....','####...','.##....','..##...','...#...'],{'#':'FF566E'});S['HEART_R']=art(['....##.','...####','....###','...###.','....#..','.......'],{'#':'FF566E'})
C0={'#':'8A5A12','y':'FFC93C','w':'FFF1B0','d':'D99A1E'}
S['COIN_0']=art(['..####..','.#yyyy#.','#yywwyy#','#ywwyyd#','#ywyyyd#','#yyyydd#','#yyyddy#','.#yddy#.','..####..'],C0);S['COIN_1']=art(['..###...','.#yyy#..','#yywyy#.','#ywyyd#.','#ywyyd#.','#yyydd#.','#yyddy#.','.#ydy#..','..###...'],C0)
S['COIN_2']=art(['...##...','..#yd#..','..#wd#..','..#wd#..','..#yd#..','..#yd#..','..#yd#..','..#yd#..','...##...'],C0);S['COIN_3']=S['COIN_1'].transpose(Image.FLIP_LEFT_RIGHT)
S['CAKE16']=Image.open(f'{REPO}src/main/resources/assets/retrotech/textures/gui/os/emoji.png').convert('RGBA').crop((94%16*16,94//16*16,94%16*16+16,94//16*16+16))
S['TICK']=art(['......#','.....##','#...##.','##.##..','.###...','..#....'],{'#':'3FA85A'});S['CROSS']=art(['#...#','##.##','.###.','##.##','#...#'],{'#':'E8455E'})
S['LOCK']=outline(art(['..###..','.#...#.','.#...#.','#######','###o###','###o###','#######'],{'#':'8A7AA8','o':'3A2A5C'}))
S['CLOCK']=art(['.#####.','#wwkww#','#wwkww#','#wwkkk#','#wwwww#','#wwwww#','.#####.'],{'#':'3A2A5C','w':'FFFFFF','k':'E8455E'})
S['NOTE']=art(['...###','...#.#','...#.#','...#..','.###..','####..','.##...'],{'#':'FFFFFF'});S['NOTE_OFF']=art(['...##r','...#r#','...r.#','..r#..','.r##..','r###..','.##...'],{'#':'B9A9CC','r':'FF566E'})
S['BELL']=art(['...#...','..###..','.#####.','.#####.','.#####.','#######','...#...'],{'#':'FFFFFF'});S['BELL_OFF']=art(['...#..r','..###r.','.###r#.','.##r##.','.#r###.','#r#####','r..#...'],{'#':'B9A9CC','r':'FF566E'})
S['PAUSE']=art(['##.##','##.##','##.##','##.##','##.##','##.##'],{'#':'FFFFFF'})
S['ARROW']=outline(art(['...yyyy...','...yyyy...','...yyyy...','...yyyy...','yyyyyyyyyy','.yyyyyyyy.','..dyyyyd..','...dyyd...','....dd....'],{'y':'FFD23F','d':'E0A01E'}))
S['PLAY']=art(['##....','####..','######','######','####..','##....'],{'#':'FFFFFF'})
S['ANGER']=art(['..#..#..','..#..#..','###..###','........','........','###..###','..#..#..','..#..#..'],{'#':'E8455E'});S['SWEAT']=art(['..#..','..#..','.#w#.','#ww##','#w###','.###.'],{'#':'6FC3F2','w':'D8F2FF'})
S['PAWMARK']=art(['..##..##..','..##..##..','##..##..##','##.####.##','..######..','.########.','.########.','..##..##..'],{'#':'FFFFFF'})
S['CROWN']=art(['#...#...#','##.###.##','#########','#r##b##r#','#########'],{'#':'FFC93C','r':'E8455E','b':'5AA6EE'})
# ---- частицы
S['P_PLUS']=art(['..#..','..#..','#####','..#..','..#..'],{'#':'FFFFFF'});S['P_DOT']=art(['.#.','###','.#.'],{'#':'FFFFFF'})
S['P_STAR']=art(['...#...','...#...','.#####.','..###..','..###..','.##.##.','.#...#.'],{'#':'FFFFFF'});S['P_HEART']=art(HRT,{'#':'FFFFFF'})
S['P_SPARK']=art(['....#....','....#....','...###...','..#####..','#########','..#####..','...###...','....#....','....#....'],{'#':'FFFFFF'})
def pf(n,holes=False):
    p=Px(16,16);r=random.Random(3);q=[(8,8,n)]+[(8+n*.75*math.cos(a),8+n*.75*math.sin(a),n*.62) for a in(.2,1.4,2.7,3.9,5.1)]
    for y in range(16):
        for x in range(16):
            d=min(math.hypot(x+.5-a,y+.5-b)-c for a,b,c in q)
            if d<=0:p.p(x,y,'FFFFFF' if y<8+n*.5 else 'E9E0F2')
    if holes:
        for a,b,c in((8,8,n*.75),(4,10,2.2),(12,6,2)):
            for y in range(16):
                for x in range(16):
                    if math.hypot(x+.5-a,y+.5-b)<c:p.im.putpixel((x,y),(0,0,0,0))
    return p.im
S['PUFF_0']=pf(2.6);S['PUFF_1']=pf(3.8);S['PUFF_2']=pf(4.4);S['PUFF_3']=pf(4.6,True)
def steam(fl):
    p=Px(8,14);ys=[3,4,5,5,4,3,2,2,3,4,5,5,4,3];al=[.25,.4,.55,.7,.85,1,1,1,1,.9,.8,.6,.45,.3]
    for y in range(14):x=ys[y] if fl>0 else 6-ys[y];p.r(x,y,2,1,(255,255,255,int(255*al[y])))
    return p.im
S['STEAM_0']=steam(1);S['STEAM_1']=steam(-1)
gl=Image.new('RGBA',(32,20),(0,0,0,0))                                    # мягкое пятно света (свечение экранов)
for y in range(20):
    for x in range(32):d=max(0,1-math.hypot((x-15.5)/16,(y-9.5)/10));gl.putpixel((x,y),(255,255,255,int(255*d**1.6)))
S['GLOW']=gl
# ---- звёзды итогов, лапки-курсоры
def starpic(c,sz=34,emi=0):
    def f(q):
        pts=[((.5 if i%2==0 else .235)*math.sin(-i*math.pi/5),(.5 if i%2==0 else .235)*math.cos(-i*math.pi/5)) for i in range(10)];q.prism(pts,-.1,.1,flat(rgb(c)*.72),flat(c),flat(c),M=rx(-math.pi/2)@ry(0),o=(0,.42,0))
        q.prism([(a*.62,b*.62) for a,b in pts],.1,.13,flat(rgb(c)*.9),flat(np.minimum(255,rgb(c)*1.12+14)),None,M=rx(-math.pi/2),o=(0,.42,0))
    return icon(f,sz,1.02,.42,pitch=-.16,yaw=.0)
S['STAR_ON']=crop(starpic('FFD23F'));S['STAR_OFF']=crop(starpic('8A78B4'))
PAW={}
for c in('cream','grey'):
    im,t=paw_sprite(c,cuff=4.0,span=5.5);S['PAW_'+c.upper()]=im;PAW[c]=(int(round(t[0])),int(round(t[1])))
# ---------------------------------------------------------------- логотип: буквы из бисквита с глазурью
FEE=np.array([[c=='#' for c in r] for r in('........','........','...#....','.#####..','##.#.##.','##.#.##.','##.#.##.','.#####..','...#....','........')])
def logo(l1,l2,cell=.25,deco=()):
    q=Scene((0,2.05,13.2),0,-.118,2*math.degrees(math.atan(H/2/ (13.2*20))));q.f=13.2*20
    def word(t,yb,seed,shift=0):
        ms=[FEE if c=='Ф' else np.asarray(G['p8',c][0])[...,3]>0 for c in t];n=len(t);w=n*8-1;x0=-w*cell/2+shift
        for k,m in enumerate(ms):
            cols={}
            ys,xs=np.where(m)
            top=ys.min();bot=ys.max();rs=random.Random(seed*31+k);ln={int(x):rs.choice((1,1.45,1.7,2.1)) for x in set(xs)}
            for y,x in zip(ys,xs):
                a=x0+(k*8+x)*cell;b=yb+(9-y)*cell;on=lambda yy,xx:0<=yy<10 and 0<=xx<8 and m[yy,xx];up=not on(y-1,x);u2=on(y-1,x) and not on(y-2,x)
                body=speck('F4C983',[-26,16],seed+k,p=.45) if y not in(6,) else flat('FFF6E4')
                if not up:
                    d=ln[int(x)] if u2 else 0
                q.box(a,b,-.42,a+cell,b+cell,.42,body,skip=''.join(s for s,v in(('t',not up),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
                ic=flat('FF8FB8');il=flat('FFB9D2')
                if up:                                                      # глазурь шапкой и потёки
                    q.box(a-(0 if on(y,x-1) else .035),b+cell*.42,-.46,a+cell+(0 if on(y,x+1) else .035),b+cell+.055,.46,ic,top=il)
                    L=cell*(.42+(rs.random()<.62)*rs.choice((.35,.6,.9)));q.box(a+.02,b+cell-.02-L-cell*.1,.40,a+cell-.02,b+cell,.475,ic)
                    if rs.random()<.35:q.box(a+cell*.25,b+cell*.62,.475,a+cell*.5,b+cell*.95,.48,flat('FFFFFF'),emi=1)
    word(l1,.62,2);word(l2,-1.55,5)
    for kind,x,y,k in deco:
        if kind=='berry':berryd(q,(x,y,.05),k,M=rz(-.12))
        elif kind=='cherry':cherry(q,(x,y,0),k)
        elif kind=='candle':candle(q,(x,y,0),'7CC4F2',k)
        else:rosette(q,(x,y,0),'FFF6EE',k)
    q.render(ext=8,cen=(0,.5,0),ao=.45,aor=.35,bloom=.4,sun=(-.45,.85,.75));m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(a,'RGBA'))
    im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(40,26,70,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
top1,top2=.62+8*.25,-1.55+8*.25
S['LOGO_RU']=logo('ФАБРИКА','ТОРТОВ',deco=[('berry',5.95,top1-.02,1.9),('rosette',-6.1,top1+.02,1.7),('candle',.1,top1,1.9),('cherry',-4.5,top2,1.9),('rosette',4.55,top2,1.6)])
S['LOGO_EN']=logo('CAKE','FACTORY',deco=[('berry',3.05,top1-.02,1.9),('candle',-.9,top1,1.9),('rosette',-3.0,top1,1.7),('cherry',-6.1,top2,1.9),('rosette',6.05,top2,1.6)])
# ---------------------------------------------------------------- упаковка
def pack(items,w,h):
    im=Image.new('RGBA',(w,h),(0,0,0,0));sky=[0]*w;pos={}
    for n,i in sorted(items.items(),key=lambda q:(-q[1].height,-q[1].width,q[0])):
        iw,ih=i.width+1,i.height+1;best=None;x=0
        while x+iw<=w:
            m=max(sky[x:x+iw])
            if best is None or m<best[0]:best=(m,x)
            x+=1
        y,x=best
        if y+ih>h:raise SystemExit(f'атлас интерфейса {w}x{h} мал: {n}')
        for q in range(x,x+iw):sky[q]=y+ih
        im.paste(i,(x,y));pos[n]=(x,y,i.width,i.height)
    return im,pos,max(sky)
if __name__=='__main__':
    al=dict(S)
    for (f,ch),(i,a) in G.items():al[f'~{f}{ord(ch):05d}']=i
    W0,H0=1024,512;im,pos,used=pack(al,W0,H0)
    if used<=256:H0=256;im=im.crop((0,0,W0,256))
    im.save(OUT);j=['package com.retrotech.games.cakes;','','/** Координаты картинок в cakes/ui.png. Файл создаёт tools/games/gen_cakes_ui.py — руками не править. */','public final class Art {',f'    public static final int W = {W0}, H = {H0};']
    groups={}
    for n in S:
        b,_,k=n.rpartition('_')
        if k.isdigit():groups.setdefault(b,[]).append(n)
        else:x=pos[n];j.append(f'    static final Spr {n} = new Spr({x[0]}, {x[1]}, {x[2]}, {x[3]});')
    for b,ns in groups.items():
        ns.sort(key=lambda n:int(n.rsplit('_',1)[1]));j.append(f'    static final Spr[] {b} = {{');row='           '
        for n in ns:
            q=f' new Spr({", ".join(map(str,pos[n]))}),'
            if len(row+q)>150:j.append(row);row='           '
            row+=q
        j+=[row,'    };']
    for c,t in PAW.items():j.append(f'    /** Кончик лапы внутри картинки. */\n    static final int PAW_{c.upper()}_X = {t[0]}, PAW_{c.upper()}_Y = {t[1]};')
    esc=''.join('\\\\' if c=='\\' else '\\"' if c=='"' else c for c in CHARS);j.append(f'    static final String CHARS = "{esc}";')
    for f,nm,t in(('p8','P8','Крупный шрифт (Press Start 2P)'),('t5','T5','Мелкий шрифт (Tiny5)')):
        j.append(f'    /** {t}: на букву — u, v, ширина картинки, шаг. */');j.append(f'    static final short[] {nm} = {{');row='           '
        for ch in CHARS:
            x=pos[f'~{f}{ord(ch):05d}'];q=f' {x[0]}, {x[1]}, {x[2]}, {G[f,ch][1]},'
            if len(row+q)>150:j.append(row);row='           '
            row+=q
        j+=[row,'    };']
    j+=['','    private Art() {}','}'];os.makedirs(os.path.dirname(JAVA),exist_ok=True);open(JAVA,'w',encoding='utf-8').write('\n'.join(j)+'\n')
    bg=Image.new('RGBA',im.size,(120,110,140,255));bg.alpha_composite(im);bg.save('/tmp/g4/_ui.png');print('атлас интерфейса',im.size,'занято',used,os.path.getsize(OUT)//1024,'KB; торт',big[0].size,'бирка',small[0].size,'логотипы',S['LOGO_RU'].size,S['LOGO_EN'].size,'лапа',S['PAW_CREAM'].size,PAW)
