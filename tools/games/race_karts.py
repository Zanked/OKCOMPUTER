"""Карты «Кото-ралли»: восемь кузовов, шесть наборов колёс, гонщики и шапки. Карт едет на −z, колёса стоят на y=0, длина около
двух единиц. Кузов рисуется в две сцены: P — то, что красится в цвет игрока (светло-серое), T — остальное."""
from race_things import *
from bombers_things import hat as bhat
import r3
B0,B1,B2,B3='E8E8EE','FFFFFF','BEBECA','9494A2'                                # краска: обычная, светлая, темнее, совсем тёмная
GM,GM2='463E66','5A5080';ST='9AA2B8';ST2='C8D0E4'
class At:
    """рисование в местных координатах карта"""
    def __init__(b,s,M=N3,o=(0,0,0),k=1):b.s,b.M,b.o,b.k=s,M*k,V3(*o),k
    def p(b,*v):return b.o+b.M@V3(*v)
    def box(b,x0,y0,z0,x1,y1,z1,c,top=None,front=None,**k):b.s.box(min(x0,x1),y0,z0,max(x0,x1),y1,z1,F(c),top=None if top is None else F(top),front=None if front is None else F(front),M=b.M,o=b.o,**k)
    def taper(b,r0,y0,r1,y1,c,top=None,**k):b.s.prism(rect4(*r0),y0,y1,F(c),F(top or c),pts1=rect4(*r1),M=b.M,o=b.o,**k)
    def prism(b,pts,y0,y1,c,top=None,bottom=None,pts1=None,M=N3,o=(0,0,0),**k):b.s.prism(pts,y0,y1,F(c),None if top is None else F(top),None if bottom is None else F(bottom),pts1=pts1,M=b.M@M,o=b.p(*o),**k)
    def cyl(b,p,r0,r1,l,c,M=N3,top=None,n=14,**k):b.s.frus(r0,r1,0,l,F(c),None if top is None else F(top),n=n,M=b.M@M,o=b.p(*p),**k)
    def ball(b,p,r,c,**k):b.s.ball(r,F(c),M=b.M,o=b.p(*p),**k)
    def rod(b,p,q,r,c,**k):b.s.rod(b.p(*p),b.p(*q),r*b.k,F(c),up=b.M@V3(0,1,.01),**k)
    def dec(b,P,t,n,**k):h,w=t.shape[:2];b.s.poly([b.p(*q) for q in P],[(0,0),(w,0),(w,h),(0,h)],t,b.M@V3(*n),two=True,cast=False,**k)
    def ears(b,x,y,z,c,k=1.,inner='FFB3C6',lean=.03):
        """ушки: смотрят вперёд, на −z"""
        for sg in(-1,1):
            q=lambda w,d:[(u*w*k,v*d*k) for u,v in((1,1),(1,-1),(-1,-1),(-1,1))];b.prism(q(.085,.05),0,.20*k,c,pts1=[(sg*lean+u,v) for u,v in q(.012,.012)],o=(sg*x,y,z))
            if inner:b.prism(q(.045,.03),.01,.14*k,inner,pts1=[(sg*lean+u,v) for u,v in q(.012,.012)],o=(sg*x,y,z-.045*k))
def plate_t(txt):m=r3.tmask(txt,'p8');p=Px(m.width+3,11,'FFFFFF');p.r(0,0,p.w,1,'3A2A5C').r(0,10,p.w,1,'3A2A5C').r(0,0,1,11,'3A2A5C').r(p.w-1,0,1,11,'3A2A5C');p.im.paste(Image.new('RGBA',m.size,p.c('3A2A5C')),(2,2),m);return p.t()
def lights(T,x,y,z,w=.055,h=.09):
    """задние фонари"""
    for sg in(-1,1):T.box(sg*x-w,y,z-.10,sg*x+w,y+h,z,'FF5A6E',emi=1.15,cast=False);T.box(sg*x-w*.55,y+h*.33,z-.005,sg*x+w*.55,y+h*.67,z+.005,'FFD0D8',emi=1.3,cast=False)
def plate(T,txt,y0,z0,y1,z1,w=.195):T.dec([(-w,y1,z1),(w,y1,z1),(w,y0,z0),(-w,y0,z0)],plate_t(txt),(0,.2,1))
def lamps(T,x,y,z,r=.055):
    for sg in(-1,1):T.box(sg*x-r,y,z-.04,sg*x+r,y+r*1.64,z+.04,'FFF6C8',emi=1.2,cast=False)
def seat(T,c='5A5080',l='7A70A4'):T.box(-.24,.16,.10,.24,.62,.22,c,top=l);T.box(-.27,.16,-.10,-.21,.40,.22,c);T.box(.21,.16,-.10,.27,.40,.22,c);T.rod((0,.30,-.40),(0,.47,-.27),.022,'3A3458')
def axles(T):T.rod((-.46,.18,-.60),(.46,.18,-.60),.028,ST);T.rod((-.48,.24,.48),(.48,.24,.48),.035,ST)
def pipes(T,c=ST2,d='8C94B0'):
    """выхлоп: у всех кузовов кончается в одном месте — оттуда бьёт пламя"""
    for sg in(-1,1):T.rod((sg*.29,.42,.56),(sg*.34,.50,.92),.055,c);T.rod((sg*.338,.495,.90),(sg*.343,.503,.935),.062,d);T.rod((sg*.342,.502,.925),(sg*.345,.505,.94),.040,'2A2440')
