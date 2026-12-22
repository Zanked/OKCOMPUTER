"""Сладости, рыбки, торт — клетки «Сладкого ряда»."""
from cats2d import *
def spr(fn,n=26,ink=None):
    im=Image.new('RGBA',(n,n),(0,0,0,0));p=im.load()
    for y in range(n):
        for x in range(n):
            c=fn(x+.5-n/2,y+.5-n/2)
            if c is not None:p[x,y]=hx(c) if isinstance(c,str) else c
    return im
def fin(im,ink):return outline(im,ink)
def strawberry():
    def f(x,y):
        yy=(y+7)/17.5
        if 0<=yy<=1:
            w=10.6*(1-yy**2.1)**.62*(min(1,.80+yy*1.4) if yy<.15 else 1)
            if abs(x)<=w:l=x*.6+y*.8;return 'FF8A92' if l<-6.8 and abs(x)<w-1 else 'C42C48' if l>5.8 else 'F2455A'
    im=spr(f);p=im.load()
    for x,y in((8,10),(13,9),(18,11),(10,14),(15,14),(19,15),(12,18),(16,19),(13,22),(6,12)):
        if p[x,y][3]:p[x,y]=hx('FFE08A');p[x,y+1]=hx('B02840') if p[x,y+1][3] else p[x,y+1]
    g=Image.new('RGBA',im.size,(0,0,0,0));d=ImageDraw.Draw(g)
    for a,b in((-9,1),(-5,4),(0,5),(5,4),(9,1)):d.polygon([(13-2,4),(13+2,4),(13+a,5+b)],fill=hx('4FB24E'))
    d.rectangle((5,4,20,5),fill=hx('6FD068'));d.rectangle((12,0,13,4),fill=hx('3E9444'));im.alpha_composite(outline(g,'2A5A34').crop((1,1,27,27)));return fin(im,'7A1830')
def donut():
    R_=random.Random(4);sp=[(R_.uniform(0,6.28),R_.uniform(5.6,9.2),R_.choice(('FFFFFF','FFE05C','7CE0FF','9CF0A0')),R_.random()<.5) for _ in range(13)]
    def f(x,y):
        r=math.hypot(x,y);a=math.atan2(y,x)
        if 3.4<=r<=12.2:
            if r<=10.6+.9*math.sin(a*6+.6) and r>=4.3:l=x*.6+y*.8;return 'FFC2E0' if l<-6.2 and r<10 and r>6.5 else 'E8609E' if l>7.2 else 'FF8CC0'
            return 'D08A42' if y>4 else 'F0B468'
    im=spr(f);p=im.load()
    for a,r,c,h in sp:
        x,y=int(13+r*math.cos(a)),int(13+r*math.sin(a));p[x,y]=hx(c);q=(x+1,y) if h else (x,y+1);p[q]=hx(c)
    return fin(im,'7A2C50')
def cookie():
    def f(x,y):
        y+=.9;a=math.atan2(x,-y);r=math.hypot(x,y);k=abs(((a/(2*math.pi)*5+.5)%1)-.5)*2;R0=12.6-5.0*k**1.15
        if r<=R0:
            if r<=R0-2.6:return 'FFF2B8' if x*.6+y*.8<-3.5 else 'FFDC6A'
            return 'D8922A' if x*.6+y*.8>4.5 else 'F2B03C'
    im=spr(f);p=im.load()
    for x,y in((10,12),(10,13),(15,12),(15,13)):p[x,y]=hx('5A3418')
    for x,y in((11,15),(12,16),(13,16),(14,15)):p[x,y]=hx('5A3418')
    p[8,15]=p[17,15]=hx('FF9A8A');return fin(im,'7A4A18')
def macaronp():
    def f(x,y):
        ax=abs(x)
        if -9.5<=y<=-1.5 and (ax/12)**2.4+((-1.5-y)/8.2)**2.2<=1:return 'D4FBE0' if x*.5+y<-7.6 and ax<9.5 else '4CBE92' if y>-3 else '86E6B8'
        if -1.5<y<=1.7 and ax<=10.6:return 'FFFFFF' if int(x+20)%4<3 and y<1 else 'F0DCEC'
        if 1.7<y<=9.5 and (ax/12)**2.4+((y-1.7)/7.9)**2.2<=1:return '3CA680' if y>6.6 or x>8 else 'A8F2CC' if y<3 else '6FD8A6'
    return fin(spr(f),'1C5A4A')
def lolly():
    def f(x,y):
        r=math.hypot(x,y)
        if r<=11.8:
            q=(math.atan2(y,x)/(2*math.pi)*4+r/8.5)%1;l=x*.6+y*.8
            c='FFFFFF' if q<.42 else '4E9CF2'
            if l>6.5:c='C4D4F0' if q<.42 else '2E70CC'
            elif l<-7.5 and q>=.42:c='8CC4FF'
            return c
    return fin(spr(f),'1C3A7A')
def choc_():
    im=Image.new('RGBA',(26,26),(0,0,0,0));d=ImageDraw.Draw(im);d.rounded_rectangle((2,2,23,23),3,fill=hx('7C4C38'));d.rounded_rectangle((2,2,23,21),3,fill=hx('9A6248'))
    for a in(0,1):
        for b in(0,1):x,y=4+a*10,4+b*9;d.rectangle((x,y,x+8,y+7),fill=hx('B47A5A'));d.rectangle((x,y,x+8,y),fill=hx('DCA684'));d.rectangle((x,y,x,y+7),fill=hx('CC9470'));d.rectangle((x,y+7,x+8,y+7),fill=hx('74442F'));d.rectangle((x+8,y,x+8,y+7),fill=hx('86543C'));[d.rectangle((x+q,y+2+(1 if q!=4 else 0),x+q+(0),y+2+(1 if q!=4 else 0)),fill=hx('74442F')) for q in(2,4,6)];d.rectangle((x+3,y+4,x+5,y+5),fill=hx('74442F'))
    return fin(im,'3A1E14')
SW=dict(s=strawberry(),d=donut(),c=cookie(),m=macaronp(),l=lolly(),h=choc_())
def cakebomb():
    im=Image.new('RGBA',(26,26),(0,0,0,0));d=ImageDraw.Draw(im);d.ellipse((2,17,23,24),fill=hx('C86A8C'));d.rectangle((2,11,23,20),fill=hx('F6C98C'));d.rectangle((2,15,23,16),fill=hx('FF6E8C'));d.ellipse((2,7,23,15),fill=hx('FFF3F6'));[d.rectangle((x,12,x+2,12+h),fill=hx('FFF3F6')) for x,h in((2,3),(6,5),(10,3),(14,6),(18,4),(21,3))];d.rectangle((12,2,13,9),fill=hx('7CC4F2'));[d.point((12+(q%2),2+q),fill=hx('FFFFFF')) for q in range(0,8,2)]
    im=fin(im,'7A2C50');return im
def fishp(c='FFC23A'):
    im=art(['.......####....','.....########..#','..##########.###'.ljust(16,'.'),'.##ww#########.#','##wkk##########.'.ljust(16),'##wkk########.##','###########..###','.#########....##','...######......#'],{'#':c,'w':'FFFFFF','k':'2A1F48'});return outline(im,'8A4A10')
