from mt import *
from vint import box,okt,dec,img,frame,F45,word45
WOODH=(190,128,58);WOODD=(128,78,38);CRM=(244,234,212);CHR=(206,204,198);BRS=(214,166,72);INKB=(66,46,36);GRN2=(46,96,72);DK=(48,40,38);WARM=(255,214,130)
E_=lambda c:K_(c,'e');Wd=lambda c=WOODH:K_(c,'w');Ch=lambda:K_(CHR,'c');Br=lambda:K_(BRS,'b')
TH={'mint':dict(b=(126,200,184),d=(74,146,134),a=(206,74,66)),'cream':dict(b=(240,228,202),d=(188,166,130),a=(196,86,62)),'rose':dict(b=(236,164,160),d=(186,104,104),a=(190,62,82)),'sky':dict(b=(134,180,214),d=(78,124,164),a=(58,110,170)),'red':dict(b=(206,66,56),d=(140,34,34),a=(206,66,56)),'honey':dict(b=(242,190,84),d=(188,132,44),a=(214,104,50))}
def lines(m,x,y,w,h,z,c,lt=.45,dk=.70,r=0):
    """Филёнка, нарисованная прямо на плоскости: тёмная линия, светлая внутри."""
    im=Image.new('RGBA',(w,h),(0,0,0,0));d=ImageDraw.Draw(im);D=FL(tone(c,dk));L=FL(lit(c,lt))
    d.rectangle((0,0,w-1,h-1),outline=D);d.line((1,h-1,w-1,h-1),fill=L);d.line((w-1,1,w-1,h-1),fill=L)
    if min(w,h)>=14:d.rectangle((3,3,w-4,h-4),outline=L);d.line((4,h-4,w-4,h-4),fill=D);d.line((w-4,4,w-4,h-4),fill=D)
    img(m,x,y,w,h,z,im)
def louvre(m,x,y,w,n,z,c):
    im=Image.new('RGBA',(w,n*2+1),(0,0,0,0));d=ImageDraw.Draw(im)
    for i in range(n):d.line((0,i*2,w-1,i*2),fill=FL(tone(c,.58)));d.line((0,i*2+1,w-1,i*2+1),fill=FL(lit(c,.35)))
    img(m,x,y,w,n*2+1,z,im)
