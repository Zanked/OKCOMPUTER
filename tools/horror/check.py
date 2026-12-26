"""Ищет в доме дыры и мигающие грани: python3 check.py [лучей на точку]. Состояния — как в игре (двери, ночи)."""
import struct,sys,subprocess,os,numpy as np,collections,math
HERE=os.path.dirname(os.path.abspath(__file__));RAY=int(sys.argv[1]) if len(sys.argv)>1 else 3000
d=open(HERE+'/../../src/horror/resources/assets/retrotech_horror/house/house.bin','rb').read();p=4;n,=struct.unpack_from('>i',d,p);p+=4;P={}
GR=['hall','kitchen','study','bedroom','long','closet','glow','void','screen','skin']
for i in range(n):
    l,=struct.unpack_from('>H',d,p);p+=2;nm=d[p:p+l].decode();p+=l;g=d[p];x,y,z,c=struct.unpack_from('>3fi',d,p+1);p+=17;v=np.frombuffer(d,'>f4',c*5,p).reshape(-1,5)[:,:3].astype(np.float32);p+=c*20;P[nm]=dict(g=GR[g],o=np.array((x,y,z),np.float32),v=v)
m,=struct.unpack_from('>i',d,p);W=np.frombuffer(d,'>f4',m*4,p+4).reshape(-1,4)
OPEN=dict(d_kit=-2.65,d_bed=-2.65,d_study=2.65,d_hide=-1.62,d_his=1.62,d_end=-1.35,l_end=-1.35,d_fridge=-1.66)
HID={'p1b','p2b','p3b','handset_down','steps','endframe','endblack','d_end','l_black','key','key2','chain','plate2'}
subprocess.run(['gcc','-O3','-march=native','-ffast-math',HERE+'/check.c','-o','/tmp/hcheck','-lm'],check=True,stderr=subprocess.DEVNULL)
def free(x,z):return not any(a[0]-.22<x<a[2]+.22 and a[1]-.22<z<a[3]+.22 for a in W)
rng=np.random.default_rng(5)
def run(name,show=(),hide=(),open_=(),room='hall',box=(-.68,-7.78,.68,-.22),cams=60,shift={}):
    hid=(HID-set(show))|set(hide);T=[];Q=[]
    for nm,q in P.items():
        if nm in hid or q['g']=='skin' or not len(q['v']):continue
        away=q['o'][0]+q['v'][0,0]>10
        if away!=(room=='long'):continue
        bed=q['g']=='bedroom' or nm.endswith('_bed') or nm=='nightlamp'
        if room=='kitchen' and bed or room=='bedroom' and q['g']=='kitchen':continue
        v=q['v'].astype(float)
        if nm in open_ or nm=='fridge_note' and 'd_fridge' in open_:
            a=OPEN['d_fridge' if nm=='fridge_note' else nm];c,s=math.cos(a),math.sin(a);v=np.stack([v[:,0]*c+v[:,2]*s,v[:,1],-v[:,0]*s+v[:,2]*c],1)
        o=q['o'].astype(float)+np.array(shift.get(nm,(0,0,0)));v=v+o
        for k in range(len(v)//3):T.append((v[k*3:k*3+3].ravel(),len(Q)+k//2))
        Q+=[f'{nm}#{k}' for k in range(len(v)//6)]
    C=[]
    while len(C)<cams:
        x,z=rng.uniform(box[0],box[2]),rng.uniform(box[1],box[3])
        if free(x,z):C.append((x,rng.uniform(1.44,1.56),z))
    with open('/tmp/hc.in','wb') as f:
        f.write(struct.pack('<3i',len(T),len(C),RAY));[f.write(np.array(a,'<f4').tobytes()+struct.pack('<i',i)) for a,i in T];f.write(np.array(C,'<f4').tobytes())
    subprocess.run(['/tmp/hcheck','/tmp/hc.in','/tmp/hc.out'],check=True);r=np.fromfile('/tmp/hc.out',np.dtype([('k','<i4',3),('p','<f4',6)]));cnt=collections.Counter();ex={}
    for e in r:
        k,a,b=e['k'];key=(('','ПУСТО','изнанка','мигание')[k],Q[a] if a>=0 else '-',Q[b] if b>=0 else '-');cnt[key]+=1;ex.setdefault(key,e['p'])
    print(f'== {name}: лучей {len(C)*RAY}, событий {len(r)}')
    for key,c in cnt.most_common(14):print('  ',c,*key,'в точке',np.round(ex[key][:3],2),'из',np.round(ex[key][3:],2))
    return len(r)
A=('d_kit','d_bed','d_study');K=(-4.85,-3.7,-1.2,-1.1);S=(1.2,-6.1,4.6,-2.9);B=(-4.7,-7.8,-1.2,-4.8)
t=0
t+=run('коридор, двери закрыты');t+=run('коридор, двери открыты',open_=A)
t+=run('кухня',open_=A,room='kitchen',box=K);t+=run('кухня, дверь закрыта',room='kitchen',box=K)
t+=run('кабинет',open_=A,room='study',box=S);t+=run('кабинет, дверь закрыта',room='study',box=S)
t+=run('спальня',open_=A,room='bedroom',box=B);t+=run('спальня, дверь закрыта',room='bedroom',box=B)
t+=run('ночь 3',show=('p1b','p2b','p3b','handset_down','steps','endframe','endblack','d_end'),hide=('p1a','p2a','p3a','endpic','handset','coat','plant'))
t+=run('ночь 3, дверь открыта',show=('p1b','p2b','p3b','handset_down','steps','endframe','endblack','d_end'),hide=('p1a','p2a','p3a','endpic','handset','coat','plant'),open_=('d_end',))
t+=run('ночь 4, кухня',show=('key','plate2'),hide=('coat',),open_=('d_kit','d_fridge'),room='kitchen',box=K)
t+=run('ночь 4, коридор',show=('key','plate2','chain'),hide=('coat',),open_=('d_kit',))
L=(19.32,-19.7,20.68,-.3);t+=run('длинный коридор',room='long',box=L,cams=90);t+=run('длинный коридор, чуланы открыты',room='long',box=L,open_=('d_hide','d_his'),cams=90)
t+=run('чулан',room='long',box=(18.0,-5.4,18.7,-4.6));t+=run('чулан, открыт',room='long',box=(18.0,-5.4,18.7,-4.6),open_=('d_hide',))
t+=run('конец коридора',room='long',box=(19.32,-19.7,20.68,-16),show=('l_black',),open_=('l_end','d_hide'))
print('ВСЕГО',t)
