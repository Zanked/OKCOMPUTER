"""Кладёт технику в мод: python3 rt_export.py <папка мода>"""
from models import *
import json,struct,os
from collections import OrderedDict
RC=dict(cream='cream',honey='honey',sky='sky',sakura='rose',mint='mint')              # имя в моде -> палитра
def under(p):
    """Откосы экрана чуть заходят под рамку: иначе вдоль края мелькают тёмные точки."""
    f=[abs(v[2]-6.2)<1e-3 and abs(abs(v[0])-9.75)<1e-3 and min(abs(v[1]-14.25),abs(v[1]-27.25))<1e-3 for v in p];d=[abs(v[2]-5.7)<1e-3 for v in p]
    return [(v[0]+(.12 if v[0]>0 else -.12),v[1]+(.12 if v[1]>20 else -.12),v[2]-.04) if a else tuple(v) for v,a in zip(p,f)] if sum(f)==2 and sum(d)==2 else p
def baked(f,*a):return bake2(f(*a).P['body']['q'],floor=-1e6 if f is not comp3 else -1e-3)
def slots(vs):
    """Место в атласе — одно на все расцветки: ключ — набор картинок одной грани во всех цветах."""
    keys=OrderedDict();out=[]
    for i in range(len(vs[0])):
        k=tuple(RK[v[i][3]][5] for v in vs);assert min(k)>=0,(i,k);assert len({ex.IMGS[a].size for a in k})==1,[ex.IMGS[a].size for a in k];keys.setdefault(k,len(keys));out.append(keys[k])
    return list(keys),out
def pack(sizes,W,start=0,res=()):
    """Полочная укладка с полями в точку; res — занятые прямоугольники сверху."""
    pos=[None]*len(sizes);x,y,h=0,start,0
    for i in sorted(range(len(sizes)),key=lambda i:-sizes[i][1]):
        w,hh=sizes[i]
        if x+w+2>W:x=0;y+=h;h=0
        pos[i]=(x+1,y+1);x+=w+2;h=max(h,hh+2)
    return pos,y+h
def put(at,im,x,y):
    w,h=im.size;b=Image.new('RGBA',(w+2,h+2));b.paste(im,(1,1));b.paste(im.crop((0,0,w,1)),(1,0));b.paste(im.crop((0,h-1,w,h)),(1,h+1));b.paste(b.crop((1,0,2,h+2)),(0,0));b.paste(b.crop((w,0,w+1,h+2)),(w+1,0));at.paste(b,(x-1,y-1))
def check(vs,n):
    assert len({len(v) for v in vs})==1,(n,[len(v) for v in vs])
    for v in vs:
        for a,b in zip(vs[0],v):assert np.abs(np.array(a[0])-np.array(b[0])).max()<1e-6 and np.allclose(a[4],b[4]),n
def tri_of(q):
    p,n,sh,m,u=q;P=[np.array(x,float) for x in p];U_=np.array(u,float).reshape(4,2);o=[]
    for t in((0,1,2),(0,2,3)):
        if np.linalg.norm(np.cross(P[t[1]]-P[t[0]],P[t[2]]-P[t[0]]))>1e-6:o.append([(P[i],U_[i],float(sh[i])) for i in t])
    return o
HUDW=[(".........","....#....",".#.....#.","...###...","#..###..#","...###...",".#.....#.","....#....","........."),
 (".........","...###...","..##.....",".##......",".##......",".##....#.","..##..##.","...####..","........."),
 (".........","...###...","..#####..",".#######.",".#######.",".........","..o..o...",".o..o..o.",".........")]
def hud(im):
    """Общий уголок атласа: цифры 3x5, двоеточие, лампочки, солнце, месяц и тучка."""
    for i,c in enumerate('0123456789:'):
        for j,r in enumerate(G35[c]):
            for k,v in enumerate(r):
                if v=='#':im.putpixel((i*4+k,j),(255,255,255,255))
    for i,c in enumerate(((255,124,176),(255,200,96),(128,226,146))):
        for x in range(4):
            for y in range(4):im.putpixel((48+i*5+x,y),FL(c))
    for i,(rows,c,d) in enumerate(zip(HUDW,((255,214,96),(226,232,255),(226,232,246)),((255,170,60),(170,180,230),(110,176,250)))):
        for y,r in enumerate(rows):
            for x,v in enumerate(r):
                if v!='.':im.putpixel((i*10+x,6+y),FL(d if v=='o' else c))
