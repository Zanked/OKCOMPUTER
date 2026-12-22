"""«Котик-курьер»: всё, что стоит и едет по дороге, котики, бонусы и небо. Начало координат — середина переднего края внизу."""
from courier_scene import *
A_DN=['..###..','..###..','..###..','#######','.#####.','..###..','...#...']
def stripes(a,b,k=8):return tex(16,16,lambda x,y:rgb(a) if (x+y)//k%2 else rgb(b))
def posts(s,h,c,cap,x=1.02,e=0):
    for q in(-x,x):bx(s,q-.09,0,-.09,q+.09,h,.09,c,emi=e and 1,cast=not e);bx(s,q-.12,h,-.12,q+.12,h+.12,.12,cap,emi=1.2 if e else 1.03,cast=False);bx(s,q-.16,0,-.16,q+.16,.10,.16,rgb(c)*.8,emi=e and 1)
def arrow(s,y,c,bg,z=.12,e=1.1,k=.52):t=art_t(A_DN,{'#':c},bg,2);front(s,-k/2,k/2,y-k/2,y+k/2,z,t,emi=e);bx(s,-k/2,y-k/2,-.02,k/2,y+k/2,z-.01,rgb(bg)*.8,emi=1 if e else 0)
def low_city(s):posts(s,.55,'5A5278','FFC94A',.78);bx(s,-1.0,.36,-.06,1.0,.76,.06,stripes('F2566B','FFF6F0',4))
def high_city(s):posts(s,2.3,'5A5278','FFC94A',1.06);bx(s,-1.06,1.2,-.07,1.06,1.55,.07,stripes('F2566B','FFF6F0',4));bx(s,-1.06,2.05,-.05,1.06,2.2,.05,'5A5278');arrow(s,1.80,'FFFFFF','E8862E')
def wood(c):
    def f(a,b):
        k=rgb(c)
        if a in(0,1,14,15) or b in(0,1,14,15):return k*1.14
        if a in(2,13) or b in(2,13):return k*.72
        return k*1.10 if abs(a-b)<2 else k*(.86 if a%4==0 else .97)
    return tex(16,16,f)
def crate3(s,f):f(-.48,0,-.5,.94,.10);f(.50,0,-.55,.88,-.14);f(.02,.94,-.5,.90,.12)
def block_city(s):t=wood('C98F55');crate3(s,lambda x,y,z,k,a:s.box(-k/2,0,-k/2,k/2,k,k/2,t,M=ry(a),o=(x,y,z),k=16/k))
def cab(s,x0,x1,y0,y1,z0,z1,t,**k):bx(s,x0,y0,z0,x1,y1,z1,t,**k)
LEN=7.2;TOP=1.9
def wheels(s,x,zs,r=.30,c='2A2440'):
    for z in zs:
        for sg in(-1,1):s.frus(r,r,-.10,.10,flat(c),flat('B8B4CC'),flat('B8B4CC'),n=10,M=rz(math.pi/2),o=(sg*x,r,z))
def long_city(s):
    """фургон: сзади ворота с рыбкой, по крыше можно ехать"""
    c='F6F0FA';t=tex(16,16,lambda x,y:rgb(c)*(.90 if x%8==0 else 1));bx(s,-1.0,.45,-5.3,1.0,TOP,0,t,k=8,top=stripes('E9E2F2','F6F0FA',8));bx(s,-1.02,.78,-5.32,1.02,1.02,-.0,'F2566B');bx(s,-.96,.30,-LEN+.1,.96,.45,-.05,'5A5278');bx(s,-.95,.45,-LEN,.95,1.62,-5.34,'F2566B');bx(s,-.80,1.05,-LEN-.02,.80,1.52,-LEN+.1,'A8E0F6');bx(s,-1.0,TOP-.06,-5.3,1.0,TOP+.0,0,'FFC94A')
    p=Px(30,20,c);p.r(0,0,30,1,'C9BFD8').r(14,0,1,20,'C9BFD8').r(0,19,30,1,'C9BFD8');p.im.alpha_composite(to_im(art_t(['..#####..o','.#######oo','#k######.o','.#######oo','..#####..o'],{'#':'FFC23A','o':'F29A1F','k':'3A2A10'})),(3,4));p.r(16,4,11,7,'F2566B').r(18,6,7,3,'FFFFFF').r(11,14,2,3,'8A80A8').r(17,14,2,3,'8A80A8');front(s,-.98,.98,.47,TOP-.08,.01,p.t())
    for q in(-.85,.7):front(s,q,q+.15,.33,.44,.0,flat('FF5A5A'),emi=1.15)
    wheels(s,.88,(-1.2,-4.4,-6.4))
def ramp(s,c1,c2,edge,e=0):
    """скат: от земли спереди (z=0) до высоты TOP на длине 3.2"""
    l=3.2;t=tex(16,16,lambda x,y:(rgb(c1) if y%8>1 else rgb(c2)));n=np.array([0,l,TOP]);n=n/np.linalg.norm(n);v=int(math.hypot(l,TOP)*9);s.poly([(-.95,TOP,-l),(.95,TOP,-l),(.95,.03,0),(-.95,.03,0)],[(0,0),(17,0),(17,v),(0,v)],t,n,emi=e and .95)
    for sg in(-1,1):s.poly([(sg*.95,0,0),(sg*.95,TOP,-l),(sg*.95,0,-l)][::sg],[(0,0)]*3,flat(rgb(c1)*.75),(sg,0,0),emi=e and .8,two=True);s.rod((sg*.95,.06,0),(sg*.95,TOP+.03,-l),.05,flat(edge),emi=e and 1.25)
    w=.5
    for k in range(3):
        q=lambda x,d:(x,(.55+k*.5+d)/l*TOP+.045,-(.55+k*.5+d))
        for sg in(-1,1):s.poly([q(0,.34),q(sg*w,0),q(sg*w,.16),q(0,.50)],[(0,0)]*4,flat(edge),n,emi=1.1,two=True,cast=False)
def car(s,c,c2,hover=False,glow=None):
    """встречная машинка: мордой к нам (+z)"""
    e=.95 if hover else 0;y=.30;bx(s,-.88,y,-2.6,.88,y+.50,0,c,emi=e);bx(s,-.74,y+.50,-2.2,.74,y+1.05,-.75,c2,emi=e);bx(s,-.66,y+.55,-.76,.66,y+.98,-.66,'BFE8F6',emi=e);bx(s,-.76,y+.54,-2.0,.76,y+.96,-1.0,'8CC8E8',emi=e)
    for sg in(-1,1):s.box(sg*.58-.17,y+.17,-.02,sg*.58+.17,y+.40,.05,flat('FFF6C0'),emi=1.25,cast=False);s.prism([(-.16,-.10),(.16,-.10),(.16,.10),(-.16,.10)][::-1],0,.30,flat(c),None,pts1=[(-.02,-.02),(.02,-.02),(.02,.02),(-.02,.02)][::-1],o=(sg*.52,y+1.05,-1.4),emi=e)
    bx(s,-.30,y+.10,-.0,.30,y+.24,.04,'3A2A5C',emi=e)
    if hover:bx(s,-.78,y-.10,-2.4,.78,y-.02,-.2,glow,emi=1.3,cast=False);front(s,-1.3,1.3,-.1,.9,-1.2,soft(glow,14,10,.5),emi=1,a=.99)
    else:wheels(s,.80,(-.55,-2.05),.28)
def car_city(s):car(s,'FFC93A','FFF0C0');bx(s,-.3,1.35,-1.6,.3,1.55,-1.2,'3A2A5C');front(s,-.28,.28,1.37,1.53,-1.19,art_t(['.#.#.#.','#.#.#.#'],{'#':'FFFFFF'},'3A2A5C'))
def vacuum(s,k=1,c='D6DBEA',c2='F2F4FA',g=GR,z=-.6,mad=False,e=0):
    s.frus(.56*k,.56*k,.06*k,.32*k,flat(c),flat(c2),n=14,o=(0,0,z),emi=e);s.frus(.585*k,.585*k,.12*k,.19*k,flat(g),None,n=14,o=(0,0,z),emi=1.25,cast=False);s.frus(.24*k,.20*k,.32*k,.42*k,flat(rgb(c)*.8),flat(rgb(c)*.9),n=10,o=(0,0,z),emi=e);d=z+.50*k
    for sg in(-1,1):
        bx(s,sg*.21*k-.09*k,.33*k,d-.06*k,sg*.21*k+.09*k,.56*k,d+.02*k,'2A2440',emi=e and 1);bx(s,sg*.21*k-.05*k,.37*k,d+.02*k,sg*.21*k+.05*k,.51*k,d+.04*k,'FF5A5A' if mad else g,emi=1.3,cast=False)
        if mad:s.rod((sg*.36*k,.64*k,d),(sg*.08*k,.52*k,d+.02),.05*k,flat('2A2440'))
def side_city(s):vacuum(s)
# ---- неон
def low_neon(s):
    posts(s,.80,'4A3E86',YE,1.0,1)
    for y in(.22,.46,.70):bx(s,-.90,y-.035,-.035,.90,y+.035,.035,MG,emi=1.4,cast=False)
    front(s,-1.1,1.1,-.1,1.0,-.05,soft(MG,20,10,.5),emi=1,a=.99)
def high_neon(s):
    posts(s,2.4,'4A3E86',CY,1.06,1)
    for y in(1.22,1.50,1.78,2.06):bx(s,-.95,y-.035,-.035,.95,y+.035,.035,CY,emi=1.35,cast=False)
    front(s,-1.2,1.2,.95,2.4,-.05,soft(CY,20,12,.5),emi=1,a=.99);arrow(s,1.70,'FFFFFF','2A2A7A')
def ncrate(s,x,y,z,k,a,c):
    M=ry(a);o=(x,y,z);s.box(-k/2,0,-k/2,k/2,k,k/2,flat('2E2660'),M=M,o=o,emi=.9);e=.05*k
    for p in(-1,1):
        for q in(-1,1):
            for v in((p*k/2-e,0,q*k/2-e,p*k/2+e,k,q*k/2+e),(-k/2,k*(p+1)/2-e,q*k/2-e,k/2,k*(p+1)/2+e,q*k/2+e),(p*k/2-e,k*(q+1)/2-e,-k/2,p*k/2+e,k*(q+1)/2+e,k/2)):s.box(*v,flat(c),M=M,o=o,emi=1.2,cast=False)
    t=art_t(PAW,{'#':c});w=k*.26;P=np.array([(-w,k*.72,k/2+.02),(w,k*.72,k/2+.02),(w,k*.28,k/2+.02),(-w,k*.28,k/2+.02)])@M.T+np.array(o);h_,w_=t.shape[:2];s.poly(P,[(0,0),(w_,0),(w_,h_),(0,h_)],t,M@np.array([0,0,1.]),emi=1.2,cast=False)
def block_neon(s):crate3(s,lambda x,y,z,k,a:ncrate(s,x,y,z,k,a,(CY,VI,MG)[0 if x<0 else 1 if y==0 else 2]))
def long_neon(s):
    c='3A3080';t=tex(16,16,lambda x,y:rgb(c)*(.86 if x%8==0 else 1));bx(s,-.98,.42,-LEN,.98,TOP,0,t,k=6,emi=.95,top=stripes('4A3E9A','54489E',8))
    for sg in(-1,1):
        bx(s,sg*.98-.04,TOP-.05,-LEN,sg*.98+.04,TOP+.05,0,CY,emi=1.25,cast=False);bx(s,sg*1.0,1.0,-LEN+.4,sg*.99,1.55,-.5,'FFD98A' if sg<0 else 'FF9CD6',emi=1.0,cast=False)
        for q in(-.6,-LEN+1.0):s.frus(.30,.34,.10,.40,flat('241C50'),None,flat(MG),n=10,o=(sg*.62,0,q),emi=1.1)
    bx(s,-.98,TOP-.05,-.05,.98,TOP+.05,.03,CY,emi=1.25,cast=False);p=Px(30,20,'241C50');p.r(0,0,30,1,MG).r(0,19,30,1,MG).r(0,0,1,20,MG).r(29,0,1,20,MG);p.text(15,3,'МЯУ',YE,font='p8',center=True);p.im.alpha_composite(to_im(art_t(PAW,{'#':CY})),(12,12));front(s,-.95,.95,.5,TOP-.1,.01,p.t(),emi=1.12);front(s,-1.4,1.4,-.3,.6,.05,soft(MG,20,10,.45),emi=1,a=.99)
def car_neon(s):car(s,'E8468C','5A2A8C',True,CY)
def side_neon(s):vacuum(s,g=CY,c='8C86C8',c2='B0AAE8',e=.95)
# ---- космос
def low_space(s):
    posts(s,.62,'8088C4',GR,.95);bx(s,-.88,.18,-.05,.88,.26,.05,GR,emi=1.3,cast=False);bx(s,-.88,.46,-.05,.88,.54,.05,GR,emi=1.3,cast=False);front(s,-1.1,1.1,-.1,.85,-.06,soft(GR,20,10,.45),emi=1,a=.99)
def high_space(s):
    posts(s,2.4,'8088C4',YE,1.06);t=tex(16,16,lambda x,y:rgb('C9CFE8')*(.8 if x%8==0 else 1));s.rod((-1.06,1.42,0),(1.06,1.42,0),.20,t);s.rod((-1.06,2.05,0),(1.06,2.05,0),.10,flat('F2566B'));arrow(s,1.80,'FFFFFF','C8386A',.24);bx(s,-1.0,1.20,-.03,1.0,1.24,.03,YE,emi=1.25,cast=False)
def block_space(s):rock(s,0,.92,-.75,.98,21,'A08AA0',1.02,2)
def long_space(s):
    t=tex(16,16,lambda x,y:rgb('D8DCEE')*(.84 if x%8==0 or y%8==0 else 1));bx(s,-.98,.30,-LEN,.98,TOP,0,t,k=6,top=pad_t('7E86BC'));bx(s,-1.0,.82,-LEN,1.0,1.0,0,'F2A03A')
    for sg in(-1,1):bx(s,sg*.98-.04,TOP-.05,-LEN,sg*.98+.04,TOP+.05,0,GR,emi=1.25,cast=False);[s.box(sg*.99-.03,1.15,q-.25,sg*.99+.03,1.55,q+.25,flat('8CE8FF'),emi=1.1,cast=False) for q in(-1.2,-2.9,-4.6,-6.2)]
    bx(s,-.98,TOP-.05,-.05,.98,TOP+.05,.03,GR,emi=1.25,cast=False);p=Px(30,20,'C2C8E2');p.r(0,0,30,1,'8A90B8').r(0,19,30,1,'8A90B8').r(3,3,11,14,'9AA2C8').r(16,3,11,14,'9AA2C8').r(12,9,2,3,'F2566B').r(16,9,2,3,'F2566B').r(5,5,7,4,'8CE8FF').r(18,5,7,4,'8CE8FF');front(s,-.95,.95,.35,TOP-.1,.01,p.t());bx(s,-.9,0,-LEN+.2,.9,.30,-.2,'4A5088')
def car_space(s):ufo(s,0,.55,-1.0,.62,False)
def side_space(s):rock(s,0,.60,-.6,.60,45,'B0907C',1,2)
# ---- под водой
def low_sea(s):
    for x,k,c,d in((-.62,.55,'FF6E8C',3),(0,.62,'FFB03A',7),(.62,.55,'E86AD0',9)):coral(s,x,-.05,k,c,d)
    for x in(-.9,-.3,.3,.9):s.box(x-.22,0,-.22,x+.22,.20,.16,flat('B8A8C8'))
def high_sea(s):
    posts(s,2.5,'9A6A48','FFE27A',1.06);s.rod((-1.06,2.35,0),(1.06,2.35,0),.07,flat('B8845A'))
    for i in range(9):x=-.96+i*.24;s.rod((x,2.35,0),(x,1.18+.10*abs(math.sin(i*1.3)),0),.022,flat('F0E4C8'))
    for j in range(4):y=1.28+j*.26;s.rod((-.98,y,0),(.98,y,0),.020,flat('F0E4C8'))
    arrow(s,1.80,'FFFFFF','2E8CA8');[s.box(x-.09,1.10,-.09,x+.09,1.26,.09,flat('F2566B')) for x in(-.75,-.25,.25,.75)]
def chest(s,x,z,k,yaw=0,y=0):
    M=ry(yaw);o=(x,y,z);w=tex(16,16,lambda X,Y:rgb('A8683A')*(.8 if Y%5==0 else 1));s.box(-.6*k,0,-.4*k,.6*k,.55*k,.4*k,w,M=M,o=o);s.box(-.64*k,.52*k,-.44*k,.64*k,.62*k,.44*k,flat('E8B84A'),M=M,o=o);R=M@rx(-.75);s.box(-.6*k,0,0,.6*k,.32*k,.8*k,w,M=R,o=tuple(np.array(o)+M@np.array([0,.6*k,-.4*k])));s.box(-.52*k,.55*k,-.34*k,.52*k,.72*k,.34*k,flat('FFD84A'),M=M,o=o,emi=1.05)
    for a,b,c in((-.3,.1,'FF6E8C'),(.1,.2,'7CF2EE'),(.32,-.05,'B79CFF')):p=np.array(o)+M@np.array([a*k,.74*k,b*k]);s.box(p[0]-.09*k,p[1]-.06*k,p[2]-.09*k,p[0]+.09*k,p[1]+.10*k,p[2]+.09*k,flat(c),emi=1.1)
    s.box(-.1*k,.35*k,.40*k,.1*k,.6*k,.47*k,flat('E8B84A'),M=M,o=o)
def block_sea(s):t=wood('B0825A');s.box(-.95,0,-1.05,.95,.80,-.10,t,k=16/.9);s.box(-.97,.36,-1.07,.97,.46,-.08,flat('D8A24A'));chest(s,0,-.55,1.25,.08,.80)
def long_sea(s):
    """подлодка с ровной палубой"""
    c='FF9A3C';n=10
    for z0,z1,r0,r1 in((0,-.7,.62,.92),(-.7,-LEN+.7,.92,.92),(-LEN+.7,-LEN,.92,.6)):
        for i in range(n):
            t0,t1=i/n*6.283,(i+1)/n*6.283;f=lambda r,t,z:(r*math.cos(t),1.0+r*.86*math.sin(t),z);P=[f(r1,t0,z1),f(r1,t1,z1),f(r0,t1,z0),f(r0,t0,z0)];nn=np.array([math.cos((t0+t1)/2),math.sin((t0+t1)/2),0.]);s.poly(P,[(0,0)]*4,flat(rgb(c)*(1 if i<n/2 else .92)),nn)
    s.poly([(.62*math.cos(i/n*6.283),1.0+.53*math.sin(i/n*6.283),0) for i in range(n)],[(0,0)]*n,flat('FFC27A'),(0,0,1));bx(s,-.92,1.62,-LEN+.2,.92,TOP,-.0,tex(16,16,lambda x,y:rgb('C98A5A')*(.85 if x%4==0 else 1)),k=8);front(s,-.30,.30,.72,1.30,.02,art_t(['.####.','#cccc#','#cwcc#','#cccc#','#cccc#','.####.'],{'#':'D8A24A','c':'8CE8FF','w':'FFFFFF'}),emi=1.0)
    for sg in(-1,1):bx(s,sg*.92-.05,TOP-.06,-LEN+.2,sg*.92+.05,TOP+.05,0,'FFF3DC');[s.frus(.24,.24,0,.06,flat('D8A24A'),flat('8CE8FF'),n=10,M=rz(-sg*math.pi/2),o=(sg*.90,1.05,q)) for q in(-1.8,-3.6,-5.4)];bx(s,sg*.5-.2,0,-LEN+1,sg*.5+.2,.25,-1,'B0567E')
def car_sea(s):
    """рыба-шар навстречу"""
    c='FFB84A';s.ball(.80,tex(16,16,lambda x,y:rgb(c) if y<9 else rgb('FFF0C8')),n=12,m=7,o=(0,.95,-.95));r=random.Random(3)
    for i in range(26):v=1-2*(i+.5)/26;a=i*2.4;h=math.sqrt(1-v*v);d=np.array([h*math.cos(a),v,h*math.sin(a)]);p=np.array([0,.95,-.95]);d[2]<.75 and s.rod(tuple(p+d*.76),tuple(p+d*1.0),.035,flat('E8862E'))
    for sg in(-1,1):s.box(sg*.34-.15,1.05,-.32,sg*.34+.15,1.38,-.20,flat('FFFFFF'),emi=1);s.box(sg*.32-.07,1.10,-.21,sg*.32+.08,1.28,-.17,flat('2A1A3C'),emi=1);s.poly([(sg*.75,1.15,-1.0),(sg*1.12,1.35,-1.3),(sg*1.08,.75,-1.3)],[(0,0)]*3,flat('F29A3A'),(0,0,1),two=True)
    s.box(-.13,.74,-.20,.13,.86,-.10,flat('E86A5A'))
def side_sea(s):
    """краб"""
    c='F2566B';s.box(-.46,.22,-.90,.46,.58,-.30,flat(c));s.box(-.36,.56,-.82,.36,.66,-.38,flat(rgb(c)*1.12))
    for sg in(-1,1):
        s.rod((sg*.18,.62,-.42),(sg*.20,.92,-.40),.05,flat(c));s.box(sg*.20-.11,.86,-.50,sg*.20+.11,1.06,-.30,flat('FFFFFF'),emi=1);s.box(sg*.20-.05,.90,-.31,sg*.20+.05,1.01,-.27,flat('2A1A3C'),emi=1);s.rod((sg*.44,.45,-.45),(sg*.72,.70,-.35),.08,flat(c));s.box(sg*.74-.19,.68,-.50,sg*.74+.19,1.02,-.20,flat(rgb(c)*1.1));s.box(sg*.74-.05,.88,-.52,sg*.74+.05,1.04,-.18,flat('8A2A44'))
        for q in(-.40,-.60,-.80):s.rod((sg*.42,.32,q),(sg*.74,.02,q-.02),.05,flat(rgb(c)*.85))
    s.box(-.12,.34,-.30,.12,.40,-.28,flat('8A2A44'))
RAMP={'city':('C08850','A87040','FFC94A',0),'neon':('3A2E8C','2A2270',MG,1),'space':('7E86BC','6870A8',GR,0),'sea':('C98A5A','A8683A','FFF3DC',0)}
KINDS=('low','high','block','long','car','side')
def thing(kind,m):return (lambda s:ramp(s,*RAMP[m])) if kind=='ramp' else globals()[f'{kind}_{m}']
# ================================================================ общее для всех карт
def fish(s,k=1):
    g,d,w='FFD23F','F29A1F','FFF3B0'
    for b,c in(((-.24,-.12,-.05,.14,.12,.05),g),((-.16,-.17,-.05,.06,.17,.05),g),((.14,-.05,-.05,.2,.05,.05),d),((.2,-.17,-.05,.28,.17,.05),d),((-.2,.0,-.06,-.14,.06,.06),'4A2A10'),((-.12,.06,-.06,.04,.11,.06),w)):s.box(*[v*k*1.15 for v in b],flat(c),emi=1.03 if c!='4A2A10' else 1)
def bubble(s):s.ball(.46,flat('CFEFFF'),n=14,m=8,a=.22,emi=1.1,cast=False);s.box(-.24,.18,.30,-.10,.30,.34,flat('FFFFFF'),a=.8,emi=1,cast=False)
def parcel(s):s.box(-.30,-.24,-.30,.30,.24,.30,tex(16,16,lambda x,y:rgb('F2566B') if x in(7,8) or y in(7,8) else rgb('D6A66C')),k=16/.6);s.box(-.16,.24,-.05,.16,.36,.05,flat('F2566B'))
def zone(s):
    """круг доставки на дорожке: кольцо и столб света"""
    n=20
    for r0,r1,a in((.80,.96,.99),(0,.80,.30)):
        for i in range(n):
            t0,t1=-i/n*6.283,-(i+1)/n*6.283;P=[(r1*math.cos(t0),0,r1*math.sin(t0)),(r1*math.cos(t1),0,r1*math.sin(t1)),(r0*math.cos(t1),0,r0*math.sin(t1)),(r0*math.cos(t0),0,r0*math.sin(t0))];s.poly(P if r0 else P[:3],[(0,0)]*(4 if r0 else 3),flat('FFFFFF'),(0,1,0),emi=1,a=a,cast=False)
def beam(s):
    t=np.zeros((16,2,4),np.float32);t[...,:3]=255;t[...,3]=(np.linspace(0,1,16)**1.6*150)[:,None];n=14
    for i in range(n):t0,t1=-i/n*6.283,-(i+1)/n*6.283;s.poly([(.94*math.cos(t0),2.6,.94*math.sin(t0)),(.94*math.cos(t1),2.6,.94*math.sin(t1)),(.94*math.cos(t1),0,.94*math.sin(t1)),(.94*math.cos(t0),0,.94*math.sin(t0))],[(0,0),(2,0),(2,16),(0,16)],t,(math.cos(t0),0,math.sin(t0)),emi=1,a=.99,cast=False)
def shadow(s):
    yy,xx=np.mgrid[0:24,0:24];d=np.hypot(xx-11.5,yy-11.5)/12;t=np.zeros((24,24,4),np.float32);t[...,:3]=(30,18,52);t[...,3]=np.round(np.clip(1.15-d,0,1)**.8*22)*5.2*np.where(d<1,1,0);s.poly([(-1,0,-1),(1,0,-1),(1,0,1),(-1,0,1)],[(0,0),(24,0),(24,24),(0,24)],t,(0,1,0),emi=1,a=.99,cast=False)
def shadow_long(s):
    t=np.zeros((40,16,4),np.float32);t[...,:3]=(30,18,52);yy,xx=np.mgrid[0:40,0:16];e=np.minimum(np.minimum(xx+.5,15.5-xx)/3.5,np.minimum(yy+.5,39.5-yy)/3.5);t[...,3]=np.round(np.clip(e,0,1)*20)*5.4;s.poly([(-1.3,0,-LEN-.4),(1.3,0,-LEN-.4),(1.3,0,.3),(-1.3,0,.3)],[(0,0),(16,0),(16,40),(0,40)],t,(0,1,0),emi=1,a=.99,cast=False)
def portal(s):
    n=22;R=4.5
    P=[(R*math.cos(i/n*2*math.pi),2.6+R*math.sin(i/n*2*math.pi),0) for i in range(n+1)]
    for a,b in zip(P,P[1:]):s.rod(a,b,.22,flat('FFFFFF'),emi=1.05,cast=False)
def swirl(s):
    """закрученный свет внутри портала, вращается вокруг середины"""
    n=128;yy,xx=np.mgrid[0:n,0:n]+.5;d=np.hypot(xx-n/2,yy-n/2)/(n/2);a=np.arctan2(yy-n/2,xx-n/2);v=np.sin(a*3+d*9)*.5+.5;v=np.floor(v*5)/5;t=np.zeros((n,n,4),np.float32);t[...,:3]=rgb('8A4CF2')*(1-v[...,None])+rgb('FFD0F6')*v[...,None];w=np.clip(1-d*2.2,0,1)[...,None];t[...,:3]=t[...,:3]*(1-w)+255*w;t[...,3]=np.where(d<.99,235,0);s.poly([(-4.5,4.5,0),(4.5,4.5,0),(4.5,-4.5,0),(-4.5,-4.5,0)],[(0,0),(n,0),(n,n),(0,n)],t,(0,0,1),emi=1,a=.99,cast=False)
def chaser(s):
    """робот-пылесос «Вжух»: большой, сердитый, с мешком"""
    vacuum(s,2.3,'C2384E','E0566A','FFC94A',-1.4,True);s.frus(.42,.30,.95,1.35,flat('5A5278'),flat('6E6690'),n=10,o=(0,0,-1.6));s.box(-.12,1.35,-1.72,.12,1.75,-1.48,flat('FF5A5A'),emi=1.3)
def brush(s):
    for i in range(6):t=i/6*6.283;s.rod((0,.10,0),(.62*math.cos(t),.05,.62*math.sin(t)),.045,flat('FFC94A' if i%2 else '5A5278'))
def stand(s):rock(s,0,-.62,0,.95,51,'8A7A9E',1.1,1)
def rockets(s,scale=1.6/32):
    for sg in(-1,1):s.box(sg*.30-.11,.12,-.1,sg*.30+.11,.34,.62,flat('E8ECF6'));s.box(sg*.30-.13,.10,.56,sg*.30+.13,.36,.66,flat('F2566B'));s.box(sg*.30-.09,.14,-.22,sg*.30+.09,.32,-.1,flat('F2566B'))
def flame(s):
    for l,w,c,e in((1.25,.10,'FF7A3C',1.2),(.85,.075,'FFC84A',1.3),(.45,.05,'FFFFFF',1.4)):s.poly([(-w,0,0),(w,0,0),(0,.03,l)],[(0,0)]*3,flat(c),(0,1,0),emi=e,two=True,cast=False);s.poly([(0,w,0),(0,-w,0),(0,.03,l)],[(0,0)]*3,flat(c),(1,0,0),emi=e,two=True,cast=False)
def tanks(s):
    for sg in(-1,1):s.box(sg*.31-.11,.62,.18,sg*.31+.11,1.12,.40,flat('FFB43A'));s.box(sg*.31-.06,1.12,.22,sg*.31+.06,1.22,.34,flat('6A5A8C'))
def helmet(s,scale=1.6/32):
    R=9.6*scale;s.ball(R,flat('CFEFFF'),n=14,m=8,a=.20,emi=1.1,cast=False);s.frus(6.6*scale,7.4*scale,-9.4*scale,-7.6*scale,flat('E8ECF6'),flat('E8ECF6'),n=14,o=(0,1.2*scale,0))
    for a,b,q in((-.55,.45,.2),(-.42,.62,.13)):s.box(a*R,b*R,.7*R,(a+q)*R,(b+q*.8)*R,.72*R,flat('FFFFFF'),a=.8,emi=1,cast=False)
# ================================================================ небо
SW,SH_,HZ=820,500,215;OX,OY=(SW-600)//2,HZ-160                                                        # картинка; строка горизонта
def grad(cols,y1,h=SH_):
    b=np.zeros((h,SW,3));n=len(cols)-1;t=np.linspace(0,1,y1)*n;C=np.array([rgb(c) for c in cols]);i=np.minimum(t.astype(int),n-1);g=C[i]*(1-(t-i))[:,None]+C[i+1]*(t-i)[:,None];g=np.round(g/5)*5;b[:y1]=g[:,None];b[y1:]=g[-1];return b
def stars(b,n,upto,seed=1):
    r=random.Random(seed)
    for _ in range(n):
        x,y=r.randrange(SW),int(r.random()**1.2*upto);v=r.choice([150,200,255]);b[y,x]=np.maximum(b[y,x],np.array([v,v*.95,255])*r.uniform(.5,1))
        if r.random()<.08:
            for d in((0,1),(1,0),(0,-1),(-1,0)):
                if 0<=y+d[0]<len(b) and 0<=x+d[1]<SW:b[y+d[0],x+d[1]]=np.maximum(b[y+d[0],x+d[1]],150)
yy,xx=np.mgrid[0:SH_,0:SW]
SLEEP=[(-6,1),(-5,0),(-4,-1),(-3,-1),(-2,-1),(-1,-1),(0,-1),(1,-1),(2,-1),(3,-1),(4,0),(5,1)];MOUTH=[(-4,0),(-3,1),(-2,1),(-1,0),(0,-1),(1,0),(2,1),(3,1),(4,0)]
def sky_city():
    b=grad(['6FB0F2','8EC6F8','B4DCFA','F2DCEA','FFE4D6'],HZ);r=random.Random(4)
    for cx,cy,k in((-60,40,1.0),(90,58,1.1),(210,34,.8),(300,74,1.0),(430,44,1.2),(540,80,.9),(20,96,.7),(370,104,.6),(640,60,1.1),(150,-10,1.0),(480,-14,.8)):
        cx+=OX;cy+=OY
        for dx,dy,w,h in((-26,0,52,8),(-16,-7,30,8),(-2,-12,16,6)):x0,y0=int(cx+dx*k),int(cy+dy*k);b[y0:y0+int(h*k),max(0,x0):x0+int(w*k)]=255-(255-b[y0:y0+int(h*k),max(0,x0):x0+int(w*k)])*.12
        x0,y0=int(cx-26*k),int(cy+8*k);b[y0:y0+2,max(0,x0):x0+int(52*k)]=b[y0:y0+2,max(0,x0):x0+int(52*k)]*.3+np.array([222,232,250])*.7
    for lay,c,h0,h1 in((0,'E4C6E2',16,34),(1,'D4AAD2',8,24)):                # далёкий город
        x=0
        while x<SW:
            w=r.randrange(9,22);h=r.randrange(h0,h1);b[HZ-h:HZ,x:x+w]=rgb(c)
            if r.random()<.5:
                for q in range(w//2):b[HZ-h-q:HZ-h,x+q:x+w-q]=rgb(c)
            for wy in range(HZ-h+4,HZ-3,6):
                for wx in range(x+3,x+w-3,5):
                    if r.random()<.4:b[wy:wy+2,wx:wx+2]=rgb('FFF0D0')
            x+=w+r.randrange(0,3)
    b[HZ:]=rgb('EBC6D6');return b
def sky_neon():
    b=grad(['0E0830','1E1056','4A1A82','A03498','FF6E9E'],HZ);stars(b,330,HZ*.7,3);cx,cy,R=300+OX,HZ-38,44;sun=(xx-cx)**2+(yy-cy)**2<R*R
    for sg in(-1,1):ax=cx+sg*27;sun|=(yy>cy-R-14)&(yy<cy-R+29)&(np.abs(xx-ax-sg*(cy-R+29-yy)*.16)<(yy-(cy-R-14))*.42)
    sun&=yy<HZ;t=np.clip((yy-(cy-R-17))/(2*R+17),0,1)[...,None];sc=rgb('FFE27A')*(1-t)+rgb('FF3F96')*t;st=(yy>cy+2)&(((yy-cy)%9)<1+(yy-cy)/16);b=np.where((sun&~st)[...,None],sc,b)
    for sg in(-1,1):
        for dx,dy in SLEEP:b[cy-16-dy-1:cy-14-dy,cx+sg*20+dx]=rgb('B0306E')
    for a,c in MOUTH:b[cy-7+c:cy-5+c,cx+a]=rgb('B0306E')
    g=cv2.GaussianBlur(np.where(sun[...,None],sc,0).astype(np.float32),(0,0),14);b=255-(255-b)*(1-g/255*.55);m=b[2*HZ-np.arange(HZ,2*HZ)-1]*.62;b[HZ:2*HZ]=m;b[2*HZ:]=rgb('0A0620');return b  # отражение в мокрой дороге
def orb(b,cx,cy,R,cols,bands=None):
    d=np.hypot(xx-cx,yy-cy);m=d<R;nx,ny=(xx-cx)/R,(yy-cy)/R;nz=np.sqrt(np.clip(1-nx**2-ny**2,0,1));l=np.floor(np.clip(nx*-.5+ny*-.6+nz*.62,0,1)*6)/6;base=rgb(cols)*np.ones((SH_,SW,3))
    for y0,y1,c in bands or():z=(ny+.10*nx+.03*np.sin(nx*9)>y0)&(ny+.10*nx+.03*np.sin(nx*9)<y1);base=np.where(z[...,None],rgb(c),base)
    return m,np.where(m[...,None],base*(.42+.72*l)[...,None],b)
def rings(b,cx,cy,a,c,rot,back,L_):
    X=(xx-cx)*math.cos(rot)+(yy-cy)*math.sin(rot);Y=-(xx-cx)*math.sin(rot)+(yy-cy)*math.cos(rot)
    for a_,b_,w,cl in L_:q=(np.abs(np.hypot(X/a_,Y/b_)-1)<w)&((Y<0) if back else (Y>=0));b[q]=rgb(cl)*(.75 if back else 1)
def sky_space():
    b=grad(['0A0A2E','121046','1E1660','2E1E78','241868'],SH_);stars(b,980,SH_*1.0-2,8)
    for cx,cy,sx,sy,c,a,sd in((130,90,170,80,'8A3AC8',.62,1),(400,150,190,80,'2E7AC8',.5,2),(250,190,170,56,'E05AA8',.45,3),(540,60,100,70,'C84A9A',.45,6),(90,280,150,60,'5A3AC8',.45,7),(480,300,150,60,'8A3AC8',.4,9),(-30,30,150,70,'2E7AC8',.4,11),(660,240,140,80,'E05AA8',.35,12)):
        cx+=OX;cy+=OY
        r=np.random.RandomState(sd);n=np.zeros((SH_,SW),np.float32)
        for q in(8,16,32):n+=cv2.resize(r.rand(SH_//q+2,SW//q+2).astype(np.float32),(SW,SH_),interpolation=cv2.INTER_CUBIC)*q/32
        v=np.floor(np.clip((n/n.max()-.38)*2.1,0,1)*np.exp(-(((xx-cx)/sx)**2+((yy-cy)/sy)**2))*a*7)/7;b=b*(1-v[...,None])+rgb(c)*v[...,None]
    X,Y,R=430+OX,122+OY,44;L_=((84,19,.055,'FFE9C0'),(75,17,.04,'C88AE0'),(93,21,.03,'8CC8FF'));rings(b,X,Y+7,0,0,-.24,True,L_)
    for sg in(-1,1):ax=X+sg*30;e=(yy>Y-R-17)&(yy<Y-24)&(np.abs(xx-ax+sg*((Y-24)-yy)*-.12)<(yy-(Y-R-17))*.46);b[e]=rgb('F2A65A');e=(yy>Y-R-7)&(yy<Y-27)&(np.abs(xx-ax)<(yy-(Y-R-7))*.30);b[e]=rgb('FFB3C6')
    _,b=orb(b,X,Y,R,'FFC46E',[(-.62,-.42,'F2A04A'),(-.2,.02,'FFD98A'),(.34,.55,'F2A04A'),(.72,.86,'E8883C')])
    for sg in(-1,1):
        for dx,dy in SLEEP:b[Y-6+dy:Y-4+dy,X+sg*17+dx]=rgb('6A3A2A')
        b[Y+3:Y+6,X+sg*28-3:X+sg*28+4]=rgb('FF8FA8')
    for a,c in MOUTH:b[Y+4+c:Y+6+c,X+a]=rgb('6A3A2A')
    rings(b,X,Y+7,0,0,-.24,False,L_);m,b=orb(b,196+OX,104+OY,18,'FFE27A')
    for dx,dy,r_ in((-7,-4,3.8),(6,2,2.9),(-2,9,3.1),(8,-9,2.2),(-12,6,2)):b[(np.hypot(xx-196-OX-dx,yy-104-OY-dy)<r_)&m]=rgb('D8A83C')
    _,b=orb(b,536+OX,196+OY,13,'5AB4F2',[(-.5,-.1,'7CD88A'),(.2,.5,'7CD88A')]);_,b=orb(b,70+OX,190+OY,20,'FF9AC0',[(-.6,-.35,'FFC0D8'),(-.1,.15,'E87AA8')]);return b
def sky_sea():
    b=grad(['A8FAF2','66DCE6','3AB4D8','3496C8','4CB4D4'],HZ);g=np.floor(np.exp(-(((xx-310-OX)/170)**2+((yy+6)/(80+OY))**2))*8)/8;b=255-(255-b)*(1-g[...,None]*.8);p=Image.new('RGBA',(SW,SH_),(0,0,0,0));d=ImageDraw.Draw(p);cx,cy,k=236+OX,104+OY,.9;c1,c2,c3=(58,110,176,255),(196,226,244,255),(44,90,154,255);E=lambda a,b_,c,e,f:d.ellipse([cx+a*k,cy+b_*k,cx+c*k,cy+e*k],fill=f)
    d.polygon([(cx+44*k,cy-2*k),(cx+66*k,cy-20*k),(cx+84*k,cy-24*k),(cx+74*k,cy-8*k),(cx+86*k,cy+4*k),(cx+66*k,cy+2*k),(cx+46*k,cy+12*k)],fill=c1);E(-48,-22,56,24,c1);d.pieslice([cx-48*k,cy-20*k,cx+50*k,cy+24*k],20,172,fill=c2)
    for q in range(-34,30,8):d.line([(cx+q*k,cy+12*k),(cx+(q+6)*k,cy+20*k)],fill=(150,196,226,255))
    d.polygon([(cx-10*k,cy+10*k),(cx+12*k,cy+12*k),(cx+10*k,cy+34*k),(cx-2*k,cy+28*k)],fill=c3);d.rectangle([cx-33*k,cy-3*k,cx-29*k,cy+2*k],fill=(24,34,70,255));d.rectangle([cx-33*k,cy-3*k,cx-32*k,cy-2*k],fill=(255,255,255,255));d.rectangle([cx-40*k,cy+4*k,cx-34*k,cy+6*k],fill=(255,150,176,255));q=np.array(p).astype(float);a=q[...,3:]/255*.92;b=b*(1-a)+q[...,:3]*a
    for x0,w,sl,al in((110,26,-.30,.20),(200,16,-.16,.16),(290,34,.0,.16),(390,18,.16,.17),(480,30,.32,.20)):m=(np.abs(xx-x0-OX-sl*yy)<w*(.5+yy/320*.9))*np.clip(1-yy/(200+OY),0,1)*al;b=b+(np.array([225,255,250])-b)*(np.floor(m*40)/40)[...,None]
    r=random.Random(8);x=0
    while x<SW:h=r.randrange(8,26);w=r.randrange(14,30);b[HZ-h:HZ,x:x+w]=b[HZ-h:HZ,x:x+w]*.55+rgb('3A90B4')*.45;x+=w
    b[HZ:]=rgb('6CC8D8');return b
SKY={'city':sky_city,'neon':sky_neon,'space':sky_space,'sea':sky_sea}
if __name__=='__main__':
    Image.fromarray(np.vstack([np.hstack([np.clip(SKY[m](),0,255) for m in q]) for q in(MAPS[:2],MAPS[2:])]).astype('uint8')).save('/tmp/g5/sky.png')
    S=new();S=Scene((0,7.5,13),0,-.5,50);ground(S,-14,14,flat('C6BCD6'),z0=8,z1=-24)
    for j,m in enumerate(MAPS):
        for i,k in enumerate(KINDS+('ramp',)):
            q=new();thing(k,m)(q);[S.poly(P+np.array([-10.2+i*3.4,0,4-j*5.6+(-0 if k!='long' else 0)]),UV,q.tx[ti],n,e,a,two,c) for P,UV,ti,n,e,a,two,c in q.polys]
    S.render(bg=np.zeros((H,W,3))+90,ext=22,cen=(0,1,-6));Image.fromarray(np.clip(S.img,0,255).astype('uint8')).resize((1440,960),0).save('/tmp/g5/th.png')
