"""Собирает 3D для «Под крышкой»: сетки (lids.bin) и атлас с запечённым светом.
usage: python3 tools/games/gen_lids_mesh.py"""
from lids_scene import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/'
M=Mesh(new,LAMPS,sun=SUNL,**LIGHT_);mk,add=M.mk,M.add
def eyes_range():
    """откуда смотрит игра: стол, пролёт в начале, облёт на заставке"""
    for ty in(.4,1.2):
        T=np.array([0,ty,-1.2])
        for d in(7.2,8.6,10.0):
            for h in(.2,.36,.52,.62):
                for th in np.linspace(-.36,.36,9):e=T+np.array([math.sin(th)*d*math.cos(h),math.sin(h)*d,math.cos(th)*d*math.cos(h)]);f=(T-e)/np.linalg.norm(T-e);yield e,math.atan2(-f[0],-f[2]),math.asin(f[1])
    yield EYE,YAW,PITCH
ALL=BOD+HED+['arm_l','arm_r']
st=mk(static);ma=mk(matre,ALL);bk=M.baker().occluders(st,ma);vis=M.visible(st,eyes_range());add('static',st,(0,0,0),bk,keep=vis);print('статика',vis.sum(),'из',len(vis))
for k in range(4):add(f'bulbs{k}',mk(bulbs,k),(0,0,0),bk)
for w,fn,n in(('ma',matre,5),('th',thief,4)):
    b=bk if w=='ma' else M.baker().occluders(st,mk(thief,ALL))
    for f in range(n):q=mk(fn,HED,f);add(f'{w}_head{f}',q,q.ret['head'][1],b)
    q=mk(fn,BOD);add(f'{w}_body',q,q.ret['body'][1],b)
    for a in('arm_l','arm_r'):q=mk(fn,[a]);add(f'{w}_{a}',q,q.ret[a][1],b)
# ---------------------------------------------------------------- посуда и сладости: запекаем на свободном месте стола
AT_=(-.69,0,.7);tb=mk(table);pq=mk(plate0);b=M.baker()
def on(q,y=0):return M.moved(q,(AT_[0],AT_[1]+y,AT_[2]))
b.occluders(st,ma,on(pq));add('plate',pq,(0,0,0),b,AT_)
dm,el,er=mk(dome),mk(lear,-1),mk(lear,1);fc={f:mk(lface,f) for f in FACES};up=(AT_[0],.055,AT_[2])
b.occluders(st,ma,on(pq),on(dm,.055),on(el,.055),on(er,.055));add('lid',M.merge(dm,el,er,fc['sleep']),(0,0,0),b,up);add('lid_dome',dm,(0,0,0),b,up)
for n,q,x in(('l',el,-1),('r',er,1)):add('lid_ear_'+n,q,(x*.27*LK,.42*LK,0),b,up)
for f in FACES:add('lid_'+f,fc[f],(0,0,0),b,up)
for n,fn in DISH:q=mk(fn);b.occluders(st,ma,on(pq),on(q,.065));add('dish_'+n,q,(0,0,0),b,(AT_[0],.065,AT_[2]))
for n,fn,x in(('l',deco_l,-3.55),('r',deco_r,3.55)):q=mk(fn);P=(x,0,-.75);b.occluders(st,ma,M.moved(q,P));add('deco_'+n,q,(0,0,0),b,P)
b.occluders(st,ma)
# ---------------------------------------------------------------- свечение под найденной парой и тени
def ring_glow(s):
    for r0,r1,c,a in((.63,.70,'FFE27A',1),(0,.63,'FFF6C8',.8)):
        n=20
        for i in range(n):
            t0,t1=-i/n*2*math.pi,-(i+1)/n*2*math.pi;P=[(r1*math.cos(t0),0,r1*math.sin(t0)),(r1*math.cos(t1),0,r1*math.sin(t1)),(r0*math.cos(t1),0,r0*math.sin(t1)),(r0*math.cos(t0),0,r0*math.sin(t0))];s.poly(P if r0 else P[:3],[(0,0)]*(4 if r0 else 3),flat(c),(0,1,0),emi=1.02,a=.99*a,cast=False)
add('ring',mk(ring_glow),(0,0,0),b)
fl=new();fl.poly([(-8,0,-8),(8,0,-8),(8,0,8),(-8,0,8)],[(0,0)]*4,flat('FBE2EA'),(0,1,0));Z=(0,0,0)
def at0(q,y=0):return M.moved(q,(0,y,0))
M.decal('shadow_lid',-.95,1.15,-.95,.85,0,[fl],[at0(pq),at0(dm,.055)],Z,k=16,lamps=[]);M.decal('shadow_plate',-.8,.9,-.8,.75,0,[fl],[at0(pq)],Z,k=16,lamps=[]);M.decal('shadow_up',-.9,1.1,-1.0,.8,0,[fl],[at0(dm,1.0)],Z,k=16,lamps=[])
M.decal('shadow_deco',-1.0,1.3,-1.1,1.0,0,[fl],[at0(mk(deco_r))],Z,k=16,lamps=[]);tq=mk(thief,ALL);tf=new();tf.poly([(-TX,0,TZ0),(TX,0,TZ0),(TX,0,TZ1),(-TX,0,TZ1)],[(0,0)]*4,flat('FBE2EA'),(0,1,0));M.decal('shadow_thief',-TX,-2.3,-1.4,1.8,0,[tf],[tq],Z,k=16,lamps=LAMPS)
M.write(OUT+'lids/lids.bin',OUT+'textures/lids/scene.png')