# ---------------------------------------------------------------- кузова
def claw(P,T):
    """«Коготь»: спереди похож на мордочку"""
    T.box(-.34,.08,-.74,.34,.17,.70,GM);P.taper((-.31,.31,-1.04,-.26),.10,(-.21,.21,-.84,-.26),.37,B0,B1);T.taper((-.075,.075,-1.05,-.26),.104,(-.075,.075,-.848,-.26),.376,'FFFFFF');P.ears(.15,.35,-.50,B0,1.,None);[T.prism([(q*.045,w*.03) for q,w in((1,1),(1,-1),(-1,-1),(-1,1))],.36,.49,'FFB3C6',pts1=[(sg*.03+q*.01,w*.01) for q,w in((1,1),(1,-1),(-1,-1),(-1,1))],o=(sg*.15,0,-.545)) for sg in(-1,1)];lamps(T,.24,.17,-.99)
    for sg in(-1,1):
        P.taper(tuple(sorted((sg*.28,sg*.50)))+(-.36,.30),.09,tuple(sorted((sg*.30,sg*.45)))+(-.28,.24),.33,B0,B1);T.box(sg*.36,.33,-.22,sg*.40,.345,.18,'FFFFFF')
        for q in(0,1,2):P.box(sg*.47,.14+q*.05,-.18,sg*(.497-q*.008),.165+q*.05,.12,B3)
        P.box(sg*.44,.09,-1.10,sg*.48,.24,-.90,B0)
    T.box(-.46,.09,-1.10,.46,.135,-.94,'FFFFFF');axles(T);P.taper((-.36,.36,.30,.82),.12,(-.30,.30,.30,.72),.46,B0,B1);T.taper((-.075,.075,.30,.826),.124,(-.075,.075,.30,.726),.466,'FFFFFF');T.box(-.38,.10,.78,.38,.19,.88,GM);plate(T,'КОТ',.24,.822,.455,.75);lights(T,.27,.27,.80);T.box(-.20,.46,.36,.20,.56,.62,'A8B0C8',top='C8D0E4')
    for q in range(4):T.box(-.22,.475+q*.022,.35,.22,.484+q*.022,.63,'6E6890')
    pipes(T)
    for sg in(-1,1):T.box(sg*.20,.44,.62,sg*.24,.70,.70,GM);T.box(sg*.487,.62,.52,sg*.523,.82,.90,'FFFFFF')
    P.box(-.49,.68,.56,.49,.725,.84,B0,top=B1);P.box(-.49,.725,.78,.49,.79,.84,B0,front=B1);T.dec([(-.055,.79,.846),(.055,.79,.846),(.055,.725,.846),(-.055,.725,.846)],flat('FFFFFF'),(0,0,1));seat(T)
CB=tex(16,16,lambda x,y:rgb('D9A568')*(.93 if y%4==3 else 1.0)*(1.03 if (x*7+y*3)%19==0 else 1));CB2=tex(16,16,lambda x,y:rgb('C08C50')*(.94 if y%4==3 else 1))
def box_(P,T):
    """«Коробка»: картон, скотч и фломастер"""
    T.box(-.36,.08,-.80,.36,.14,.74,CB2);h=.50
    for sg in(-1,1):T.box(sg*.38,.13,-.86,sg*.43,h,.80,CB,top=CB2);P.box(sg*.432,.24,-.80,sg*.437,.33,.74,B0);T.box(sg*.43,h-.03,-.34,sg*.70,h,.30,CB,top=CB)
    T.box(-.43,.13,-.90,.43,h-.06,-.85,CB,top=CB2);T.box(-.43,.13,.78,.43,h,.83,CB,top=CB2);T.box(-.38,h-.07,-.86,.38,h-.03,-.36,CB,top=CB);P.box(-.09,h-.028,-.87,.09,h-.022,-.36,B0);P.box(-.09,.13,-.908,.09,h-.03,-.90,B0)
    # мордочка фломастером
    f=Px(28,12).art(3,2,['.##....','####...','####...','.##....'],{'#':'FFF6C8'}).art(20,2,['.##.','####','####','.##.'],{'#':'FFF6C8'}).art(12,4,['#..#','.##.'],{'#':'5A3A2A'}).art(8,8,['..#...##...#','...###..###.'],{'#':'5A3A2A'}).t();T.dec([(.38,.42,-.912),(-.38,.42,-.912),(-.38,.16,-.912),(.38,.16,-.912)],f,(0,0,-1),emi=1)
    T.ears(.26,h-.04,-.80,CB,1.15,'FFB3C6');axles(T);plate(T,'МУР',.18,.836,.40,.836);lights(T,.32,.25,.85,.05,.10)
    b=Px(14,10,'F2455A').art(3,2,['#...#..#','#...#.##','#.#.#..#','.#.#...#'],{'#':'FFFFFF'}).t()
    for sg in(-1,1):T.dec([(sg*.439,.46,-sg*.18),(sg*.439,.46,sg*.18),(sg*.439,.345,sg*.18),(sg*.439,.345,-sg*.18)],b,(sg,0,0))
    pipes(T,'E8E0D0','C8B8A0');T.rod((-.30,h,.80),(-.30,.86,.90),.03,CB2);T.rod((.30,h,.80),(.30,.86,.90),.03,CB2);P.box(-.46,.80,.80,.46,.835,1.0,B0,top=B1);T.box(-.46,.835,.80,-.40,.838,1.0,'FFFFFF');T.box(.40,.835,.80,.46,.838,1.0,'FFFFFF');seat(T,'B98652','D9A568')
