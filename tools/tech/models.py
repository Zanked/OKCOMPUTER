"""Модели техники для игры: компьютер целиком одного цвета, раскладушка (две половинки отдельно), фотоаппарат-лисичка."""
import sys;sys.path.insert(0,__import__('os').path.dirname(__import__('os').path.abspath(__file__)))
from tech2 import *
PC={'mint':(146,212,196),'rose':(245,176,194),'honey':(248,205,116),'sky':(150,194,236),'cream':(242,226,200)}
B2={'mint':(250,190,150),'rose':(150,216,240),'honey':(150,216,240),'sky':(250,176,206),'cream':(156,222,184)}      # свет в щелях
B1={'mint':(70,170,150),'rose':(240,112,160),'honey':(240,140,84),'sky':(84,144,226),'cream':(236,140,116)}
K=(46,40,44);GL=(38,34,42)
def tn(c,k):
    """Тень того же цвета: темнее, но не серее."""
    h_,s_,v_=colorsys.rgb_to_hsv(*[max(0,min(255,x))/255 for x in c[:3]]);return tuple(255*x for x in colorsys.hsv_to_rgb(h_,min(1,s_*(1+1.1*max(0,1-k))),max(0,min(1,v_*(k if k>=1 else k+.10*(1-k))))))
def ring(m,a,za,b,zb,c):
    n=len(a)
    for i in range(n):
        j=(i+1)%n;l=math.hypot(a[j][1]-a[i][1],a[i][0]-a[j][0]);u=(a[i][0]-a[j][0])/l;q=tone(c,1.0+.12*u if u>-.2 else .80);im=Image.new('RGBA',(1,3));[im.putpixel((0,y),FL(v)) for y,v in enumerate((lit(q,.35),q,tone(q,.90)))]
        m.quad((*a[i],za),(*a[j],za),(*b[j],zb),(*b[i],zb),tx(im),UV)
def rr12(x0,y0,w,h,r):
    k=.30;x1,y1=x0+w,y0+h;return [(x0+r,y0),(x1-r,y0),(x1-k*r,y0+k*r),(x1,y0+r),(x1,y1-r),(x1-k*r,y1-k*r),(x1-r,y1),(x0+r,y1),(x0+k*r,y1-k*r),(x0,y1-r),(x0,y0+r),(x0+k*r,y0+k*r)]
