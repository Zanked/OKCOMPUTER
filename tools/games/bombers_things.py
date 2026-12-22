"""«Бомберы»: всё, что двигается, — ящики, котобомбы, взрывы, бонусы, шапки, пылесосы, пьедестал."""
from bombers_scene import *
SEATC=('FF8A3C','5AA8F2','FF7AB0','8C6CF0')                                      # цвета мест: персик, дымок, сливка, фрак
COATS=('ginger','grey','cream','tuxedo')
# ---------------------------------------------------------------- ящики: по два вида на карту (стоят на полу, середина клетки)
def wood2(c):
    def f(a,b):
        k=rgb(c)
        if a in(0,1,14,15) or b in(0,1,14,15):return k*1.14
        if a in(2,13) or b in(2,13):return k*.72
        if abs(a-b)<2:return k*1.10
        return k*(.86 if a%4==0 else .97)
    return tex(16,16,f)
CK=.88
def crate(s,m,v):
    k=CK
    if m=='garden':s.box(-k/2,0,-k/2,k/2,k,k/2,wood2(('D69A5C','C98A50')[v]),k=16/k)
    elif m=='ice':gift(s,0,0,0,.84,('F2566B','4FA05E')[v],('FFF0C0','FFFFFF')[v],h=.94)
    elif m=='neon':
        c=(CY,MG)[v];t=tex(16,16,lambda x,y:rgb(c) if x in(0,15) or y in(0,15) else rgb('8474CC') if x in(1,14) or y in(1,14) else rgb('6C5CB8') if (x+y)%5 else rgb('8070CC'));s.box(-k/2,0,-k/2,k/2,k,k/2,t,k=16/k,emi=.98)
        i=art_t(PAW if v else ['...##','..##.','.####','...##','..##.','.##..','.#...'],{'#':c});h,w=i.shape[:2];q=.44/max(h,w);s.poly([(-w*q/2,k+.004,-h*q/2),(w*q/2,k+.004,-h*q/2),(w*q/2,k+.004,h*q/2),(-w*q/2,k+.004,h*q/2)],[(0,0),(w,0),(w,h),(0,h)],i,(0,1,0),emi=1.2,cast=False)
    elif m=='orbit':
        s.box(-k/2,0,-k/2,k/2,k,k/2,wood2(('F2B45A','E8A24C')[v]),k=16/k);s.box(-k/2-.012,k*.42,-k/2-.012,k/2+.012,k*.58,k/2+.012,flat('4A4070'))
    else:
        if v==0:s.box(-k/2,0,-k/2,k/2,k*.94,k/2,WAF,k=16/k)                     # вафельный куб с шоколадом
        else:t=tex(16,16,lambda x,y:rgb('8A5638')*(1.22 if x%8 in(1,2) and y%8<7 or y%8==1 else .74 if x%8==7 or y%8==7 else 1));s.box(-k/2,0,-k/2,k/2,k*.94,k/2,t,k=16/k)
        s.prism(squ(k/2+.03,.10),k*.80,k*.99,flat(('8A4A30','FF9CC0')[v]),swirl_t(('8A4A30','FF9CC0')[v]),k=16,topuv=(16,16))
def block(s,m):
    """чем заваливает поле в конце раунда"""
    if m=='garden':s.box(-.48,0,-.48,.48,.96,.48,tex(16,16,lambda x,y:rgb('9A94B4')*(.72 if y%8==0 or x==(4 if y<8 else 12) else 1.12 if y%8==1 else 1)),top=speck('6CB860',[-14,14],3,p=.5),k=16/.96)
    elif m=='ice':t=tex(16,16,lambda x,y:rgb('7CB8E8')*(1.3 if x in(0,1) or y in(0,1) else .82 if x>13 or y>13 else 1.14 if (x-y)%7==0 else 1));s.box(-.48,0,-.48,.48,.92,.48,t,k=16/.96);s.box(-.46,.92,-.46,.46,1.0,.46,SNOW)
    elif m=='neon':
        s.box(-.48,0,-.48,.48,.94,.48,flat('1C1540'),top=flat('140E30'))
        for a in(-1,1):s.box(-.49,.88,a*.46-.03,.49,.96,a*.46+.03,flat('FF5A5A'),emi=1.3,cast=False);s.box(a*.46-.03,.88,-.49,a*.46+.03,.96,.49,flat('FF5A5A'),emi=1.3,cast=False);s.rod((-.3,.955,-.3*a),(.3,.955,.3*a),.05,flat('FF5A5A'),emi=1.3,cast=False)
    elif m=='orbit':rock(s,0,.46,0,.56,21,'8A7A9E',.95,2)
    else:s.box(-.48,0,-.48,.48,.94,.48,speck('FFFDF8',[-16,-9,-4],2,p=.55),k=16/.96)
