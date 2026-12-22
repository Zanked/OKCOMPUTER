"""Общее для сеток всех игр: собрать детали, запечь свет, выкинуть невидимое, записать .bin и атлас.
Формат .bin: 'RTM1', число деталей, размеры атласа; у детали — имя, опорная точка и треугольники (x y z u v), сперва
непрозрачные, потом полупрозрачные."""
from bake import *
import struct,time,sys
def sliced(tr,step):
    """треугольники (n,3,5) разрезать плоскостями z = k*step: мир в игре гнётся по вершинам, и длинный лист рядом с короткими
    кусками иначе прогнулся бы по-своему — между ними видна щель"""
    out=[]
    for t in np.asarray(tr,np.float64):
        k0=int(np.floor(t[:,2].min()/step+1e-4));k1=int(np.ceil(t[:,2].max()/step-1e-4))
        if k1-k0<2:out.append(t);continue
        for k in range(k0,k1):
            p=list(t)
            for z,s in((k*step,1),((k+1)*step,-1)):
                q=[]
                for i in range(len(p)):
                    a,b=p[i],p[(i+1)%len(p)];da=(a[2]-z)*s;db=(b[2]-z)*s
                    if da>=-1e-6:q.append(a)
                    if da>1e-6 and db<-1e-6 or da<-1e-6 and db>1e-6:c=a+(b-a)*(da/(da-db));c[2]=z;q.append(c)
                p=q
                if len(p)<3:break
            for i in range(1,len(p)-1):out.append(np.array([p[0],p[i],p[i+1]]))
    return np.array(out,np.float32).reshape(-1,3,5)
