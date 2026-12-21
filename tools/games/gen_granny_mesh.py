"""Собирает 3D для «Бабушкиного торта»: сетки (granny.bin) и атлас с запечённым светом.
usage: python3 tools/games/gen_granny_mesh.py"""
from granny_scene import *
from mesh import *
OUT=REPO+'src/games/resources/assets/retrotech_games/'
M=Mesh(new,LAMPS,sun=SUNL,**LIGHT_);mk,add=M.mk,M.add;ALL=BOD+HED+['arm_l','arm_r']
def eyes_range():
    """откуда смотрит игра: стол, облёт на заставке, наезды"""
    for ty in(1.6,2.2):
        T=np.array([.6,ty,-1.0])
        for d in(6.4,7.8,9.2):
            for h in(.08,.2,.32):
                for th in np.linspace(-.34,.34,9):e=T+np.array([math.sin(th)*d*math.cos(h),math.sin(h)*d,math.cos(th)*d*math.cos(h)]);f=(T-e)/np.linalg.norm(T-e);yield e,math.atan2(-f[0],-f[2]),math.asin(f[1])
    yield EYE,YAW,PITCH
def gold(s,face='sleep',ears=True):
    dome(s,GK,GC)
    if ears:lear(s,-1,GK,GC);lear(s,1,GK,GC)
    if face:lface(s,face,GK)
st=mk(static);gr=mk(granny,ALL);on=mk(onions);mt=[mk(matr,i) for i in range(3)];gd=M.moved(mk(gold),(QP[0],1.12,QP[2]))
bk=M.baker().occluders(st,gr,on,*mt);b2=M.baker().occluders(st,gr,on,*mt,gd)
vis=M.visible(st,eyes_range());add('static',st,(0,0,0),bk,keep=vis);print('статика',vis.sum(),'из',len(vis))
add('onions',on,(-6.05,4.4,ZW+.12),bk)
for i,q in enumerate(mt):add(f'matr{i}',q,(MAT[i][0],W0[2],ZW+.27),bk)
add('fish',mk(fish),(0,0,0),bk,(.35,3.98,ZW+.10))
for n,l,r in(('hand_h',.20,.026),('hand_m',.32,.018)):add(n,mk(hand,l,r),(0,0,0),bk,(CLK[0],CLK[1],ZW+.135))
for f in range(5):q=mk(granny,HED,f);add(f'gr_head{f}',q,q.ret['head'][1],bk)
q=mk(granny,BOD);add('gr_body',q,q.ret['body'][1],bk)
for a in('arm_l','arm_r'):q=mk(granny,[a]);add('gr_'+a,q,q.ret[a][1],bk)
# ---------------------------------------------------------------- золотая крышка
G=(QP[0],1.12,QP[2]);add('gold_dome',mk(lambda s:dome(s,GK,GC)),(0,0,0),b2,G)
for n,x in(('l',-1),('r',1)):add('gold_ear_'+n,mk(lear,x,GK,GC),(x*.27*GK,.42*GK,0),b2,G)
for f in FACES:add('gold_'+f,mk(lface,f,GK),(0,0,0),b2,G)
# ---------------------------------------------------------------- слои: запекаем на подставке
A=(CP[0],CP[1]+.28,CP[2]);b=M.baker();lay=mk(layer,'straw');b.occluders(st,gr,M.moved(lay,A))
for f in FLAV:add('layer_'+f,mk(layer,f),(0,0,0),b,(A[0],A[1]+LH+CH,A[2]))
crm=mk(cream);b.occluders(st,gr,M.moved(lay,A));add('cream',crm,(0,0,0),b,(A[0],A[1]+LH,A[2]))
tq=mk(topping);b.occluders(st,gr,M.moved(lay,A),M.moved(tq,(A[0],A[1]+LH,A[2])));add('topping',tq,(0,0,0),b,(A[0],A[1]+LH,A[2]))
# ---------------------------------------------------------------- тени
Z=(0,0,0);fl=new();fl.poly([(-8,0,-8),(8,0,-8),(8,0,8),(-8,0,8)],[(0,0)]*4,flat('F1EAF6'),(0,1,0))
M.decal('shadow_cake',-.92,.98,-.95,.92,0,[fl],[lay],Z,k=16,lamps=[]);M.decal('shadow_gold',-1.4,1.9,-1.5,1.35,0,[fl],[mk(gold)],Z,k=12,lamps=[])
M.write(OUT+'granny/granny.bin',OUT+'textures/granny/scene.png')
