from lm import *
from cl import D3,PEAR,LAB
from shots import home,scr,text,INK,SUB,CO
OUT='/tmp/'
SIL=mat((214,218,230),.9,.55,.12);SID=mat((160,164,180),.9,.5,.16);INKM=(48,44,62);GLS=mat((22,20,30),1,0,.015);BLK=mat((46,44,56),.6)
W=30
def word(m,t,cx,cy,px,z,c,em=0):
    g=[DIG.get(q) or D3[q] for q in t];m.art([ '.'.join(q[j] for q in g) for j in range(5)],cx,cy,px,z,c,em)
def flipM(ang,Hb,z):return T(0,Hb,z)@rot(ang,'x')@T(0,-Hb,-z)
def outer(Hb,Hl,z0):M=np.diag([1.,-1,-1,1]);M[1,3]=Hb+Hl;M[2,3]=z0;return M     # крышка снаружи: низ — дальний от шарнира край
BACK=np.diag([-1.,1,-1,1]);BACK[0,3]=W
CALL=["##....","###...","##....",".##.##","..####","...##."];END=[".#####.","#######","##...##"]
def screen(l,Hb,y,im,z,key):
    l.pic(4,Hb+y,22,28.4,z,mat(WH,1,0,.015,1.12,texture(im,key)))
SC={}
def scrn(k):
    if k not in SC:SC[k]=home() if k=='home' else scr(k)
    return SC[k]
def pear(m,cx,cy,z,mt,k=1.):
    """Груша-логотип: гранёная, с листиком."""
    p=[(0,-3),(1.9,-2.5),(2.6,-1.1),(2.1,.4),(1.2,1.5),(.9,2.5),(0,2.9),(-.9,2.5),(-1.2,1.5),(-2.1,.4),(-2.6,-1.1),(-1.9,-2.5)]
    m.loft([([(cx+x*k,cy+y*k) for x,y in p],z),([(cx+x*k*.86,cy+y*k*.88) for x,y in p],z+.35)],mt,None,mt)
    q=[(.2,3.1),(1.2,3.3),(1.9,4.3),(.9,4.2)];m.loft([([(cx+x*k,cy+y*k) for x,y in q],z),([(cx+x*k,cy+y*k) for x,y in q],z+.3)],mt,None,mt)
