"""«Бомберы»: пять арен 11x9 клеток (клетка = 1 единица = 16 пикселей) со всем, что вокруг. Середина поля — начало координат."""
from courier_things import *
ST=('garden','ice','neon','orbit','bakery')
X=lambda c:c-5.
Z=lambda r:r-4.
N3=np.eye(3)
VI2='B08CFF'
BL={'garden':dict(sun=(-.45,1,.45),suncol=(.62,.55,.44),up=(.60,.62,.70),dn=(.44,.46,.42),ao=.5,aor=.35,bounce=.16),
 'ice':dict(sun=(-.5,1,.4),suncol=(.46,.40,.34),up=(.52,.60,.80),dn=(.46,.50,.66),ao=.5,aor=.35,bounce=.16),
 'neon':dict(sun=(.3,1,.4),suncol=(.20,.17,.26),up=(.56,.48,.78),dn=(.48,.32,.62),ao=.45,aor=.4,bounce=.12),
 'orbit':dict(sun=(-.45,1,.45),suncol=(.50,.46,.46),up=(.58,.58,.78),dn=(.40,.36,.60),ao=.5,aor=.35,bounce=.12),
 'bakery':dict(sun=(-.45,1,.45),suncol=(.58,.50,.40),up=(.64,.60,.64),dn=(.56,.48,.48),ao=.5,aor=.35,bounce=.18)}
def nw():s=Scene((0,10.55,7.75),0,-.945,46);return s
def put(s,q,o=(0,0,0),M=N3,k=1):
    for P,UV,ti,n,e,a,two,cast in q.polys:s.poly((P*k)@M.T+np.array(o,float),UV,q.tx[ti],M@n,e,a,two,cast)
def floor(s,F,y=0):
    for r in range(9):
        for c in range(11):x,z=X(c),Z(r);s.poly([(x-.5,y,z-.5),(x+.5,y,z-.5),(x+.5,y,z+.5),(x-.5,y,z+.5)],[(0,0),(16,0),(16,16),(0,16)],F(c,r),(0,1,0))
def around(s,t,y=-.02,x=15,z0=-13,z1=8,k=8):
    """земля вокруг поля"""
    for a,b,c,d in((-x,-5.5,z0,z1),(5.5,x,z0,z1),(-5.5,5.5,z0,-4.5),(-5.5,5.5,4.5,z1)):s.poly([(a,y,c),(b,y,c),(b,y,d),(a,y,d)],[(0,0),((b-a)*k,0),((b-a)*k,(d-c)*k),(0,(d-c)*k)],t,(0,1,0),two=False)
def rng(c,r,n=1):return random.Random(c*31+r*17+n*101)
def pil(s,fn):
    i=0
    for r in range(1,9,2):
        for c in range(1,11,2):i+=1;fn(s,X(c),Z(r),i,c,r)
def ringq(s,x,z,r0,r1,c,y=.016,n=18,part=1,emi=1.1,a=1):
    for q in range(n):t0,t1=-q/n*6.283,-(q+part)/n*6.283;s.poly([(x+r1*math.cos(t0),y,z+r1*math.sin(t0)),(x+r1*math.cos(t1),y,z+r1*math.sin(t1)),(x+r0*math.cos(t1),y,z+r0*math.sin(t1)),(x+r0*math.cos(t0),y,z+r0*math.sin(t0))],[(0,0)]*4,flat(c),(0,1,0),emi=emi,a=a,two=False,cast=False)
def discq(s,x,z,r,c,y=.014,n=18,emi=1.1,a=1):s.poly([(x+r*math.cos(-q/n*6.283),y,z+r*math.sin(-q/n*6.283)) for q in range(n)],[(0,0)]*n,flat(c),(0,1,0),emi=emi,a=a,cast=False)
# ================================================================ сад
def grass(c):
    b=rgb(c);return tex(16,16,lambda x,y:b*(1.10 if (x*7+y*13+x*y)%23==0 else .90 if (x*7+y*13+x*y)%23==7 else 1))
def tree(s,x,z,k,i,cols=('5AB860','6CC468','F2A0C0')):
    s.frus(.20*k,.16*k,0,1.0*k,flat('9A6A48'),None,n=8,o=(x,0,z))
    for y,R in((.9,.95),(1.45,.78),(1.95,.5)):s.ball(R*k,speck(cols[i%len(cols)],[-14,14],i,p=.5),n=12,m=7,o=(x,y*k,z))