def plank(s,m):
    if m in('garden','orbit'):s.box(-.17,-.03,-.06,.17,.03,.06,flat('D69A5C'),top=flat('E8B478'))
    elif m=='ice':s.box(-.11,-.02,-.11,.11,.02,.11,flat('F2566B'),top=flat('FFF0C0'))
    elif m=='neon':s.box(-.12,-.03,-.05,.12,.03,.05,flat(CY),emi=1.2,cast=False)
    else:s.box(-.10,-.05,-.08,.10,.05,.08,flat('E8B06A'),top=flat('8A5638'))
# ---------------------------------------------------------------- котобомба: стоит на полу, мордой к нам; хвост-фитиль — отдельно
def bomb(s,c,hot=False):
    b=rgb('FFF0D8') if hot else rgb('3A3058')*.55+rgb(c)*.45;R=.37;e=1.15 if hot else 0;s.ball(R,flat(b),n=16,m=9,o=(0,.37,0),emi=e)
    for sg in(-1,1):
        for a,cc,d in((.15,b*1.05,0),(.09,rgb('FF7A5A') if hot else rgb('FFB3C6'),.05)):s.poly([(sg*(.21-a),.60,.02+d),(sg*(.21+a*.75),.52,.02+d),(sg*.27,.60+a*1.6,d)],[(0,0)]*3,flat(cc),(0,.5,1),two=True,emi=e)
        s.poly([(sg*.06,.60,-.14),(sg*.33,.52,-.14),(sg*.27,.84,.0)],[(0,0)]*3,flat(b*.8),(0,.5,-1),two=True,emi=e)
        s.box(sg*.15-.055,.40,.30,sg*.15+.055,.54,.375,flat('FFFFFF'),emi=1.1,cast=False);s.box(sg*.15-.02-sg*.01,.41,.36,sg*.15+.03-sg*.01,.50,.39,flat('2A1A3C'),emi=.9,cast=False);s.box(sg*.25-.04,.33,.27,sg*.25+.04,.37,.32,flat('FF8FA8'))
    s.box(-.035,.34,.345,.035,.385,.385,flat('FF8FA8'))
TAILP=[(.26,.34,-.22),(.44,.42,-.26),(.56,.58,-.24),(.56,.78,-.18),(.44,.90,-.12)]
def tailp(s,c,i):s.rod(TAILP[i],TAILP[i+1],.045,flat(rgb(c)))
def spark(s,v):
    s.ball(.085,flat('FFFFFF'),n=8,m=5,emi=1.5,cast=False);s.ball(.15,flat('FFD23F'),n=8,m=5,emi=1.4,a=.6,cast=False)
    for q in range(8):t=q/8*6.283+v*.39;d=np.array([math.cos(t),math.sin(t)*.8+.3,math.sin(t*2)*.3]);s.rod(tuple(d*.17),tuple(d*(.27+.07*((q+v)%2))),.016,flat('FFE27A' if (q+v)%2 else 'FF9A3C'),emi=1.5,cast=False)
def crown(s):
    s.frus(.17,.19,0,.10,flat('FFC93C'),None,n=10,emi=1.05)
    for i in range(5):t=i/5*6.283+.3;s.frus(.05,.012,.10,.22,flat('FFC93C'),None,n=5,o=(.165*math.cos(t),0,.165*math.sin(t)),emi=1.05);s.ball(.025,flat('FF5A78'),n=5,m=3,o=(.165*math.cos(t),.23,.165*math.sin(t)),emi=1.2,cast=False)