def rewrite(binf,step,want):
    """то же для готового файла: want(имя) — какие детали резать"""
    b=open(binf,'rb').read();n,w,h=struct.unpack_from('<iii',b,4);p=16;o=bytearray(b[:16]);was=now=0
    for _ in range(n):
        k,=struct.unpack_from('<H',b,p);q=p+2+k+12;name=b[p+2:p+2+k].decode();o+=b[p:q];p=q
        for _ in range(2):
            c,=struct.unpack_from('<i',b,p);t=np.frombuffer(b,'<f4',c*5,p+4).reshape(-1,3,5);p+=4+c*20;was+=len(t)
            if want(name) and len(t):t=sliced(t,step)
            now+=len(t);o+=struct.pack('<i',len(t)*3)+t.astype('<f4').tobytes()
    open(binf,'wb').write(o);print(binf.split('/')[-1],'треугольников',was,'->',now,'файл',len(o)//1024,'KB')
class Mesh:
    def __init__(s,new,lamps,size=1024,**light):s.new=new;s.at=Atlas(size,size);s.size=size;s.parts=[];s.lamps=lamps;s.light=light;s.t0=time.time()
    def baker(s,lamps=None):return Baker(s.at,s.lamps if lamps is None else lamps,**s.light)
    def mk(s,fn,*a,**k):
        """сцена из одной функции; что она вернула — в .ret"""
        q=s.new();q.ret=fn(q,*a,**k);return q
    def merge(s,*sc):
        q=s.new()
        for a in sc:
            for P,UV,ti,n,e,al,two,cast in a.polys:q.poly(P,UV,a.tx[ti],n,e,al,two,cast)
        return q
    def moved(s,a,d,k=1):
        q=s.new()
        for P,UV,ti,n,e,al,two,cast in a.polys:q.poly(P*k+np.array(d,float),UV,a.tx[ti],n,e,al,two,cast)
        return q
    def add(s,name,scene,pivot,baker,shift=(0,0,0),keep=None):
        """shift — где деталь стоит при запекании; в файл она пишется относительно pivot (в своих координатах)"""
        out=baker.part(s.moved(scene,shift) if any(shift) else scene,keep);pv=np.array(pivot,float)+np.array(shift,float);s.parts.append((name,np.array(pivot,float),[(P-pv,i,m,bl) for P,i,m,bl in out]))
    def visible(s,q,eyes):
        """какие многоугольники видно хотя бы с одной точки: eyes — (глаз, поворот, наклон)…"""
        own=np.concatenate([[i]*(len(p[0])-2) for i,p in enumerate(q.polys)]).astype(int);seen=np.zeros(len(q.polys),bool);n=len(q.P);tt=np.zeros((1,n,4),np.float32);k=np.arange(n)+1;tt[0,:,0]=k%256;tt[0,:,1]=k//256;tt[0,:,3]=255
        U,TT,TX=q.U,q.T,q.tx;q.U=[np.array([[i+.5,.5]]*3) for i in range(n)];q.T=[0]*n;q.tx=[tt];op=np.where(np.array(q.A)>=1)[0]
        for e,yw,pt in eyes:
            m=W*H;zb=np.full(m,1e9,np.float32);al=np.zeros(m*3,np.float32);nb=np.zeros(m*3,np.float32);eb=np.zeros(m,np.float32);q._draw(op,np.array(e),rx(-pt)@ry(-yw),q.f*.97,W,H,0,0,zb,al,nb,eb,(1,1,1));a=al.reshape(-1,3).round().astype(int);i=np.unique(a[:,0]+a[:,1]*256);seen[own[i[i>0]-1]]=True
        q.U,q.T,q.tx=U,TT,TX
        for i,p in enumerate(q.polys):
            if p[5]<1:seen[i]=True
        return seen
    def decal(s,name,x0,x1,z0,z1,y,base,extra,pivot,k=16,col=(38,22,60),lamps=None):
        """тень-наклейка: насколько предметы extra затемняют пол или стол"""
        w,h=int((x1-x0)*k),int((z1-z0)*k);zz,xx=np.mgrid[0:h,0:w];p=np.c_[x0+(xx.ravel()+.5)/k,np.full(w*h,y),z0+(zz.ravel()+.5)/k];n=np.tile([0,1,0.],(w*h,1));b=s.baker(lamps);a=b.occluders(*base).shade(p,n,48,96);c=b.occluders(*base,*extra).shade(p,n,48,96);r=np.clip(1-(c/a).mean(1),0,.8);r=np.where(r<.02,0,r).reshape(h,w)
        t=np.dstack([np.tile(np.array(col,np.uint8),(h,w,1)),(r*255).astype(np.uint8)]);i=s.at.add(t);P=np.array([(x0,y,z0),(x1,y,z0),(x1,y,z1),(x0,y,z1)],float)-np.array(pivot);s.parts.append((name,np.array(pivot,float),[(P,i,np.array([(0.03,0.03),(w-.03,.03),(w-.03,h-.03),(.03,h-.03)]),True)]))
    def write(s,binf,png,exact=False):
        s.at.pack();h=s.size
        if exact:h=min(h,(s.at.used+63)//64*64)
        while not exact and (h>=2*s.at.used and h>64 or h//2>=s.at.used):h//=2
        im=s.at.im[:h];os.makedirs(os.path.dirname(binf),exist_ok=True);os.makedirs(os.path.dirname(png),exist_ok=True);Image.fromarray(im,'RGBA').save(png)
        nt=0;b=bytearray(b'RTM1');b+=struct.pack('<iii',len(s.parts),s.size,h)
        for name,pv,polys in s.parts:
            n=name.encode();b+=struct.pack('<H',len(n))+n+struct.pack('<3f',*pv)
            for bl in(False,True):
                v=[]
                for P,i,m,q in polys:
                    if q!=bl:continue
                    x,y=s.at.tiles[i][1]
                    for k in range(1,len(P)-1):
                        for j in(0,k,k+1):v.append((*P[j],(x+m[j][0])/s.size,(y+m[j][1])/h))
                b+=struct.pack('<i',len(v));nt+=len(v)//3
                for q in v:b+=struct.pack('<5f',*q)
        open(binf,'wb').write(b);print('деталей',len(s.parts),'треугольников',nt,'атлас',s.at.used,f'x{s.size} ->',h,'файл',len(b)//1024,'KB, png',os.path.getsize(png)//1024,'KB,',round(time.time()-s.t0,1),'с')
