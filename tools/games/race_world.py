"""Местность трассы: рельеф, полотно дороги с обочиной, предметы вдоль неё — и запечённый на всё это свет.
Рельеф — сетка высот, которая у дороги повторяет её; полотно лежит сверху отдельной лентой. Предметы (пальмы, дома…)
пекутся один раз, а в файл .map пишется, где они стоят: игра сама складывает их в куски местности."""
from mesh import *
from race_layout import *
from scipy.spatial import cKDTree
CH=16.;CELL=2.
def smooth(t):t=np.clip(t,0,1);return t*t*(3-2*t)
def hash2(a,b,q=0):
    """ровный шум 0..1 по целым клеткам"""
    a=np.asarray(a).astype(np.int64);b=np.asarray(b).astype(np.int64);h=(a*374761393+b*668265263+q*2147483647)&0xffffffff;h=((h^(h>>13))*1274126177)&0xffffffff;return ((h^(h>>16))&0xffff)/65535.
def wave(x,z,q=0):
    """мягкие пятна −1..1"""
    return (np.sin(x*.21+q)+np.sin(z*.17+q*1.7)+np.sin((x+z)*.13+q*2.3)+np.sin((x-z)*.29+q*.7))/4
def C3(*c):return np.stack([np.full(1,v) for v in rgb(c[0] if len(c)==1 else c)],-1)[0]
def lerp3(a,b,t):return a+(b-a)*np.asarray(t)[...,None]
def calm(p):
    """округлить цвета до четырёх ступеней: глазу не видно, а картинка на четверть легче"""
    im=cv2.imread(p,-1);im[...,:3]=np.clip((im[...,:3].astype(np.int32)+2)//4*4,0,255);cv2.imwrite(p,im,[cv2.IMWRITE_PNG_COMPRESSION,9])
class World:
    def __init__(w,t,light,size=2048,margin=44,k_land=6,k_far=3,k_road=10,draft=False,seed=1):
        w.t=t;w.light=light;w.M=Mesh(lambda:Scene((0,3,6),0,-.2,50),[],size=size,**light);w.draft=draft;w.k_land,w.k_far,w.k_road=k_land,k_far,k_road;w.rnd=random.Random(seed);w.pit=(2.2,2.6);w.canyon=None;w.under='4A4468';w.kd={};w.props={};w.places=[];w.lamps=[];w.rails=[];w.extra=[];w.U={}
        P=np.vstack([p.P for p in t.paths]);w.S=np.vstack([p.P for p in t.paths]);w.SR=np.vstack([p.R for p in t.paths]);w.Wl=np.r_[tuple(p.wl for p in t.paths)];w.Wr=np.r_[tuple(p.wr for p in t.paths)];w.Hw=np.r_[tuple(p.hw for p in t.paths)];w.Ov=np.r_[tuple(p.over for p in t.paths)]>0;w.Pi=np.r_[tuple(np.full(len(p.s),i) for i,p in enumerate(t.paths))]
        lo=np.floor((P.min(0)-margin)/CH)*CH;hi=np.ceil((P.max(0)+margin)/CH)*CH;w.x0,w.z0,w.x1,w.z1=lo[0],lo[2],hi[0],hi[2];w.X=np.arange(w.x0,w.x1+.1,CELL);w.Z=np.arange(w.z0,w.z1+.1,CELL);w.H=None
    # ---- расстояние до дорог: насколько далеко за стеной и какой высоты там дорога
    def near(w,x,z,over=False):
        x=np.asarray(x,float).ravel();z=np.asarray(z,float).ravel()
        if over not in w.kd:ok=np.ones(len(w.S),bool) if over else ~w.Ov;w.kd[over]=(cKDTree(w.S[ok][:,[0,2]]),w.S[ok],w.SR[ok],w.Wl[ok],w.Wr[ok],w.Pi[ok])
        kd,S,R,wl,wr,Pi=w.kd[over];d,i=kd.query(np.c_[x,z],k=14);dx=x[:,None]-S[i,0];dz=z[:,None]-S[i,2];lat=dx*R[i,0]+dz*R[i,2];q=d-np.where(lat>0,wr[i],wl[i]);j=q.argmin(1);n=np.arange(len(x));g=np.exp(-np.clip(d-d[:,:1],0,30)/1.6);return q[n,j],(g*S[i,1]).sum(1)/g.sum(1),lat[n,j],Pi[i[n,j]]
    def base(w,x,z,p=1.5,r=60.):
        """плавная высота, к которой тяготеют дороги"""
        x=np.asarray(x,float).ravel();z=np.asarray(z,float).ravel();ok=~w.Ov;S=w.S[ok][::3];o=np.empty(len(x))
        for a in range(0,len(x),4000):d=(x[a:a+4000,None]-S[None,:,0])**2+(z[a:a+4000,None]-S[None,:,2])**2;g=1/(d+r)**p;o[a:a+4000]=(g*S[None,:,1]).sum(1)/g.sum(1)
        return o
    def land(w,nat,blend=7.,sink=.55):
        """nat(x,z,m,base) — высота вдали от дороги; m — расстояние за стеной"""
        xx,zz=np.meshgrid(w.X,w.Z);m,y,l,_=w.near(xx,zz);b=w.base(xx,zz);h=nat(xx.ravel(),zz.ravel(),m,b);k=smooth((m-.4)/blend);r=y-np.where(m<-1.5,sink,np.where(m<.1,.24,.12));w.H=(r*(1-k)+h*k).reshape(xx.shape);w.Mg=m.reshape(xx.shape)
        if w.canyon is not None:                                              # под мостами — ущелье
            S=w.S[w.Ov];d,j=cKDTree(S[:,[0,2]]).query(np.c_[xx.ravel(),zz.ravel()]);mo=d-w.Wl[w.Ov][j];k=smooth((mo-1.6)/6.5);lo=np.minimum(h,w.canyon)*(1-k)+h*k;w.H=np.where(((mo<8)&(m>.4)).reshape(xx.shape),np.minimum(w.H,lo.reshape(xx.shape)),w.H)
        for p in w.t.paths:                                                   # под прыжками — яма
            i=np.where(p.gap>0)[0]
            if not len(i) or p.over[i].any() and w.canyon is None:continue
            kd=cKDTree(p.P[i][:,[0,2]]);d,j=kd.query(np.c_[xx.ravel(),zz.ravel()]);pit=(d<p.hw[i].max()+w.pit[0]).reshape(xx.shape);w.H=np.where(pit,np.minimum(w.H,p.P[i][j,1].reshape(xx.shape)-w.pit[1]),w.H);w.Mg=np.where(pit,np.maximum(w.Mg,.5),w.Mg)
    def grid(w,x,z):
        i=np.clip(((x-w.x0)/CELL).astype(int),0,len(w.X)-2);j=np.clip(((z-w.z0)/CELL).astype(int),0,len(w.Z)-2);return i,j,(x-w.x0)/CELL-i,(z-w.z0)/CELL-j
    def h(w,x,z):
        """высота рельефа: точно по треугольникам сетки"""
        x=np.asarray(x,float);z=np.asarray(z,float);i,j,u,v=w.grid(x,z);H=w.H;a,b,c,d=H[j,i],H[j,i+1],H[j+1,i],H[j+1,i+1];return np.where(u>=v,a+(b-a)*u+(d-b)*v,a+(d-c)*u+(c-a)*v)
    def norm(w,x,z):
        gx=np.gradient(w.H,CELL,axis=1);gz=np.gradient(w.H,CELL,axis=0);i,j,u,v=w.grid(np.asarray(x,float),np.asarray(z,float));f=lambda g:(g[j,i]*(1-u)+g[j,i+1]*u)*(1-v)+(g[j+1,i]*(1-u)+g[j+1,i+1]*u)*v;n=np.stack([-f(gx),np.ones_like(u),-f(gz)],-1);return n/np.linalg.norm(n,axis=-1,keepdims=True)
    def ground(w,x,z):
        """на чём стоит предмет: рельеф или обочина дороги"""
        m,y,l,_=w.near([x],[z]);g=float(w.h(np.array([x]),np.array([z]))[0]);return max(g,y[0]-.03) if m[0]<.45 else g
    # ---- предметы
    def prop(w,name,fn,*a,k=1.,floor=True,lamps=None,**kw):
        """деталь name рисует fn(s,…) в начале координат, стоя на полу"""
        if name=='gate':w.prop('gate_en',fn,a[0],'CAT RALLY',*a[2:],k=k,floor=floor,lamps=lamps,**kw)
        q=w.M.new();fn(q,*a,**kw);w.props[name]=(q,floor,lamps,k);return name
    def put(w,name,x,z,yaw=0.,k=1.,y=None,dy=0.):
        y=w.ground(x,z) if y is None else y;w.places.append((name,x,y+dy,z,yaw,k));return len(w.places)-1
    def along(w,name,s,lat,yaw=0.,k=1.,path=0,dy=0.,y=None,turn=True):
        p=w.t.paths[path];q=p.at(s,lat);w.put(name,q[0],q[2],(p.yaw(s) if turn else 0)+yaw,k,q[1] if y=='road' else y,dy)
    def scatter(w,names,n,m0,m1,sep=2.5,ok=None,k=(.85,1.2),yaw=.4,box=None,tries=40):
        """разбросать: не ближе m0 к стенам дорог и не дальше m1, друг от друга — sep"""
        x0,z0,x1,z1=box or (w.x0+4,w.z0+4,w.x1-4,w.z1-4);c=0
        X=np.array([w.rnd.uniform(x0,x1) for _ in range(n*tries)]);Z=np.array([w.rnd.uniform(z0,z1) for _ in range(n*tries)]);m=np.minimum(w.near(X,Z)[0],w.near(X,Z,True)[0]);H=w.h(X,Z)
        busy=[(q[1],q[3]) for q in w.places]
        for i in np.where((m>m0)&(m<m1))[0]:
            if c>=n:break
            x,z=X[i],Z[i]
            if ok is not None and not ok(x,z,H[i],m[i]):continue
            if busy and min((x-a)**2+(z-b)**2 for a,b in busy)<sep*sep:continue
            busy.append((x,z));c+=1;w.put(w.rnd.choice(names),x,z,w.rnd.uniform(-yaw,yaw),w.rnd.uniform(*k),H[i])
        return c
    def solid(w):
        """треугольники всех предметов на местах — чтобы бросали тени"""
        T,A=[],[];C={}
        for n,x,y,z,yaw,k in w.places:
            if n not in C:t,a=tris_of(w.props[n][0]);C[n]=(np.array(t,float).reshape(-1,3,3),np.array(a).reshape(-1,3))
            t,a=C[n];T.append((t@ry(yaw).T*k+np.array([x,y,z])).reshape(-1,9));A.append(a)
        return T,A
    # ---- запекание
    def bake(w,col,road,rail=None):
        """col(x,z,h,ny,m) — цвет земли; road(path,s,lat,x,z) — цвет полотна (альфа 0 — дырка)"""
        t0=time.time();M=w.M;ns,na=(6,10) if w.draft else (22,40);b=M.baker(w.lamps);T,A=w.solid()
        xx,zz=np.meshgrid(w.X,w.Z);V=np.stack([xx,w.H,zz],-1);a,c,d,e=V[:-1,:-1],V[:-1,1:],V[1:,:-1],V[1:,1:];LT=np.concatenate([np.stack([a,e,c],-2).reshape(-1,9),np.stack([a,d,e],-2).reshape(-1,9)]);mid=LT.reshape(-1,3,3).mean(1);LC=col(mid[:,0],mid[:,2],mid[:,1],np.ones(len(mid)),w.near(mid[:,0],mid[:,2])[0])/255
        strips=[w.strip(i) for i in range(len(w.t.paths))]
        for (Q,_,_) in strips[:1]:                                             # срезки сами тени не бросают: лежат вплотную к дороге
            for P in Q:T.append(np.array([P[0],P[1],P[2]]).reshape(1,9));T.append(np.array([P[0],P[2],P[3]]).reshape(1,9));A.append(np.full((2,3),.5))
        railq=M.new()
        if rail:rail(railq,w)
        rt,ra=tris_of(railq)
        if rt:T.append(np.array(rt).reshape(-1,9));A.append(np.array(ra).reshape(-1,3))
        for q in w.extra:
            t_,a_=tris_of(q)
            if t_:T.append(np.array(t_).reshape(-1,9));A.append(np.array(a_).reshape(-1,3))
        b.T=np.concatenate([LT,*T]).astype(np.float32).copy();b.A=np.concatenate([LC*.8,*[np.asarray(q)*.9 for q in A]]).astype(np.float32).copy();b.load();w.b=b;print(f'  {w.t.id}: треугольников-теней {len(b.T)}, предметов {len(w.places)}',round(time.time()-t0,1),'с',flush=True)
        # земля
        w.chunks=[];n=0
        for z in np.arange(w.z0,w.z1-.1,CH):
            for x in np.arange(w.x0,w.x1-.1,CH):
                j0,i0=int(round((z-w.z0)/CELL)),int(round((x-w.x0)/CELL));c=int(CH/CELL);mg=w.Mg[j0:j0+c+1,i0:i0+c+1]
                if mg.min()>62 or w.skip(x,z,w.H[j0:j0+c+1,i0:i0+c+1]):continue
                k=w.k_land if mg.min()<11 else w.k_far;N=int(CH*k);g=(np.arange(N)+.5)/k;gx,gz=np.meshgrid(x+g,z+g);px,pz=gx.ravel(),gz.ravel();h_=w.h(px,pz);nn=w.norm(px,pz);m=w.near(px,pz)[0];p=np.stack([px,h_,pz],-1);gi,gj,gu,gv=w.grid(px,pz);vis=(w.Mg[gj,gi]*(1-gu)*(1-gv)+w.Mg[gj,gi+1]*gu*(1-gv)+w.Mg[gj+1,gi]*(1-gu)*gv+w.Mg[gj+1,gi+1]*gu*gv)>-2.2;C=np.zeros((N*N,3));cc=col(px,pz,h_,nn[:,1],m);C[:]=cc.mean(0)
                if vis.any():C[vis]=cc[vis]*b.shade(p[vis],nn[vis],ns,na)
                C=np.clip(np.round(C/3)*3,0,255).astype(np.uint8);tile=M.at.add(np.dstack([C.reshape(N,N,3),np.full((N,N),255,np.uint8)]));polys=[]
                for j in range(c):
                    for i in range(c):
                        if mg[j:j+2,i:i+2].max()<-1.7:continue
                        q=[V[j0+j+e1,i0+i+e0] for e0,e1 in((0,0),(1,1),(1,0),(0,1))];uv=[(np.clip((i+e0)*CELL*k,.03,N-.03),np.clip((j+e1)*CELL*k,.03,N-.03)) for e0,e1 in((0,0),(1,1),(1,0),(0,1))];polys.append((np.array([q[0],q[1],q[2]]),tile,np.array([uv[0],uv[1],uv[2]]),False));polys.append((np.array([q[0],q[3],q[1]]),tile,np.array([uv[0],uv[3],uv[1]]),False))
                M.parts.append((f'land_{n}',np.zeros(3),polys));lo=V[j0:j0+c+1,i0:i0+c+1].reshape(-1,3);w.chunks.append(('land',n,lo.min(0),lo.max(0)));n+=1
        print('  земля:',n,'кусков',round(time.time()-t0,1),'с',flush=True)
        # полотно
        n=0
        for pi,(Q,S,E) in enumerate(strips):
            p=w.t.paths[pi];k=w.k_road;L_=12;W=float(max(p.wl.max(),p.wr.max())+.55);mm=len(p.s) if p.closed else len(p.s)-1
            for i0 in range(0,mm,L_):
                i1=min(mm,i0+L_);nu=int(round((i1-i0)*p.ds*k));nv=int(np.ceil(2*W*k));su=(np.arange(nu)+.5)/nu*(i1-i0)+i0;la=(np.arange(nv)+.5)/k-W;ss,ll=np.meshgrid(su,la);ss,ll=ss.ravel(),ll.ravel();P,R,hw,wl,wr,bk=w.on(p,ss);xyz=P+R*ll[:,None];off=np.abs(ll)-hw;xyz[:,1]+=ll*bk+.012+np.where(off<=0,0,np.where(off<.36,.06*off/.36,np.where(off<.42,.06*np.clip((.42-off)/.06,0,1),0)));nn=np.zeros_like(xyz);T_=np.stack([R[:,2],0*R[:,0],-R[:,0]],-1);sl=w.slope(p,ss);nn[:,1]=1;nn[:,0]=-T_[:,0]*sl;nn[:,2]=-T_[:,2]*sl;nn/=np.linalg.norm(nn,axis=1)[:,None]
                C=road(pi,ss*p.ds,ll,xyz[:,0],xyz[:,2]);out=(ll<-wl-.55)|(ll>wr+.55);al=np.where(out,255,C[:,3]);c3=C[:,:3].copy();em=C[:,4] if C.shape[1]>4 else np.zeros(len(C));vis=~out&(al>0);
                if vis.any():L3=b.shade(xyz[vis]+np.array([0,.01,0]),nn[vis],ns,na);e=em[vis][:,None];c3[vis]=c3[vis]*(L3*(1-e)+1.0*e)
                if out.any() and vis.any():c3[out]=c3[vis].mean(0)
                c3=np.clip(np.round(c3/3)*3,0,255);tile=M.at.add(np.dstack([c3.reshape(nv,nu,3),al.reshape(nv,nu)]).astype(np.uint8));polys=[];lo=[]
                for i in range(i0,i1):
                    for j in E[i]:
                        P4,l0,l1=Q[j],*S[j];u0,u1=(i-i0)/(i1-i0)*nu,(i+1-i0)/(i1-i0)*nu;V_=lambda l:np.clip((l+W)*k,.05,nv-.05);uv=np.array([(u0+.04,V_(l0[0])),(u1-.04,V_(l0[1])),(u1-.04,V_(l1[1])),(u0+.04,V_(l1[0]))]);polys.append((np.array(P4),tile,uv,False));lo+=list(P4)
                if not polys:continue
                if p.over[i0:i1].any():                                       # изнанка моста
                    ut=M.at.add(np.array([[[*np.clip(rgb(w.under)*.72,0,255),255]]]).astype(np.uint8))
                    for i in range(i0,i1):
                        e=(i+1)%len(p.s)
                        if not p.over[i] or not E[i]:continue
                        polys.append((np.array(w.U[pi][i]),ut,np.full((4,2),.5),False))
                lo=np.array(lo);M.parts.append((f'road_{n}',np.zeros(3),polys));w.chunks.append(('road',n,lo.min(0),lo.max(0)));n+=1
        print('  полотно:',n,'кусков',round(time.time()-t0,1),'с',flush=True)
        # ограждения: по кускам вдоль дороги
        w.railparts(railq,b);print('  ограждения',round(time.time()-t0,1),'с',flush=True)
        for q in w.extra:M.add(f'solo_{w.extra.index(q)}',q,(0,0,0),b);v=np.array([p[0].reshape(-1,3) for p in q.polys],dtype=object);v=np.vstack([p[0] for p in q.polys]);w.chunks.append(('solo',w.extra.index(q),v.min(0),v.max(0)))
        fl=M.new();fl.poly([(-30,0,-30),(30,0,-30),(30,0,30),(-30,0,30)],[(0,0)]*4,flat(tuple(np.clip(col(np.zeros(1),np.zeros(1),np.zeros(1),np.ones(1),np.full(1,9.))[0],0,255))),(0,1,0))
        for name,(q,floor,lamps,_) in w.props.items():M.add('prop_'+name,q,(0,0,0),M.baker(lamps or []).occluders(*([fl,q] if floor else [q])))
        print('  предметы',len(w.props),round(time.time()-t0,1),'с',flush=True)
    def skip(w,x,z,h):return False
    def pillars(w,name,every=11.,low=1.8,path=0):
        """опоры под мостами: там, где внизу нет другой дороги"""
        p=w.t.paths[path]
        for s in np.arange(0,p.len,every):
            i=int(s/p.ds)%len(p.s)
            if not p.over[i]:continue
            for l in(-p.hw[i]*.55,p.hw[i]*.55):
                q=p.at(s,l);m=w.near([q[0]],[q[2]])[0][0];h=float(w.h(np.array([q[0]]),np.array([q[2]]))[0])
                if m<1.0 or q[1]-h<low:continue
                w.places.append((name,q[0],h-.2,q[2],p.yaw(s),(q[1]-.5-h+.2)/6.))
    def on(w,p,i):
        """всё о линии в дробных номерах точек"""
        m=len(p.s);a=np.floor(i).astype(int);t=(i-a)[:,None];b=a+1
        if p.closed:a%=m;b%=m
        else:a=np.clip(a,0,m-1);b=np.clip(b,0,m-1)
        f=lambda q:q[a]*(1-t[:,0])+q[b]*t[:,0];g=lambda q:q[a]*(1-t)+q[b]*t;return g(p.P),g(p.R),f(p.hw),f(p.wl),f(p.wr),f(p.bank)
    def slope(w,p,i):
        m=len(p.s);y=p.P[:,1];d=(np.roll(y,-1)-np.roll(y,1))/(2*p.ds) if p.closed else np.gradient(y,p.ds);a=np.floor(i).astype(int);b=a+1;t=i-a
        if p.closed:a%=m;b%=m
        else:a=np.clip(a,0,m-1);b=np.clip(b,0,m-1)
        return d[a]*(1-t)+d[b]*t
    def strip(w,pi):
        """четырёхугольники ленты: полотно, поребрики, обочины, юбка; S — отступы краёв, E[i] — какие относятся к шагу i"""
        p=w.t.paths[pi];m=len(p.s);n=m if p.closed else m-1;Q=[];S=[];E=[[] for _ in range(n)]
        def prof(i):
            hw,wl,wr=p.hw[i],p.wl[i],p.wr[i];o=p.open[i];dy=.015 if pi else 0;L=(-(wl+.5),-1.2,-.03) if not o&1 else (-(hw+.42),-.55,.0);R=(wr+.5,-1.2,-.03) if not o&2 else (hw+.42,-.55,.0)
            if p.over[i]:L=(L[0],-.55,L[2]);R=(R[0],-.55,R[2])
            v=[(L[0],L[1]),(L[0],L[2]),(-hw-.40,.0),(-hw-.36,.06),(-hw,.0),(hw,.0),(hw+.36,.06),(hw+.40,.0),(R[0],R[2]),(R[0],R[1])];return [(l,h+dy) for l,h in v]
        PR=[prof(i) for i in range(m)];g=lambda i,j:p.P[i]+p.R[i]*PR[i][j][0]+np.array([0,PR[i][j][1]+PR[i][j][0]*p.bank[i]+(.04 if pi else 0),0]);w.U[pi]=[(g(i,0),g((i+1)%m,0),g((i+1)%m,9),g(i,9)) for i in range(n)]
        M0=w.t.main;kd=cKDTree(M0.P[:,[0,2]]) if pi else None
        def lat0(q):i=kd.query([q[0],q[2]])[1];d=q-M0.P[i];return abs(d[0]*M0.R[i,0]+d[2]*M0.R[i,2])-M0.hw[i] if abs(d[1])<1.6 else 9.
        for i in range(n):
            e=(i+1)%m
            if p.gap[i] or p.gap[e]:continue
            if p.tube:continue                                                 # кротовая нора — без полотна
            for a in range(9):
                l00,h00=PR[i][a];l01,h01=PR[i][a+1];l10,h10=PR[e][a];l11,h11=PR[e][a+1];f=lambda j,l,h:p.P[j]+p.R[j]*l+np.array([0,h+l*p.bank[j],0])
                if abs(l01-l00)<1e-3 and abs(h01-h00)<.02:continue
                if pi:                                                       # лежит на главной дороге — не рисуем
                    c=[lat0(v) for v in (f(i,l00,h00),f(e,l10,h10),f(e,l11,h11),f(i,l01,h01))]
                    if max(c)<(.30 if a==4 else .36):continue
                Q.append([f(i,l00,h00),f(e,l10,h10),f(e,l11,h11),f(i,l01,h01)]);S.append(((l00,l10),(l01,l11)));E[i].append(len(Q)-1)
        return Q,S,E
    def railparts(w,q,b):
        """ограждения делим на куски 16x16, чтобы невидимые не рисовать"""
        if not q.polys:return
        c={}
        for i,pl in enumerate(q.polys):m=pl[0].mean(0);c.setdefault((int(m[0]//CH),int(m[2]//CH)),[]).append(i)
        n=0
        for key,idx in sorted(c.items()):
            keep=np.zeros(len(q.polys),bool);keep[idx]=True;w.M.add(f'rail_{n}',q,(0,0,0),b,keep=keep);v=np.vstack([q.polys[i][0] for i in idx]);w.chunks.append(('rail',n,v.min(0),v.max(0)));n+=1
    # ---- небо: полный круг, картинка повторяется дважды
    def sky(w,im,lo=-.20,rep=2,seg=32):
        """im — панорама высотой h: низ на угле lo, 301 точка на радиан; выше — цвет верхней строки, ниже — нижней"""
        h,wd=im.shape[:2];q=w.M.new();t=np.dstack([np.clip(im,0,255).astype(np.float32),np.full((h,wd),255,np.float32)]);hi=lo+h/301.;y0,y1=math.tan(lo),math.tan(hi)
        for i in range(seg):
            a0,a1=i/seg*2*math.pi,(i+1)/seg*2*math.pi;P=lambda a,y:(math.sin(a),y,-math.cos(a));u0,u1=i/seg*rep*wd%wd,((i+1)/seg*rep*wd-1e-6)%wd+1e-6;q.poly([P(a0,y1),P(a1,y1),P(a1,y0),P(a0,y0)],[(u0,0),(u1,0),(u1,h),(u0,h)],t,(0,0,1),emi=1,cast=False)
            tp=flat(tuple(np.round(im[0].mean(0))));bt=flat(tuple(np.round(im[-1].mean(0))));q.poly([P(a0,3),P(a1,3),P(a1,y1),P(a0,y1)],[(0,0)]*4,tp,(0,0,1),emi=1,cast=False);q.poly([P(a0,3),P(a1,3),(0,3.2,0)],[(0,0)]*3,tp,(0,-1,0),emi=1,cast=False);q.poly([P(a0,y0),P(a1,y0),P(a1,-2.5),P(a0,-2.5)],[(0,0)]*4,bt,(0,0,1),emi=1,cast=False);q.poly([P(a0,-2.5),P(a1,-2.5),(0,-2.6,0)],[(0,0)]*3,bt,(0,1,0),emi=1,cast=False)
        w.M.add('sky',q,(0,0,0),w.M.baker())
    def solo(w,name,fn,*a,floor=False,lamps=None,**k):q=w.M.new();fn(q,*a,**k);w.M.add(name,q,(0,0,0),w.M.baker(lamps or []).occluders(q))
    def write(w,fog,tint=(1,1,1),far=100,bend=0.):
        """fog — (цвет, откуда, докуда, сколько); tint — каким светом залиты карты"""
        O=REPO+'src/games/resources/assets/retrotech_games/';w.M.write(O+f'race/{w.t.id}.bin',O+f'textures/race/{w.t.id}.png',exact=True);calm(O+f'textures/race/{w.t.id}.png');b=bytearray(b'RTG1');I=lambda *v:b.extend(struct.pack('>%di'%len(v),*map(int,v)));F=lambda *v:b.extend(struct.pack('>%df'%len(v),*map(float,v)))
        def S(s):s=s.encode();b.extend(struct.pack('>H',len(s)));b.extend(s)
        c=rgb(fog[0]);I(int(c[0])<<16|int(c[1])<<8|int(c[2]));F(*fog[1:],far,*tint,bend);I(len(w.chunks))
        for kind,n,lo,hi in w.chunks:S(f'{kind}_{n}');F(*lo,*hi)
        names=sorted({p[0] for p in w.places});I(len(names))
        for n in names:S('prop_'+n)
        I(len(w.places))
        for n,x,y,z,yaw,k in w.places:I(names.index(n));F(x,y,z,yaw,k)
        open(O+f'race/{w.t.id}.map','wb').write(b);print('  карта',len(b)//1024,'КБ, всего',round(time.time()-w.M.t0,1),'с')
# ================================================================ общее для карт: полотно, ограждения, трамплины
def cells(x,z,k,q=0):return hash2(np.floor(np.asarray(x)*k),np.floor(np.asarray(z)*k),q)
def noisy(c,x,z,k=6,amt=.06,rare=.10,q=0):
    """ровный цвет с редкими пикселями светлее и темнее"""
    n=cells(x,z,k,q);return np.asarray(c,float)*(1+np.where(n<rare,amt,np.where(n>1-rare,-amt,0)))[...,None]
def flatc(c,n):return np.tile(rgb(c),(n,1))
class Lines:
    """отступ и место относительно любой из линий трассы — для стыков"""
    def __init__(s,w):s.w=w;s.kd={}
    def on(s,pi,x,z):
        p=s.w.t.paths[pi]
        if pi not in s.kd:s.kd[pi]=cKDTree(p.P[:,[0,2]])
        i=s.kd[pi].query(np.c_[x,z])[1];dx=x-p.P[i,0];dz=z-p.P[i,2];return np.c_[dx*p.R[i,0]+dz*p.R[i,2],i*p.ds+dx*p.T[i,0]+dz*p.T[i,2]]
def roadway(w,verge,road,line='F6F0FC',kerb=('F2455A','FFFFFF'),surf=None,dash=True,pad=('FF8A3C','FFE27A'),cut=None,kper=1.,start=('FFFFFF','2A2440'),edge=.24,gapc=('FFD23F','2A2440'),kerb2=None):
    """цвет полотна. verge(x,z,h,ny,m) — обочина, road(x,z,s,lat) — дорога, surf {покрытие: функция}, cut — свой цвет срезки"""
    L=Lines(w);t=w.t;surf=surf or {}
    def f(pi,s,lat,x,z):
        p=t.paths[pi];n=len(s);i=np.clip(np.round(s/p.ds).astype(int),0,None);i=i%len(p.s) if p.closed else np.minimum(i,len(p.s)-1);hw=p.hw[i];al=np.abs(lat);C=np.zeros((n,5));C[:,3]=255
        base=(cut if pi and cut else road)(x,z,s,lat)
        for k,fn in surf.items():
            q=p.surf[i]==k
            if q.any():base[q]=fn(x[q],z[q],s[q],lat[q])
        on=al<=hw;m=al-np.where(lat>0,p.wr[i],p.wl[i]);vg=~on;C[on,:3]=base[on]
        if vg.any():y=p.P[i,1];C[vg,:3]=verge(x[vg],z[vg],y[vg],np.ones(vg.sum()),np.minimum(m[vg],-.3))
        kb=(al>hw)&(al<=hw+.40);k2=kerb2(s,lat) if kerb2 else None
        plain=(p.surf[i]!=SAND)&(p.surf[i]!=ICE)
        if pi==0:
            q=kb&plain;C[q,:3]=np.where((np.floor(s[q]/kper).astype(int)%2==0)[:,None],rgb(kerb[0]),rgb(kerb[1]))
            q=on&plain&(al>hw-edge)&(al<hw-edge+.13);C[q,:3]=rgb(line)
            if dash:q=on&plain&(np.abs(al-.92)<.055)&((s%2)<1.);C[q,:3]=rgb(line)
            if start:
                q=on&(s<1.2);C[q,:3]=np.where(((np.floor(s[q]/.4)+np.floor((lat[q]+20)/.4)).astype(int)%2==0)[:,None],rgb(start[0]),rgb(start[1]))
                for g in range(6):
                    s0=p.len-3.2-2.7*g+.95;l0=-1.25 if g%2==0 else 1.25;q=(np.abs(lat-l0)<.72)&(s>s0-.12)&(s<s0)|((np.abs(np.abs(lat-l0)-.72)<.06)&(s>s0-1.1)&(s<s0));C[q,:3]=rgb(line)
        # стыки со срезками
        if pi==0:
            for c in range(1,len(t.paths)):
                q=t.paths[c];near=(s>q.a-6)&(s<q.b+6)&(al>hw-edge-.02)
                if not near.any():continue
                o=L.on(c,x[near],z[near]);j=np.clip(np.round(o[:,1]/q.ds).astype(int),0,len(q.s)-1);ins=(np.abs(o[:,0])<q.hw[j]+.42)&(o[:,1]>1.5)&(o[:,1]<q.len-1.5);k=np.where(near)[0][ins];C[k,:3]=road(x[k],z[k],s[k],lat[k])
        else:
            o=L.on(0,x,z);j=np.round(o[:,1]/t.main.ds).astype(int)%len(t.main.s);rt=o[:,0]>0;hide=np.abs(o[:,0])<np.where((t.main.open[j]&np.where(rt,2,1))>0,t.main.hw[j]+.40,np.where(rt,t.main.wr[j],t.main.wl[j])+.44)
            hide&=np.abs(t.main.P[j,1]-p.P[i,1])<1.
            C[hide,3]=0
        for r in t.pads:
            if r[0]!=pi:continue
            u=s-r[1];v=lat-r[2];q=(u>=0)&(u<1.9)&(np.abs(v)<.62);C[q,:3]=rgb(pad[0]);C[q,4]=1;a=(u-.10+np.abs(v)*.62)%.62;C[q&(a>.30)&(np.abs(v)<.52),:3]=rgb(pad[1])
        g=p.gap
        if g.any():
            for a in np.where(g&~np.roll(g,1))[0]:q=on&(s>p.s[a]-1.9)&(s<p.s[a]);C[q,:3]=np.where((np.floor((s[q]+lat[q])/.45).astype(int)%2==0)[:,None],rgb(gapc[0]),rgb(gapc[1]))
            for a in np.where(g&~np.roll(g,-1))[0]:q=on&(s>p.s[a])&(s<p.s[a]+1.9);C[q,:3]=np.where((np.floor((s[q]+lat[q])/.45).astype(int)%2==0)[:,None],rgb(gapc[0]),rgb(gapc[1]))
        return C
    return f
def edges(w,step=2.4,off=.22,paths=None):
    """точки вдоль стен, где нужно ограждение: (линия, сторона, s, точка, следующая точка)"""
    L=Lines(w);t=w.t
    for pi,p in enumerate(t.paths):
        if paths is not None and pi not in paths:continue
        n=int(round(p.len/step));st=p.len/n
        for sd in(-1,1):
            W=p.wl if sd<0 else p.wr;pts=[];ok=[]
            for i in range(n+(0 if p.closed else 1)):
                s=i*st;j=int(round(s/p.ds));j=j%len(p.s) if p.closed else min(j,len(p.s)-1);q=p.at(s,sd*(W[j]+off));good=not(p.open[j]&(1 if sd<0 else 2)) and not p.gap[j]
                for k,o in enumerate(t.paths):
                    if k==pi:continue
                    l=L.on(k,np.array([q[0]]),np.array([q[2]]))[0];m=int(np.clip(round(l[1]/o.ds),0,len(o.s)-1)) if not o.closed else int(round(l[1]/o.ds))%len(o.s)
                    if abs(l[0])<(o.wl if l[0]<0 else o.wr)[m]+.1 and (o.closed or .5<l[1]<o.len-.5) and abs(o.P[m,1]-q[1])<1.6:good=False
                pts.append(q);ok.append(good)
            for i in range(n):
                k=(i+1)%n if p.closed else i+1
                if ok[i] and ok[k]:yield pi,sd,i*st,pts[i],pts[k]
def ramp(s,w,l,h,c='F2BE74',c2='D8934E',mark='FF6EB4',emi=1.15):
    """трамплин: заезд с z=+l/2, край на z=−l/2"""
    wf=tex(16,16,lambda x,y:rgb(c2) if x%5==0 or y%5==0 else rgb(c));P=[(-w/2,h,-l/2),(w/2,h,-l/2),(w/2,.0,l/2),(-w/2,.0,l/2)];s.poly(P,[(0,0),(w*12,0),(w*12,l*12),(0,l*12)],wf,(0,l,h))
    for sg in(-1,1):s.poly([(sg*w/2,.0,l/2),(sg*w/2,h,-l/2),(sg*w/2,-.1,-l/2)],[(0,0)]*3,flat(tuple(rgb(c2)*.85)),(sg,0,0),two=True)
    s.poly([(-w/2,h,-l/2),(w/2,h,-l/2),(w/2,-.1,-l/2),(-w/2,-.1,-l/2)],[(0,0)]*4,flat(tuple(rgb(c2)*.6)),(0,0,-1),two=True);f=lambda x,z:(x,.025+h*(.5-z/l),z);n=max(1,int(w//1.8))
    for a in range(n):
        x0=(a-(n-1)/2)*w/n
        for i in range(2):
            z=l*(.30-i*.36)
            for sg in(-1,1):s.poly([f(x0+sg*.52,z),f(x0,z-.36),f(x0,z-.62),f(x0+sg*.52,z-.26)],[(0,0)]*4,flat(mark),(0,l,h),emi=emi,two=True,cast=False)
def ramps(w,**k):
    for i,(pi,s,lat,wd,l,h) in enumerate(w.t.ramps):
        p=w.t.paths[pi];w.prop(f'ramp{i}',ramp,wd,l,h,**k);q=p.at(s+l/2,lat);a=p.at(s,lat);b=p.at(s+l,lat);w.put(f'ramp{i}',q[0],q[2],p.yaw(s+l/2),1,(a[1]+b[1])/2+.012)
def corners(w,name,lim=1/18.,every=6.5,off=1.6,mind=9):
    """щиты с шевронами снаружи крутых поворотов"""
    p=w.t.main;n=len(p.s);k=np.convolve(np.r_[p.k[-4:],p.k,p.k[:4]],np.ones(9)/9,'valid');i=0;out=0
    while i<n:
        if abs(k[i])>lim and not p.gap[i]:
            sd=-1 if k[i]>0 else 1;lat=sd*((p.wl if sd<0 else p.wr)[i]+off);q=p.at(p.s[i],lat);m=w.near([q[0]],[q[2]],True)[0][0]
            if m>.6 and not p.over[i]:w.put(name[0 if k[i]<0 else 1],q[0],q[2],p.yaw(p.s[i])+math.pi+sd*-.35,1);out+=1
            i+=int(every/p.ds)
        else:i+=1
    return out