# ---------------------------------------------------------------- А. Классика
def classic(col,sc='home'):
    P=PAL[col];B,Ld=P['body'],P['lid'];mb,ml=mat(B),mat(Ld);Hb,Hl=50,44;b,l=Mesh(),Mesh()
    b.slab(0,0,W,Hb-1,8,[(2.4,0),(.7,.8),(0,2),(0,2.7)],mb,4,top=mb);b.slab(-.25,-.25,W+.5,Hb-.5,8.2,[(.2,2.6),(0,2.75),(0,3.45),(.2,3.6)],SIL,4);b.slab(0,0,W,Hb-1,8,[(0,3.5),(0,4.6),(.8,5.6),(1.6,5.9)],mb,4)
    b.slab(1.9,1.9,W-3.8,Hb-6.3,6,[(0,5.85),(.3,6.1)],mat(lit(B,.55)),4)
    for r in range(4):
        for c in range(3):
            sp=r==3 and c!=1;k=lit(P['b2'],.5) if sp else (255,251,250);x,y=2.9+c*8.2,24.2-r*6.9
            b.slab(x,y,7.8,5.9,2,[(-.15,6),(0,6.9),(.75,7.5)],mat(k,.9),3);word(b,LAB[r][c],x+3.9,y+2.95,.78,7.53,mix(P['deep'],INKM,.5))
    with b.at(T(15,38.2,0)):
        b.disc(0,0,[(6.3,6),(6.2,7),(5.5,7.5),(3.4,7.2),(3.2,6.4)],SIL,20,top=SID);b.disc(0,0,[(2.7,6.4),(2.6,7.4),(2,7.8)],mat(P['b1'],.95),12)
        for a in range(4):
            with b.at(rot(a*90,'z')):b.tri((-.7,4.2,7.52),(.7,4.2,7.52),(0,5.1,7.53),mat(INKM,.4))
    for x in(2.9,20.1):b.slab(x,41.2,7,2.9,1.3,[(-.1,6),(0,6.8),(.5,7.2)],mat(lit(P['b2'],.25),.9),2);b.pic(x+2,42.5,3,.5,7.22,mat(INKM,.4))
    for x,c,a in((2.9,GREEN,CALL),(22.1,RED,END)):b.slab(x-.4,34.2,6,4.6,1.7,[(-.1,6),(0,6.9),(.6,7.4)],mat(c,.9),3);b.art(a,x+2.6,36.5,.55,7.43,WH)
    b.disc(15,1.3,[(.35,6),(.3,6.02)],BLK,6)
    b.slab(W-.3,19,1.1,8,.5,[(0,2.2),(0,3.9)],SIL,2)
    with b.at(BACK):
        b.slab(4,5,22,26,2.5,[(0,-.1),(.5,.4)],mat(lit(B,.3)),3);b.slab(12,28.6,6,1.2,.5,[(0,.4),(.2,.5)],mat(tone(B,.75)),2);pear(b,15,16,.4,SIL,1.15)
        for i in range(5):b.slab(9.6+i*2.3,39,1.2,2.6,.55,[(0,-.1),(0,.05)],BLK,2)
    b.cyly(26,1.8,[(1.4,Hb-3),(1.4,Hb+1.6),(1,Hb+2),(1,Hb+6),(1.35,Hb+6.5),(1.35,Hb+8.6),(.8,Hb+9.2)],[mb,SID,SIL,SID,BLK,BLK],8)
    with l.at(T(0,Hb,0)):
        l.slab(0,1,W,Hl-1,8,[(3.6,.1),(1.3,.7),(0,2),(0,2.7)],ml,4);l.slab(-.25,.75,W+.5,Hl-.5,8.2,[(.2,2.6),(0,2.75),(0,3.45),(.2,3.6)],SIL,4);l.slab(0,1,W,Hl-1,8,[(0,3.5),(0,5),(.7,5.8)],ml,4)
        l.slab(1.7,4.4,W-3.4,Hl-6.2,6.2,[(0,5.75),(.25,5.95)],GLS,4)
        l.slab(11,Hl-4.3,8,1.1,.5,[(0,5.9),(.1,6.05)],SID,2)
    screen(l,Hb,8.2,scrn(sc),6,sc)
    b.cylx(3.4,8.3,Hb,6,2.9,mb,mat(tone(B,.88)));b.cylx(21.7,26.6,Hb,6,2.9,mb,mat(tone(B,.88)));l.cylx(8.6,21.4,Hb,6,2.8,SIL,SID)
    with l.at(outer(Hb,Hl,.1)):
        l.slab(4.2,15.5,21.6,14.5,4.4,[(0,-.2),(.15,.45),(.9,.75),(1.5,.5)],SIL,4,top=GLS);word(l,'12:47',15,24,.95,.53,lit(P['b2'],.2),1.3);l.art(["#.#.#.#.#.#.#.#"],15,19.6,.95,.53,P['b2'],1.0)
        l.disc(15,35.6,[(3.7,-.1),(3.6,.7),(2.9,1.2),(2.2,.9)],SIL,16,top=GLS);l.disc(15,35.6,[(1.3,.9),(1,1.2),(.4,1.35)],mat((60,70,130),1,0,.01),10)
        l.disc(21.4,35.6,[(1.2,-.1),(1.1,.4),(.8,.5)],SIL,10,top=mat((255,246,214),1,0,.05,.6));pear(l,15,8.3,0,SIL,.85)
    return b,l,Hb,6