def slipper(P,T):
    """«Тапок»: пушистый, с мордочкой"""
    def foot(k,z=0):return [(k*x,k*y+z) for x,y in((.33,.86),(.40,.55),(.36,.10),(.42,-.35),(.38,-.74),(.22,-1.0),(-.22,-1.0),(-.38,-.74),(-.42,-.35),(-.36,.10),(-.40,.55),(-.33,.86))]
    T.prism(foot(1.04),.06,.14,'F2E2C8','F8ECD8','C8B498');P.prism(foot(1.0),.14,.20,B2,B1);pl=tex(16,16,lambda x,y:rgb(B0)*(.80 if x%8<2 else 1)*(.80 if y%8<2 else 1)*(1.12 if x%8==5 or y%8==5 else 1))
    toe=lambda k,y:[(x*k,max(-1.0,z)*k*.98 if z<-.3 else -.28) for x,z in((.42,-.28),(.42,-.42),(.38,-.74),(.22,-1.0),(-.22,-1.0),(-.38,-.74),(-.42,-.42),(-.42,-.28))]
    P.prism(toe(1.,0),.20,.36,pl,None,pts1=toe(.95,0),k=20);P.prism(toe(.95,0),.36,.50,pl,pl,pts1=[(x*.72,z*.86 if z<-.3 else -.28) for x,z in toe(1.,0)],k=20)
    for i in range(9):t=-1+i/4;T.ball((t*.36,.47-.20*t*t+.02,-.27),.085,'FFFFFF',n=7,m=4)
    for i in range(12):a=i/11*math.pi;T.ball((.37*math.cos(a),.34+.05*math.sin(a),.30+.52*math.sin(a)),.085,'FFFFFF',n=7,m=4)
    for sg in(-1,1):P.box(sg*.33,.18,-.26,sg*.40,.34,.40,pl);T.box(sg*.13-.03,.42,-.86,sg*.13+.03,.50,-.80,'2A2440')
    P.prism([(.36,.86),(.38,.50),(-.38,.50),(-.36,.86)],.18,.36,pl,B1,k=20);T.ball((0,.40,-.93),.06,'FF8FA8',n=7,m=4);P.ears(.20,.46,-.62,B0,1.3,'FFB3C6');T.ball((0,.56,-.46),.10,'FFFFFF',n=9,m=6);axles(T);plate(T,'ТОП',.19,.885,.36,.885,.165);lights(T,.27,.22,.87,.045,.09);pipes(T);T.rod((-.28,.34,.72),(-.30,.70,.82),.028,GM);T.rod((.28,.34,.72),(.30,.70,.82),.028,GM);P.box(-.44,.68,.70,.44,.73,.94,B0,top=B1);seat(T)
def bath(P,T):
    """«Ванна»: пена, уточка и кран"""
    o=lambda k,kz=1.:[(x*k,z*kz) for x,z in((.44,.66),(.44,-.56),(.30,-.86),(-.30,-.86),(-.44,-.56),(-.44,.66),(-.30,.82),(.30,.82))];c=lambda q,k:[(x*k,z*k) for x,z in q]
    P.prism(c(o(1),.82),.12,.46,B0,None,'8E8E9C',pts1=o(1));T.prism(c(o(1),1.07),.46,.54,'F8FBFF','FFFFFF','D8E0F0');h=random.Random(3)
    for i in range(26):
        a=i/26*6.283;x,z=.36*math.cos(a),.66*math.sin(a)
        if abs(x)<.26 and z<-.1:z=-.62-h.uniform(0,.12)
        T.ball((x*h.uniform(.8,1.08),.53+h.uniform(0,.05),z),h.uniform(.07,.14),('FFFFFF','E6F6FF','D8EEFF')[i%3],n=7,m=4)
    T.box(-.26,.44,-.40,.26,.50,.24,'BFE8FF')
    # уточка-маскот на носу
    T.ball((0,.62,-.74),.12,'FFD23F',n=9,m=5,sy=.8);T.ball((0,.76,-.80),.085,'FFD23F',n=8,m=5);T.box(-.04,.73,-.92,.04,.77,-.86,'FF8A3C');[T.box(sg*.05-.015,.79,-.885,sg*.05+.015,.82,-.86,'2A2440') for sg in(-1,1)]
    for sg in(-1,1):
        for z in(-.60,.48):T.rod((sg*.30,.22,z),(sg*.42,.10,z),.05,'FFC93C');T.ball((sg*.43,.10,z),.07,'FFC93C',n=7,m=4)
        T.box(sg*.24-.05,.24,-.90,sg*.24+.05,.33,-.80,'FFF6C8',emi=1.2,cast=False)
    axles(T);T.rod((0,.54,.74),(0,.98,.80),.035,ST2);T.rod((0,.96,.80),(0,.98,.62),.035,ST2);T.cyl((0,.90,.62),.10,.06,.08,ST2,top='E8EEF8',n=10)
    for sg in(-1,1):T.box(sg*.12-.05,.56,.72,sg*.12+.05,.64,.80,('F2455A','3E9CF2')[sg>0]);T.ears(.17,.53,-.60,'F8FBFF',.9,'FFB3C6') if sg>0 else None
    plate(T,'МУР',.22,.80,.42,.84,.19);lights(T,.30,.28,.80,.045,.09);pipes(T,'FFC93C','E8A93A');seat(T,'E8EEF8','FFFFFF')
