import ctypes as C,numpy as np,math,sys
from PIL import Image
from ph import T,S_,rot,lin,mix,lit,tone,PAL,GREEN,RED,Cam,DIG
L=C.CDLL(__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'lp.so'));F=C.c_float;I=np.eye(4)
class CMat(C.Structure):_fields_=[(n,F) for n in('r','g','b','gloss','metal','rough','emit')]+[('tex',C.c_int)]
class CTex(C.Structure):_fields_=[('p',C.c_void_p),('w',C.c_int),('h',C.c_int)]
TRI=np.dtype([('a','3f4'),('e1','3f4'),('e2','3f4'),('n','3f4'),('uv','6f4'),('m','i4'),('pad','i4')])
MATS=[];KEYS={};TEX=[]
def mat(c,gloss=.7,metal=0,rough=.06,emit=0,tex=-1):
    k=(tuple(round(v,2) for v in c),gloss,metal,rough,emit,tex)
    if k not in KEYS:KEYS[k]=len(MATS);MATS.append((*lin(c),gloss,metal,rough,emit,tex))
    return KEYS[k]
def texture(im,key=None,_c={}):
    if key in _c:return _c[key]
    a=np.asarray(im.convert('RGBA'),np.float32)/255;a=np.ascontiguousarray(np.concatenate([a[...,:3]**2.2,a[...,3:]],2));TEX.append(a);_c[key or id(im)]=len(TEX)-1;return len(TEX)-1
WH=(255,255,255)
def rrect(w,h,r,n=3,cx=0,cy=0):
    """Скруглённый прямоугольник по часовой против: n отрезков на угол."""
    r=min(r,w/2-1e-3,h/2-1e-3);o=[]
    for (x,y,a0) in((w/2-r,h/2-r,0),(-w/2+r,h/2-r,90),(-w/2+r,-h/2+r,180),(w/2-r,-h/2+r,270)):
        for i in range(n+1):a=math.radians(a0+90*i/n);o.append((cx+x+r*math.cos(a),cy+y+r*math.sin(a)))
    return o
def circ(r,n=16,cx=0,cy=0,ph=.5):return [(cx+r*math.cos(2*math.pi*(i+ph)/n),cy+r*math.sin(2*math.pi*(i+ph)/n)) for i in range(n)]
class Mesh:
    def __init__(s):s.t=[];s.M=[I]
    def at(s,M):
        class X:
            def __enter__(q):s.M.append(s.M[-1]@M)
            def __exit__(q,*a):s.M.pop()
        return X()
    def tri(s,a,b,c,m,uv=(0,)*6):
        M=s.M[-1];f=lambda p:M[:3,:3]@np.array(p,float)+M[:3,3];s.t.append((f(a),f(b),f(c),m,uv))
    def quad(s,a,b,c,d,m,uv=None):
        if uv is None:s.tri(a,b,c,m);s.tri(a,c,d,m)
        else:s.tri(a,b,c,m,(*uv[0],*uv[1],*uv[2]));s.tri(a,c,d,m,(*uv[0],*uv[2],*uv[3]))
    def loft(s,rings,m,cap0=None,cap1=None):
        """rings: [(контур, z)] снизу вверх; cap0/cap1 — материал крышек (None — нет)."""
        n=len(rings[0][0])
        for i in range(len(rings)-1):
            (a,za),(b,zb)=rings[i],rings[i+1];mm=m[i] if isinstance(m,(list,tuple)) else m
            for j in range(n):k=(j+1)%n;s.quad((*a[j],za),(*a[k],za),(*b[k],zb),(*b[j],zb),mm)
        for c,(o,z) in((cap0,rings[0]),(cap1,rings[-1])):
            if c is None:continue
            cx=sum(p[0] for p in o)/n;cy=sum(p[1] for p in o)/n
            for j in range(n):s.tri((cx,cy,z),(*o[j],z),(*o[(j+1)%n],z),c)
    def slab(s,x,y,w,h,r,prof,m,n=3,top=None,bot=None):
        """Плитка с кромкой: prof — [(насколько внутрь, z)]; x, y — левый нижний угол."""
        s.loft([(rrect(w-2*i,h-2*i,max(.05,r-i),n,x+w/2,y+h/2),z) for i,z in prof],m,m if bot is None and isinstance(m,int) else bot,m if top is None and isinstance(m,int) else top)
    def disc(s,x,y,prof,m,n=16,top=None):
        """Тело вращения: prof — [(радиус, z)]."""
        s.loft([(circ(r,n,x,y),z) for r,z in prof],m,None,(m if isinstance(m,int) else m[-1]) if top is None else top)
    def cylx(s,x0,x1,y,z,r,m,cap,n=12,bev=.5):
        P=[(r-bev,x0),(r,x0+bev),(r,x1-bev),(r-bev,x1)];o=[[(q*math.cos(2*math.pi*(i+.5)/n),q*math.sin(2*math.pi*(i+.5)/n)) for i in range(n)] for q,_ in P]
        for i in range(3):
            for j in range(n):k=(j+1)%n;s.quad((P[i][1],y+o[i][j][0],z+o[i][j][1]),(P[i][1],y+o[i][k][0],z+o[i][k][1]),(P[i+1][1],y+o[i+1][k][0],z+o[i+1][k][1]),(P[i+1][1],y+o[i+1][j][0],z+o[i+1][j][1]),m if i==1 else cap)
        for i in(0,3):
            for j in range(n):k=(j+1)%n;s.tri((P[i][1],y,z),(P[i][1],y+o[i][j][0],z+o[i][j][1]),(P[i][1],y+o[i][k][0],z+o[i][k][1]),cap)
    def cyly(s,x,z,prof,m,n=8):
        o=lambda r:[(x+r*math.cos(2*math.pi*(i+.5)/n),z+r*math.sin(2*math.pi*(i+.5)/n)) for i in range(n)]
        for i in range(len(prof)-1):
            a,b=o(prof[i][0]),o(prof[i+1][0]);ya,yb=prof[i][1],prof[i+1][1]
            for j in range(n):k=(j+1)%n;s.quad((a[j][0],ya,a[j][1]),(a[k][0],ya,a[k][1]),(b[k][0],yb,b[k][1]),(b[j][0],yb,b[j][1]),m[i] if isinstance(m,list) else m)
        a=o(prof[-1][0])
        for j in range(n):k=(j+1)%n;s.tri((x,prof[-1][1],z),(a[j][0],prof[-1][1],a[j][1]),(a[k][0],prof[-1][1],a[k][1]),m[-1] if isinstance(m,list) else m)
    def pic(s,x,y,w,h,z,m):s.quad((x,y,z),(x+w,y,z),(x+w,y+h,z),(x,y+h,z),m,((0,.99999),(.99999,.99999),(.99999,0),(0,0)))
    def art(s,rows,cx,cy,px,z,c,em=0,gl=.3):
        """Пиксельный рисунок-наклейка по центру (cx, cy), px — размер пикселя."""
        w,h=max(map(len,rows)),len(rows);k='|'.join(rows);im=Image.new('RGBA',(w,h),(0,0,0,0))
        for j,r in enumerate(rows):
            for i,q in enumerate(r):
                if q=='#':im.putpixel((i,j),(255,255,255,255))
        s.pic(cx-w*px/2,cy-h*px/2,w*px,h*px,z,mat(c,gl,0,.1,em,texture(im,k)))
