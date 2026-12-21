"""«Фабрика тортов»: геометрия цеха и всех подвижных деталей (единица = 1 блок сцены, 16 пикселей текстуры)."""
from kit import *
EYE,YAW,PITCH,FOV=(1.45,3.95,7.05),.052,-.262,47.5
ZW=-4.2;X1,X2,X3=-3.2,-.22,2.76;STEP=X2-X1;X4=X3+1.42;BZ,BY,XE=-1.2,1.0,4.62;Z0,Z1=BZ-.86,BZ+.86;CZ=BZ
g1,g2=(X1+X2)/2,(X2+X3)/2;C1,C2=-2.08,1.2;B0,B1=2.3,3.38;WX0,WX1=-13,13
LAMPS=[(C1+.25,2.0,-1.7,(.30,.26,.20),1.7),(C2+.1,2.0,-1.7,(.26,.23,.18),1.7),(X1,1.9,CZ+.9,(.22,.14,.04),1.7),(X3,1.9,CZ+1.1,(.22,.2,.2),1.6),(g1,4.3,-2.6,(.24,.20,.13),4.2),(4.4,4.0,-2.4,(.26,.21,.13),4.4),(-4.6,4.2,-2.4,(.22,.18,.11),4)]
MC=('F7AE45','F2719E','5AA6EE')
CREAM=('pink','choc','mint');SHAPE=('round','square','flower');DECOR=('berry','cherry','star')
BODY={'round':(('s',5,'van'),('c',2,'van'),('s',5,'van')),'square':(('s',5,'choc'),('c',2,'van'),('s',5,'choc')),'flower':(('s',5,'lem'),('c',2,'van'),('s',5,'lem'))}
RAD={'round':.76,'square':.68,'flower':.82};TURN={'round':0,'square':0,'flower':.62}
def new():return Scene(EYE,YAW,PITCH,FOV)
# ---------------------------------------------------------------- комната
def room(s):
    FL=tex(32,32,lambda x,y:rgb('F6E4CF')*(.965 if x%16==0 or y%16==0 else 1) if (x//16+y//16)%2 else rgb('E9B7AE')*(.965 if x%16==0 or y%16==0 else 1))
    for x in range(int(WX0),int(WX1),4):                                     # пол плитками: невидимые потом выбросим
        for z0,z1 in((ZW,-1),(-1,2),(2,5),(5,8)):
            a,b=x,min(x+4,WX1);s.poly([(a,0,z0),(b,0,z0),(b,0,z1),(a,0,z1)],[(a*16,z0*16),(b*16,z0*16),(b*16,z1*16),(a*16,z1*16)],FL,(0,1,0),cast=False)
    tile=tex(16,16,lambda x,y:rgb('A5DCCF')*(.9 if x%8==7 or y%8==7 else 1.05 if x%8==0 or y%8==0 else 1))
    paw=['.#.#.','#...#','.###.','.###.']
    def wall(x,y):
        b=rgb('FFF4DC') if (x//8)%2 else rgb('FBE9C8');X,Y=x%32,y%32
        for ox,oy in((2,4),(18,20)):
            if 0<=X-ox<5 and 0<=Y-oy<4 and paw[Y-oy][X-ox]=='#':return rgb('F3CFA4')
        return b
    WL=tex(32,32,wall);WINS=[(g1-.6,g1+.6,2.75,4.25),(g2-.6,g2+.6,2.75,4.25)]
    def wq(x0,x1,y0,y1,t):
        n=max(1,round((x1-x0)/3))
        for i in range(n):
            a,b=x0+(x1-x0)*i/n,x0+(x1-x0)*(i+1)/n;s.poly([(a,y1,ZW),(b,y1,ZW),(b,y0,ZW),(a,y0,ZW)],[(a*16,-y1*16),(b*16,-y1*16),(b*16,-y0*16),(a*16,-y0*16)],t,(0,0,1),cast=False)
    wq(WX0,WX1,0,2.2,tile);xs=[WX0]+[v for w in WINS for v in w[:2]]+[WX1]
    for i in range(0,len(xs),2):wq(xs[i],xs[i+1],2.2,8,WL)
    for x0,x1,y0,y1 in WINS:wq(x0,x1,2.2,y0,WL);wq(x0,x1,y1,8,WL)
    for x in range(int(WX0),int(WX1),4):s.box(x,2.14,ZW,min(x+4,WX1),2.3,ZW+.1,flat('F58FA6'),skip='nb')
    vw=Px(56,32)
    for y in range(32):vw.r(0,y,56,1,mix('86C2FA','FFE3E6',min(1,y/22)))
    for cx,cy,w in((10,6,9),(12,8,13),(40,9,10),(37,11,15)):vw.r(cx-w//2,cy,w,2,'FFFFFF')
    for x,h,c,r in((0,11,'FBE8D8','E8708A'),(12,8,'E4EEFB','7B9BE8'),(25,12,'FFF3E0','F2A65A'),(38,9,'EAF6E4','8C7BD8'),(49,11,'FCE0E8','5FBFA8')):
        vw.r(x,32-h,11,h,c)
        for k in range(5):vw.r(x-1+k,32-h-1-k,13-2*k,1,rgb(r)*(1-.03*k))
        vw.r(x+2,32-h+3,3,3,'FFD98A');vw.r(x+7,32-h+3,2,3,'FFD98A')
    for x in(9,22,35,48):vw.r(x+1,26,2,6,'8A5E44');vw.r(x-1,20,6,6,'F7A8C8');vw.r(x,18,4,2,'FBC1D8');vw.p(x,22,'FFD6E6').p(x+3,24,'F28FB8')
    s.poly([(-2.9,4.5,ZW-.35),(2.6,4.5,ZW-.35),(2.6,2.4,ZW-.35),(-2.9,2.4,ZW-.35)],[(0,0),(56,0),(56,32),(0,32)],vw.t(),(0,0,1),emi=1.0,cast=False)
    for x0,x1,y0,y1 in WINS:
        fr=flat('FFFFFF')
        for b in((x0-.08,y0-.08,x0+.03,y1+.08),(x1-.03,y0-.08,x1+.08,y1+.08),(x0,y1-.03,x1,y1+.08),(x0-.12,y0-.12,x1+.12,y0+.03)):s.box(b[0],b[1],ZW-.05,b[2],b[3],ZW+.08,fr)
        m=(x0+x1)/2;s.box(m-.03,y0,ZW-.03,m+.03,y1,ZW+.04,fr);s.box(x0,(y0+y1)/2-.03,ZW-.03,x1,(y0+y1)/2+.03,ZW+.04,fr)
        aw=tex(8,8,lambda x,y:rgb('F2688A') if (x//4)%2 else rgb('FFFFFF'))
        s.prism([(x0-.15,ZW+.45),(x1+.15,ZW+.45),(x1+.15,ZW+.02),(x0-.15,ZW+.02)],y1+.05,y1+.3,aw,flat('F2688A'),pts1=[(x0-.15,ZW+.12),(x1+.15,ZW+.12),(x1+.15,ZW+.02),(x0-.15,ZW+.02)])
# ---------------------------------------------------------------- конвейер
BEL='575172';VIO='9C8BE0'
def belt(s):
    bt=tex(16,28,lambda x,y:rgb(BEL)*(.97 if (x+y)%2 else 1))
    xs=[WX0,-9,-6,-3,0,3,XE]
    for a,b in zip(xs,xs[1:]):s.poly([(a,BY,Z0),(b,BY,Z0),(b,BY,Z1),(a,BY,Z1)],[(a*16,0),(b*16,0),(b*16,28),(a*16,28)],bt,(0,1,0))
    def side(x,y):
        b=rgb(VIO)
        if y==0:return b*1.12
        if y>=7:return b*.84
        X=x%8;d=math.hypot(X-3.5,y-3.5);return rgb('FFF1D8') if d<1.2 else rgb('D6DBEA') if d<2.4 else rgb('6F62B4') if d<3.1 else b
    SD=tex(8,8,side)
    for a,b in((Z1,Z1+.14),(Z0-.14,Z0)):
        for p,q in zip(xs,xs[1:]):s.box(p,BY-.5,a,q,BY+.06,b,SD,top=flat('C9BEF7'),skip='ew')
    s.box(WX0,BY-.5,Z0,XE,BY-.02,Z1,flat('4A4462'),skip='sn')
    s.prism([(.25*math.sin(a),-.25*math.cos(a)) for a in np.linspace(0,math.pi,8)],Z0,Z1,tex(4,4,lambda x,y:rgb(BEL)*(1.2 if y==0 else 1)),flat('6F62B4'),flat('6F62B4'),M=rx(math.pi/2),o=(XE,BY-.25,0))
    s.box(XE-.02,BY-.5,Z1,XE+.22,BY+.06,Z1+.14,flat(VIO),top=flat('C9BEF7'));s.box(XE-.02,BY-.5,Z0-.14,XE+.22,BY+.06,Z0,flat(VIO),top=flat('C9BEF7'))
    for x in np.arange(-10.4,4.6,1.5):s.box(x-.09,0,Z1-.05,x+.09,BY-.5,Z1+.12,METAL2);s.box(x-.16,0,Z1-.1,x+.16,.08,Z1+.18,flat('6A6484'))
def chevron(s):
    """одна стрелка на ленте (полупрозрачная, едет вместе с ней)"""
    c=flat(rgb(BEL)*1.62);h=Z1-Z0
    for sg in(-1,1):
        for k in range(7):
            a=h/2*k/7;b=h/2*(k+1)/7;x=.86-k*.0625*2;s.poly([(x-.19,0,sg*a),(x,0,sg*a),(x,0,sg*b),(x-.19,0,sg*b)][::sg],[(0,0)]*4,c,(0,1,0),emi=1,a=.8,cast=False)
# ---------------------------------------------------------------- машины
def plate_tex(c,lab,w=44,h=27):
    b=rgb(c);p=Px(w,h).bevel(0,0,w,h,b);p.r(4,3,w-8,14,b*.72);p.r(5,4,w-10,12,'2E2748');p.text(w//2,18,lab,'FFFFFF',sh=b*.6,center=True)
    for k in range(3):p.r(2,5+k*4,1,2,b*.6);p.r(w-3,5+k*4,1,2,b*.6)
    return p.t()
def ear(s,x,c,sx,zf):
    b=rgb(c);t=tex(16,16,lambda X,Y:b*(.965 if (X+Y)%7==0 else 1));e=sx*.66
    for w,y0,y1 in((.23,.1,.21),(.17,.21,.32),(.1,.32,.41)):s.box(x+e-w,B1+y0,zf-.3,x+e+w,B1+y1,zf-.1,t);s.box(x+e-w*.55,B1+y0,zf-.1,x+e+w*.55,B1+y1-.02,zf-.08,flat('FFB3C6'))
ZB,ZF=Z0-.12,BZ+.16;ZC=(ZB+ZF)/2;TOPY=B1+.1
def machine(s,x,c,labs):
    """labs — подпись на щитке; для английского — вторая деталь-накладка"""
    b=rgb(c);t=tex(16,16,lambda X,Y:b*(.965 if (X+Y)%7==0 else 1));d=flat(b*.82)
    for sx in(-1,1):s.box(x+sx*.74-.13,0,ZB,x+sx*.74+.13,B0+.05,ZB+.3,d);s.box(x+sx*.74-.2,0,ZB-.05,x+sx*.74+.2,.15,ZB+.35,flat(b*.62))
    s.box(x-.88,B0,ZB,x+.88,B1,ZF,t,front=plate_tex(c,labs),fit=True);s.box(x-.94,B1-.04,ZB-.06,x+.94,B1+.1,ZF+.06,flat(np.minimum(255,b*1.1)));s.box(x-.92,B0-.08,ZB-.04,x+.92,B0+.02,ZF+.04,d)
def label(s,x,c,lab):
    """щиток с другой надписью (английский язык) — чуть ближе основного"""
    s.poly([(x-.88,B1,ZF+.004),(x+.88,B1,ZF+.004),(x+.88,B0,ZF+.004),(x-.88,B0,ZF+.004)],[(0,0),(44,0),(44,27),(0,27)],plate_tex(c,lab),(0,0,1))
def bowl(s):
    FN=tex(16,8,lambda x,y:rgb('FFFFFF') if y%8 in(2,3) else rgb('E3E8F4')*(1.04 if x%8==1 else 1));T=TOPY
    s.frus(.2,.6,T,T+.55,FN,None,n=14,o=(X1,0,ZC));s.frus(.64,.64,T+.52,T+.6,flat(MC[0]),flat(MC[0]),n=14,o=(X1,0,ZC));s.disc(X1,T+.605,ZC,.56,swirl_t('FFE3A8'),k=16/.56,cast=True)
    s.ball(.13,flat('FFF6EE'),n=9,m=6,sy=1.25,o=(X1-.2,T+.68,ZC+.12));s.ball(.13,flat('F6D2B0'),n=9,m=6,sy=1.25,o=(X1+.12,T+.66,ZC-.1),M=rz(.5))
def spoon(s):s.rod((X1+.1,TOPY+.6,ZC+.2),(X1+.62,TOPY+1.0,ZC+.05),.035,WOODL)
def tanks(s):
    T=TOPY
    for k,c in enumerate(('choc','pink','mint')):
        x=X2+(k-1)*.58;cc=rgb(CR[c]);r=.24
        s.frus(.28,.28,T-.02,T+.06,METAL,flat('E8ECF6'),n=12,o=(x,0,ZC));s.frus(.28,.28,T+.74,T+.82,METAL,flat('E8ECF6'),n=12,o=(x,0,ZC));s.ball(.08,flat(np.minimum(255,cc*1.05)),n=8,m=4,o=(x,T+.87,ZC))
        s.frus(r,r,T+.06,T+.74,flat('E8F6FF'),None,n=12,o=(x,0,ZC),a=.24,emi=1,cast=False);s.box(x-.15,T+.14,ZC+r-.03,x-.1,T+.66,ZC+r-.02,flat('FFFFFF'),a=.7,emi=1,cast=False,skip='nbtew')
    s.frus(.13,.21,2.12,2.32,METAL,None,flat('7A8098'),n=10,o=(X2,0,CZ));s.frus(.085,.13,2.02,2.12,METAL2,None,flat('7A8098'),n=10,o=(X2,0,CZ))
def tankfill(s,c,x):
    cc=rgb(CR[c]);s.frus(.21,.21,0,.68,tex(8,8,lambda X,Y:cc*(1.05 if X%4==0 else 1)),flat(np.minimum(255,cc*1.12)),n=12,o=(x,TOPY,ZC))
def globe(s):
    T=TOPY;s.frus(.36,.44,T-.02,T+.1,flat('F2566B'),flat('F2566B'),n=14,o=(X3,0,ZC));rs=random.Random(3);R0=.47;cy=T+.1+R0*.86
    for k in range(60):
        while True:
            a,b,c=[rs.uniform(-1,1) for _ in range(3)]
            if a*a+b*b+c*c<1 and b<.25:break
        q=R0-.09;s.ball(.085,flat(['FF4A66','FFD23F','8ED37F','B48CF0','FF9CC0','FFFFFF'][k%6]),n=6,m=3,o=(X3+a*q,cy+b*q,ZC+c*q))
    s.ball(R0,flat('E8F6FF'),n=16,m=9,o=(X3,cy,ZC),a=.22,emi=1,cast=False,y0=-.85);s.frus(.25,.2,cy+R0*.93,cy+R0*.93+.1,flat('F2566B'),flat('FF8296'),n=12,o=(X3,0,ZC));s.ball(.065,flat('FFD23F'),n=8,m=4,o=(X3,cy+R0*.93+.14,ZC))
    for a,b in((-.3,.16),(-.26,.22),(-.2,.27),(-.13,.3)):s.box(X3+a,cy+b,ZC+R0*.8,X3+a+.07,cy+b+.07,ZC+R0*.8+.01,flat('FFFFFF'),a=.85,emi=1,cast=False,skip='nbtew')
# ---- подвижное у машин
def press(s,shape):
    """штамп в покое под машиной; ездит вниз"""
    s.rod((X1,2.12,CZ),(X1,3.0,CZ),.09,METAL);f={'round':circ(.72),'square':squ(.68),'flower':flower(.74)}[shape];s.prism(f,2.08,2.2,flat('C9CFDE'),flat('E8ECF6'),flat('9AA2B8'),o=(X1,0,CZ),M=ry(TURN[shape]))
def stream(s,c):
    cc=rgb(CR[c]);pk=tex(8,8,lambda X,Y:cc*(1.06 if (X+Y//2)%4==0 else 1));s.frus(.085,.07,0,1,pk,None,n=9)
def claw(s):
    s.rod((X3,2.12,CZ),(X3,3.0,CZ),.05,METAL2);s.box(X3-.16,2.06,CZ-.1,X3+.16,2.16,CZ+.1,METAL)
    for a in(-1,1):s.rod((X3+a*.14,2.12,CZ),(X3+a*.30,2.02,CZ),.03,METAL);s.rod((X3+a*.30,2.03,CZ),(X3+a*.21,1.86,CZ),.028,METAL)
def topping(s,k,p,big=1.35):
    if k=='berry':berryd(s,p,big)
    elif k=='cherry':cherry(s,p,big)
    else:star3(s,p,big*1.05)
# ---------------------------------------------------------------- торты: начало координат — центр тарелки на ленте
def pl(s):r=.76;s.frus(r*1.02,r*1.18,0,.05,flat('FFFFFF'),speck('F4EEF4',[-6],2),n=20)
def dough(s):t=speck('FBE3B4',[-10,6],9,p=.3);s.ball(.5,t,n=14,m=6,sy=.62,o=(0,.05,0),y0=0,k=16)
def sponge(s,sh):
    k=20;t=sponge_t([(h,(SP if kd=='s' else CR)[c],kd) for kd,h,c in BODY[sh]],k,seed={'round':1,'square':3,'flower':5}[sh]);M=ry(TURN[sh]);h=t.shape[0]/k;f=SH[sh] if sh!='flower' else (lambda r:flower(r,36))
    s.prism(f(RAD[sh]),.05,.05+h,t,speck(SP[BODY[sh][-1][2]],[-14,10],4,p=.4),M=M,k=k,vfit=True);return .05+h
def icing(s,sh,c):
    r=RAD[sh];M=ry(TURN[sh]);f=SH[sh] if sh!='flower' else (lambda q:flower(q,36));s.prism(f(r+.035),.63,.72,flat(CR[c]),swirl_t(CR[c]),M=M,k=20,topuv=(16/(r+.035)*.98,16))
    for q0,yy in((.4,0),(.28,.045)):pk=flat(CR[c]);s.frus(q0,q0*.86,.71+yy,.765+yy,pk,swirl_t(CR[c],16),n=12,k=20)
def drips(s,sh,c):
    r=RAD[sh];M=ry(TURN[sh]);f=SH[sh] if sh!='flower' else (lambda q:flower(q,36));d=drip_t(CR[c],seed={'pink':8,'choc':3,'mint':6}[c],hi=7);s.prism(f(r+.04),.70-d.shape[0]/20,.70,d,None,M=M,k=20,vfit=True)
def decor(s,sh,k):
    y=.72;R={'round':.52,'square':.47,'flower':.50}[sh]
    if k=='berry':
        for a,b in ring(R,6,.5):berry(s,(a,y,b),1.08)
        rosette(s,(0,y+.05,0),k=1.35)
    elif k=='cherry':
        for a,b in ring(R,8,.5):rosette(s,(a,y,b),k=.95)
        cherry(s,(0,y+.05,0),1.6)
    else:
        for a,b in ring(R,5,.25):star3(s,(a,y-.01,b),.98)
        star3(s,(0,y+.05,0),1.5)
# ---------------------------------------------------------------- коробка
def box(s):
    bt=tex(16,16,lambda x,y:rgb('FFF0F4') if (x//2+y//2)%2 else rgb('FFFFFF'));rb=flat('F2566B');w=.86;s.box(-w,0,-w,w,1.12,w,bt,k=16);s.box(-w-.05,1.0,-w-.05,w+.05,1.22,w+.05,flat('FFB3C6'))
    s.box(-.12,0,-w-.012,.12,1.0,w+.012,rb);s.box(-w-.012,0,-.12,w+.012,1.0,.12,rb);s.box(-.12,.99,-w-.062,.12,1.235,w+.062,rb);s.box(-w-.062,.99,-.12,w+.062,1.235,.12,rb)
def bow(s):
    rb=flat('F2566B')
    for a in(-1,1):s.box(-.02,-.12,-.13,.5,.17,.13,rb,M=rz(.5) if a>0 else ry(math.pi)@rz(.5),o=(0,.14,0))
    s.box(-.12,0,-.14,.12,.26,.14,flat('FF8296'))
# ---------------------------------------------------------------- котики
def eyes(T,kind):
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
    for x,y in pts:T[y,x,:3]=dk
    return T
CHEF={'a':dict(pos=(C1,.34,-2.78),coat='cream',yaw=math.pi+.3,rot={'head':(0,.05,.05)},tilt=0),'b':dict(pos=(C2,.34,-2.78),coat='grey',yaw=math.pi+.06,rot={'head':(.05,-.1,-.06)},tilt=-.1)}
CS=2.2/32
def chefpart(s,who,only,face=0,rot=None):
    c=CHEF[who];r={'arm_l':(1.05,0,-.10),'arm_r':(1.05,0,.10)};r.update(c['rot']);r.update(rot or {});pt=s.cat(c['pos'],scale=CS,yaw=c['yaw'],rot=r,T=eyes(CATS[c['coat']],face),hide=('lids','parcel','scooter','cap','bag'),only=only)
    if 'head' in only:hat(s,pt,c['tilt'])
    if 'body' in only:apron(s,pt)
    return pt
CO=dict(pos=(4.95,0,.3),yaw=math.pi/2+.72,scale=2.35/32)
def courierpart(s,only,face=0,rot=None):
    r={'head':(.04,.3,.04)};r.update(rot or {});return s.cat(CO['pos'],scale=CO['scale'],yaw=CO['yaw'],rot=r,T=eyes(CATS['ginger'],face),hide=('lids','parcel'),only=only)
LABELS={'ru':('БИСКВИТ','КРЕМ','ДЕКОР'),'en':('SPONGE','CREAM','DECOR')}
def static(s,lang='ru'):
    room(s);belt(s)
    for x,c,l in zip((X1,X2,X3),MC,LABELS[lang]):machine(s,x,c,l)
    bowl(s);tanks(s);globe(s)
    for x in(C1,C2):s.box(x-.5,0,-3.3,x+.5,.34,-2.5,WOODL)