# ---------------------------------------------------------------- Б. Тонкая
def slim(col,sc='home'):
    P=PAL[col];B,Ld=P['body'],P['lid'];mb,ml=mat(B,.8),mat(Ld,.8);Hb,Hl=50,44;b,l=Mesh(),Mesh();ME=mix((206,210,224),B,.3);MT=mat(ME,.8,.35,.2);gl=mat(mix(P['b2'],WH,.15),.2,0,.1,.75)
    b.slab(0,0,W,Hb-.6,3.6,[(1.2,0),(0,1),(0,2.8),(.6,3.4)],mb,2)
    # подбородок клином
    b.loft([(rrect(W,8.4,3.4,2,15,4.2),3.2),(rrect(W-1.4,6.2,2.6,2,15,3.6),5.4)],mb,None,mb);b.slab(10.5,2.6,9,1.7,.8,[(0,5.4),(.2,5.7)],SIL,2)
    b.slab(1.2,8.6,W-2.4,Hb-13,1.4,[(0,3.35),(0,3.5)],gl,2)
    for r in range(4):
        for c in range(3):
            x,w=[(1.4,8.8),(10.6,8.8),(19.8,8.8)][c];y=30-r*6.9;s=[-1,0,1][c]*.0
            b.slab(x,y,w,6.4,.9,[(0,3.4),(.1,3.9),(.45,4.15)],MT,2);word(b,LAB[r][c],x+w/2,y+3.2,.78,4.18,INKM)
    b.disc(15,42,[(5.2,3.4),(5.1,4.1),(4.6,4.4),(2.7,4.3)],MT,24,top=gl);b.slab(13,40,4,4,1.2,[(0,4.2),(.1,4.6),(.5,4.8)],mat(P['b1'],.95),3)
    for x in(1.4,20.6):
        b.slab(x,42.6,8,3.4,1,[(0,3.4),(.1,3.9),(.4,4.1)],MT,2);b.pic(x+2.7,44.1,2.6,.5,4.13,mat(INKM,.4))
    for x,c,a in((1.4,GREEN,CALL),(20.6,RED,END)):b.slab(x,37.6,8,4.3,1,[(0,3.4),(.1,3.9),(.4,4.1)],mat(c,.9),2);b.art(a,x+4,39.75,.52,4.13,WH)
    with b.at(BACK):b.slab(3,11,24,30,2,[(0,-.1),(.4,.25)],mat(lit(B,.18),.8),2);pear(b,15,26,.25,SIL,1.2);b.slab(9,6,12,1,.4,[(0,-.05),(0,.05)],BLK,2)
    with l.at(T(0,Hb,0)):
        l.slab(0,.6,W,Hl-.6,3.6,[(1.4,.1),(0,1.1),(0,2.6),(.4,3.1)],ml,2);l.slab(1,3.8,W-2,Hl-5,2.6,[(0,3.05),(.2,3.2)],GLS,2);l.slab(10.5,Hl-3.6,9,.8,.35,[(0,3.2),(.1,3.3)],SID,2)
    screen(l,Hb,7.6,scrn(sc),3.25,sc)
    b.cylx(.6,6.6,Hb,3.3,2.3,SIL,SID);b.cylx(23.4,29.4,Hb,3.3,2.3,SIL,SID);l.cylx(6.9,23.1,Hb,3.3,2.2,ml,mat(tone(Ld,.88)))
    with l.at(outer(Hb,Hl,.1)):
        l.slab(2.6,17,24.8,20,2.4,[(0,-.1),(.35,.3)],GLS,3);word(l,'12:47',12.6,30.6,1.0,.33,WH,1.2)
        for i,c in enumerate((P['b1'],P['b2'],GREEN)):l.slab(4.8+i*3.1,22.6,2.2,1.1,.5,[(0,.3),(.05,.34)],mat(c,.3,0,.1,.9),2)
        l.disc(22.8,22,[(3,.2),(2.9,.8),(2.3,1.1),(1.8,.8)],SIL,16,top=GLS);l.disc(22.8,22,[(1,.8),(.7,1.1)],mat((60,70,130),1,0,.01),10)
        l.slab(2.6,14.6,24.8,.7,.3,[(0,-.05),(.05,.15)],SIL,2);pear(l,15,7,0,SIL,.95)
    return b,l,Hb,3.3
