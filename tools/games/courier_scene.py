"""«Котик-курьер»: четыре карты кусками дороги по 16 единиц, препятствия, котики, небо (единица = 16 пикселей).
Дорога идёт в -z; у куска z от 0 до -16, дорожки x = -2.2, 0, 2.2."""
from kit import *
L=16;LX=2.2;RW=3.3
CY,MG,YE,GR,VI='35E8F2','FF4FA8','FFE27A','7CF29A','A47CFF'
MAPS=('city','neon','space','sea')
LIGHTS={'city':dict(sun=(-.45,1,.35),suncol=(.50,.45,.36),up=(.70,.68,.76),dn=(.58,.52,.62),ao=.5,aor=.5,bounce=.16),
 'neon':dict(sun=(.3,1,.4),suncol=(.10,.09,.14),up=(.52,.44,.74),dn=(.46,.30,.60),ao=.45,aor=.5,bounce=.1),
 'space':dict(sun=(-.5,.9,.55),suncol=(.60,.54,.50),up=(.58,.56,.78),dn=(.42,.36,.64),ao=.45,aor=.4,bounce=.12),
 'sea':dict(sun=(-.25,1,.35),suncol=(.60,.52,.46),up=(.62,.68,.78),dn=(.48,.52,.60),ao=.5,aor=.45,bounce=.14)}
def new():return Scene((.35,2.35,3.1),-.03,-.205,62)
def bx(s,x0,y0,z0,x1,y1,z1,c,**k):s.box(min(x0,x1),min(y0,y1),min(z0,z1),max(x0,x1),max(y0,y1),max(z0,z1),flat(c) if isinstance(c,(str,tuple)) or (isinstance(c,np.ndarray) and c.ndim==1) else c,**k)
def face(s,sg,x,z0,z1,y0,y1,t,emi=0,a=1,cast=False):
    """картинка на стене вдоль дороги: sg — сторона (-1 слева), z0 ближний край, z1 дальний"""
    h,w=t.shape[:2];P=[(x,y1,z0),(x,y1,z1),(x,y0,z1),(x,y0,z0)] if sg<0 else [(x,y1,z1),(x,y1,z0),(x,y0,z0),(x,y0,z1)]
    s.poly(P,[(0,0),(w,0),(w,h),(0,h)],t,(-sg,0,0),emi=emi,a=a,cast=cast)
def front(s,x0,x1,y0,y1,z,t,emi=0,a=1,cast=False):h,w=t.shape[:2];s.poly([(x0,y1,z),(x1,y1,z),(x1,y0,z),(x0,y0,z)],[(0,0),(w,0),(w,h),(0,h)],t,(0,0,1),emi=emi,a=a,cast=cast)
def ground(s,x0,x1,t,y=0,z0=0,z1=-L,k=12,a=1,emi=0):s.poly([(x0,y,z1),(x1,y,z1),(x1,y,z0),(x0,y,z0)],[(x0*k,z1*k),(x1*k,z1*k),(x1*k,z0*k),(x0*k,z0*k)],t,(0,1,0),a=a,emi=emi)
def skirt(s,*bands):
    """торец куска к игроку: на стыке двух карт земля разной высоты, без него между ними просвечивает небо"""
    for x0,x1,y,c in bands:
        for sg in((-1,1) if x0>0 else(1,)):front(s,*sorted((sg*x0,sg*x1)),-.7,y,0,flat(c))
def dashes(s,c,a=1,y=.012):
    for x in(-LX/2,LX/2):
        for z in range(0,L,2):s.poly([(x-.05,y,-z-1.35),(x+.05,y,-z-1.35),(x+.05,y,-z-.25),(x-.05,y,-z-.25)],[(0,0)]*4,flat(c),(0,1,0),emi=1,a=a,cast=False)
def soft(c,w=16,h=16,k=1.0):
    """мягкое свечение: картинка с плавной прозрачностью"""
    yy,xx=np.mgrid[0:h,0:w];d=np.maximum(np.abs((xx+.5)/w*2-1),0)**2.0+np.abs((yy+.5)/h*2-1)**2.0;a=np.clip(1-d,0,1)**1.5*k;t=np.zeros((h,w,4),np.float32);t[...,:3]=rgb(c);t[...,3]=np.round(a*255/6)*6;return t
def signtex(txt,c,bg='1A1238',pad=3,edge=True):
    m=tmask(txt,'p8');p=Px(m.width+2*pad,m.height+2*pad-1,bg);p.im.paste(Image.new('RGBA',m.size,p.c(c)),(pad,pad),m)
    if edge:w,h=p.w,p.h;p.r(0,0,w,1,c).r(0,h-1,w,1,c).r(0,0,1,h,c).r(w-1,0,1,h,c)
    return p.t()
def art_t(rows,pal,bg=None,pad=0):
    p=Px(max(map(len,rows))+2*pad,len(rows)+2*pad,bg)
    for j,r in enumerate(rows):
        for i,ch in enumerate(r):
            if ch in pal:p.p(i+pad,j+pad,pal[ch])
    return p.t()
PAW=['.#...#.','#.#.#.#','#..#..#','..###..','.#####.','.#####.'][0:0] or ['..#.#..','#.#.#.#','#.....#','..###..','.#####.','.##.##.']
# ================================================================ город днём
STONE={}
def stone(c):
    if c not in STONE:STONE[c]=tex(16,16,lambda x,y:rgb(c)*(.84 if y in(0,8) or x==(3 if y<8 else 11) else 1.05 if y in(1,9) else 1))
    return STONE[c]
def window(lit=True,fr='7A4A32'):
    p=Px(14,16,fr);g='FFF0B8' if lit else 'BFE4F6';p.r(1,1,12,13,g);p.r(6,1,2,13,fr);p.r(1,7,12,1,fr);p.r(2,2,2,4,'FFFFFF').r(9,2,2,4,'FFFFFF');p.r(0,14,14,2,mix(fr,'FFFFFF',.25));return p.t()
