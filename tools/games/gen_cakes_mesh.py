"""Собирает 3D для «Фабрики тортов»: сетки (cakes.bin) и атлас с запечённым светом (cakes_3d.png).
usage: python3 tools/games/gen_cakes_mesh.py  (из корня репозитория или откуда угодно)"""
from cakes_scene import *
from bake import *
import struct,time,sys
OUT=REPO+'src/games/resources/assets/retrotech_games/';os.makedirs(OUT+'textures/cakes',exist_ok=True);os.makedirs(OUT+'cakes',exist_ok=True)
t0=time.time();AT=Atlas(1024,1024);PARTS=[]
def merge(*sc):
    q=new()
    for a in sc:
        for P,UV,ti,n,e,al,two,cast in a.polys:q.poly(P,UV,a.tx[ti],n,e,al,two,cast)
    return q
def moved(a,d,k=1):
    q=new()
    for P,UV,ti,n,e,al,two,cast in a.polys:q.poly(P*k+np.array(d,float),UV,a.tx[ti],n,e,al,two,cast)
    return q
def mk(fn,*a,**k):q=new();q.ret=fn(q,*a,**k);return q
def add(name,scene,pivot,baker,shift=(0,0,0),keep=None):
    """shift — где деталь стоит при запекании; в файл она пишется относительно pivot (в своих координатах)"""
    out=baker.part(moved(scene,shift) if any(shift) else scene,keep);pv=np.array(pivot,float)+np.array(shift,float);PARTS.append((name,np.array(pivot,float),[(P-pv,i,m,bl) for P,i,m,bl in out]))
# ---------------------------------------------------------------- что видно с камер игры
def eyes_range():
    for ty in(1.8,2.5):
      T=np.array([.95,ty,-1.3])
      for d in(8.0,9.2):
        for h in(.14,.25,.36):
            for th in np.linspace(-.46,.46,9):
                e=T+np.array([math.sin(th)*d*math.cos(h),math.sin(h)*d,math.cos(th)*d*math.cos(h)]);f=(T-e)/np.linalg.norm(T-e);yield e,math.atan2(-f[0],-f[2]),math.asin(f[1])
    for k in np.linspace(0,1,6):yield (EYE[0]+k*1.6,EYE[1]-k*1.2,EYE[2]-k*2.4),YAW-k*.18,PITCH+k*.07       # наезд на курьера
def visible(s):
    own=np.concatenate([[i]*(len(p[0])-2) for i,p in enumerate(s.polys)]).astype(int);seen=np.zeros(len(s.polys),bool);n=len(s.P);tt=np.zeros((1,n,4),np.float32);k=np.arange(n)+1;tt[0,:,0]=k%256;tt[0,:,1]=k//256;tt[0,:,3]=255
    U,TT,TX=s.U,s.T,s.tx;s.U=[np.array([[i+.5,.5]]*3) for i in range(n)];s.T=[0]*n;s.tx=[tt];op=np.where(np.array(s.A)>=1)[0]
    for e,yw,pt in eyes_range():
        m=W*H;zb=np.full(m,1e9,np.float32);al=np.zeros(m*3,np.float32);nb=np.zeros(m*3,np.float32);eb=np.zeros(m,np.float32);s._draw(op,np.array(e),rx(-pt)@ry(-yw),s.f*.97,W,H,0,0,zb,al,nb,eb,(1,1,1));a=al.reshape(-1,3).round().astype(int);i=np.unique(a[:,0]+a[:,1]*256);seen[own[i[i>0]-1]]=True
    s.U,s.T,s.tx=U,TT,TX
    for i,p in enumerate(s.polys):
        if p[5]<1:seen[i]=True
    return seen