def render(parts,W,H,eye,at,zoom,bg,spp,sun,floor,sunk=1.25,fade=.0022):
    A=[]
    for me,M in parts:
        n=len(me.t);a=np.zeros(n,TRI);R,t=M[:3,:3],M[:3,3];p=np.array([q[:3] for q in me.t])@R.T+t;a['a']=p[:,0];a['e1']=p[:,1]-p[:,0];a['e2']=p[:,2]-p[:,0];q=np.cross(a['e1'],a['e2']);a['n']=q/(np.linalg.norm(q,axis=1,keepdims=True)+1e-12);a['uv']=[q[4] for q in me.t];a['m']=[q[3] for q in me.t];A.append(a)
    A=np.concatenate(A);c=Cam();e=np.array(eye,float);f=np.array(at,float)-e;f/=np.linalg.norm(f);r=np.cross(f,(0,1,0));r/=np.linalg.norm(r);u=np.cross(r,f);l=lambda q:list(map(float,q))
    c.eye[:]=l(e);c.f[:]=l(f);c.r[:]=l(r);c.u[:]=l(u);c.zoom=zoom;q=np.array(sun,float);c.sun[:]=l(q/np.linalg.norm(q));c.sunc[:]=[sunk,sunk*.95,sunk*.88];h=np.array(lin(bg));c.hor[:]=l(h);c.sky[:]=[.80,.84,.92];c.flo[:]=l(h*.62);c.sunr=.12;c.fy=floor;c.spp=spp;c.fade=fade
    m=(CMat*len(MATS))(*[CMat(*q) for q in MATS]);x=(CTex*max(1,len(TEX)))(*[CTex(t.ctypes.data,t.shape[1],t.shape[0]) for t in TEX]);out=np.zeros((H,W,3),np.float32)
    L.render(A.ctypes.data_as(C.c_void_p),len(A),m,x,C.byref(c),W,H,out.ctypes.data_as(C.c_void_p));o=out;o=np.where(o>.8,.8+(1-np.exp(-(o-.8)*1.6))*.2,o)
    return Image.fromarray((np.clip(o,0,1)**(1/2.2)*255+.5).astype(np.uint8)),len(A)
