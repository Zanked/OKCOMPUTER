"""Автомат с напитками полегче: рисованный перёд с вырезанным окном, объём только там, где его видно."""
import shop
from shop import *
ic_=[None]
def bottle_im(c,l,side=0):
    """Плечи и горлышко с крышкой одной картинкой (низ шире верха)."""
    w,h=(7 if not side else 6),9;im=Image.new('RGBA',(w,h));c=lit(c,.08)
    for y in range(h):
        for x in range(w):
            q=(214,166,72) if y<2 else tone(c,.62) if y==2 else c;k=(1.12,1.05,1.02,1,.98,.92,.84)[x]*(1.12 if y==0 else 1)
            im.putpixel((x,y),FL([min(255,v*k) for v in q]))
    return im
def drink4(m,k,x,y,z):
    c,t,l=DR2[k%len(DR2)];w,h,d=dict(c=(3.5,6.5,3),b=(3.5,5,3),j=(4,6,3))[t];w/=2;d/=2;UV=(0,1,1,1,1,0,0,0);tx=lambda i:mat(WH,.3,0,.3,0,texture(i))
    with m.at(T(x,y,z)):
        F=tx(d_im(c,t,l));G=tx(d_im(tone(c,.86),t,tone(l,.86),1))
        m.quad((-w,0,d),(w,0,d),(w,h,d),(-w,h,d),F,UV);m.quad((w,0,d),(w,0,-d),(w,h,-d),(w,h,d),G,UV);m.quad((-w,0,-d),(-w,0,d),(-w,h,d),(-w,h,-d),G,UV)
        if t!='b':m.quad((-w,h,d),(w,h,d),(w,h,-d),(-w,h,-d),Ch() if t=='c' else E_(l))
        else:
            a,H=.85,h+3.7;F=tx(bottle_im(c,l));G=tx(bottle_im(tone(c,.86),l,1))
            m.quad((-w,h,d),(w,h,d),(a,H,a),(-a,H,a),F,UV);m.quad((w,h,d),(w,h,-d),(a,H,-a),(a,H,a),G,UV);m.quad((-w,h,-d),(-w,h,d),(-a,H,a),(-a,H,-a),G,UV);m.quad((-a,H,a),(a,H,a),(a,H,-a),(-a,H,-a),Br())
def flat_im(k):
    """Напиток целиком одной картинкой, 64 точки на блок."""
    c,t,l=DR2[k%len(DR2)];f=d_im(c,t,l);w,h=f.size;im=Image.new('RGBA',(w,18),(0,0,0,0));im.alpha_composite(f,(0,18-h))
    if t=='b':
        for i,(a,q) in enumerate(((2,(214,166,72)),(2,(190,142,56)),(2,tone(c,.7)),(2,c),(2,c),(1,c),(0,c))):
            for x in range(a,w-a):im.putpixel((x,18-h-7+i),FL([min(255,v*(1.14 if x==a else .84 if x==w-a-1 else 1.02)) for v in q]))
    elif t=='j':
        for x in range(1,w-1):im.putpixel((x,18-h-1),FL(lit(l,.4)))
    return im