def dashring(s,c,r=.44):ringq(s,0,0,r-.03,r+.03,c,.016,16,.6,1.15)
# ---------------------------------------------------------------- взрыв: середина, кусок луча (вдоль x), лапка на конце (к +x)
FIRE={'garden':('FF7A2E','FFC23A','FFF6C8'),'ice':('4AB4F2','A8E8FF','FFFFFF'),'neon':('E23AA8','FF8AD8','FFF0FC'),'orbit':('8A4CF2','C8A0FF','FFFFFF'),'bakery':('FF5A8C','FFB0C8','FFFDF0')}
def puff(s,F,x,y,z,k,q=1):
    n,m=(12,6) if q else (8,3)
    for w,c,up,e in((1,0,0,1.0),(.80,1,.30,1.15),(.50,2,.62,1.3)):s.ball(k*w,flat(F[c]),n=n,m=m,y0=-.9 if q else -.3,o=(x,y+k*up,z+k*up*.55),emi=e,cast=False)
def blast(s,m,part):
    F=FIRE[m];q=random.Random(4)
    if part=='c':
        puff(s,F,0,.42,0,.60)
        for i in range(10):t=i/10*6.283;d=1.0+.22*(i%3);s.rod((.55*math.cos(t),.75,.55*math.sin(t)),(d*math.cos(t),1.05,d*math.sin(t)),.035,flat(F[2]),emi=1.4,cast=False)
    elif part=='h':
        for t in(-.33,.0,.33):
            for sg in(-1,1):puff(s,F,t+q.uniform(-.05,.05),.26+q.uniform(0,.10),sg*.13+q.uniform(-.04,.04),.27+q.uniform(-.02,.04),0)
    else:
        puff(s,F,-.30,.28,.12,.28,0);puff(s,F,-.30,.32,-.12,.28,0);puff(s,F,-.06,.34,0,.35)
        for a,f in((-.40,.20),(-.15,.42),(.15,.42),(.40,.20)):puff(s,F,-.02+f,.38,a,.16,0)
def glowq(s,c):t=soft(c,24,24,.62);s.poly([(-1,0,-1),(1,0,-1),(1,0,1),(-1,0,1)],[(0,0),(24,0),(24,24),(0,24)],t,(0,1,0),emi=1,a=.99,cast=False)
def scorch(s):
    yy,xx=np.mgrid[0:16,0:16];r=np.random.RandomState(2);d=np.hypot(xx-7.5,yy-7.5)/8+r.rand(16,16)*.35;t=np.zeros((16,16,4),np.float32);t[...,:3]=(40,26,50);t[...,3]=np.round(np.clip(1.1-d,0,1)*8)*13;s.poly([(-.5,0,-.5),(.5,0,-.5),(.5,0,.5),(-.5,0,.5)],[(0,0),(16,0),(16,16),(0,16)],t,(0,1,0),emi=1,a=.99,cast=False)
# ---------------------------------------------------------------- бонусы: карточка со значком, чуть откинута к камере
IC=[(['##....##','###..###','########','#w####w#','#wk##wk#','########','.######.','..####..'],{'#':'4A3A7A','w':'FFFFFF','k':'2A1A3C'},'DCD0FF'),
 (['...#....','..##....','..##.#..','.####.#.','.##o###.','##oo####','##oyo###','.#oyyo#.','..#oo#..'],{'#':'FF5A3C','o':'FFB03A','y':'FFF3B0'},'FFD8C8'),
 (['..###...','..###...','..####..','..#####.','.########','wwwwwwwww','r.r.r.r.r'],{'#':'3EA8F2','w':'FFFFFF','r':'F2C23A'},'CDEBFF'),
 (['.#######.','#ccccccc#','#cwccccc#','#cwccccc#','.#ccccc#.','.#ccccc#.','..#ccc#..','...###...'],{'#':'2E9A6A','c':'6FE0A0','w':'FFFFFF'},'D0FFE0'),
 (['....###..','....#w#..','....###..','...###...','..###..y.','.###..yy.','###..yyyy','##....yy.','......y..'],{'#':'E8455E','w':'FFFFFF','y':'FFB03A'},'FFE0D8'),
 (['y...y...y','yy.yyy.yy','yyyyyyyyy','.#######.','#########','#w#####w#','#wk###wk#','.#######.','..#####..'],{'#':'E8455E','w':'FFFFFF','k':'2A1A3C','y':'FFC93C'},'FFF0B8'),
 None,
 (['....g....','..g.g.g..','.gggGggg.','..ggGgg..','ggggGgggg','.gg.G.gg.','....G....','....G....','...ppp...'],{'g':'5CC86A','G':'2E8E4A','p':'C08CF2'},'E4FFD8')]
