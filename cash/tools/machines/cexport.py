"""Кладёт в мод: сетки, текстуры, модели, состояния, тексты, рецепт розовой карты."""
import os,json,glob,struct
from cb import *
OUT=sys.argv[1];RS=OUT+'/src/main/resources/';AS=RS+'assets/cash/';DT=RS+'data/cash/';ns='cash:'
R,a=make();a.im.save('/tmp/dn/atlas.png');pickle.dump((R,a,dict(RK),ex.IMGS),open('/tmp/dn/m.pkl','wb'))
def dump(p,o):os.makedirs(os.path.dirname(p),exist_ok=True);open(p,'w',encoding='utf8').write(json.dumps(o,ensure_ascii=False,indent=1)+'\n')
def inside(p):
    c=p.mean(0);return WIN[0]<=c[0]<=WIN[1] and 14.2<=c[1]<=74.05 and -1.2<=c[2]<=13.2
WIN=(-VX+2.5,15.1)
def write(path,vs,scale,dy=0.,lit_=False):
    q0=vs[0];nq=len(q0)
    for v in vs:assert len(v)==nq,[len(v) for v in vs]
    P_=np.array([[x for x in q[0]] for q in q0],float)*scale;P_[:,:,1]+=dy;b=bytearray(b'CAS1')+struct.pack('>ii',len(vs),nq)
    b+=P_.reshape(-1).astype('>f4').tobytes();b+=np.array([q[1] for q in q0],float).reshape(-1).astype('>f4').tobytes();b+=bytes([int(round(min(1,x)*255)) for q in q0 for x in q[2]]);fl=[]
    for i,q in enumerate(q0):
        k=RK[q[3]];p=np.array(q[0]);e=np.sort(p.max(0)-p.min(0))[::-1]
        fl.append((1 if k[4]>0 or lit_ and inside(p) else 0)|(2 if k[4]<0 else 0)|(4 if e[0]<2.6 or e[1]<.75 and e[0]<14 else 0)|(8 if P_[i,:,1].mean()>1 else 0)|(16 if k[5] in MARK else 0))
    b+=bytes(fl)
    for v in vs:
        col=[];uv=[]
        for q in v:
            k=RK[q[3]];c=[int(max(0,min(255,round(x)))) for x in k[0]];col.append(c[0]<<16|c[1]<<8|c[2])
            if k[5] in MARK:uv+=[float(z) for z in q[4]];continue
            if k[4]<0:x,y,w,h=a.pos['glass'];u=(0,1,1,1,1,0,0,0) if q[4] is None else q[4]
            elif k[5]>=0:x,y,w,h=a.pos[k[5]];u=q[4]
            else:uv+=[2.5,2.5]*4;continue
            uv+=[z for i in range(4) for z in(x+u[2*i]*w,y+u[2*i+1]*h)]
        b+=np.array(col,dtype='>i4').tobytes()+np.array(uv,dtype='>f4').tobytes()
    open(path,'wb').write(b);return nq,len(b),sum(1 for f in fl if f&8),sum(1 for f in fl if f&16)
os.makedirs(AS+'meshes',exist_ok=True)
for f in glob.glob(AS+'meshes/*'):os.remove(f)
for n in R:
    k=R[n]['k']/32;print(n,write(AS+f'meshes/{n}.bin',R[n]['parts']['body'][1],k,.5 if n in IT else 0.,n=='vending'))   # витрина холодильника светится изнутри
# ---- текстуры
for f in glob.glob(AS+'textures/block/*')+glob.glob(AS+'textures/item/*')+glob.glob(AS+'models/*/*')+glob.glob(AS+'blockstates/*'):os.remove(f)
T_=AS+'textures/block/';os.makedirs(T_,exist_ok=True);a.im.save(T_+'machines.png')
def crumb(c,p):
    im=Image.new('RGBA',(16,16),FL(c))
    for i in range(16):im.putpixel((i,0),FL(lit(c,.45)));im.putpixel((0,i),FL(lit(c,.3)));im.putpixel((i,15),FL(tone(c,.78)));im.putpixel((15,i),FL(tone(c,.84)))
    im.save(p)
SEQ=[0,0,1,2,3,4,5,5]
for c in CO4:
    crumb(P[c]['body'],T_+f'atm_{c}.png');crumb(VC[c]['body'],T_+f'vending_{c}.png');s=Image.new('RGBA',(128,96*6))
    for f in range(6):s.paste(idle(P[c]['b1'],f),(0,96*f))
    s.save(T_+f'atm_{c}_screen.png');dump(T_+f'atm_{c}_screen.png.mcmeta',dict(animation=dict(width=128,height=96,frametime=5,frames=[dict(index=0,time=16),1,2,3,4,dict(index=5,time=14)])))
