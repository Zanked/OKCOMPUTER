"""Котики-батоны и сидящие котята для «Башни котиков», головы-бамперы для «Мурбола»."""
from kit import *
V3=lambda *a:np.array(a,float);N3=np.eye(3)
def lt(c,v=.25):c=rgb(c);return tuple(c+(255-c)*v)
def dk(c,v=.75):return tuple(rgb(c)*v)
class At:
    """рисование в местных координатах детали"""
    def __init__(b,s,M=N3,o=(0,0,0),k=1):b.s,b.M,b.o,b.k=s,M*k,V3(*o),k
    def p(b,*v):return b.o+b.M@V3(*v)
    def box(b,x0,y0,z0,x1,y1,z1,c,**k):b.s.box(min(x0,x1),y0,z0,max(x0,x1),y1,z1,flat(c) if isinstance(c,(str,tuple)) or getattr(c,'ndim',3)==1 else c,M=b.M,o=b.o,**k)
    def rod(b,p,q,r,c,**k):b.s.rod(b.p(*p),b.p(*q),r*b.k,flat(c),up=b.M@V3(0,1,.01),**k)
    def dec(b,P,t,n,**k):h,w=t.shape[:2];b.s.poly([b.p(*q) for q in P],[(0,0),(w,0),(w,h),(0,h)],t,b.M@V3(*n),two=True,cast=False,**k)
def sup(a,b,n=14,p=.62):
    """скруглённый прямоугольник: точки в том же обходе, что circ"""
    o=[]
    for i in range(n):t=-(i+.5)/n*2*math.pi;c,q=math.cos(t),math.sin(t);o.append((a*math.copysign(abs(c)**p,c),b*math.copysign(abs(q)**p,q)))
    return o
COATS=dict(ginger=dict(a='F2953F',b='D2712A',w='FFF1DC',ear='FF9DB8',eye='2A1710'),grey=dict(a='98A4BE',b='727E9C',w='F2F4FC',ear='FFB0C8',eye='2A2440'),cream=dict(a='FBE8CC',b='E9C89C',w='FFFFFF',ear='FFA8BC',eye='3A2418'),
 tux=dict(a='4A4470',b='36305A',w='FFFFFF',ear='FF9DB8',eye='FFE27A'),choco=dict(a='9A6A52',b='7C503C',w='F6DEC4',ear='FFB0B8',eye='2A1710'),calico=dict(a='FFF6EA',b='F2953F',w='FFFFFF',ear='FFA8BC',eye='2A1710',c='5A4A5C'),
 siam=dict(a='F3E2C8',b='F3E2C8',w='F3E2C8',ear='6A4A48',eye='3E8CE0',m='7A5650'),snow=dict(a='FDFBFF',b='E6DCF0',w='FFFFFF',ear='FFA8C4',eye='2A2440'),gold=dict(a='FFC93C',b='F0A020',w='FFF6C8',ear='FF9DB8',eye='5A3410'))