def arena_garden(s):
    a,b=grass('A8DE7C'),grass('98D26E');floor(s,lambda c,r:a if (r+c)%2 else b);around(s,grass('7CC25E'))
    st=tex(16,16,lambda x,y:rgb('D8CFE4')*(.80 if y in(0,8) or x==(4 if y<8 else 12) else 1.05 if y in(1,9) else 1))
    def p(s,x,z,i,c,r):
        s.box(x-.46,0,z-.46,x+.46,.52,z+.46,st,k=16);s.box(x-.5,.50,z-.5,x+.5,.64,z+.5,flat('F0EAF6'));s.box(x-.40,.60,z-.40,x+.40,1.02,z+.40,speck('4FAE5A',[-18,16],i,p=.5),k=16);q=random.Random(i)
        for _ in range(4):a,b=q.uniform(-.3,.3),q.uniform(-.3,.3);cc=q.choice(['FF9AC0','FFFFFF','FFE27A','C8A8FF']);s.box(x+a-.08,1.0,z+b-.08,x+a+.08,1.09,z+b+.08,flat(cc));s.box(x+a-.03,1.08,z+b-.03,x+a+.03,1.12,z+b+.03,flat('FFC94A'))
    pil(s,p)
    def post(x,z):s.box(x-.10,0,z-.10,x+.10,.72,z+.10,flat('FFFFFF'));s.box(x-.13,.70,z-.13,x+.13,.80,z+.13,flat('FF9AC0'))
    for k in range(12):x=-5.65+k*11.3/11;post(x,-4.72);post(x,4.72)
    for k in range(1,9):z=-4.72+k*9.44/9;post(-5.65,z);post(5.65,z)
    for y in(.22,.48):
        for zz in(-4.72,4.72):s.box(-5.65,y,zz-.04,5.65,y+.12,zz+.04,flat('F4EEFA'))
        for xx in(-5.65,5.65):s.box(xx-.04,y,-4.72,xx+.04,y+.12,4.72,flat('F4EEFA'))
    for i,(x,z,k) in enumerate(((-8.4,-3.9,1.0),(8.5,-3.7,1.05),(-9.4,-.8,.85),(9.5,-.7,.9),(-4.6,-7.6,1.0),(4.9,-7.7,1.0),(1.6,-8.0,.9),(-1.6,-7.9,.95),(-8.8,-6.8,1.1),(9.0,-7.0,1.1),(-12,-4,1.2),(12,-4.4,1.2),(-11.6,-8.5,1.2),(11.8,-8.8,1.2),(0,-10.6,1.2),(-6,-10.5,1.2),(6.2,-10.6,1.2))):tree(s,x,z,k,i)
    q=random.Random(5)
    for _ in range(150):
        x,z=q.uniform(-12,12),q.uniform(-9,7.4)
        if abs(x)<6.4 and -5.4<z<5.4:continue
        s.box(x-.05,0,z-.05,x+.05,.12,z+.05,flat(q.choice(['FFFFFF','FF9AC0','FFE27A','C8A8FF'])))
    for x,z in((-7.4,3.2),(7.6,3.4)):                                          # клумбы и лейка
        s.frus(.62,.56,0,.22,st,flat('7A5238'),n=10,o=(x,0,z))
        for j in range(7):t=j*.9;s.rod((x+.33*math.cos(t),.2,z+.33*math.sin(t)),(x+.36*math.cos(t),.5,z+.36*math.sin(t)),.02,flat('4FAE5A'));s.ball(.11,flat(('FF7AA8','FFE27A','FFFFFF','B48CF0')[j%4]),n=6,m=4,o=(x+.36*math.cos(t),.56,z+.36*math.sin(t)))
# ================================================================ каток
SNOW=speck('F0F5FF',[-9,-5,4],4,p=.3);SNOWG=speck('DCE8FA',[-7,-4,5],5,p=.3)
def spruce(s,x,z,k,i=0,lights=True,y=0):
    s.frus(.14*k,.12*k,y,y+.4*k,flat('7A5238'),None,n=7,o=(x,0,z));q=random.Random(i)
    for j,(a,R) in enumerate(((.3,.80),(.85,.62),(1.35,.42))):
        s.frus(R*k,.10*k,y+a*k,y+(a+.78)*k,speck('3E8E6A',[-14,10],i+j,p=.5),None,n=10,o=(x,0,z));s.frus(R*.52*k,.06*k,y+(a+.42)*k,y+(a+.84)*k,SNOW,None,n=10,o=(x,0,z))
        if lights:
            for g in range(5+(j<1)*2):t=g*1.26+j*.6+i;s.ball(.05*max(k,.6),flat(('FF5A6A','FFD23F','5AD8F2','8CF27A')[(g+j)%4]),n=6,m=4,o=(x+R*k*.86*math.cos(t),y+(a+.10)*k,z+R*k*.86*math.sin(t)),emi=1.35,cast=False)
    if lights:star3(s,(x,y+2.05*k,z),1.5*k)
