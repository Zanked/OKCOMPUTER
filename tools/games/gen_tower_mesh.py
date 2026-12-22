"""Собирает 3D «Башни котиков» с запечённым светом (tower/tower.bin). usage: python3 tools/games/gen_tower_mesh.py"""
from tower_scene import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/';O=(0,0,0)
def nw():return Scene((0,3,14),0,0,42)
DAY=dict(sun=(.50,.62,.72),suncol=(.60,.44,.32),up=(.70,.64,.78),dn=(.60,.50,.62),ao=.5,aor=.5,bounce=.12,soft=.05)
M=Mesh(nw,[],size=2048,**DAY);mk,add=M.mk,M.add
def solo(n,fn,*a,extra=(),pv=O,**k):q=mk(fn,*a,**k);add(n,q,pv,M.baker().occluders(q,*extra));return q
CO=['ginger','grey','cream','tux','choco','calico','siam','snow','gold']
KIND=[(2.5,1.0,1.28),(1.75,.82,1.10),(3.4,.92,1.22),(2.75,1.40,1.50)]                # обычный, малыш, длинный, толстяк: длина, высота, глубина
LOOK=['open','happy','sleep','oh','squint']
M.light=dict(DAY,aor=.3)
for c,co in enumerate(CO):
    for k,(L,h,d) in enumerate(KIND):
        for sd in(0,1):
            sg=1 if sd else -1;hk=(1,.82,.98,1.12)[k];q=M.merge(mk(loaf,co,L,h,d),M.moved(mk(pawpair,co),(sg*(L/2-.42*hk),.09,d/2)),M.moved(mk(hindpaw,co),(-sg*(L/2-.42),.08,d/2+.02)));add(f'body{k}_{c}_{sd}',q,O,M.baker().occluders(q))
    for l,q in enumerate(LOOK):solo(f'head{l}_{c}',chead,N3,O,co,1,q)
    for u in(0,1):solo(f'tail{u}_{c}',tail,co,u)
    solo(f'sit_{c}',kitten,co)
for i,(a,b) in enumerate((('FF6E8C','FFF3DC'),('5AC8D8','FFF3DC'),('FFC23A','FFFFFF'),('8C7BF0','FFE0F0'))):solo(f'umb{i}',umbrella,a,b)
solo('hub',hub)
for sg,n in((-1,'l'),(1,'r')):solo('claw_'+n,claw,sg,pv=(sg*.25,.06,0))
M.light=DAY
ch,pl=mk(chimney),[mk(pillow,a,b) for a,b in(('6FA8F2','A8CCFF'),('F28AB0','FFD0E0'),('8CD88C','D0F4C8'),('FFC25A','FFE8A8'))];rf=mk(roof)
b=M.baker().occluders(ch,rf,pl[0]);add('chimney',ch,O,b);add('roof',rf,O,b)
for i,p in enumerate(pl):add(f'pillow{i}',p,O,M.baker().occluders(ch,p))
solo('vane',vane)
for r in range(3):
    q=mk(town,r);seen=M.visible(q,[((x,y,14.9),0,p) for x in(-12,-6,0,6,12) for y,p in((1,-.1),(3.75,0),(6,0),(10,-.2))]);add(f'town{r}',q,O,M.baker().occluders(q),keep=seen)
for i,(a,c) in enumerate((('FF8FB4','FFE9C8'),('7CC4F2','FFF6DC'),('FFD05A','FF9A5C'),('A8E08C','FFFFFF'))):solo(f'balloon{i}',balloon,a,c)
solo('ufo',ufo);solo('sat',satellite)
def bill(n,fn,w,h,k):q=mk(billboard,fn,w,h,k);add(n,q,O,M.baker().occluders(q))
for i in range(3):bill(f'cloud{i}',cloudpic(i+1,('FFE4DC','FFB8C4','E48CBC')),104,56,8);bill(f'night{i}',cloudpic(i+4,('8C7CD0','6A5AB8','4E4298')),104,56,8);bill(f'white{i}',cloudpic(i+7,('FFFFFF','F4D8EC','D8A8DC')),104,56,8)
bill('moon',moonpic,96,96,8);bill('planet0',planetpic(('F6A05C','FFC27D'),('FFF0C8','E8B0D0','B888D0')),100,60,8);bill('planet1',planetpic(('5AC8D8','7CE0E4')),44,44,8);bill('planet2',planetpic(('E889B8','F8B0D0')),30,30,8);bill('sun',sunpic,120,120,4)
q=mk(skystrip);add('sky',q,O,M.baker().occluders(q))
def stars(s,k):
    """звёзды одним листом 96x64: пиксель экрана на таком расстоянии — 0.16"""
    r=random.Random(40+k);u=.16
    for i in range(34):
        x,y=r.uniform(-48,48),r.uniform(0,64);c=r.choice(('FFFFFF','FFFFFF','FFE9B0','CFE0FF'));q=[(-.5,-.5,.5,.5)] if i%6 else [(-.5,-2.5,.5,2.5),(-2.5,-.5,-.5,.5),(.5,-.5,2.5,.5)]
        for x0,y0,x1,y1 in q:s.poly([(x+a*u,y+b*u,0) for a,b in((x0,y1),(x1,y1),(x1,y0),(x0,y0))],[(0,0)]*4,flat(c),(0,0,1),emi=1,a=.98,two=True,cast=False)
for k in range(3):q=mk(stars,k);add(f'stars{k}',q,O,M.baker().occluders(q))
s=nw();s.disc(0,0,0,1,flat('2A1040'),n=16,a=.42,emi=1);add('shade',s,O,M.baker().occluders(s))
s=nw();s.box(-.035,-.055,-.035,.035,.055,.035,flat('FFFFFF'),emi=1.2,a=.85);add('dash',s,O,M.baker().occluders(s))
s=nw();star3(s,(0,-.15,0),1);add('star',s,O,M.baker().occluders(s))
M.write(OUT+'tower/tower.bin',OUT+'textures/tower/scene.png',exact=True)