st=mk(static);BODY_=['body','leg_l','leg_r'];HEAD_=['head','ear_l','ear_r'];chefs=mk(lambda s:[chefpart(s,w,BODY_+HEAD_+['arm_l','arm_r']) for w in'ab'])
ears=[mk(ear,x,MC[i],sx,ZF) for i,x in enumerate((X1,X2,X3)) for sx in(-1,1)];pr={k:mk(press,k) for k in SHAPE};cl=mk(claw);sp=mk(spoon)
rest=merge(chefs,*ears,pr['round'],cl,sp)
bk=Baker(AT,LAMPS).occluders(st,rest);vis=visible(st);add('static',st,(0,0,0),bk,keep=vis);print('статика',vis.sum(),'из',len(vis),round(time.time()-t0,1))
for i,x in enumerate((X1,X2,X3)):add(f'label_en{i}',mk(label,x,MC[i],('SPONGE','CREAM','DECOR')[i]),(0,0,0),bk)
for i,e in enumerate(ears):add(f'ear{i}',e,((X1,X2,X3)[i//2]+(-.66,.66)[i%2],TOPY,ZF-.2),bk)
for k in SHAPE:add('press_'+k,pr[k],(X1,2.08,CZ),bk)
add('claw',cl,(X3,1.86,CZ),bk);add('spoon',sp,(X1+.1,TOPY+.6,ZC+.2),bk)
for k,c in enumerate(('choc','pink','mint')):x=X2+(k-1)*.58;add('tank_'+c,mk(tankfill,c,x),(x,TOPY,ZC),bk)
add('chevron',mk(chevron),(0,0,0),bk)
# ---------------------------------------------------------------- повара и курьер
for w in'ab':
    P={}
    for f in range(4):q=mk(chefpart,w,HEAD_,f);P=q.ret;add(f'chef_{w}_head{f}',q,P['head'][1],bk)
    q=mk(chefpart,w,BODY_);add(f'chef_{w}_body',q,q.ret['body'][1],bk)
    for a in('arm_l','arm_r'):q=mk(chefpart,w,[a]);add(f'chef_{w}_{a}',q,q.ret[a][1],bk)
CB=dict(body=['body','leg_l','leg_r'],arm_l=['arm_l'],arm_r=['arm_r'],bag=['bag'],tail=['tail','tail_tip'],scooter=['scooter','stem','bar'],wheel_f=['wheel_f'],wheel_b=['wheel_b'])
co=mk(lambda s:courierpart(s,sum(CB.values(),[])+HEAD_+['cap']));bc=Baker(AT,LAMPS).occluders(st,rest,co)
for f in range(5):q=mk(courierpart,HEAD_+['cap'],f);add(f'courier_head{f}',q,q.ret['head'][1],bc)
for k,v in CB.items():q=mk(courierpart,v);add('courier_'+k,q,q.ret[v[0]][1] if k!='scooter' else CO['pos'],bc)
# ---------------------------------------------------------------- торты: запекаем на открытом месте ленты
SX=(X2+X3)/2;AT_=(SX,BY,BZ);bs=Baker(AT,LAMPS);plq=mk(pl)
def scene_at(*q):return [moved(a,AT_) for a in q]
bs.occluders(st,rest,*scene_at(plq));add('plate',plq,(0,0,0),bs,AT_);dq=mk(dough);bs.occluders(st,rest,*scene_at(plq,dq));add('dough',dq,(0,0,0),bs,AT_)
for sh in SHAPE:
    sq=mk(sponge,sh);bs.occluders(st,rest,*scene_at(plq,sq));add('sponge_'+sh,sq,(0,0,0),bs,AT_)
    for c in CREAM:iq=mk(icing,sh,c);bs.occluders(st,rest,*scene_at(plq,sq,iq));add(f'icing_{sh}_{c}',iq,(0,.63,0),bs,AT_);add(f'drips_{sh}_{c}',mk(drips,sh,c),(0,.70,0),bs,AT_)
    for d in DECOR:q=mk(decor,sh,d);bs.occluders(st,rest,*scene_at(plq,sq,iq,q));add(f'decor_{sh}_{d}',q,(0,.72,0),bs,AT_)
for d in DECOR:q=mk(topping,d,(0,0,0));bs.occluders(*scene_at(q));add('held_'+d,q,(0,0,0),bs,AT_)
for c in CREAM:q=mk(stream,c);bs.occluders(*scene_at(q));add('stream_'+c,q,(0,0,0),bs,AT_)
bq,wq_=mk(box),mk(bow);bs.occluders(st,*scene_at(bq));add('box',bq,(0,0,0),bs,AT_);bs.occluders(st,*scene_at(bq,moved(wq_,(0,1.22,0))));add('bow',moved(wq_,(0,1.22,0)),(0,1.22,0),bs,AT_)
# ---------------------------------------------------------------- тени-наклейки: насколько предмет затемняет пол или ленту
def decal(name,x0,x1,z0,z1,y,base,extra,pivot,k=16):
    w,h=int((x1-x0)*k),int((z1-z0)*k);zz,xx=np.mgrid[0:h,0:w];p=np.c_[x0+(xx.ravel()+.5)/k,np.full(w*h,y),z0+(zz.ravel()+.5)/k];n=np.tile([0,1,0.],(w*h,1));b=Baker(AT,LAMPS);a=b.occluders(*base).shade(p,n,48,96);c=b.occluders(*base,*extra).shade(p,n,48,96);r=np.clip(1-(c/a).mean(1),0,.8);r=np.where(r<.02,0,r).reshape(h,w)
    t=np.dstack([np.tile(np.array([38,22,60],np.uint8),(h,w,1)),(r*255).astype(np.uint8)]);i=AT.add(t);P=np.array([(x0,y,z0),(x1,y,z0),(x1,y,z1),(x0,y,z1)],float)-np.array(pivot);PARTS.append((name,np.array(pivot,float),[(P,i,np.array([(0.03,0.03),(w-.03,.03),(w-.03,h-.03),(.03,h-.03)]),True)]))
full=scene_at(plq,mk(sponge,'round'),mk(icing,'round','pink'));nb=new();nb.poly([(-6,BY,-8),(12,BY,-8),(12,BY,8),(-6,BY,8)],[(0,0)]*4,flat('575172'),(0,1,0))
decal('shadow_cake',SX-1.35,SX+1.6,Z0+.01,Z1,BY,[nb],full,AT_);PARTS[-1]=(PARTS[-1][0],np.zeros(3),PARTS[-1][2])
fl=new();fl.poly([(-6,0,-8),(12,0,-8),(12,0,8),(-6,0,8)],[(0,0)]*4,flat('F6E4CF'),(0,1,0));decal('shadow_courier',3.0,7.4,-2.2,2.6,0,[fl],[co],CO['pos'])
# ---------------------------------------------------------------- запись
AT.pack();h=1024 if AT.used>512 else 512 if AT.used>256 else 256;im=AT.im[:h];Image.fromarray(im,'RGBA').save(OUT+'textures/cakes/scene.png')
nt=0;b=bytearray(b'RTM1');b+=struct.pack('<iii',len(PARTS),1024,h)
for name,pv,polys in PARTS:
    n=name.encode();b+=struct.pack('<H',len(n))+n+struct.pack('<3f',*pv)
    for bl in(False,True):
        v=[]
        for P,i,m,q in polys:
            if q!=bl:continue
            x,y=AT.tiles[i][1]
            for k in range(1,len(P)-1):
                for j in(0,k,k+1):v.append((*P[j],(x+m[j][0])/1024,(y+m[j][1])/h))
        b+=struct.pack('<i',len(v));nt+=len(v)//3
        for q in v:b+=struct.pack('<5f',*q)
open(OUT+'cakes/cakes.bin','wb').write(b);print('деталей',len(PARTS),'треугольников',nt,'атлас',AT.used,'x1024 ->',h,'файл',len(b)//1024,'KB, png',os.path.getsize(OUT+'textures/cakes/scene.png')//1024,'KB,',round(time.time()-t0,1),'с')