for n in COINS:crumb(COINS[n][1],T_+f'dust_{n}.png')
for n,c,_ in BILLS:crumb(c,T_+f'dust_bill_{n}.png')
for n in CARDS:crumb(CARDS[n][0],T_+f'dust_card_{n}.png')
# ---- модели
def display(n,fp_=.62,tp_=.42,gr=.5):
    k=R[n]['k']/32;V=np.array([x for q in R[n]['parts']['body'][1][0] for x in q[0]])*k;V[:,1]-=.5
    def fit(rx_,ry_,size,up=0.):
        M=(rot(rx_,'x')@rot(ry_,'y'))[:3,:3];W_=V@M.T;lo,hi=W_.min(0),W_.max(0);s=size/max(hi[0]-lo[0],hi[1]-lo[1]);c=(lo+hi)/2*s*16;return dict(rotation=[rx_,ry_,0],translation=[round(-c[0],2),round(-c[1]+up,2),round(-c[2],2)],scale=[round(s,3)]*3)
    fp=fit(4,-28,fp_,2.5);tp=fit(75,225,tp_,3.)
    return dict(gui=fit(20,-32,.96),fixed=fit(0,180,.92),ground=fit(0,0,gr,2.5),head=fit(0,180,1.1,12),firstperson_righthand=fp,firstperson_lefthand=fp,thirdperson_righthand=tp,thirdperson_lefthand=tp)
def disp(gui,hand,ground,fixed,r=(22,-32,0)):
    s=lambda k:[round(k,4)]*3
    return dict(gui=dict(rotation=list(r),translation=[0,0,0],scale=s(gui)),ground=dict(rotation=[0,0,0],translation=[0,2,0],scale=s(ground)),fixed=dict(rotation=[0,180,0],translation=[0,0,0],scale=s(fixed)),head=dict(rotation=[0,180,0],translation=[0,13,7],scale=s(1)),
     thirdperson_righthand=dict(rotation=[0,0,0],translation=[0,3,1],scale=s(.55*hand)),thirdperson_lefthand=dict(rotation=[0,0,0],translation=[0,3,1],scale=s(.55*hand)),
     firstperson_righthand=dict(rotation=[0,-90,25],translation=[1.13,3.2,1.13],scale=s(.68*hand)),firstperson_lefthand=dict(rotation=[0,90,-25],translation=[1.13,3.2,1.13],scale=s(.68*hand)))
YR=dict(south=0,west=90,north=180,east=270)
for m in('atm','vending'):
    dd=display(m)
    for v,c in enumerate(CO4):
        b=f'{m}_{c}';tx=dict(particle=ns+f'block/{b}');
        if m=='atm':tx['screen']=ns+f'block/{b}_screen'
        for h in('lower','upper'):dump(AS+f'models/block/{b}_{h}.json',dict(loader=ns+'mesh',mesh=m,variant=v,half=h,textures=tx))
        dump(AS+f'models/item/{b}.json',dict(loader=ns+'mesh',mesh=m,variant=v,icon=True,textures=tx,display=dd))
        dump(AS+f'blockstates/{b}.json',dict(variants={f'facing={f},half={h}':dict(model=ns+f'block/{b}_{h}',**({'y':y} if y else {})) for f,y in YR.items() for h in('lower','upper')}))
for n in COINS:dump(AS+f'models/item/{n}.json',dict(loader=ns+'mesh',mesh=n,textures=dict(particle=ns+f'block/dust_{n}'),display=disp(5.6,2.4,2.4,3.,(22,-28,0))))
for n,_,_2 in BILLS:dump(AS+f'models/item/bill_{n}.json',dict(loader=ns+'mesh',mesh=f'bill_{n}',many=f'pack_{n}',many_from=16,textures=dict(particle=ns+f'block/dust_bill_{n}'),display=disp(1.0,1.,1.,1.,(18,-24,0))))
for n in CARDS:dump(AS+f'models/item/card_{n}.json',dict(loader=ns+'mesh',mesh=f'card_{n}',textures=dict(particle=ns+f'block/dust_card_{n}'),display=disp(1.75,1.4,1.4,1.6,(20,-28,0))))
# ---- розовая карта и надписи
dump(DT+'recipe/card_sakura.json',dict(type='minecraft:crafting_shapeless',category='misc',ingredients=[dict(item=ns+'card_classic'),dict(item='minecraft:pink_dye')],result=dict(id=ns+'card_sakura',count=1)))
for l,add in(('ru_ru',{'item.cash.card_sakura':'Розовая карта','gui.cash.tier3':'Розовая','gui.cash.balance':'На счёте'}),('en_us',{'item.cash.card_sakura':'Pink Card','gui.cash.tier3':'Pink'})):
    p=AS+f'lang/{l}.json';d=json.load(open(p,encoding='utf8'));d.update(add);open(p,'w',encoding='utf8').write(json.dumps(d,ensure_ascii=False,indent=2))