def door(c):
    p=Px(14,26,mix(c,'000000',.35));p.r(1,1,12,25,c);p.r(3,3,8,8,mix(c,'FFFFFF',.55)).r(3,14,8,9,mix(c,'000000',.12)).r(10,13,2,2,'FFD84A').r(6,3,1,8,mix(c,'000000',.25));return p.t()
def shopwin(kind):
    p=Px(40,20,'8A5A3C');p.r(1,1,38,18,'FFF3CC');p.r(1,14,38,5,'C98A5A')
    for k in range(5):
        x=3+k*7;c=['F2566B','FFD23F','6FB6F2','8ED37F','B48CF0'][(k+kind)%5]
        if kind%3==0:p.r(x,10,5,4,c).r(x+1,8,3,2,'FFFFFF').r(x+2,7,1,1,'D92B4B')
        elif kind%3==1:p.r(x,11,5,3,'D98A48').r(x+1,9,3,2,'F2B878')
        else:p.r(x+1,6,2,8,c).r(x+3,8,2,6,mix(c,'FFFFFF',.4))
    p.r(19,1,2,18,'8A5A3C').r(1,1,38,1,'FFFFFF');return p.t()
def roof_t(c):return tex(16,16,lambda x,y:rgb(c)*(.80 if y%4==3 else 1.08 if y%4==0 else 1)*(.93 if (x+(y//4)*5)%8==0 else 1))
def house(s,sg,z,w,h,wall,roof,i):
    """домик лицом к дороге: каменные стены, скат крыши, окна, дверь, маркиза над витриной"""
    x=sg*5.25;t=stone(wall);bx(s,x,0,z-w,x+sg*5,h,z,t,k=9);o=sg*.03
    r=roof_t(roof);x0=x-sg*.75;x1=x+sg*2.9;y0=h-.28;y1=h+2.0;P=[(x0,y0,z+.3),(x1,y1,z+.3),(x1,y1,z-w-.3),(x0,y0,z-w-.3)];l=int(math.hypot(x1-x0,y1-y0)*9);v=int((w+.6)*9);n=np.array([-sg*(y1-y0),abs(x1-x0),0.]);n/=np.linalg.norm(n)
    s.poly(P,[(0,l),(0,0),(v,0),(v,l)],r,n);s.poly([(p[0],p[1]-.16,p[2]) for p in P],[(0,0)]*4,flat(rgb(roof)*.62),-n);bx(s,x0-.02*sg,y0-.17,z-w-.3,x0+.05*sg,y0+.03,z+.3,rgb(roof)*1.15)
    for zz,sgn in((z+.3,1),(z-w-.3,-1)):s.poly([(x0,y0-.16,zz),(x0,y0,zz),(x1,y1,zz),(x1,y1-.16,zz)],[(0,0)]*4,flat(rgb(roof)*1.1),(0,0,sgn),two=True)
    s.poly([(x,h-.02,z+.01),(x+sg*2.9,y1-.18,z+.01),(x+sg*5,h-.02,z+.01)],[(0,0),(0,20),(40,0)],t,(0,0,1));front(s,x+sg*2.0-.5,x+sg*2.0+.5,h*.42,h*.42+1.2,z+.02,window(i%2==0))
    sh=i%2==0;f=lambda a,b,y0_,y1_,tt,d=.03,e=0:face(s,sg,x-sg*d,z-a,z-b,y0_,y1_,tt,emi=e)
    dc=['C2653E','4E8FB0','7A5AA8','4F9A6A'][i%4]
    if sh:
        f(.5,3.3,.35,1.75,shopwin(i//2));f(3.9,4.9,0,1.95,door(dc));aw='F2566B FF9A3C 4FB08A 5A8CE0'.split()[i//2%4];n_=8
        for q in range(n_):a,b=z-.3-q*3.2/n_,z-.3-(q+1)*3.2/n_;c=aw if q%2==0 else 'FFF6EE';s.poly([(x-sg*.02,2.35,a),(x-sg*.02,2.35,b),(x-sg*1.0,1.95,b),(x-sg*1.0,1.95,a)],[(0,0)]*4,flat(c),(-sg*.3,.95,0),two=True);s.poly([(x-sg*1.0,1.95,a),(x-sg*1.0,1.95,b),(x-sg*1.0,1.80,b),(x-sg*1.0,1.80,a)],[(0,0)]*4,flat(rgb(c)*.9),(-sg,0,0),two=True)
        if w>5.6:f(5.2,w-.4,.7,1.8,window(True))
    else:f(.6,1.7,.7,1.9,window(True));f(2.4,3.4,0,1.95,door(dc));f(4.1,5.2,.7,1.9,window(i%3==0));bx(s,x-sg*.02,1.98,z-2.2,x-sg*.55,2.12,z-3.6,roof)
    for q in np.arange(.8,w-1.0,1.75):
        if h>3.6:
            f(q,q+1.05,2.55,3.75,window((i+int(q*2))%3>0));bx(s,x-sg*.02,2.36,z-q+.05,x-sg*.26,2.52,z-q-1.1,'9A6A48')
            for k in range(4):c=['FF7AA8','FFD84A','FFFFFF','C88AF0'][(k+i)%4];bx(s,x-sg*.06,2.5,z-q-.05-k*.27,x-sg*.26,2.66,z-q-.24-k*.27,c)
    if i%3==0:bx(s,x+sg*1.6,h+.9,z-w*.6,x+sg*2.2,h+2.3,z-w*.6-.6,stone('B08A8A'),k=9)
def sakura(s,x,z,k,c='FFA8C8'):
    s.box(x-.13*k,0,z-.13*k,x+.13*k,1.5*k,z+.13*k,tex(8,8,lambda a,b:rgb('8A5A42')*(.85 if a%3==0 else 1)));t=speck(c,[-20,-10,16],int(z*7+x*3)%50,p=.55)
    for y0,y1,r in((1.15,2.0,.95),(1.9,2.6,.68),(2.5,2.95,.36)):s.box(x-r*k,y0*k,z-r*k,x+r*k,y1*k,z+r*k,t,k=14)
def lamp(s,sg,z):
    x=sg*4.0;s.box(x-.06,0,z-.06,x+.06,2.7,z+.06,flat('3E3658'));s.box(x-.13,0,z-.13,x+.13,.16,z+.13,flat('4E4670'));s.box(x-.2,2.7,z-.2,x+.2,3.1,z+.2,flat('FFF0B0'),emi=1.04);s.box(x-.27,3.08,z-.27,x+.27,3.18,z+.27,flat('3E3658'));s.box(x-.12,3.18,z-.12,x+.12,3.28,z+.12,flat('3E3658'))
def flags(s,z):
    n=14;C=['F2566B','FFC94A','6FB6F2','7CD88A'];p=lambda i:np.array([-5.0+i*10/n,4.6-1.0*math.sin(i/n*math.pi),z])
    for i in range(n):
        a,b=p(i),p(i+1);s.rod(tuple(a),tuple(b),.018,flat('F4EEFA'));m=(a+b)/2;d=(b-a)*.36;s.poly([m-d,m+d,m+np.array([0,-.42,0])],[(0,0)]*3,flat(C[i%4]),(0,0,1),two=True)
WALLS=['E8DCC4','D9E4F2','F2D6DE','DCEBD8','EADCF2','F6E4B8'];ROOFS=['C8465C','4A8C78','5A78C8','D98A3C','7A5AB0','B0567E']
def seg_city(s,v):
    r=random.Random(40+v);cob=tex(32,16,lambda x,y:rgb('C9BFD8')*(.82 if y%4==0 or (x+(4 if y//4%2 else 0))%8==0 else (.95+.10*(((x+(4 if y//4%2 else 0))//8*5+y//4*3)%4)/3)))
    skirt(s,(-RW,RW,0,'A99CBC'),(3.3,3.6,.18,'E89AB2'),(3.6,5.3,.14,'C9AC82'),(5.3,17,.10,'74AC58'));ground(s,-RW-.08,RW+.08,cob,k=12);dashes(s,'F6ECD2',.85);sandt=speck('E9CFA0',[-10,8],3,p=.3);gr=speck('8ACC6A',[-14,12],4,p=.4)
    for sg in(-1,1):
        ground(s,*sorted((sg*3.55,sg*5.3)),sandt,y=.14,k=10);ground(s,*sorted((sg*5.3,sg*17)),gr,y=.10,k=5)
        for q in range(8):bx(s,sg*RW,0,-q*2,sg*3.6,.18,-q*2-2,'F6A4BC' if q%2 else 'F1E8F6')
        z=-.35;i=v*4+(3 if sg>0 else 0)
        for w,h in(((7.0,4.3),(7.0,3.3)) if (v+(sg>0))%2 else ((7.0,3.3),(7.0,4.5))):house(s,sg,z,w,h,WALLS[(i*5+v)%6],ROOFS[(i+v)%6],i);z-=8;i+=1
        lamp(s,sg,-2.6 if sg<0 else -6.4);lamp(s,sg,-10.6 if sg<0 else -14.4)
        for z in((-7.6,-15.6)):sakura(s,sg*4.55,z+(.1 if sg<0 else .0),.92 if z>-9 else 1.02,'FFA8C8' if (v+int(z))%3 else 'A8DC7C')
        # мелочи у стен: ящик, скамейка, цветы, бочка
        z=-4.6-v*.9
        if v%2==0:s.box(sg*4.72-.32,.14,z-.8,sg*4.72+.32,.52,z+.8,tex(8,8,lambda a,b:rgb('C08850')*(.85 if b%4==0 else 1)));bx(s,sg*4.98,.5,z-.8,sg*5.08,1.0,z+.8,'C08850')
        else:
            for k in range(3):s.box(sg*4.85-.2,.14,z-k*.6-.2,sg*4.85+.2,.45,z-k*.6+.2,flat('C8704A'));s.box(sg*4.85-.24,.45,z-k*.6-.24,sg*4.85+.24,.8,z-k*.6+.24,speck('6CC05A',[-16,14],k,p=.5));s.box(sg*4.85-.1,.8,z-k*.6-.1,sg*4.85+.1,.92,z-k*.6+.1,flat(['FF7AA8','FFD84A','FFFFFF'][k]))
    if v in(0,2):flags(s,-8)
    s.lamps=[(sg*3.8,2.6,z,(.16,.13,.07),3) for sg in(-1,1) for z in(-2.6,-10.6)]
# ================================================================ неоновый город
def facade(c,seed,w=16,h=48):
    r=random.Random(seed);p=Px(w,h,c);b=rgb(c)
    for y in range(h):
        for x in range(w):
            if y%6==5 or x%16==15:p.p(x,y,b*.72)
    for y in range(1,h-3,6):
        for x in range(2,w-2,4):
            k=r.random();cc=None
            if k<.42:cc=r.choice(['FFD978','FFB86B','8CE8FF','FF9CD6','C9B4FF'])
            elif k<.7:cc=b*1.35
            if cc is not None:p.r(x,y,2,3,cc)
    return p.t()
NW=['2B2358','33246A','232A62','3A2260','1F2C58']
def tower(s,sg,z,w,h,i,setb=0,edge=True):
    x=sg*(5.1+setb);c=NW[i%5];t=facade(c,i,32,int(h*6)//6*6);e=(CY,MG,VI,YE)[i%4];xe=x-sg*.03
    face(s,sg,x,z,z-w,0,h,t[:,:int(w*6)//4*4],emi=.95,cast=True);front(s,*sorted((x,x+sg*5)),0,h,z,t[:,:28],emi=.72,cast=True);s.poly([(x,h,z-w),(x+sg*5,h,z-w),(x+sg*5,h,z),(x,h,z)][::1 if sg>0 else -1],[(0,0)]*4,flat(rgb(c)*.6),(0,1,0),emi=1)
    if edge and i%2==0:
        for zz in(z,z-w):bx(s,xe,.1,zz-.05,xe-sg*.05,h,zz+.05,e,emi=1.2,cast=False)
    bx(s,xe,h-.06,z-w,xe-sg*.05,h+.04,z,e,emi=1.25,cast=False)
    if i%3==0:
        for q in(.25,.75):s.prism([(-.5,-.4),(.5,-.4),(.5,.4),(-.5,.4)][::-1],h,h+1.0,flat(rgb(c)*1.5),None,pts1=[(-.03,-.03),(.03,-.03),(.03,.03),(-.03,.03)][::-1],o=(x+sg*1.0,0,z-w*q),emi=1)
    else:bx(s,x+sg*1-.04,h,z-w/2-.04,x+sg*1+.04,h+1.6,z-w/2+.04,'5A4C96',emi=1);s.ball(.1,flat('FF5A78'),n=6,m=3,o=(x+sg*1,h+1.65,z-w/2),emi=1.3)
def nwin(kind):
    p=Px(40,18,'F7B8E0' if kind==0 else '8CDDF2' if kind==1 else 'FFD98A');p.r(0,0,40,3,'FFFFFF');p.r(0,15,40,3,'5A3A7A')
    for k in range(5):
        x=2+k*8;c=['F2566B','FFD23F','6FB6F2','8ED37F','B48CF0'][(k+kind)%5]
        if kind==0:p.r(x,10,6,5,c).r(x+1,8,4,2,'FFFFFF').r(x+2,6,2,2,'D92B4B')
        elif kind==1:p.r(x,11,6,3,'FFFFFF').r(x+1,9,4,2,c).r(x,14,6,1,'3A2A5C')
        else:p.r(x+1,5,4,10,c).r(x+2,3,2,2,'FFFFFF')
    p.r(19,0,1,18,'5A3A7A');return p.t()
def nshop(s,sg,z,w,c,kind,name):
    x=sg*5.06;f=lambda z0,y0,z1,y1,tt,d,emi=1.05,a=1:face(s,sg,x-sg*d,z0,z1,y0,y1,tt,emi=emi,a=a)
    f(z+.6,-.2,z-w-.6,3.4,soft(c,24,20,.34),.42,1,.99);f(z,.25,z-w,2.0,nwin(kind),.03,.84);st=signtex(name,c,'160E30');hh=.62;ww=st.shape[1]/st.shape[0]*hh;m=z-w/2;f(m+ww/2,2.2,m-ww/2,2.2+hh,st,.35,1.25)
    bx(s,x,2.05,z-w,x-sg*.7,2.13,z,rgb(c)*.55,emi=.95,cast=False);bx(s,x-sg*.66,2.04,z-w,x-sg*.7,2.15,z,c,emi=1.2,cast=False)
def vsign(s,sg,z,y,txt,c,k=.36):
    h=len(txt)*9+4;p=Px(13,h,'160E30');p.r(0,0,13,1,c).r(0,h-1,13,1,c).r(0,0,1,h,c).r(12,0,1,h,c)
    for i,ch in enumerate(txt):p.text(3,3+i*9,ch,c,font='p8')
    t=p.t();hh=h*k*.15;ww=13*k*.15;x=sg*4.35;front(s,x-ww/2-.7,x+ww/2+.7,y-.7,y+hh+.7,z-.02,soft(c,14,24,.42),emi=1,a=.99);front(s,x-ww/2,x+ww/2,y,y+hh,z,t,emi=1.25);bx(s,x,y+hh*.9,z-.06,sg*5.1,y+hh*.9+.06,z-.02,'5A4C96',emi=1,cast=False)
def garland(s,z):
    n=12;p=lambda i:np.array([-4.9+i*9.8/n,5.6-.9*math.sin(i/n*math.pi),z])
    for i in range(n):
        s.rod(tuple(p(i)),tuple(p(i+1)),.014,flat('5A4C96'),emi=1,cast=False)
        if i:c=(MG,CY,YE)[i%3];q=p(i);s.box(q[0]-.11,q[1]-.30,z-.11,q[0]+.11,q[1]-.04,z+.11,flat(c),emi=1.25,cast=False);front(s,q[0]-.42,q[0]+.42,q[1]-.6,q[1]+.26,z-.12,soft(c,10,10,.5),emi=1,a=.99)
NSH=[('МЯУ-БАР',MG,0),('СУШИ 24',CY,1),('РАМЕН',YE,2),('РЫБКА',CY,1),('КОФЕ',MG,0),('ИГРЫ',GR,2),('ЦВЕТЫ',MG,0),('ВИНИЛ',VI,2)];NV=[('КАФЕ',MG),('РЫБА',CY),('24/7',YE),('МУР',MG),('КИНО',CY),('ЧАЙ',GR),('МЯУ',YE),('ОТЕЛЬ',CY)]
def seg_neon(s,v):
    pv=tex(16,16,lambda x,y:rgb('3A2E74')*(.80 if x%8==7 or y%8==7 else 1));skirt(s,(3.42,5.12,.15,'2A2158'))
    for j,sg in enumerate((-1,1)):
        ground(s,*sorted((sg*3.42,sg*5.12)),pv,y=.15,k=10);bx(s,sg*3.3,0,0,sg*3.42,.17,-L,MG if sg<0 else CY,emi=1.25,cast=False);t=soft(MG if sg<0 else CY,16,1,.5)
        s.poly([(sg*3.36-.8,.16,-L),(sg*3.36+.8,.16,-L),(sg*3.36+.8,.16,0),(sg*3.36-.8,.16,0)],[(0,.5),(16,.5),(16,.5),(0,.5)],np.repeat(soft(MG if sg<0 else CY,16,3,.55)[1:2],2,0),(0,1,0),emi=1,a=.99,cast=False)
        for q in range(3):
            i=v*7+j*3+q*2;h=5.4+((i*5)%7)*.75;tower(s,sg,-q*16/3-.1,5.1,h,i);
            if q<2:tower(s,sg,-q*8-1.5,5,11+((i*3)%5)*1.7,i+7,6,edge=False)
        for q in range(2):n,c,k=NSH[(v*4+j*2+q)%8];nshop(s,sg,-1.0-q*8-(1.2 if sg>0 else 0),3.7,c,k,n);n,c=NV[(v*4+j*2+q+1)%8];vsign(s,sg,-6.0-q*8-(1.0 if sg>0 else 0),2.75,n,c)
        for q in range(2):z=-3.4-q*8-(4 if sg>0 else 0);x=sg*3.95;bx(s,x-.05,.1,z-.05,x+.05,2.6,z+.05,'2C2454',emi=1,cast=False);c=(CY,MG)[(q+j)%2];bx(s,x,2.55,z-.06,x-sg*.8,2.63,z+.06,c,emi=1.3,cast=False);front(s,x-sg*.4-.8,x-sg*.4+.8,2.1,3.1,z-.1,soft(c,14,10,.45),emi=1,a=.99)
    if v%2==0:garland(s,-7.5)
    s.lamps=[(sg*3.9,1.6,z,c,3.4) for sg,c in((-1,(.9,.25,.6)),(1,(.25,.75,.9))) for z in(-1,-6,-11,-16)]
def road_neon(s):
    """мокрая дорога: полупрозрачная, под ней — зеркальный город; лужи прозрачнее"""
    k=10;w,h=int(6.6*k),L*k;r=np.random.RandomState(9);n=cv2.resize(np.tile(r.rand(6,5),(3,1)).astype(np.float32),(w//3,3*h//3),interpolation=cv2.INTER_CUBIC)[h//3:2*h//3];n=np.repeat(np.repeat(n,3,0),3,1)[:h,:w];n=np.pad(n,((0,h-n.shape[0]),(0,w-n.shape[1])),'edge')
    yy,xx=np.mgrid[0:h,0:w];t=np.zeros((h,w,4),np.float32);b=np.where(((xx*7+yy*11)%13==0)[...,None],1.18,np.where(((xx*5+yy*3)%17==0)[...,None],.9,1.));t[...,:3]=rgb('30256A')*b;u=xx/w
    for c,g in((MG,np.clip(1-u/.38,0,1)**2),(CY,np.clip(1-(1-u)/.38,0,1)**2)):t[...,:3]+=(rgb(c)*.8-t[...,:3])*(g*.34)[...,None]
    t[...,3]=np.where(n>.66,150,np.where(n>.62,185,240));s.poly([(-RW,0,-L),(RW,0,-L),(RW,0,0),(-RW,0,0)],[(0,0),(w,0),(w,h),(0,h)],t,(0,1,0),emi=1,a=.995,cast=False);dashes(s,'B9F6FF',.9)
def mirror(q,s,dim=.8):
    """отражение: только то, что светится, вниз головой и темнее"""
    F=np.diag([1,-1,1.])
    for P,UV,ti,n,e,a,two,cast in q.polys:
        if a<1 or not e or P[:,1].max()<.2 or .9<e<1 or e<.8:continue
        s.poly((P@F)[::-1],UV[::-1],q.tx[ti],F@n,min(e,1.05)*dim,1,two,False)
# ================================================================ космос
def pad_t(c):
    def f(x,y):
        b=rgb(c)
        if x in(0,15) or y in(0,15):return b*.62
        if x in(1,14) or y in(1,14):return b*1.25
        if x in(3,12) and y in(3,12):return b*.7
        return b*(1.04 if (x+y)%2 else 1)
    return tex(16,16,f)
def pad(s,x,l,c,k=0):
    """парящая плита одной дорожки длиной l от z=0 вперёд"""
    a=1.04;t=pad_t(['6C74A8','7E86BC','5E6698'][k%3]);bx(s,x-a,-.28,-l+.07,x+a,0,-.07,flat('3E4474'),top=t,k=7.7)
    for v in((x-a-.03,-.10,-l+.04,x-a+.03,.02,-.04),(x+a-.03,-.10,-l+.04,x+a+.03,.02,-.04),(x-a,-.10,-.10,x+a,.02,-.04),(x-a,-.10,-l+.04,x+a,.02,-l+.10)):bx(s,*v,c,emi=1.25,cast=False)
    for z in(-l*.25,-l*.75):s.frus(.30,.16,-.62,-.28,flat('2C3058'),None,n=6,o=(x,0,z));s.frus(.02,.26,-1.15,-.60,flat('7CD8FF'),None,n=6,o=(x,0,z),emi=1.2,a=.55,cast=False)
def rock(s,x,y,z,r,sd,c='8A7A9E',e=1,holes=3):
    q=random.Random(sd);n,m=8,5;V=[[None]*n for _ in range(m+1)]
    for j in range(m+1):
        a=math.pi*(j/m-.5)
        for i in range(n):t=i/n*2*math.pi;R=r*q.uniform(.80,1.12) if 0<j<m else r*.92;V[j][i]=np.array([x+R*math.cos(a)*math.cos(t)*e,y+R*math.sin(a),z+R*math.cos(a)*math.sin(t)])
    t_=speck(c,[-16,12],sd,p=.45);ct=np.array([x,y,z]);d=4 if r>1.4 else 6
    for j in range(m):
        for i in range(n):
            P=[V[j+1][i],V[j+1][(i+1)%n],V[j][(i+1)%n],V[j][i]];nn=np.cross(P[1]-P[0],P[3]-P[0])
            if np.linalg.norm(nn)<1e-6:nn=np.cross(P[2]-P[1],P[3]-P[1])
            if nn@(sum(P)/4-ct)<0:nn=-nn
            s.poly(P,[(0,0),(r*d,0),(r*d,r*d),(0,r*d)],t_,nn/np.linalg.norm(nn))
    for _ in range(holes):
        t=q.uniform(.5,2.6);a=q.uniform(-.5,.7);d_=np.array([math.cos(a)*math.cos(t)*e,math.sin(a),math.cos(a)*math.sin(t)]);p=ct+d_*r*.95;u=np.cross(d_,[0,1,0]);u/=np.linalg.norm(u);w=np.cross(d_,u);k=r*q.uniform(.16,.28);s.poly([p+d_*.03+u*k*math.cos(h/8*6.283)+w*k*math.sin(h/8*6.283) for h in range(8)],[(0,0)]*8,flat(rgb(c)*.6),d_/np.linalg.norm(d_),two=True,cast=False)
def ufo(s,x,y,z,k,beam=True):
    s.frus(1.5*k,.7*k,0,.36*k,flat('C9CFE8'),flat('E8ECF6'),flat('7A82A8'),n=14,o=(x,y,z));s.frus(.9*k,1.5*k,-.26*k,0,flat('9AA2C8'),None,flat('5C6490'),n=14,o=(x,y,z))
    s.box(x-.42*k,y+.34*k,z-.2*k,x+.42*k,y+.80*k,z+.30*k,flat('8CE0A0'));[s.box(x+sg*.28*k-.12*k,y+.80*k,z,x+sg*.28*k+.12*k,y+1.02*k,z+.12*k,flat('8CE0A0')) for sg in(-1,1)];[s.box(x+sg*.18*k-.07*k,y+.52*k,z+.30*k,x+sg*.18*k+.07*k,y+.68*k,z+.32*k,flat('2A2040')) for sg in(-1,1)]
    for i in range(7):t=i/7*2*math.pi;s.box(x+1.3*k*math.cos(t)-.1*k,y-.02*k,z+1.3*k*math.sin(t)-.1*k,x+1.3*k*math.cos(t)+.1*k,y+.14*k,z+1.3*k*math.sin(t)+.1*k,flat((YE,MG,CY)[i%3]),emi=1.25,cast=False)
    s.ball(.62*k,flat('A8F2C0'),n=10,m=5,o=(x,y+.34*k,z),y0=0,a=.40,emi=1,cast=False)
    if beam:s.frus(1.5*k,.45*k,-3.6*k,-.26*k,flat('B8FFCC'),None,n=10,o=(x,y,z),emi=1,a=.20,cast=False)
def sat(s,x,y,z,k,yaw):
    M=ry(yaw)@rz(.25);o=(x,y,z);s.box(-.3*k,-.3*k,-.4*k,.3*k,.3*k,.4*k,flat('E8D9A0'),M=M,o=o);pn=tex(16,8,lambda X,Y:rgb('3E62C8')*(1.35 if X%4==0 or Y%4==0 else 1))
    for sg in(-1,1):a,b=sorted((sg*.4*k,sg*1.7*k));s.box(a,-.35*k,-.03,b,.35*k,.03,pn,M=M,o=o,k=12/k)
    s.frus(.05*k,.4*k,.3*k,.5*k,flat('FFFFFF'),flat('D8DCEC'),n=10,M=M,o=o)
def flag(s,x,y,z):
    s.rod((x,y,z),(x,y+2.5,z),.045,flat('E8ECF6'));fl=Px(16,10,'F2566B');fl.im.alpha_composite(to_im(art_t(PAW,{'#':'FFFFFF'})),(4,2));t=fl.t();front(s,x+.02,x+1.35,y+1.65,y+2.48,z,t,emi=.96);s.poly([(x+.02,y+2.48,z-.01),(x+1.35,y+2.48,z-.01),(x+1.35,y+1.65,z-.01),(x+.02,y+1.65,z-.01)],[(0,0),(16,0),(16,10),(0,10)],t,(0,0,-1),emi=.7,cast=False)
def to_im(t):return Image.fromarray(np.clip(t,0,255).astype('uint8'),'RGBA')
def hoop(s,z,y,R,c,n=16):
    P=[(R*math.cos(i/n*2*math.pi),y+R*math.sin(i/n*2*math.pi),z) for i in range(n+1)]
    for a,b in zip(P,P[1:]):s.rod(a,b,.13,flat(c),emi=1.3,cast=False)
    for i in range(0,n,4):p=P[i];s.box(p[0]-.28,p[1]-.28,z-.22,p[0]+.28,p[1]+.28,z+.22,flat('4A5088'),top=flat('7A82BC'));s.box(p[0]-.12,p[1]-.12,z+.2,p[0]+.12,p[1]+.12,z+.26,flat(YE),emi=1.25,cast=False)
def seg_space(s,v):
    C=['8A7A9E','9A829A','7C7296','A08AA0']
    if v==0:rock(s,-6.4,-.9,-5,1.7,2);flag(s,-7.0,.62,-5.2);rock(s,8.4,-1.7,-9,1.6,5,C[1],1.2);sat(s,7.2,3.4,-13,1.0,-.5);rock(s,-9.6,2.2,-13,1.0,8,C[2])
    elif v==1:ufo(s,-7.0,3.7,-6,.95);s.box(-.4,-.4,-.4,.4,.4,.4,tex(16,16,lambda x,y:rgb('F2566B') if x in(7,8) or y in(7,8) else rgb('D6A66C')),M=ry(.6)@rx(.4),o=(-7.0,1.7,-6),k=20);rock(s,-7.6,-1.4,-11,1.3,7);rock(s,6.3,-.6,-4,1.1,11,C[1]);rock(s,9.6,2.6,-11,1.5,13,C[2]);hoop(s,-14.5,2.5,4.4,MG)
    elif v==2:rock(s,6.6,-1.0,-6,1.8,21,C[3]);sat(s,-6.6,2.4,-7,1.1,.6);rock(s,-8.4,-1.9,-12,2.0,23,C[2]);rock(s,-5.4,-1.2,-2.5,.7,25);rock(s,8.8,3.8,-13,.9,27,C[1]);s.frus(.5,.5,0,.5,flat('E8ECF6'),flat('FFFFFF'),n=10,o=(6.5,.75,-6));s.frus(.55,.02,.5,1.1,flat('F2566B'),None,n=10,o=(6.5,.75,-6));bx(s,6.35,.8,-5.52,6.65,1.15,-5.44,YE,emi=1.1)
    else:ufo(s,7.4,4.0,-9,.9);rock(s,7.6,-1.2,-8.5,1.5,31,C[1],1.2);rock(s,-6.2,-1.0,-3.4,1.0,33);rock(s,-8.6,1.2,-10,1.6,35,C[3]);sat(s,-6.0,4.4,-14,.8,.2);hoop(s,-6.5,2.5,4.4,CY)
    r=random.Random(60+v)
    for _ in range(12):
        x=r.choice([-1,1])*r.uniform(4.2,13);y=r.uniform(-3,7);z=r.uniform(-15.5,-.5);k=r.uniform(.03,.06);s.box(x-k,y-k,z-k,x+k,y+k,z+k,flat(r.choice(['FFFFFF','BFE8FF','FFD6F0'])),emi=1.2,cast=False)
# ================================================================ под водой
def swin(s,x,y,z,r,sg):M=ry(-sg*math.pi/2)@rx(math.pi/2);s.frus(r*1.3,r*1.3,0,.10,flat('C98A3C'),flat('C98A3C'),n=10,M=M,o=(x,y,z));s.frus(r,r,.10,.13,flat(YE),flat(YE),n=10,M=M,o=(x,y,z),emi=1.05)
def sdoor(s,x,z,sg,c):bx(s,x,0,z-.42,x-sg*.08,1.25,z+.42,c);s.frus(.42,.42,0,.08,flat(c),flat(c),n=10,M=ry(-sg*math.pi/2)@rx(math.pi/2),o=(x,1.25,z));bx(s,x-sg*.08,.55,z+.2,x-sg*.14,.68,z+.3,YE)
def shell(s,sg,z,k,c,c2):
    x=sg*(4.9+k*1.3);R=1.75*k;y=0
    for i in range(6):
        h=(.95-.10*i)*k;r1=R*(1-i*.165);r2=R*(1-(i+1)*.165)+.10*k;s.frus(r1,r2,0,h,flat(c if i%2==0 else c2),flat(c),n=12,o=(x,y,z));s.frus(r1+.07,r1+.07,-.05,.10,flat('FFF3DC'),flat('FFF3DC'),n=12,o=(x,y,z));y+=h
    s.frus(.22*k,.02,0,.7*k,flat('FFF3DC'),None,n=6,o=(x,y,z));xf=x-sg*R*.97;sdoor(s,xf,z,sg,'B0567E');swin(s,xf+sg*.05,1.05*k,z-1.0*k,.24*k,sg);swin(s,x-sg*R*.80,1.55*k,z+.5*k,.24*k,sg)
def barrel(s,sg,z,k,c):
    x=sg*(4.8+k*1.2);R=1.5*k;t=tex(16,16,lambda X,Y:rgb(c)*(.82 if X%4==0 else 1.05 if X%4==1 else 1));s.frus(R*.86,R,0,1.3*k,t,None,n=12,o=(x,0,z),k=8);s.frus(R,R*.86,1.3*k,2.6*k,t,None,n=12,o=(x,0,z),k=8)
    for y,q in((.35,.90),(1.25,1.0),(2.2,.90)):s.frus(R*q+.05,R*q+.05,y*k,y*k+.16,flat('D8A24A'),flat('D8A24A'),n=12,o=(x,0,z))
    xf=x-sg*R;sdoor(s,xf+sg*.12,z,sg,'3E7A8C');swin(s,xf+sg*.04,1.75*k,z-.65*k,.26*k,sg);swin(s,xf+sg*.10,1.75*k,z+.65*k,.26*k,sg);s.frus(R*1.15,.15*k,2.6*k,3.7*k,flat('FF8A72'),None,n=12,o=(x,0,z))
    P=[(x+(1.0 if i%2==0 else .42)*.75*k*math.sin(i/10*6.283),3.95*k+(1.0 if i%2==0 else .42)*.75*k*math.cos(i/10*6.283),z+.1) for i in range(10)]
    for i in range(10):s.poly([(x,3.95*k,z+.14),P[i],P[(i+1)%10]],[(0,0)]*3,flat('FFC94A'),(0,0,1),two=True)
def coral(s,x,z,k,c,sd):
    q=random.Random(sd)
    def br(p,d,l,w,n):
        e=p+d*l;s.rod(tuple(p),tuple(e),w,flat(c));s.box(e[0]-w*1.1,e[1]-w*1.1,e[2]-w*1.1,e[0]+w*1.1,e[1]+w*1.1,e[2]+w*1.1,flat(rgb(c)*1.18))
        if n:
            for _ in range(2):v=d+np.array([q.uniform(-.7,.7),q.uniform(-.1,.35),q.uniform(-.4,.4)]);br(e,v/np.linalg.norm(v),l*.72,w*.78,n-1)
    for _ in range(2):d=np.array([q.uniform(-.3,.3),1,q.uniform(-.2,.2)]);br(np.array([x,0,z],float),d/np.linalg.norm(d),.85*k,.14*k,2)
def kelp(s,x,z,h,c,sd):
    q=random.Random(sd);ph=q.uniform(0,6);px,py=x,0
    for i in range(int(h/.42)):
        nx=x+.22*math.sin(ph+i*.7);ny=py+.42;w=.13*(1-i*.42/h*.6);s.poly([(px-w,py,z),(px+w,py,z),(nx+w*.9,ny,z),(nx-w*.9,ny,z)],[(0,0)]*4,flat(rgb(c)*(1.1 if i%2 else .95)),(0,0,1),two=True);d=1 if i%2 else -1;s.poly([(nx,ny-.1,z),(nx+d*.45,ny+.12,z+.05),(nx,ny+.16,z)],[(0,0)]*3,flat(rgb(c)*1.18),(0,0,1),two=True);px,py=nx,ny
def jelly(s,x,y,z,k,c):
    front(s,x-1.0*k,x+1.0*k,y-.9*k,y+1.0*k,z-.3*k,soft(c,14,14,.45),emi=1,a=.99);s.ball(.5*k,flat(c),n=10,m=4,o=(x,y,z),y0=0,a=.75,emi=1.12,cast=False);s.frus(.53*k,.50*k,-.05*k,.04*k,flat(rgb(c)*1.2),None,n=10,o=(x,y,z),emi=1.2,a=.85,cast=False)
    for i in range(5):
        t=i/5*6.283;px,py,pz=x+.33*k*math.cos(t),y,z+.33*k*math.sin(t)
        for j in range(3):nx=px+.09*k*math.sin(j*2+t);s.rod((px,py,pz),(nx,py-.32*k,pz),.024*k,flat(c),emi=1.2,cast=False);px,py=nx,py-.32*k
    for sg in(-1,1):s.box(x+sg*.17*k-.04*k,y+.14*k,z+.44*k,x+sg*.17*k+.04*k,y+.26*k,z+.50*k,flat('4A2A5C'),emi=1,cast=False)
def seg_sea(s,v):
    r=random.Random(80+v);road=tex(16,16,lambda x,y:rgb('8FB6C4')*(.80 if y in(0,8) or x==(0 if y<8 else 8) else 1.07 if y in(1,9) else 1));wv=tex(16,16,lambda x,y:rgb('EBCF96')*(.92 if (y+[0,0,1,1,2,2,1,1][x%8])%8==0 else 1))
    skirt(s,(-RW,RW,0,'78A0B0'),(3.3,17,.05,'CDB27C'));ground(s,-RW-.08,RW+.08,road,k=12);dashes(s,'F4FFFF',.85)
    for sg in(-1,1):
        ground(s,*sorted((sg*RW,sg*17)),wv,y=.05,k=6);face(s,sg,sg*RW,0,-L,-.02,.05,flat('E3C78E'),cast=False)      # обрез песка: без него под краем видно пустоту
        for q in range(16):s.box(sg*3.42-.14,0,-q-.62,sg*3.42+.14,r.uniform(.12,.2),-q-.38,flat(r.choice(['FFD9E4','FFF3DC','F2B8C8','CFE8F2'])))
    for _ in range(9):x,z=r.uniform(-3,3),r.uniform(-15,-1);w,l=r.uniform(.25,.8),r.uniform(.06,.12);s.poly([(x-w,.014,z),(x,.014,z+l),(x+w,.014,z),(x,.014,z-l)],[(0,0)]*4,flat('F2FFF6'),(0,1,0),emi=1.0,a=.4,two=True,cast=False)
    A=[('FFB8CE','FF9ABC'),('A8D8F2','8CC4EA'),('FFE0A8','FFCC86'),('CDB8F2','B49CEA')];B=['C98A5A','D69A66','B0789C','A88060']
    for j,sg in enumerate((-1,1)):
        k=.95+.1*((v+j)%3);first=(v+j)%2==0;(shell if first else barrel)(s,sg,-4.0,k,*(A[(v+j)%4] if first else (B[(v+j)%4],)));(barrel if first else shell)(s,sg,-11.8,k,*((B[(v*2+j)%4],) if first else A[(v*3+j+1)%4]))
        coral(s,sg*4.35,-7.6,.9,['FF6E8C','FF9A4A','E86AD0','FFB03A'][(v+j*2)%4],v*5+j+3);coral(s,sg*4.4,-15.4,1.0,['FFB03A','E86AD0','FF7A5A','FF6E8C'][(v+j)%4],v*5+j+13)
        for q in range(5):kelp(s,sg*(r.uniform(3.9,4.8) if q%2 else r.uniform(7.6,9.5)),-1-q*3.3,r.uniform(1.8,3.6),r.choice(['3FA876','2E8C70','68C06A']),v*9+q+j*30)
        jelly(s,sg*3.75,2.8+.2*((v+j)%2),-2.2-j*3,.75,[MG,'7CF2EE','B79CFF',YE][(v+j)%4]);jelly(s,sg*3.8,3.0,-9.6-j*3,.8,['7CF2EE',YE,'FF8AC0','B79CFF'][(v*2+j)%4])
    if v==1:
        for sg in(-1,1):
            for i in range(7):t0,t1=i/14*math.pi,(i+1)/14*math.pi;s.rod((sg*4.1*math.cos(t0),4.6*math.sin(t0),-8),(sg*4.1*math.cos(t1),4.6*math.sin(t1),-8),.24,flat('FF8AA0' if i%2 else 'FFA8B8'))
    s.lamps=[(sg*3.4,2.4,z,c,3.4) for sg,z,c in((-1,-2.2,(.5,.22,.4)),(1,-5.2,(.2,.5,.5)),(-1,-9.6,(.2,.5,.5)),(1,-12.6,(.5,.45,.2)))]
SEG={'city':seg_city,'neon':seg_neon,'space':seg_space,'sea':seg_sea};NSEG=4