def snowman(s,x,z,k,yaw=0,c='F2566B'):
    M=ry(yaw);o=lambda a,b,d:tuple(np.array((x,0,z))+M@np.array((a,b,d))*k)
    for y,R in((.34,.40),(.88,.29),(1.28,.21)):s.ball(R*k,SNOW,n=12,m=7,o=o(0,y,0))
    s.frus(.24*k,.24*k,1.05*k,1.14*k,flat(c),None,n=10,o=(x,0,z));s.box(.06*k,.72*k,.20*k,.16*k,1.08*k,.30*k,flat(c),M=M,o=(x,0,z));s.rod(o(0,1.28,.18),o(0,1.26,.44),.035*k,flat('FF9A3C'))
    for a in(-.08,.08):s.box((a-.025)*k,1.33*k,.17*k,(a+.025)*k,1.39*k,.215*k,flat('2A2440'),M=M,o=(x,0,z))
    for sg in(-1,1):s.rod(o(sg*.25,.92,0),o(sg*.62,1.2,.05),.025*k,flat('7A5238'))
    s.frus(.26*k,.26*k,1.44*k,1.48*k,flat('3A3058'),flat('3A3058'),n=10,o=(x,0,z));s.frus(.17*k,.16*k,1.48*k,1.72*k,flat('3A3058'),flat('4A4070'),n=10,o=(x,0,z))