def rocket(P,T):
    """«Ракета»"""
    R=rx(-math.pi/2);n=12                                                      # ось y цилиндра смотрит на −z
    T.box(-.30,.07,-.62,.30,.15,.60,GM);P.cyl((0,.31,-.36),.30,.22,.40,B0,M=R,n=n);P.cyl((0,.31,.80),.24,.30,.36,B0,M=R,n=n);T.cyl((0,.31,-.74),.225,.18,.10,'FFFFFF',M=R,n=n);P.cyl((0,.31,-.84),.18,.02,.34,B0,M=R,n=n)
    P.taper((-.30,.30,-.40,.46),.10,(-.33,.33,-.40,.46),.34,B0,B0);T.cyl((0,.31,.80),.245,.25,.06,'FFFFFF',M=R,n=n)
    for sg in(-1,1):
        P.box(sg*.30,.14,-.36,sg*.36,.42,.46,B0,top=B1);T.ball((sg*.33,.33,-.20),.07,'8CE0FF',n=8,m=5);T.cyl((sg*.345,.30,.18),.05,.05,.02,'FFFFFF',M=rz(-sg*math.pi/2),top='8CE0FF',n=10)
        P.prism([(.02,.30),(.02,-.24),(-.02,-.24),(-.02,.30)],0,.34,B2,B1,pts1=[(.02+sg*.22,.42),(.02+sg*.22,.18),(-.02+sg*.22,.18),(-.02+sg*.22,.42)],o=(sg*.26,.40,.58));T.box(sg*.485,.70,.70,sg*.525,.84,1.0,'FFFFFF')
        T.box(sg*.11-.045,.38,-.88,sg*.11+.045,.45,-.80,'FFF6C8',emi=1.2,cast=False)
    P.prism([(.022,.24),(.022,-.24),(-.022,-.24),(-.022,.24)],0,.36,B2,B1,pts1=[(.022,.40),(.022,.16),(-.022,.16),(-.022,.40)],o=(0,.52,.62));T.cyl((0,.31,.80),.16,.22,.13,'8C94B0',M=rx(math.pi/2),top='5A6088',n=n);T.cyl((0,.31,.928),.15,.15,.006,'FF9A3C',M=rx(math.pi/2),top='FF9A3C',n=n,emi=1.1,cast=False);T.cyl((0,.31,.934),.08,.08,.006,'FFF0B0',M=rx(math.pi/2),top='FFF0B0',n=10,emi=1.2,cast=False);P.ears(.13,.46,-.52,B0,.95,'FFB3C6');axles(T);T.box(-.14,.03,.72,.14,.15,.80,GM);plate(T,'КОТ',.02,.815,.16,.805,.15);lights(T,.33,.22,.60,.04,.08);pipes(T,'F4F6FC','F2455A');seat(T)
def cake_(P,T):
    """«Тортик»"""
    o=lambda k:[(x*k,z*k) for x,z in((.40,.72),(.40,-.72),(.30,-.90),(-.30,-.90),(-.40,-.72),(-.40,.72),(-.30,.84),(.30,.84))];sp=tex(16,8,lambda x,y:rgb('E9B56E')*(.90 if (x*5+y*3)%11==0 else 1.05 if (x+y*2)%9==0 else 1))
    T.prism(o(1.10),.07,.12,'FFFFFF','FFFFFF');T.prism(o(1),.12,.24,sp);T.prism(o(1.015),.24,.30,'FFF6E6');T.prism(o(1),.30,.42,sp);P.prism(o(1.05),.42,.50,B0,B1)
    h=random.Random(5)
    for i in range(18):                                                        # потёки глазури
        a=i/18;q=o(1.05);m=len(q);u=a*m;j=int(u)%m;t=u-int(u);x=q[j][0]*(1-t)+q[(j+1)%m][0]*t;z=q[j][1]*(1-t)+q[(j+1)%m][1]*t;l=h.uniform(.06,.17)
        if abs(x)<.26 and z>.7:l=.03
        P.box(x-.045,.44-l,z-.045,x+.045,.46,z+.045,B0)
    for x,z in((-.24,-.74),(.24,-.74),(0,-.80)):T.ball((x,.52,z),.07,'FFFBF2',n=7,m=4)
    cherry(T.s,(0,.55,-.78),.8);[berryd(T.s,(sg*.24,.55,-.70),.55) for sg in(-1,1)];[T.ball((sg*.36,.50,z),.055,'FFFBF2',n=7,m=4) for sg in(-1,1) for z in(-.40,-.12,.16,.44)];[blue(T.s,(sg*.36,.54,z),.8) for sg in(-1,1) for z in(-.26,.02,.30)]
    axles(T);lamps(T,.20,.28,-.88,.05);P.ears(.17,.49,-.52,B0,.95,'FFB3C6');plate(T,'МУР',.20,.86,.40,.86,.19);lights(T,.29,.20,.87,.045,.09)
    wf=tex(8,16,lambda x,y:rgb('E8B06A') if (x+y)%4 else rgb('C88A48'))
    for sg in(-1,1):T.rod((sg*.29,.42,.56),(sg*.345,.505,.94),.055,wf);T.rod((sg*.342,.502,.925),(sg*.345,.505,.94),.040,'2A2440');T.rod((sg*.24,.48,.70),(sg*.24,.80,.78),.022,'FFFFFF')
    T.box(-.44,.78,.68,.44,.83,.92,wf,top=wf);P.box(-.45,.83,.67,.45,.86,.93,B0,top=B1);[candle(T.s,(x,.86,.80),c,.75) for x,c in((-.28,'7CC4F2'),(0,'FFD23F'),(.28,'F7A8C8'))];seat(T,'F7C6D4','FFE0EA')