# ================================================================ компьютер: всё одного цвета, только оттенки
def comp3(p='sky',on=1):
    b=PC[p];m=M2();B=E_(b);mid=lit(b,.30);KYc=lit(b,.62);DKc=tn(b,.46);hi=lit(b,.42);lo=tn(b,.80);dk=tn(b,.62)
    box(m,-12.2,0,-11.8,12.2,1.,6.8,E_(dk));ext(m,[(-11.6,1),(6.6,1),(6.6,6.6),(5.4,7.8),(-11.6,7.8)],-12,12,B)
    q=Pt(48,11,mid);q.d.rectangle((0,0,47,10),outline=FL(tn(b,.90)));q.R(1,1,46,1,lit(mid,.5));q.R(1,9,46,9,tn(mid,.84))
    for i in range(3):q.R(4,3+i*2,14,3+i*2,tn(mid,.56));q.R(4,4+i*2,14,4+i*2,lit(mid,.5))
    q.R(17,2,17,8,tn(mid,.82));q.R(18,2,18,8,lit(mid,.5));paint(m,((-12,1.05,6.62),(12,1.05,6.62),(12,6.55,6.62),(-12,6.55,6.62)),q.im)
    def drv(im,d):d.rectangle((2,2,17,3),fill=FL(K));d.line((2,2,17,2),fill=FL((24,20,24)));d.rectangle((8,1,11,1),fill=FL(tn(lo,.75)));d.rectangle((3,6,5,6),fill=FL(tn(lo,.70)))
    c=lit(b,.08);key3(m,-2.4,1.7,10,4.2,6.62,7.7,c,bevim(20,8,c,drv),.25);key3(m,4.6,2.2,1.9,1.1,7.7,8.3,hi,bevim(4,2,hi),.2);key3(m,8.6,2.2,2.6,2.9,6.62,7.9,hi,bevim(5,6,hi,lambda im,d:d.rectangle((2,2,2,3),fill=FL(dk))),.45)
    for s in(-1,1):
        with m.at(side(12*s,s)):
            im=Image.new('RGBA',(26,9),(0,0,0,0));d=ImageDraw.Draw(im)
            for i in range(4):d.line((0,i*2,25,i*2),fill=FL(tn(b,.62)));d.line((0,i*2+1,25,i*2+1),fill=FL(lit(b,.45)))
            img(m,-9,2.4,13,4.5,.06,im)
    q=Pt(48,13,b,4);q.plate(4,3,16,9,lo,0);[q.R(6+i*3,5,7+i*3,7,K) for i in range(3)];q.plate(22,4,28,9,lo,0);q.R(24,6,26,7,K);[q.R(33+i*2,4,33+i*2,9,tn(b,.6)) for i in range(5)];paint(m,((12,1.05,-11.66),(-12,1.05,-11.66),(-12,7.75,-11.66),(12,7.75,-11.66)),q.im)
    box(m,-6.5,7.8,-7,6.5,9,3.4,E_(lo));y0,X,Hh=9,12,20.5;o=arch(-X,y0,2*X,Hh,1.8,3.4);oi=inset(o,.75);zf=6.2;bk=[(x*.66,(y-y0-Hh/2)*.66+y0+Hh/2-.6) for x,y in o];fl=solid(b);n=len(o)
    for i in range(n):j=(i+1)%n;m.quad((*bk[i],-10.6),(*bk[j],-10.6),(*o[j],-1.2),(*o[i],-1.2),*((B,) if i in(0,2,5,8) else (fl,UV)))
    lofts(m,[(o,-1.2),(o,5.2)],[B]);ring(m,o,5.2,oi,zf,lit(b,.42))
    q=Pt(32,27,b,5);q.groove(5,5,26,20)
    for i in range(6):q.R(9,8+i*2,23,8+i*2,tn(b,.58));q.R(9,9+i*2,23,9+i*2,lit(b,.45))
    face(m,bk,-10.62,q.im,1)
    x_,y_,w_,h_=bb(oi);W_,H_=45,38;u,v=w_/W_,h_/H_;q=Pt(W_,H_,mid,6);sx,sy,sw,sh=3,3,39,26;q.R(sx-1,sy-1,sx+sw,sy+sh,tn(mid,.88));q.d.line((sx-1,sy+sh,sx+sw,sy+sh),fill=FL(lit(mid,.7)));q.d.line((sx+sw,sy,sx+sw,sy+sh),fill=FL(lit(mid,.45)));q.d.rectangle((sx,sy,sx+sw-1,sy+sh-1),fill=(0,0,0,0))
    for i in range(7):q.R(15+i*2,32,15+i*2,34,tn(mid,.60))
    q.R(41,33,42,34,tn(mid,.62));face(m,oi,zf,q.im)
    a0,a1,c0,c1=x_+sx*u,x_+(sx+sw)*u,y_+h_-(sy+sh)*v,y_+h_-sy*v;g=.18;zz=5.7;R_=[solid(lit(mid,k)) for k in(.55,.30,.05,.30)];A_=[(a0,c0),(a1,c0),(a1,c1),(a0,c1)];gy=.12;C_=[(a0+g,c0+gy),(a1-g,c0+gy),(a1-g,c1-gy),(a0+g,c1-gy)]
    for i in range(4):j=(i+1)%4;m.quad((*A_[i],zf),(*A_[j],zf),(*C_[j],zz),(*C_[i],zz),R_[i],UV)
    im=Image.new('RGBA',(38,25),FL(mix((104,112,130),tn(b,.62),.55)));a=np.asarray(im).astype(float).copy();yy,xx=np.mgrid[0:25,0:38];k=xx+yy*.9;gl_=((k>7)&(k<15))|((k>17)&(k<19));a[:,:,:3]*=(1.06-.12*yy/24)[:,:,None];a[:,:,:3]+=(255-a[:,:,:3])*(.20*gl_)[:,:,None]
    img(m,a0+g,c0+gy,a1-a0-2*g,c1-c0-2*gy,zz,Image.fromarray(a.astype(np.uint8),'RGBA'))
    yb=y_+(H_-36)*v;c=lo;key3(m,-10,yb+.25,2.7,2.3,zf,zf+.9,c,bevim(5,4,c),.35)
    for x in(4.4,7.):key3(m,x,yb+.4,2,2,zf,zf+1.1,hi,bevim(4,4,hi,lambda im,d:d.line((1,1,1,2),fill=FL(dk))),.35)
    # клавиатура
    kx0,kx1,z0,z1,h0,h1=-14.4,7.6,15.7,8.4,1.0,2.6;L=math.hypot(z0-z1,h1-h0);an=math.degrees(math.atan2(h1-h0,z0-z1));q=Pt(44,15,mid,7);q.edge(0,0,43,14,mid);q.R(1,1,42,13,DKc);paint(m,((kx0,h0,z0),(kx1,h0,z0),(kx1,h1,z1),(kx0,h1,z1)),q.im)
    m.quad((kx0,0,z0),(kx1,0,z0),(kx1,h0,z0),(kx0,h0,z0),B);m.quad((kx1,0,z0),(kx1,0,z1),(kx1,h1,z1),(kx1,h0,z0),B);m.quad((kx0,0,z1),(kx0,0,z0),(kx0,h0,z0),(kx0,h1,z1),B);m.quad((kx1,0,z1),(kx0,0,z1),(kx0,h1,z1),(kx1,h1,z1),B);M_2=lit(b,.12);SP=lit(b,.40)
    ROW=[[(SP if i==0 else M_2 if i in(4,8,12) else KYc,3) for i in range(13)],[(KYc,3)]*12+[(M_2,3)],[(M_2,5)]+[(KYc,3)]*9+[(M_2,7)],[(M_2,5),(M_2,4),(KYc,21),(M_2,4),(M_2,5)]]
    with m.at(T(kx0,h0,z0)@rot(-90+an,'x')):
        for r,ks in enumerate(ROW):
            w=sum(k[1] for k in ks);im=Image.new('RGBA',(w-1,3));fr=Image.new('RGBA',(w-1,1));x=0
            for c,n_ in ks:
                for i in range(n_-1):
                    for j in range(3):im.putpixel((x+i,j),FL((lit(c,.45),c,tone(c,.88))[j]))
                    fr.putpixel((x+i,0),FL(tone(c,.66)))
                x+=n_
                if x-1<w-1:[im.putpixel((x-1,j),FL(DKc)) for j in range(3)];fr.putpixel((x-1,0),FL(tn(b,.40)))
            X0=1.25;W1=19.5;yy0=L-1.75-r*1.62;h=1.38;zt=.75;bv=.18
            m.quad((X0,yy0,0),(X0+W1,yy0,0),(X0+W1,yy0+bv,zt),(X0,yy0+bv,zt),tx(fr),UV);m.quad((X0,yy0+bv,zt),(X0+W1,yy0+bv,zt),(X0+W1,yy0+h,zt),(X0,yy0+h,zt),tx(im),UV)
            m.quad((X0+W1,yy0,0),(X0+W1,yy0+h,0),(X0+W1,yy0+h,zt),(X0+W1,yy0+bv,zt),solid(tone(ks[-1][0],.75)),UV);m.quad((X0,yy0+h,0),(X0,yy0,0),(X0,yy0+bv,zt),(X0,yy0+h,zt),solid(tone(ks[0][0],.8)),UV)
    pad=tn(b,.86);q=Pt(13,14,pad,8);q.edge(0,0,12,13,pad);q.d.rectangle((2,2,10,11),outline=FL(lit(pad,.3)));paint(m,((8.7,.25,15.7),(15.2,.25,15.7),(15.2,.25,8.7),(8.7,.25,8.7)),q.im);mc=lit(b,.36)
    with m.at(T(11.95,.25,12.2)@rot(-90,'x')):
        r0=[(-1.6,-2.3),(1.6,-2.3),(1.6,2.3),(-1.6,2.3)];r1=[(-1.35,-1.95),(1.35,-1.95),(1.35,2.05),(-1.35,2.05)]
        for i in range(4):j=(i+1)%4;m.quad((*r0[i],0),(*r0[j],0),(*r0[j],.9),(*r0[i],.9),solid(tone(mc,(.80,.76,.9,.84)[i])),UV);m.quad((*r0[i],.9),(*r0[j],.9),(*r1[j],1.5),(*r1[i],1.5),solid(tone(mc,(.95,.88,1.04,.98)[i])),UV)
        im=Image.new('RGBA',(9,14),FL(lit(mc,.35)));d=ImageDraw.Draw(im);d.line((4,0,4,6),fill=FL(tone(mc,.66)));d.line((0,7,8,7),fill=FL(tone(mc,.76)));d.rectangle((3,2,5,4),fill=FL(lo));img(m,-1.35,-1.95,2.7,4.,1.5,im)
    m.quad((11.75,.32,9.95),(12.15,.32,9.95),(12.15,.32,6.8),(11.75,.32,6.8),solid(tn(b,.56)),UV);return m