def gift(s,x,y,z,k,c,r,M=N3,h=1):
    t=tex(16,16,lambda a,b:rgb(r) if a in(7,8) else rgb(c)*(1.06 if (a//2+b//2)%4==0 else 1));tt=tex(16,16,lambda a,b:rgb(r) if a in(7,8) or b in(7,8) else rgb(c)*(1.06 if (a//2+b//2)%4==0 else 1));s.box(-k/2,0,-k/2,k/2,k*h,k/2,t,top=tt,M=M,o=(x,y,z),k=16/k)
    for sg in(-1,1):s.box(sg*.17*k-.12*k,k*h,-.07*k,sg*.17*k+.12*k,k*h+.13*k,.07*k,flat(rgb(r)*1.05),M=M@rz(sg*.35),o=(x,y,z))
    s.box(-.07*k,k*h,-.07*k,.07*k,k*h+.10*k,.07*k,flat(rgb(r)*.9),M=M,o=(x,y,z))
def lamp(s,x,z,c='FFE9A8'):
    s.box(x-.05,0,z-.05,x+.05,1.5,z+.05,flat('3A3A5C'));s.box(x-.14,0,z-.14,x+.14,.12,z+.14,flat('3A3A5C'));s.box(x-.15,1.5,z-.15,x+.15,1.84,z+.15,flat(c),emi=1.3,cast=False);s.box(x-.19,1.84,z-.19,x+.19,1.92,z+.19,SNOW)
def arena_ice(s):
    def ice(i):
        q=random.Random(i);b=rgb('BFE6F8' if i%2 else 'B0DCF4');ln=[(q.randint(0,15),q.randint(0,15),q.choice((1,-1)),q.randint(3,8)) for _ in range(2)]
        def f(x,y):
            for a,c,d,l in ln:
                if 0<=x-a<l and y==c+(x-a)*d:return np.minimum(255,b*1.10+6)
            return b*(1.04 if (x+y)%16<2 else 1)
        return tex(16,16,f)
    T=[ice(i) for i in range(8)];floor(s,lambda c,r:T[(r+c)%2+2*((c*3+r*5)%4)]);around(s,SNOWG)
    for c in(5,):                                                               # разметка катка
        ringq(s,0,0,.62,.70,'F2566B',.006,24,emi=0);discq(s,0,0,.10,'F2566B',.006,10,emi=0)
    for x in(-2.5,2.5):s.poly([(x-.05,.004,-4.5),(x+.05,.004,-4.5),(x+.05,.004,4.5),(x-.05,.004,4.5)],[(0,0)]*4,flat('5A9CF2'),(0,1,0))
    ib=tex(16,16,lambda x,y:rgb('9CCBEA')*(1.12 if x in(0,1) or y in(0,1) else .88 if x>13 or y>13 else 1.05 if (x+y)%9==0 else 1))
    def p(s,x,z,i,c,r):
        s.box(x-.45,0,z-.45,x+.45,.62,z+.45,ib,k=16/.9);s.box(x-.48,.58,z-.48,x+.48,.74,z+.48,SNOW)
        q=i%3
        if q==0:spruce(s,x,z,.36,i,y=.70)
        elif q==1:gift(s,x-.05,.74,z,.40,('F2566B','5AA6EE','7CD47A','C08CF2')[i//3%4],'FFF0C0',ry(.4+i))
        else:s.ball(.24,SNOW,n=10,m=6,o=(x-.12,.86,z+.08));s.ball(.17,SNOW,n=9,m=5,o=(x+.18,.82,z-.12));s.ball(.13,SNOW,n=8,m=5,o=(x+.14,.80,z+.2))
    pil(s,p)
    wd=tex(16,16,lambda x,y:rgb('B0764E')*(.84 if y%8==7 else 1.06 if y%8==0 else 1))
    for zz in(-4.74,4.74):s.box(-5.86,0,zz-.13,5.86,.46,zz+.13,wd);s.box(-5.90,.45,zz-.17,5.90,.56,zz+.17,SNOW)
    for xx in(-5.70,5.70):s.box(xx-.13,0,-4.74,xx+.13,.46,4.74,wd);s.box(xx-.17,.45,-4.9,xx+.17,.56,4.9,SNOW)
    CL=('FF5A6A','FFD23F','5AD8F2','8CF27A','FF8AD8')
    for k in range(24):x=-5.5+k*11/23;s.ball(.07,flat(CL[k%5]),n=6,m=4,o=(x,.30,-4.58),emi=1.35,cast=False);s.ball(.07,flat(CL[(k+2)%5]),n=6,m=4,o=(x,.30,4.90),emi=1.35,cast=False)
    for k in range(20):
        z=-4.4+k*8.8/19
        for sg in(-1,1):s.ball(.07,flat(CL[(k+sg)%5]),n=6,m=4,o=(sg*5.55,.30,z),emi=1.35,cast=False)
    for i,(x,z,k) in enumerate(((-8.6,-4.2,1.25),(8.8,-4.0,1.3),(-9.9,-1.0,1.1),(10,-.8,1.1),(-4.2,-7.6,1.3),(4.6,-7.7,1.35),(-8.8,-7.8,1.4),(9.2,-8.0,1.4),(-12.2,-5,1.4),(12.2,-5,1.4),(0,-9.8,1.5),(-6.4,-10.6,1.5),(6.6,-10.6,1.5),(-12,-9.5,1.6),(12,-9.5,1.6))):spruce(s,x,z,k,i,lights=i<11)
    snowman(s,-1.5,-6.4,1.0,.3);snowman(s,1.7,-6.5,.85,-.3,'5A9CF2');snowman(s,8.0,3.3,.9,-.6,'7CD47A')
    for x,z in((-6.7,-5.6),(6.7,-5.6),(-6.9,4.0),(6.9,4.9)):lamp(s,x,z)
    for i,(x,z,k) in enumerate(((-7.7,2.6,.8),(-8.4,3.3,.6),(-7.4,3.5,.5),(7.2,-6.8,.7),(-7.4,-6.9,.65))):gift(s,x,0,z,k,('F2566B','5AA6EE','8CD46A','C08CF2','FFB03A')[i],'FFF6D8',ry(i*.7))
    q=random.Random(3)
    for _ in range(26):
        x,z=q.uniform(-12,12),q.uniform(-10,7);k=q.uniform(.18,.5)
        if abs(x)<6.6 and -5.8<z<5.8:continue
        s.ball(k,SNOW,n=9,m=5,sy=.5,y0=0,o=(x,-.02,z))
# ================================================================ неон
def nsign(i):
    A=[(['.##.##.','#######','#######','.#####.','..###..','...#...'],MG),(PAW,CY),(['...#...','..###..','#######','.#####.','.#####.','.##.##.','#.....#'],YE),(['...##','..##.','.####','...##','..##.','.##..','.#...'],GR),(['..###..','.#...#.','#.....#','#.....#','.#...#.','..###..'],VI2)][i%5];return art_t(A[0],{'#':A[1]},'1A1238',2)
def arena_neon(s):
    def fl(c,r):
        e=((c+r)%2);b=rgb('2C2454' if e else '352A62')
        belt=(c,r) in BELT
        def f(x,y):
            if x==0 or y==0:return rgb('6A4AC8')*(.9 if e else .75)
            if belt:return rgb('241C46')*(1.0 if (x+y)%2 else 1.25)
            return b*(1.18 if x==1 or y==1 else 1.10 if (x*5+y*3)%37==0 else 1)
        return tex(16,16,f)
    floor(s,fl)
    for (c,r) in BELT:                                                          # бортики ленты
        d=BELT[c,r];x,z=X(c),Z(r)
        for a,b,cc in(((-.47,-.40),(-.5,.5),CY),((.40,.47),(-.5,.5),CY)):
            P=[(x+a[0],.008,z+b[0]),(x+a[1],.008,z+b[0]),(x+a[1],.008,z+b[1]),(x+a[0],.008,z+b[1])] if d in(1,2) else [(x+b[0],.008,z+a[0]),(x+b[1],.008,z+a[0]),(x+b[1],.008,z+a[1]),(x+b[0],.008,z+a[1])]
            s.poly(P,[(0,0)]*4,flat(cc),(0,1,0),emi=1.2,cast=False)
    def p(s,x,z,i,c,r):
        e=(CY,MG,VI2,YE)[(c//2+r//2)%4];s.box(x-.44,0,z-.44,x+.44,.84,z+.44,flat('2A2050'),top=flat('1E1640'),k=16)
        for a in(-1,1):
            s.box(x-.47,.78,z+a*.44-.03,x+.47,.86,z+a*.44+.03,flat(e),emi=1.3,cast=False);s.box(x+a*.44-.03,.78,z-.47,x+a*.44+.03,.86,z+.47,flat(e),emi=1.3,cast=False);s.box(x+a*.44-.025,0,z+.42,x+a*.44+.025,.8,z+.47,flat(e),emi=1.15,cast=False)
        t=nsign(c//2+r//2*2);h,w=t.shape[:2];k=.66/max(h,w);s.poly([(x-w*k/2,.865,z-h*k/2),(x+w*k/2,.865,z-h*k/2),(x+w*k/2,.865,z+h*k/2),(x-w*k/2,.865,z+h*k/2)],[(0,0),(w,0),(w,h),(0,h)],t,(0,1,0),emi=1.2,cast=False)
        for k in range(3):s.box(x-.28+k*.2,.22,z+.44,x-.16+k*.2,.52-.1*(k%2),z+.455,flat((MG,CY,YE)[(k+i)%3]),emi=1.1,cast=False)
    pil(s,p)
    s.box(-6.3,-1.0,-5.3,6.3,-.02,5.3,flat('241C46'),top=flat('2E2458'))
    for sg in(-1,1):
        s.box(sg*5.72-.14,0,-4.86,sg*5.72+.14,.30,4.86,flat('3A2E6C'),top=flat('4A3E84'));s.box(sg*5.72-.05,.30,-4.86,sg*5.72+.05,.38,4.86,flat(MG if sg<0 else CY),emi=1.35,cast=False)
        s.box(-5.86,0,sg*4.72-.14,5.86,.30,sg*4.72+.14,flat('3A2E6C'),top=flat('4A3E84'));s.box(-5.86,.30,sg*4.72-.05,5.86,.38,sg*4.72+.05,flat(VI2 if sg<0 else YE),emi=1.35,cast=False)
        s.box(sg*6.28-.03,-1.0,-5.3,sg*6.28+.03,-.6,5.3,flat(MG),emi=1.2,cast=False)
    s.box(-6.3,-.9,5.28,6.3,-.6,5.34,flat(CY),emi=1.2,cast=False)
    # город внизу
    G0=-16.;gt=tex(16,16,lambda x,y:rgb('8A3AC8') if x==0 or y==0 else rgb('120C30'));s.poly([(-34,G0,-40),(34,G0,-40),(34,G0,12),(-34,G0,12)],[(0,0),(200,0),(200,150),(0,150)],gt,(0,1,0),emi=.9,cast=False)
    q=random.Random(8)
    def wins(c,seed):
        r=random.Random(seed);d=rgb('1A1440');on=[[r.random()<.42 for _ in range(8)] for _ in range(8)]
        return tex(16,16,lambda x,y:rgb(c) if x%2==1 and y%2==1 and on[y//2][x//2] else d)
    W_=[wins(c,i) for i,c in enumerate((CY,MG,YE,VI2,'FFB45A'))]
    for gx in range(-7,8):
        for gz in range(-8,3):
            x,z=gx*4.1+q.uniform(-.5,.5),gz*4.2+q.uniform(-.5,.5)
            if abs(x)<7.8 and -7<z<8:h=q.uniform(1,5)
            else:h=q.uniform(3,13)
            if q.random()<.12:continue
            a,b=q.uniform(1.0,1.6),q.uniform(1.0,1.6);i=q.randrange(5);s.box(x-a,G0,z-b,x+a,G0+h,z+b,W_[i],top=flat('2A2058'),k=6,emi=.9,cast=False)
            if q.random()<.55:c=(CY,MG,YE,VI2)[i%4];[s.box(x-a,G0+h,z+v*b-.08,x+a,G0+h+.16,z+v*b+.08,flat(c),emi=1.2,cast=False) for v in(-1,1)]
            if q.random()<.25 and h>6:s.box(x-.05,G0+h,z-.05,x+.05,G0+h+1.8,z+.05,flat('4A3E84'),emi=.9,cast=False);s.box(x-.12,G0+h+1.8,z-.12,x+.12,G0+h+2.04,z+.12,flat('FF5A6A'),emi=1.4,cast=False)
    for x,z,i in((-9.3,-6.6,1),(9.4,-6.6,0),(-9.4,2.6,4),(9.5,2.8,2)):          # голограммы на вышках
        s.box(x-.09,-9,z-.09,x+.09,.9,z+.09,flat('3A2E6C'));t=nsign(i);h,w=t.shape[:2];k=2.0/max(h,w);M=ry(-.5*np.sign(x))@rx(-.75);P=[(-w*k/2,h*k/2,0),(w*k/2,h*k/2,0),(w*k/2,-h*k/2,0),(-w*k/2,-h*k/2,0)];s.poly(s.tf(P,M,(x,1.6,z)),[(0,0),(w,0),(w,h),(0,h)],t,M@np.array([0,0,1.]),emi=1.2,cast=False)
        s.box(-w*k/2-.08,-h*k/2-.08,-.12,w*k/2+.08,h*k/2+.08,-.02,flat('4A3E84'),M=M,o=(x,1.6,z))
BELT={}
for _x in range(2,8):BELT[_x,2]=4
for _y in range(2,6):BELT[8,_y]=2
for _x in range(8,2,-1):BELT[_x,6]=3
for _y in range(6,2,-1):BELT[2,_y]=1
# ================================================================ орбита
TELE=((0,4),(10,4),(5,0),(5,8))
def arena_orbit(s):
    def pl(c):
        def f(x,y):
            b=rgb(c)
            if x==0 or y==0:return b*.70
            if x==1 or y==1:return b*1.18
            if x in(3,13) and y in(3,13):return b*.72
            return b
        return tex(16,16,f)
    a,b=pl('5A64A6'),pl('4E5898');floor(s,lambda c,r:a if (r+c)%2 else b)
    def p(s,x,z,i,c,r):
        e=(CY,MG,VI2)[(c//2+r//2*2)%3];s.box(x-.46,0,z-.46,x+.46,.82,z+.46,flat('4A5088'),top=flat('8088C4'),k=16);s.box(x-.34,.80,z-.34,x+.34,.90,z+.34,flat('5C649E'))
        for a in(-1,1):s.box(x-.47,.70,z+a*.46-.03,x+.47,.78,z+a*.46+.03,flat(e),emi=1.25,cast=False);s.box(x+a*.46-.03,.70,z-.47,x+a*.46+.03,.78,z+.47,flat(e),emi=1.25,cast=False)
        s.poly([(x-.2,.905,z-.2),(x+.2,.905,z-.2),(x+.2,.905,z+.2),(x-.2,.905,z+.2)],[(0,0),(8,0),(8,8),(0,8)],flat(e),(0,1,0),emi=1.2)
    pil(s,p)
    s.box(-5.9,-.9,-4.9,5.9,-.02,4.9,flat('3E4474'),top=flat('525A92'));s.box(-4.6,-1.6,-3.6,4.6,-.9,3.6,flat('343A66'))
    for sg in(-1,1):s.box(sg*5.72-.16,0,-4.88,sg*5.72+.16,.34,4.88,flat('5A629C'),top=flat('8C94D0'));s.box(sg*5.72-.05,.33,-4.88,sg*5.72+.05,.39,4.88,flat(MG if sg<0 else CY),emi=1.3);s.box(-5.88,0,sg*4.72-.16,5.88,.34,sg*4.72+.16,flat('5A629C'),top=flat('8C94D0'));s.box(-5.88,.33,sg*4.72-.05,5.88,.39,sg*4.72+.05,flat(VI2 if sg<0 else YE),emi=1.3)
    for x in(-5.72,5.72):
        for z in(-4.72,4.72):s.frus(.42,.34,0,.7,flat('8C94D0'),flat('C8D0F4'),n=12,o=(x,0,z));s.ball(.22,flat(YE),n=10,m=6,o=(x,.85,z),emi=1.35,cast=False)
    for (c,r) in TELE:discq(s,X(c),Z(r),.49,'2A1A5C',.004,18,emi=.9)
    for sg in(-1,1):                                                            # солнечные батареи и антенна
        s.rod((sg*5.9,-.5,-2.6),(sg*7.0,-.5,-2.6),.09,flat('8C94D0'));pv=tex(16,16,lambda x,y:rgb('BFD0FF') if x%4==0 or y%8==0 else rgb('2E4AA8')*(1.1 if (x+y)%3==0 else 1));s.box(sg*8.4-1.4,-.55,-3.5,sg*8.4+1.4,-.45,-1.7,flat('8C94D0'),top=pv)
        s.rod((sg*5.9,-.5,2.3),(sg*6.8,-.5,2.3),.09,flat('8C94D0'));s.box(sg*7.7-.9,-.55,1.5,sg*7.7+.9,-.45,3.1,flat('8C94D0'),top=pv)
    s.rod((3.2,-.5,-4.9),(3.2,.6,-6.0),.07,flat('8C94D0'));s.frus(.12,.72,0,.34,flat('C8D0F4'),flat('E8ECFF'),n=14,M=rx(.7),o=(3.2,.6,-6.0));s.ball(.10,flat('FF5A6A'),n=7,m=4,o=(3.2,1.1,-5.6),emi=1.4,cast=False)
def sky_orbit(w=560,h=380):
    b=np.zeros((h,w,3));C=[rgb(c) for c in('140F3C','1C1658','241C6C')];t=np.linspace(0,1,h)*2;i=np.minimum(t.astype(int),1);g=np.array([C[k]*(1-(q-k))+C[k+1]*(q-k) for k,q in zip(i,t)]);b[:]=np.round(g/5)[:,None]*5;r=random.Random(5);yy,xx=np.mgrid[0:h,0:w]
    def cloud(cx,cy,sx,sy,c,a,sd):
        nonlocal b
        q=np.random.RandomState(sd);n=np.zeros((h,w),np.float32)
        for k in(8,16,32):n+=cv2.resize(q.rand(h//k+2,w//k+2).astype(np.float32),(w,h),interpolation=cv2.INTER_CUBIC)*k/32
        g=np.exp(-(((xx-cx)/sx)**2+((yy-cy)/sy)**2));v=np.clip((n/n.max()-.38)*2.1,0,1)*g*a;v=(np.floor(v*7)/7)[...,None];b=b*(1-v)+rgb(c)*v
    for q in((60,280,120,100,'8A3AC8',.75,1),(500,90,110,100,'2E7AC8',.7,2),(60,80,90,80,'E05AA8',.5,3),(500,310,100,90,'C84A9A',.6,6),(280,40,160,60,'5A4AD8',.4,9)):cloud(*q)
    for _ in range(620):
        x,y=r.randrange(w),r.randrange(h);v=r.choice([150,200,255]);b[y,x]=np.maximum(b[y,x],np.array([v,v*.95,255])*r.uniform(.5,1))
        if r.random()<.08:
            for d in((0,1),(1,0),(0,-1),(-1,0)):
                if 0<=y+d[0]<h and 0<=x+d[1]<w:b[y+d[0],x+d[1]]=np.maximum(b[y+d[0],x+d[1]],150)
    def ball(cx,cy,R,c,bands=()):
        d=np.hypot(xx-cx,yy-cy);m=d<R;nx,ny=(xx-cx)/R,(yy-cy)/R;nz=np.sqrt(np.clip(1-nx**2-ny**2,0,1));l=np.floor(np.clip(nx*-.5+ny*-.6+nz*.62,0,1)*6)/6;base=rgb(c)*np.ones((h,w,3))
        for y0,y1,k in bands:z=ny+.10*nx+.03*np.sin(nx*9);base=np.where(((z>y0)&(z<y1))[...,None],rgb(k),base)
        return m,base*(.42+.72*l)[...,None]
    def ring_(cx,cy,a,c,rot,wd,back):
        X=(xx-cx)*math.cos(rot)+(yy-cy)*math.sin(rot);Y=-(xx-cx)*math.sin(rot)+(yy-cy)*math.cos(rot);d=np.hypot(X/a,Y/c);return (np.abs(d-1)<wd)&((Y<0) if back else (Y>=0))
    px,py=62,150;b[ring_(px,py,50,12,-.3,.09,True)]=rgb('8CC8FF')*.7;m,c=ball(px,py,28,'FF9AC0',[(-.6,-.35,'FFC0D8'),(-.1,.15,'E87AA8'),(.4,.6,'FFC0D8')]);b=np.where(m[...,None],c,b);b[ring_(px,py,50,12,-.3,.09,False)]=rgb('8CC8FF')
    px,py=498,190;m,c=ball(px,py,20,'FFE27A');b=np.where(m[...,None],c,b)
    for dx,dy,r_ in((-7,-5,3.8),(6,2,3),(-2,9,3.2),(8,-9,2.2),(-12,6,2)):b[(np.hypot(xx-px-dx,yy-py-dy)<r_)&m]=rgb('D8A83C')
    m,c=ball(300,372,60,'5AB4F2',[(-.8,-.5,'8CE0B0'),(-.3,-.1,'FFFFFF'),(.1,.4,'8CE0B0')]);b=np.where(m[...,None],c,b);return b
# ================================================================ пекарня: кухонный стол
WAF=tex(16,16,lambda x,y:rgb('E8B06A')*(.76 if x%4==0 or y%4==0 else 1.08 if x%4==1 or y%4==1 else 1))
def oven(s,x,z,sg):
    """печка у края ряда, дверцей к полю; sg — в какую сторону поле"""
    M=ry(sg*math.pi/2);o=(x,0,z);s.box(-.44,0,-.34,.44,.86,.30,flat('F2566B'),top=flat('FF8A9A'),M=M,o=o);s.box(-.36,.10,.28,.36,.62,.33,flat('4A2A3C'),M=M,o=o);s.box(-.28,.18,.32,.28,.54,.345,flat('FFB03A'),M=M,o=o,emi=1.15,cast=False);s.box(-.30,.66,.30,.30,.70,.38,flat('FFF0DC'),M=M,o=o)
    for a in(-.26,0,.26):s.box(a-.05,.74,.29,a+.05,.82,.34,flat('FFE9A8'),M=M,o=o)
    s.frus(.10,.10,.86,1.10,flat('B8405A'),flat('5A2A3C'),n=8,M=M,o=o)
def arena_bakery(s):
    a,b=[speck(c,[-5,5],i,p=.25) for i,c in enumerate(('FBE9D4','FBBFCF'))];floor(s,lambda c,r:a if (r+c)%2 else b);tw=tex(16,16,lambda x,y:rgb('A8714E')*(.86 if y%8==7 else 1.05 if y%8==0 else 1+.04*((x//5+y//8)%2)));around(s,tw)
    q=random.Random(6)
    for _ in range(46):                                                         # мука и крошки на столе
        x,z=q.uniform(-12,12),q.uniform(-9,7)
        if abs(x)<6.7 and -5.4<z<5.4:continue
        discq(s,x,z,q.uniform(.08,.45),'FFF6EA',-.012+q.uniform(0,.004),9,emi=0)
    kinds=[('pink','van'),('choc','choc'),('mint','van'),('blue','red'),('lem','choc')]
    def p(s,x,z,i,c,r):
        j=(c*7+r*5)//2%5;ice,sp=kinds[j];h=cake(s,(x,0,z),'square',.475,(('s',5,sp),('c',2,'van'),('s',5,sp)),ice,plate=False,seed=i,k=16,hi=7)
        {0:lambda:berry(s,(x,h,z),1.25),1:lambda:rosette(s,(x,h,z),'FFF6EE',1.5),2:lambda:cherry(s,(x,h,z),1.3),3:lambda:star3(s,(x,h,z),1.3),4:lambda:[blue(s,(x+a,h,z+b),1.35) for a,b in((-.12,.06),(.12,.06),(0,-.12))]}[(j*2+r)%5]()
    pil(s,p)
    cane=tex(16,16,lambda x,y:rgb('FF5A78') if (x+y)//3%2 else rgb('FFFFFF'))
    for zz in(-4.74,4.74):s.box(-5.8,.06,zz-.10,5.8,.28,zz+.10,cane)
    for xx in(-5.62,5.62):s.box(xx-.06,0,-4.74,xx+.06,.24,4.74,WAF)
    for x in(-5.7,5.7):
        for z in(-4.74,4.74):s.ball(.27,swirl_t('FF9CC0'),n=10,m=6,o=(x,.34,z))
    for k in range(9):x=-4.8+k*1.2;macaron(s,(x,.26,-4.74),('F7A8C8','A8DDB8','FFE07A','B8A0F0')[k%4],1.0)
    for r in(0,2,4,6,8):oven(s,-6.05,Z(r),1);oven(s,6.05,Z(r),-1)
    # всё огромное вокруг: скалка, яйца, варенье, торт, мука, венчик, печенье
    s.rod((-9.0,.42,-6.9),(-3.0,.42,-7.7),.40,WOODL);s.rod((-9.9,.42,-6.78),(-9.0,.42,-6.9),.16,flat('F2566B'));s.rod((-3.0,.42,-7.7),(-2.1,.42,-7.82),.16,flat('F2566B'))
    cake(s,(3.6,0,-7.9),'round',1.5,(('s',12,'choc'),('c',4,'van'),('s',12,'choc')),'pink',k=12,seed=4,hi=9)
    for j in range(8):t=j/8*6.283;berry(s,(3.6+1.1*math.cos(t),2.45,-7.9+1.1*math.sin(t)),1.7)
    for x,z,y in((-9.4,1.6,0),(-8.6,2.7,0),(-9.7,3.1,0)):s.ball(.52,speck('FFF0E0',[-5,4],3,p=.3),n=12,m=8,sy=1.25,o=(x,.58,z))
    s.frus(.95,.95,0,1.7,tex(24,16,lambda x,y:rgb('FFFFFF') if 3<y<12 and 4<x<20 else rgb('E0304E')),None,n=14,o=(9.3,0,-3.4),a=1);s.frus(1.05,1.05,1.7,2.0,flat('FFD23F'),flat('FFE27A'),n=14,o=(9.3,0,-3.4))
    s.box(-10.6,0,-5.2,-8.4,2.4,-3.6,speck('F4EADA',[-6,4],2,p=.3));s.box(-10.7,2.3,-5.3,-8.3,2.7,-3.5,flat('E8DAC4'));s.box(-10.0,.8,-3.6,-9.0,1.7,-3.57,flat('F2566B'))
    for i,(x,z) in enumerate(((8.6,2.0),(9.5,2.7),(8.8,3.4))):s.frus(.62,.60,.0+i*.0,.18,speck('D8964E',[-20,-34],i,p=.3),speck('E8A85E',[-40,-60],i+3,p=.18),n=12,o=(x,i*.02,z))
    s.rod((8.0,.2,-7.4),(11.6,.2,-8.2),.14,flat('C9CFDE'))
    for j in range(6):t=j/6*3.14;s.rod((8.0,.35,-7.4),(6.6,.35+.42*math.sin(t),-7.1+.42*math.cos(t)),.035,flat('E8ECF6'))
ARENA={k:globals()['arena_'+k] for k in ST}
