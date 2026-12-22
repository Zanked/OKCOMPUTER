"""Фоны трёх игр (480x306) и вещи: спящий кот, какао, печенье."""
from cats2d import *
W_,H_=480,306
def _setup():SC.H=H_;SC.W=W_
def space():
    _setup();R=random.Random(4);W,H=W_,H_;im=Image.new('RGBA',(W,H));p=im.load()
    PX.bands(p,0,W,0,264,[hx(c) for c in('17123E','221A58','35267A','55389E','8450B8','C06CBC','F092B4','FFC2A6','FFE2B4')])
    for _ in range(210):
        x,y=R.randrange(W),int(R.random()**1.3*160);p[x,y]=hx(R.choice(('FFFFFF','C9C4FF','FFE9B0','A498E8')))
        if R.random()<.09 and 1<x<W-2 and 1<y:
            for d in((1,0),(-1,0),(0,1),(0,-1)):p[x+d[0],y+d[1]]=hx('A498E8')
    def planet(cx,cy,r,cs,ring=None):
        for y in range(int(cy-r),int(cy+r)+1):
            for x in range(int(cx-r),int(cx+r)+1):
                if ((x-cx)**2+(y-cy)**2)**.5<=r and 0<=x<W and 0<=y<H:
                    l=((x-cx)*.6+(y-cy)*.8)/r;q=(y-cy)+.35*(x-cx);c=hx(cs[0] if int((q+100)//(r*.38))%2 else cs[1]);p[x,y]=pmix(c,(255,255,255,255),.28) if l<-.55 else pmix(c,hx('2A1A5C'),.38) if l>.45 else c
        if ring:
            for t in range(3600):
                a=t/10*math.pi/180;xx=cx+r*1.75*math.cos(a);yy=cy+r*.42*math.sin(a)-(xx-cx)*.28;xx,yy=int(round(xx)),int(round(yy))
                if math.sin(a)<0 and (xx-cx)**2+(yy-cy)**2<r*r:continue
                for q in range(3):
                    if 0<=xx<W and 0<=yy+q<H:p[xx,yy+q]=hx(ring[q])
    planet(437,200,15,('F6A05C','FFC27D'),('FFF0C8','E8B0D0','B888D0'));planet(56,186,11,('5AC8D8','7CE0E4'));planet(150,60,8,('E889B8','F8B0D0'))
    PX.disc(p,276,34,8,8,hx('FFF3C4'),W,H);PX.disc(p,273,31,6,6,hx('FFFBE4'),W,H);PX.disc(p,279,36,2,2,hx('E8D8A0'),W,H)
    for a in((-14,222,78),(66,240,60),(376,232,52),(436,216,84),(170,236,60),(260,244,70)):SC.cloud(p,*a,hx('FFF0F0'),hx('F6BCCC'))
    SC.ridge(p,250,[(8,60,1.2),(4,22,0)],hx('9C74C0'),y1=H,top=hx('B890D4'));line=SC.ridge(p,266,[(7,78,.4),(3,28,2)],hx('5FA878'),y1=H,top=hx('86CC90'),rows=2);SC.ridge(p,286,[(4,90,2.0),(2,31,0)],hx('7CC75C'),y1=H,top=hx('B2EE7C'),rows=2)
    for x,r in((116,9),(352,10),(470,12),(6,12),(214,10),(262,8)):y=line[x];SC.rect(p,x-1,y-8,3,9,hx('7B4F33'));SC.puff(p,x,y-9-r*.6,r,[hx('3F8F47'),hx('55AD52'),hx('7ACB62')],R)
    for _ in range(70):x,y=R.randrange(3,W-3),R.randrange(292,303);c=hx(R.choice(('FFFFFF','FF9EC4','FFE05C','C9A0FF')));SC.rect(p,x-1,y,3,1,c);SC.rect(p,x,y-1,1,3,c);p[x,y]=hx('FFC23C')
    return im
def shop():
    _setup();R=random.Random(9);W,H=W_,H_;im=Image.new('RGBA',(W,H));p=im.load();D=ImageDraw.Draw(im)
    def r_(x,y,w,h,c):D.rectangle((x,y,x+w-1,y+h-1),fill=hx(c) if isinstance(c,str) else c)
    for x in range(0,W,20):r_(x,0,10,H,'FFE3E8');r_(x+10,0,10,H,'FFD3DE');r_(x+10,0,1,H,'FFF3F4')
    for x in range(5,W,20):
        for y in range(34,230,26):q=y+((x//20)%2)*13;r_(x-1,q,3,1,'FFC0D2');r_(x,q-1,1,3,'FFC0D2')
    def jar(x,y,w,h,cs,lid='F2688E'):
        r_(x,y,w,h,'E8F6FC');r_(x+1,y+1,w-2,h-2,'F6FCFF')
        for yy in range(y+5,y+h-2,4):
            for xx in range(x+2,x+w-3,4):c=R.choice(cs);r_(xx,yy,4,4,c);r_(xx,yy,2,1,PX.light(hx(c),.5));r_(xx+3,yy+3,1,1,PX.dark(hx(c),.25))
        r_(x-1,y-4,w+2,5,lid);r_(x-1,y-4,w+2,1,PX.light(hx(lid),.5));r_(x+2,y+3,1,h-6,'FFFFFF');r_(x,y+h,w,1,'B8D0DC')
    def shelf(x,y,w):r_(x,y,w,5,'D89A64');r_(x,y,w,1,'F4C492');r_(x,y+5,w,2,'A86E44');[r_(q,y+7,3,7,'A86E44') for q in(x+8,x+w-11)]
    def cakes(x,y,c,c2,w=26):
        r_(x-3,y+18,w+6,2,'FFFFFF');r_(x+w//2-2,y+20,4,3,'E4D8E8');r_(x,y+6,w,12,c);r_(x,y+11,w,2,c2);r_(x-1,y+4,w+2,4,'FFFFFF');[r_(x+q,y+8,2,1+(q//4)%3,'FFFFFF') for q in range(0,w,4)];[r_(x+q,y,4,4,'F2455A') for q in range(2,w-3,7)]
    shelf(0,86,142);shelf(170,86,150);shelf(370,86,110);shelf(370,150,110)
    jar(6,58,20,28,('FF6E8C','FFC23A','7CC4F2'));jar(32,64,17,22,('8CE0B4','FFFFFF'),'5AB894');jar(55,56,20,30,('C08CF0','FF9CC8'),'8A5CD0');cakes(84,63,'F6C98C','FF8AC0')
    jar(176,58,20,28,('FFD23F','FF9A3C'),'F2A03C');cakes(206,63,'9A6248','FFF0DC');jar(244,60,18,26,('5AB4F2','FFFFFF'),'3E82CC');cakes(274,63,'F6C98C','8CE0B4')
    jar(380,60,19,26,('F2455A','FFFFFF'));jar(406,54,20,32,('FFD23F','FF9A3C','8CE07A'),'F2A03C');jar(432,62,18,24,('5AB4F2','FFFFFF'),'3E82CC');cakes(380,127,'9A6248','FFF0DC',24);jar(418,124,18,26,('FF8CC0','FFFFFF'));r_(446,136,12,14,'8CD0B0');r_(446,136,12,2,'C4F0DC');SC.puff(p,452,131,8,[hx('3F8F47'),hx('55AD52'),hx('7ACB62')],R)
    r_(0,236,W,70,'F6A9BE');r_(0,230,W,8,'FFF6EE');r_(0,238,W,3,'E0869F');r_(0,230,W,1,'FFFFFF')
    for x in range(0,W,40):r_(x+4,248,32,52,'FBC3D2');r_(x+4,248,32,1,'FFE4EA');r_(x+4,299,32,1,'E0869F');r_(x+35,248,1,52,'E0869F')
    return im
def felt(a,b):
    im=Image.new('RGBA',(W_,H_));p=im.load();A,B=hx(a),hx(b)
    for y in range(H_):
        for x in range(W_):
            d=((x-210)/330)**2+((y-140)/230)**2;t=min(1,max(0,(d-.25)/1.0));q=round(t*6)/6 if (x+y)%2 else round(t*6+.25)/6;p[x,y]=pmix(A,B,min(1,q))
    for y in range(20,H_,26):
        for x in range(6+((y//26)%2)*18,W_,36):
            for a_,b_,w,h in((0,3,2,3),(3,0,2,3),(7,0,2,3),(10,3,2,3),(3,7,6,3),(4,6,4,1)):
                for i in range(w):
                    for j in range(h):
                        if x+a_+i<W_ and y+b_+j<H_:q=(x+a_+i,y+b_+j);p[q]=pmix(p[q],(255,255,255,255),.07)
    return im
def scenes():return dict(space=space(),shop=shop(),felt0=felt('349A70','175A48'),felt1=felt('3A7CC0','1C4480'),felt2=felt('9C4A7C','5A2450'),felt3=felt('5A4A9C','2E2460'))
def props():
    out={};co='grey';im=Image.new('RGBA',(124,64),(0,0,0,0));q=ImageDraw.Draw(im);A,L,D,B,S=[hx(c) for c in PAL[co]];q.ellipse((22,8,114,60),fill=A);m=im.copy();mp,ip=m.load(),im.load()
    for yy in range(64):
        for xx in range(124):
            if mp[xx,yy][3]:
                v=((xx-68)/46*.45+(yy-34)/26*.9)
                if v<-.55:ip[xx,yy]=L
                elif v>.60:ip[xx,yy]=D
                a=xx-68;r=yy-8
                for c0 in(-14,2,18,34):
                    if abs(a-c0-(r*.25))<2.4 and 0<=r<20-abs(c0-6)*.12:ip[xx,yy]=S
    im=outline(im,'2A1F48');t_=Image.new('RGBA',im.size,(0,0,0,0));tq=ImageDraw.Draw(t_)
    for k in range(60):a=.10+k/59*1.72;X_,Y_=68+44*math.cos(a),36+22*math.sin(a);tq.ellipse((X_-5,Y_-5,X_+5,Y_+5),fill=S if (k//8)%2 else A if k<50 else B)
    im.alpha_composite(outline(t_,'2A1F48').crop((1,1,im.width+1,im.height+1)));h,cx,cy=khead(co,17,13,look='sleep');im.alpha_composite(h,(32-cx,42-cy));q=ImageDraw.Draw(im)
    for px_ in(42,54):q.ellipse((px_,50,px_+12,58),fill=hx('2A1F48'));q.ellipse((px_+1,51,px_+11,57),fill=B)
    out['sleeper']=im
    im=Image.new('RGBA',(40,44),(0,0,0,0));q=ImageDraw.Draw(im);q.ellipse((0,28,38,42),fill=hx('F4EAF2'));q.ellipse((3,29,35,39),fill=hx('FFFFFF'));q.ellipse((26,14,38,28),fill=hx('E0304E'));q.ellipse((29,17,35,25),fill=(0,0,0,0));q.rectangle((7,10,29,28),fill=hx('F2566E'));q.ellipse((7,22,29,34),fill=hx('F2566E'));q.rectangle((24,11,29,29),fill=hx('C83A56'));q.ellipse((7,5,29,15),fill=hx('FFB4C0'));q.ellipse((9,6,27,14),fill=hx('8A5236'));q.ellipse((13,7,20,11),fill=hx('FFF6EE'));q.ellipse((18,9,24,12),fill=hx('FFE6DC'))
    for a,b in((12,20),(16,18),(20,20)):q.rectangle((a,b,a+1,b+2),fill=hx('FFFFFF'))
    q.rectangle((14,23,19,26),fill=hx('FFFFFF'));out['cocoa']=outline(im,'4A2034')
    im=Image.new('RGBA',(24,16),(0,0,0,0));q=ImageDraw.Draw(im);q.polygon([(14,8),(23,1),(23,15)],fill=hx('E8B06A'));q.ellipse((0,1,18,14),fill=hx('E8B06A'));q.ellipse((2,2,14,8),fill=hx('F6CC90'));q.rectangle((4,6,5,7),fill=hx('6A3A20'));[q.point(a,fill=hx('B87838')) for a in((9,5),(12,9),(8,10),(14,6))];out['cookie']=outline(im,'6A3A20')
    im=Image.new('RGBA',(94,24))
    for j in range(24):
        for i in range(94):
            q=(i*3+j*17+int(6*math.sin(i/94*2*math.pi*3+j)))%47;im.putpixel((i,j),hx('A8623E' if q>8 else '9A5636') if j%6 else hx('8E4E32'))
    d=ImageDraw.Draw(im);d.line((0,0,93,0),fill=hx('D08A5C'));d.line((0,22,93,22),fill=hx('7A4028'));d.line((0,23,93,23),fill=hx('5A2E20'));out['wood']=im
    im=Image.new('RGBA',(48,26),(0,0,0,0));d=ImageDraw.Draw(im)                # козырёк лавки
    for i,(c,e) in enumerate((('F2566E','C23A56'),('FFFFFF','E0C8D4'))):x=i*24;d.rectangle((x,0,x+23,14),fill=hx(c));d.pieslice((x,2,x+23,25),0,180,fill=hx(c));d.arc((x,2,x+23,25),0,180,fill=hx(e))
    d.line((0,0,47,0),fill=hx('FFB0BE'));out['awning']=im
    return out