HZ,THK=5.4,4.6
SC0,SCH=8.4,44.8;SCW=SCH*124/160                              # дисплей 124:160: отступ от шарнира, высота, ширина
# ================================================================ телефон: пропорции и раскладка старого, поверхность новая
STL=(214,216,226)
def phone3(p='rose',part='base',v='B'):
    """v=A — светлые клавиши и свет в щелях, как у старого; v=B — весь одного цвета, как компьютер."""
    b=PC[p];ld=lit(b,.22);m=M2();x0=-PW/2;hz=HZ;TH_=THK;st=STL if v=='A' else lit(b,.45);gap=lit(B2[p],.45) if v=='A' else tn(b,.60);ky=lit(mix(STL,b,.22),.35) if v=='A' else lit(b,.55);dg=(70,62,84) if v=='A' else tn(b,.38);h=PB-1;fl=solid
    def shell(o,c,back=1):
        oi=inset(o,1.3);n=len(o)
        for (a,za),(d_,zd),e in(((oi,0),(o,1.3),1),((o,1.3),(o,TH_),0)):
            for i in range(n):
                j=(i+1)%n;l=math.hypot(a[j][1]-a[i][1],a[i][0]-a[j][0]);u=(a[i][0]-a[j][0])/l;m.quad((*a[i],za),(*a[j],za),(*d_[j],zd),(*d_[i],zd),fl(tone(lit(c,.40) if e else c,.94+.12*u)),UV)
        return oi
    if part=='base':
        o=rr12(x0,0,PW,h,5);oi=shell(o,b)
        q=Pt(PW,h,lit(b,.10),2);q.edge(0,0,PW-1,h-1,b);q.d.rounded_rectangle((2,3,37,55),2,fill=FL(tn(b,.74)));q.d.rounded_rectangle((3,4,36,54),2,fill=FL(gap));q.d.line((4,4,35,4),fill=FL(tn(gap,.80)));q.d.line((3,55,36,55),fill=FL(lit(b,.6)))
        q.R(13,59,26,60,st);q.d.line((13,59,26,59),fill=FL(lit(st,.6)));q.d.line((13,61,26,61),fill=FL(tn(b,.72)));face(m,o,TH_,q.im)
        q=Pt(PW,h,b,3);q.edge(0,0,PW-1,h-1,b);q.d.rounded_rectangle((5,14,34,52),3,fill=FL(lit(b,.26)));q.d.line((7,14,32,14),fill=FL(lit(b,.7)));q.d.line((7,52,32,52),fill=FL(tn(b,.82)));q.d.line((5,17,5,49),fill=FL(lit(b,.5)));q.R(12,57,27,57,tn(b,.50));q.R(12,58,27,58,lit(b,.4));face(m,oi,0,q.im.crop((1,1,PW-1,h-1)),1)
        Zt=TH_+1.3
        for r in range(4):
            y=h-30.6-r*8.1;im=Image.new('RGBA',(32,7));q=Pt(32,7,ky);q.im=im;q.d=ImageDraw.Draw(im)
            for i in range(3):
                X0=i*11;q.R(X0,0,X0+9,6,ky);q.d.line((X0,0,X0+9,0),fill=FL(lit(ky,.8)));q.d.line((X0,6,X0+9,6),fill=FL(tone(ky,.86)));gl(q,X0+3,1,'123456789*0#'[r*3+i],dg)
                if i<2:q.R(X0+10,0,X0+10,6,gap)
            key3(m,-16.3,y,32.6,7.3,TH_,Zt,ky,im,.3)
        HS=lambda rows:(lambda im,d:[im.putpixel((2+i,1+j),FL((255,252,244))) for j,r in enumerate(rows) for i,w in enumerate(r) if w=='#'])
        cg,cr=((112,200,128),(240,112,112)) if v=='A' else (mix((112,190,124),b,.25),mix((226,104,104),b,.25))
        key3(m,-16.3,h-22.6,9.2,7,TH_,Zt,cg,bevim(9,7,cg,HS((".##..",".#...",".#...",".#...",".##.."))),.3);key3(m,7.1,h-22.6,9.2,7,TH_,Zt,cr,bevim(9,7,cr,HS((".....",".###.","#####","#...#"))),.3)
        for x in(-16.3,7.1):key3(m,x,h-14.4,9.2,5.2,TH_,Zt,ky,bevim(9,5,ky,lambda im,d:d.line((3,2,5,2),fill=FL(dg))),.3)
        # круглая крестовина — восьмигранник, в середине цветной квадратик
        cy=h-15.6;o1,o2=oct8(-6.4,cy-6.4,12.8,12.8,3.7),oct8(-5.9,cy-5.9,11.8,11.8,3.4)
        for i in range(8):j=(i+1)%8;m.quad((*o1[i],TH_),(*o1[j],TH_),(*o2[j],Zt),(*o2[i],Zt),fl(tone(st,(.70,.78,.90,1.02,1.08,1.04,.92,.78)[i])),UV)
        im=Image.new('RGBA',(24,24),FL(lit(st,.25)));d=ImageDraw.Draw(im);d.line((6,0,17,0),fill=FL(lit(st,.8)));d.line((6,23,17,23),fill=FL(tone(st,.84)))
        for a in((11,2,12,3),(11,20,12,21),(2,11,3,12),(20,11,21,12)):d.rectangle(a,fill=FL(tone(st,.62)))
        img(m,-5.9,cy-5.9,11.8,11.8,Zt,cut(im,6.8));c=B1[p] if v=='A' else tn(b,.78);key3(m,-2.7,cy-2.7,5.4,5.4,Zt,Zt+1,c,bevim(6,6,c),.5)
    o6=[(math.cos(math.radians(30+60*i))*3.3,math.sin(math.radians(30+60*i))*3.3) for i in range(6)]
    with m.at(T(0,PB,hz)@rot(90,'y')):
        for z0,z1,c in(((-19,-11,st),(11,19,st)) if part=='base' else ((-11,11,ld),)):
            for i in range(6):a,c_=o6[i],o6[(i+1)%6];am=math.radians(60*i+60);m.quad((*a,z0),(*c_,z0),(*c_,z1),(*a,z1),fl(tn(c,min(1.06,.90+.18*math.sin(am)))),UV)
        for z,s in((-19,-1),(19,1)) if part=='base' else ():P=((-3.3,-3.3,z),(3.3,-3.3,z),(3.3,3.3,z),(-3.3,3.3,z)) if s>0 else ((3.3,-3.3,z),(-3.3,-3.3,z),(-3.3,3.3,z),(3.3,3.3,z));m.quad(*P,tx(maskp(Image.new('RGBA',(8,8),FL(tn(st,.84))),o6,-3.3,-3.3,6.6,6.6,.5)),UV)
    if part=='base':return m
    with m.at(T(0,PB,0)):
        o=rr12(x0,1,PW,PL,5);oi=shell(o,ld)
        q=Pt(PW,PL,ld,4);q.edge(0,0,PW-1,PL-1,ld);q.d.line((6,1,33,1),fill=FL(lit(ld,.6)));q.R(16,2,23,2,tn(ld,.62));q.R(16,3,23,3,lit(ld,.6))
        q.d.rounded_rectangle((2,5,37,51),3,fill=FL(tn(ld,.80)));q.d.line((5,51,34,51),fill=FL(lit(ld,.7)))
        q.d.rounded_rectangle((14,53,25,56),1,fill=FL(tn(ld,.70)));q.R(15,53,24,55,lit(ld,.55));q.d.line((15,53,24,53),fill=FL(lit(ld,.85)));q.d.line((15,55,24,55),fill=FL(tn(ld,.90)));face(m,o,TH_,q.im)
        # погасший дисплей: тёмное стекло с бликом
        gd=mix((40,38,50),tn(b,.40),.5);im=Image.new('RGBA',(32,41),FL(gd));a=np.asarray(im).copy()
        for y in range(41):
            for x in range(32):
                k=x+y*.8
                if 16<k<27 or 30<k<33:a[y,x,:3]=FL(lit(gd,.10))[:3]
        img(m,-SCW/2,SC0,SCW,SCH,TH_+.06,Image.fromarray(a,'RGBA'))
        for sx_ in(0,1):                                                     # уголки рамки поверх дисплея: экран скруглён
            for sy_ in(0,1):
                im=Image.new('RGBA',(9,9),(0,0,0,0));fr_,ed=FL(ld),FL(tn(ld,.80))
                for y in range(9):
                    for x in range(9):
                        r_=math.hypot(8.5-x,8.5-y)
                        if r_>9.6:im.putpixel((x,y),fr_)
                        elif r_>8.3:im.putpixel((x,y),ed)
                if sx_:im=im.transpose(0)
                if not sy_:im=im.transpose(1)
                w_=2.3;img(m,-SCW/2-.03 if not sx_ else SCW/2+.03-w_,SC0+SCH+.03-w_ if sy_ else SC0-.03,w_,w_,TH_+.13,im)
        with m.at(rot(180,'y')):
            W=PW-2;q=Pt(W,PL-2,ld,5);q.d.rounded_rectangle((2,4,W-3,31),4,fill=FL(lit(ld,.55)));q.d.rounded_rectangle((2,3,W-3,30),4,fill=FL(tn(ld,.72)));q.d.rounded_rectangle((3,4,W-4,30),3,fill=FL(GL))
            for y in range(5,30):
                for x in range(4,W-4):
                    k=x+y
                    if 42<k<50 or 52<k<54:q.im.putpixel((x,y),FL((50,45,56)))
            q.R(3,34,W-4,35,st);q.d.line((3,34,W-4,34),fill=FL(lit(st,.6)));q.d.line((3,36,W-4,36),fill=FL(tn(ld,.74)));q.R(13,49,24,49,tn(ld,.70));q.R(13,50,24,50,lit(ld,.6));face(m,oi,0,q.im.transpose(Image.ROTATE_180))
    return m
