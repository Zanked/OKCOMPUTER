"""«Бабушкин торт»: кухня, слои торта, бабушка, золотая крышка (единица = 16 пикселей)."""
from kit import *
EYE,YAW,PITCH,FOV=(.15,3.35,6.75),0,-.205,47.5
SUNL=(-.42,1,.75);LIGHT_=dict(suncol=(.50,.43,.32),up=(.66,.63,.68),dn=(.62,.55,.62),ao=.5,aor=.40,bounce=.16)
ZW=-4.0;WX=12;FC={'van':'F7D08A','choc':'8A5638','straw':'FF7F9F','mint':'8FE0BC','blue':'8088EA','lem':'FFE04F'};FLAV=tuple(FC)
QP=(3.12,1.0,-.2);CP=(-.2,1.0,-.1);SX=[-4.05,-3.02,-1.99];SY=[3.12,1.72];SM=(4.72,1.0,-1.0)
LAMPS=[(-3.0,3.0,-1.6,(.28,.24,.16),3.2),(1.6,3.2,-.6,(.22,.18,.12),2.6),(QP[0],2.6,1.0,(.24,.19,.08),2.4),(-8.5,1.6,-2.2,(.55,.26,.08),3.4),(8.6,3.0,-2.0,(.25,.2,.13),3.4)]
def new():return Scene(EYE,YAW,PITCH,FOV)
gin=tex(16,16,lambda x,y:rgb('FFFFFF') if x//8==0 and y//8==0 else rgb('E8606E') if x//8 and y//8 else rgb('F4AFB6'))
W0=(2.35,4.75,2.55,4.45)
def quadw(s,x0,x1,y0,y1,t,step=3):
    n=max(1,round((x1-x0)/step))
    for i in range(n):
        a,b=x0+(x1-x0)*i/n,x0+(x1-x0)*(i+1)/n;s.poly([(a,y1,ZW),(b,y1,ZW),(b,y0,ZW),(a,y0,ZW)],[(a*16,-y1*16),(b*16,-y1*16),(b*16,-y0*16),(a*16,-y0*16)],t,(0,0,1),cast=False)
def room(s):
    pl=tex(16,32,lambda x,y:rgb('E9BC86')*(.86 if x%8==7 else 1.05 if x%8==0 else 1-.03*((y*7+x//8*11)%9==0)));fl=tex(32,16,lambda x,y:rgb('C58A5C')*(.86 if y%8==7 or (x+(y//8)*16)%32==31 else 1))
    for x in range(-WX,WX,4):
        for z0,z1 in((ZW,-1),(-1,2),(2,5),(5,8)):s.poly([(x,0,z0),(x+4,0,z0),(x+4,0,z1),(x,0,z1)],[(x*16,z0*16),((x+4)*16,z0*16),((x+4)*16,z1*16),(x*16,z1*16)],fl,(0,1,0),cast=False)
    quadw(s,-WX,W0[0],0,8,pl);quadw(s,W0[1],WX,0,8,pl);quadw(s,W0[0],W0[1],0,W0[2],pl);quadw(s,W0[0],W0[1],W0[3],8,pl)
    v=Px(48,40)
    for y in range(40):v.r(0,y,48,1,mix('7FC4FA','E9F6FF',min(1,y/24)))
    v.r(6,7,11,2,'FFFFFF').r(8,5,7,2,'FFFFFF').r(27,12,13,2,'FFFFFF')
    for x in range(48):
        h=int(9+3*math.sin(x/7));v.r(x,40-h-4,1,h+4,'A9DC8C');h=int(6+2*math.sin(x/5+2));v.r(x,40-h,1,h,'84C972')
    v.r(30,22,9,8,'FFF3E0').r(33,25,3,5,'B9825A')
    for k in range(5):v.r(29+k,21-k,11-2*k,1,'E8708A')
    for x in(8,20):v.r(x+2,26,2,7,'8A5E44').r(x-1,18,8,8,'F7A8C8').r(x+1,16,4,2,'FBC1D8')
    x0,x1,y0,y1=W0;m=(x0+x1)/2;fr=flat('FFFFFF')
    s.poly([(x0-.1,y1+.1,ZW-.1),(x1+.1,y1+.1,ZW-.1),(x1+.1,y0-.15,ZW-.1),(x0-.1,y0-.15,ZW-.1)],[(0,0),(48,0),(48,40),(0,40)],v.t(),(0,0,1),emi=1.0,cast=False)
    for b in((x0-.12,y0-.1,x0+.04,y1+.12),(x1-.04,y0-.1,x1+.12,y1+.12),(x0,y1-.04,x1,y1+.12),(m-.04,y0,m+.04,y1),(x0,(y0+y1)/2-.04,x1,(y0+y1)/2+.04)):s.box(b[0],b[1],ZW-.05,b[2],b[3],ZW+.1,fr)
    s.box(x0-.25,y0-.16,ZW,x1+.25,y0,ZW+.5,WOODL)
    for sx,xx in((-1,x0),(1,x1)):
        for k in range(4):a=xx-sx*(.66-.14*k);s.box(min(xx+sx*.12,a),y1+.1-.5*(k+1),ZW+.12,max(xx+sx*.12,a),y1+.1-.5*k,ZW+.2,gin,k=16)
    s.box(x0-.3,y1+.06,ZW+.1,x1+.3,y1+.36,ZW+.22,gin)
MAT=((x0:=W0[0])+.32,'F2566B',1.0),(x0+.78,'5AA6EE',.82),(x0+1.16,'6CC47E',.66)
def matr(s,i):
    """матрёшка-котик на подоконнике"""
    x,c,k=MAT[i];p=np.array([x,W0[2],ZW+.27]);s.frus(.15*k,.19*k,0,.16*k,flat(c),None,n=10,o=p);s.frus(.19*k,.13*k,.16*k,.34*k,flat(c),None,n=10,o=p);s.ball(.145*k,flat(c),n=10,m=6,o=p+[0,.42*k,0]);s.box(-.09*k,.35*k,.10*k,.09*k,.48*k,.15*k,flat('FFE3C4'),o=p)
    for sx in(-1,1):s.box((sx*.045-.015)*k,.41*k,.15*k,(sx*.045+.015)*k,.445*k,.155*k,flat('3A2A3C'),o=p);s.box((sx*.09-.04)*k,.52*k,-.02,(sx*.09+.04)*k,.62*k,.03,flat(c),o=p)
    s.box(-.07*k,.12*k,.165*k,.07*k,.24*k,.2*k,flat('FFE27A'),o=p)
def shelf(s):
    s.box(-4.72,1.35,ZW,-1.32,4.36,ZW+.08,flat('6FBFAF'))
    for x in(-4.78,-1.38):s.box(x,1.35,ZW,x+.12,4.4,ZW+.75,flat('5FAF9F'))
    s.box(-4.85,4.34,ZW,-1.2,4.48,ZW+.82,flat('7FCFBF'))
    for y in SY:s.box(-4.7,y-.12,ZW,-1.35,y,ZW+.75,flat('8AD8C8'),front=flat('5FAF9F'))
    for y in SY:
        for x in SX:s.frus(.33,.39,0,.05,flat('FFFFFF'),flat('EFE8F4'),n=18,o=(x,y,ZW+.40))
def lemon(s,p,k=1):s.ball(.13*k,flat('FFE04F'),n=8,m=5,sy=.85,o=np.array(p)+[0,.1*k,0]);s.box(.1*k,.07*k,-.03*k,.17*k,.13*k,.03*k,flat('F2C83C'),o=p)
def chocp(s,p,k=1):s.box(-.09*k,0,-.06*k,.09*k,.09*k,.06*k,flat('7A4530'),top=flat('94583E'),M=ry(p[0]*9),o=np.array(p)+[0,.03,0])
def bowl(s,x,z,c,f,k):
    s.frus(.17,.30,0,.2,flat(c),None,n=14,o=(x,1.0,z));s.frus(.31,.31,.2,.235,flat('FFFFFF'),None,n=14,o=(x,1.0,z));s.disc(x,1.19,z,.27,flat(rgb(c)*.75),n=14);p=np.array([x,1.12,z])
    for a,b in ring(.13,5):f(s,p+[a,0,b],k)
    f(s,p+[0,.12,0],k)
def table(s):
    ct=tex(32,16,lambda x,y:rgb('F0C795')*(.9 if y%8==7 or (x+(y//8)*16)%32==31 else 1));fr=tex(32,16,lambda x,y:rgb('4FA595')*(.84 if x%32 in(0,31) or y%16==15 else 1.1 if x%32==1 or y%16==0 else 1))
    for a in range(-10,10,4):s.box(a,.88,-1.5,a+4,1.0,1.0,ct,skip='ew');s.box(a,0,-1.35,a+4,.88,.86,fr,skip='ewt')
    s.poly([(-1.5,1.006,-1.05),(1.1,1.006,-1.05),(1.1,1.006,.95),(-1.5,1.006,.95)],[(-24,0),(18,0),(18,32),(-24,32)],gin,(0,1,0));s.poly([(-1.5,1.006,1.005),(1.1,1.006,1.005),(1.1,.62,1.01),(-1.5,.62,1.01)],[(-24,32),(18,32),(18,38),(-24,38)],gin,(0,0,1))
    s.frus(.42,.30,0,.10,flat('E8ECF6'),None,n=18,o=CP);s.frus(.12,.12,.1,.22,flat('E8ECF6'),None,n=12,o=CP);s.frus(.90,.98,.22,.28,flat('FFFFFF'),flat('F1EAF6'),n=24,o=CP)
    s.frus(.62,.5,0,.12,flat('E8ECF6'),flat('E8ECF6'),n=18,o=QP)
    bowl(s,-4.15,-.55,'5AA6EE',berryd,.62);bowl(s,-3.30,-.75,'F2719E',lemon,.95);bowl(s,-2.45,-.55,'8ED37F',blue,1.25);bowl(s,-1.62,-.80,'F6B04A',chocp,1.1)
    s.ball(.14,flat('FFF6EE'),n=9,m=6,sy=1.2,o=(-3.72,1.13,.05));s.ball(.14,flat('F6D2B0'),n=9,m=6,sy=1.2,o=(-3.38,1.13,.18),M=rz(1.2));s.rod((-2.95,1.12,.30),(-2.05,1.12,.08),.115,flat('F3D2A0'));s.rod((-3.18,1.12,.356),(-1.82,1.12,.024),.05,WOOD)
def samovar(s):
    g=tex(12,8,lambda x,y:rgb('EDAF45')*(1.18 if x%6==2 else .9 if x%6==5 else 1));gd=flat('B9762A');p=SM
    for a,b,c,d,t in((.26,.30,0,.09,gd),(.12,.12,.09,.22,g),(.20,.36,.22,.42,g),(.36,.38,.42,.86,g),(.38,.26,.86,1.0,g),(.31,.31,1.0,1.05,gd),(.12,.16,1.05,1.2,g)):s.frus(a,b,c,d,t,t,n=14,o=p,k=20)
    s.ball(.17,flat('FFFFFF'),n=10,m=6,o=(p[0],2.33,p[2]));s.box(p[0]+.1,2.28,p[2]-.03,p[0]+.32,2.34,p[2]+.03,flat('FFFFFF'));s.box(p[0]-.05,1.34,p[2]+.3,p[0]+.05,1.42,p[2]+.58,gd);s.box(p[0]-.03,1.42,p[2]+.46,p[0]+.03,1.54,p[2]+.52,flat('8A4A2A'))
    for sx in(-1,1):s.box(min(sx*.36,sx*.52)+p[0],1.62,p[2]-.05,max(sx*.36,sx*.52)+p[0],1.70,p[2]+.05,gd);s.box(min(sx*.46,sx*.52)+p[0],1.62,p[2]-.05,max(sx*.46,sx*.52)+p[0],1.84,p[2]+.05,flat('8A4A2A'))
CLK=(6.25,3.75)
def wallthings(s):
    X=.35;s.box(X-.62,3.42,ZW,X+.62,4.42,ZW+.08,flat('B9825A'),front=flat('C98F60'));f=Px(18,14,'FFF6E0').r(0,10,18,4,'9CD8F2');s.poly([(X-.52,4.32,ZW+.085),(X+.52,4.32,ZW+.085),(X+.52,3.52,ZW+.085),(X-.52,3.52,ZW+.085)],[(0,0),(18,0),(18,14),(0,14)],f.t(),(0,0,1))
    X,Y=CLK;s.prism(circ(.56,16),0,.1,flat('E8606E'),flat('E8606E'),M=rx(math.pi/2),o=(X,Y,ZW));s.prism(circ(.46,16),.1,.115,flat('FFFFFF'),flat('FFFBF2'),M=rx(math.pi/2),o=(X,Y,ZW))
    for a in range(12):q=a/12*2*math.pi;s.box(X+.37*math.cos(q)-.022,Y+.37*math.sin(q)-.022,ZW+.11,X+.37*math.cos(q)+.022,Y+.37*math.sin(q)+.022,ZW+.13,flat('4A3A5C'))
    X=6.3;s.box(X-.02,2.55,ZW+.02,X+.02,2.95,ZW+.06,flat('6A5A78'));s.prism(circ(.42,14),0,.12,flat('D0713C'),flat('B65A2C'),M=rx(math.pi/2),o=(X,2.2,ZW+.02));s.prism(circ(.34,14),.12,.125,flat('E88A50'),flat('E88A50'),M=rx(math.pi/2),o=(X,2.2,ZW+.02))
def fish(s):
    """рыбка с картины — отдельно: она плавает"""
    f=Px(9,5).art(0,0,['...ooo..o','..ooooooo','.oWooooo.','..ooooooo','...ooo..o'],{'o':'F2A03C','W':'3A2A3C'});s.poly([(-.26,.145,0),(.26,.145,0),(.26,-.145,0),(-.26,-.145,0)],[(0,0),(9,0),(9,5),(0,5)],f.t(),(0,0,1),cast=False)
def onions(s):
    for k in range(5):
        for sx in(-1,1):s.ball(.15,flat(['E8A04A','F0B860'][k%2]),n=8,m=5,o=(-6.05+sx*.11,3.95-k*.27-(.1 if sx>0 else 0),ZW+.18))
    s.box(-6.08,4.05,ZW+.1,-6.02,4.4,ZW+.14,flat('B9905A'))
def hand(s,l,r):s.box(-r,-.03,0,r,l,.02,flat('3A2A5C'))
def stove(s):
    """печка слева: видно на заставке"""
    w=speck('FFF8F0',[-8,-4],3,p=.25);x0,x1=-10.6,-7.0;z=ZW+1.7;s.box(x0,0,ZW,x1,1.0,z,w);s.box(x0-.1,1.0,ZW,x1+.1,1.12,z+.1,flat('E9D9D0'))
    s.box(x0,1.12,ZW,-9.6,2.7,z,w);s.box(-8.0,1.12,ZW,x1,2.7,z,w);s.box(-9.6,2.2,ZW,-8.0,2.7,z,w);s.box(x0-.1,2.7,ZW,x1+.1,2.85,z+.12,flat('E9D9D0'));s.box(-9.7,2.85,ZW,-7.9,6,z-.5,w)
    s.box(-9.6,1.12,ZW,-8.0,2.2,ZW+.3,flat('3A2430'));s.poly([(-9.5,1.95,ZW+.32),(-8.1,1.95,ZW+.32),(-8.1,1.12,ZW+.32),(-9.5,1.12,ZW+.32)],[(0,0),(14,0),(14,9),(0,9)],tex(14,9,lambda x,y:rgb(('FFE27A','FFB43C','F2703C')[min(2,max(0,int(8-y+2*math.sin(x*1.3)-1)//2))]) if y>3+1.6*math.sin(x*1.9+1) else None),(0,0,1),emi=1.1,cast=False)
    for q in range(3):s.rod((-9.35+q*.35,1.2,ZW+.75),(-9.0+q*.4,1.2,ZW+.55),.08,WOOD)
    for i,c in enumerate(('E8606E','5AA6EE','E8606E')):s.box(-10.3+i*.0,1.4+i*.42,z,-9.95+i*.0,1.62+i*.42,z+.015,flat(c));s.box(-7.65,1.4+i*.42,z,-7.3,1.62+i*.42,z+.015,flat(c))
    s.frus(.30,.38,0,.36,flat('4A4258'),flat('5A5068'),n=14,o=(-7.45,2.85,z-.5));s.frus(.40,.40,.36,.42,flat('6A6078'),flat('7A7088'),n=14,o=(-7.45,2.85,z-.5))
def dresser(s):
    """шкаф с посудой справа"""
    g=flat('6FBFAF');d=flat('5FAF9F');s.box(7.4,0,ZW,10.6,1.5,ZW+1.1,tex(32,24,lambda x,y:rgb('5FAF9F')*(.86 if x%16 in(0,15) or y in(0,23) else 1.1 if x%16==1 or y==1 else 1)),top=WOODL);s.box(7.4,1.5,ZW,10.6,4.7,ZW+.08,g)
    for x in(7.4,10.48):s.box(x,1.5,ZW,x+.12,4.7,ZW+.6,d)
    s.box(7.3,4.7,ZW,10.7,4.85,ZW+.7,flat('7FCFBF'))
    for y in(2.6,3.7):s.box(7.5,y-.1,ZW,10.5,y,ZW+.55,flat('8AD8C8'))
    for y,cs in((2.6,('FFFFFF','9CC8FF','FFFFFF')),(3.7,('F4AFB6','FFFFFF','F4AFB6'))):
        for i,c in enumerate(cs):x=8.0+i*.95;s.prism(circ(.36,16),0,.05,flat(rgb(c)*.92),flat(c),M=rx(math.pi/2-.16),o=(x,y+.38,ZW+.16));s.prism(circ(.2,14),.05,.055,flat('FFFFFF'),flat('FFFBF2'),M=rx(math.pi/2-.16),o=(x,y+.38,ZW+.16))
    s.frus(.24,.32,0,.42,flat('E08A5C'),flat('5A4030'),n=12,o=(9.9,1.5,ZW+.6));r=random.Random(5)
    for i in range(12):a=i*2.4;l=r.uniform(.05,.3);s.ball(.12,flat('5DAE6A'),n=6,m=4,o=(9.9+l*math.cos(a),2.05+r.uniform(0,.25),ZW+.6+l*math.sin(a)))
    for i in range(7):a=i*2.1;l=.24;s.ball(.075,flat(('F2566B','FF8FB4')[i%2]),n=6,m=4,o=(9.9+l*math.cos(a),2.36+.05*(i%3),ZW+.6+l*math.sin(a)))
def static(s):room(s);shelf(s);table(s);samovar(s);wallthings(s);stove(s);dresser(s)
# ---------------------------------------------------------------- торт: слой высотой 6 пикселей, крем 2; 22 пикселя на единицу
K=22;LH,CH=6/K,2/K;RL=.76
def layer(s,f):
    SP[f]=FC[f];t=sponge_t([(6,FC[f],'s')],K,seed=2+FLAV.index(f));tp=speck(FC[f],[-14,10],4,p=.4);s.prism(circ(RL),0,LH,t,tp,tp,k=K,vfit=True)
def cream(s):
    c='FFF6E8';t=tex(64,2,lambda x,y:rgb(c)*(1.03 if (x//2)%2 else .97));s.prism(circ(RL-.005),0,CH,t,swirl_t(c),flat(c),k=K,vfit=True,topuv=(16/RL,16))
def topping(s):
    """украшение угаданного торта: глазурь, клубника и свечки"""
    c='FF9CC0';d=drip_t(c,seed=8,hi=7);s.prism(circ(RL+.035),-.02,.08,flat(c),swirl_t(c),k=20,topuv=(16/(RL+.035)*.98,16));s.prism(circ(RL+.04),.06-d.shape[0]/20,.06,d,None,k=20,vfit=True)
    for i,(a,b) in enumerate(ring(.54,8)):(berry if i%2 else (lambda q,p,k:rosette(q,p,k=k)))(s,(a,.08,b),1.05)
    for x,z,cc,k in((-.2,.06,'7CC4F2',1.5),(.02,-.1,'FFE27A',1.8),(.22,.08,'9FE3C4',1.5)):candle(s,(x,.08,z),cc,k)
# ---------------------------------------------------------------- бабушка
GR=dict(pos=(1.55,.10,-2.15),yaw=math.pi-.10,scale=2.95/32);BOD=['body','leg_l','leg_r','tail','tail_tip'];HED=['head','ear_l','ear_r']
APR2=Px(9,10,'FFFFFF').r(0,0,9,1,'5AA6EE').r(0,9,9,1,'5AA6EE').r(3,4,3,2,'9CC8FF').p(2,3,'9CC8FF').p(4,2,'9CC8FF').p(6,3,'9CC8FF').t()
def granny(s,only,face=0):
    pt=s.cat(GR['pos'],scale=GR['scale'],yaw=GR['yaw'],T=eyes(CATS['grey'],face),hide=('lids','parcel','scooter','cap','bag'),rot={'arm_r':(1.0,0,0),'arm_l':(-1.05,0,.3),'head':(.06,.28,.07)},only=only)
    if 'head' in only:
        M,t=pt['head'];sc=tex(8,8,lambda x,y:rgb('FFFFFF') if (x%4==1 and y%4==1) else rgb('E2455C'));s.box(-6.5,-11,-4.6,6.5,-8.6,5.1,sc,M=M,o=t,k=1)
        for sx in(-1,1):s.box(min(sx*6.0,sx*6.7),-9,-4.6,max(sx*6.0,sx*6.7),-.6,5.1,sc,M=M,o=t,k=1);s.box(min(sx*2,sx*6.7),-.8,-5.4,max(sx*2,sx*6.7),.5,-3.4,sc,M=M,o=t,k=1)
        s.box(-6.5,-9,4.6,6.5,1,5.3,sc,M=M,o=t,k=1);s.box(-1.6,-.6,-6.4,1.6,1.4,-4.6,flat('F2566B'),M=M,o=t,k=1);gl=flat('E8A93A')
        for sx in(-1,1):
            a,b=sorted((sx*1.2,sx*4.9));z0,z1=-6.2,-5.75
            for q in((a,-7.9,b,-7.3),(a,-3.6,b,-3.0),(a,-7.9,a+.6,-3.0),(b-.6,-7.9,b,-3.0)):s.box(q[0],q[1],z0,q[2],q[3],z1,gl,M=M,o=t,k=1)
        s.box(-1.3,-6.3,-6.2,1.3,-5.7,-5.75,gl,M=M,o=t,k=1)
    if 'body' in only:M,t=pt['body'];P=[(-4.2,-8.6,-3.25),(4.2,-8.6,-3.25),(4.2,.6,-3.25),(-4.2,.6,-3.25)];s.poly(np.array(P)@M.T+t,[(0,0),(9,0),(9,10),(0,10)],APR2,M@np.array([0,0,-1.]))
    if 'arm_l' in only:M,t=pt['arm_l'];h0=t+M@np.array([.5,7.2,0]);up=np.array([-.15,1,.15]);up/=np.linalg.norm(up);s.rod(h0-up*.25,h0+up*.72,.035,WOODL);s.box(-.12,.66,-.05,.12,.98,.05,WOODL,M=rz(.15),o=h0)
    return pt
GK,GC=1.85,'F2C24E'                                                          # золотая крышка
def all_(s):
    static(s);onions(s)
    for i in range(3):matr(s,i)