PH_K=.56/40;PH_O=.48
def main(OUT):
    A=OUT+'/src/main/resources/assets/retrotech/';info={}
    # ================= телефон
    parts={'base':[baked(phone3,RC[c],'base') for c in RC],'lid':[baked(phone3,RC[c],'lid') for c in RC]}
    for n,vs in parts.items():check(vs,n)
    allv=[parts['base'][i]+parts['lid'][i] for i in range(len(RC))];keys,sl=slots(allv);pos,H=pack([ex.IMGS[k[0]].size for k in keys],256,16);AW,AH=256,128;print('phone atlas',H,'of',AH);assert H<=AH
    for i,c in enumerate(RC):
        at=Image.new('RGBA',(AW,AH),(0,0,0,0));hud(at)
        for k,(x,y) in zip(keys,pos):put(at,ex.IMGS[k[i]],x,y)
        at.save(A+f'textures/item/phone_{c}.png',optimize=True)
    nb=len(parts['base'][0]);G=dict(Base=[],Glow=[],Lid=[],Screen=[])
    for i,q in enumerate(allv[0]):
        p,n,sh,m_,u=q;P=np.array(p);lid=i>=nb
        if lid:g='Screen' if n[2]>.9 and abs(P[:,2].max()-(THK+.06))<1e-3 else 'Lid'
        else:g='Glow' if n[2]>.9 and P[:,2].min()>THK+1. and P[:,1].max()<PB-4 else 'Base'    # светится только верх клавиш, не шарнир
        x,y=pos[sl[i]];w,h=ex.IMGS[keys[sl[i]][0]].size
        for t in tri_of(q):
            v=[]
            for a,b,s_ in t:
                X_,Y_,Z_=a
                if lid:Y_,Z_=2*PB-Y_,2*HZ-Z_                                  # крышку закрыли
                v.append(((X_*PH_K,(Y_-PB)*PH_K+PH_O,(Z_-HZ)*PH_K),((x+b[0]*w)/AW,(y+b[1]*h)/AH),s_))
            G[g].append(v)
    with open(A+'models/phone/phone.mesh','wb') as f:
        f.write(b'RTPH'+struct.pack('<i',3))
        for g in('Base','Glow','Lid','Screen'):
            f.write(struct.pack('<i',len(G[g])))
            for v in G[g]:
                for p,u,s_ in v:f.write(struct.pack('<6f',*p,*u,s_))
    info['phone']={g:len(v) for g,v in G.items()};yy=lambda d:PH_O-d*PH_K
    print(f"PhoneMesh: SX={SCW/2*PH_K:.5f} SY_TOP={yy(SC0+SCH):.5f} SY_BOTTOM={yy(SC0):.5f} SZ={(HZ-THK-.06)*PH_K:.5f} HOME {yy(6):.4f}..{yy(2):.4f} OUT_Z={HZ*PH_K:.5f}")
    # ================= фотоаппарат
    vs=[baked(cam3,RC[c],'B') for c in RC];check(vs,'cam');keys,sl=slots(vs);pos,H=pack([ex.IMGS[k[0]].size for k in keys],256);AH=256 if H>128 else 128;print('camera atlas',H,'of',AH);assert H<=AH
    for i,c in enumerate(RC):
        at=Image.new('RGBA',(256,AH),(0,0,0,0))
        for k,(x,y) in zip(keys,pos):put(at,ex.IMGS[k[i]],x,y)
        at.save(A+f'textures/item/camera_{c}.png',optimize=True)
    T_=[]
    for i,q in enumerate(vs[0]):
        x,y=pos[sl[i]];w,h=ex.IMGS[keys[sl[i]][0]].size
        for t in tri_of(q):T_.append([((-a[0]/64,(a[1]-25)/64,(3-a[2])/64),((x+b[0]*w)/256,(y+b[1]*h)/AH),s_) for a,b,s_ in t])
    with open(A+'models/camera/camera.mesh','wb') as f:
        f.write(b'RTCM'+struct.pack('<i',2)+struct.pack('<6f',CSX/64,(CSY-25)/64,(CSX+32)/64,(CSY+24-25)/64,(8+.08+3)/64,0)+struct.pack('<i',len(T_)))
        for v in T_:
            for p,u,s_ in v:f.write(struct.pack('<6f',*p,*u,s_))
    info['camera']=len(T_)
    # ================= компьютер
    vs=[baked(comp3,RC[c]) for c in RC];check(vs,'comp');ids=sorted({RK[q[3]][5] for v in vs for q in v});sizes=[ex.IMGS[i].size for i in ids];pos,H=pack(sizes,512);AH=-(-H//16)*16;at=Image.new('RGBA',(512,AH),(0,0,0,0));P_=dict(zip(ids,pos));print('computer atlas 512 x',AH)
    for i in ids:put(at,ex.IMGS[i],*P_[i])
    at.save(A+'textures/block/computers.png',optimize=True);nq=len(vs[0]);b=bytearray(b'RTM1')+struct.pack('>iiii',len(vs),nq,512,AH)
    for q in vs[0]:
        for p in under(q[0]):b+=struct.pack('>3f',.5-p[0]/32,p[1]/32,.5-p[2]/32)
    for q in vs[0]:b+=struct.pack('>3f',-q[1][0],q[1][1],-q[1][2])
    b+=bytes([int(round(max(0,min(1,s_))*255)) for q in vs[0] for s_ in q[2]])
    for v in vs:
        for q in v:
            k=RK[q[3]][5];x,y=P_[k];w,h=ex.IMGS[k].size
            for i in range(4):b+=struct.pack('>2f',(x+q[4][2*i]*w)/512,(y+q[4][2*i+1]*h)/AH)
    os.makedirs(OUT+'/src/main/resources/assets/retrotech/models/computer',exist_ok=True);open(A+'models/computer/computer.mesh','wb').write(b);info['computer']=sum(len(tri_of(q)) for q in vs[0])
    al=np.asarray(at);print(info)
    for i,c in enumerate(RC):
        body=PC[RC[c]];im=Image.new('RGBA',(16,16),FL(body))
        for k in range(16):im.putpixel((k,0),FL(lit(body,.45)));im.putpixel((0,k),FL(lit(body,.3)));im.putpixel((k,15),FL(tn(body,.78)));im.putpixel((15,k),FL(tn(body,.84)))
        im.save(A+f'textures/block/computer_{c}.png')
        json.dump({"parent":"minecraft:block/block","loader":"retrotech:mesh","mesh":"computer","variant":i,"textures":{"particle":f"retrotech:block/computer_{c}"}},open(A+f'models/block/computer_{c}.json','w'),indent=1)
        old=A+f'textures/block/computer_{c}_0.png'
        if os.path.exists(old):os.remove(old)
    return info
if __name__=='__main__':main(sys.argv[1])
