"""Собирает 3D для «Котика-курьера»: четыре карты кусками, препятствия, котики, небо (courier.bin) и атлас с запечённым светом.
usage: python3 tools/games/gen_courier_mesh.py"""
from courier_things import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/';Z=(0,0,0)
M=Mesh(new,[],size=2048,**{k:v for k,v in LIGHTS['city'].items()});mk,add=M.mk,M.add
def light(m,lamps=()):M.light=LIGHTS[m];M.lamps=list(lamps)
def eyes_road():
    """откуда смотрит игра: из-за спины котика на всех дорожках, с крыш и в турбо; в начале — облёт вокруг"""
    for z in(9,5,1,-3,-7,-11,-15):
        for x in(-1.4,.3,2.0):
            for y,p in((2.35,-.2),(4.2,-.25)):
                for yw in(-.32,0,.32):yield np.array([x,y,z+.0]),yw,p
    for z in(4,-2,-6,-10,-14,-20):
        for x in(0,2.4):
            for yw in(1.0,1.9,2.6,3.2):yield np.array([x,1.8,z+.0]),yw,-.12
def edge_on(q):
    """соседние куски дороги: тени и углы на стыках"""
    a=M.moved(q,(0,0,-L));b=M.moved(q,(0,0,L));return[a,b]
def sky(m):
    """небо: лист в 1 единице от глаз, 1 точка картинки = 1 точка экрана при обычном угле обзора; начало — горизонт"""
    im=np.clip(SKY[m](),0,255).astype(np.float32);t=np.dstack([im,np.full(im.shape[:2],255,np.float32)]);f=1/(H/2/math.tan(math.radians(62)/2));q=new();k=6
    q.poly([(-SW/2*f,HZ*f,0),(SW/2*f,HZ*f,0),(SW/2*f,-(SH_-HZ)*f,0),(-SW/2*f,-(SH_-HZ)*f,0)],[(0,0),(SW,0),(SW,SH_),(0,SH_)],t,(0,0,1),emi=1,cast=False);w=SW/2*f;y0,y1=HZ*f,-(SH_-HZ)*f
    for x0,x1,a,b,c in((-3*w,3*w,y1,y1-4,im[-1].mean(0)),(-3*w,3*w,y0+3,y0,im[0].mean(0)),(-3*w,-w,y0,y1,im[:HZ].mean((0,1))),(w,3*w,y0,y1,im[:HZ].mean((0,1)))):q.poly([(x0,a,-.001),(x1,a,-.001),(x1,b,-.001),(x0,b,-.001)],[(0,0)]*4,flat(np.array(c)),(0,0,1),emi=1,cast=False)      # запас по краям
    return q
T0=time.time()
for m in MAPS:
    light(m);add('sky_'+m,sky(m),Z,M.baker().occluders(mk(shadow)))
    for v in range(NSEG):
        q=mk(SEG[m],v);vis=M.visible(q,eyes_road());light(m,q.lamps);b=M.baker().occluders(q,*edge_on(q));add(f'{m}_seg{v}',q,Z,b,keep=vis)
        if m=='neon':r=new();q2=new();mirror(q,r);add(f'neon_mir{v}',r,Z,b)
        print(m,v,'многоугольников',int(vis.sum()),'из',len(vis),round(time.time()-T0),'с',flush=True)
    if m=='neon':add('neon_road',mk(road_neon),Z,b)
    light(m);fl=new();ground(fl,-6,6,flat({'city':'C9BFD8','neon':'30256A','space':'6C74A8','sea':'8FB6C4'}[m]),z0=6,z1=-12,k=1)
    if m=='space':
        for i in range(3):q=new();pad(q,0,4,(MG,CY,VI)[i],i);add(f'space_pad{i}',q,Z,M.baker().occluders(q))
        fl=new();ground(fl,-6,6,flat('6C74A8'),z0=0,z1=-10,k=1)
    for k in KINDS+('ramp',):q=mk(thing(k,m));add(f'{m}_{k}',q,Z,M.baker().occluders(fl,q))
light('city');fl=new();ground(fl,-6,6,flat('C9BFD8'),z0=6,z1=-6,k=1)
for n,fn in(('fish',fish),('bubble',bubble),('parcel',parcel),('zone',zone),('beam',beam),('shadow',shadow),('shadow_long',shadow_long),('portal',portal),('swirl',swirl),('chaser',chaser),('brush',brush),('stand',stand),('rockets',rockets),('flame',flame),('tanks',tanks),('helmet',helmet)):q=mk(fn);add(n,q,(0,2.6,0) if n=='portal' else Z,M.baker().occluders(*([fl,q] if n=='chaser' else [q])))
# ---------------------------------------------------------------- котики: детали по суставам, шкура — от курьеров мода
K=1.6/32;WHO={'ginger':'food','grey':'games','cream':'tools','tuxedo':'food'}
ALL=['head','ear_l','ear_r','cap','body','bag','arm_l','arm_r','leg_l','leg_r','tail','tail_tip','scooter','wheel_f','wheel_b','stem','bar','lamp']
def cat(s,coat,only,scooter=True,rot=None,hide=()):return s.cat((0,0,0),scale=K,T=catT(coat,WHO[coat]),hide=('lids','parcel')+(() if scooter else('scooter',))+tuple(hide),rot=rot or {},only=only)
names=set(cat(new(),'ginger',None).keys());print('суставы:',sorted(names))
sc=[n for n in names if n in('scooter','wheel_f','wheel_b','stem','bar') or n not in('head','ear_l','ear_r','cap','body','bag','arm_l','arm_r','leg_l','leg_r','tail','tail_tip','rider')]
for coat in WHO:
    full=mk(cat,coat,None);bk=M.baker().occluders(full);pv=full.ret
    for n,only in(('scooter',sc),('leg_l',['leg_l']),('leg_r',['leg_r']),('body',['body','bag']),('head',['head','ear_l','ear_r','cap']),('arm_l',['arm_l']),('arm_r',['arm_r']),('tail',['tail','tail_tip'])):add(f'{coat}_{n}',mk(cat,coat,only),pv[n][1],bk)
    st=mk(cat,coat,None,False,{'arm_l':(1.5,0,0),'arm_r':(1.5,0,0)},('cap','bag'));bk=M.baker().occluders(st);pv=st.ret      # заказчик: стоит без самоката, руки вниз
    for n,only in(('body',['body']),('head',['head','ear_l','ear_r']),('arm_l',['arm_l']),('arm_r',['arm_r'])):add(f'{coat}_c{n}',mk(cat,coat,only,False,{'arm_l':(1.5,0,0),'arm_r':(1.5,0,0)},('cap','bag')),pv[n][1],bk)
    for n in('leg_l','leg_r'):add(f'{coat}_c{n}',mk(cat,coat,[n],False),pv[n][1],bk)
M.write(OUT+'courier/courier.bin',OUT+'textures/courier/scene.png')
rewrite(OUT+'courier/courier.bin',2.,lambda n:'_seg' in n or n.startswith('neon_mir') or n=='neon_road')      # дорога гнётся вся одинаково
