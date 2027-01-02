"""Кладёт в мод сетки, текстуры и модели нового вида. python3 export4.py <папка проекта>"""
import json,glob,struct,os,pickle
from cash4 import *
from sc3 import N3
from sc2 import N
import art
CO5=['cream','honey','sky','sakura','mint'];AT=dict(cream='cream',honey='honey',sky='sky',sakura='rose',mint='mint');VT=dict(AT,sakura='red')
MARK=set();import shop
def crt2(ac,kind):im=OCRT(ac,'card');MARK.add(texture(im));return im
OCRT=shop.crt;shop.crt=crt2
R={}
def build():
    R['atm']=[N(shop.atm3,AT[c],'card') for c in CO5];R['vending']=[N3(vend3,VT[c]) for c in CO5]
    for n,(f,_) in IT.items():R[n]=[quads(f())]
    ids={RK[q[3]][5] for vs in R.values() for v in vs for q in v if RK[q[3]][5]>=0}
    ex.ATL=(1024,1024);a=ex.Atlas();a.pack(sorted(ids));return a
def clip(q,y0=32.):
    """Делит грань по границе двух блоков: каждая половина уходит в свой участок мира."""
    p,n,sh,m,u=q;P=np.array(p,float);Y=P[:,1]
    if Y.min()>y0-1.2 or Y.max()<y0+1.2 or RK[m][5] in MARK:return [q]
    U_=np.zeros((4,2)) if u is None else np.array(u,float).reshape(4,2);V=[np.concatenate([P[i],U_[i],[sh[i]]]) for i in range(4)];out=[]
    for s in(1,-1):
        o=[]
        for i in range(4):
            a,b=V[i],V[(i+1)%4];da,db=s*(a[1]-y0),s*(b[1]-y0)
            if da>=0:o.append(a)
            if da*db<0:o.append(a+(b-a)*(da/(da-db)))
        d=[o[0]]
        for v in o[1:]:
            if np.linalg.norm(v[:3]-d[-1][:3])>1e-6:d.append(v)
        if np.linalg.norm(d[0][:3]-d[-1][:3])<1e-6:d.pop()
        for i in range(1,len(d)-1,2):
            f=[d[0],d[i],d[i+1],d[min(i+2,len(d)-1)]];out.append((np.array([v[:3] for v in f]),n,np.array([v[5] for v in f]),m,None if u is None else tuple(x for v in f for x in v[3:5])))
    return out
WINB=lambda c:-21.05<=c[0]<=12.05 and 13<=c[1]<=61.05 and -3.1<=c[2]<=10.4
def write(path,vs,scale,a,dy=0.,shop_=False,cut=False):
    if cut:vs=[[r for q in v for r in clip(q)] for v in vs]
    q0=vs[0];nq=len(q0);assert all(len(v)==nq for v in vs),[len(v) for v in vs]
    for v in vs:assert max(np.abs(np.array(x[0])-np.array(y[0])).max() for x,y in zip(q0,v))<1e-6,path
    P_=np.array([q[0] for q in q0],float)*scale;P_[:,:,1]+=dy;b=bytearray(b'CAS2')+struct.pack('>iiii',len(vs),nq,*a.im.size)
    b+=P_.reshape(-1).astype('>f4').tobytes();b+=np.array([q[1] for q in q0],float).reshape(-1).astype('>f4').tobytes();b+=bytes([int(round(max(0,min(1,x))*255)) for q in q0 for x in q[2]])
    b+=bytes([(1 if RK[q[3]][4]>0 or shop_ and WINB(np.mean(q[0],0)) else 0)|(2 if RK[q[3]][4]<0 else 0)|(8 if P_[i,:,1].mean()>1 else 0)|(16 if RK[q[3]][5] in MARK else 0) for i,q in enumerate(q0)])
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
    open(path,'wb').write(b);tri=sum(1 if np.allclose(q[0][2],q[0][3]) else 2 for q in q0);return dict(q=nq,tri=tri,b=len(b))
