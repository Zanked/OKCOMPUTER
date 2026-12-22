"""Собирает 3D для «Кото-ралли»: карты, гонщиков, колёса, шапки, предметы, эффекты, гараж (race/race.bin) и атлас с
запечённым светом. Трассы — отдельно, race_maps.py. usage: python3 tools/games/gen_race_mesh.py"""
from race_items import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/';O=(0,0,0)
def nw():return Scene((0,3,6),0,-.4,46)
DAY=dict(sun=(-.42,.85,.62),suncol=(.52,.47,.38),up=(.70,.69,.76),dn=(.56,.52,.62),ao=.5,aor=.34,bounce=.14,front=(.27,.25,.24))                # front — подсветка лиц: в гараже и на пьедестале карты стоят к нам передом
EVEN=dict(sun=(0,1,0),suncol=(0,0,0),up=(1.,.99,1.03),dn=(1.,.99,1.03),ao=.35,aor=.2,bounce=0)
ROOM=dict(sun=(.35,.8,.7),suncol=(.42,.38,.34),up=(.56,.54,.68),dn=(.52,.46,.60),ao=.55,aor=.7,bounce=.14)
M=Mesh(nw,[],size=2048,**DAY);mk,add=M.mk,M.add
fl=nw();fl.poly([(-4,0,-4),(4,0,-4),(4,0,4),(-4,0,4)],[(0,0)]*4,flat('8C86A8'),(0,1,0))
def solo(n,fn,*a,floor=False,pv=O):q=mk(fn,*a);add(n,q,pv,M.baker().occluders(*([fl,q] if floor else [q])));return q
def wheels(s,i=0):
    for sg in(-1,1):
        for x,y,z,r,w in((.49,.19,-.60,.19,.18),(.53,.25,.48,.25,.24)):
            q=nw();wheel(q,i)
            for P,UV,ti,n,e,al,two,cast in q.polys:s.poly(P*np.array([w,r,r])+V3(sg*x,y,z),UV,q.tx[ti],n,e,al,two,cast)
WH=mk(wheels);ALL=['body','leg_l','leg_r','arm_l','arm_r','tail','tail_tip','head','ear_l','ear_r'];DR=mk(driver,0,ALL)
for i,fn in enumerate(BODY):
    p,t=nw(),nw();fn(At(p),At(t));b=M.baker().occluders(fl,p,t,WH,DR);add(f'k{i}_p',p,O,b);add(f'k{i}_t',t,O,b)
kart=[nw(),nw()];claw(At(kart[0]),At(kart[1]))
M.light=EVEN
for i in range(6):solo(f'w{i}',wheel,i)
M.light=DAY
add('rudder',mk(rudder),O,M.baker().occluders(mk(rudder)))
pv=driver(nw(),0)
for c in range(6):
    b=M.baker().occluders(*kart,mk(driver,c,ALL));hb=M.baker().occluders(mk(driver,c,ALL))
    add(f'c{c}_body',mk(driver,c,['body','leg_l','leg_r']),O,b)
    for n,only in(('arm_l',['arm_l']),('arm_r',['arm_r']),('tail',['tail','tail_tip'])):add(f'c{c}_{n}',mk(driver,c,only),pv[n][1],b)
    T0=COAT6[c]
    for f,k in enumerate((0,1,3,2)):                                          # обычное лицо, моргает, жмурится, радуется
        COAT6[c]=eyes(T0,k,'FFE27A' if c in(3,5) else None);add(f'c{c}_head{f}',mk(driver,c,['head']),HO,hb)
    COAT6[c]=T0;add(f'c{c}_ears',mk(driver,c,['ear_l','ear_r']),HO,hb);q=mk(onhead,helm_e,FUR[c]);add(f'c{c}_hears',q,HO,M.baker().occluders(q,mk(onhead,helm_p)))
hp,ht=mk(onhead,helm_p),mk(onhead,helm_t);hb=M.baker().occluders(hp,ht,mk(driver,0,['body']));add('helm_p',hp,HO,hb);add('helm_t',ht,HO,hb)
for i,h in enumerate(HATS):
    if h:q=mk(cap,h);add(f'hat{i}',q,HO,M.baker().occluders(q))
for v in(0,1):q=mk(scarf,v);add(f'scarf{v}',q,O,M.baker().occluders(q))
for i,c in enumerate(('FFC23A','FF7AB8','4AC8F2','5CD07E')):solo(f'boxq{i}',boxq,c)
solo('yarn',yarn);solo('mouse',mouse,floor=True);solo('vac',vac,floor=True)
M.light=EVEN
for n,fn,*a in(('fish',fish),('milk',milk),('beam',beam),('spray0',spray,0),('spray1',spray,1),('spray2',spray,2),('wave',wave),('dot',dot),('target',target),('dizzy',dizzy),('flame0',flame,'2E8CFF','6FD0FF','F0FCFF'),('flame1',flame,'FF7A2E','FFC23A','FFF6C8'),('flame2',flame,'B04AF2','FF8AF0','FFF0FF'),('puff',puff_),('shadow',shadow),('spot',spotsh),('bubble',bubble),('loops',loops),('lamp',lamp),('swirl',swirl),('pointer',pointer),('fuse0',fuse,0),('fuse1',fuse,1)):solo(n,fn,*a)
M.light=DAY
solo('light',lightbox);solo('carton',carton);solo('cup',cup);solo('bomb',bomb,'F2455A');solo('bomb_hot',bomb,'FFFFFF',True)
q=mk(stage);p=mk(pedestal);cu=mk(curtain);add('stage',q,O,M.baker().occluders(q,cu));add('podium',p,O,M.baker().occluders(q,p));add('curtain',cu,O,M.baker().occluders(q,cu))
M.light=ROOM;L=[(0,4.1,-3.2,(.42,.18,.40),4.5),(-1.5,3.6,2,(.40,.34,.26),7.5),(4.6,3.0,-3.2,(.20,.18,.30),3.5)]
g=mk(garage);tt=mk(turntable);b=M.baker(L).occluders(g,tt);add('garage',g,O,b);add('turntable',tt,O,b)
M.write(OUT+'race/race.bin',OUT+'textures/race/scene.png',exact=True)
