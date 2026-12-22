"""Собирает 3D для «Бомберов»: пять арен, ящики, котобомбы, взрывы, бонусы, котиков с шапками, пьедестал (bombers.bin) и
атлас с запечённым светом. usage: python3 tools/games/gen_bombers_mesh.py"""
from bombers_things import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/';O=(0,0,0)
M=Mesh(nw,[],size=2048,**BL['garden']);mk,add=M.mk,M.add
def light(m):M.light=BL[m]
def eyes():
    """откуда бывает камера: обычный вид, наезды, облёт заставки"""
    for x,y,z,yw,p in((0,10.55,7.75,0,-.945),(0,11.2,9.2,0,-.89),(-4,9.4,8.2,-.38,-.86),(4,9.4,8.2,.38,-.86),(-6,8.6,7.2,-.62,-.80),(6,8.6,7.2,.62,-.80),(0,6.5,5.6,0,-.90),(-4.2,6.3,3.4,0,-.92),(4.2,6.3,3.4,0,-.92),(-4.2,6.3,7.0,0,-.92),(4.2,6.3,7.0,0,-.92),(0,6.3,2.2,0,-.92)):yield np.array([x,y,z],float),yw,p
def sky(im):
    """небо: лист в 1 единице от глаз, 1 точка картинки = 1 точка экрана при обычном угле обзора, с запасом по краям"""
    h,w=im.shape[:2];f=2*math.tan(math.radians(46)/2)/H;t=np.dstack([np.clip(im,0,255).astype(np.float32),np.full((h,w),255,np.float32)]);q=nw();a,b=w/2*f,h/2*f;q.poly([(-a,b,0),(a,b,0),(a,-b,0),(-a,-b,0)],[(0,0),(w,0),(w,h),(0,h)],t,(0,0,1),emi=1,cast=False)
    for x0,x1,y0,y1,c in((-3*a,3*a,3*b,b,im[0].mean(0)),(-3*a,3*a,-b,-3*b,im[-1].mean(0)),(-3*a,-a,b,-b,im[:,:4].mean((0,1))),(a,3*a,b,-b,im[:,-4:].mean((0,1)))):q.poly([(x0,y0,0),(x1,y0,0),(x1,y1,0),(x0,y1,0)],[(0,0)]*4,flat(np.array(c)),(0,0,1),emi=1,cast=False)
    return q
def grad(a,b,n=24):return np.array([[rgb(a)*(1-i/(n-1))+rgb(b)*i/(n-1)]*8 for i in range(n)])
T0=time.time()
SKYS={'garden':grad('BFE8FF','9ADC8C'),'ice':grad('A8C4F0','DCE8FA'),'neon':grad('120C30','1A1040'),'orbit':sky_orbit(),'bakery':grad('F2C8A8','A8714E')}
for m in ST:
    light(m);add('sky_'+m,sky(SKYS[m]),O,M.baker().occluders(mk(discq,0,0,.1,'FFFFFF')))
    q=mk(ARENA[m]);vis=M.visible(q,eyes());b=M.baker().occluders(q);add('arena_'+m,q,O,b,keep=vis);print(m,'многоугольников',int(vis.sum()),'из',len(vis),round(time.time()-T0),'с',flush=True)
    fl=nw();fl.poly([(-1.5,0,-1.5),(1.5,0,-1.5),(1.5,0,1.5),(-1.5,0,1.5)],[(0,0)]*4,flat({'garden':'9CD874','ice':'B8E0F6','neon':'30285A','orbit':'545EA0','bakery':'FBD4D0'}[m]),(0,1,0))
    for v in(0,1):q=mk(crate,m,v);add(f'crate_{m}{v}',q,O,M.baker().occluders(fl,q))
    q=mk(block,m);add('block_'+m,q,O,M.baker().occluders(fl,q));q=mk(plank,m);add('plank_'+m,q,O,M.baker().occluders(q))
    for p in'che':q=mk(blast,m,p);add(f'blast_{m}_{p}',q,O,M.baker().occluders(q))
    add('glow_'+m,mk(glowq,FIRE[m][0]),O,M.baker().occluders(fl))
light('bakery');fl=nw();fl.poly([(-3,0,-3),(3,0,-3),(3,0,3),(-3,0,3)],[(0,0)]*4,flat('B8A8D0'),(0,1,0))
def solo(n,fn,*a,floor=False,pv=O):q=mk(fn,*a);add(n,q,pv,M.baker().occluders(*([fl,q] if floor else [q])))
for i in range(4):
    c=SEATC[i];solo(f'bomb_{i}',bomb,c,floor=True)
    for j in range(4):solo(f'tail_{i}{j}',tailp,c,j)
    solo(f'dash_{i}',dashring,c);solo(f'paint_{i}',paint,i,floor=True);solo(f'disc_{i}',disc,i)
solo('bomb_hot',bomb,'FFFFFF',True)
for v in(0,1):solo(f'spark_{v}',spark,v)
for i in range(8):
    if IC[i]:solo(f'item_{i}',item,i)
solo('dash_w',dashring,'FFFFFF',.45)
for n,fn in(('crown',crown),('mark',mark),('tele',tele),('belt',arrow_belt),('warn',warn),('cloud',cloud3),('halo',halo),('scorch',scorch),('shadow',shadow),('fish',fish),('bubble',bubble),('spin',bug_spin)):solo(n,fn)
for i,(c,c2,g) in enumerate((('E8468C','5A2A8C',CY),('3EA8F2','2A3A8C',MG),('FFC93A','8A5A2A',GR))):solo(f'aircar_{i}',aircar,c,c2,g)
solo('oven_l',oven_hot,1);solo('oven_r',oven_hot,-1)
for k in range(5):solo(f'bug_{k}',bug,k,floor=True)
q=mk(stage);p=mk(podium);cu=mk(curtain);add('stage',q,O,M.baker().occluders(q,cu));add('podium',p,O,M.baker().occluders(q,p));add('curtain',cu,O,M.baker().occluders(q,cu))
# ---------------------------------------------------------------- котики: детали по суставам; шапки — в точке шеи, лицом к −z
K=2.05/32;WHO=('food','games','tools','food');light('garden')
def cat(s,i,only,rot=None):return s.cat((0,0,0),scale=K,T=catT(COATS[i],WHO[i]),hide=('lids','parcel','scooter'),rot=rot or {},only=only)
for i in range(4):
    st=mk(cat,i,None,{'arm_l':(1.5,0,0),'arm_r':(1.5,0,0)});b=M.baker().occluders(st);pv=st.ret
    for n,only in(('body',['body','bag']),('head',['head','ear_l','ear_r']),('cap',['cap']),('arm_l',['arm_l']),('arm_r',['arm_r']),('leg_l',['leg_l']),('leg_r',['leg_r']),('tail',['tail','tail_tip'])):add(f'{COATS[i]}_{n}',mk(cat,i,only,{'arm_l':(1.5,0,0),'arm_r':(1.5,0,0)}),pv['head' if n=='cap' else n][1],b)
def hatm(s,i):
    q=nw();hat(q,i);put(s,q,(0,10*K,-.5*K),ry(math.pi),K)
for i in range(1,HATS):solo(f'hat_{i}',hatm,i)
def propm(s):q=nw();propel(q);put(s,q,O,N3,K)
solo('propel',propm);solo('helmet',helm)
M.write(OUT+'bombers/bombers.bin',OUT+'textures/bombers/scene.png')