# ================================================================ фотоаппарат: рисунок лисички прежний, корпус одного цвета
CSX,CSY=-25,8.5
def cam3(p='sky',v='B'):
    """v=A — ручка с буквами и квадратиками, лисичка нарисована; v=B — ручка с рёбрами, лисичка выпуклая, как аппликация."""
    b=PC[p];gr=lit(b,.24);m=M2();B=E_(b);Z0,Z1=-8,8;fl=solid;lo=tn(b,.72)
    q=Pt(64,44,lit(b,.10),2);q.d.line((4,41,59,41),fill=FL(tn(b,.86)));q.d.line((4,42,59,42),fill=FL(lit(b,.4)))
    for x,y in((59,20),(19,7)):
        for a,c in((0,0),(1,0),(-1,0),(0,1),(0,-1)):q.R(x+a,y+c,x+a,y+c,(255,255,255))
    for r_ in(33,35):q.R(55,r_,60,r_,tn(b,.66));q.R(55,r_+1,60,r_+1,lit(b,.5))
    fx=Image.new('RGBA',(64,44),(0,0,0,0));fox(fx)
    sh_=Image.new('RGBA',(64,44),(0,0,0,0))
    for y in range(43):
        for x in range(63):
            if fx.getpixel((x,y))[3]:sh_.putpixel((x+1,y+1),FL(tn(b,.80)))
    q.im.alpha_composite(sh_)
    if v=='A':q.im.alpha_composite(fx)
    r=Pt(64,44,lit(b,.10),3);r.plate(5,3,15,6,gr,0);[r.R(47+i*2,3,47+i*2,6,tn(b,.6)) for i in range(5)];r.d.rounded_rectangle((3,9,42,40),2,fill=FL(tn(b,.72)));r.d.rounded_rectangle((3,8,42,39),2,fill=FL(gr));r.d.line((5,8,40,8),fill=FL(lit(b,.7)));r.R(5,10,40,37,tn(b,.55));r.R(6,11,39,36,GL)
    o=oct8(-32,0,64,44,5);oi=inset(o,1.3)
    for a,za,c,zc,k in((oi,Z0,o,Z0+1.4,.45),(o,Z0+1.4,o,Z1-1.4,0),(o,Z1-1.4,oi,Z1,.45)):
        for i in range(8):j=(i+1)%8;ny=(a[i][0]-a[j][0])/math.hypot(a[j][1]-a[i][1],a[i][0]-a[j][0]);m.quad((*a[i],za),(*a[j],za),(*c[j],zc),(*c[i],zc),*((B,) if k==0 and i%2==0 else (fl(tone(lit(b,k),.92+.12*ny)),UV)))
    face(m,oi,Z1,q.im);face(m,oi,Z0,r.im,1);ST=lit(b,.62)
    with m.at(T(0,0,Z0)@rot(180,'y')):
        ph=Image.new('RGBA',(32,24));[ph.putpixel((i,j),(*ART.getpixel((81+i,223+j)),255)) for j in range(24) for i in range(32)];img(m,CSX,CSY,32,24,.08,ph);OG=(244,176,66)
        for dx,dy,mk in((0,5.2,(1,0,2,0)),(0,-5.2,(1,3,2,3)),(5.2,0,(3,1,3,2)),(-5.2,0,(0,1,0,2))):key3(m,18.8+dx,22.8+dy,4.4,4.4,0,1.3,ST,bevim(4,4,ST,lambda im,d,mk=mk:d.rectangle(mk,fill=FL(tn(b,.62)))),.35)
        key3(m,18.8,22.8,4.4,4.4,0,1.6,OG,bevim(4,4,OG),.35);c=B1[p]
        for x in(14.6,22.4):key3(m,x,8.8,5,5,0,1.4,c,bevim(5,5,c),.4)
    # ручка
    g=Pt(14,42,gr,5)
    if v=='A':
        for y in range(42):
            for x in range(14):
                if (x+y)%8<3:g.im.putpixel((x,y),FL(lit(gr,.35)))
        im=g.im
        for dx,dy,shd in((1,1,1),(0,0,0)):
            for vv in range(213,240):
                for u in range(1,15):
                    c=ART.getpixel((u,vv))
                    if not blue(c) and 0<=u-1+dx-1<14 and 0<=vv-213+dy+1<42:im.putpixel((u-2+dx if u>1 else 0,vv-213+dy+1),FL(tn(gr,.72) if shd else c))
    else:
        for i in range(9):g.R(3,8+i*3,10,8+i*3,tn(b,.70));g.R(3,9+i*3,10,9+i*3,lit(b,.7))
    og=oct8(-31,1,14,42,3);ogi=inset(og,.7)
    for i in range(8):j=(i+1)%8;ny=(og[i][0]-og[j][0])/math.hypot(og[j][1]-og[i][1],og[i][0]-og[j][0]);m.quad((*og[i],Z1),(*og[j],Z1),(*ogi[j],Z1+3),(*ogi[i],Z1+3),fl(tn(gr,.90+.16*ny)),UV)
    face(m,ogi,Z1+3,g.im)
    if v=='A':
        for i in range(3):key3(m,-28,3.4+i*5,8,4,Z1+3,Z1+4.4,(230,158,44),bevim(8,4,(255,246,230),lambda im,d:d.rectangle((0,0,7,3),outline=FL((236,164,48)))),.2)
    else:
        lay=Image.new('RGBA',(64,44),(0,0,0,0));[lay.putpixel((x,y),FL((178,104,24))) for y in range(44) for x in range(64) if fx.getpixel((x,y))[3]]
        for z,i_ in((.5,lay),(1.0,lay),(1.5,fx)):img(m,-32,0,64,44,Z1+z,i_)
    # объектив: светлый восьмигранник с рёбрами и белое кольцо
    LX,LY=7,20;O=lambda r:oct8(LX-r,LY-r,2*r,2*r,r*.586);zp=Z1;rib=Image.new('RGBA',(12,7))
    for i in range(12):
        for j in range(7):rib.putpixel((i,j),FL(tn(gr,.76) if i%3==0 else lit(gr,.45) if i%3==1 else gr))
    L8=(.66,.72,.84,.97,1.08,1.03,.92,.76);a,c=O(15),O(13.8)
    for i in range(8):
        j=(i+1)%8;m.quad((*a[i],zp),(*a[j],zp),(*a[j],zp+6.4),(*a[i],zp+6.4),tx(Image.fromarray(np.clip(np.asarray(rib)*np.array([L8[i]]*3+[1]),0,255).astype(np.uint8),'RGBA')),UV);m.quad((*a[i],zp+6.4),(*a[j],zp+6.4),(*c[j],zp+7.6),(*c[i],zp+7.6),fl(tone(lit(gr,.45),.80+.24*L8[i])),UV)
    f=Pt(28,28,lit(gr,.2),6)
    for k_ in range(8):k=k_*math.pi/4;x,y=round(13.5+12.4*math.cos(k)),round(13.5+12.4*math.sin(k));f.R(x,y,x,y,B1[p] if k_%2 else tn(b,.7))
    face(m,c,zp+7.6,f.im);e=O(10.8);WQ=(240,244,248)
    for i in range(8):j=(i+1)%8;m.quad((*e[i],zp+7.6),(*e[j],zp+7.6),(*e[j],zp+10),(*e[i],zp+10),fl(tone(WQ,.22+.76*L8[i])),UV)
    li=Image.new('RGBA',(22,22),FL(WQ));d=ImageDraw.Draw(li);d.line((6,21,15,21),fill=FL(tone(WQ,.80)))
    for j in range(22):
        for i in range(22):
            cc=ART.getpixel((28+i,225+j));rr=(i-10.5)**2+(j-10.5)**2
            if rr<84:li.putpixel((i,j),FL(cc if not blue(cc) or rr<40 else (52,48,58)))
    img(m,LX-10.8,LY-10.8,21.6,21.6,zp+10,cut(li,6.4))
    # ушки — те же, что на рисунке, объёмные; спуск, кнопка, лапки
    for u0,u1 in((27,36),(42,51)):
        w=u1-u0;H=11;im=Image.new('RGBA',(w,H),(0,0,0,0));bk=im.copy()
        for vv in range(H):
            for u in range(w):
                c=ART.getpixel((u0+u,204+vv))
                if not blue(c):im.putpixel((u,vv),FL(c));bk.putpixel((w-1-u,vv),FL((214,136,40)))
        c_=[[u for u in range(w) if im.getpixel((u,vv))[3]] for vv in range(H)];X0=u0-32;yb=44-(H-8);ze=Z1+(.15 if v=='A' else 1.65);t0=[i for i in range(8) if c_[i]][0];hh=lambda i:yb+H-i
        po=[(X0+min(c_[7]),43.6),(X0+max(c_[7])+1,43.6),(X0+max(c_[4])+1,hh(4)),(X0+max(c_[t0])+1,hh(t0)),(X0+min(c_[t0]),hh(t0)),(X0+min(c_[4]),hh(4))]
        for i in(1,2,3,4,5):a_,d_=po[i],po[(i+1)%6];m.quad((*a_,0),(*d_,0),(*d_,ze),(*a_,ze),fl(tone((232,154,50),(.8,.9,.98,1.1,.9,.8)[i])),UV)
        img(m,X0,yb,w,H,ze,im);bk=bk.crop((0,0,w,8));m.quad((X0+w,44,0),(X0,44,0),(X0,52,0),(X0+w,52,0),tx(bk),UV)
    with m.at(T(0,44,0)@rot(-90,'x')):
        c=B1[p];key3(m,-27,-4,9,8,0,2.2,c,bevim(9,8,c,lambda im,d:d.rectangle((3,3,5,4),fill=FL(lit(c,.6)))),.5);key3(m,-14,-2,3.4,3.4,0,1.2,(244,140,60),bevim(3,3,(244,140,60)),.3)
    for x in(-5,14):key3(m,x,-.4,6,4.4,Z1,Z1+3,(48,44,52),bevim(6,4,(48,44,52)),.3)
    return m