def valance(m,x0,x1,yt,zt,yb,zb,c1,c2,st=4,dr=2):
    """Маркиза: скат в полоску и фестоны с вырезанным краем."""
    w=int(x1-x0);L=max(2,round(math.hypot(yt-yb,zb-zt)));im=Image.new('RGBA',(w,L),(0,0,0,0));vl=Image.new('RGBA',(w,dr+1),(0,0,0,0))
    for x in range(w):
        c=c1 if ((x+st//2)//st)%2==0 else c2;q=(x+st//2)%st
        for y in range(L):im.putpixel((x,y),FL(tone(c,1.03-.16*y/L*(1 if y<L-1 else .2))))
        for y in range(dr+1):
            if y<dr or q not in(0,st-1):vl.putpixel((x,y),FL(tone(c,(1.0,.93,.86,.8)[min(3,y)])))
    m.quad((x0,yb,zb),(x1,yb,zb),(x1,yt,zt),(x0,yt,zt),mat(WH,.3,0,.3,0,texture(im)),(0,1,1,1,1,0,0,0));img(m,x0,yb-dr-1,w,dr+1,zb+.02,vl)
    fl=lambda i:i.transpose(0);bk=mat(WH,.3,0,.3,0,texture(fl(im)));m.quad((x1,yb,zb-.15),(x0,yb,zb-.15),(x0,yt,zt-.15),(x1,yt,zt-.15),bk,(0,1,1,1,1,0,0,0))
    for x,s in((x0,1),(x1,-1)):q=[(x,yt,zt),(x,yb,zb),(x,yb,zt),(x,yb,zt)];m.quad(*q,E_(tone(c1,.9)))
def octkey(m,x,y,c,z,h=1.,r=1.2,rim=True):
    o=[(x+r*a,y+r*b) for a,b in((-.45,-1),(.45,-1),(1,-.45),(1,.45),(.45,1),(-.45,1),(-1,.45),(-1,-.45))];m.loft([(o,z),(o,z+h)],Br() if rim else E_(tone(c,.8)),None,E_(c))
def crt(ac,kind):
    bg=(250,243,224);im=Image.new('RGBA',(44,33),(*bg,255));d=ImageDraw.Draw(im);R=lambda x0,y0,x1,y1,c:d.rectangle((x0,y0,x1,y1),fill=FL(c));K=INKB
    R(0,0,43,5,(236,222,190));R(0,6,43,6,(214,194,154));spr(d,2,0,["...o.","..o..","..#..",".###.",".###."],{'#':ac,'o':(96,144,78)});R(9,2,20,3,(176,150,110))
    for i in range(3):R(40-i*3,2,41-i*3,3,ac if i==0 else (200,178,138))
    if kind=='card':
        R(13,10,30,21,ac);R(13,10,30,10,lit(ac,.25));R(13,13,30,14,K);R(15,17,17,18,(236,190,88));R(24,18,28,18,(255,248,230));R(10,24,33,25,K);R(18,28,25,28,ac);R(20,29,23,29,ac);R(21,30,22,30,ac)
    else:
        for x in(3,8,13,18):R(x,10,x+2,14,K)
        R(3,17,12,17,(176,150,110))
        for i,k in enumerate((4,7,5,9,6)):R(3+i*4,30-k,5+i*4,30,ac if i==3 else (220,202,162))
        for i,c in enumerate((ac,(92,168,176),(236,176,72))):R(26,9+i*8,41,14+i*8,c);R(26,14+i*8,41,14+i*8,tone(c,.75));R(26,9+i*8,41,9+i*8,lit(c,.25));R(29,11+i*8,36,12+i*8,(255,248,230))
    return im
def plate(w,h,bg,text,fg,edge,pear_=None,off=0):
    """Эмалевая табличка: рамка, буквы, груша."""
    im=Image.new('RGBA',(w,h),FL(bg));d=ImageDraw.Draw(im);d.rectangle((0,0,w-1,h-1),outline=FL(edge));t=word45(text,fg,None,(0,0));sh=word45(text,tone(bg,.55),None,(0,0));x=(w-t.width)//2+off;y=(h-4)//2
    im.alpha_composite(t,(x,y))
    if pear_:spr(d,pear_,y,["...o.","..#..",".###.","#####",".###."],{'#':(238,186,76),'o':(132,176,92)})
    return im
def keys_im(cols,rows,col,skip=(),bg=(58,50,50)):
    """Маленькие квадратные клавиши, нарисованные на плашке (64 точки на блок)."""
    w,h=cols*4+1,rows*4+1;im=Image.new('RGBA',(w,h),FL(bg));d=ImageDraw.Draw(im);d.line((0,0,w-1,0),fill=FL(lit(bg,.22)));d.line((0,h-1,w-1,h-1),fill=FL(tone(bg,.6)))
    for r in range(rows):
        for c in range(cols):
            if (r,c) in skip:continue
            k=col(r,c);x,y=1+c*4,1+r*4;d.rectangle((x,y,x+2,y+2),fill=FL(k));d.line((x,y,x+2,y),fill=FL(lit(k,.45)));d.line((x,y+2,x+2,y+2),fill=FL(tone(k,.68)))
    return im
def keypad(m,x,y,w,h,z,im):box(m,x-.5,y-.5,z-.1,x+w+.5,y+h+.5,z+.5,Ch());img(m,x,y,w,h,z+.6,im)
def crest_poly(w,h,c1,c2):
    """Фигурный верх: ступенька и срезанные углы."""
    return [(-w/2,0),(w/2,0),(w/2,h*.38),(w/2-c1,h*.62),(w/2-c1-c2,h),(-w/2+c1+c2,h),(-w/2+c1,h*.62),(-w/2,h*.38)]
def crest(m,o,y0,z0,z1,mt,edge,im,k):
    """Щит с картинкой по форме верха; im рисуется с плотностью k точек на единицу."""
    o=[(x,y+y0) for x,y in o];m.loft([(o,z0),(o,z1)],mt,mt,edge);w=max(p[0] for p in o)*2;h=max(p[1] for p in o)-y0
    a=Image.new('L',im.size,0);ImageDraw.Draw(a).polygon([((x+w/2)*k,(h-(y-y0))*k) for x,y in o],fill=255);mask=np.asarray(a)>0;er=nd.binary_erosion(mask,iterations=2);e2=nd.binary_erosion(mask,iterations=4)
    q=np.asarray(im.convert('RGBA')).copy();g=np.array([*map(int,BRS),255],np.uint8);q[er&~e2]=g;yy=np.arange(q.shape[0])[:,None]*np.ones((1,q.shape[1]));up=er&~e2&~np.roll(er,1,0);q[up]=[*FL(lit(BRS,.45))];q[~er]=0
    img(m,-w/2,y0,w,h,z1+.12,Image.fromarray(q,'RGBA'))
def fruit(c,rind,r):
    """Половинка цитруса: корка, белый ободок, дольки."""
    w,h=2*r,r;im=Image.new('RGBA',(w,h),(0,0,0,0))
    for y in range(h):
        for x in range(w):
            dx,dy=x+.5-r,h-y-.5;q=math.hypot(dx,dy);a=math.degrees(math.atan2(dy,dx))
            if q>r:continue
            k=rind if q>r-2 else (255,246,222) if q>r-3.4 or q<1.8 else None
            if k is None:
                s_=(a%36);k=(255,240,206) if abs(s_-18)>18-46/max(3,q) else lit(c,.22) if q>r*.62 and s_<18 else c if s_<24 else tone(c,.93)
            if y>=h-1:k=(255,246,222)
            im.putpixel((x,y),FL(k))
    return im
def slice3(m,x,y,z,r,c,rind,t=1.2,n=8):
    """Объёмная половинка, лицо — картинка."""
    o=[(x+r*math.cos(math.pi*i/n),y+r*math.sin(math.pi*i/n)) for i in range(n+1)];m.loft([(o,z),(o,z+t)],E_(rind),None,E_(rind));im=fruit(c,rind,int(r*2));img(m,x-r,y,2*r,r,z+t+.1,im)
def atm2(p='mint',scr='card'):
    t=TH[p];b,dk,ac=t['b'],t['d'],t['a'];m=M2();B=E_(b);CR=E_(CRM);S=Ch();D=E_(DK);W=E_((252,244,226) if p!='cream' else (255,250,238));LB=E_(lit(b,.22));DB=E_(dk)
    box(m,-15,0,-14,15,3,8.6,DB);box(m,-15.3,2.4,-14.3,15.3,3.2,8.9,S);box(m,-14,3,-13,14,23,8,B);box(m,-14.4,20.6,-13.4,14.4,21.6,8.4,S)
    with m.at(T(0,0,8)):
        okt(m,-13,4,26,16,1.5,0,.8,E_(lit(b,.22)))
        frame(m,-11.4,9.4,17.4,9,1,.8,2,Br());dec(m,-10.4,10.4,15.4,7,.86,(40,32,32));dec(m,-9.4,15.6,13.4,.8,1,WARM,1.15);box(m,-9.4,12,.8,4,13,1.5,E_((30,24,26)))
        frame(m,6.6,9.4,5.4,9,1,.8,2,S);dec(m,7.6,10.4,3.4,7,.86,(40,32,32))
        pf=[(.2,15.6),(2.2,15.6),(3,13.6),(3,10),(4.4,8.4),(4.4,7.8),(2.4,9.4),(2.4,13.2),(1.6,14.9),(.2,14.9)];PA=K_((250,244,228),'p');PB=K_((226,214,188),'p')
        for i in range(len(pf)):a_,c_=pf[i],pf[(i+1)%len(pf)];m.quad((8,a_[1],a_[0]+.8),(10.6,a_[1],a_[0]+.8),(10.6,c_[1],c_[0]+.8),(8,c_[1],c_[0]+.8),PA)
        for x in(8,10.6):
            for i in range(4):a_,c_,e_,g2=pf[i],pf[i+1],pf[8-i],pf[9-i];m.quad((x,a_[1],a_[0]+.8),(x,c_[1],c_[0]+.8),(x,e_[1],e_[0]+.8),(x,g2[1],g2[0]+.8),PB)
        dec(m,-12,4.8,11,3.6,.88,CRM);dec(m,-10,6.4,7,.8,.96,(60,48,44));box(m,-7.4,5.8,.8,-5.4,7.4,1.7,Br())
        for i,c in enumerate(((112,176,104),(240,184,76),(208,80,66))):box(m,2.6+i*2.6,5.8,.8,3.9+i*2.6,7.1,1.3,E_(c))
    # пульт: светлая эмаль, по кромке хром
    prism(m,[(-14,22.5),(15,22.5),(15,24.6),(2,31),(-14,31)],-15,15,W,W,.01);box(m,-15.3,22.9,13.8,15.3,23.9,15.4,S);an=math.degrees(math.atan2(6.4,13))
    with m.at(T(0,27.8,8.5)@rot(-90+an,'x')):
        IV=(250,242,222);kc=lambda r,c:IV if c<3 else ((206,74,62),(240,184,76),(104,172,104))[r]
        keypad(m,2.6,-4.2,8.5,8.5,0,keys_im(4,4,kc,((3,3),)))
        okt(m,-12.4,-3.8,10.6,8,1,-.1,.6,S);dec(m,-11.2,.6,8.2,1.8,.7,(40,32,32));dec(m,-10.2,1.2,6.2,.6,.78,ac,1.);dec(m,-7.7,-2.2,1.2,.8,.7,(150,214,130),1.1)
    okt(m,-14,31,28,20.6,2.4,-12,2,B)
    with m.at(T(0,0,2)):
        o=lambda i:octa(-13+i,31.8+i,26-2*i,19.4-2*i,1.6)
        m.loft([(o(0),0),(o(0),1.7),(o(1),1.7)],CR);m.loft([(o(1),1.7),(o(2),.2)],D);dec(m,-11,33.8,22,15.4,.12,(40,32,32));img(m,-10.8,34,21.6,15.2,.24,crt(ac,scr),1.02)
    box(m,-13,51.6,-8,13,53.4,2.6,S)
    # верх без надписей: щит с лучами и большая золотая монета
    box(m,-15,52.9,-9,15,54.4,4.2,S);bgc=GRN2 if p!='rose' else (120,50,62);bgc=(44,74,118) if p=='sky' else bgc;P_=crest_poly(29,8.6,4,3.4);cr=Image.new('RGBA',(116,35),FL(bgc))
    for yy in range(35):
        for xx in range(116):
            an_=math.degrees(math.atan2(33-yy,xx-57.5));k=int((an_+7.5)//15)%2;cr.putpixel((xx,yy),FL(lit(bgc,.16) if k else bgc))
    dd=ImageDraw.Draw(cr)
    for i,(x_,y_) in enumerate(((12,25),(23,27),(34,29),(81,29),(92,27),(103,25))):dd.rectangle((x_-1,y_-1,x_+1,y_+1),fill=FL((255,226,140)));dd.point((x_-1,y_-1),fill=FL((255,250,226)))
    crest(m,P_,54.2,-7,3,B,LB,cr,4)
    with m.at(T(0,58.1,3)):
        cn=circ(4.1,12);m.loft([(cn,0),(cn,1.3)],Br(),None,Br());pi=Image.new('RGBA',(26,26),(0,0,0,0));dp=ImageDraw.Draw(pi);dp.ellipse((1,1,24,24),fill=FL((232,180,72)));dp.ellipse((3,3,22,22),outline=FL((190,132,44)),fill=FL((246,202,96)));dp.arc((3,3,22,22),120,280,fill=FL((255,236,170)))
        K1=FL((178,112,30));dp.ellipse((7,12,18,21),fill=K1);dp.ellipse((9,7,16,15),fill=K1);dp.line((13,4,13,7),fill=FL((120,74,30)));dp.rectangle((14,4,17,5),fill=FL((112,150,60)));dp.point([(18,4),(15,3),(16,3)],fill=FL((150,186,80)));dp.rectangle((9,15,10,17),fill=FL((226,168,70)));dp.rectangle((10,10,11,12),fill=FL((226,168,70)))
        img(m,-3.7,-3.7,7.4,7.4,1.42,pi)
    valance(m,-15,15,54.2,4.3,52.6,8,ac if p!='mint' else (206,74,66),(252,244,226),4,1)
    for s in(-1,1):
        with m.at(side(14*s,s)):
            X=lambda za,zb:-zb if s>0 else za
            lines(m,X(-11.5,6.5),4.6,18,15,.07,b);louvre(m,X(-7.5,2.5),7,10,4,.12,b);ib=Image.new('RGBA',(12,5),FL((250,240,216)));dd=ImageDraw.Draw(ib);dd.rectangle((0,0,11,4),outline=FL((214,186,130)));dd.rectangle((2,2,3,2),fill=FL(ac));dd.rectangle((5,2,9,2),fill=FL((150,120,90)));img(m,X(-5.5,.5),16.2,6,2.5,.12,ib)
            louvre(m,X(-9,-2),36,7,4,.07,b)
    with m.at(T(0,0,-13)@rot(180,'y')):lines(m,-12,5,24,15,.07,b)
    return m
# ---------------------------------------------------------------- напитки: объёмные спереди, нарисованные на задней стенке
DR2=[((214,54,48),'c',(255,244,220)),((246,150,40),'b',(255,236,190)),((112,172,64),'b',(250,250,220)),((70,140,206),'c',(255,244,220)),((150,84,170),'b',(250,232,250)),((250,196,60),'c',(200,60,50)),((232,112,138),'b',(255,240,236)),((196,40,44),'j',(255,244,220)),((250,170,44),'j',(255,248,220)),((108,190,178),'c',(255,244,220))]
def wrap(c,t,l):
    """Картинка вокруг банки: 16 точек по кругу, блик, этикетка с кружком."""
    h=dict(c=7,b=5,j=6)[t];im=Image.new('RGBA',(16,h));sh=(.8,.8,.9,.96,1.06,1.18,1.12,1.05,1.0,.94,.86,.78,.72,.7,.72,.76)
    for x in range(16):
        for y in range(h):
            q=c;
            if t=='c' and y in(0,h-1):q=(216,212,204)
            if t=='c' and 2<=y<=4 or t=='b' and y in(1,2,3) and 1:q=l
            if t!='j' and y==(3 if t=='c' else 2) and x in(8,9):q=c if t=='c' else mix(c,(120,30,30),.2)
            if t=='j':q=mix(c,(255,236,150),.35) if (x*5+y*3)%7==0 else (tone(c,.8) if (x*3+y*5)%5==0 else c)
            k=sh[x]*(1.04 if y==0 else .9 if y==h-1 else 1);im.putpixel((x,y),FL([min(255,v*k) for v in q]))
    return im
def d_im(c,t,l,side=0):
    """Грань банки, бутылки или пакета: 64 точки на блок, края чуть темнее, этикетка с пятном."""
    w,h=dict(c=(7,13),b=(7,10),j=(8,12))[t];w=w if not side else 6;im=Image.new('RGBA',(w,h))
    for y in range(h):
        for x in range(w):
            q=c
            if t=='c':
                if y in(0,h-1):q=(222,218,210)
                elif y in(1,h-2):q=(170,166,158)
                elif 4<=y<=9:q=l
            if t=='b' and 2<=y<=7:q=l
            if t=='j':q=l if y<3 else c
            if not side:
                cx=(w-1)/2;d=abs(x-cx)
                if t=='c' and y in(6,7) and d<1.6 or t=='b' and y in(4,5) and d<1.6:q=c if t=='c' else tone(c,.92)
                if t=='j' and 5<=y<=9 and (x-cx)**2+(y-7)**2<5.2:q=(255,222,130) if y<9 else (240,190,90)
            k=(1.10,1.04,1,1,1,.94,.84,.80)[x] if w<8 else (1.08,1.04,1,1,1,1,.92,.84)[x]
            im.putpixel((x,y),FL([min(255,v*k) for v in q]))
    return im
def drink3(m,k,x,y,z):
    c,t,l=DR2[k%len(DR2)];w,h,d=dict(c=(3.5,6.5,3),b=(3.5,5,3),j=(4,6,3))[t];w/=2;d/=2
    with m.at(T(x,y,z)):
        F=mat(WH,.3,0,.3,0,texture(d_im(c,t,l)));G=mat(WH,.3,0,.3,0,texture(d_im(tone(c,.86),t,tone(l,.86),1)));UV=(0,1,1,1,1,0,0,0)
        m.quad((-w,0,d),(w,0,d),(w,h,d),(-w,h,d),F,UV);m.quad((w,0,d),(w,0,-d),(w,h,-d),(w,h,d),G,UV);m.quad((-w,0,-d),(-w,0,d),(-w,h,d),(-w,h,-d),G,UV)
        top=lambda w,d,h,mt:m.quad((-w,h,d),(w,h,d),(w,h,-d),(-w,h,-d),mt)
        if t=='c':top(w,d,h,Ch())
        if t=='b':
            r0=[(-w,d),(w,d),(w,-d),(-w,-d)];r1=[(-.7,.7),(.7,.7),(.7,-.7),(-.7,-.7)]
            for i in(0,1,3):a,b,e,f=r0[i],r0[(i+1)%4],r1[(i+1)%4],r1[i];m.quad((a[0],h,a[1]),(b[0],h,b[1]),(e[0],h+1.5,e[1]),(f[0],h+1.5,f[1]),E_(lit(c,.1)))
            box(m,-.7,h+1.5,-.7,.7,h+3.1,.7,E_(tone(c,.94)));box(m,-.95,h+3.1,-.95,.95,h+4,.95,Br())
        if t=='j':top(w,d,h,E_(l));dec(m,.4,h,.6,1.6,.2,(250,246,236))
def backdrop(w,h,ys,seed=0):
    """Задняя стенка: доски и второй ряд напитков, просто нарисованный."""
    R=np.random.RandomState(4);bg=(250,238,210);im=Image.new('RGBA',(w,h),FL(bg));d=ImageDraw.Draw(im)
    for x in range(w):
        for y in range(h):
            k=1+.02*pix.G1[(x*5)%256,(y//6+x*3)%256];im.putpixel((x,y),FL([v*k for v in bg]))
    for x in range(0,w,6):d.line((x,0,x,h),fill=FL((226,208,170)));d.line((x+1,0,x+1,h),fill=FL((255,247,226)))
    for r,yb in enumerate(ys):
        b=h-1-yb
        for i in range(-1,w//4+1):
            x=i*4+(r%2)*2+1;c,t,l=DR2[(i*3+r*7+20)%len(DR2)];c=mix(c,bg,.10);D=lambda x0,y0,x1,y1,q:d.rectangle((x0,y0,x1,y1),fill=FL(q))
            d.rectangle((x-1,b,x+3,b),fill=FL((206,184,142)))
            if t=='b':D(x,b-4,x+2,b,c);D(x,b-3,x+2,b-2,l);D(x+1,b-7,x+1,b-5,c);D(x+1,b-8,x+1,b-8,(196,150,70));D(x+2,b-4,x+2,b,tone(c,.8));D(x,b-4,x,b-4,lit(c,.4))
            else:D(x,b-5,x+2,b,c);D(x,b-3,x+2,b-2,l);D(x,b-6,x+2,b-6,(206,202,194));D(x+2,b-5,x+2,b,tone(c,.8));D(x,b-5,x,b-4,lit(c,.4))
        for x in range(w):
            for y in range(max(0,b-10),max(0,b-7)):q=im.getpixel((x,y));k=.80+.06*(y-(b-10));im.putpixel((x,y),FL((q[0]*k**.8,q[1]*k,q[2]*k**1.2)))
    return im
def arch(w,c,h=6):
    """Резная доска над витриной: край вырезан фигурно."""
    im=Image.new('RGBA',(w,h),(0,0,0,0))
    for x in range(w):
        a=min(x,w-1-x);q=5 if a<2 else 4 if a<4 else 3 if a<5 else 4 if a<8 else 3 if a<11 else 2;q=min(h,q+(1 if abs(x-(w-1)/2)<2 else 0))
        for y in range(q):im.putpixel((x,y),FL(tone(c,.78) if y==q-1 else lit(c,.28) if y==0 else c))
    m_=w//2
    for x,y in((m_-1,1),(m_,1)):im.putpixel((x,y),FL(tone(c,.5)))
    return im
def vend2(p='red'):
    t=TH[p];b,dk=t['b'],t['d'];m=M2();B=E_(b);CR=E_(CRM if p!='cream' else (252,246,230));S=Ch();D=E_(DK);W=E_((250,243,226));LB=E_(lit(b,.18));DB=E_(dk);W0,W1=-21,12;inn=E_((250,238,210))
    box(m,-24.6,0,-14.4,24.6,3,14.8,DB);box(m,-24.9,2.4,-14.7,24.9,3.2,15.1,S);box(m,-24,3,-14,24,13,14,B);box(m,-24,13,-14,24,64,-3,B);box(m,-24,61,-3,24,64,14,B);box(m,-24,13,-3,W0,61,14,B);box(m,W1,13,-3,24,61,14,B)
    box(m,-24.5,12.4,-14.4,24.5,13.4,14.5,S)
    YS=[15+r*11.6 for r in range(4)];bd=backdrop(33,48,[int(round(y-13)) for y in YS]);m.quad((W0,13,-2.9),(W1,13,-2.9),(W1,61,-2.9),(W0,61,-2.9),mat(WH,.3,0,.3,.97,texture(bd)),(0,1,1,1,1,0,0,0))
    for r,y in enumerate(YS):
        box(m,W0,y-1.2,-2.85,W1,y,9,W);box(m,W0,y+.8,9.2,W1,y+1.4,9.8,S);box(m,W0,y-1.2,9,W1,y+.2,9.8,W)
        for i in range(6):
            x=W0+5.5*(i+.5);k=[(0,1,3,7,2,5),(8,4,0,6,9,1),(2,5,7,3,6,0),(9,0,8,1,3,4)][r][i];drink3(m,k,x,y,4.6);dec(m,x-1.5,y-1,3,1,9.88,(255,246,222))
    with m.at(T(0,60.94,5)@rot(90,'x')):m.quad((W0+1,-1,0),(W1-1,-1,0),(W1-1,1,0),(W0+1,1,0),g_((255,238,190),1.2))
    m.quad((W0,13,12.4),(W1,13,12.4),(W1,61,12.4),(W0,61,12.4),GLASS)
    img(m,W0,55,33,6,13.4,arch(33,b))
    with m.at(T(0,0,14)):
        frame(m,W0-1,13.4,35,48.6,1,0,.8,CR)
        okt(m,14,16,9,44,1,0,.8,CR);frame(m,14.6,51,7.8,7,1,.8,1.8,Br());im=Image.new('RGBA',(12,10),FL((50,42,40)));dq=ImageDraw.Draw(im);A_=(255,214,110);dq.rectangle((3,4,5,8),fill=FL(A_));dq.rectangle((4,1,4,3),fill=FL(A_));dq.rectangle((3,6,5,6),fill=FL((50,42,40)))
        for i in range(3):dq.rectangle((8,2+i*3,9,3+i*3),fill=FL((150,214,130) if i<2 else (120,100,80)))
        img(m,15.6,52,5.8,5,.9,im,1.05)
        keypad(m,15.5,40.8,6,8,.7,keys_im(3,4,lambda r,c:(250,242,222) if (r,c)!=(3,2) else (104,172,104)))
        frame(m,14.8,30,7.4,6,1,.8,1.7,S);dec(m,15.8,31,5.4,4,.86,(40,32,32));dec(m,15.8,32.8,5.4,.8,.94,WARM,1.15)
        box(m,15,23,.8,18,28,1.4,Br());dec(m,16.1,24,.8,3,1.48,(60,40,30));box(m,19.2,23,.8,22.2,28,1.4,D);[dec(m,20.2,24+i*1.4,1,.8,1.48,(150,214,220),1.05) for i in range(3)]
        lines(m,15,17,7,5,.88,CRM);louvre(m,16,18,5,1,.94,CRM)
        frame(m,-21,4,27,8,1,0,1.7,S);dec(m,-20,5,25,6,.1,(36,28,28))
        with m.at(T(0,11,.7)@rot(-26,'x')@T(0,-11,0)):box(m,-19.6,5.8,0,4.6,11,.7,CR);dec(m,-12,6.8,9,.8,.78,(190,150,86))
        okt(m,12,4.6,11,6,1,0,.7,CR);dec(m,13.4,8,8.2,.9,.78,(60,48,44));box(m,16.4,7.2,.7,18.6,9,1.5,Br());dec(m,13.6,5.8,1,1,.78,(150,214,130),1.1)
    box(m,-24.5,63.6,-12.5,24.5,65,12.2,S);P_=crest_poly(47,10,8,6);bgc=(255,240,206) if p!='cream' else (250,214,190);cr=Image.new('RGBA',(188,40),FL(bgc));dd=ImageDraw.Draw(cr);R_=np.random.RandomState(5)
    for i in range(46):
        x_,y_=R_.randint(6,182),R_.randint(4,36);k=(lit((250,170,70),.45),lit((120,190,200),.35),(255,252,240))[i%3];dd.rectangle((x_,y_,x_+1,y_+1),fill=FL(k))
    crest(m,P_,65,-9,9.6,B,LB,cr,4)
    with m.at(T(0,0,9.6)):slice3(m,0,65.3,0,8,(252,158,46),(236,122,30),1.6);slice3(m,-14.4,65.3,0,5,(168,208,78),(104,164,54),1.1,6);slice3(m,14.4,65.3,0,5,(244,112,104),(240,150,70),1.1,6)
    for s in(-1,1):
        with m.at(side(24*s,s)):
            lines(m,-12,15,24,45,.07,b);louvre(m,-8,5,16,3,.07,b)
            # большая эмалевая картинка на боку
            ic=Image.new('RGBA',(18,28),(0,0,0,0));dd=ImageDraw.Draw(ic);dd.rounded_rectangle((0,0,17,27),5,fill=FL((222,176,86)));dd.rounded_rectangle((1,1,16,26),4,fill=FL((255,244,214)));R=lambda x0,y0,x1,y1,c:dd.rectangle((x0,y0,x1,y1),fill=FL(c));c=(214,54,48) if p!='red' else (246,150,40)
            dd.ellipse((3,7,14,18),fill=FL((255,222,150)));R(6,12,11,22,c);R(7,9,10,11,c);R(8,5,9,8,c);R(8,4,9,4,(222,176,86));R(6,15,11,18,(255,250,236));R(7,16,10,17,c);R(6,12,6,14,lit(c,.45));R(11,12,11,22,tone(c,.78));R(4,23,13,23,(222,196,150))
            img(m,-9,24,18,28,.14,ic)
    return m
# ---------------------------------------------------------------- банкомат, новая модель: две боковины и рисованная середина
_pn=[0]
def paint(m,p,im):
    """Плоскость с рисунком: p — низ-лево, низ-право, верх-право, верх-лево."""
    _pn[0]+=1;k=lm.mat(WH,.21,0,.3+_pn[0]*1e-6,0,texture(im));PAINT[k]=im.convert('RGBA');m.quad(*p,k,(0,1,1,1,1,0,0,0))
def ext(m,poly,x0,x1,mt):
    """Профиль [(z,y)], вытянутый вдоль X."""
    n=len(poly)
    for i in range(n):j=(i+1)%n;m.quad((x0,poly[i][1],poly[i][0]),(x0,poly[j][1],poly[j][0]),(x1,poly[j][1],poly[j][0]),(x1,poly[i][1],poly[i][0]),mt)
    for x in(x0,x1):
        for a,b,c in ears_(poly):m.tri(*[(x,poly[k][1],poly[k][0]) for k in(a,b,c)],mt)
def pearc(dp,x,y):
    K1=FL((178,112,30));dp.ellipse((x+7,y+12,x+18,y+21),fill=K1);dp.ellipse((x+9,y+7,x+16,y+15),fill=K1);dp.line((x+13,y+4,x+13,y+7),fill=FL((120,74,30)));dp.rectangle((x+14,y+4,x+17,y+5),fill=FL((112,150,60)));dp.point([(x+18,y+4),(x+15,y+3),(x+16,y+3)],fill=FL((150,186,80)));dp.rectangle((x+9,y+15,x+10,y+17),fill=FL((226,168,70)));dp.rectangle((x+10,y+10,x+11,y+12),fill=FL((226,168,70)))
class Pt:
    """Рисование на панели, 64 точки на блок."""
    def __init__(s,w,h,c,seed=1):
        s.c=c;s.im=Image.new('RGBA',(w,h),FL(c));s.d=ImageDraw.Draw(s.im);s.w,s.h=w,h
        for y in range(h):
            for x in range(w):k=1.03-.05*y/h+.010*pix.G2[(y+seed*9)%256,(x+seed*31)%256];s.im.putpixel((x,y),FL([v*k for v in c]))
    def R(s,x0,y0,x1,y1,c):s.d.rectangle((x0,y0,x1,y1),fill=FL(c))
    def edge(s,x0,y0,x1,y1,c,up=1):
        """Скос: светлый верх-лево, тёмный низ-право (up=0 — вдавлено)."""
        a,b=(lit(c,.5),tone(c,.66)) if up else (tone(c,.60),lit(c,.5));s.d.line((x0,y0,x1,y0),fill=FL(a));s.d.line((x0,y0,x0,y1),fill=FL(a));s.d.line((x0,y1,x1,y1),fill=FL(b));s.d.line((x1,y0,x1,y1),fill=FL(b))
    def plate(s,x0,y0,x1,y1,c,sh=1):
        if sh:s.R(x0+1,y1+1,x1+1,y1+1,tone(s.c,.74));s.R(x1+1,y0+1,x1+1,y1+1,tone(s.c,.82))
        for y in range(y0,y1+1):s.d.line((x0,y,x1,y),fill=FL(tone(c,1.06-.16*(y-y0)/max(1,y1-y0))))
        s.edge(x0,y0,x1,y1,c)
    def metal(s,x0,y0,x1,y1,c=CHR,sh=1):
        s.plate(x0,y0,x1,y1,c,sh);h=y1-y0
        if h>5:s.d.line((x0+1,y0+h//3,x1-1,y0+h//3),fill=FL(lit(c,.55)));s.d.line((x0+1,y0+h//2,x1-1,y0+h//2),fill=FL(tone(c,.86)))
    def groove(s,x0,y0,x1,y1):s.d.rectangle((x0,y0,x1,y1),outline=FL(tone(s.c,.80)));s.d.rectangle((x0+1,y0+1,x1+1,y1+1),outline=FL(lit(s.c,.6)));s.d.rectangle((x0,y0,x1,y1),outline=FL(tone(s.c,.80)))
AZ=[(-13,0),(9,0),(9,21),(14.5,23.2),(14.5,26.4),(5.2,32.6),(3.6,53),(-13,53)]           # боковина сбоку: (глубина, высота)
def atm3(p='mint',scr='card'):
    t=TH[p];b,ac=t['b'],t['a'];m=M2();B=E_(b);S=Ch();mid=(248,240,220) if p!='cream' else (150,196,170);X=13.5
    for x0,x1 in((-15,-X),(X,15)):ext(m,AZ,x0,x1,B)
    box(m,-15.4,0,-13.4,15.4,2.2,9.6,E_(t['d']))
    # низ: окошко для денег, щель для чека, дисковод
    q=Pt(54,38,mid);q.groove(2,2,50,34);q.metal(6,7,37,20,BRS);q.R(8,9,35,18,(38,30,30));q.R(8,9,35,9,(18,14,14));q.R(10,11,33,11,(255,214,130));q.R(10,12,33,12,(150,112,64));q.R(10,16,33,16,(74,60,56))
    q.metal(41,7,48,20,CHR);q.R(43,9,46,16,(38,30,30));q.plate(6,25,26,31,lit(mid,.35));q.R(8,28,24,28,(66,52,48));q.R(14,27,18,29,BRS);q.d.line((14,27,18,27),fill=FL(lit(BRS,.5)));q.R(8,30,9,30,(120,190,110))
    for i,c in enumerate(((112,176,104),(240,184,76),(208,80,66))):q.R(29+i*5,27,31+i*5,29,c);q.edge(29+i*5,27,31+i*5,29,c)
    paint(m,((-X,2.2,8),(X,2.2,8),(X,21.2,8),(-X,21.2,8)),q.im)
    m.quad((-X,21.2,8),(X,21.2,8),(X,23.2,13.6),(-X,23.2,13.6),E_(tone(mid,.9)));box(m,-X,23.2,12.4,X,26,13.8,S)
    # пульт: щель карты и клавиши
    L=math.hypot(13.8-4.4,31.9-26);q=Pt(54,22,mid,2);q.metal(3,4,27,17,CHR);q.R(5,8,25,10,(40,32,32));q.R(6,9,24,9,ac);q.R(13,14,16,14,(120,190,110))
    kc=lambda r,c:(252,246,230) if c<3 else ((206,74,62),(240,184,76),(104,172,104))[r];q.metal(31,1,49,19,CHR);q.im.alpha_composite(keys_im(4,4,kc,((3,3),)),(32,2))
    paint(m,((-X,26,13.8),(X,26,13.8),(X,31.9,4.4),(-X,31.9,4.4)),q.im)
    # экран
    q=Pt(54,42,mid,3);D=(46,38,36);q.d.rounded_rectangle((3,4,50,41),4,fill=FL(tone(mid,.72)));q.d.rounded_rectangle((3,3,50,40),4,fill=FL(lit(mid,.5)));q.d.rounded_rectangle((4,4,49,39),3,fill=FL(D));q.d.line((6,4,47,4),fill=FL((24,18,18)));q.d.line((7,39,46,39),fill=FL((92,78,72)))
    paint(m,((-X,31.9,4.4),(X,31.9,4.4),(X,53,2.8),(-X,53,2.8)),q.im)
    with m.at(T(0,31.9,4.4)@rot(-math.degrees(math.atan2(1.6,21.1)),'x')):img(m,-10.4,2.3,20.8,15.6,.12,crt(ac,scr),1.02)
    # резной край и верх с монетой
    sc=Image.new('RGBA',(60,5),(0,0,0,0));tb=lit(b,.10)
    for x in range(60):
        k=(0,1,2,2,1,0)[x%6];h_=3+k
        for y in range(h_):sc.putpixel((x,y),FL(lit(tb,.4) if y==0 else tone(tb,.76) if y==h_-1 else tb))
    box(m,-15,52.4,-9,15,54,5,S);img(m,-15,49.9,30,2.5,4.9,sc);bgc={'rose':(128,56,68),'sky':(48,80,126),'honey':(132,62,40)}.get(p,GRN2)
    P_=[(-14.5,0),(14.5,0),(14.5,3),(8,8),(-8,8),(-14.5,3)];cr=Image.new('RGBA',(58,16),FL(bgc))
    for yy in range(16):
        for xx in range(58):
            a_=math.degrees(math.atan2(15.5-yy,xx-28.5));cr.putpixel((xx,yy),FL(lit(bgc,.17) if int((a_+7.5)//15)%2 else bgc))
    for x_,y_ in((6,12),(12,9),(18,6),(39,6),(45,9),(51,12)):cr.putpixel((x_,y_),FL((255,226,140)));cr.putpixel((x_+1,y_),FL((255,226,140)))
    o=[(x,y+54) for x,y in P_];m.loft([(o,-8),(o,4)],B,B,E_(lit(b,.25)));a=Image.new('L',(58,16),0);ImageDraw.Draw(a).polygon([((x+14.5)*2,(8-y)*2) for x,y in P_],fill=255);mk=np.asarray(a)>0;er=nd.binary_erosion(mk);e2=nd.binary_erosion(mk,iterations=2);cq=np.asarray(cr).copy();cq[er&~e2]=[*FL(BRS)];cq[~er]=0;img(m,-14.5,54,29,8,4.1,Image.fromarray(cq,'RGBA'))
    with m.at(T(0,57.9,4)):
        cn=octa(-3.6,-3.6,7.2,7.2,2.1);m.loft([(cn,0),(cn,1.2)],Br(),None,Br());pi=Image.new('RGBA',(26,26),(0,0,0,0));dp=ImageDraw.Draw(pi);dp.polygon([(8,1),(17,1),(24,8),(24,17),(17,24),(8,24),(1,17),(1,8)],fill=FL((246,202,96)),outline=FL((206,150,54)));dp.line((8,1,17,1),fill=FL((255,240,180)));dp.line((1,8,1,17),fill=FL((255,232,160)));dp.line((1,8,8,1),fill=FL((255,240,180)))
        pearc(dp,0,0);img(m,-3.5,-3.5,7,7,1.3,pi)
    # лоток и чек
    box(m,-10.4,10.4,8,6.4,11.6,11.4,Br())
    PA=K_((250,244,228),'p')
    for (y0,z0),(y1,z1) in zip(((16.4,8.1),(13.4,9.8),(9.2,10)),((13.4,9.8),(9.2,10),(7.6,11.4))):
        m.quad((8.2,y1,z1),(10,y1,z1),(10,y0,z0),(8.2,y0,z0),PA)
    # рисунок на боковинах: линия вдоль края, решётка, монетка
    W_=56;H_=106;a=Image.new('L',(W_,H_),0);ImageDraw.Draw(a).polygon([((z+13)*2,(53-y)*2) for z,y in AZ],fill=255);mk=np.asarray(a)>0
    e1=nd.binary_erosion(mk,iterations=5,border_value=0);e2=nd.binary_erosion(e1);e3=nd.binary_erosion(e2);im=np.zeros((H_,W_,4),np.uint8);im[e1&~e2]=[*FL(tone(b,.72))];im[e2&~e3]=[*FL(lit(b,.5))];si=Image.fromarray(im,'RGBA');ds=ImageDraw.Draw(si)
    for i in range(5):ds.line((14,82+i*3,34,82+i*3),fill=FL(tone(b,.58)));ds.line((14,83+i*3,34,83+i*3),fill=FL(lit(b,.35)))
    ds.ellipse((7,13,30,36),fill=FL((206,150,54)));ds.ellipse((8,14,29,35),fill=FL((246,202,96)));ds.arc((9,15,28,34),130,280,fill=FL((255,240,180)));pearc(ds,6,12)
    for s_ in(-1,1):
        x=15.06*s_;m.quad(*(((x,0,-13),(x,0,15),(x,53,15),(x,53,-13)) if s_<0 else ((x,0,15),(x,0,-13),(x,53,-13),(x,53,15))),mat(WH,.3,0,.3,0,texture(si if s_<0 else si.transpose(0))),(0,1,1,1,1,0,0,0))
    # задняя стенка
    q=Pt(54,106,mid,4);q.groove(3,4,49,100);q.d.rectangle((12,60,41,86),fill=FL(tone(mid,.93)))
    for i in range(8):q.R(14,63+i*3,39,63+i*3,tone(mid,.6));q.R(14,64+i*3,39,64+i*3,lit(mid,.4))
    paint(m,((X,0,-12.6),(-X,0,-12.6),(-X,53,-12.6),(X,53,-12.6)),q.im);m.quad((-X,53,2.8),(X,53,2.8),(X,53,-12.6),(-X,53,-12.6),B)
    return m
# ---------------------------------------------------------------- тумба для сцены: белая крашеная
def dresser():
    m=M2();c=(250,245,234);W=E_(c);K=Br()
    box(m,-24,0,-12,24,2.4,11,E_((206,198,182)));box(m,-23,2.4,-11,23,26,10,W);box(m,-25,26,-13,25,28,12,E_((150,206,192)))
    with m.at(T(0,0,10)):
        for x in(-22,-7,8):
            box(m,x,18.6,0,x+14,25,.7,W);octkey(m,x+7,21.8,(238,196,104),.7,1,1.1);box(m,x,4,0,x+14,17.6,.7,W);lines(m,x+2,6,10,10,.78,c,.6,.84)
    return m
