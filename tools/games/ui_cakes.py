"""Картинки «Фабрики тортов»: билеты и бирки заказов, клавиши пульта, мордочки машин, логотип."""
from cakes_scene import *
from uikit import *
S={}
# ---------------------------------------------------------------- заказы: 27 тортов в двух размерах
def order(sh,c,d):
    def f(q):pl(q);sponge(q,sh);icing(q,sh,c);drips(q,sh,c);decor(q,sh,d)
    return f
COMB=[(a,b,c) for a in SHAPE for b in CREAM for c in DECOR]
big=same([icon(order(*k),64,1.95,.42,pitch=-.5) for k in COMB]);small=same([icon(order(*k),26,1.92,.42,pitch=-.62) for k in COMB])
for i in range(27):S[f'ORDER_{i}']=big[i];S[f'TAG_{i}']=small[i]
# ---------------------------------------------------------------- клавиши пульта
def keyicon(k):
    f={'round':lambda q:cake(q,(0,0,0),'round',r=.8,body=(('s',7,'van'),),plate=False),'square':lambda q:cake(q,(0,0,0),'square',r=.72,body=(('s',7,'choc'),),plate=False),'flower':lambda q:cake(q,(0,0,0),'flower',r=.86,body=(('s',7,'lem'),),plate=False),
       'pink':lambda q:rosette(q,(0,0,0),CR['pink'],4),'choc':lambda q:rosette(q,(0,0,0),'8E5640',4),'mint':lambda q:rosette(q,(0,0,0),CR['mint'],4),
       'berry':lambda q:berryd(q,(0,0,0),3.4),'cherry':lambda q:cherry(q,(-.1,0,0),3.4),'star':lambda q:star3(q,(0,0,0),4)}[k]
    a={'round':(1.9,.15,-.75),'square':(1.95,.15,-.75),'flower':(1.95,.15,-.75),'pink':(1.6,.52,-.3),'choc':(1.6,.52,-.3),'mint':(1.6,.52,-.3),'berry':(1.55,.62,-.35),'cherry':(1.6,.66,-.2),'star':(1.55,.6,-.1)}[k]
    return icon(f,20,a[0],a[1],pitch=a[2])
KEYS=SHAPE+CREAM+DECOR;ki=[keyicon(k) for k in KEYS]
for i,k in enumerate(ki):S[f'KEY_{i}']=k
# ---------------------------------------------------------------- мордочки машин: 34x12, три цвета свечения
FACES=('ok','blink','work','happy','sad','wow','left','right')
def face(kind,g):
    p=Px(34,12);m=17;b=rgb(g)
    def mouth():p.r(m-3,6,1,2,b).r(m-2,8,2,1,b).r(m,6,1,2,b).r(m+1,8,2,1,b).r(m+3,6,1,2,b)
    ey={'ok':[(m-10,3,3,5),(m+7,3,3,5)],'blink':[(m-11,6,5,1),(m+6,6,5,1)],'work':[(m-11,4,5,2),(m+6,4,5,2)],'happy':[(m-11,5,1,2),(m-10,4,1,1),(m-9,3,2,1),(m-7,4,1,1),(m-6,5,1,2),(m+5,5,1,2),(m+6,4,1,1),(m+7,3,2,1),(m+9,4,1,1),(m+10,5,1,2)],
        'sad':[(m-10,2,1,1),(m-9,3,1,1),(m-8,4,1,1),(m-9,5,1,1),(m-10,6,1,1),(m+9,2,1,1),(m+8,3,1,1),(m+7,4,1,1),(m+8,5,1,1),(m+9,6,1,1)],'wow':[(m-11,2,5,6),(m+6,2,5,6)],'left':[(m-12,3,3,5),(m+5,3,3,5)],'right':[(m-8,3,3,5),(m+9,3,3,5)]}[kind]
    for q in ey:p.r(*q,b)
    if kind=='wow':p.r(m-10,3,2,2,'FFFFFF').r(m+7,3,2,2,'FFFFFF').r(m-1,7,3,3,b).r(m,8,1,1,'2E2748')
    elif kind=='sad':p.r(m-2,7,4,1,b).r(m-3,8,1,1,b).r(m+2,8,1,1,b).r(m-7,6,1,2,'8CC8FF').r(m-7,8,1,1,'BFE4FF')
    else:mouth()
    p.r(m-14,8,3,1,rgb('FF7A9C')*.8).r(m+12,8,3,1,rgb('FF7A9C')*.8);return p.im
