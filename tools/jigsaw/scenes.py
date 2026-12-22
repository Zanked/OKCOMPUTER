"""Картинки «Пазлов», 264x176: сцены из вещей наших игр, снятые тем же программным 3D-рендером, что и сами игры.
scenes.py [имя…] → /tmp/jp2/<имя>.png (480x320, в пазл идёт вырезанная середина — см. pics.py)"""
import sys,os,ast;G=os.path.dirname(os.path.abspath(__file__))+'/../games/';sys.path[:0]=[G,G+'..'];os.chdir(G)
import r3
r3.W=480
from kit import *
import json,cakes_scene as C,lids_scene as L,granny_scene as N,courier_things as K,bombers_things as Q,race_things as T,tower_scene as TW
from cakes_scene import *
from courier_scene import sakura,ufo,sat,flag,coral,kelp,jelly,shell,barrel
from bombers_scene import spruce,snowman,gift,lamp,SNOW,star3
import pin_scene as PIN
OUT='/tmp/jp2/';V3=lambda *a:np.array(a,float);W,H=480,320
# кадры, которые уже умеет собирать генератор обложек, берём прямо из него
_src=open('gen_games_gui.py',encoding='utf8').read();_t=ast.parse(_src);_ns=globals()
for n in _t.body:
    if isinstance(n,ast.FunctionDef) and n.name in('stage','lids','granny','courier','bombers','shot'):exec(ast.get_source_segment(_src,n).replace('K.road_neon(b)',"m in('neon','space') and K.road_neon(b)"),_ns)
def put(s,fn,p=(0,0,0),k=(1,1,1),M=np.eye(3)):
    q=C.new();fn(q);k=np.array(k if isinstance(k,(tuple,list)) else (k,k,k),float)
    for P,UV,ti,n,e,al,two,cast in q.polys:s.poly((P*k)@M.T+np.array(p,float),UV,q.tx[ti],M@n,e,al,two,cast)
def save(im,n):(im if isinstance(im,Image.Image) else Image.fromarray(np.clip(im,0,255).astype('uint8'))).convert('RGB').save(OUT+n+'.png');print(n,flush=True)
_Scene=Scene
ZOOM=.60
def Scene(*a):s=_Scene(*a);s.f*=ZOOM;return s
DAY=dict(sun=(-.5,1,.55),suncol=(.58,.52,.40),up=(.66,.68,.76),dn=(.52,.52,.52),ao=.5,aor=.45)
DUSK=dict(sun=(-.6,.8,.5),suncol=(.60,.42,.34),up=(.62,.56,.72),dn=(.52,.42,.52),ao=.5,aor=.45)
NIGHT=dict(sun=(.4,1,.4),suncol=(.24,.24,.36),up=(.50,.52,.78),dn=(.40,.38,.60),ao=.45,aor=.45)
KIND=('food','games','tools');COAT=('ginger','grey','cream','tuxedo')
_F={}
def face(coat,kind,look):
    """окрас с улыбкой; look 1 — ещё и довольно жмурится"""
    if (coat,kind,look) not in _F:
        t=catT(coat,kind).copy();m=t[49,29].copy()
        if m[1]>190:m[:3]=rgb('7E7A88')
        bg=t[49,27].copy();bg2=t[50,27].copy();t[49,28]=m;t[49,31]=m;t[49,29]=bg;t[49,30]=bg;t[50,28]=bg2;t[50,31]=bg2;t[50,29]=m;t[50,30]=m
        if look:t=eyes(t,2)
        _F[coat,kind,look]=t
    return _F[coat,kind,look]
_N=[0]
def cat(s,x,z,i=0,pose=0,yaw=0.,y=0.,k=2.0,hide=(),kind=None,hat=None,rot=None):
    """котик лицом к камере; pose: 0 обе лапы вверх, 1 и 2 машет, 3 стоит, 4 сидит у стола"""
    P=dict(T.POSE[pose] if pose<3 else {'arm_l':(-.5,0,-.1),'arm_r':(-.5,0,.1),'leg_r':(0,0,0),'body':(0,0,0),'head':(0,0,0)});P['tail']=(0,.35,0);P.update(rot or {})
    _N[0]+=1;m=s.cat((x,y,z),scale=k/32,yaw=math.pi+yaw,T=face(COAT[i%4],kind or KIND[i%3],_N[0]%3!=0),hide=('lids','parcel','scooter','bag')+(('cap',) if hat is not None else ())+tuple(hide),rot=P)
    if hat is not None:
        h=Q.nw();Q.hat(h,hat);R=ry(math.pi+yaw)
        for p,UV,ti,n,e,al,two,cast in h.polys:s.poly((p*k/32)@(R@ry(math.pi)).T+V3(x,y,z)+R@V3(0,26,.5)*k/32,UV,h.tx[ti],R@ry(math.pi)@n,e,al,two,cast)
    return m
def ground(s,c,c2=None,x=30,z0=-40,z1=10,y=0,k=5,seed=3,amts=(-10,8)):
    t=speck(c,list(amts),seed,p=.4);n=6
    for i in range(int(-x/n),int(x/n)):
        for j in range(int(z0/n),int(z1/n)+1):s.poly([(i*n,y,j*n),(i*n+n,y,j*n),(i*n+n,y,j*n+n),(i*n,y,j*n+n)],[(0,0),(n*k,0),(n*k,n*k),(0,n*k)],t,(0,1,0))
def grad(cols,hz,rest=None):
    b=T.grad(cols,hz,W,4);r=np.zeros((H,W,3));r[:hz]=b;r[hz:]=rgb(rest) if rest else b[-1];return r
def tufts(s,q,n,area,c='5CB45E'):
    for _ in range(n):
        x,z=q.uniform(*area[:2]),q.uniform(*area[2:]);h=q.uniform(.12,.26)
        for a in(-.06,0,.06):s.box(x+a-.02,0,z-.02,x+a+.02,h*(1.2 if a==0 else .8),z+.02,flat(rgb(c)*q.uniform(.85,1.1)))
def petals(s,q,n,area,c=('FFB8D0','FFD6E4','FF9ABC')):
    for _ in range(n):x,y,z=q.uniform(*area[:2]),q.uniform(*area[2:4]),q.uniform(*area[4:]);k=q.uniform(.03,.055);s.box(-k,-.01,-k,k,.01,k,flat(q.choice(c)),M=rx(q.uniform(0,3))@rz(q.uniform(0,3)),o=(x,y,z),cast=False)