# ---------------------------------------------------------------- В. Музыкальная
def music(col,sc='home'):
    P=PAL[col];wh=(252,250,250);mw=mat(wh,.9);mc=mat(P['b1'],.9);Hb,Hl=50,44;b,l=Mesh(),Mesh()
    b.slab(0,0,W,Hb-1,10.5,[(3,0),(.9,.8),(0,2.1)],mw,5);b.slab(-.2,-.2,W+.4,Hb-.6,10.6,[(.2,2),(0,2.2),(0,3.6),(.2,3.8)],mc,5);b.slab(0,0,W,Hb-1,10.5,[(0,3.7),(0,4.6),(.9,5.6),(1.8,5.9)],mw,5)
    for r in range(4):
        for c in range(3):
            sp=r==3 and c!=1;x,y=3+c*8.2+(.9 if r==3 and c==0 else -.9 if r==3 and c==2 else 0),22.4-r*6.2;k=lit(P['b2'],.1) if sp else lit(P['body'],.25)
            b.slab(x,y,7.6,5.5,2.7,[(-.1,5.85),(0,6.7),(.8,7.3)],mat(k,.95),4);word(b,LAB[r][c],x+3.8,y+2.75,.74,7.33,INKM if sp else tone(P['deep'],.8))
    with b.at(T(15,37.2,0)):
        b.disc(0,0,[(7.4,5.85),(7.3,6.8),(6.6,7.3),(3.4,7),(3.2,6.4)],mc,28,top=mc);b.disc(0,0,[(2.8,6.4),(2.7,7.3),(2.1,7.7)],mw,16);b.tri((-.7,-1.1,7.73),(1.1,0,7.73),(-.7,1.1,7.73),mat(INKM,.4))
        for a in range(4):
            with b.at(rot(a*90,'z')):b.tri((-.7,4.9,7.24),(.7,4.9,7.24),(0,5.9,7.3),mw)
    for x,c,a in((1.6,GREEN,CALL),(23,RED,END)):b.slab(x,39.8,5.4,4.4,1.9,[(-.1,5.8),(0,6.6),(.6,7.1)],mat(c,.9),3);b.art(a,x+2.7,42,.5,7.13,WH)
    for sx in(0,1):
        with b.at(T(W if sx else 0,0,0)):
            for i in range(5):b.slab(-.35 if sx else -.35,24+i*2,.7,1.1,.3,[(0,1.3),(0,4.6)],BLK,1)
    with b.at(BACK):b.slab(4.5,6,21,28,7,[(0,-.1),(.5,.35)],mat((240,236,242),.8),4);pear(b,15,20,.35,mc,1.2)
    with l.at(T(0,Hb,0)):
        l.slab(0,1,W,Hl-1,10.5,[(3.8,.1),(1.3,.8),(0,2.2)],mw,5);l.slab(-.2,.8,W+.4,Hl-.6,10.6,[(.2,2.1),(0,2.3),(0,3.7),(.2,3.9)],mc,5);l.slab(0,1,W,Hl-1,10.5,[(0,3.8),(0,5),(.8,5.8)],mw,5)
        l.slab(1.4,3.6,W-2.8,Hl-4.8,9,[(0,5.75),(.25,5.95)],GLS,5);l.slab(11,Hl-4,8,1.1,.5,[(0,5.9),(.1,6.05)],SID,2)
    screen(l,Hb,7.7,scrn(sc),6,sc)
    b.cylx(3.4,8.3,Hb,6,2.9,mw,mw);b.cylx(21.7,26.6,Hb,6,2.9,mw,mw);l.cylx(8.6,21.4,Hb,6,2.8,mc,mat(tone(P['b1'],.85)))
    with l.at(outer(Hb,Hl,.1)):
        l.disc(15,24,[(11.4,-.3),(11.2,.4),(10.6,.7),(9.4,.3),(8.6,.5)],[mc,mc,mat(lit(P['body'],.2),.6),SIL],28,top=SIL);l.disc(15,24,[(8.3,.5),(8,.8),(7.4,.55)],SIL,28,top=GLS)
        for i,h in enumerate((2,5,3,7,4,6,2)):
            for j in range(h):l.pic(8.9+i*1.8,20.4+j*1.05,1.3,.75,.6,mat(mix(P['b1'],P['b2'],j/6),.2,0,.1,1.2))
        m3=mc
        with l.at(T(15,7,0)):
            l.disc(0,0,[(2.8,-.1),(2.7,.5),(2.2,.8)],m3,14);l.tri((-.6,-1.1,.83),(1.2,0,.83),(-.6,1.1,.83),mw)
            for s in(-1,1):
                l.disc(6*s,.8,[(2,-.1),(1.9,.4),(1.5,.6)],m3,12);l.tri((5.4*s,0,.63),(6.6*s,.8,.63),(5.4*s,1.6,.63),mw)
        l.disc(15,39,[(1.9,-.1),(1.8,.6),(1.4,.8),(1,.6)],SIL,12,top=GLS)
    return b,l,Hb,6