def item(s,i):
    rows,pal,bgc=IC[i];p=Px(16,16,bgc);im=Image.new('RGBA',(max(map(len,rows)),len(rows)),(0,0,0,0))
    for j,r in enumerate(rows):
        for k,ch in enumerate(r):
            if ch in pal:im.putpixel((k,j),Px.c(pal[ch]))
    p.im.alpha_composite(im,((16-im.width)//2,(16-im.height)//2));p.r(0,0,16,1,'FFFFFF').r(0,15,16,1,'FFFFFF').r(0,0,1,16,'FFFFFF').r(15,0,1,16,'FFFFFF')
    t=p.t();s.poly([(-.43,.43,0),(.43,.43,0),(.43,-.43,0),(-.43,-.43,0)],[(0,0),(16,0),(16,16),(0,16)],t,(0,0,1),emi=1.04,cast=False);s.box(-.44,-.44,-.12,.44,.44,-.01,flat(rgb(bgc)*.72))
# ---------------------------------------------------------------- следы краски, кружки под котиками, метка «это ты»
def paint(s,i):
    r=np.random.RandomState(i+3);c=rgb(SEATC[i]);t=np.zeros((16,16,4),np.float32);t[...,3]=255
    for y in range(16):
        for x in range(16):t[y,x,:3]=c*(1.10 if (x*3+y*5)%13==0 else .92 if y>13 or x>13 else 1.0)
    for j,row in enumerate(['..##..##..','..##..##..','##..##..##','##.####.##','..######..','.########.','.########.','..##..##..']):
        for k,ch in enumerate(row):
            if ch=='#':t[4+j,3+k,:3]=np.minimum(255,c+(255-c)*.42)
    for x,y in((0,0),(15,0),(0,15),(15,15),(1,0),(0,1),(14,0),(15,1),(0,14),(1,15),(15,14),(14,15)):t[y,x,3]=0
    s.poly([(-.49,0,-.49),(.49,0,-.49),(.49,0,.49),(-.49,0,.49)],[(0,0),(16,0),(16,16),(0,16)],t,(0,1,0),cast=False)
def disc(s,i):c=SEATC[i];discq(s,0,0,.50,c,.0,20,1.1);discq(s,0,0,.38,rgb(c)*.7,.003,20,1.0)
def mark(s):s.prism([(-.17,.17),(.17,.17),(0,-.10)],-.06,.06,flat('FFD23F'),flat('FFE98A'),flat('E0A01E'),M=rx(math.pi/2),emi=1.15,cast=False)
# ---------------------------------------------------------------- телепорт, стрелка ленты, полоса «сейчас полыхнёт», облачко, нимб
def tele(s):
    for q in range(5):discq(s,0,0,.46-q*.09,(CY,'5A2A8C')[q%2],q*.006,18,1.25)
    for k in range(3):
        a=k*2.094
        for j in range(5):t=a+j*.22;r0=.40-j*.045;s.poly([(r0*math.cos(t),.036,r0*math.sin(t)),((r0-.07)*math.cos(t),.036,(r0-.07)*math.sin(t)),((r0-.10)*math.cos(t+.22),.036,(r0-.10)*math.sin(t+.22)),((r0-.03)*math.cos(t+.22),.036,(r0-.03)*math.sin(t+.22))],[(0,0)]*4,flat('FFFFFF'),(0,1,0),emi=1.3,two=True,cast=False)
def arrow_belt(s):
    for d in(-.22,.10):
        for sg in(-1,1):s.poly([(sg*.02-.02*sg,0,-.10+d),(sg*.24,0,.12+d),(sg*.24,0,.22+d),(sg*.0,0,.02+d)],[(0,0)]*4,flat(CY),(0,1,0),emi=1.25,two=True,cast=False)
def helm(s):
    """стеклянный шлем для орбиты: тоньше, чем у курьера, чтобы мордочку было видно"""
    q=nw();helmet(q,2.05/32)
    for P,UV,ti,n,e,a,two,cast in q.polys:s.poly(P,UV,q.tx[ti],n,e,a if a>.5 else .10,two,cast)
def warn(s):
    t=np.zeros((16,16,4),np.float32);yy,xx=np.mgrid[0:16,0:16];t[...,:3]=rgb('FF4A3A');t[...,3]=np.where((xx+yy)//4%2==0,205,95);s.poly([(-.5,0,-.5),(.5,0,-.5),(.5,0,.5),(-.5,0,.5)],[(0,0),(16,0),(16,16),(0,16)],t,(0,1,0),emi=1,a=.99,cast=False)
def cloud3(s):
    for x,y,z,k in((0,0,0,.34),(-.34,-.05,.02,.24),(.34,-.05,.0,.25),(-.14,.02,.18,.24),(.18,.0,.16,.23)):s.ball(k,flat('FFFFFF'),n=11,m=7,sy=.62,o=(x,y,z))
def halo(s):
    n=16
    for i in range(n):a,b=i/n*6.283,(i+1)/n*6.283;s.rod((.22*math.cos(a),0,.22*math.sin(a)),(.22*math.cos(b),0,.22*math.sin(b)),.032,flat('FFE27A'),emi=1.3,cast=False)
def oven_hot(s,sg):M=ry(sg*math.pi/2);s.box(-.34,.10,.30,.34,.62,.37,flat('FF7A2E'),M=M,emi=1.3,cast=False);s.box(-.24,.18,.36,.24,.54,.385,flat('FFF3B0'),M=M,emi=1.4,cast=False)
# ---------------------------------------------------------------- пылесосы «Нашествия»
def bug(s,k):
    if k==0:vacuum(s,.78,'BFD6C4','E8F6EA',GR,0)
    elif k==1:vacuum(s,.80,'E8785A','FFA07A','FFD23F',0,True)
    elif k==2:                                                                  # пылевой призрак
        for x,y,z,r in((0,.40,0,.34),(-.22,.22,.02,.20),(.22,.22,0,.20),(0,.20,.16,.20),(.02,.66,-.04,.20)):s.ball(r,speck('A89CC0',[-16,14,-8],int(r*100),p=.6),n=11,m=7,o=(x,y,z),emi=.94)
        for sg in(-1,1):s.box(sg*.13-.06,.36,.30,sg*.13+.06,.54,.37,flat('FFFFFF'),emi=1.15,cast=False);s.box(sg*.13-.02,.37,.36,sg*.13+.03,.48,.385,flat('2A1A3C'),emi=.9,cast=False)
        s.box(-.08,.22,.33,.08,.27,.37,flat('4A3A5C'))
    elif k==3:vacuum(s,.80,'8C7BD8','B8ACF0',CY,0);q=Scene((0,0,0),0,0,40);vacuum(q,.58,'E88AC0','FFB8DA',YE,0);put(s,q,(0,.34,-.02))
    else:
        vacuum(s,1.55,'C2384E','E0566A','FFC94A',0,True)
        q=Scene((0,0,0),0,0,40);crown(q);put(s,q,(0,.64,-.10),k=1.7)
        for sg in(-1,1):s.rod((sg*.86,.24,.2),(sg*1.02,.24,.62),.10,flat('5A5278'));s.box(sg*1.02-.16,.10,.58,sg*1.02+.16,.34,.80,flat('FFC94A'))
def bug_spin(s):
    for i in range(6):t=i/6*6.283;s.rod((0,.04,0),(.60*math.cos(t),.03,.60*math.sin(t)),.035,flat('FFC94A' if i%2 else '5A5278'))
# ---------------------------------------------------------------- шапки: ноль — макушка головы, единица — пиксель котика (как в модели, но y вверх)
def capbox(s,x0,y0,z0,x1,y1,z1,c,**k):s.box(x0,y0,z0,x1,y1,z1,flat(c) if isinstance(c,(str,np.ndarray)) else c,**k)
def hat(s,i):
    f=s.frus
    if i==1:capbox(s,-4,0,-4,4,2.5,4,'FFFFFF');[s.ball(2.6,flat('FFFFFF'),n=9,m=6,o=(x,4.2,z)) for x,z in((-2.2,-1.5),(2.2,-1.5),(0,2),(0,-.2))]          # повар
    elif i==2:                                                                                                                                              # новогодний колпак
        f(5.2,5.0,-.4,1.6,flat('FFFFFF'),flat('FFFFFF'),n=12);f(4.4,2.6,1.4,5,flat('E8384C'),None,n=12);s.rod((0,4.6,0),(3.6,6.6,.6),1.7,flat('D92B40'));s.ball(1.5,flat('FFFFFF'),n=8,m=5,o=(4.9,5.6,.8))
    elif i==3:f(3.4,.2,0,8,tex(16,8,lambda x,y:rgb(('FF6F91','FFD23F','6FB6F2')[(x+y)//3%3])),None,n=10);s.ball(1.1,flat('FFFFFF'),n=7,m=4,o=(0,8.3,0))        # праздничный
    elif i==4:                                                                                                                                              # венок
        for k in range(10):t=k/10*6.283;s.ball(1.35,flat(('FF9AC0','FFFFFF','FFE27A','C8A8FF')[k%4]),n=6,m=4,o=(4.9*math.cos(t),.6,4.6*math.sin(t)));s.ball(.55,flat('FFC94A'),n=5,m=3,o=(5.6*math.cos(t),1.3,5.3*math.sin(t)))
        f(4.9,4.9,-.4,.6,flat('4FAE5A'),None,n=12)
    elif i==5:                                                                                                                                              # пират
        capbox(s,-6,0,-1.6,6,4.6,1.4,'2E2650');capbox(s,-4.4,4.6,-1.4,4.4,6,1.2,'2E2650');capbox(s,-6.4,0,1.4,6.4,.9,2.1,'FFC93C');t=art_t(['.###.','#.#.#','#####','.#.#.'],{'#':'FFFFFF'});s.poly([(-2,4.6,1.45),(2,4.6,1.45),(2,1.4,1.45),(-2,1.4,1.45)],[(0,0),(5,0),(5,4),(0,4)],t,(0,0,1),emi=1.05,cast=False)
    elif i==6:                                                                                                                                              # волшебник
        f(6.6,6.4,0,.7,flat('4A3AA0'),flat('4A3AA0'),n=14);f(4.0,.3,.6,9.5,tex(16,16,lambda x,y:rgb('FFE27A') if (x*5+y*3)%17==0 else rgb('5A46C0')),None,n=12);f(4.15,4.0,.6,1.7,flat('FFC93C'),None,n=12)
    elif i==7:                                                                                                                                              # наушники
        capbox(s,-6.6,.2,-1,6.6,1.6,1,'3A3058')
        for sg in(-1,1):capbox(s,sg*7.0-1.2,-5.2,-2.2,sg*7.0+1.2,.6,2.2,'FF5A8C');capbox(s,sg*8.0-.5,-3.8,-1.3,sg*8.0+.5,-.9,1.3,CY,emi=1.2)
    elif i==8:capbox(s,-4.6,0,-4.6,4.6,.8,4.6,'3E8E4A');f(4.6,3.2,.6,3.6,tex(16,8,lambda x,y:rgb('4CB05A') if x%4<2 else rgb('2E7A3C')),flat('4CB05A'),n=12);s.rod((0,3.4,0),(.8,5.2,0),.4,flat('7A5238'))   # арбуз
    elif i==9:                                                                                                                                              # корона
        f(3.9,4.4,0,2.2,flat('FFC93C'),None,n=10,emi=1.03)
        for k in range(5):t=k/5*6.283+.3;f(1.1,.2,2.0,5.0,flat('FFC93C'),None,n=5,o=(3.9*math.cos(t),0,3.9*math.sin(t)),emi=1.03);s.ball(.7,flat(('FF5A78','5AD8F2')[k%2]),n=6,m=4,o=(3.9*math.cos(t),5.2,3.9*math.sin(t)),emi=1.2,cast=False)
    elif i==10:                                                                                                                                             # пропеллер
        f(4.6,3.6,0,2.4,tex(16,4,lambda x,y:rgb(('FF5A6A','FFD23F','5AB4F2','6CD47A')[x//4%4])),flat('FFD23F'),n=12);s.rod((0,2.2,0),(0,4.4,0),.4,flat('8A84A8'))
    elif i==11:                                                                                                                                             # шлем
        f(5.4,5.0,-1,2.6,flat('F2F6FF'),None,n=12);f(5.0,2.6,2.6,4.4,flat('F2F6FF'),flat('FF5A6A'),n=12);capbox(s,-1.2,-.4,3.2,1.2,4.6,5.2,'FF5A6A')
def propel(s):capbox(s,-5,-.25,-.7,5,.25,.7,'FFFFFF');capbox(s,-5,-.2,-.72,-3,.3,.72,'FF5A6A');capbox(s,3,-.2,-.72,5,.3,.72,'5AB4F2')
HATS=12
# ---------------------------------------------------------------- пьедестал и сцена комнаты
def podium(s):
    st=lambda c:tex(16,16,lambda x,y:rgb(c)*(1.12 if y<2 else .86 if y>13 else 1))
    for x,h,c,n in((0,1.30,'FFC93C','1'),(-1.9,.86,'C8D0E4','2'),(1.9,.56,'E0A070','3')):
        s.box(x-.92,0,-.85,x+.92,h,.85,st(c),top=flat(rgb(c)*1.08),k=8);m=signtex(n,'FFFFFF',None,2,False) if 0 else None;t=tmask(n,'p8');a=np.zeros((9,t.width,4),np.float32);a[...,:3]=255;a[...,3]=np.asarray(t);k=.075;w=t.width*k;s.poly([(x-w/2,h/2+.32,.862),(x+w/2,h/2+.32,.862),(x+w/2,h/2-.36,.862),(x-w/2,h/2-.36,.862)],[(0,0),(t.width,0),(t.width,9),(0,9)],a,(0,0,1),emi=1.05,cast=False)
def stage(s):
    """круглая сцена с огоньками: комната, гардероб, награждение"""
    f=tex(16,16,lambda x,y:rgb('8C6CF0') if (x//8+y//8)%2 else rgb('7C5CE0'));s.frus(5.4,5.4,-.5,0,flat('5A3EB8'),f,n=36,k=6);s.frus(5.62,5.62,-.46,-.30,flat('FFC93C'),None,n=36,emi=1.05)
    for i in range(26):t=i/26*6.283;s.ball(.10,flat(('FFE27A','FF8AD8','5CE8F2')[i%3]),n=7,m=4,o=(5.5*math.cos(t),-.12,5.5*math.sin(t)),emi=1.4,cast=False)
def curtain(s):
    """занавес за сценой"""
    n=44
    for i in range(n):
        a,b=-1.25+2.5*i/n,-1.25+2.5*(i+1)/n;r=7.2;ra,rb=r+(.22 if i%2 else -.05),r+(-.05 if i%2 else .22);c=rgb('B83A6C') if i%2 else rgb('D84A80');P=[(ra*math.sin(a),6.2,-ra*math.cos(a)),(rb*math.sin(b),6.2,-rb*math.cos(b)),(rb*math.sin(b),-.5,-rb*math.cos(b)),(ra*math.sin(a),-.5,-ra*math.cos(a))];s.poly(P,[(0,0),(4,0),(4,40),(0,40)],tex(4,40,lambda x,y,c=c:c*(1.12-.010*y)),(0,.1,1),two=True)
        P=[(ra*.985*math.sin(a),6.4,-ra*.985*math.cos(a)),(rb*.985*math.sin(b),6.4,-rb*.985*math.cos(b)),(rb*.985*math.sin(b),5.3+.22*math.sin(i*1.1),-rb*.985*math.cos(b)),(ra*.985*math.sin(a),5.3+.22*math.sin(i*1.1-1.1),-ra*.985*math.cos(a))];s.poly(P,[(0,0)]*4,flat('FFC93C' if i%2 else 'F2B52E'),(0,.1,1),two=True)
    s.poly([(-40,30,-15.9),(40,30,-15.9),(40,-20,-15.9),(-40,-20,-15.9)],[(0,0)]*4,flat('2A1D4E'),(0,0,1),emi=1,cast=False)
    s.poly([(-16,-.52,-16),(16,-.52,-16),(16,-.52,12),(-16,-.52,12)],[(0,0),(128,0),(128,112),(0,112)],tex(16,16,lambda x,y:rgb('3A2A6C') if (x//8+y//8)%2 else rgb('33245F')),(0,1,0))
def aircar(s,c,c2,g):car(s,c,c2,True,g)