# ================================================================ новые сцены
def picnic():
    s=Scene((0,3.6,8.6),0,-.29,42);q=random.Random(5);ground(s,'8ED07A',amts=(-9,7));b=grad(['8CCBF8','BFE4FC','FFE9EE'],150,'A8D8A0')
    for x,y,k in((70,40,15),(200,26,12),(330,52,17),(440,30,12)):T.puffcloud(b,x,y,k)
    T.ridge(b[:150],150,34,'B8DCC0',4);T.ridge(b[:150],152,20,'9CCE9E',9)
    for x,z,k in((-7,-6,1.5),(7,-6.4,1.55),(-3.4,-10,1.4),(3.6,-10.5,1.45),(-11,-10,1.6),(11,-10,1.6),(0,-14,1.5)):sakura(s,x,z,k)
    t=tex(16,16,lambda x,y:rgb('FF7E9C') if (x//4+y//4)%2 else rgb('FFFFFF'));s.box(-4.1,0,-2.6,4.1,.05,2.5,t,k=2.5)
    cake(s,(0,.05,-.5),r=1.35,body=(('s',7,'van'),('c',2,'van'),('s',7,'van')),ice='FF9CC4',seed=3);cake(s,(0,1.22,-.5),r=.95,body=(('s',7,'van'),('c',2,'van'),('s',6,'van')),ice='FFF6EE',plate=False,seed=5);cake(s,(0,2.15,-.5),r=.58,body=(('s',6,'van'),('c',2,'van'),('s',4,'van')),ice='A9E6CB',plate=False,seed=7)
    for i in range(8):a=i/8*6.283;berry(s,(1.05*math.cos(a),1.16,-.5+1.05*math.sin(a)),1.2)
    for i in range(5):a=i/5*6.283+.3;candle(s,(.36*math.cos(a),2.9,-.5+.36*math.sin(a)),('7CC4F2','FFD23F','FF8AB4')[i%3],1.5)
    for (x,z,f,k) in((-2.9,.9,lambda g:cupcake(g,(0,0,0),'FF9CC0',1),2.0),(-1.9,1.5,lambda g:donut(g,(0,0,0),'8A5638',1),2.0),(1.9,1.45,lambda g:macarons(g,(0,0,0),1),2.0),(2.95,.8,lambda g:tart(g,(0,0,0),1),2.0),(0,1.85,lambda g:pudding(g,(0,0,0),1),1.9),(-3.3,-1.0,lambda g:donut(g,(0,0,0),'FF9CC0',1),1.9),(3.3,-1.1,lambda g:cupcake(g,(0,0,0),'A9E6CB',1),1.9)):put(s,f,(x,.06,z),k)
    for x,z,i,p,y in((-2.7,-1.9,0,0,.3),(2.7,-1.9,1,2,-.3),(-4.6,.3,2,1,.55),(4.6,.2,3,0,-.55),(0,-2.9,2,0,0)):cat(s,x,z,i,p,y,.05,2.6,hat=(1 if i==2 and x==0 else None))
    for i in range(9):put(s,lambda g:T.flowers(g,i=i),(q.uniform(-7,7),0,q.choice((3.2,4.2,-4.4))+q.uniform(-.5,.5)),1.3)
    tufts(s,q,150,(-9,9,-6,5.5));petals(s,q,90,(-7,7,.2,5.5,-5,5));s.render(bg=b,ext=12,cen=(0,2,-2),**DAY);save(s.img,'picnic')
def showcase():
    s=Scene((0,3.3,8.4),0,-.02,40);w=tex(16,16,lambda x,y:rgb('F7B9CE')*(1.05 if x%8==0 else .97 if x%8==7 else 1));s.box(-6,-1,-1.5,6,8,-1.3,w,k=6)
    wd=tex(16,16,lambda x,y:rgb('C98A5A')*(.86 if y%5==4 else 1+.05*((x//5+y//5)%2)));F=[]
    Z=(0,0,0);A=[lambda g,c=c:cupcake(g,Z,c,1) for c in('FF9CC0','A9E6CB','8A5638')]+[lambda g,c=c:donut(g,Z,c,1) for c in('FF9CC0','8A5638','7CC4F2')]+[lambda g:macarons(g,Z,1),lambda g:pudding(g,Z,1),lambda g:sundae(g,Z,1),lambda g:tart(g,Z,1),lambda g:slicec(g,Z,1),lambda g:fishc(g,Z,1),lambda g:cloche(g,Z,1),lambda g:L.pretzel(g),lambda g:L.croissant(g),lambda g:L.pie(g),lambda g:L.lolly(g),lambda g:L.roll(g),lambda g:L.coffee(g),lambda g:L.macarons2(g)]
    order=[8,0,6,3,15,1, 12,14,4,10,18,17, 5,11,2,7,16,9];
    for r in range(3):
        y=4.5-r*1.72;s.box(-4.4,y-.16,-1.35,4.4,y,.55,wd,k=8);s.box(-4.4,y-.30,.50,4.4,y+.02,.60,flat('FFF1DC'));n=6
        for i in range(12):s.poly([(-4.4+i*.733,y-.05,.62),(-4.4+(i+1)*.733,y-.05,.62),(-4.4+(i+.5)*.733,y-.40,.62)],[(0,0)]*3,flat('F2668E' if i%2 else 'FFFFFF'),(0,0,1),two=True)
        for i in range(n):put(s,A[order[r*6+i]],(-3.55+i*1.42,y,-.35),2.0,rx(.12))
    for sg in(-1,1):s.box(sg*4.4-.14,-.6,-1.35,sg*4.4+.14,6.3,.62,wd,k=8)
    s.box(-4.7,6.05,-1.35,4.7,6.45,.75,flat('FF8FB4'))
    for i in range(14):s.ball(.09,flat(('FFE27A','FF8AB4','8CE0F2')[i%3]),n=6,m=4,o=(-4.3+i*.66,5.95,.72),emi=1.35,cast=False)
    s.box(-6,-1.0,-.2,6,.35,1.6,wd,k=6);cat(s,-3.3,1.9,2,1,.35,-1.5,2.7);cat(s,3.4,1.9,0,2,-.35,-1.5,2.7);s.lamps=[(x,y,1.4,(.34,.28,.18),2.6) for x in(-3,0,3) for y in(5.2,3.4,1.7)];s.render(bg=grad(['FFD8E4','FFD8E4'],160),ext=9,cen=(0,3,0),bloom=.7,**DUSK);save(s.img,'showcase')
def beach():
    s=Scene((0,3.0,9.6),0,-.165,44);q=random.Random(3);ground(s,'F4DDA4',z0=-6,amts=(-8,6));b=grad(['6CB8F6','A4D8FC','FFE4D2'],150,'4CB4E0')
    for x,y,k in((60,44,15),(190,30,11),(300,56,13),(420,36,16)):T.puffcloud(b,x,y,k)
    T.ridge(b[:150],152,26,'9CC8E0',6)
    for i in range(30):y=152+int((i/30)**1.6*170);b[y:y+1+i//12,:]=b[y:y+1+i//12,:]*.86+30
    wt=tex(16,16,lambda x,y:rgb('5CC0E6')*(1.10 if (y+x//4)%7==0 else 1))
    s.poly([(-40,-.02,-60),(40,-.02,-60),(40,-.02,-5.2),(-40,-.02,-5.2)],[(0,0),(320,0),(320,220),(0,220)],wt,(0,1,0))
    for i in range(40):x=-20+i;s.poly([(x,.01,-5.4),(x+1,.01,-5.4),(x+1,.01,-4.8+.25*math.sin(i*1.3)),(x,.01,-4.8+.25*math.sin(i*1.3-1.3))],[(0,0)]*4,flat('F4FCFF'),(0,1,0))
    put(s,lambda g:T.lighthouse(g,1.),(6.2,-.2,-10),.95);[put(s,lambda g,c=c:T.boat(g,1.,c),(x,-.1,z),k,ry(a)) for x,z,c,k,a in((-5.5,-14,'FF7AB8',1.3,.9),(-.5,-19,'FFC94A',1.3,-.7),(1.8,-10,'5AB4F2',1.0,1.2),(-10,-22,'8CD46A',1.5,.4))]
    for x,z,k,i in((-7.2,-1.5,1.35,1),(-9,1.5,1.4,2),(8.6,.3,1.35,4)):put(s,lambda g:T.palm(g,.22,i),(x,0,z),k)
    put(s,lambda g:T.umbrella(g,'FF7AB8'),(-3.6,0,.2),1.5);put(s,lambda g:T.umbrella(g,'5AB4F2'),(3.7,0,-.6),1.5,ry(2.9))
    for x,z,i,p,y,h in((-1.4,.8,0,0,.1,None),(1.1,1.4,1,1,-.2,None),(-3.0,2.2,2,2,.3,0),(3.4,2.3,3,0,-.35,None),(5.6,-1.6,2,1,-.4,None)):cat(s,x,z,i,p,y,0,2.4,hat=h)
    def castle(g):
        c=speck('E8C078',[-10,8],2)
        for x,z,h in((-.7,-.5,1.0),(.7,-.5,1.0),(-.7,.5,.9),(.7,.5,.9),(0,0,1.5)):g.frus(.36,.30,0,h,c,c,n=10,o=(x,0,z));g.frus(.34,.03,h,h+.45,c,None,n=10,o=(x,0,z))
        g.box(-.7,0,-.4,.7,.6,.4,c);g.box(-.16,0,.35,.16,.4,.52,flat('8A6238'))
    put(s,castle,(0,0,-1.3),1.1)
    for i in range(16):x,z=q.uniform(-7,7),q.uniform(-3.5,4.2);put(s,lambda g:star3(g,(0,0,0),1.6,q.choice(('FF9A6E','FFD23F','FF8AB4')),M=np.eye(3)) if i%2 else g.ball(.14,flat(q.choice(('FFE4EC','FFFFFF','F2C8B0'))),n=7,m=4,y0=0,sy=.7),(x,-.12 if i%2 else 0,z),1.0,ry(i))
    for i in range(3):put(s,lambda g:g.ball(.42,tex(8,8,lambda x,y:rgb(('F2566B','FFFFFF','5AA6EE','FFD23F')[x//2])),n=12,m=8,k=8/2.6),((-.2,.42,3.0),(6.4,.42,1.9),(-5.2,.42,2.9))[i])
    s.render(bg=b,ext=14,cen=(0,1,-2),**DAY);save(s.img,'beach')
def balloons():
    s=Scene((0,6,12),0,.02,44);q=random.Random(8);b=grad(['5C9CF0','8CC4FA','FFD9C8','FFC49A'],236,'A8D088')
    for x,y,k in((60,60,18),(170,120,13),(300,44,15),(420,110,19),(240,180,12),(30,190,14),(400,200,13)):T.puffcloud(b,x,y,k)
    T.ridge(b[:236],236,64,'9CA8D8',3,'FFFFFF');T.ridge(b[:236],240,34,'86B8A0',8)
    for x,y,z,k,c,c2 in((-3.6,6.6,0,1.75,'F2566B','FFE9D8'),(3.4,7.4,-1,1.8,'FFC23A','FFF3C8'),(.1,4.9,1.5,1.55,'5AA6EE','E4F4FF'),(-7.4,8.8,-7,1.7,'8CD46A','F0FFE0'),(7.6,4.6,-4,1.6,'C08CF2','F4E8FF'),(-.4,10.6,-6,1.6,'FF8AB4','FFE4EE'),(-7.0,3.6,-4,1.35,'FF9A4A','FFF0D8'),(6.6,10.8,-9,1.5,'4CC8B8','E0FFF8'),(3.0,3.2,-6,1.1,'F2566B','FFFFFF'),(-3.2,2.9,-9,1.1,'FFD23F','FFFFFF')):
        put(s,lambda g:T.catballoon(g,1,c,c2),(x,y,z),k,ry(q.uniform(-.35,.35)))
        if k>1.5:cat(s,x,z,q.randrange(4),q.randrange(3),0,y-1.5*k,1.0*k*.62)
    s.poly([(-50,-3,-60),(50,-3,-60),(50,-3,4),(-50,-3,4)],[(0,0),(300,0),(300,200),(0,200)],speck('8CC870',[-10,8],3,p=.4),(0,1,0))
    for i in range(26):x,z=q.uniform(-16,16),q.uniform(-26,-5);(put(s,lambda g:T.house(g,q.choice(('FFF6EC','FFE4D0','E8F0FF')),q.choice(('F2705A','5AA6EE','8A64B8')),i),(x,-3,z),.9,ry(q.uniform(-.4,.4)+math.pi)) if i%3==0 else put(s,lambda g:T.tree(g,q.choice(('5AB860','6CC468','F2A0C0')),i),(x,-3,z),1.0))
    s.render(bg=b,ext=22,cen=(0,4,-6),**DAY);save(s.img,'balloons')
def village():
    s=Scene((0,4.6,11),0,-.27,44);q=random.Random(4);ground(s,'86C872',amts=(-10,8));b=grad(['78BCF4','B4E0FC','FFF0DC'],130,'9CCE8C')
    for x,y,k in((90,34,14),(240,22,12),(390,40,16)):T.puffcloud(b,x,y,k)
    T.ridge(b[:130],134,44,'A8CCE0',5,'FFFFFF');T.ridge(b[:130],134,24,'94C8A0',2)
    pv=tex(16,16,lambda x,y:rgb('E4CDA8')*(.86 if y%8==0 or (x+(y//8)*4)%8==0 else 1.03))
    s.poly([(-1.3,.02,-30),(1.3,.02,-30),(1.7,.02,9),(-1.7,.02,9)],[(0,0),(16,0),(16,220),(0,220)],pv,(0,1,0));s.disc(0,.03,-3.4,3.0,pv,n=24,k=6)
    for x,z,c,r,a,i in((-5.6,-4.6,'FFF6EC','F2705A',.45,1),(5.6,-4.8,'FFE4C8','5E86C8',-.45,2),(-5.2,-10.4,'E8F0FF','8A64B8',.35,3),(5.0,-10.8,'FFF0E4','4E9E90',-.35,4),(-9.6,-8,'FFE8EC','C2587E',.5,5),(9.8,-8,'F4F0E0','D98A4A',-.5,6),(0,-15,'FFF6EC','F2566B',0,7)):put(s,lambda g:T.house(g,c,r,i),(x,0,z),1.35,ry(math.pi+a))
    def fountain(g):
        st=speck('D8D2E4',[-10,8],2);g.frus(1.5,1.6,0,.5,st,None,n=16);g.frus(1.34,1.34,0,.42,flat('5CC4EE'),flat('7CD6F6'),n=16);g.frus(.22,.16,0,1.5,st,None,n=10);g.frus(.2,.8,1.4,1.62,st,flat('7CD6F6'),n=14)
        for i in range(10):t=i/10*6.283;[g.box(.35*j*math.cos(t)*.62-.03,1.9-.10*j*j-.03,.35*j*math.sin(t)*.62-.03,.35*j*math.cos(t)*.62+.03,1.9-.10*j*j+.04,.35*j*math.sin(t)*.62+.03,flat('E4FAFF'),emi=1.05,cast=False) for j in range(1,5)]
    put(s,fountain,(0,0,-3.4),1.15)
    for i,(x,z) in enumerate(((-8.4,-2.4),(8.4,-2.6),(-3.0,-7.4),(3.0,-7.6),(-12,-5),(12,-5),(-7.4,-13),(7.4,-13),(-2.6,-13),(2.8,-13))):put(s,lambda g:T.tree(g,('5AB860','6CC468','F2A0C0','FFB45A')[i%4],i),(x,0,z),1.4)
    for i,(x,z) in enumerate(((-3.6,.6),(3.8,.4),(-6.6,1.8),(6.8,1.6),(-2.7,-6),(2.8,-6))):put(s,lambda g:T.bush(g,'5CBA62',i,1.,q.choice(('FF9AC0','FFE27A','FFFFFF'))),(x,0,z),1.1)
    for i in range(16):put(s,lambda g:T.flowers(g,i=i),(q.uniform(2.2,8)*q.choice((-1,1)),0,q.uniform(-2,5)),1.3)
    for x,z,i,p,y in((-2.1,1.2,0,0,.2),(2.2,1.6,1,2,-.2),(-.1,2.9,3,1,.05),(-4.8,3.0,2,2,.4),(4.9,3.2,0,1,-.4),(3.1,-3.2,2,0,-.5),(-3.2,-3.0,1,0,.5)):cat(s,x,z,i,p,y,0,2.2)
    for x in(-2.6,2.6):put(s,T.lampost,(x,0,-.8),1.1,ry(math.pi/2*(1 if x<0 else -1)))
    tufts(s,q,160,(-10,10,-8,6));s.render(bg=b,ext=16,cen=(0,1,-4),**DAY);save(s.img,'village')
def winter():
    s=Scene((0,4.2,10.6),0,-.245,44);q=random.Random(6);ground(s,'E8F2FF',amts=(-6,4));b=grad(['1C1C54','3A2E7C','7A4C9C','F09CB0'],138,'C8D4F0');T.stars(b[:100],130,4)
    for i in range(5):                                                                                                # сияние
        x=np.arange(W);y=(26+i*9+9*np.sin(x/38+i*.8)).astype(int)
        for d in range(16):b[np.clip(y+d,0,137),x]=b[np.clip(y+d,0,137),x]*(1-.10*(1-d/16))+rgb(('6CF2C0','7CD8F2')[i%2])*.10*(1-d/16)
    T.ridge(b[:138],140,46,'8C90C8',5,'F4F8FF');T.ridge(b[:138],142,24,'B4BCE4',2)
    for x,z,c,r,a,i in((-5.4,-4.4,'FFE8D8','F4F8FF',.42,1),(5.5,-4.6,'F2D0D8','F4F8FF',-.42,2),(-5.0,-10,'E4E0F8','F4F8FF',.3,3),(4.9,-10.4,'FFE4C8','F4F8FF',-.3,4),(-10,-8,'F4DCC8','F4F8FF',.5,5),(10,-8,'E0ECF8','F4F8FF',-.5,6)):put(s,lambda g:T.house(g,c,r,i),(x,0,z),1.35,ry(math.pi+a))
    spruce(s,0,-4.6,2.5,3);[spruce(s,x,z,k,i,lights=i%2==0) for i,(x,z,k) in enumerate(((-8.2,-1.8,1.5),(8.4,-2,1.5),(-2.8,-9.5,1.7),(2.9,-9.7,1.7),(-12,-4.5,1.8),(12,-4.5,1.8),(-7.6,-13,2),(7.6,-13,2),(0,-15,2.2)))]
    snowman(s,-3.2,-.6,1.35,.3);snowman(s,6.4,1.6,1.15,-.5,'5A9CF2')
    for i,(x,z,k) in enumerate(((-1.3,-2.6,.75),(-.5,-1.9,.55),(.6,-2.3,.7),(1.5,-2.9,.6),(1.2,-1.6,.45),(-2.0,-3.4,.6),(5.0,2.6,.5),(-5.8,1.9,.6))):gift(s,x,0,z,k,('F2566B','5AA6EE','8CD46A','C08CF2','FFB03A')[i%5],'FFF6D8',ry(i*.7))
    for x,z,i,p,y,h in((-1.7,1.2,0,0,.15,3),(1.8,.8,1,1,-.2,0),(.1,2.6,2,2,0,3),(3.7,.2,3,0,-.35,3),(-4.6,2.6,1,2,.35,None)):cat(s,x,z,i,p,y,0,2.3,hat=h)
    for x,z in((-3.6,-3.0),(3.6,-3.0),(-6.4,.8),(6.9,-.4)):lamp(s,x,z)
    for _ in range(26):
        x,z=q.uniform(-10,10),q.uniform(-8,5)
        if abs(x)>2.4:s.ball(q.uniform(.2,.55),SNOW,n=9,m=5,sy=.5,y0=0,o=(x,-.02,z))
    for _ in range(170):x,y,z=q.uniform(-8,8),q.uniform(.2,7.5),q.uniform(-8,6);k=q.uniform(.02,.045);s.box(x-k,y-k,z-k,x+k,y+k,z+k,flat('FFFFFF'),emi=1.0,cast=False)
    s.lamps=[(-3.6,1.7,-3,(.6,.46,.26),3.6),(3.6,1.7,-3,(.6,.46,.26),3.6),(0,2,-3,(.4,.34,.3),3.4),(-6.4,1.7,.8,(.5,.4,.24),3.4),(6.9,1.7,-.4,(.5,.4,.24),3.4)];s.render(bg=b,ext=15,cen=(0,1,-3),bloom=.7,**NIGHT);save(s.img,'winter')
def crop_sky(k,oy=0):
    b=np.clip(K.SKY[k](),0,255);y0=K.HZ-150+oy;return b[y0:y0+H,(K.SW-W)//2:(K.SW-W)//2+W].copy()
def moon():
    s=Scene((0,3.0,9.4),0,-.12,44);q=random.Random(9);b=crop_sky('space',-10);t=speck('B8A8CC',[-14,10],4,p=.45)
    P=[(9.5*math.cos(-i/22*6.283)*(1+.05*math.sin(i*2.3)),6.4*math.sin(-i/22*6.283)*(1+.05*math.cos(i*1.7))-1.0) for i in range(22)];s.prism(P,-1.6,0,t,t,pts1=P,k=6)
    for x,z,r in((-4.6,1.2,1.0),(3.0,2.4,.8),(5.6,-1.4,1.1),(-1.8,-3.4,1.2),(.5,.6,.55)):s.disc(x,.01,z,r,flat('9484B0'),n=16);s.disc(x+.08,.015,z+.06,r*.78,flat('A294BC'),n=16)
    put(s,lambda g:flag(g,0,0,0),(-2.6,0,-1.6),1.1);ufo(s,4.6,4.6,-4,1.25);sat(s,-6.6,4.6,-6,1.3,.5);[K.rock(s,x,y,z,r,sd,c) for x,y,z,r,sd,c in((-7.6,.5,-2.6,1.3,5,'9A829A'),(7.6,.3,-1.0,1.0,8,'A08AA0'),(8.4,3.2,-9,1.3,13,'7C7296'),(-9.4,2.2,-10,1.5,17,'9A829A'),(1.0,6.2,-12,1.0,19,'A08AA0'))]
    def rocket(g):
        for i in range(6):A=[.70,.95,1.0,.95,.78,.5,.05];g.frus(A[i],A[i+1],.5+i*.62,.5+(i+1)*.62,flat('F4F6FC' if i<4 else 'F2566B'),None,n=14)
        for a in range(3):t=a*2.09+.5;g.box(-.09,.1,.7,.09,1.5,1.5,flat('F2566B'),M=ry(t))
        for y in(1.9,2.9):g.frus(.34,.34,0,.08,flat('5A6A9C'),flat('8CE0F2'),n=12,M=rx(math.pi/2),o=(0,y,.98))
        g.frus(.5,.62,.1,.5,flat('6A7096'),None,n=12)
    put(s,rocket,(1.7,0,-3.0),1.15)
    for x,z,i,p,y in((-1.0,1.2,0,0,.1),(2.4,.6,1,2,-.25),(-3.7,-.6,2,1,.3),(4.6,1.6,3,0,-.35),(.8,3.0,2,2,0)):
        yy=.0;cat(s,x,z,i,p,y,yy,2.3,hide=('cap',));k=2.3/1.6
        for f in(K.helmet,K.tanks):
            g=C.new();f(g)
            for Pp,UV,ti,n,e,al,two,cast in g.polys:
                R=ry(math.pi+y);n=R@n;o=V3(x,yy,z)+(V3(0,20.5*2.3/32,0) if f is K.helmet else V3(0,-.05,0));s.poly((Pp*k*(1 if f is K.helmet else .8)*np.array([1,1,-1] if f is K.helmet else [.8,1,1]))@R.T+o,UV,g.tx[ti],n,e,al,two,cast)
    for _ in range(50):x,y,z=q.uniform(-9,9),q.uniform(.5,8),q.uniform(-10,3);k=q.uniform(.02,.05);s.box(x-k,y-k,z-k,x+k,y+k,z+k,flat(q.choice(('FFFFFF','FFE27A','BFE8FF'))),emi=1.2,cast=False)
    s.render(bg=b,ext=13,cen=(0,1,-1),bloom=.6,sun=(-.5,1,.5),suncol=(.56,.52,.50),up=(.58,.58,.78),dn=(.42,.38,.62),ao=.5,aor=.4);save(s.img,'moon')
def reef():
    s=Scene((0,2.9,9.0),0,-.11,44);q=random.Random(12);b=crop_sky('sea',-20);wv=tex(16,16,lambda x,y:rgb('EBCF96')*(.92 if (y+[0,0,1,1,2,2,1,1][x%8])%8==0 else 1))
    s.poly([(-20,0,-24),(20,0,-24),(20,0,9),(-20,0,9)],[(0,0),(240,0),(240,200),(0,200)],wv,(0,1,0))
    shell(s,-1,-4.6,1.15,'FFB8CE','FF9ABC');barrel(s,1,-5.2,1.1,'C98A5A');shell(s,1,-13,1.1,'A8D8F2','8CC4EA');barrel(s,-1,-13,1.1,'B0789C')
    for i,(x,z,k,c) in enumerate(((-3.0,-2.8,1.3,'FF6E8C'),(3.2,-2.4,1.3,'FFB03A'),(-7.4,.6,1.5,'E86AD0'),(7.4,.4,1.5,'FF7A5A'),(0,-8.5,1.6,'FF9A4A'),(-1.6,-11,1.5,'E86AD0'),(2.0,-12,1.6,'FF6E8C'))):coral(s,x,z,k,c,i+3)
    for i in range(16):sg=q.choice((-1,1));kelp(s,sg*q.uniform(2.6,9.5),q.uniform(-10,1.4),q.uniform(1.6,3.8),q.choice(('3FA876','2E8C70','68C06A')),i+4)
    for x,y,z,k,c in((-4.6,4.6,-2,1.25,'FF7AD0'),(4.8,4.9,-2.5,1.3,'7CF2EE'),(.6,6.0,-6,1.4,'B79CFF'),(-1.8,3.9,-4,.9,'FFE27A'),(7.6,3.2,-1,.95,'FF8AC0'),(-7.8,3.4,-3,1.0,'7CF2EE')):jelly(s,x,y,z,k,c)
    for i in range(18):x,y,z=q.uniform(-7,7),q.uniform(1.4,6),q.uniform(-7,2.2);c,d=q.choice((('FFD23F','F29A1F'),('FF8A5C','E0603C'),('5AB4F2','3A84D0'),('FF8AC0','D85A94')));PIN.fish3(s,x,y,z,q.choice((0,math.pi))+q.uniform(-.4,.4),q.uniform(1.1,2.2),c,d)
    put(s,lambda g:K.chest(g,0,0,1.0),(1.7,0,-.6),1.5,ry(-.3))
    for x,z,i,p,y in((-1.4,.9,0,0,.15),(3.8,1.3,1,1,-.3),(-4.2,1.5,2,2,.35)):cat(s,x,z,i,p,y,0,2.4,hide=('cap',));g=C.new();K.bubble(g);[s.poly(Pp*2.05+V3(x,1.62,z),UV,g.tx[ti],n,e,al,two,cast) for Pp,UV,ti,n,e,al,two,cast in g.polys]
    for _ in range(80):x,y,z=q.uniform(-8,8),q.uniform(.3,7.5),q.uniform(-7,4);s.ball(q.uniform(.04,.10),flat('E8FCFF'),n=7,m=4,o=(x,y,z),emi=1.1,a=.7,cast=False)
    for i in range(12):put(s,lambda g:star3(g,(0,0,0),1.7,q.choice(('FF9A6E','FFD23F','FF8AB4')),M=np.eye(3)),(q.uniform(-7,7),-.13,q.uniform(0,4)),1,ry(i))
    s.render(bg=b,ext=14,cen=(0,1.5,-3),bloom=.6,sun=(-.2,1,.4),suncol=(.44,.52,.46),up=(.60,.72,.78),dn=(.46,.52,.60),ao=.45,aor=.45);save(s.img,'reef')
# ---- вещи мода: рисуем их настоящие модели
def model(mod,name,tint=None):
    base=G+('../../src/main/resources/assets/retrotech/' if mod=='retrotech' else f'../../{mod}/src/main/resources/assets/{mod}/');m=json.load(open(f'{base}models/block/{name}.json'))
    while 'elements' not in m and 'parent' in m and not m['parent'].startswith('minecraft'):p=json.load(open(f"{base}models/{m['parent'].split(':')[-1]}.json"));p.setdefault('textures',{}).update(m.get('textures',{}));m=p
    tx={}
    def get(r):
        while r.startswith('#'):r=m['textures'][r[1:]]
        if r not in tx:tx[r]=img2tex(Image.open(f"{base}textures/{r.split(':')[-1]}.png"))
        return tx[r]
    N_={'west':(-1,0,0),'east':(1,0,0),'down':(0,-1,0),'up':(0,1,0),'north':(0,0,-1),'south':(0,0,1)}
    def draw(s):
        for e in m.get('elements',()):
            (a,b,c),(d,f,g)=e['from'],e['to'];Rm=np.eye(3);o=V3(0,0,0)
            if e.get('rotation'):r=e['rotation'];Rm={'x':rx,'y':ry,'z':rz}[r['axis']](math.radians(r['angle']));o=V3(*r['origin'])
            V={'north':[(d,f,a and c or c),(a,f,c),(a,b,c),(d,b,c)],'south':[(a,f,g),(d,f,g),(d,b,g),(a,b,g)],'west':[(a,f,c),(a,f,g),(a,b,g),(a,b,c)],'east':[(d,f,g),(d,f,c),(d,b,c),(d,b,g)],'up':[(a,f,c),(d,f,c),(d,f,g),(a,f,g)],'down':[(a,b,g),(d,b,g),(d,b,c),(a,b,c)]}
            for k,fc in e['faces'].items():
                t=get(fc['texture']);h,w=t.shape[:2];u0,v0,u1,v1=fc.get('uv') or (0,0,16,16);ez=1e-3;uv=[(u0,v0),(u1,v0),(u1,v1),(u0,v1)];r=fc.get('rotation',0)//90;uv=uv[-r:]+uv[:-r] if r else uv
                P=np.array(V[k],float);P=(P-o)@Rm.T+o;s.poly((P-V3(8,0,8))/16,[(u/16*w,v/16*h) for u,v in uv],t,Rm@V3(*N_[k]))
    return draw
def screen(c,kind):
    p=Px(18,14,c)
    if kind==0:p.r(3,4,3,4,'2A2040').r(12,4,3,4,'2A2040').r(3,4,1,1,'FFFFFF').r(12,4,1,1,'FFFFFF').r(7,9,1,1,'2A2040').r(8,10,2,1,'2A2040').r(10,9,1,1,'2A2040').r(1,8,2,1,'FF8FA8').r(15,8,2,1,'FF8FA8')
    elif kind==1:[p.r(2+i*3,11-h,2,h,q) for i,(h,q) in enumerate(((3,'FF5A6E'),(6,'FFC93C'),(4,'5AD07A'),(8,'4AB0FF'),(5,'C08CF2')))]
    elif kind==2:p.r(2,3,9,1,'FFFFFF').r(2,5,12,1,'FFFFFF').r(2,7,7,1,'FFFFFF').r(2,9,10,1,'FFFFFF').r(2,11,2,1,'FFE27A')
    else:p.r(6,2,6,1,'FFFFFF').r(5,3,8,6,'FFFFFF').r(6,9,6,1,'FFFFFF').r(8,4,1,4,c).r(9,5,1,2,c).r(10,6,1,1,c)
    return p.t()
def desk():
    s=Scene((0,3.5,8.4),0,-.10,42);q=random.Random(2);w=tex(16,16,lambda x,y:rgb('C6B4E8')*(1.05 if x%8==0 else .97 if x%8==7 else 1));s.box(-9,-2,-2.4,9,9,-2.2,w,k=5)
    wd=tex(16,16,lambda x,y:rgb('D8A06A')*(.86 if y%5==4 else 1+.05*((x//5+y//5)%2)))
    for y in(0,3.15):s.box(-7.5,y-.22,-2.2,7.5,y,.8,wd,k=7);s.box(-7.5,y-.26,.74,7.5,y+.02,.84,flat('F0C48C'))
    A=('cream','sky','sakura','honey')
    def comp(x,y,i,k,a):
        d=model('retrotech','computer_'+A[i%4]);M=ry(math.pi+a);put(s,d,(x,y,-.55),k,M)
        t=screen(('4A7CF0','2A9C6A','3A2A6C','E0507C')[i%4],i%4);h,w_=t.shape[:2];P=[(-4.4,11.9,-3.02),(4.4,11.9,-3.02),(4.4,6.1,-3.02),(-4.4,6.1,-3.02)];s.poly((np.array(P)/16*k)@M.T+V3(x,y,-.55),[(w_,0),(0,0),(0,h),(w_,h)],t,M@V3(0,0,-1),emi=1.05,two=True,cast=False)
    for i,x in enumerate((-4.3,0,4.3)):comp(x,0,i,2.9,(.18,0,-.18)[i])
    for i,x in enumerate((-2.35,2.35)):comp(x,3.15,i+3 if i==0 else 0,2.9,(.1,-.1)[i])
    cat(s,-5.2,-.5,0,1,.3,3.15,2.2);cat(s,5.2,-.5,3,2,-.3,3.15,2.2);cat(s,0,-.7,2,0,0,3.15,2.3)
    cat(s,-2.2,.1,1,3,.25,0,1.9);cat(s,2.2,.15,0,0,-.2,0,1.9)
    for x,y,f,k in((-6.4,0,lambda g:L.coffee(g),2.2),(6.5,0,lambda g:cupcake(g,(0,0,0),'FF9CC0',1),2.0),(-3.9,3.15,lambda g:donut(g,(0,0,0),'FF9CC0',1),1.6),(3.8,3.15,lambda g:L.goldfish(g),1.8)):put(s,f,(x,y,.1),k,rx(.15))
    for i in range(26):s.ball(.085,flat(('FFE27A','FF8AB4','8CE0F2','A8F0A0')[i%4]),n=6,m=4,o=(-7.3+i*.585,6.6-.35*abs(math.sin(i*.42)),-1.7),emi=1.35,cast=False)
    for i,(x,c) in enumerate(((-6.6,'F2566B'),(-6.2,'5AA6EE'),(-5.8,'8CD46A'),(6.0,'C08CF2'),(6.4,'FFB03A'),(6.8,'4CC8B8'))):s.box(x-.17,3.15 if abs(x)>5.9 else 3.15,-1.8,x+.17,3.15+1.1+.15*(i%3),-1.0,flat(c))
    s.lamps=[(x,y,1.2,(.26,.22,.20),3.4) for x in(-4,0,4) for y in(1.4,4.6)];s.render(bg=grad(['B8A4E0','B8A4E0'],160),ext=10,cen=(0,3,0),bloom=.6,**DUSK);save(s.img,'desk')
def vending():
    s=Scene((0,3.0,9.6),0,-.075,44);q=random.Random(7);b=crop_sky('neon',10);pv=tex(16,16,lambda x,y:rgb('4A4470')*(.84 if y%8==0 or (x+(y//8)*4)%8==0 else 1.04))
    s.poly([(-14,0,-9),(14,0,-9),(14,0,8),(-14,0,8)],[(0,0),(224,0),(224,136),(0,136)],pv,(0,1,0));wl=tex(16,16,lambda x,y:rgb('6A5490')*(.82 if y%4==3 or (x+(y//4%2)*4)%8==7 else 1));s.box(-14,0,-2.2,14,5.2,-2,wl,k=6);s.box(-14,5.1,-2.4,14,5.4,-1.7,flat('8A74B4'))
    names=('atm_cream','vending_sakura','vending_sky','vending_honey','atm_sakura');k=1.75
    for i,n in enumerate(names):
        x=(-5.3,-3.0,0,3.0,5.3)[i]
        for h in('lower','upper'):
            try:d=model('cash',f'{n}_{h}')
            except FileNotFoundError as e:print('нет',e);continue
            put(s,d,(x,(0 if h=='lower' else k*1.15),-.95),(k*1.15,)*3,ry(math.pi))
        s.lamps.append((x,2.4,.6,(.42,.34,.40),2.8))
    for x,z,i,p,y in((-3.4,1.4,0,2,.15),(-.6,2.0,1,0,.05),(1.9,1.3,2,1,-.15),(4.6,1.9,3,2,-.3),(-5.6,2.4,2,0,.35)):cat(s,x,z,i,p,y,0,2.1)
    for i in range(24):s.ball(.085,flat(('FFE27A','FF8AB4','8CE0F2','A8F0A0')[i%4]),n=6,m=4,o=(-7.2+i*.63,4.95-.42*abs(math.sin(i*.45)),-1.4),emi=1.4,cast=False)
    for sg in(-1,1):sakura(s,sg*8.4,-.4,1.35,'FF8AC0')
    petals(s,q,70,(-7,7,.2,5.5,-1.5,4));s.render(bg=b,ext=11,cen=(0,2,0),bloom=.75,**NIGHT);save(s.img,'vending')
def discs():
    s=Scene((0,3.5,8.2),0,-.08,42);w=tex(16,16,lambda x,y:rgb('8CD0D8')*(1.05 if x%8==0 else .97 if x%8==7 else 1));s.box(-9,-2,-2.0,9,9,-1.8,w,k=5)
    wd=tex(16,16,lambda x,y:rgb('E8B47A')*(.86 if y%5==4 else 1+.05*((x//5+y//5)%2)));I=['cakes','race','tower','pinball','courier','bombers','lids','granny']
    base=G+'../../src/games/resources/assets/retrotech_games/'
    def disc(n):
        m=json.load(open(f'{base}models/item/disc_{n}.json'));t=img2tex(Image.open(f'{base}textures/item/disc_{n}.png'))
        def draw(g):
            for e in m['elements']:
                (a,b,c),(d,f,h)=e['from'],e['to'];V={'north':[(d,f,c),(a,f,c),(a,b,c),(d,b,c)],'south':[(a,f,h),(d,f,h),(d,b,h),(a,b,h)],'west':[(a,f,c),(a,f,h),(a,b,h),(a,b,c)],'east':[(d,f,h),(d,f,c),(d,b,c),(d,b,h)],'up':[(a,f,c),(d,f,c),(d,f,h),(a,f,h)],'down':[(a,b,h),(d,b,h),(d,b,c),(a,b,c)]};nn={'west':(-1,0,0),'east':(1,0,0),'down':(0,-1,0),'up':(0,1,0),'north':(0,0,-1),'south':(0,0,1)}
                for k,fc in e['faces'].items():u0,v0,u1,v1=fc['uv'];z=1e-3;g.poly((np.array(V[k],float)-V3(8,1,8))/16,[(u0*4+z,v0*4+z),(u1*4-z,v0*4+z),(u1*4-z,v1*4-z),(u0*4+z,v1*4-z)],t,nn[k])
        return draw
    for r,y in enumerate((3.35,.35)):
        s.box(-7.5,y-.24,-1.9,7.5,y,.9,wd,k=7);s.box(-7.5,y-.28,.84,7.5,y+.02,.94,flat('FFF0D8'))
        for i in range(4):put(s,disc(I[r*4+i]),(-4.35+i*2.9,y+.02,-.9),2.75,rx(-.13)@ry((.12,-.08,.10,-.12)[(i+r)%4]))
    for x,y,i,p,a in((-2.9,3.35,0,1,.2),(2.9,3.35,1,2,-.2),(0,.35,2,0,0),(-5.7,.35,3,2,.3),(5.7,.35,0,1,-.3)):cat(s,x,.15,i,p,a,y,1.75)
    for x in(-5.75,5.75):put(s,lambda g:cupcake(g,(0,0,0),'FF9CC0',1) if x<0 else L.coffee(g),(x,3.35,0),1.9)
    for i in range(24):s.ball(.085,flat(('FFE27A','FF8AB4','FFFFFF','A8F0A0')[i%4]),n=6,m=4,o=(-7.0+i*.6,6.75-.3*abs(math.sin(i*.45)),-1.4),emi=1.35,cast=False)
    s.lamps=[(x,y,1.4,(.24,.22,.18),3.2) for x in(-4,0,4) for y in(1.6,4.8)];s.render(bg=grad(['8CD0D8','8CD0D8'],160),ext=10,cen=(0,3,0),bloom=.6,**DAY);save(s.img,'discs')
def podium():
    s=Scene((0,3.6,9.4),0,-.15,44);q=random.Random(11);b=grad(['3A2A7C','6A3CB0','B45AC8','FF9ABC'],190,'4A3488')
    for i in range(9):                                                                                                # лучи прожекторов
        yy,xx=np.mgrid[0:H,0:W];a=(i-4)*.26;d=np.abs((xx-W/2)*math.cos(a)+(yy-210)*math.sin(a));m=(d<(210-yy)*.05+3)&(yy<210);b[m]=b[m]*.8+rgb(('FFE27A','FF9ACA','8CE0FF')[i%3])*.2
    fl=tex(16,16,lambda x,y:rgb('7A5CC8') if (x//8+y//8)%2 else rgb('8E70DC'));s.poly([(-14,0,-9),(14,0,-9),(14,0,8),(-14,0,8)],[(0,0),(112,0),(112,68),(0,68)],fl,(0,1,0))
    for x,h,c,n in((0,1.7,'FFC93C','1'),(-2.5,1.15,'C8D0E4','2'),(2.5,.8,'E0965A','3')):
        s.box(x-1.2,0,-1.9,x+1.2,h,.2,flat(c),top=flat(rgb(c)*1.12));K.front(s,x-.42,x+.42,h/2-.36,h/2+.40,.215,T.sign(n,'FFFFFF',c,pad=1) if False else img2tex(r3.tmask(n,'p8').convert('RGBA')) if False else T.sign(n,'FFFFFF',c,pad=1))
    for x,h,i,k,p in((0,1.7,0,2.7,0),(-2.5,1.15,1,2.4,1),(2.5,.8,2,2.4,2)):cat(s,x,-.8,i,p,0,h,k,hat=None)
    def cup(g):
        c=flat('FFD23F');d=flat('E0A01E');g.frus(.34,.42,0,.18,flat('6A4A8C'),flat('7A5A9C'),n=12);g.frus(.08,.08,.18,.42,d,None,n=8);g.frus(.12,.40,.42,.95,c,d,n=14)
        for sg in(-1,1):g.rod((sg*.36,.85,0),(sg*.58,.80,0),.04,c);g.rod((sg*.58,.80,0),(sg*.50,.56,0),.04,c);g.rod((sg*.50,.56,0),(sg*.24,.56,0),.04,c)
    for x,z,k in((-4.6,-.6,1.7),(4.6,-.6,1.7),(0,1.6,1.3)):put(s,cup,(x,0,z),k)
    for x,z,i,p,a in((-4.0,1.9,3,0,.35),(4.0,1.9,1,1,-.35),(-1.8,2.6,2,2,.2),(1.9,2.7,0,0,-.2),(-6.4,.6,0,1,.5),(6.4,.6,3,2,-.5)):cat(s,x,z,i,p,a,0,2.1)
    for i,(x,y,z,c,c2) in enumerate(((-5.4,5.0,-3,'FF8AB4','FFE4EE'),(5.4,5.2,-3,'5AA6EE','E4F4FF'),(-2.9,6.3,-5,'FFC23A','FFF3C8'),(3.0,6.5,-5,'8CD46A','F0FFE0'))):put(s,lambda g:T.catballoon(g,1,c,c2),(x,y,z),.85,ry((-1)**i*.2))
    for sg in(-1,1):s.box(sg*7.4-.5,0,-3.4,sg*7.4+.5,8,-2.6,flat('D83A6A'));[s.box(sg*7.4-.5+j*.25,0,-2.6,sg*7.4-.5+j*.25+.12,8,-2.5,flat('F2668E')) for j in range(4)]
    for i in range(16):s.poly([(-7.4+i*.925,8.0,-2.4),(-7.4+(i+1)*.925,8.0,-2.4),(-7.4+(i+.5)*.925,7.0,-2.4)],[(0,0)]*3,flat('F2668E' if i%2 else 'FFD23F'),(0,0,1),two=True)
    for _ in range(230):x,y,z=q.uniform(-7,7),q.uniform(.1,7.6),q.uniform(-4,4.5);k=q.uniform(.035,.07);s.box(-k,-.01,-k*.7,k,.01,k*.7,flat(q.choice(('FF5A6E','FFC93C','5AD07A','4AB0FF','C08CF2','FFFFFF'))),M=rx(q.uniform(0,3))@rz(q.uniform(0,3)),o=(x,y,z),cast=False,emi=1.0)
    s.lamps=[(0,4.2,1.5,(.6,.5,.34),4.5),(-4.4,3,2,(.4,.26,.4),3.6),(4.4,3,2,(.26,.36,.5),3.6)];s.render(bg=b,ext=12,cen=(0,2,-1),bloom=.6,sun=(-.4,1,.6),suncol=(.42,.38,.36),up=(.60,.54,.76),dn=(.50,.42,.62),ao=.5,aor=.45);save(s.img,'podium')
# ================================================================ кадры из игр
def frames(only):
    if 'factory' in only:save(stage(.56,'ru'),'factory')
    if 'cafe' in only:save(lids(.62),'cafe')
    if 'granny' in only:save(granny(.58),'granny')
    for m,nm,kw in(('city','street',dict(k=.70,x0=-.9,fx=1.6,things=(('car',1,-9),('low',0,-14)))),('neon','neon',dict(k=.70,x0=-.6,fx=2.0,things=(('block',1,-7),('long',-1,-14)))),('space','starway',dict(k=.70,x0=.2,fx=-2.2,things=(('low',1,-8),('block',-1,-13)))),('sea','seaway',dict(k=.70,x0=.6,fx=-2.0,things=(('block',-1,-7),('low',1,-13))))):
        if nm in only:save(courier(m,**kw),nm)
def arena(m,nm,k=.66):
    s=Q.nw();s.f*=k;getattr(Q,'arena_'+m)(s);r=random.Random(12);T_=rx(-.52);TH={'garden':0,'ice':0,'neon':0,'orbit':0,'bakery':0}
    def pt(q,o=(0,0,0),M=np.eye(3),m_=1):Q.put(s,q,o,M,m_)
    for y in range(9):
        for x in range(11):
            if y%2 and x%2 or min(x,10-x)+min(y,8-y)<=1 or r.random()<.52:continue
            q=Q.nw();Q.crate(q,m,(x+y)%2);pt(q,(x-5,0,y-4))
    up={'arm_l':(-2.75,0,.12),'arm_r':(-2.75,0,-.12)};run=lambda k:{'leg_l':(.8*k,0,0),'leg_r':(-.8*k,0,0),'arm_l':(-.8*k,0,0),'arm_r':(.8*k,0,0)}
    for i,(x,z,yaw,rot,h) in enumerate(((-3,2,.5,run(1),r.randrange(9)),(3,-2,.1,up,0),(4,2,-.5,run(-1),r.randrange(9)),(-3,-2,.35,{'arm_l':(-2.6,0,.5)},r.randrange(9)))):
        q=Q.nw();Q.disc(q,i);pt(q,(x,0,z));s.cat((x,0,z),scale=2.05/32,yaw=math.pi+yaw,T=catT(COAT[i],KIND[i%3]),hide=('lids','parcel','scooter','cap'),rot=rot,M0=T_);H_=T_@ry(math.pi+yaw);hq=Q.nw();Q.hat(hq,h);pt(hq,tuple(V3(x,0,z)+H_@V3(0,26,.5)*2.05/32),H_@ry(math.pi),2.05/32)
    for x,z,i in((-1,2,0),(5,0,1),(1,-2,2)):q=Q.nw();Q.bomb(q,Q.SEATC[i]);pt(q,(x,0,z),T_,1.1)
    bg=None
    if m=='orbit':bg=Q.sky_orbit(W,H);bg=np.asarray(bg)[:,:,:3].astype(float)
    kw={a:b for a,b in Q.BL[m].items() if a!='bounce'};s.render(bg=bg,ext=14,cen=(0,0,-1),sm=2000,bloom=.55,**kw);save(s.img,nm)
NEW=dict(picnic=picnic,showcase=showcase,beach=beach,balloons=balloons,village=village,winter=winter,moon=moon,reef=reef,desk=desk,vending=vending,discs=discs,podium=podium)
ARENA=dict(garden='garden',rink='ice',club='neon',orbit='orbit',bakery='bakery')
if __name__=='__main__':
    os.makedirs(OUT,exist_ok=True);A=sys.argv[1:];every=not A
    import traceback
    for n,f in NEW.items():
        if every or n in A:
            try:f()
            except Exception:traceback.print_exc()
    for n,m in ARENA.items():
        if every or n in A:
            try:arena(m,n)
            except Exception:traceback.print_exc()
    fr=['factory','cafe','granny','street','neon','starway','seaway'];
    try:frames(fr if every else A)
    except Exception:traceback.print_exc()