STRIPED=('ginger','grey','choco','snow','cream','gold')
def facetex(co,look='open'):
    """мордочка 26x20"""
    c=COATS[co];p=Px(26,20);E,W_,N='241C3C' if co in('tux','grey','snow') else '2A1710','FFFFFF','E8607E'
    if 'm' in c:p.r(8,7,10,11,c['m']).r(7,9,12,8,c['m'])
    else:p.r(8,11,10,7,c['w']).r(7,12,12,5,c['w'])
    if co in STRIPED:
        for x,h in((8,3),(12,4),(13,4),(17,3)):p.r(x,0,1,h,c['b'])
        for y in(9,12):p.r(0,y,3,1,c['b']).r(23,y,3,1,c['b'])
    if co=='calico':p.r(0,0,9,8,c['b']).r(0,8,7,2,c['b']).r(18,0,8,6,c['c']).r(20,6,6,3,c['c'])
    if co=='tux':p.r(12,2,2,9,c['w']).r(11,6,4,6,c['w'])
    l,r=4,18;ye=c['eye'] if co in('tux','siam') else None;q=ye or E
    for x in(l,r):
        if look=='open':
            p.r(x,5,4,6,E);p.r(x,5,2,2,W_);p.r(x+2,9,2,1,'7A5A6A')
            if ye:p.r(x,5,4,6,ye).r(x+1,6,2,4,E).p(x+1,6,W_)
        elif look=='happy':p.r(x,7,1,2,q).r(x+1,6,2,1,q).r(x+3,7,1,2,q)
        elif look=='sleep':p.r(x,7,1,1,q).r(x+1,8,2,1,q).r(x+3,7,1,1,q)
        elif look=='oh':p.r(x-1,4,6,8,W_).r(x,3,4,10,W_).r(x+1,6,2,4,E)
        elif look=='squint':
            for k in range(3):p.p(x+(k if x==l else 3-k),6+k,q);p.p(x+(k if x==l else 3-k),10-k,q)
    p.r(12,11,2,1,N).p(12,12,'C84868').p(13,12,'C84868');M='6A2A3A' if 'm' not in c else '2A1710'
    if look=='oh':p.r(11,14,4,4,'8C2F3E').r(12,16,2,2,'FF8FA8')
    elif look=='happy':p.r(9,13,1,1,M).r(10,14,2,1,M).r(12,13,2,1,M).r(14,14,2,1,M).r(16,13,1,1,M).r(12,14,2,3,'E8607E')
    else:p.r(10,13,1,1,M).r(11,14,1,1,M).r(12,13,2,1,M).r(14,14,1,1,M).r(15,13,1,1,M)
    if look!='oh':p.r(2,11,3,2,'FFA0B4').r(21,11,3,2,'FFA0B4')
    return p.t()
def fur(c,seed=1):return speck(c,[-9,8],seed,p=.22)
def chead(s,M,o,co,k=1,look='open',n=14):
    """голова мордой к +z; o — центр головы"""
    c=COATS[co];o=V3(*o);F=M@rx(math.pi/2);a,b,d=.60*k,.47*k,.34*k;f=fur(c['a'],3)
    for q0,q1,z0,z1 in((.62,.90,-d,-d*.72),(.90,1,-d*.72,-d*.3),(1,1,-d*.3,d*.55),(1,.88,d*.55,d)):
        s.prism(sup(a*q0,b*q0,n),z0,z1,f,flat(c['a']) if z1==d else None,flat(c['a']) if z0==-d else None,M=F,o=o,pts1=sup(a*q1,b*q1,n),k=14/k)
    b_=At(s,M,o,k);w,h=.50,.385;b_.dec([(-w,h,d/k+.006),(w,h,d/k+.006),(w,-h,d/k+.006),(-w,-h,d/k+.006)],facetex(co,look),(0,0,1))
    for sg in(-1,1):
        ec=c.get('m') or (c['b'] if co=='calico' and sg<0 else c.get('c') if co=='calico' else c['a']);S=((1,1),(1,-1),(-1,-1),(-1,1));B=[(q*.19,w_*.11) for q,w_ in S];T=[(sg*.10+q*.03,w_*.03) for q,w_ in S]
        s.prism(B,0,.36,flat(ec),flat(ec),pts1=T,M=b_.M,o=b_.p(sg*.38,.35,.02));B2=[(q*.115,w_*.03) for q,w_ in S];T2=[(sg*.10+q*.015,w_*.01-.07) for q,w_ in S];s.prism(B2,0,.27,flat(c['ear']),None,pts1=T2,M=b_.M,o=b_.p(sg*.38,.36,.125))
