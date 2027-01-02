from shop import *
import scene
from scene import comp,label,Y
def room(W=16,H=5):
    w,h=W*32,H*32;im=np.zeros((h,w,3))
    for x in range(w):
        c=(246,238,216) if (x//12)%2 else (196,220,200);im[:,x]=c
    yy=np.arange(h);g=pix.G1[np.ix_(yy%256,np.arange(w)%256)];im*=(1+.012*g)[:,:,None]
    b=h-34;im[b:]=np.array((250,244,230))*(1+.012*g[b:])[:,:,None]
    for x in range(0,w,8):im[b+3:h-6,x]*=.86;im[b+3:h-6,(x+1)%w]*=1.02
    im[b]=(255,250,238);im[b+1]*=.98;im[b+2]*=.80;im[b-1]*=.86;im[b-2]*=.94;im[h-6:]=(236,226,206);im[h-6]=(255,250,238);im[h-7]*=.8
    im*=(1-.16*np.exp(-(h-1-yy)/16.))[:,None,None]
    fw=Image.new('RGBA',(w,8*32));fa=np.zeros((8*32,w,3))
    for y in range(8*32):
        for x in range(w):
            q=((x//16)+(y//16))%2;k=1+.012*pix.G1[y%256,x%256]+.02*pix.G1[(y//16*7)%256,(x//16*5)%256];e=x%16 in(0,) or y%16==0;k*=.90 if e else 1.02 if (x%16==1 or y%16==1) else 1;fa[y,x]=np.array((250,242,224) if q else (158,196,184))*k
    for i in range(20):fa[i]*=.72+.28*i/20
    f=lambda q:Image.fromarray(np.dstack([np.clip(q,0,255),np.full(q.shape[:2],255)]).astype(np.uint8),'RGBA')
    A_=lm.mat(WH,.4,0,.3,0,texture(f(im)));B_=lm.mat(WH,.4,0,.3,0,texture(f(fa)));ex.mats();o=np.ones(4)
    return ([([np.array(p,float) for p in((-W/2,0,0),(W/2,0,0),(W/2,H,0),(-W/2,H,0))],np.array((0,0,1.)),o,A_,(0,1,1,1,1,0,0,0))]
      +[([np.array(p,float) for p in((-W/2,0,8*i/32),(-W/2,0,8*(i+1)/32),(W/2,0,8*(i+1)/32),(W/2,0,8*i/32))],np.array((0,1.,0)),o,B_,(0,i/32,0,(i+1)/32,1,(i+1)/32,1,i/32)) for i in range(12)],1,np.eye(4))
def N(f,*a):
    q=bake2(f(*a).P['body']['q'],floor=-1e-3)
    if f is vend2:                                          # витрина освещена изнутри
        o=[]
        for p,n,sh,m,u in q:
            c=np.mean(p,0)
            if RK[m][4]==0 and -21.05<=c[0]<=12.05 and 13<=c[1]<=61.05 and -3.1<=c[2]<=10.2:
                sh=np.clip(np.maximum(np.array(sh),.90),0,1);k=RK[m]
                if (m,1) not in LT:
                    a=np.asarray(ex.IMGS[k[5]]).astype(float).copy();a[:,:,:3]=255*(a[:,:,:3]/255)**.80;LT[(m,1)]=lm.mat(WH,k[1],0,.31,0,texture(Image.fromarray(np.clip(a,0,255).astype(np.uint8),'RGBA')));ex.mats()
                m=LT[(m,1)]
            o.append((p,n,sh,m,u))
        return o
    return q
LT={}

def label(im,it):
    u=Ui('00000000',640,360);D=(74,46,34,255);H_=(255,248,230,235)
    for x,y,t,b,al in it:
        k=2 if b else 1
        for dx in(-1,0,1):
            for dy in(-1,0,1):
                if dx or dy:u.t(x+dx,y+dy,t,H_,b,k,al)
        u.t(x,y,t,D,b,k,al)
    o=im.convert('RGBA');o.alpha_composite(u.l.convert('RGBA').resize((1920,1080),0));return o.convert('RGB')
def cloth():
    im=Image.new('RGBA',(128,64));a=(228,160,146);b=(250,240,218)
    for x in range(128):
        for y in range(64):
            k=((x//8)%2)+((y//8)%2);c=mix(b,a,(0,.5,1)[k]);v=1+.015*pix.G1[y,x];im.putpixel((x,y),FL([q*v for q in c]))
    return im
def warm(im,v=1.0):
    a=np.asarray(im.convert('RGBA')).astype(float).copy();R=np.random.RandomState(2);a[:,:,:3]=a[:,:,:3]*.90+np.array((255,228,178))*.10;a[:,:,:3]*=(np.array([1.0,.985,.95])*v)[None,None]*(1+R.uniform(-.014,.014,a.shape[:2]))[:,:,None];return Image.fromarray(np.clip(a,0,255).astype(np.uint8),'RGBA')
def money(m,kind='e',den=1.,recol=None):
    o=[];C_={}
    for p,mt_,u in m.P['body']['q']:
        if mt_ not in C_:
            ex.mats();k=RK[mt_];C_[mt_]=lm.mat(WH,k[1],0,.3,0,texture(warm(ex.IMGS[k[5]]))) if k[5]>=0 else K_(recol(k[0]) if recol else mix(k[0],(255,220,160),.08),kind)
        o.append((p,C_[mt_],u))
    ex.mats();return [(p,n,np.ones(4),m_,u) for p,n,s_,m_,u in bake2(o,den=den,rad=5.)]
def M1():
    return label(comp([room(),(N(atm3,'mint','card'),1/32,T(-1.72,0,.62)),(N(dresser),1/32,T(-.17,0,.5)),(N(vend2,'red'),1/32,T(1.6,0,.62))],(.05,1.62,3.9),(0,1.1,0),58),[(320,12,'Банкомат и автомат в стиле миниатюрии',True,'c')])
def M2_():
    L=[room()]
    for i,(p,sc) in enumerate((('mint','card'),('cream','menu'),('rose','card'),('sky','menu'))):L.append((N(atm3,p,sc),1/32,T(-1.98+i*1.32,0,.9)@Y(16-i*10.7)))
    return label(comp(L,(0,1.55,4.3),(0,1.03,0),52),[(16,12,'Банкомат',True,'l'),(17,36,'новая модель, 184 треугольника',False,'l')])
def M3():
    L=[room()]
    for i,p in enumerate(('red','cream','mint','honey')):L.append((N(vend2,p),1/32,T(-2.76+i*1.84,0,.8)@Y(10-i*6.6)))
    return label(comp(L,(0,1.55,5.2),(0,1.24,0),58),[(16,12,'Автомат с напитками',True,'l'),(17,36,'дольки апельсина, лайма и грейпфрута вместо надписи',False,'l')])
def M4():
    return label(comp([room(),(N(vend2,'mint'),1/32,T(0,0,.7)@Y(-10))],(-.55,1.66,2.3),(-.30,1.40,0),52),[(16,12,'Полки вблизи',True,'l'),(17,36,'спереди напитки объёмные, сзади нарисованные',False,'l')])
def M6():
    return label(comp([room(),(N(atm3,'mint','menu'),1/32,T(-.55,0,.9)@Y(8)),(N(vend2,'honey'),1/32,T(1.0,0,.55)@Y(-6))],(-.15,1.75,2.55),(-.02,1.22,.3),54),[(16,12,'Вблизи',True,'l'),(17,36,'клавиши маленькие и квадратные',False,'l')])
def M5():
    img_=cloth();ex.mats();c_=lm.mat(WH,.3,0,.3,0,texture(img_));ex.mats();o=np.ones(4)
    ct=[([np.array(p,float) for p in((-2.6,0,-.6+i*.25),(-2.6,0,-.35+i*.25),(2.6,0,-.35+i*.25),(2.6,0,-.6+i*.25))],np.array((0,1.,0)),o,c_,(0,i/14,0,(i+1)/14,1,(i+1)/14,1,i/14)) for i in range(14)]
    X=lambda a:rot(a,'x');S=S_;L=[room(),(ct,1,T(0,.915,1.0))]
    for i in range(6):n=BILLS[i][0];L.append((money(bill(i)),BK/32,T(-1.42+i%3*1.02,1.42 if i<3 else 1.13,.95+(i//3)*.42)@X(-16)@Y((5,-3,3,-4,4,-2)[i])@S(1.02)))
    for k,x,z,a in((1,-1.12,2.0,14),(4,-.36,2.06,-9)):L.append((money(pack(k),'p'),BK/32,T(x,.955,z)@Y(a)@X(-90)@S(.8)))
    G={'coin_1c':(226,132,82),'coin_5c':(222,216,204),'coin_10c':(236,232,222),'coin_25c':(240,190,84)}
    for i,(n,x) in enumerate(zip(COINS,(.36,.64,.90,1.2))):L.append((money(coin3(n),'e',1.),.337/32,T(x,.91+COINS[n][2]*.1/2/16*2.1,2.0)@X(-12)@Y((12,-8,8,-12)[i])@S(2.1)))
    for i,n in enumerate(CARDS):L.append((money(card(n)),CK/32,T((1.62,2.24)[i%2]-.02,(1.47,1.14)[i//2],(.95,1.37)[i//2])@X(-14)@Y((6,-6,5,-7)[i])@S(1.06)))
    return label(comp(L,(.3,2.1,4.5),(.3,1.2,1.3),46),[(16,12,'Деньги и карты',True,'l'),(17,36,'те же жители, тёплая бумага',False,'l')])
if __name__=='__main__':
    for n in sys.argv[1:]:globals()[n]().save(f'/tmp/dn/{n}.png')
    from PIL import Image as I_
    if len(sys.argv)>4:
        s=I_.new('RGB',(2400,1350*3//2))
        for i,n in enumerate(sys.argv[1:]):s.paste(I_.open(f'/tmp/dn/{n}.png').resize((1200,675),1),(i%2*1200,i//2*675))
        s.save('/tmp/dn/M.png')