SGB,SIN=(250,243,224),INKB
def idle4(ac,f):
    """Экран в покое, 128x96: шапка с грушей и карта, которая уходит в щель. Кадры f = 0..5."""
    im,d,u=canvas(128,96,SGB);L_=FL
    d.rectangle((0,0,127,12),fill=L_((236,222,190)));d.rectangle((0,13,127,13),fill=L_((214,194,154)));spr(d,6,3,PEARS,{'#':ac,'o':(96,144,78)});d.rectangle((15,5,56,6),fill=L_((176,150,110)));d.rectangle((15,8,40,8),fill=L_((200,178,138)))
    for i in range(3):d.rectangle((127-9-i*6,6,127-7-i*6,8),fill=L_(ac if i==0 else (200,178,138)))
    y=(20,22,27,34,41,46)[f];c=64
    d.rectangle((c-20,y,c+19,y+25),fill=L_(ac));d.line((c-20,y,c+19,y),fill=L_(lit(ac,.3)));d.rectangle((c-20,y+4,c+19,y+8),fill=L_(SIN));d.rectangle((c-15,y+13,c-8,y+18),fill=L_((236,190,88)));d.rectangle((c+4,y+17,c+14,y+17),fill=L_((255,248,230)));d.rectangle((c+4,y+20,c+10,y+20),fill=L_(lit(ac,.5)))
    d.rectangle((c-30,57,c+29,80),fill=L_(SGB));d.rectangle((c-28,54,c+27,57),fill=L_(SIN))
    for i in range(4):w=7-2*i;a=66+i*2+(f%2);d.rectangle((c-w,a,c+w-1,a+1),fill=L_(ac))
    for i in range(3):d.rectangle((c-9+i*7,85,c-6+i*7,88),fill=L_(ac if i==f//2 else (222,206,170)))
    return im
def crumb(c,p):
    im=Image.new('RGBA',(16,16),FL(c))
    for i in range(16):im.putpixel((i,0),FL(lit(c,.45)));im.putpixel((0,i),FL(lit(c,.3)));im.putpixel((i,15),FL(tone(c,.78)));im.putpixel((15,i),FL(tone(c,.84)))
    im.save(p)
def dump(p,o):os.makedirs(os.path.dirname(p),exist_ok=True);open(p,'w',encoding='utf8').write(json.dumps(o,ensure_ascii=False,indent=1)+'\n')
def display(n,k,fp_=.62,tp_=.42,gr=.5):
    V=np.array([x for q in R[n][0] for x in q[0]])*k;V[:,1]-=.5
    def fit(rx_,ry_,size,up=0.):
        M=(rot(rx_,'x')@rot(ry_,'y'))[:3,:3];W_=V@M.T;lo,hi=W_.min(0),W_.max(0);s=size/max(hi[0]-lo[0],hi[1]-lo[1]);c=(lo+hi)/2*s*16;return dict(rotation=[rx_,ry_,0],translation=[round(-c[0],2),round(-c[1]+up,2),round(-c[2],2)],scale=[round(s,3)]*3)
    fp=fit(4,-28,fp_,2.5);tp=fit(75,225,tp_,3.)
    return dict(gui=fit(20,-32,.96),fixed=fit(0,180,.92),ground=fit(0,0,gr,2.5),head=fit(0,180,1.1,12),firstperson_righthand=fp,firstperson_lefthand=fp,thirdperson_righthand=tp,thirdperson_lefthand=tp)
if __name__=='__main__':
    OUT=sys.argv[1];RS=OUT+'/src/main/resources/';AS=RS+'assets/city_coins/';DT=RS+'data/city_coins/';ns='city_coins:';a=build();a.im.save('/tmp/dn/atlas4.png')
    H=max(y+h for x,y,w,h in a.pos.values());print('высота атласа',H)
    a.im=a.im.crop((0,0,1024,-(-(H+2)//16)*16))
    os.makedirs(AS+'meshes',exist_ok=True);[os.remove(f) for f in glob.glob(AS+'meshes/*')]
    for n,vs in R.items():
        bl=n in('atm','vending');print(n,write(AS+f'meshes/{n}.bin',vs,1/32 if bl else IT[n][1]/32,a,0. if bl else .5,n=='vending',bl))
    T_=AS+'textures/block/';[os.remove(f) for f in glob.glob(T_+'*')];a.im.save(T_+'machines.png',optimize=True)
    for c in CO5:
        crumb(TH[AT[c]]['b'],T_+f'atm_{c}.png');crumb(TH[VT[c]]['b'],T_+f'vending_{c}.png');s=Image.new('RGBA',(128,96*6));[s.paste(idle4(TH[AT[c]]['a'],f),(0,96*f)) for f in range(6)];s.save(T_+f'atm_{c}_screen.png')
        dump(T_+f'atm_{c}_screen.png.mcmeta',dict(animation=dict(width=128,height=96,frametime=5,frames=[dict(index=0,time=16),1,2,3,4,dict(index=5,time=14)])))
    for n in COIN:crumb(COIN[n][1],T_+f'dust_{n}.png')
    for n,c,_ in BILL:crumb(c,T_+f'dust_bill_{n}.png')
    for n in CARD4:crumb(CARD4[n][0],T_+f'dust_card_{n}.png')
    YR=dict(south=0,west=90,north=180,east=270)
    for m in('atm','vending'):
        dd=display(m,1/32)
        for v,c in enumerate(CO5):
            b=f'{m}_{c}';tx_=dict(particle=ns+f'block/{b}')
            if m=='atm':tx_['screen']=ns+f'block/{b}_screen'
            for h in('lower','upper'):dump(AS+f'models/block/{b}_{h}.json',dict(loader=ns+'mesh',mesh=m,variant=v,half=h,textures=tx_))
            dump(AS+f'models/item/{b}.json',dict(loader=ns+'mesh',mesh=m,variant=v,textures=tx_,display=dd))
            dump(AS+f'blockstates/{b}.json',dict(variants={f'facing={f},half={h}':dict(model=ns+f'block/{b}_{h}',**({'y':y} if y else {})) for f,y in YR.items() for h in('lower','upper')}))
    # ---- мятная расцветка: рецепт, дроп, названия (остальное не трогаем)
    for m in('atm','vending'):
        for k in('recipe/','loot_table/blocks/'):
            s=open(DT+k+f'{m}_sky.json',encoding='utf8').read().replace(f'{m}_sky',f'{m}_mint').replace('minecraft:light_blue_dye','minecraft:cyan_dye').replace('minecraft:blue_dye','minecraft:cyan_dye');open(DT+k+f'{m}_mint.json','w',encoding='utf8').write(s)