def loaf(s,co,L,h,d,n=14):
    """туловище вдоль x, низ в y=0, без головы, хвоста и лап"""
    c=COATS[co];X=rz(-math.pi/2);C=V3(0,h/2,0);xs=[(-.5,.60),(-.46,.80),(-.39,.94),(-.28,1)]+[(-.28+.56*i/8,1) for i in range(1,8)]+[(.28,1),(.39,.94),(.46,.80),(.5,.60)]
    for i,((x0,q0),(x1,q1)) in enumerate(zip(xs,xs[1:])):
        cc=c['a']
        if co in STRIPED and i in(3,5,7,9):cc=c['b']
        if co=='calico':cc=(c['a'],c['a'],c['b'],c['b'],c['b'],c['a'],c['a'],c['c'],c['c'],c['c'],c['a'],c['a'],c['a'],c['a'])[i%14]
        s.prism(sup(h/2*q0,d/2*q0,n),x0*L,x1*L,fur(cc,i+2),flat(cc) if i==len(xs)-2 else None,flat(cc) if i==0 else None,M=X,o=C,pts1=sup(h/2*q1,d/2*q1,n),k=12)
def pawpair(s,co):
    """передние лапки под мордой; o — середина между ними на передней грани"""
    c=COATS[co];w=c.get('m') or c['w']
    for q in(-1,1):s.box(-.13,-.10,-.16,.13,.10,.20,flat(w),o=(q*.27,0,.14));[s.box(-.012,-.06,.195,.012,.03,.206,flat('C8B0B8'),o=(q*.27+e*.055,-.02,.14)) for e in(-1,1)]
def tailc(s,P,r,co):
    c=COATS[co]
    for i,(p,q) in enumerate(zip(P,P[1:])):s.rod(p,q,r*(1-.06*i),flat(c.get('m') or (c['b'] if i%2 else c['a'])))
def tail(s,co,up):
    """хвост у левого конца (x = 0 — конец туловища)"""
    P=[(.06,0,0),(-.22,.08,0),(-.38,.36,0),(-.40,.70,0),(-.28,.95,0),(-.08,1.05,0)] if up else [(.08,-.02,.0),(-.18,-.08,.15),(-.30,-.34,.26),(-.32,-.72,.30),(-.24,-1.02,.32),(-.06,-1.20,.32)]
    tailc(s,[V3(*p) for p in P],.105,co)
def hindpaw(s,co):c=COATS[co];s.box(-.17,-.09,-.16,.17,.10,.14,flat(c.get('m') or c['w']))
def kitten(s,co,look='happy',arms=True):
    """сидит, лапки вверх; o — низ"""
    c=COATS[co];b=At(s)
    s.prism(sup(.40,.33,12,.7),-.02,.72,fur(c['a']),flat(c['a']),flat(c['a']),pts1=sup(.31,.27,12,.7),k=14);s.prism(sup(.24,.05,10,.7),.06,.58,flat(c['w']),flat(c['w']),flat(c['w']),pts1=sup(.17,.05,10,.7),o=(0,0,.30),k=14);chead(s,N3,(0,1.08,.10),co,1,look)
    for sg in(-1,1):
        b.box(sg*.20-.12,-.14,-.02,sg*.20+.12,.08,.42,c['w'])
        if arms:b.rod((sg*.30,.55,.08),(sg*.62,1.02,.16),.095,c['a']);b.rod((sg*.62,1.02,.16),(sg*.70,1.14,.17),.11,c['w'])
    tailc(s,[V3(*q) for q in((0,.1,-.25),(-.4,.05,-.35),(-.66,.25,-.35),(-.72,.55,-.35))],.075,co)
def umbrella(s,c,c2):
    """купол зонтика; o — ручка"""
    for i in range(10):
        a0,a1=i/10*2*math.pi,(i+1)/10*2*math.pi
        for r0,r1,y0,y1 in((1,.86,0,.22),(.86,.5,.22,.46),(.5,.03,.46,.56)):
            q=lambda r,a,y:V3(r*math.cos(a),y+1.15,r*math.sin(a));am=(a0+a1)/2;s.poly([q(r1,a0,y1),q(r1,a1,y1),q(r0,a1,y0),q(r0,a0,y0)],[(0,0)]*4,flat(c if i%2 else c2),V3(math.cos(am),1,math.sin(am)),two=True)
    s.rod((0,0,0),(0,1.77,0),.035,flat('8A5A44'))
