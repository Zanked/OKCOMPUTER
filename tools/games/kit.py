from r3 import *
CATS={n:catT(n) for n in('cream','ginger','grey','tuxedo')}
for _t in CATS.values():                                                    # улыбка вместо «домика»
    m=_t[49,29].copy()
    if m[1]>190:m[:3]=rgb('7E7A88')
    bg=_t[49,27].copy();bg2=_t[50,27].copy()
    _t[49,28]=m;_t[49,31]=m;_t[49,29]=bg;_t[49,30]=bg;_t[50,28]=bg2;_t[50,31]=bg2;_t[50,29]=m;_t[50,30]=m
def speck(c,amts,seed=1,n=16,p=.35):
    """ровный цвет с редкими крапинками"""
    r=np.random.RandomState(seed);b=rgb(c);m=r.rand(n,n);q=r.randint(0,len(amts),(n,n));return tex(n,n,lambda x,y:b+amts[q[y,x]] if m[y,x]<p else b)
METAL=tex(16,16,lambda x,y:rgb('C9CFDE')*(1.06 if x%8==1 else .93 if x%8==6 else 1))
METAL2=tex(16,16,lambda x,y:rgb('9AA2B8')*(1.06 if x%8==1 else .93 if x%8==6 else 1))
WOOD=tex(16,16,lambda x,y:rgb('B9825A')*(.84 if y%5==4 else 1+.05*((x//5+y//5)%2)))
WOODL=tex(16,16,lambda x,y:rgb('E0B383')*(.88 if y%5==4 else 1+.04*((x//5+y//5)%2)))
WHITE=speck('F7F1F4',[-6,-3],3,p=.2)
# ---------------------------------------------------------------- сладости
def berry(s,p,k=1,M=None,seed=0):
    """клубничка: носиком вверх"""
    M=np.eye(3) if M is None else M;p=np.array(p,float)
    red=tex(12,8,lambda x,y:rgb('FFD98A') if (x*5+y*7)%11==0 else rgb('F0405C')*(1.05 if x%6<2 else 1))
    s.frus(.13*k,.155*k,0,.07*k,red,None,n=8,M=M,o=p,k=26/k);s.frus(.155*k,.10*k,.07*k,.2*k,red,None,n=8,M=M,o=p,k=26/k);s.frus(.10*k,.03*k,.2*k,.3*k,red,flat('FF6A80'),n=8,M=M,o=p,k=26/k)
def berryd(s,p,k=1,M=None):
    """клубничка хвостиком вверх"""
    M=np.eye(3) if M is None else M;p=np.array(p,float);berry(s,p+M@np.array([0,.3*k,0]),k,M@rx(math.pi))
    for a in range(5):
        t=a/5*2*math.pi;s.box(-.03*k,0,0,.03*k,.03*k,.14*k,flat('5DB65A'),M=M@ry(t),o=p+M@np.array([0,.29*k,0]))
    s.box(-.015*k,.3*k,-.015*k,.015*k,.4*k,.015*k,flat('4B9A4C'),M=M,o=p)
def cherry(s,p,k=1):
    p=np.array(p,float);s.ball(.12*k,flat('D92B4B'),n=8,m=4,o=p+[0,.12*k,0]);s.box(-.05*k,.17*k,.07*k,-.01*k,.21*k,.12*k,flat('FFB9C4'),o=p);s.rod(p+[0,.22*k,0],p+[.09*k,.42*k,0],.013*k,flat('6B8F3A'))
def rosette(s,p,c='FFF6EE',k=1):
    a=rgb(c);t=tex(8,4,lambda x,y:a*(.93 if (x+y)%4==0 else 1.02))
    for r,y0,y1 in((.15,0,.07),(.115,.07,.14),(.07,.14,.21)):s.frus(r*k,r*k*.86,y0*k,y1*k,t,t,n=8,ph=y0*4,o=p,k=26/k)
    s.frus(.045*k,.004,.21*k,.29*k,t,None,n=6,o=p,k=26/k)
def blue(s,p,k=1):s.ball(.085*k,tex(6,4,lambda x,y:rgb('5468C8')*(1.12 if (x+y)%3==0 else 1)),n=7,m=4,o=np.array(p,float)+[0,.075*k,0]);s.box(-.03*k,.145*k,-.03*k,.03*k,.17*k,.03*k,flat('36459A'),o=p)
def candle(s,p,c='7CC4F2',k=1,lit=True):
    p=np.array(p,float);t=tex(4,6,lambda x,y:rgb('FFFFFF') if (x+y)%3==0 else rgb(c));s.box(-.035*k,0,-.035*k,.035*k,.3*k,.035*k,t,o=p,k=30/k);s.box(-.008*k,.3*k,-.008*k,.008*k,.34*k,.008*k,flat('4A3A40'),o=p)
    if lit:s.frus(.035*k,.045*k,.34*k,.4*k,flat('FFB43C'),None,n=6,o=p,emi=1.15,cast=False);s.frus(.045*k,.002,.4*k,.52*k,flat('FFE27A'),None,n=6,o=p,emi=1.2,cast=False)
def star3(s,p,k=1,c='FFD23F',M=None):
    pts=[((.16 if i%2==0 else .072)*k*math.sin(-i*math.pi/5),(.16 if i%2==0 else .072)*k*math.cos(-i*math.pi/5)) for i in range(10)]
    M0=rx(-math.pi/2) if M is None else M;s.prism(pts,-.035*k,.035*k,flat(rgb(c)*.86),flat(c),flat(c),M=M0,o=np.array(p,float)+[0,.15*k,0])
def macaron(s,p,c='F7A8C8',k=1,M=None):
    a=flat(c);r=.15*k
    for r0,r1,y0,y1,t in((.8,1,0,.04,a),(1,1,.04,.08,a),(.9,.9,.08,.12,flat('FFF6EE')),(1,1,.12,.16,a),(1,.75,.16,.21,a)):s.frus(r*r0,r*r1,y0*k,y1*k,t,t,n=10,o=p,M=M)
# ---------------------------------------------------------------- контуры
def circ(r,n=20,ph=0):return [(r*math.cos(-(i+ph)/n*2*math.pi),r*math.sin(-(i+ph)/n*2*math.pi)) for i in range(n)]
def squ(r,c=.12):
    a=r*.9;q=[(a,a-c),(a,-a+c),(a-c,-a),(-a+c,-a),(-a,-a+c),(-a,a-c),(-a+c,a),(a-c,a)];return q
def heart(r,n=26):
    o=[]
    for i in range(n):
        t=-i/n*2*math.pi;x=16*math.sin(t)**3;y=13*math.cos(t)-5*math.cos(2*t)-2*math.cos(3*t)-math.cos(4*t);o.append((x/16*r*1.02,-(y+1.5)/16*r*1.02))
    return o[::-1] if False else o
def flower(r,n=48):return [(r*(.86+.14*abs(math.sin(-i/n*2*math.pi*3))**.8*1.0)*math.cos(-i/n*2*math.pi),r*(.86+.14*abs(math.sin(-i/n*2*math.pi*3))**.8)*math.sin(-i/n*2*math.pi)) for i in range(n)]
SH={'round':circ,'square':squ,'heart':heart,'flower':flower}
def sponge_t(cols,k,per=64,seed=2,crust=True):
    """боковина: слои снизу вверх [(высота в пикселях, цвет, тип)]"""
    h=sum(c[0] for c in cols);r=np.random.RandomState(seed);t=np.zeros((h,per,4),np.float32);t[...,3]=255;y=h
    for hh,c,kind in cols:
        b=rgb(c)
        for j in range(hh):
            for x in range(per):
                v=b.copy()
                if kind=='s':
                    q=r.rand();v=b*(.90 if q<.13 else 1.06 if q>.88 else 1)
                    if crust and (j==0 or j==hh-1):v=v*.90
                elif kind=='c':v=b*(1.03 if (x//2)%2 else .97)
                t[y-1-j,x,:3]=v
        y-=hh
    return t
def drip_t(c,per=64,h=12,seed=1,lo=2,hi=8):
    r=np.random.RandomState(seed);b=rgb(c);t=np.zeros((h,per,4),np.float32);x=0
    while x<per:
        w=int(r.randint(2,5));L=int(r.randint(lo,hi+1))
        for i in range(min(w,per-x)):
            l=L-(1 if i in(0,w-1) and w>2 else 0)
            for j in range(min(h,l)):
                t[j,x+i,:3]=np.minimum(255,b*(1.0 if i!=0 else 1.0));t[j,x+i,3]=255
            if l-1<h and l>0:t[l-1,x+i,:3]=b*.86
        if L>3 and x+min(1,w-1)<per:t[1:min(h,L-1),x+min(1,w-1),:3]=np.minimum(255,b+(255-b)*.45)
        x+=w
        if x<per:                                                             # перемычка между каплями
            t[0:lo-1 or 1,x-1,:3]=b;t[0:lo-1 or 1,x-1,3]=255
    t[0,:,:3]=np.minimum(255,b+(255-b)*.22);t[0,:,3]=255;t[1,:,:3]=np.where(t[1,:,3:4]>0,t[1,:,:3],b);t[1,:,3]=255
    return t
def swirl_t(c,n=32):
    b=rgb(c)
    def f(x,y):
        dx,dy=x-n/2+.5,y-n/2+.5;a=math.atan2(dy,dx);d=math.hypot(dx,dy);q=(a/(2*math.pi)*3+d/5.5)%1
        return b*(.95 if q<.2 else 1) if q<.75 else np.minimum(255,b+(255-b)*.3)
    return tex(n,n,f)
SP={'lem':'FFDF7E','van':'F4C983','choc':'8A5638','red':'C9485A','mint':'A8DDB8'}
CR={'pink':'FF9CC0','choc':'7A4530','mint':'9FE3C4','van':'FFF3DC','blue':'9CC8FF','lem':'FFE07A'}
def cake(s,p,shape='round',r=.72,body=(('s',5,'van'),('c',2,'van'),('s',5,'van')),ice=None,drip=True,k=20,plate=True,M=None,seed=1,hi=7,top_t=None,ice_h=.07):
    """торт; возвращает высоту верха"""
    p=np.array(p,float);f=SH[shape];y=0
    if plate:
        pt=flat('FFFFFF');s.frus(r*1.02 if shape!='square' else r*1.12,r*1.18 if shape!='square' else r*1.3,0,.05,pt,speck('F4EEF4',[-6],2),n=20,o=p);y=.05
    cols=[(h,(SP if kd=='s' else CR)[c],kd) for kd,h,c in body];t=sponge_t(cols,k,seed=seed);h=t.shape[0]/k
    s.prism(f(r),y,y+h,t,speck(SP[body[-1][2]] if body[-1][0]=='s' else CR[body[-1][2]],[-14,10],4,p=.4),M=M,o=p,k=k,vfit=True);y+=h
    if ice:
        c=CR[ice] if ice in CR else ice;s.prism(f(r+.035),y-.02,y+ice_h,flat(c),swirl_t(c) if top_t is None else top_t,M=M,o=p,k=k,topuv=(16/(r+.035)*.98,16))
        if drip:d=drip_t(c,seed=seed,hi=hi);s.prism(f(r+.04),y+ice_h-.02-d.shape[0]/k,y+ice_h-.02,d,None,M=M,o=p,k=k,vfit=True)
        y+=ice_h
    return y
def ring(r,n,ph=0):return [(r*math.cos((i+ph)/n*2*math.pi),r*math.sin((i+ph)/n*2*math.pi)) for i in range(n)]
# ---------------------------------------------------------------- лица котиков
def eyes(T,kind,line=None):
    """лицо: 0 обычное, 1 моргает, 2 радуется, 3 жмурится от досады, 4 сердится"""
    if kind==0:return T
    T=T.copy();fur=[T[y,75].copy() for y in range(20)];dk=rgb('2E2430');skin=lambda x,y:T[y,81 if x<80 else 79]
    ey=[(x,y) for x in(76,77,82,83) for y in(13,14,15)]
    base={y:T[y,78].copy() if y<16 else T[y,75].copy() for y in range(12,17)}
    if kind in(1,2,3):
        for x,y in ey:T[y,x]=base[y]
    if kind==1:pts=[(76,15),(77,15),(82,15),(83,15)]
    elif kind==2:pts=[(75,15),(76,14),(77,14),(78,15),(81,15),(82,14),(83,14),(84,15)]
    elif kind==3:pts=[(75,13),(76,14),(77,14),(75,15),(84,13),(83,14),(82,14),(84,15)]
    else:pts=[(75,11),(76,12),(77,12),(78,13),(84,11),(83,12),(82,12),(81,13)]
    for x,y in pts:T[y,x,:3]=dk if line is None else rgb(line)
    return T
# ---------------------------------------------------------------- повара
def hat(s,parts,tilt=0,k=1):
    M,t=parts['head'];M=M@rz(tilt);w=speck('FFFFFF',[-10,-5],7,p=.3);b=flat('E9E4F0')
    s.box(-5.2,-13.2,-5.4,5.2,-9.8,4.4,b,M=M,o=t,k=1);s.box(-6.4,-17.5,-6.6,6.4,-13,5.6,w,M=M,o=t,k=1);s.box(-4.8,-19.3,-5,4.8,-17.4,4,w,M=M,o=t,k=1)
APR=Px(9,10,'FFFFFF').r(0,0,9,1,'F2566B').r(3,4,3,2,'F7A8C8').p(2,3,'F7A8C8').p(4,2,'F7A8C8').p(6,3,'F7A8C8').r(0,9,9,1,'E6DEEA').t()
def apron(s,parts):
    M,t=parts['body'];P=[(-4.2,-8.6,-3.25),(4.2,-8.6,-3.25),(4.2,.6,-3.25),(-4.2,.6,-3.25)];n=M@np.array([0,0,-1.]);s.poly(np.array(P)@M.T+t,[(0,0),(9,0),(9,10),(0,10)],APR,n)
def chef(s,pos,coat='cream',yaw=math.pi,scale=2.2/32,rot=None,tilt=.0,ap=True,hide=()):
    r={'arm_l':(1.1,0,0),'arm_r':(1.1,0,0)}
    if rot:r.update(rot)
    pt=s.cat(pos,scale=scale,yaw=yaw,rot=r,T=CATS[coat],hide=('lids','parcel','scooter','cap','bag')+tuple(hide));hat(s,pt,tilt)
    if ap:apron(s,pt)
    return pt
def puff(s,p,r,a=.6,c='FFFFFF'):
    s.ball(r,flat(c),n=8,m=4,o=p,a=a,emi=1,cast=False)

def icon(fn,size=24,span=1.0,cy=.25,pitch=-.62,dist=6,yaw=.0,out='241A3C',lamp=None,**kw):
    """предмет отдельной картинкой с прозрачным фоном и тёмным контуром; span — сколько единиц мира влезает в size"""
    e=ry(yaw)@np.array([0,math.sin(-pitch)*dist,math.cos(-pitch)*dist]);q=Scene(e+[0,cy,0],yaw,pitch,2*math.degrees(math.atan(H/2/(size/span*dist))))
    fn(q)
    if lamp:q.lamps=lamp
    q.render(ext=3,cen=(0,.5,0),bloom=kw.pop('bloom',.3),ao=.35,aor=.25,**kw);m=(q.z<1e8);a=np.dstack([q.img,m*255.]).astype('uint8');x0,y0=W//2-size//2-1,H//2-size//2-1;im=Image.fromarray(a[y0:y0+size+2,x0:x0+size+2].copy(),'RGBA')
    if out:
        al=np.asarray(im)[...,3]>0;pad=np.pad(al,1);n=pad[:-2,1:-1]|pad[2:,1:-1]|pad[1:-1,:-2]|pad[1:-1,2:];b=np.asarray(im).copy();e2=n&~al;b[e2]=list(int(v) for v in rgb(out))+[255];im=Image.fromarray(b,'RGBA')
    return im
# ---------------------------------------------------------------- десерты
def torus(s,R,r,t,n=14,m=7,k=16,**kw):
    M=kw.pop('M',None);o=kw.pop('o',(0,0,0));sy=kw.pop('sy',1);j0,j1=kw.pop('arc',(0,m))
    f=lambda i,j:((R+r*math.cos(j/m*2*math.pi))*math.cos(-i/n*2*math.pi),r*sy*math.sin(j/m*2*math.pi),(R+r*math.cos(j/m*2*math.pi))*math.sin(-i/n*2*math.pi))
    for i in range(n):
        for j in range(j0,j1):
            P=[f(i,j+1),f(i+1,j+1),f(i+1,j),f(i,j)];a=(i+.5)/n*2*math.pi;b=(j+.5)/m*2*math.pi;nn=np.array([math.cos(b)*math.cos(-a),math.sin(b),math.cos(b)*math.sin(-a)]);nn=nn if M is None else M@nn
            s.poly(s.tf(P,M,o),[(i*2,j*2),(i*2+2,j*2),(i*2+2,j*2+2),(i*2,j*2+2)],t,nn,**kw)
def cupcake(s,p,c='FF9CC0',k=1):
    p=np.array(p,float);w=tex(8,8,lambda x,y:rgb('F2A65A')*(1.1 if x%4<2 else .92));s.frus(.2*k,.27*k,0,.26*k,w,None,n=12,o=p,k=30/k);rosette(s,p+[0,.24*k,0],c,1.95*k);cherry(s,p+[0,.72*k,0],.85*k)
def donut(s,p,c='FF9CC0',k=1):
    p=np.array(p,float);torus(s,.2*k,.13*k,flat('E8AE66'),o=p+[0,.12*k,0]);torus(s,.2*k,.138*k,flat(c),o=p+[0,.13*k,0],arc=(0,4),m=8);r=random.Random(4)
    for i in range(16):
        a=r.random()*6.28;q=.2*k+r.uniform(-.06,.07)*k;s.box(-.022*k,0,-.01*k,.022*k,.02*k,.01*k,flat(['FFD23F','FFFFFF','6FB6F2','8ED37F'][i%4]),M=ry(r.random()*3),o=p+[q*math.cos(a),.255*k,q*math.sin(a)])
def macarons(s,p,k=1):
    p=np.array(p,float)
    for (a,b,y),c in zip(((-.17,.09,0),(.17,.09,0),(0,-.17,0),(0,.01,.2)),('F7A8C8','A8E3C4','C4B1F5','FFDf80'.upper())):macaron(s,p+[a*k,y*k,b*k],c,1.05*k)
def pudding(s,p,k=1):
    p=np.array(p,float);t=flat('FFD56B');s.frus(.3*k,.22*k,0,.3*k,tex(8,8,lambda x,y:rgb('FFD56B') if y>2 else rgb('A85A2C')),None,n=14,o=p,k=26/k);s.frus(.225*k,.2*k,.3*k,.33*k,flat('A85A2C'),flat('BE6C36'),n=14,o=p);rosette(s,p+[0,.32*k,0],k=.8*k);cherry(s,p+[0,.5*k,0],.6*k)
FISH=[(.40,0),(.30,-.13),(.12,-.2),(-.08,-.17),(-.24,-.05),(-.42,-.19),(-.42,.19),(-.24,.05),(-.08,.17),(.12,.2),(.30,.13)]
def fishc(s,p,k=1,a=.0):
    """печенье-рыбка"""
    p=np.array(p,float);M=ry(a);f=[(x*k,z*k) for x,z in FISH][::-1];s.prism(f,0,.09*k,flat('D8924E'),speck('F0B66C',[-12,8],3),M=M,o=p);s.prism([(x*.8,z*.72) for x,z in f],.09*k,.105*k,flat('FFFFFF'),flat('FFF6EE'),M=M,o=p);s.box(.2*k,.1*k,-.07*k,.27*k,.125*k,0,flat('4A3040'),M=M,o=p)
    for q in(-.02,.08):s.box(q*k,.1*k,-.08*k,(q+.03)*k,.12*k,.08*k,flat('FF9CC0'),M=M,o=p)
def slicec(s,p,k=1,a=0,c='pink'):
    p=np.array(p,float);t=sponge_t([(4,SP['van'],'s'),(2,'FFFFFF','c'),(4,SP['van'],'s'),(2,CR[c],'c')],24/k);q=[(0,.36*k),(.27*k,-.24*k),(-.27*k,-.24*k)];s.prism(q,0,.46*k,t,flat(CR[c]),M=ry(a),o=p,k=24/k,vfit=True);berry(s,p+ry(a)@np.array([0,.45*k,-.1*k]),.95*k)
def sundae(s,p,k=1):
    p=np.array(p,float);g=flat('BFE6F7');s.frus(.16*k,.12*k,0,.04*k,g,None,n=10,o=p);s.frus(.04*k,.05*k,.04*k,.14*k,g,None,n=8,o=p);s.frus(.1*k,.27*k,.14*k,.34*k,g,flat('FFF3DC'),n=12,o=p)
    for a,b,c in((-.11,.06,'FF9CC0'),(.12,.05,'9FE3C4'),(0,-.1,'FFF3DC')):s.ball(.145*k,flat(c),n=9,m=6,o=p+[a*k,.42*k,b*k])
    cherry(s,p+[0,.5*k,.02*k],.7*k)
def tart(s,p,k=1):
    p=np.array(p,float);s.frus(.24*k,.31*k,0,.15*k,tex(4,4,lambda x,y:rgb('E3A55C')*(1.08 if x%4<2 else .92)),flat('FFF0C8'),n=14,o=p,k=26/k)
    for a,b in ring(.17*k,6):blue(s,p+[a,.14*k,b],1.0*k)
    berry(s,p+[0,.13*k,0],.95*k)
def cloche(s,p,k=1,tilt=(0,0,0),face=True,sleep=True,c='D7DDEC'):
    """крышка с кошачьими ушками; спящая мордочка"""
    p=np.array(p,float);M=ry(tilt[1])@rx(tilt[0])@rz(tilt[2]);b=rgb(c);R=.5*k
    s.frus(R*1.12,R*1.12,0,.045*k,flat(b*.86),flat(b*1.04),flat(b*.6),n=20,o=p,M=M)
    bands=6;A=np.linspace(0,math.asin(1),bands+1)
    for i in range(bands):
        a0,a1=A[i],A[i+1];sh=[.88,1.0,1.07,1.12,1.13,1.15][i];s.frus(R*math.cos(a0),R*math.cos(a1),.045*k+R*.92*math.sin(a0),.045*k+R*.92*math.sin(a1),flat(np.minimum(255,b*sh)),n=16,o=p,M=M)
    for sx in(-1,1):                                                       # ушки
        for w,y0,y1 in((.13,.40,.48),(.095,.48,.55),(.055,.55,.61)):s.box((sx*.27-w)*k,y0*k,-.05*k,(sx*.27+w)*k,y1*k,.05*k,flat(np.minimum(255,b*1.05)),M=M,o=p);s.box((sx*.27-w*.5)*k,y0*k,.05*k,(sx*.27+w*.5)*k,(y1-.015)*k,.058*k,flat('FFB3C6'),M=M,o=p)
    s.ball(.07*k,flat('FFD23F'),n=8,m=4,o=p+M@np.array([0,.56*k,0]),M=M)
    if face:
        d=flat('5A4F7C');z=.462*k
        for sx in(-1,1):s.box((sx*.17-.055)*k,.235*k,z-.06*k,(sx*.17+.055)*k,.262*k,z,d,M=M,o=p);s.box((sx*.29-.04)*k,.17*k,z-.14*k,(sx*.29+.04)*k,.2*k,z-.045*k,flat('FF9DB4'),M=M,o=p)
        for a0,b0,a1,b1 in((-.06,.165,-.038,.2),(-.045,.15,-.012,.172),(-.015,.165,.015,.2),(.012,.15,.045,.172),(.038,.165,.06,.2)):s.box(a0*k,b0*k,z-.02*k,a1*k,b1*k,z+.02*k,d,M=M,o=p)
def plate(s,p,k=1,c='FFFFFF'):s.frus(.42*k,.56*k,0,.05*k,flat(rgb(c)*.94),flat(c),n=20,o=p);s.frus(.38*k,.38*k,.05*k,.053*k,flat('E6DDEE'),flat('F1EAF6'),n=20,o=p)
# ---------------------------------------------------------------- крышка-котик по частям: начало координат — центр ободка
LK=.98;LC='D7DDEC'
FACES=('sleep','peek','wow','happy','sad','tick')
def dome(s,k=LK,c=LC):
    b=rgb(c);R=.5*k;s.frus(R*1.12,R*1.12,0,.045*k,flat(b*.86),flat(b*1.04),None,n=20);A=np.linspace(0,math.pi/2,7)
    for r0,r1,q in((0,R*.62,.50),(R*.62,R*.96,.60),(R*.96,R*1.12,.80)):                    # изнанка: видно, когда крышка взлетает
        for i in range(20):
            t0,t1=i/20*2*math.pi,(i+1)/20*2*math.pi;P=[(r1*math.cos(t0),.002*k,r1*math.sin(t0)),(r1*math.cos(t1),.002*k,r1*math.sin(t1)),(r0*math.cos(t1),.002*k,r0*math.sin(t1)),(r0*math.cos(t0),.002*k,r0*math.sin(t0))];s.poly(P if r0 else P[:3],[(0,0)]*(4 if r0 else 3),flat(b*q),(0,-1,0),emi=1,cast=False)
    for i in range(6):
        a0,a1=A[i],A[i+1];sh=[.88,1.0,1.07,1.12,1.13,1.15][i];s.frus(R*math.cos(a0),R*math.cos(a1),.045*k+R*.92*math.sin(a0),.045*k+R*.92*math.sin(a1),flat(np.minimum(255,b*sh)),None,None,n=16)
    s.ball(.07*k,flat('FFD23F'),n=8,m=4,o=(0,.56*k,0))
def lear(s,sx,k=LK,c=LC):
    b=rgb(c)
    for w,y0,y1 in((.13,.40,.48),(.095,.48,.55),(.055,.55,.61)):s.box((sx*.27-w)*k,y0*k,-.05*k,(sx*.27+w)*k,y1*k,.05*k,flat(np.minimum(255,b*1.05)));s.box((sx*.27-w*.5)*k,y0*k,.05*k,(sx*.27+w*.5)*k,(y1-.015)*k,.058*k,flat('FFB3C6'))
def lface(s,kind,k=LK):
    """мордочка из брусочков: sleep, peek, wow, happy, sad, tick"""
    d=flat('5A4F7C');z=.462*k;w=flat('FFFFFF')
    def b(x0,y0,x1,y1,t=d,q0=.06,q1=0.):s.box(x0*k,y0*k,z-q0*k,x1*k,y1*k,z+q1*k,t)
    for sx in(-1,1):
        s.box((sx*.29-.04)*k,.17*k,z-.14*k,(sx*.29+.04)*k,.2*k,z-.045*k,flat('FF9DB4'));c=sx*.17
        if kind=='sleep' or kind=='peek' and sx<0:b(c-.055,.235,c+.055,.262)
        elif kind in('wow','peek'):b(c-.05,.205,c+.05,.325,d,.09,.004);b(c-.03,.275,c+.005,.31,w,.06,.012)
        elif kind=='happy':b(c-.06,.225,c-.03,.255);b(c-.035,.25,c+.035,.28);b(c+.03,.225,c+.06,.255)
        elif kind=='tick':                                                  # зажмурилась: > <
            for q,o in((0,-.045),(1,0),(2,.04),(3,0),(4,-.045)):b(c-sx*o-.022,.215+q*.024,c-sx*o+.022,.243+q*.024)
        elif kind=='sad':b(c-.05,.215,c+.05,.30,d,.09,.004);b(c-.03,.265,c,.29,w,.06,.012);b(c-sx*.045-.03,.325,c-sx*.045+.03,.35);b(c+sx*.02-.03,.31,c+sx*.02+.03,.335)
    if kind=='wow':b(-.035,.13,.035,.19,d,.03,.02);b(-.018,.145,.018,.175,flat('FF8FA8'),.0,.028)
    elif kind=='sad':b(-.05,.16,.05,.178,d,.02,.02);b(-.065,.142,-.04,.166,d,.02,.02);b(.04,.142,.065,.166,d,.02,.02)
    else:
        for a0,b0,a1,b1 in((-.06,.165,-.038,.2),(-.045,.15,-.012,.172),(-.015,.165,.015,.2),(.012,.15,.045,.172),(.038,.165,.06,.2)):b(a0,b0,a1,b1,d,.02,.02)