def fish_(P,T):
    """«Рыбка»"""
    sc=tex(16,16,lambda x,y:rgb(B0)*(.80 if ((x+(y//4%2)*4)%8 in(0,7) and y%4<2) or (y%4==0 and 1<=(x+(y//4%2)*4)%8<=6) else 1.06));R=rx(-math.pi/2);L=[(.86,.10),(.62,.24),(.30,.34),(-.10,.37),(-.42,.36),(-.66,.33),(-.86,.26),(-.96,.18)]
    for (z0,r0),(z1,r1) in zip(L,L[1:]):
        if z1<-.35 or z0>.35:P.cyl((0,.32,z0),r0,r1,z0-z1,sc if z1<.3 or 1 else B0,M=R,n=14,k=16)
    P.taper((-.33,.33,-.44,.32),.06,(-.38,.38,-.44,.32),.42,sc,B1);T.box(-.27,.40,-.40,.27,.43,.26,GM);T.box(-.20,.06,-.60,.20,.12,.60,'FFF6E0')
    for sg in(-1,1):
        T.ball((sg*.25,.47,-.70),.125,'FFFFFF',n=10,m=6);T.ball((sg*.315,.495,-.745),.075,'2A2440',n=8,m=5);T.ball((sg*.355,.54,-.785),.026,'FFFFFF',n=5,m=3,emi=1.1,cast=False);P.prism([(.02,.16),(.02,-.12),(-.02,-.12),(-.02,.16)],0,.26,B2,B1,pts1=[(.02+sg*.16,.30),(.02+sg*.16,.10),(-.02+sg*.16,.10),(-.02+sg*.16,.30)],o=(sg*.35,.30,-.10))
    T.cyl((0,.32,-.955),.17,.13,.05,'FF9CB4',M=R,top='FFB9CA',n=12);T.cyl((0,.32,-1.0),.09,.09,.012,'7A2A4A',M=R,top='7A2A4A',n=10);P.box(-.20,.30,-1.0,.20,.335,-.92,B2) if 0 else None
    for i in range(4):z=-.86+i*.13;P.prism([(.02,.07),(.02,-.05),(-.02,-.05),(-.02,.07)],0,.11+.035*i,B2,B1,pts1=[(.012,.12),(.012,.04),(-.012,.04),(-.012,.12)],o=(0,.53+.028*i,z))
    for sg in(-1,1):P.prism([(.025,.10),(.025,-.10),(-.025,-.10),(-.025,.10)],0,.50,B2,B1,pts1=[(.025+sg*.30,.34),(.025+sg*.30,-.02),(-.025+sg*.30,-.02),(-.025+sg*.30,.34)],o=(0,.32,.84))
    P.prism([(.025,.26),(.025,-.16),(-.025,-.16),(-.025,.26)],0,.34,B2,B1,pts1=[(.02,.40),(.02,.14),(-.02,.14),(-.02,.40)],o=(0,.58,.36));axles(T);plate(T,'РЫБА',.36,.70,.52,.62,.20);lights(T,.25,.22,.70,.04,.08);pipes(T,'8CE0FF','5AB4F2');seat(T)
def crown_(P,T):
    """«Карета»: золото и бархат"""
    G='FFC93C';G2='E8A93A';T.box(-.34,.08,-.76,.34,.15,.72,G2)
    P.taper((-.30,.30,-.92,-.30),.13,(-.24,.24,-.80,-.30),.40,B0,B1)
    for sg in(-1,1):P.taper(tuple(sorted((sg*.26,sg*.46)))+(-.40,.34),.12,tuple(sorted((sg*.30,sg*.50)))+(-.44,.40),.42,B0,B1);T.box(sg*.26,.42,-.44,sg*.52,.46,.42,G);T.rod((sg*.30,.12,-.92),(sg*.25,.40,-.80),.028,G);T.ball((sg*.30,.14,-.93),.05,G,n=7,m=4);T.rod((sg*.40,.10,-.94),(sg*.40,.46,-.98),.022,G);T.box(sg*.40-.05,.46,-1.03,sg*.40+.05,.58,-.93,'FFF0B0',emi=1.2,cast=False);T.box(sg*.40-.06,.58,-1.04,sg*.40+.06,.61,-.92,G)
    T.box(-.31,.10,-.96,.31,.15,-.90,G);T.box(-.05,.40,-.80,.05,.42,-.30,G);h_=Px(9,8).art(1,1,['.##.##.','#######','#######','.#####.','..###..','...#...'],{'#':'FFFFFF'}).t();T.dec([(.12,.36,-.905),(-.12,.36,-.905),(-.12,.17,-.93),(.12,.17,-.93)],h_,(0,.2,-1),emi=1)
    axles(T);P.taper((-.36,.36,.30,.80),.13,(-.42,.42,.30,.86),.52,B0,B1);T.box(-.44,.52,.28,.44,.56,.88,G);[T.ball((x,.58,.84),.045,G,n=6,m=4) for x in(-.40,-.20,0,.20,.40)];plate(T,'КОТ',.25,.835,.44,.86);lights(T,.32,.27,.86,.045,.09);pipes(T,G,G2)
    # корона вместо антикрыла
    T.cyl((0,.62,.62),.20,.23,.12,G,n=10,emi=1.02);T.cyl((0,.56,.62),.06,.06,.08,G2,n=8)
    for i in range(5):t=i/5*6.283+.3;T.cyl((.20*math.cos(t),.72,.62+.20*math.sin(t)),.055,.008,.14,G,n=5,emi=1.02);T.ball((.20*math.cos(t),.87,.62+.20*math.sin(t)),.034,('FF5A78','5AD8F2','8CF2A4')[i%3],n=6,m=4,emi=1.15,cast=False)
    P.ears(.16,.39,-.42,B0,.95,'FFB3C6');seat(T,'E8DCF4','FFFFFF');T.box(-.20,.60,.12,.20,.68,.20,G)
BODY=(claw,box_,slipper,bath,rocket,cake_,fish_,crown_)
def rudder(s):s.frus(.115,.115,0,.03,flat('3A3458'),flat('5A5080'),n=12);s.box(-.10,.031,-.014,.10,.036,.014,flat('C8D0E4'));s.box(-.014,.031,0,.014,.036,.10,flat('C8D0E4'))
# ---------------------------------------------------------------- колёса: радиус 1, ширина 1 (растягиваются в игре), ось x
TREAD=tex(8,8,lambda x,y:rgb('3A3354') if (x+y//2)%4 else rgb('575077'))
def wheel(s,i):
    M=rz(math.pi/2);C=lambda x,r0,r1,l,c,top=None,n=14,**k:s.frus(r0,r1,0,l,F(c),None if top is None else F(top),n=n,M=M,o=(x,0,0),**k)
    def both(r0,r1,l,c,top,n=12,x=.5,**k):
        for e in(-1,1):s.frus(r0,r1,0,l,F(c),F(top),n=n,M=rz(-math.pi/2 if e>0 else math.pi/2),o=(e*x,0,0),**k)
    def dots(x,r,m,c,w=.10,d=.03,**k):
        for e in(-1,1):
            for j in range(m):t=j/m*6.283;s.box(-d,-w,-w,d,w,w,F(c),M=rx(-t),o=(e*x,r*math.sin(t),r*math.cos(t)),**k)
    if i==0:C(.5,1,1,1,TREAD,k=5);both(1,.88,.05,'302A48','302A48',14);both(.62,.56,.13,'E8ECF8','FFFFFF');both(.30,.26,.20,'FFC93C','FFE27A',8);dots(.63,.44,5,'8C86B0',.07)
    elif i==1:                                                                                          # печенька с кремом
        a,b='B9763E','FFF3DC'
        for x0,l,r0,r1,c in((.5,.10,.90,1,a),(.40,.18,1,1,a),(.22,.44,.92,.92,b),(-.22,.18,1,1,a),(-.40,.10,1,.90,a)):C(x0,r0,r1,l,tex(8,8,lambda x,y,c=c:rgb(c)*(.90 if (x*3+y*5)%7==0 else 1)),c,k=5)
        both(.90,.90,.004,a,tex(16,16,lambda x,y:rgb(a)*(1.10 if (x*5+y*3)%9==0 else 1)));dots(.52,.56,6,'5A3422',.10,.05);dots(.52,.16,1,'5A3422',.12,.05)
    elif i==2:                                                                                          # пончик
        n=16;R=.64
        for e in(-1,1):
            for (r0,x0),(r1,x1),c in(((1.,.0),(.96,.26),'E8A860'),((.96,.26),(.82,.46),'FF9CC0'),((.82,.46),(.60,.52),'FF9CC0'),((.60,.52),(.40,.42),'FF9CC0'),((.40,.42),(.30,.20),'E8A860')):s.frus(r0,r1,0,x1-x0+1e-4,F(c),None,n=n,M=rz(-math.pi/2 if e>0 else math.pi/2),o=(e*x0,0,0))
        both(.31,.31,.01,'8A5A34','6A4226',12,x=.18)
        q=random.Random(3)
        for e in(-1,1):
            for j in range(16):t=q.uniform(0,6.283);r=q.uniform(.50,.86);s.box(-.03,-.035,-.09,.03,.035,.09,flat(('FFFFFF','FFE27A','7CC4F2','9FE3A4')[j%4]),M=rx(-t+q.uniform(-.8,.8)),o=(e*(.535 if r<.8 else .47),r*math.sin(t),r*math.cos(t)))
    elif i==3:                                                                                          # катушка ниток
        C(.5,1,1,.16,WOODL,WOODL);C(-.34,1,1,.16,WOODL,WOODL);C(.34,.84,.84,.68,tex(16,16,lambda x,y:rgb('FF6EB4')*(.82 if y%3==0 else 1.08 if (x+y)%7==0 else 1)),k=8);both(.999,.999,.004,'E0B383',WOODL);both(.22,.22,.012,'8A5A34','5A3A22',8);dots(.51,.62,6,'B9825A',.07,.02)
    elif i==4:                                                                                          # неон
        C(.5,1,1,1,'241E44');both(1,.90,.05,'241E44','241E44',14)
        for x0 in(.34,-.24):C(x0,1.015,1.015,.10,'5CE8F2',emi=1.2,cast=False)
        both(.80,.80,.10,'5CE8F2','1A1636',14,emi=0);both(.80,.78,.075,'5CE8F2','5CE8F2',14,emi=1.2,cast=False);both(.62,.60,.11,'2E2654','2E2654',12);both(.24,.20,.16,'FF6EE0','FFC0F4',8,emi=1.2,cast=False);dots(.62,.42,5,'FF6EE0',.06,emi=1.2,cast=False)
    else:                                                                                               # золотые
        C(.5,1,1,1,TREAD,k=5);both(1,.88,.05,'302A48','302A48',14);both(.70,.64,.12,'E8A93A','FFD23F');both(.34,.28,.20,'FFF0B0','FFFFFF',8,emi=1.03);dots(.63,.48,6,'FFF0B0',.08,emi=1.03)
        s.poly
# ---------------------------------------------------------------- гонщики
def recolor(T,fn):o=T.copy();v=o[...,3]>0;o[v,:3]=fn(o[v,:3],np.argwhere(v));return np.clip(o,0,255).astype(np.float32)
def calico():
    """Булка: белая, с рыжими и чёрными пятнами"""
    a=CATS['cream'];r=CATS['ginger'];k=CATS['tuxedo'];o=a.copy();h,w=a.shape[:2];yy,xx=np.mgrid[0:h,0:w];d=np.abs(a[...,:3]-r[...,:3]).sum(-1)>24;fur=d&(a[...,3]>0);n=np.sin(xx*.62+1.3)+np.sin(yy*.71+.4)+np.sin((xx+yy)*.43+2.)
    w_=a[...,:3]*.35+np.array([255,250,244])*.65;o[fur,:3]=w_[fur];m=fur&(n>.75);o[m,:3]=r[m,:3];m=fur&(n<-1.15);o[m,:3]=np.clip(k[m,:3]*1.05,0,255);return o
def coal():
    """Уголёк: чёрный, с янтарными глазами и голубым отливом"""
    k=CATS['tuxedo'].copy();lum=k[...,:3].mean(-1);v=k[...,3]>0;w=v&(lum>150)&(np.abs(k[...,0]-k[...,2])<26);k[w,:3]=k[w,:3]*.32+np.array([44,46,70])*.4;f=v&(lum<=110);k[f,:3]=k[f,:3]*.80+np.array([0,2,14]);g=v&(k[...,1]>k[...,0]+24)&(k[...,1]>k[...,2]+40);k[g,:3]=np.array([255,196,58]);return k.astype(np.float32)
COAT6=[CATS['ginger'],CATS['grey'],CATS['cream'],CATS['tuxedo'],calico(),coal()];FUR=('E8924A','98A2B8','F3E0C6','4A4462','FFF6EE','34344E')
CK=1.42/32;SEAT=(0,-.02,-.02);POSE={'leg_l':(-1.40,.18,0),'leg_r':(-1.40,-.18,0),'body':(-.10,0,0),'arm_l':(.12,-.25,0),'arm_r':(.12,.25,0),'head':(.10,0,0),'tail':(.9,.5,0)}
def driver(s,c,only=None,rot=None):r=dict(POSE);r.update(rot or {});return s.cat(SEAT,scale=CK,rot=r,T=COAT6[c],hide=('lids','parcel','scooter','bag'),only=only)
def neck():s=Scene((0,0,0),0,0,40);return driver(s,0)['head']
HM,HO=neck()                                                                  # куда смотрит и где стоит голова
def onhead(s,fn,*a):
    """нарисовать шапку: внутри — пиксели котика, y вниз, лицо на −z"""
    q=Scene((0,0,0),0,0,40);fn(lambda x0,y0,z0,x1,y1,z1,c,**k:q.box(min(x0,x1),y0,z0,max(x0,x1),y1,z1,F(c),k=1,**k),*a)
    for P,UV,ti,n,e,al,two,cast in q.polys:s.poly(P@HM.T+HO,UV,q.tx[ti],HM@n,e,al,two,cast)
def helm_p(B):B(-6.7,-10.9,-4.5,6.7,-2.6,5.3,B0);B(-6.75,-10.95,-5.7,6.75,-9.0,-4.4,B1);B(-6.95,-9.2,-6.2,6.95,-8.6,-3,B3)
def helm_t(B):
    B(-1.7,-11.2,-5.9,1.7,-8.8,5.0,'FFFFFF');B(-1.7,-11.1,4.8,1.7,-2.5,5.6,'FFFFFF');[B(sg*6.6,-7,-1.6,sg*7.1,-4,1.6,'FFFFFF') for sg in(-1,1)]
def helm_e(B,c):
    for sg in(-1,1):
        for w,h0,h1,z0,z1,cc in((2.5,10.8,12.2,-1.3,1.3,c),(1.8,12.2,13.6,-1.1,1.1,c),(1.0,13.6,15.0,-.9,.9,c),(1.4,10.9,12.4,-1.6,-1.2,'FF9DB8'),(.7,12.4,13.6,-1.4,-1.0,'FF9DB8')):x=sg*(4.0+(h0-10.8)*.12);B(x-w,-h1,z0,x+w,-h0,z1,cc)
def cap(s,i):
    """шапки из «Бомберов» — на голову гонщика"""
    q=Scene((0,0,0),0,0,40);bhat(q,i);M=ry(math.pi);T_=np.diag([1,-1,1.])
    for P,UV,ti,n,e,al,two,cast in q.polys:s.poly((P@M.T+V3(0,10,-.5))@T_.T@HM.T+HO,UV,q.tx[ti],HM@T_@(M@n),e,al,two,cast)
HATS=(None,0,1,5,6,4,7,9)                                                     # 0 — шлем (отдельные детали), 1 — без шапки, дальше номера шапок «Бомберов»
def scarf(s,v):
    """шарф развевается: два кадра; красится"""
    M,t=driver(Scene((0,0,0),0,0,40),0)['body'];b=lambda x0,y0,z0,x1,y1,z1,c:s.box(x0,y0,z0,x1,y1,z1,F(c),M=M,o=t,k=1);b(-4.9,-10.9,-3.6,4.9,-9.0,4.7,B1)
    for i in range(4):f=.55 if v==0 else .15;y0=-10.6-i*f*1.6-(.9 if (i+v)%2 else 0);b(1.2,y0,4.6+i*2.3,3.6,y0+.7,7.1+i*2.3,B1 if i%2 else B2);b(-1.2,y0+1.0,4.6+i*2.0,1.0,y0+1.7,6.8+i*2.0,B2 if i%2 else B1)
# ---------------------------------------------------------------- показать карт целиком (для проверки глазами)
PAINT=('FF5068','4AACFF','FF8AC4','9866F8','4AD07E','FFC23A','F6F8FF','5A5478','5CE8CC','FF9A48','B8E04A','FF7AF0')
def show(s,body=0,wheels=0,coat=0,hat=0,paint=0,o=(0,0,0),yaw=0,steer=0):
    P,T=Scene((0,0,0),0,0,40),Scene((0,0,0),0,0,40);BODY[body](At(P),At(T));c=rgb(PAINT[paint])/255;M=ry(yaw)
    def put_(q,tint=None,L=N3,l=(0,0,0),k=(1,1,1)):
        for p,UV,ti,n,e,al,two,cast in q.polys:t=q.tx[ti];t=t if tint is None else np.dstack([t[...,:3]*tint,t[...,3]]);s.poly((p*np.array(k))@L.T@M.T+M@V3(*l)+V3(*o),UV,t,M@L@n,e,al,two,cast)
    put_(P,c);put_(T)
    for sg in(-1,1):
        for x,y,z,r,w,st in((.49,.19,-.60,.19,.18,steer),(.53,.25,.48,.25,.24,0)):q=Scene((0,0,0),0,0,40);wheel(q,wheels);put_(q,None,ry(st),(sg*x,y,z),(w,r,r))
    q=Scene((0,0,0),0,0,40);driver(q,coat,['body','leg_l','leg_r','arm_l','arm_r','tail','tail_tip','head']+([] if HATS[hat] is None else ['ear_l','ear_r']),{'head':(.10,-.35*steer,0)});put_(q)
    if HATS[hat] is None:
        a,b,d=[Scene((0,0,0),0,0,40) for _ in range(3)];onhead(a,helm_p);onhead(b,helm_t);onhead(d,helm_e,FUR[coat]);put_(a,c);put_(b);put_(d)
    elif HATS[hat]:q=Scene((0,0,0),0,0,40);cap(q,HATS[hat]);put_(q)
    q=Scene((0,0,0),0,0,40);scarf(q,0);put_(q,rgb(PAINT[(paint+5)%12])/255);q=Scene((0,0,0),0,0,40);rudder(q);put_(q,None,rx(.9),(0,.47,-.29))
