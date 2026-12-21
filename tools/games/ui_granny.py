"""Картинки «Бабушкиного торта»: логотип-вышивка на полотенце, вкусы на клавишах, лапки-ответы, значки справки."""
from granny_scene import *
from uikit import *
S={}
# ---------------------------------------------------------------- логотип: вышито крестиком на льняном полотенце
def towel(l1,l2,W=292,HT=112):
    im=Image.new('RGBA',(W,HT),(0,0,0,0));px=im.load();r=random.Random(4);C=4
    fold=lambda x:1+.035*math.sin(x/W*6.283*3.5)+.02*math.sin(x/W*6.283*8+1)
    drop=lambda x:3*math.sin(x/W*6.283*1.5+.6)+1.6*math.sin(x/W*6.283*4)
    for x in range(6,W-6):
        bottom=HT-13+int(round(drop(x)))
        for y in range(7,bottom):
            b=rgb('FFF7E8')*fold(x)*(.965 if (x+y)%2 else 1)*(.98 if (x//2+y//2)%2 else 1);px[x,y]=(*[int(max(0,min(255,v))) for v in b],255)
        for y in range(bottom,bottom+4+(x%8<4)*2):                              # кружево понизу
            if not((x%8 in(1,2) and y==bottom+2)):px[x,y]=(*[int(max(0,min(255,v))) for v in rgb('FFFFFF')*fold(x)*.97],255)
    def st(cx,cy,c,ox=0,oy=0):
        """крестик в клетке 4x4"""
        a=rgb(c);x0,y0=ox+cx*C,oy+cy*C
        for j in range(4):
            for i in range(4):
                X,Y=x0+i,y0+j
                if 0<=X<W and 0<=Y<HT and px[X,Y][3]:
                    k=1.16 if i==j else .86 if i+j==3 else 1.0;q=np.clip(a*k*fold(X),0,255);px[X,Y]=(*[int(v) for v in q],255)
    def word(t,cy,c):
        ms=[np.asarray(G['p8',ch][0])[...,3]>0 for ch in t];n=len(t)*8-1;ox=(W-n*C)//2
        for k,m in enumerate(ms):
            for y,x in zip(*np.where(m)):st(k*8+int(x),int(y),c,ox,cy)
        return ox,n
    for x in range(1,W//C):                                                    # каёмки
        for q,(cy,c) in enumerate(((2,'D23A50'),(HT//C-5,'D23A50'))):
            if (x+q)%2:st(x,cy,c,2,2)
            if x%4==1:st(x,cy+(1 if q==0 else -1),'E8707E',2,2)
    word(l1,13,'CE2C46');ox,n=word(l2,55,'CE2C46')
    CAT=['#.....#.','##...##.','#######.','#.###.#.','#######.','.##.##..','..###..#','.#####.#','.#####.#','.######.'];HE=['.#.#.','#####','#####','.###.','..#..']
    for side in(0,1):
        rows=[q if side else q[::-1] for q in CAT];x0=(ox-10*C-6) if not side else ox+n*C+10
        for y,q in enumerate(rows):
            for x,ch in enumerate(q):
                if ch=='#':st(x,y,'4F78B8',x0,55)
        hx=x0-7*C if not side else x0+10*C
        for y,q in enumerate(HE):
            for x,ch in enumerate(q):
                if ch=='#':st(x,y,'E8909C',hx,63)
    rod=Px(W,9)                                                                # скалка-перекладина
    rod.r(12,1,W-24,7,'C98F60').r(12,1,W-24,2,'E8B887').r(12,7,W-24,1,'96623C').r(2,2,10,5,'8E5A3A').r(2,2,10,1,'B47C54').r(W-12,2,10,5,'8E5A3A').r(W-12,2,10,1,'B47C54').r(0,3,2,3,'7A4A2E').r(W-2,3,2,3,'7A4A2E');im.alpha_composite(rod.im,(0,0))
    for x in range(12,W-12):                                                   # полотенце перекинуто через скалку
        for y in range(0,9):px[x,y]=(*[int(max(0,min(255,v))) for v in rgb('FFF7E8')*fold(x)*(1.02 if y<3 else .97-.03*(y-3)/2)],255)
    im=outline(crop(im),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(60,30,40,130));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
S['GRANNY_LOGO_RU']=towel('БАБУШКИН','ТОРТ');S['GRANNY_LOGO_EN']=towel("GRANNY'S",'CAKE')
# ---------------------------------------------------------------- вкусы: кусочек торта и чем он пахнет
def flavor(k):
    top={'van':lambda q,y:rosette(q,(0,y,0),'FFF6E8',1.7),'choc':lambda q,y:(q.box(-.2,y,-.14,.2,y+.12,.14,flat('6A3A26'),top=flat('8E5640'),M=ry(.5)),q.box(-.02,y+.12,-.14,.02,y+.13,.14,flat('5A2E1C'),M=ry(.5))),'straw':lambda q,y:berryd(q,(0,y-.02,0),1.5),
         'mint':lambda q,y:[q.prism([(.0,.34),(.16,.12),(.14,-.12),(0,-.3),(-.14,-.12),(-.16,.12)],y,y+.05,flat('4FB87C'),flat('63CF8E'),M=ry(a)) for a in(.7,-.7)],'blue':lambda q,y:[blue(q,(a,y,b),1.8) for a,b in ring(.17,3)],
         'lem':lambda q,y:q.prism(circ(.26,14),-.05,.05,flat('F2C83C'),flat('FFF3A8'),flat('FFF3A8'),M=rx(1.1),o=(0,y+.2,0))}[k]
    def f(q):
        SP[k]=FC[k];y=cake(q,(0,0,0),'round',r=.62,body=(('s',7,k),),plate=False,k=20);top(q,y)
    return icon(f,23,1.62,.32,pitch=-.55)
_sp=dict(SP)
for i,k in enumerate(FLAV):S[f'FLAVOR_{i}']=flavor(k)
SP.clear();SP.update(_sp)
# ---------------------------------------------------------------- лапки и значки
S['PAW_S']=art(['..#.#..','#.#.#.#','#.....#','..###..','.#####.','.#####.'],{'#':'FFFFFF'})
S['PAW_B']=outline(art(['....##..##....','....##..##....','.##.##..##.##.','.##........##.','.##..####..##.','....######....','...########...','..##########..','..##########..','...###..###...'],{'#':'FFFFFF'}))
S['UNDO']=art(['..#.....','.##.....','######..','.##...#.','..#....#','.......#','......#.','..####..'],{'#':'FFFFFF'})
S['EYE']=art(['...#####...','.##wwwww##.','#wwwkkkwww#','#wwwkkwwww#','.##wwwww##.','...#####...'],{'#':'FFFFFF','w':'FFFFFF','k':'3A2A5C'})
def many(q,fl,top_=False):
    y=0
    for i,f in enumerate(fl):
        for fn,p in((lambda z:layer(z,f),y),(cream,y+LH)):
            z=new();fn(z)
            for P,UV,ti,n,e,al,two,cast in z.polys:q.poly(P+np.array([0,p,0]),UV,z.tx[ti],n,e,al,two,cast)
        y+=LH+CH
S['H_CAKE']=crop(icon(lambda q:many(q,('choc','straw','mint')),32,1.95,.52,pitch=-.38))
def goldpic(q):dome(q,1,GC);lear(q,-1,1,GC);lear(q,1,1,GC);lface(q,'sleep',1)
S['H_GOLD']=crop(icon(goldpic,30,1.32,.26,pitch=-.42));PAW={}
if __name__=='__main__':
    o=Image.new('RGBA',(620,330),(120,110,140,255));x=y=h=0
    for n,i in S.items():
        if x+i.width>620:x=0;y+=h+4;h=0
        o.alpha_composite(i,(x,y));x+=i.width+4;h=max(h,i.height)
    o.resize((1240,660),0).save('/tmp/g4/_pv.png')