def flat4(m,k,x,y,z):im=flat_im(k);img(m,x-im.width/4,y,im.width/2,9,z,im)
def vend3(p='red',flat=False):
    t=TH[p];b,dk=t['b'],t['d'];m=M2();B=E_(b);crm=CRM if p!='cream' else (252,246,230);CR=E_(crm);S=Ch();W0,W1=-21,12;Y0,Y1=13,61;ZB=-2.9;K=(46,38,36)
    # корпус: цоколь, хромированный верх, рисованные бока и спина
    box(m,-24.6,0,-14.4,24.6,3,14.8,E_(dk))
    ic=Image.new('RGBA',(18,28),(0,0,0,0));dd=ImageDraw.Draw(ic);dd.rounded_rectangle((0,0,17,27),5,fill=FL((222,176,86)));dd.rounded_rectangle((1,1,16,26),4,fill=FL((255,244,214)));R=lambda x0,y0,x1,y1,c:dd.rectangle((x0,y0,x1,y1),fill=FL(c));c=(214,54,48) if p!='red' else (246,150,40)
    dd.ellipse((3,7,14,18),fill=FL((255,222,150)));R(6,12,11,22,c);R(7,9,10,11,c);R(8,5,9,8,c);R(8,4,9,4,(222,176,86));R(6,15,11,18,(255,250,236));R(7,16,10,17,c);R(6,12,6,14,lit(c,.45));R(11,12,11,22,tone(c,.78));R(4,23,13,23,(222,196,150))
    def side():
        q=Pt(56,122,b,5);q.R(0,102,55,103,CHR);q.d.line((0,102,55,102),fill=FL(lit(CHR,.6)));q.d.line((0,104,55,104),fill=FL(tone(b,.66)));q.groove(4,5,50,96);q.im.alpha_composite(ic.resize((36,56),0),(10,22))
        for i in range(4):q.R(14,107+i*3,41,107+i*3,tone(b,.55));q.R(14,108+i*3,41,108+i*3,lit(b,.35))
        return q.im
    paint(m,((24,3,14),(24,3,-14),(24,64,-14),(24,64,14)),side());paint(m,((-24,3,-14),(-24,3,14),(-24,64,14),(-24,64,-14)),side())
    q=Pt(96,122,b,6);q.groove(5,5,90,96)
    for i in range(8):q.R(28,100+i*2,67,100+i*2,tone(b,.6))
    paint(m,((24,3,-14),(-24,3,-14),(-24,64,-14),(24,64,-14)),q.im)
    # перёд: одна картинка с вырезанным окном, сверху фигурный край
    q=Pt(96,122,b,7);X=lambda x:int(round((x+24)*2));Y=lambda y:int(round((64-y)*2));x0,x1,y0,y1=X(W0),X(W1)-1,Y(Y1),Y(Y0)-1
    q.R(x0-4,y1+5,x1+4,y1+5,tone(b,.7));q.R(x0-3,y0-3,x1+3,y1+3,crm);q.edge(x0-3,y0-3,x1+3,y1+3,crm);q.d.rectangle((x0-1,y0-1,x1+1,y1+1),outline=FL(tone(crm,.72)));q.d.rectangle((x0,y0,x1,y1),fill=(0,0,0,0))
    for x in range(x0,x1+1):
        a=(x-x0)%11;h_=(3,5,6,6,6,6,6,6,6,5,3)[a]
        for y in range(h_):q.im.putpixel((x,y0+y),FL(tone(b,.62) if y==h_-1 else lit(b,.42) if y==0 else tone(b,.86) if a in(0,10) else lit(b,.12)))
    ty=Y(12.2)+4;q.metal(6,ty,61,ty+15,CHR);q.R(8,ty+2,59,ty+13,(36,28,28))
    q.plate(68,ty,91,ty+15,crm);q.R(71,ty+4,87,ty+5,K);q.plate(77,ty+3,82,ty+7,BRS,0);q.R(71,ty+10,73,ty+11,(120,190,110));q.R(75,ty+10,87,ty+10,tone(crm,.72))
    paint(m,((-24,3,14),(24,3,14),(24,64,14),(-24,64,14)),q.im)
    # витрина: стенки, рисованный задний ряд, полки
    IN=E_(lit(b,.12));m.quad((W0,Y0,14),(W0,Y0,ZB),(W0,Y1,ZB),(W0,Y1,14),IN);m.quad((W1,Y0,ZB),(W1,Y0,14),(W1,Y1,14),(W1,Y1,ZB),IN);m.quad((W0,Y0,14),(W1,Y0,14),(W1,Y0,ZB),(W0,Y0,ZB),E_((250,243,226)));m.quad((W0,Y1,ZB),(W1,Y1,ZB),(W1,Y1,14),(W0,Y1,14),IN)
    YS=[15+r*11.6 for r in range(4)];bd=backdrop(33,48,[int(round(y-13)) for y in YS]);m.quad((W0,13,ZB),(W1,13,ZB),(W1,61,ZB),(W0,61,ZB),mat(WH,.3,0,.3,.97,texture(bd)),(0,1,1,1,1,0,0,0))
    fr=Image.new('RGBA',(66,4),FL((250,243,226)));df=ImageDraw.Draw(fr);df.line((0,0,65,0),fill=FL((206,204,198)));df.line((0,3,65,3),fill=FL((196,184,160)))
    for i in range(6):df.rectangle((3+i*11,1,8+i*11,2),fill=FL((232,196,112)))
    W=E_((250,243,226))
    for r,y in enumerate(YS):
        m.quad((W0,y,9.6),(W1,y,9.6),(W1,y,ZB),(W0,y,ZB),W);img(m,W0,y-1.6,33,2,9.6,fr);m.quad((W0,y-1.6,ZB),(W1,y-1.6,ZB),(W1,y-1.6,9.6),(W0,y-1.6,9.6),W)
        for i in range(6):
            x=W0+5.5*(i+.5);k=[(0,1,3,7,2,5),(8,4,0,6,9,1),(2,5,7,3,6,0),(9,0,8,1,3,4)][r][i]
            if flat:flat4(m,k,x,y,(6.2,7.4)[i%2])
            else:drink4(m,k,x,y,6.2)
    m.quad((W0,13,12.4),(W1,13,12.4),(W1,61,12.4),(W0,61,12.4),GLASS)
    # панель справа: одна дощечка, всё остальное нарисовано
    q=Pt(18,88,crm,8);q.edge(0,0,17,87,crm);q.metal(1,4,15,18,BRS,1);q.R(3,6,13,16,(50,42,40));A_=(255,214,110);q.R(5,10,8,14,A_);q.R(6,7,7,9,A_)
    for i in range(3):q.R(10,8+i*3,11,9+i*3,(150,214,130) if i<2 else (120,100,80))
    q.metal(1,24,16,43,CHR,0);q.im.alpha_composite(keys_im(3,4,lambda r,c:(250,242,222) if (r,c)!=(3,2) else (104,172,104)),(2,25))
    q.metal(2,49,15,59,CHR);q.R(4,51,13,57,K);q.R(4,53,13,53,WARM);q.plate(2,64,7,73,BRS);q.R(4,66,5,71,(60,40,30));q.plate(10,64,15,73,(48,40,38));[q.R(12,66+i*2,13,66+i*2,(150,214,220)) for i in range(3)]
    q.groove(2,78,14,84);q.R(4,81,12,81,tone(crm,.6))
    a0,a1,z=14.4,23.4,15;paint(m,((a0,16,z),(a1,16,z),(a1,60,z),(a0,60,z)),q.im)
    for u in((((a0,16,14),(a0,16,z),(a0,60,z),(a0,60,14))),((a1,16,z),(a1,16,14),(a1,60,14),(a1,60,z)),((a0,60,z),(a1,60,z),(a1,60,14),(a0,60,14)),((a0,16,14),(a1,16,14),(a1,16,z),(a0,16,z))):m.quad(*u,CR)
    # дверца лотка
    q=Pt(48,10,crm,9);q.edge(0,0,47,9,crm);q.R(15,6,32,7,BRS);q.d.line((15,6,32,6),fill=FL(lit(BRS,.5)));yt=64-(ty+2)/2-.2;yb,zt,zf=yt-4.9,14.1,15.9
    paint(m,((-19.5,yb,zf),(4.5,yb,zf),(4.5,yt,zt),(-19.5,yt,zt)),q.im)
    for x in(-19.5,4.5):m.tri((x,yb,zt),(x,yb,zf),(x,yt,zt),CR)
    # верх с дольками
    box(m,-24.5,63.6,-12.5,24.5,65,14.6,S);P_=crest_poly(47,10,8,6);bgc=(255,240,206) if p!='cream' else (250,214,190);cr=Image.new('RGBA',(188,40),FL(bgc));dd=ImageDraw.Draw(cr);R_=np.random.RandomState(5)
    for i in range(46):
        x_,y_=R_.randint(6,182),R_.randint(4,36);k=(lit((250,170,70),.45),lit((120,190,200),.35),(255,252,240))[i%3];dd.rectangle((x_,y_,x_+1,y_+1),fill=FL(k))
    crest(m,P_,65,-9,9.6,B,E_(lit(b,.18)),cr,4)
    with m.at(T(0,0,9.6)):slice3(m,0,65.3,0,8,(252,158,46),(236,122,30),1.6,6);slice3(m,-14.4,65.3,0,5,(168,208,78),(104,164,54),1.1,4);slice3(m,14.4,65.3,0,5,(244,112,104),(240,150,70),1.1,4)
    return m
