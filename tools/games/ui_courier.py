"""Картинки «Котика-курьера»: логотип, карты, режимы, заказы, бонусы, значки справки."""
from courier_things import *
from uikit import *
S={};PAW={}
# ---------------------------------------------------------------- логотип: буквы на колёсах и котик на самокате
def logo(l1,l2,x1,catx,cell=.25):
    q=Scene((0,2.05,13.2),0,-.118,50);q.f=13.2*20;side=flat('8A2A5C')
    def word(t,yb,cx,c1,c2):
        ms=[np.asarray(G['p8',c][0])[...,3]>0 if c!=' ' else np.zeros((10,8),bool) for c in t];w=len(t)*8-1;x0=-w*cell/2+cx
        for k,m in enumerate(ms):
            on=lambda y,x:0<=y<10 and 0<=x<8 and m[y,x]
            for y,x in zip(*np.where(m)):
                a=x0+(k*8+x)*cell;b=yb+(9-y)*cell;t_=(y-2)/7;fc=flat(mix(c1,c2,max(0,min(1,t_*1.1))));q.box(a,b,-.40,a+cell,b+cell,.34,side,front=fc,top=flat('FFF0D0'),skip=''.join(s for s,v in(('t',on(y-1,x)),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
                if not on(y-1,x):q.box(a,b+cell*.74,.34,a+cell,b+cell,.36,flat('FFFDF0'))
        return x0,w*cell
    word(l1,.72,x1,'FFE27A','FF9A3C');x0,w=word(l2,-1.45,0,'FF9CC4','E8467C')
    for x in(x0+.5,x0+w-.75):q.frus(.42,.42,-.16,.16,flat('2A2440'),flat('C9C4E4'),flat('C9C4E4'),n=14,M=rx(math.pi/2),o=(x,-1.52,.1))
    for k in range(3):bx(q,x0-1.5+k*.25,-.9+k*.5,-.05,x0-.35,-.78+k*.5,.05,'FFFFFF' if k%2 else 'BFE8FF')
    q.cat((catx,.62,-.1),scale=2.05/32,yaw=-math.pi/2-.55,roll=.0,pitch=.0,T=catT('ginger','food'),hide=('lids',),rot={'head':(0,-.35,0),'tail':(.3,0,0)})
    q.render(ext=8,cen=(0,.5,0),ao=.45,aor=.35,bloom=.4,sun=(-.45,.85,.75));m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(a,'RGBA'))
    im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(30,18,60,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
S['COURIER_LOGO_RU']=logo('КОТИК','КУРЬЕР',-1.7,4.7);S['COURIER_LOGO_EN']=logo('KITTY','COURIER',-2.0,4.7)
# ---------------------------------------------------------------- карты: кадр с дорогой
def shot(m):
    q=new();order=(0,1,2,3)
    for i,v in enumerate(order):
        g=new();SEG[m](g,v);qs=[g]
        if m=='neon':a=new();mirror(g,a);b=new();road_neon(b);qs=[a,g,b]
        if m=='space':
            a=new()
            for j in range(4):
                for l,x in enumerate((-LX,0,LX)):
                    if (i*4+j*3+l)%7!=5:b=new();pad(b,x,4,(MG,CY,VI)[l],j+l);[a.poly(P+np.array([0,0,-4*j]),UV,b.tx[ti],n,e,al,two,cast) for P,UV,ti,n,e,al,two,cast in b.polys]
            qs.append(a)
        for g_ in qs:
            for P,UV,ti,n,e,a,two,cast in g_.polys:q.poly(P+np.array([0,0,6-L*i]),UV,g_.tx[ti],n,e,a,two,cast)
    for k,(kind,l,z) in enumerate((('block',-1,-7),('low',1,-9),('long',1,-16))):
        g=new();thing(kind,m)(g)
        for P,UV,ti,n,e,a,two,c in g.polys:q.poly(P+np.array([l*LX,0,z]),UV,g.tx[ti],n,e,a,two,c)
    q.cat((0,.0,-1.2),scale=K,T=catT('ginger','food'),hide=('lids','parcel'),yaw=.05,roll=-.06,rot={'head':(.02,-.3,.06)});sk=np.clip(SKY[m](),0,255);y0=HZ-105;bg=sk[y0:y0+H,60+OX:60+OX+W]
    q.render(bg=bg,ext=24,cen=(0,2,-14),bloom=.5,**{k:v for k,v in LIGHTS[m].items() if k in('sun','suncol','up','dn','ao','aor')});im=Image.fromarray(np.clip(q.img,0,255).astype('uint8')).crop((60,20,420,260)).resize((108,72),Image.LANCZOS);return im.convert('RGBA')
K=1.6/32
for i,m in enumerate(MAPS):S[f'MAP_{i}']=shot(m)
# ---------------------------------------------------------------- заказы
INKC='4A2A3C'
F={'pizza':(['.....##.....','...##oo##...','..#oooooo#..','..#yyyyyy#..','.#yryyyyr#..','.#yyyyyyyy#.','.#yyygyyyy#.','..#yryyry#..','..#yyyyyy#..','...#yygy#...','...#yyyy#...','....#rr#....','.....##.....'],{'#':'7A3A20','o':'D98A3C','y':'FFD65A','r':'E8453C','g':'5AB04A'}),
 'cake':(['.....rr.....','....rrrr....','.....rr.....','..########..','.#pppppppp#.','.#pwppwppw#.','.#wwwwwwww#.','.#cccccccc#.','.#cccccccc#.','.#pppppppp#.','.#cccccccc#.','..########..'],{'#':'7A3A50','p':'FF9CC4','w':'FFF6EE','c':'F2C888','r':'E8304C'}),
 'ramen':(['.b.....b....','..b.....b...','..b.....b...','............','.##########.','#yyoyyyyoyy#','#ywwyggyrry#','#ywwyggyrry#','.#rrrrrrrr#.','.#rwrwrwrr#.','..#rrrrrr#..','...######...'],{'#':'5A2430','y':'FFD87A','o':'F2A03C','w':'FFFFFF','g':'4AA85A','r':'E84A4A','b':'E8E4FF'}),
 'sushi':(['............','..########..','.#oooooooo#.','#oowoowooow#','#oooooooooo#','#kkwwwwwwkk#','#wwwwwwwwww#','#wwwwwwwwww#','.#wwwwwwww#.','..########..','.tttttttttt.','..t......t..'],{'#':'3A2A3C','o':'FF8A5A','w':'FFFFFF','k':'2E4A3C','t':'B0703C'}),
 'cheese':(['............','.......###..','.....##yyy#.','...##yyyyy#.','.##yyyyyyy#.','#yyyyyyyyy#.','###########.','#yyooyyyyy#.','#yyooyyooy#.','#yyyyyyooy#.','#yoyyyyyyy#.','###########.'],{'#':'8A5A14','y':'FFD94A','o':'D99A1C'}),
 'lolly':(['...#####....','..#ppwpp#...','.#pwppppw#..','#pppwwwppp#.','#wppwppwpp#.','#ppwppwppw#.','.#wpppppp#..','..#ppwpp#...','...#####....','.....w......','.....w......','.....w......'],{'#':'7A2A5C','p':'FF7AB8','w':'FFFFFF'}),
 'soup':(['..b...b.....','...b...b....','..b...b.....','............','.##########.','#cckccckcwc#','#ckkkcckkkc#','#cccccccccc#','.#tttttttt#.','.#twtwtwtt#.','..#tttttt#..','...######...'],{'#':'1E4A5C','c':'8CE0C0','k':'3A3A6C','w':'FFFFFF','t':'3AA8B8','b':'E8F8FF'}),
 'ice':(['....####....','...#pppp#...','..#pwpppp#..','..#pppppp#..','.#wwwwmmmm#.','.#wwwwmmmm#.','.#wwwwmmmm#.','..########..','..#cdcdcd#..','...#dcdc#...','....#cd#....','.....##.....'],{'#':'5A3A3C','p':'FF9CC4','w':'FFF6E0','m':'8CE0C8','c':'E8A85A','d':'C98440'})}
for i,k in enumerate(('pizza','cake','ramen','sushi','cheese','lolly','soup','ice')):S[f'FOOD_{i}']=outline(art(*F[k]),'FFFFFF')
# ---------------------------------------------------------------- бонусы (порядок как в Rules.Bonus)
B=[(['.rrr....rrr.','.rwr....rwr.','.rrr....rrr.','.rrr....rrr.','.rrr....rrr.','.rrrr..rrrr.','..rrrrrrrr..','...rrrrrr...'],{'r':'E8384C','w':'FFFFFF'}),
 (['.##########.','.#ccccccww#.','.#ccccccww#.','.#cccccccc#.','.#cccccccc#.','..#cccccc#..','..#cccccc#..','...#cccc#...','....####....'],{'#':'2E7AC8','c':'7CC8FF','w':'FFFFFF'}),
 (['.....ww.....','....wccw....','....wccw....','...wwwwww...','...wwwwww...','..rwwwwwwr..','..rwwwwwwr..','..rr.oo.rr..','.....yy.....','.....oo.....'],{'w':'F4F6FF','c':'5AB4F2','r':'E8384C','o':'FF8A2E','y':'FFE27A'}),
 (['............','......####..','.#..#.#..#..','.#..#....#..','..##....#...','..##...#....','.#..#.#.....','.#..#.####..','............'],{'#':'FFD23F'}),
 (['...#####....','..#wwwww#...','.#wwwkwww#..','.#wwwkwww#..','.#wwwkkkw#..','.#wwwwwww#..','.#wwwwwww#..','..#wwwww#...','...#####....'],{'#':'E8A02E','w':'FFFFFF','k':'3A2A5C'}),
 (['..##..##....','.#rr##rr#...','#rwrrrrrr#..','#rwrrrrrr#..','.#rrrrrr#...','..#rrrr#....','...#rr#.....','....##......'],{'#':'A8203C','r':'FF566E','w':'FFC2CC'})]
for i,(r,p) in enumerate(B):S[f'BONUS_{i}']=outline(crop(art(r,p)),INK)
S['FISH']=art(['...#####...o','..#wwww##.oo','.#w#######oo','##k########o','.##########o','..#######.oo','...#####...o'],{'#':'FFD23F','w':'FFF3B0','o':'F29A1F','k':'3A2A10'})
S['FISH_S']=art(['..####.o','.##w###oo'[:8],'#k#####o','.######o','..####.o'],{'#':'FFD23F','w':'FFF3B0','o':'F29A1F','k':'3A2A10'})
S['FACE_CAT']=outline(art(['#...#','#####','#k#k#','#####','.www.'],{'#':'F2A05A','k':'3A2A3C','w':'FFE3C4'}),INK)
# портреты для гаража
for i,(c,k) in enumerate((('ginger','food'),('grey','games'),('cream','tools'),('tuxedo','food'))):
    S[f'CAT_{i}']=icon(lambda q:q.cat((0,-.55,0),scale=1.75/32,yaw=math.pi+.42,T=catT(c,k),hide=('lids','parcel','scooter'),rot={'arm_l':(1.35,0,0),'arm_r':(-1.2,0,-.5),'head':(0,-.1,.08)}),size=44,span=1.42,cy=.30,pitch=-.10,out='3A2A5C')
# режимы: посылка, бесконечность, пылесос, рыбка с часами
M_=[(['.############.','#pppprrrpppp#.','#pppprrrpppp#.','#rrrrrrrrrrr#.','#pppprrrpppp#.','#pppprrrpppp#.','#pppprrrpppp#.','#pppprrrpppp#.','.############.'],{'#':'7A4A2A','p':'E0B078','r':'F2566B'}),
 (['..###....###..','.#yyy#..#yyy#.','#yy#yy##yy#yy#','#y#.#yyyy#.#y#','#y#..#yy#..#y#','#y#.#yyyy#.#y#','#yy#yy##yy#yy#','.#yyy#..#yyy#.','..###....###..'],{'#':'8A5A14','y':'FFD23F'}),
 (['....######....','..##rrrrrr##..','.#rrrrrrrrrr#.','#rk.krrrrk.kr#','#rkkkrrrrkkkr#','#rkwkrrrrkwkr#','#yyyyyyyyyyyy#','.#rrrrrrrrrr#.','..##########..'],{'#':'5A1828','r':'E0566A','k':'2A1A2C','w':'FF5A5A','y':'FFC94A'}),
 (['....#####....o','..##yyyyy##.oo','.#yyyyyyyyy#o#','#yk#yyyyyyyyo#','#y##yyyyyyyyo#','.#yyyyyyyyy#o#','..##yyyyy##.oo','....#####....o'],{'#':'B8741A','y':'FFD23F','o':'F29A1F','k':'3A2A10'})]
for i,(r,p) in enumerate(M_):S[f'MODE_{i}']=outline(art(r,p),'FFFFFF')
# справка: стрелки, прыжок и подкат, круг доставки, бонусы
key=lambda c:(lambda p:(p.r(0,0,11,12,INK),p.r(1,1,9,9,'FFFFFF'),p.r(1,10,9,1,'C9BFE0'),p.text(2,2,c,INK),p)[-1].im)(Px(11,12))
def keys(*a):
    im=Image.new('RGBA',(sum(k.width+1 for k in a)-1,12));x=0
    for k in a:im.alpha_composite(k,(x,0));x+=k.width+1
    return im
def longkey(w):p=Px(w,12,INK);p.r(1,1,w-2,9,'FFFFFF').r(1,10,w-2,1,'C9BFE0').r(w//4,7,w//2,1,INK).r(w//4,5,1,2,INK).r(w//4+w//2-1,5,1,2,INK);return p.im
S['H_STEER']=keys(key('A'),key('D'));S['H_JUMP']=longkey(26);S['H_DOWN']=key('S')
S['H_ZONE']=art(['......####......','...###....###...','..#..........#..','.#............#.','.#............#.','..#..........#..','...###....###...','......####......'],{'#':'3FC47A'})
if __name__=='__main__':
    x=y=4;h=0;B_=Image.new('RGBA',(520,420),(120,110,150,255))
    for k,im in S.items():
        if x+im.width>516:x=4;y+=h+4;h=0
        B_.alpha_composite(im,(x,y));x+=im.width+4;h=max(h,im.height)
    B_.resize((1560,1260),0).save('/tmp/g5/s.png')