def F_(fn,col,ang,x,y,yaw,pitch,k,c,sc='home',roll=0):
    b,l,Hb,z=fn(col,sc);M=T(x,y,0)@rot(roll,'z')@rot(yaw,'y')@rot(pitch,'x')@S_(k)@T(-c[0],-c[1],-c[2]);return [(b,M),(l,M@flipM(ang,Hb,z))]
D=420
def cam(p,bg,spp,half=62):
    im,n=render(p,1920,1080,(26,30,D),(0,0,0),half/D,bg,spp,(-.5,.8,1.),-half-14);print('  полигонов в кадре',n);return im
def board(fn,bg,items,spp,c0='sakura',c1='sky'):
    c=(15,47,5);cc=(15,25,6);p=[]
    p+=F_(fn,c0,20,-74,-11,22,-6,1.,c);p+=F_(fn,c0,180,-34,-19,-20,-6,1.18,cc);p+=F_(fn,c1,180,10,-19,158,-4,1.18,cc)
    for i,q in enumerate(CO):p+=F_(fn,q,18,54+(i%2)*34,(27,-31)[i//2],-15,-5,.56,c,['home','p_12_table','p_01_PICS','home'][i])
    return text(cam(p,bg,spp),items)
def tt(a,b,c):return [(18,14,a,INK,False,3,'l'),(18,48,b,SUB,False,1,'l'),(18,61,c,SUB,False,1,'l')]
def all3(n):
    c=(15,47,5);p=F_(classic,'sakura',20,-62,-8,18,-6,1.02,c)+F_(slim,'sky',20,0,-8,5,-6,1.02,c,'p_12_table')+F_(music,'honey',20,62,-8,-16,-6,1.02,c,'p_01_PICS')
    u=[(320,12,'Раскладушка: три варианта',INK,False,2,'c')]+[(x,342,t,INK,False,1,'c') for x,t in((128,'А. Классика'),(318,'Б. Тонкая'),(508,'В. Музыкальная'))]
    return text(cam(p,(232,228,240),n,66),u)
LST=(('0-vse',all3),('A-klassika',lambda n:board(classic,(238,226,234),tt('А. Классика','серебряный поясок, антенна, крупные цифры','снаружи часы и камера со вспышкой'),n)),
 ('B-tonkaya',lambda n:board(slim,(222,230,242),tt('Б. Тонкая','металл, плоские кнопки, свет в щелях','снаружи тёмное стекло с часами и камерой'),n)),
 ('V-muzykalnaya',lambda n:board(music,(244,234,216),tt('В. Музыкальная','белый корпус с цветным кантом, кнопка-колесо','снаружи эквалайзер и кнопки плеера'),n)))
if __name__=='__main__':
    d=len(sys.argv)==2
    for n,f in (LST if len(sys.argv)<3 else LST[3:]):im=f(16 if d else 200);im.save(f'/tmp/jw/c{n[0]}.png' if d else f'{OUT}raskladushka-{n}.png');print(n,flush=True)
    if d:
        s=Image.new('RGB',(1920,1080))
        for i,k in enumerate('0ABV'):s.paste(Image.open(f'/tmp/jw/c{k}.png').resize((960,540),Image.BOX),(i%2*960,i//2*540))
        s.save('/tmp/jw/c.png')
