"""Собирает 3D «Мурбола» с запечённым светом (pinball/pinball.bin). usage: python3 tools/games/gen_pinball_mesh.py"""
from pin_scene import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/';O=(0,0,0);EYE=(0,19.6,7.6);PT=math.atan2(-19.6,13.95)
def nw():return Scene(EYE,0,PT,42)
L=dict(sun=(-.35,.95,.40),suncol=(.40,.38,.42),up=(.74,.70,.88),dn=(.50,.46,.68),ao=.55,aor=.6,soft=.10)
LAMP=[(BUMP[0][0],2.2,BUMP[0][1]+.4,(.25,.55,.75),5),(BUMP[1][0]+.2,2.2,BUMP[1][1]+.4,(.75,.25,.50),5),(CX,2.2,BUMP[2][1]+.55,(.85,.65,.25),5.5),(CX,3,1.2,(.55,.42,.40),6),(3.5,2.5,-10,(.2,.5,.7),4),(CX,4,-11,(.5,.4,.6),6)]
M=Mesh(nw,LAMP,size=2048,**L);mk,add=M.mk,M.add
EYES=[((x,y,z),yw,p) for x,y,z,yw,p in((0,19.6,7.6,0,PT),(-4,17,9,-.2,PT+.15),(4,17,9,.2,PT+.15),(0,14,9,0,PT+.25))]
wl,cb,tr,gd,co=mk(walls),mk(cabinet),mk(trim),mk(guides),mk(corners);bb=[mk(bumpbase,c) for c in('5AE0FF','FF6EB4','FFD23F')];gb,bw,rr=mk(glutbase),mk(bowlbase),mk(ramprails);hd=[mk(bumphead,c,'open') for c in('tux','cream','grey')];gl=mk(glut,True)
mv=M.moved;at=lambda q,x,z,y=0:mv(q,(x,y,z));things=[wl,cb,tr,gd,co,rr,at(gb,*CAT),at(gl,CAT[0],CAT[1],1.75),at(bw,*BOWL)]+[at(q,*p) for q,p in zip(bb,BUMP)]+[at(q,*p,.62) for q,p in zip(hd,BUMP)]
for k in range(3):q=mk(fieldmesh,k);add(f'field{k}',q,O,M.baker().occluders(q,*things))
allo=M.baker().occluders(*things)
for n,q in(('walls',wl),('trim',tr),('guides',gd),('corners',co),('rails',rr)):add(n,q,O,allo,keep=M.visible(q,EYES))
M.lamps=[];cbk=M.baker().occluders(cb);add('cabinet',cb,O,cbk,keep=M.visible(cb,EYES));M.lamps=LAMP
def solo(n,fn,*a,lamps=(),pv=O):q=mk(fn,*a);b=Baker(M.at,list(lamps),**L);add(n,q,pv,b.occluders(q));return q
for n,q,p in(('glutbase',gb,CAT),('bowl',bw,BOWL)):add(n,q,O,allo,shift=(p[0],0,p[1]))
for i,(q,p) in enumerate(zip(bb,BUMP)):add(f'bump{i}',q,O,allo,shift=(p[0],0,p[1]))
FILL=[(0,3,2.5,(.35,.30,.34),6)]
for i,c in enumerate(('tux','cream','grey')):
    for l in('open','happy','squint'):solo(f'head{i}_{l}',bumphead,c,l,lamps=FILL)
solo('glut_open',glut,True,lamps=FILL);solo('glut_shut',glut,False,lamps=FILL)
for c in('ginger','grey','tux'):solo(f'paw_{c}',paw,c,lamps=[(0,3,1,(.40,.32,.30),6)])
for i in range(4):solo(f'fish{i}',target,i,lamps=[(0,2,2,(.3,.3,.3),5)])
solo('slot',slot);solo('glass',glass);solo('bowlfish',bowlfish)
for i,sg in enumerate((-1,1)):solo(f'rubber{i}_0',rubber,sg,0);solo(f'rubber{i}_1',rubber,sg,.30)
solo('neon0',neon,0);solo('neon1',neon,1);solo('floor',rampfloor);solo('chevron',chevron)
solo('ball',ball);solo('shade',disc1,'100820',.42);solo('trail',disc1,'FFFFFF',.62);solo('ring',lambda s:[s.poly([(1.0*math.cos(a),0,1.0*math.sin(a)),(1.0*math.cos(b),0,1.0*math.sin(b)),(.84*math.cos(b),0,.84*math.sin(b)),(.84*math.cos(a),0,.84*math.sin(a))],[(0,0)]*4,flat('FFFFFF'),(0,1,0),a=.8,emi=1,two=True,cast=False) for a,b in((i/20*2*math.pi,(i+1)/20*2*math.pi) for i in range(20))])
solo('lamp',lampon);solo('lampdot',lampdot);solo('coil',coil);solo('plunger',plunger);solo('hall',hall)
M.write(OUT+'pinball/pinball.bin',OUT+'textures/pinball/scene.png',exact=True)
