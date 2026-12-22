"""Объёмные буквы для логотипов новых игр: строки букв, вещи рядом, белая и тёмная обводка, тень."""
from uikit import *
def letters(q,word,yb,cell,c1,c2,side,skip='',seed=0,xc=0):
    """слово из кубиков серединой в xc; возвращает места пропущенных букв"""
    w=len(word)*8-1;x0=xc-w*cell/2;hole=[]
    for k,ch in enumerate(word):
        if ch==' ':continue
        lift=.10*math.sin(k*1.7+seed)
        if ch in skip:hole.append((x0+(k*8+3.4)*cell,yb+lift+3.5*cell));continue
        m=np.asarray(G['p8',ch][0])[...,3]>0;on=lambda y,x:0<=y<10 and 0<=x<8 and m[y,x]
        for y,x in zip(*np.where(m)):
            a=x0+(k*8+x)*cell;b=yb+lift+(9-y)*cell;t_=(y-2)/7;fc=flat(mix(c1,c2,max(0,min(1,t_*1.15))));q.box(a,b,-.44,a+cell,b+cell,.36,flat(side),front=fc,top=flat(mix(c1,'FFFFFF',.55)),skip=''.join(s for s,v in(('t',on(y-1,x)),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
            if not on(y-1,x):q.box(a,b+cell*.74,.36,a+cell,b+cell,.38,flat(mix(c1,'FFFFFF',.85)))
    return hole
def finish(q,sun=(-.45,.85,.75)):
    q.render(ext=8,cen=(0,1,0),ao=.45,aor=.35,bloom=.4,sun=sun);m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(a,'RGBA'));im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(30,18,60,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
def stage(scale=20):q=Scene((0,1.3,13.2),0,-.06,50);q.f=13.2*scale;return q