for i,g in enumerate(('FFD36E','FF9CC8','8CE8F2')):
    for j,k in enumerate(FACES):S[f'FACE_{i*len(FACES)+j}']=face(k,g)
# ---------------------------------------------------------------- логотип: буквы из бисквита с глазурью
FEE=np.array([[c=='#' for c in r] for r in('........','........','...#....','.#####..','##.#.##.','##.#.##.','##.#.##.','.#####..','...#....','........')])
def logo(l1,l2,cell=.25,deco=()):
    q=Scene((0,2.05,13.2),0,-.118,2*math.degrees(math.atan(H/2/ (13.2*20))));q.f=13.2*20
    def word(t,yb,seed,shift=0):
        ms=[FEE if c=='Ф' else np.asarray(G['p8',c][0])[...,3]>0 for c in t];n=len(t);w=n*8-1;x0=-w*cell/2+shift
        for k,m in enumerate(ms):
            cols={}
            ys,xs=np.where(m)
            top=ys.min();bot=ys.max();rs=random.Random(seed*31+k);ln={int(x):rs.choice((1,1.45,1.7,2.1)) for x in set(xs)}
            for y,x in zip(ys,xs):
                a=x0+(k*8+x)*cell;b=yb+(9-y)*cell;on=lambda yy,xx:0<=yy<10 and 0<=xx<8 and m[yy,xx];up=not on(y-1,x);u2=on(y-1,x) and not on(y-2,x)
                body=speck('F4C983',[-26,16],seed+k,p=.45) if y not in(6,) else flat('FFF6E4')
                if not up:
                    d=ln[int(x)] if u2 else 0
                q.box(a,b,-.42,a+cell,b+cell,.42,body,skip=''.join(s for s,v in(('t',not up),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
                ic=flat('FF8FB8');il=flat('FFB9D2')
                if up:                                                      # глазурь шапкой и потёки
                    q.box(a-(0 if on(y,x-1) else .035),b+cell*.42,-.46,a+cell+(0 if on(y,x+1) else .035),b+cell+.055,.46,ic,top=il)
                    L=cell*(.42+(rs.random()<.62)*rs.choice((.35,.6,.9)));q.box(a+.02,b+cell-.02-L-cell*.1,.40,a+cell-.02,b+cell,.475,ic)
                    if rs.random()<.35:q.box(a+cell*.25,b+cell*.62,.475,a+cell*.5,b+cell*.95,.48,flat('FFFFFF'),emi=1)
    word(l1,.62,2);word(l2,-1.55,5)
    for kind,x,y,k in deco:
        if kind=='berry':berryd(q,(x,y,.05),k,M=rz(-.12))
        elif kind=='cherry':cherry(q,(x,y,0),k)
        elif kind=='candle':candle(q,(x,y,0),'7CC4F2',k)
        else:rosette(q,(x,y,0),'FFF6EE',k)
    q.render(ext=8,cen=(0,.5,0),ao=.45,aor=.35,bloom=.4,sun=(-.45,.85,.75));m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(a,'RGBA'))
    im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(40,26,70,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
top1,top2=.62+8*.25,-1.55+8*.25
S['LOGO_RU']=logo('ФАБРИКА','ТОРТОВ',deco=[('berry',5.95,top1-.02,1.9),('rosette',-6.1,top1+.02,1.7),('candle',.1,top1,1.9),('cherry',-4.5,top2,1.9),('rosette',4.55,top2,1.6)])
S['LOGO_EN']=logo('CAKE','FACTORY',deco=[('berry',3.05,top1-.02,1.9),('candle',-.9,top1,1.9),('rosette',-3.0,top1,1.7),('cherry',-6.1,top2,1.9),('rosette',6.05,top2,1.6)])
