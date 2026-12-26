"""Дом из игры «Не выключай»: коробки, рисунки поверхностей, свет. Пишет house.bin и две картинки (цвет и свет).
Запуск: python3 house.py [лучей на точку]. Всё в метрах: x вправо, y вверх, в коридоре смотрим в сторону -z."""
import numpy as np,math,struct,subprocess,sys,os,zlib
from PIL import Image
HERE=os.path.dirname(os.path.abspath(__file__));OUT=os.path.join(HERE,'../../src/horror/resources/assets/retrotech_horror/')
RL,K,TX=16,3,48                                     # точек света и точек рисунка на метр
rng=np.random.default_rng(7)
def hs(x,y,s):
    h=(x.astype(np.int64)*374761393+y.astype(np.int64)*668265263+int(s)*2147483647)&0xffffffff;h=((h^(h>>13))*1274126177)&0xffffffff;return ((h^(h>>16))&0xffff)/65535.
def sn(x,y,s):
    i,j=np.floor(x),np.floor(y);a,b=x-i,y-j;a=a*a*(3-2*a);b=b*b*(3-2*b);return (hs(i,j,s)*(1-a)+hs(i+1,j,s)*a)*(1-b)+(hs(i,j+1,s)*(1-a)+hs(i+1,j+1,s)*a)*b
# ---- рисунки: u, v — метры от угла грани (v вверх), w, h — её размер, s — номер для разнобоя
def flat(c,n=.06):return lambda u,v,w,h,s:np.array(c)*(1-n/2+n*hs(np.floor(u*TX),np.floor(v*TX),s))[...,None]
def paper(c):
    def f(u,v,w,h,s):
        x,y=np.floor(u*TX),np.floor(v*TX);px,py=x%16,y%24;k=np.where(px<8,1.,.86);k*=np.where((px==0)|(px==8),.92,1.);d=abs(px-4)+abs(py-12);k*=np.where((d<4)&(d>1),.72,1.);k*=np.where(d==0,.6,1.)
        k*=.86+.2*sn(u*1.3,v*1.1,5+s);k*=np.where(sn(u*2.1,u*0+1,9+s)*.55>h-v,.74,1.);k*=np.where(sn(u*5,v*.6,11+s)*.18>v,.8,1.);return np.array(c)*(k*(.93+.1*hs(x,y,s)))[...,None]
    return f
def tiles(c,c2,q=.3,gr=.55):
    def f(u,v,w,h,s):
        a,e=np.floor(u/q),np.floor(v/q);fu,fv=u/q-a,v/q-e;o=((a+e)%2==1)[...,None];r=np.where(o,np.array(c),np.array(c2));k=np.where((fu<.05)|(fv<.05),gr,.9+.14*hs(a,e,3));k=k*(.8+.3*sn(u*2,v*2,4));crack=(abs(sn(u*4,v*4,21)-.5)<.012)&(sn(u*.8,v*.8,22)>.6);return r*(np.where(crack,k*.6,k)*(.94+.08*hs(np.floor(u*TX),np.floor(v*TX),s)))[...,None]
    return f
def plaster(c,q=.2):return lambda u,v,w,h,s:np.array(c)*((1-q+q*1.1*(sn(u*.9,v*.9,7+s)*.6+sn(u*3,v*3,8)*.4))*(.95+.08*hs(np.floor(u*TX),np.floor(v*TX),s)))[...,None]
def fabric(c,c2=None):
    def f(u,v,w,h,s):
        x,y=np.floor(u*TX),np.floor(v*TX);k=.86+.16*((x+y)%2)+.06*hs(x,y,s);k*=.85+.2*sn(u*2,v*2,s);o=np.array(c)*k[...,None]
        if c2 is not None:e=np.minimum(np.minimum(x,np.floor(w*TX)-1-x),np.minimum(y,np.floor(h*TX)-1-y));o=np.where(((e>=2)&(e<4))[...,None],np.array(c2)*k[...,None],o)
        return o
    return f
def art(rows,pal,bg=None):
    """маленький рисунок на всю грань"""
    H,W=len(rows),max(map(len,rows));a=np.zeros((H,W,3))
    for y,r in enumerate(rows):
        for x in range(W):a[y,x]=pal[r[x] if x<len(r) else '.']
    def f(u,v,w,h,s):i=np.clip((u/w*W).astype(int),0,W-1);j=np.clip(((1-v/h)*H).astype(int),0,H-1);return a[j,i]*(.93+.1*hs(np.floor(u*TX),np.floor(v*TX),s))[...,None]
    return f
def night(seed):
    """двор за окном: небо, туман у земли, голые ветки"""
    r=np.random.default_rng(seed);seg=[]
    def grow(x,y,a,l,t,d):
        X,Y=x+math.sin(a)*l,y+math.cos(a)*l;seg.append((x,y,X,Y,t))
        if d:grow(X,Y,a-.35-.3*r.random(),l*.74,t*.62,d-1);grow(X,Y,a+.35+.3*r.random(),l*.70,t*.6,d-1)
    grow(.12,-.1,.1,.42,.035,5);grow(1.02,-.15,-.12,.36,.028,5)
    def f(u,v,w,h,s):
        a=v/h;c=np.array((.10,.15,.27))*(1.35-.75*a)[...,None]+np.array((.10,.12,.15))*np.exp(-a*5)[...,None];d=np.full(u.shape,9.)
        for x,y,X,Y,t in seg:
            k=np.clip(((u-x)*(X-x)+(v-y)*(Y-y))/((X-x)**2+(Y-y)**2),0,1);d=np.minimum(d,np.hypot(u-x-k*(X-x),v-y-k*(Y-y))-t*(1-.4*k))
        fence=(v<.16)&((np.floor(u/.09)%2==0)|(abs(v-.10)<.012));return np.where(((d<0)|fence)[...,None],np.array((.012,.016,.026)),c)*(.92+.1*hs(np.floor(u*TX),np.floor(v*TX),s))[...,None]
    return f
def doorface(c,soft=0):
    def f(u,v,w,h,s):
        k=.95+.07*hs(np.floor(u*TX),np.floor(v*TX),s);k*=.88+.18*sn(u*2,v*1.4,s+3)
        for a,b in((.16,.95),(1.12,1.86)):
            i=(u>.13)&(u<w-.13)&(v>a)&(v<b);e=np.minimum(np.minimum(u-.13,w-.13-u),np.minimum(v-a,b-v));k*=np.where(i&(e<.024),np.where(v>b-.024,.62+soft,.78+soft*.6),1.);k*=np.where(i&(e>=.024),.9,1.)
        k*=np.where(sn(u*6,v*2,31)*.12>v,.78,1.);return np.array(c)*k[...,None]
    return f
P=dict(W=(.62,.56,.40),KW=(.42,.50,.46),SW=(.40,.41,.53),BW=(.56,.42,.42),TR=(.72,.70,.64),CE=(.66,.64,.58),DA=(.30,.38,.36),ME=(.22,.22,.23),EN=(.72,.73,.72),BK=(.012,.012,.014))
FACE=["................","................","....hhhhhhhh....","...hhhhhhhhhh...","...hhsssssshh...","...hsssssssss...","...ssessssess...","...sssssssss....","....sssnssss....","....ssmmmmss....",".....ssssss.....","......ssss......","...cccccccccc...","..cccccwwccccc..",".ccccccwwcccccc.",".cccccccccccccc."]
def portrait(k,face=1):
    C=[dict(h=(.13,.08,.06),s=(.62,.46,.36),c=(.18,.22,.33)),dict(h=(.45,.40,.36),s=(.64,.49,.40),c=(.34,.14,.13)),dict(h=(.28,.16,.08),s=(.60,.44,.34),c=(.14,.27,.20))][k%3]
    p={'.':(.40,.37,.29),'h':C['h'],'s':C['s'],'c':C['c'],'w':(.62,.60,.55),'e':(.05,.05,.06),'n':tuple(.85*v for v in C['s']),'m':(.42,.20,.18)};r=FACE
    if k%3==1:r=[x.replace('...hhsssssshh...','..hhhsssssshhh..') for x in r];r=r[:5]+[('..hh'+x[4:12]+'hh..') for x in r[5:11]]+r[11:]
    if not face:p.update(e=C['s'],n=C['s'],m=C['s'])
    return art(r,p)
# ---- сцена
B=[];PART={}
def part(name,grp,pivot=(0,0,0),dyn=False,solid=False):PART.setdefault(name,dict(i=len(PART)+1,grp=grp,pivot=pivot,dyn=dyn,solid=solid,q=[]));return name
def box(p,c,h,tex,yaw=0,pit=0,rol=0,f='xXyYzZ',e=0,set=0,solid=None,cast=True,alb=None,glow=0,keep=False):
    """f — какие грани нужны: x — та, что смотрит в -x, X — в +x и так далее; e/set — яркость и набор ламп"""
    if isinstance(tex,tuple):tex=flat(tex)
    B.append(dict(p=p,c=np.array(c,float),h=np.array(h,float),tex=tex,r=rot(yaw,pit,rol),f=f,e=e,set=set,solid=PART[p]['solid'] if solid is None else solid,cast=cast,alb=alb,glow=glow,keep=keep))
def lo(p,x0,y0,z0,x1,y1,z1,tex,**k):box(p,((x0+x1)/2,(y0+y1)/2,(z0+z1)/2),(abs(x1-x0)/2,abs(y1-y0)/2,abs(z1-z0)/2),tex,**k)
def rot(ya,pi,ro):
    c,s=math.cos,math.sin;Z=np.array([[c(ro),-s(ro),0],[s(ro),c(ro),0],[0,0,1]]);X=np.array([[1,0,0],[0,c(pi),-s(pi)],[0,s(pi),c(pi)]]);Y=np.array([[c(ya),0,s(ya)],[0,1,0],[-s(ya),0,c(ya)]]);return Y@X@Z
DW,DH=.45,2.06
SETS=dict(moon=1,near=2,far=3,kit=4,fridge=5,study=6,crt=7,bed=8,night=9,l1=10,l2=11,l3=12,clos=13)
def wallz(p,x,side,z0,z1,h,tex,holes=(),dado=True,t=.05,fake=(),stop=False):
    """стена вдоль z; side=+1 — комната справа от неё (смотрит в +x); holes — середины дверных проёмов"""
    f='X' if side>0 else 'x';a,b=sorted((x,x-side*t));xs=(a,b);cuts=sorted(holes);z=z0;segs=[]
    for c in cuts:segs.append((z,c-DW));z=c+DW
    segs.append((z,z1))
    def tr(z0,z1,y0,y1,d,tx,ff):lo(p,x,y0,z0,x+side*d,y1,z1,tx,f=ff+'yY',solid=False)
    for q0,q1 in segs:
        if q1-q0<.01:continue
        lo(p,a,0,q0,b,h,q1,tex,f=f,solid=True)
        tr(q0,q1,h-.08,h,.03,P['TR'],f);w0=q0;cut=[]                      # панели и плинтус прерываются у ложных дверей
        for c in sorted(fake):
            if q0<c<q1:cut.append((w0,c-.5));w0=c+.5
        for r0,r1 in cut+[(w0,q1)]:
            if r1-r0<.01:continue
            if dado:tr(r0,r1,0,.86,.015,plaster(P['DA']),f);tr(r0,r1,.86,.92,.03,P['TR'],f)
            tr(r0,r1,0,.11,.028,P['TR'],f)
    for c in cuts:
        lo(p,a,DH+.05,c-DW,b,h,c+DW,tex,f=f);tr(c-DW,c+DW,h-.08,h,.03,P['TR'],f)
        for k in(-1,1):lo(p,x-side*t,0,c+k*DW,x+side*.035,DH+.08,c+k*(DW+.09),P['TR'],f=f+('z' if k>0 else 'Z')+('Z' if k>0 else 'z'),solid=False)
        lo(p,x-side*t,DH,c-DW,x+side*.035,DH+.09,c+DW,P['TR'],f=f+'yY',solid=False,keep=True)
        lo(p,x-side*t,-.1,c-DW,x+side*.01,.006,c+DW,P['ME'],f='YxX',solid=False,keep=True)                    # порог: между полами двух комнат нет щели
        if stop:                                                          # упоры: сквозь зазор у закрытой двери ничего не видно
            s0,s1=x-side*t+side*.0215,x-side*t+side*.040
            for k in(-1,1):lo(p,s0,.006,c+k*(DW-.018),s1,DH,c+k*DW,P['TR'],f='xX'+('z' if k>0 else 'Z'),solid=False)
            lo(p,s0,DH-.018,c-DW,s1,DH,c+DW,P['TR'],f='xXy',solid=False)
def wallx(p,z,side,x0,x1,h,tex,dado=False,win=None,t=.1):
    f='Z' if side>0 else 'z';a,b=sorted((z,z-side*t))
    def tr(x0,x1,y0,y1,d,tx):lo(p,x0,y0,z,x1,y1,z+side*d,tx,f=f+'yYxX',solid=False)
    if win:
        q0,q1,c,d=win;lo(p,x0,0,a,q0,h,b,tex,f=f,solid=True);lo(p,q1,0,a,x1,h,b,tex,f=f,solid=True);lo(p,q0,0,a,q1,c,b,tex,f=f,solid=True);lo(p,q0,d,a,q1,h,b,tex,f=f)
        T=P['TR'];[lo(p,*A,T,f=g,solid=False,cast=False,keep=True) for A,g in(((q0-.01,c,a,q0,d,b),'X'),((q1,c,a,q1+.01,d,b),'x'),((q0,c-.01,a,q1,c,b),'Y'),((q0,d,a,q1,d+.01,b),'y'))]      # откосы
        tr(q0-.06,q1+.06,c-.05,c,.08,P['TR']);tr(q0-.06,q1+.06,d,d+.06,.03,P['TR']);tr(q0-.06,q0,c,d,.03,P['TR']);tr(q1,q1+.06,c,d,.03,P['TR'])
        m=(q0+q1)/2;lo(p,m-.02,c,z-side*.05,m+.02,d,z-side*.02,P['TR'],solid=False);lo(p,q0,(c+d)/2-.02,z-side*.047,q1,(c+d)/2+.02,z-side*.023,P['TR'],solid=False)
    else:lo(p,x0,0,a,x1,h,b,tex,f=f,solid=True)
    if dado:tr(x0,x1,0,.86,.015,plaster(P['DA']));tr(x0,x1,.86,.92,.03,P['TR'])
    tr(x0,x1,0,.11,.028,P['TR']);tr(x0,x1,h-.08,h,.03,P['TR'])
def shell(p,x0,x1,z0,z1,h,floor,ceil=None,shine=False):
    lo(part(p+'_floor',PART[p]['grp']) if shine else p,x0,-.1,z0,x1,0,z1,floor,f='Y')
    lo(p,x0,h,z0,x1,h+.1,z1,ceil or plaster(P['CE']),f='y')
def lamp(p,gl,x,z,h,st,e):
    lo(p,x-.17,h-.05,z-.17,x+.17,h,z+.17,P['ME'],f='yxXzZ');part(gl,'glow',(x,h,z),dyn=True);lo(gl,x-.125,h-.15,z-.125,x+.125,h-.05,z+.125,(1,1,1),f='xXyzZ',e=e,set=SETS[st],glow=1)
def door(name,x,side,z,c=(.58,.57,.52),grp='hall'):
    """створка: петля у z-DW, закрыта вдоль стены"""
    part(name,grp,(x,0,z-DW),dyn=True);lo(name,x-.02,.008,z-DW+.005,x+.02,DH-.005,z+DW-.005,doorface(c))
    for k in(-1,1):box(name,(x+k*.05,1.0,z+DW-.10),(.03,.02,.05),(.50,.40,.18));box(name,(x+k*.024,1.0,z+DW-.08),(.005,.07,.03),(.42,.34,.16))
def chair(p,x,z,yaw,c=(.55,.55,.52)):
    q,w=math.cos(yaw),math.sin(yaw);R=lambda a,d:(x+a*q+d*w,z-a*w+d*q);X,Z=R(0,0);box(p,(X,.45,Z),(.2,.02,.2),c,yaw=yaw)
    for a in(-.18,.18):
        for d in(-.18,.18):X,Z=R(a,d);h=.46 if d<0 else .215;box(p,(X,h,Z),(.014,h,.014),P['ME'],yaw=yaw)
    X,Z=R(0,-.18);box(p,(X,.78,Z),(.19,.12,.015),c,yaw=yaw)
def table(p,x0,z0,x1,z1,y,top,leg=.02,solid=True):
    lo(p,x0,y-.035,z0,x1,y,z1,top,solid=solid)
    for a in(x0+.04,x1-.04):
        for d in(z0+.04,z1-.04):lo(p,a-leg,0,d-leg,a+leg,y-.035,d+leg,P['ME'],f='xXzZ',solid=False)
def pic(n,x,side,z,k,w=.25,h=.31,y=1.58):
    """портрет на стене коридора: рама, лицо и то же без лица"""
    part(n,'hall',(x,y,z),dyn=True);box(n,(x+side*.012,y,z),(.012,h+.035,w+.035),(.10,.085,.08),f='xXyYzZ'.replace('x' if side>0 else 'X',''))
    for s,fc in(('a',1),('b',0)):q=part(n+s,'hall',(x,y,z),dyn=True);box(q,(x+side*.026,y,z),(.002,h,w),portrait(k,fc),f='X' if side>0 else 'x')
def person():
    """силуэт с пропорциями игрока; рисунок берётся со скина 64x64"""
    u=1.86/32
    def bx(n,x0,y0,z0,w,h,d,tu,tv,pv,over=0):
        g=over*u;part(n,'skin',tuple(v*u for v in pv),dyn=True);X0,X1,Y0,Y1,Z0,Z1=x0*u-g,(x0+w)*u+g,y0*u-g,(y0+h)*u+g,z0*u-g,(z0+d)*u+g;T=lambda a,b,c,e:[(v/64) for v in(a,b,c,e)]
        for vs,uv in((((X0,Y0,Z1),(X1,Y0,Z1),(X1,Y1,Z1),(X0,Y1,Z1)),T(tu+d,tv+d,tu+d+w,tv+d+h)),(((X1,Y0,Z0),(X0,Y0,Z0),(X0,Y1,Z0),(X1,Y1,Z0)),T(tu+2*d+w,tv+d,tu+2*d+2*w,tv+d+h)),
          (((X0,Y0,Z0),(X0,Y0,Z1),(X0,Y1,Z1),(X0,Y1,Z0)),T(tu,tv+d,tu+d,tv+d+h)),(((X1,Y0,Z1),(X1,Y0,Z0),(X1,Y1,Z0),(X1,Y1,Z1)),T(tu+d+w,tv+d,tu+2*d+w,tv+d+h)),
          (((X0,Y1,Z1),(X1,Y1,Z1),(X1,Y1,Z0),(X0,Y1,Z0)),T(tu+d,tv,tu+d+w,tv+d)),(((X0,Y0,Z0),(X1,Y0,Z0),(X1,Y0,Z1),(X0,Y0,Z1)),T(tu+d+w,tv,tu+d+2*w,tv+d))):PART[n]['q'].append((np.array(vs),uv))
    bx('m_head',-4,24,-4,8,8,8,0,0,(0,24,0));bx('m_hat',-4,24,-4,8,8,8,32,0,(0,24,0),.5);bx('m_body',-4,12,-2,8,12,4,16,16,(0,12,0));bx('m_legr',-4,0,-2,4,12,4,0,16,(-2,12,0));bx('m_legl',0,0,-2,4,12,4,16,48,(2,12,0))
    for s,w in(('w',4),('s',3)):bx('m_armr'+s,-4-w,12,-2,w,12,4,40,16,(-5,22,0));bx('m_arml'+s,4,12,-2,w,12,4,32,48,(5,22,0))
    part('m_blank','skin',(0,24*u,0),dyn=True);g=.02*u;z=4*u+g;PART['m_blank']['q'].append((np.array(((-4*u,24*u,z),(4*u,24*u,z),(4*u,32*u,z),(-4*u,32*u,z))),[12.2/64,15.2/64,12.8/64,15.8/64]))      # лицо без лица: кожа с подбородка
H=2.5
def build():
    # ================================================================== коридор
    h=part('hall','hall');shell(h,-.9,.9,-8,0,H,tiles((.16,.20,.19),(.62,.60,.54)),shine=True);W=paper(P['W'])
    KZ,SZ,BZ=-1.9,-4.9,-6.3
    wallz(h,-.9,1,-8,0,H,W,(KZ,BZ),stop=True);wallz(h,.9,-1,-8,0,H,W,(SZ,),stop=True);wallx(h,-8,1,-.9,.9,H,W,True);wallx(h,0,-1,-.9,.9,H,W,True)
    lamp(h,'lamp_near',0,-2,H,'near',9);lamp(h,'lamp_far',0,-6,H,'far',9)
    for n,x,s,z in(('d_kit',-.95,1,KZ),('d_study',.95,-1,SZ),('d_bed',-.95,1,BZ)):door(n,x,s,z)
    # входная дверь за спиной
    lo(h,-.5,0,-.036,.5,2.12,0,P['TR'],f='zxXY');lo(h,-.42,.008,-.05,.42,2.04,-.03,doorface((.30,.11,.10),.22),f='z');box(h,(.33,1.0,-.08),(.05,.02,.03),(.5,.4,.18));lo(h,.27,1.25,-.07,.37,1.33,-.05,(.5,.42,.2))
    part('chain','hall',(.3,1.45,-.06),dyn=True);lo('chain',.16,1.47,-.080,.52,1.505,-.056,(.50,.50,.52));lo('chain',.30,1.475,-.105,.33,1.50,-.080,(.40,.40,.42));[lo('chain',a,1.445,-.070,a+.05,1.53,-.05,(.34,.34,.36)) for a in(.20,.36)]
    q=part('rug','hall',(0,0,-3.6),dyn=True);lo(q,-.42,.001,-6.6,.42,.012,-.8,fabric((.42,.08,.08),(.58,.34,.18)),f='YzZxX')
    table(h,.60,-1.95,.88,-1.25,.78,(.62,.62,.60),.012,solid=True);lo(h,.64,.78,-1.78,.80,.85,-1.44,(.46,.07,.06),solid=False)
    dial=art(["..www..",".w...w.","w..k..w","w.kkk.w","w..k..w",".w...w.","..www.."],{'.':(.46,.07,.06),'w':(.75,.73,.68),'k':(.1,.1,.1)});lo(h,.655,.85,-1.60,.785,.856,-1.47,dial,f='Y',solid=False)
    q=part('handset','hall',(.72,.885,-1.70),dyn=True);box(q,(.72,.875,-1.70),(.022,.014,.12),(.40,.06,.05));[box(q,(.72,.862,-1.70+k*.10),(.026,.020,.028),(.36,.05,.045)) for k in(-1,1)]
    q=part('handset_down','hall',(.60,.45,-1.35),dyn=True);box(q,(.575,.36,-1.35),(.014,.12,.022),(.40,.06,.05));[box(q,(.560,.36+k*.10,-1.35),(.020,.028,.026),(.36,.05,.045)) for k in(-1,1)];[box(q,(.575+.008*(-1)**i,.505+i*.033,-1.35),(.004,.016,.004),(.06,.05,.05)) for i in range(9)]
    pic('p1',-.9,1,-4.0,0);pic('p2',.9,-1,-3.1,1);pic('p3',.9,-1,-6.7,2)
    q=part('endpic','hall',(0,1.5,-8),dyn=True);lo(q,-.33,1.22,-8,.33,1.84,-7.97,(.10,.085,.08),f='ZxXyY')
    house=art(["bbbbbbbbbbbbbbbb","bbbbbbbbbbbmmbbb","bbbbbbbbbbbmmbbb","bbbbbbrrbbbbbbbb","bbbbbrrrrbbbbbbb","bbbbrrrrrrbbbbbb","bbbrrrryrrrbbbbb","bbbbwwwwwwbbbbbb","ggbbwkwwkwbbbggg","ggggwwddwwgggggg","ggggwwddwwgggggg","gggggggppggggggg","ggggggpppggggggg"],dict(b=(.20,.27,.40),m=(.75,.74,.60),r=(.30,.14,.13),y=(.95,.80,.35),w=(.52,.56,.58),k=(.05,.06,.08),d=(.36,.12,.11),g=(.14,.22,.12),p=(.44,.42,.38)))
    lo(q,-.29,1.26,-7.97,.29,1.80,-7.966,house,f='Z')
    q=part('plant','hall',(.62,0,-7.55),dyn=True,solid=False);lo(q,.47,0,-7.70,.77,.42,-7.40,(.56,.53,.47),f='xXzZY')
    for i in range(7):a=i*.9;box(q,(.62+.09*math.cos(a),.62+.05*(i%3),-7.55+.09*math.sin(a)),(.035,.22,.006),(.10+.03*(i%2),.27,.12),yaw=-a+1.57,pit=.45)
    q=part('coat','hall',(-.85,1.5,-.55),dyn=True);lo(h,-.9,1.66,-.92,-.87,1.72,-.2,P['ME'],solid=False);[box(h,(-.85,1.66,z),(.03,.008,.008),P['ME'],solid=False) for z in(-.8,-.55,-.32)]
    box(q,(-.80,1.19,-.57),(.065,.43,.15),fabric((.17,.19,.24)));box(q,(-.803,1.61,-.57),(.050,.03,.115),fabric((.17,.19,.24)));box(q,(-.795,1.655,-.57),(.030,.02,.05),fabric((.12,.13,.17)));[box(q,(-.805,1.19,-.57+k*.178),(.050,.40,.040),fabric((.14,.16,.20))) for k in(-1,1)];box(q,(-.7345,1.19,-.57),(.002,.42,.004),(.09,.10,.13),f='X')
    # новая дверь в конце
    q=part('endframe','hall',(0,0,-8),dyn=True);[lo(q,k*.45,0,-8,k*.54,DH+.08,-7.940,P['TR']) for k in(-1,1)];lo(q,-.45,DH,-8,.45,DH+.09,-7.940,P['TR'])
    q=part('endblack','void',(0,0,-8),dyn=True);lo(q,-.45,0,-8,.45,DH,-7.966,P['BK'],f='Z')
    q=part('d_end','hall',(-.45,0,-7.95),dyn=True);lo(q,-.448,.008,-7.964,.448,DH-.002,-7.932,doorface((.50,.50,.46)));[box(q,(.36,1.0,-7.945+k*.045),(.05,.02,.025),(.5,.4,.18)) for k in(1,)]
    q=part('steps','hall',(0,0,0),dyn=True)
    for i in range(11):k=-1 if i&1 else 1;[box(q,(.13*k+.06*k*math.sin(.06)*d,.0135,-.9-i*.62-d),(w,.0008,h),(.085,.028,.03),yaw=.06*k,f='Y') for d,w,h in((.055,.046,.075),(-.075,.036,.036),(.146,.032,.012))]
    q=part('sw_hall','hall',(.9,1.3,-.75),dyn=True);lo(q,.882,1.24,-.79,.9,1.36,-.71,P['EN']);lo(q,.874,1.28,-.765,.884,1.32,-.735,(.5,.5,.48))
    # ================================================================== кухня
    k=part('kitchen','kitchen');x0,x1,z0,z1=-5.1,-1.0,-4.5,-.9;W=paper(P['KW']);shell(k,x0,x1,z0,z1,H,tiles((.20,.17,.15),(.58,.55,.48)),shine=True)
    wallz(k,x1,-1,z0,z1,H,W,(KZ,),False);lo(k,x0-.1,0,z0,x0,H,z1,W,f='X',solid=True);wallx(k,z1,-1,x0,x1,H,W);wallx(k,z0,1,x0,x1,H,W,win=(-3.05,-1.85,1.08,2.05))
    lamp(k,'lamp_kit',-3.0,-2.6,H,'kit',10)
    q=part('win_kit','void',(-2.45,1.5,-4.6),dyn=True);lo(q,-3.09,1.04,-4.62,-1.81,2.09,-4.60,night(3),f='Z',e=.55,set=SETS['moon'],glow=1)
    q=part('cur_kit','kitchen',(-2.45,2.1,-4.45),dyn=True)
    for i in range(16):
        s=-1 if i<8 else 1;j=i%8;box(q,(-2.45+s*(.36+j*.052),1.56,-4.455+.012*(j%2)),(.0275,.56,.008),fabric((.52,.50,.40)))
    lo(k,-3.25,2.12,-4.47,-1.65,2.14,-4.45,P['ME'],solid=False)
    # холодильник
    X0,X1,Z0,Z1=-4.95,-4.25,-4.48,-3.85;F=(.72,.74,.74);lo(k,X0,0,Z0,X1,.1,Z1,F,solid=True);lo(k,X0,1.75,Z0,X1,1.82,Z1,F);lo(k,X0+.05,.1,Z0,X1-.05,1.75,Z0+.015,F);lo(k,X0,.1,Z0,X0+.05,1.75,Z1,F);lo(k,X1-.05,.1,Z0,X1,1.75,Z1,F)
    q=part('fridge_back','glow',(-4.6,.9,-4.4),dyn=True);lo(q,X0+.05,.1,Z0+.02,X1-.05,1.75,Z0+.03,(.85,.90,.92),f='Z',e=1.5,set=SETS['fridge'],glow=1)
    [lo(k,X0+.05,y,Z0+.03,X1-.05,y+.015,Z1-.07,F,solid=False) for y in(.55,.95,1.32)]
    for a,y,d,c in((-4.85,.565,.10,(.55,.10,.08)),(-4.62,.565,.08,(.20,.36,.18)),(-4.48,.965,.13,(.70,.62,.30)),(-4.82,.965,.07,(.62,.62,.66)),(-4.68,1.335,.09,(.30,.22,.40))):lo(k,a,y,-4.25,a+d,y+d*1.5,-4.25+d,c,solid=False)
    q=part('d_fridge','kitchen',(X0,0,Z1),dyn=True);lo(q,X0,.1,Z1,X1,1.80,Z1+.05,F);lo(q,X1-.08,.95,Z1+.05,X1-.05,1.35,Z1+.08,P['ME']);[lo(q,X0+.1+i*.13,1.3+.05*(i%2),Z1+.05,X0+.15+i*.13,1.35+.05*(i%2),Z1+.055,c) for i,c in enumerate(((.7,.2,.15),(.2,.4,.6),(.75,.6,.15)))]
    note=art(["wwwwwwww","wkkkkkkw","wwwwwwww","wkkkkwww","wwwwwwww","wkkkkkww","wwwwwwww"],dict(w=(.78,.74,.55),k=(.2,.2,.25)));part('fridge_note','kitchen',(X0,0,Z1),dyn=True);lo('fridge_note',-4.72,1.02,Z1+.05,-4.54,1.22,Z1+.056,note,f='Z')
    # плита, столешница, шкафы
    lo(k,-3.75,0,-4.5,-1.0,.86,-3.92,plaster((.40,.41,.39)),solid=True);lo(k,-3.77,.86,-4.5,-1.0,.90,-3.89,tiles((.62,.62,.60),(.60,.60,.58),.1,.8),solid=False)
    [lo(k,x,.1,-3.92,x+.42,.8,-3.905,(.52,.52,.47),solid=False) for x in(-3.70,-3.24,-2.32,-1.86,-1.40)];[lo(k,x+.17,.70,-3.905,x+.25,.72,-3.89,P['ME'],solid=False) for x in(-3.70,-3.24,-2.32,-1.86,-1.40)]
    lo(k,-2.80,.1,-3.92,-2.36,.80,-3.90,(.10,.10,.11),solid=False);[lo(k,a,.90,d,a+.16,.906,d+.16,(.05,.05,.055),f='Y',solid=False) for a in(-2.78,-2.56) for d in(-4.32,-4.10)]
    lo(k,-3.72,1.5,-4.5,-3.18,2.2,-4.16,(.50,.50,.46),solid=False);lo(k,-1.72,1.5,-4.5,-1.02,2.2,-4.16,(.50,.50,.46),solid=False);lo(k,-3.74,.90,-4.5,-1.0,1.05,-4.49,tiles((.55,.58,.56),(.62,.64,.62),.1,.75),f='Z',solid=False)
    lo(k,-1.62,.9,-4.32,-1.30,1.12,-4.10,(.62,.62,.60),solid=False);lo(k,-1.56,.96,-4.10,-1.42,1.06,-4.095,(.03,.03,.035),f='Z',solid=False)
    table(k,-3.65,-2.95,-2.35,-2.05,.76,tiles((.66,.66,.62),(.63,.63,.60),.1,.88))
    for i,x in enumerate((-3.32,-2.68)):
        q=k if i==0 else part('plate2','kitchen',(x,.76,-2.5),dyn=True);box(q,(x,.768,-2.5),(.13,.008,.13),(.75,.74,.70),solid=False);box(q,(x,.778,-2.5),(.09,.004,.09),(.55,.54,.50),solid=False);box(q,(x+.17,.764,-2.5),(.008,.004,.09),(.6,.6,.62),solid=False)
    lo(k,-3.05,.76,-2.70,-2.95,.90,-2.60,(.20,.30,.48),solid=False);chair(k,-3.95,-2.5,math.pi/2);part('chair2','kitchen',(-2.05,0,-2.5),dyn=True);chair('chair2',-2.05,-2.5,-math.pi/2)
    q=part('key','kitchen',(-2.68,.79,-2.5),dyn=True);box(q,(-2.68,.790,-2.46),(.022,.006,.022),(.80,.62,.22));box(q,(-2.68,.790,-2.52),(.006,.005,.05),(.80,.62,.22));box(q,(-2.665,.790,-2.56),(.014,.005,.006),(.80,.62,.22))
    clock=art(["...kkkkkk...",".kkwwwwwwkk.",".kwwwkwwwwk.","kwwwwkwwwwwk","kwwwwkwwwwwk","kwwwwkwwwwwk","kwwwwwkkkwwk","kwwwwwwwwwwk","kwwwwwwwwwwk",".kwwwwwwwwk.",".kkwwwwwwkk.","...kkkkkk..."],{'.':tuple(v*.9 for v in P['KW']),'k':(.08,.08,.09),'w':(.78,.77,.70)});lo(k,-5.1,1.65,-2.65,-5.08,2.0,-2.30,clock,f='X',solid=False)
    cal=["rrrrrrrrr","rrrrrrrrr","wwwwwwwww"]+["wkwkwkwkw","wwwwwwwww"]*4;cal[7]="wkwkoooow";cal[8]="wwwwowwow";cal[9]="wkwkoooow";lo(k,-1.02,1.25,-3.35,-1.0,1.70,-3.0,art(cal,dict(r=(.52,.12,.10),w=(.78,.76,.70),k=(.25,.25,.28),o=(.70,.08,.06))),f='x',solid=False)
    q=part('sw_kit','kitchen',(-1.0,1.3,-1.25),dyn=True);lo(q,-1.018,1.24,-1.29,-1.0,1.36,-1.21,P['EN']);lo(q,-1.026,1.28,-1.265,-1.016,1.32,-1.235,(.5,.5,.48))
    # ================================================================== кабинет
    s=part('study','study');x0,x1,z0,z1=1.0,4.8,-6.4,-2.7;W=paper(P['SW']);shell(s,x0,x1,z0,z1,H,plaster((.24,.24,.30)));lo(s,1.7,.001,-5.4,4.1,.012,-3.4,fabric((.20,.22,.34),(.44,.40,.34)),f='YxXzZ',solid=False)
    wallz(s,x0,1,z0,z1,H,W,(SZ,),False);lo(s,x1,0,z0,x1+.1,H,z1,W,f='x',solid=True);wallx(s,z1,-1,x0,x1,H,W);wallx(s,z0,1,x0,x1,H,W,win=(1.35,2.05,1.25,2.0))
    lamp(s,'lamp_study',2.9,-4.5,H,'study',9)
    q=part('win_study','void',(1.7,1.6,-6.5),dyn=True);lo(q,1.31,1.21,-6.52,2.09,2.04,-6.50,night(5),f='Z',e=.6,set=SETS['moon'],glow=1);[lo(s,1.352,1.28+i*.082,-6.418,2.048,1.31+i*.082,-6.404,(.50,.50,.52),solid=False) for i in range(9)]
    G=(.60,.58,.50);X,Z=3.1,-6.0;table(s,X-1.0,Z-.38,X+1.0,Z+.36,.74,(.56,.56,.54));lo(s,X-.28,.74,Z-.30,X+.28,.86,Z+.18,G,solid=False);lo(s,X-.21,.79,Z+.18,X+.02,.81,Z+.186,(.03,.03,.03),f='Z',solid=False);lo(s,X+.12,.78,Z+.18,X+.24,.82,Z+.186,(.4,.39,.34),f='Z',solid=False)
    lo(s,X-.27,.87,Z-.28,X+.27,1.37,Z+.10,G,solid=False);lo(s,X-.245,.905,Z+.10,X+.245,1.335,Z+.108,(.02,.02,.022),f='ZxXyY',solid=False)
    keys=lambda u,v,w,h,s_:np.where((((u*TX).astype(int)%2)|((v*TX).astype(int)%2)>0)[...,None],np.array((.68,.66,.58)),np.array((.40,.39,.34)));lo(s,X-.27,.742,Z+.20,X+.21,.766,Z+.34,G,f='xXzZ',solid=False);lo(s,X-.27,.766,Z+.20,X+.21,.767,Z+.34,keys,f='Y',solid=False);lo(s,X+.33,.742,Z+.24,X+.39,.767,Z+.33,G,solid=False)
    q=part('crt','screen',(X,1.12,Z+.109),dyn=True);lo(q,X-.225,.925,Z+.108,X+.225,1.315,Z+.110,(1,1,1),f='Z',e=2.4,set=SETS['crt'],glow=1)
    q=part('chair_pc','study',(3.0,0,-5.05),dyn=True,solid=False);chair(q,3.0,-5.05,math.pi+.25,(.26,.26,.30))
    lo(s,4.42,0,-6.3,4.8,2.05,-5.1,(.36,.37,.40),f='xzZY',solid=True)
    for y in(.12,.52,.92,1.32,1.70):
        lo(s,4.40,y-.03,-6.27,4.43,y,-5.13,(.30,.31,.34),solid=False);z=-6.24
        while z<-5.2:
            w=.03+.035*rng.random();hh=.20+.10*rng.random();c=[(.34,.12,.11),(.13,.20,.30),(.16,.27,.18),(.44,.36,.20),(.28,.20,.33),(.50,.48,.43)][rng.integers(6)]
            if rng.random()>.12:lo(s,4.405+.01*rng.random(),y,z,4.43,y+hh,z+w-.004,c,f='xYzZ',solid=False)
            z+=w
    lo(s,3.9,0,-4.7,4.8,.42,-3.0,fabric((.30,.33,.42)),solid=True);lo(s,4.55,.42,-4.69,4.8,.86,-3.01,fabric((.28,.31,.40)),solid=False);[lo(s,3.9,.42,a,4.8,.62,a+.18,fabric((.28,.31,.40)),solid=False) for a in(-4.7,-3.18)]
    box(s,(4.62,2.28,-2.88),(.05,.05,.10),(.18,.18,.19),yaw=2.5,pit=.4,solid=False);box(s,(4.72,2.38,-2.78),(.02,.08,.02),P['ME'],solid=False);q=part('cam_led','glow',(4.57,2.30,-2.95),dyn=True);box(q,(4.555,2.29,-2.955),(.012,.012,.012),(1,.15,.1),glow=1)
    q=part('sw_study','study',(1.0,1.3,-4.25),dyn=True);lo(q,1.0,1.24,-4.29,1.018,1.36,-4.21,P['EN']);lo(q,1.016,1.28,-4.265,1.026,1.32,-4.235,(.5,.5,.48))
    q=part('key2','study',(2.0,.02,-3.1),dyn=True);box(q,(2.0,.020,-3.06),(.022,.006,.022),(.80,.62,.22));box(q,(2.0,.020,-3.12),(.006,.005,.05),(.80,.62,.22))
    # ================================================================== спальня
    b=part('bedroom','bedroom');x0,x1,z0,z1=-4.9,-1.0,-8.0,-4.6;W=paper(P['BW']);shell(b,x0,x1,z0,z1,H,plaster((.34,.28,.26)));lo(b,-3.4,.001,-7.2,-1.5,.012,-5.6,fabric((.40,.26,.26),(.55,.46,.38)),f='YxXzZ',solid=False)
    wallz(b,x1,-1,z0,z1,H,W,(BZ,),False);lo(b,x0-.1,0,z0,x0,H,z1,W,f='X',solid=True);wallx(b,z1,-1,x0,x1,H,W);wallx(b,z0,1,x0,x1,H,W,win=(-3.2,-2.1,1.0,2.0))
    lamp(b,'lamp_bed',-2.9,-6.3,H,'bed',9)
    q=part('win_bed','void',(-2.65,1.5,-8.1),dyn=True);lo(q,-3.24,.96,-8.12,-2.06,2.04,-8.10,night(8),f='Z',e=.6,set=SETS['moon'],glow=1)
    lo(b,-4.88,0,-7.5,-3.0,.30,-6.2,(.30,.30,.33),solid=True);lo(b,-4.85,.30,-7.47,-3.02,.50,-6.23,fabric((.60,.58,.54)),solid=False);lo(b,-4.40,.50,-7.50,-3.0,.55,-6.20,fabric((.24,.28,.40),(.42,.42,.46)),solid=False);lo(b,-4.80,.50,-7.22,-4.42,.60,-6.48,fabric((.68,.66,.62)),solid=False);lo(b,-4.9,.0,-7.55,-4.84,1.0,-6.15,(.26,.26,.29),solid=False)
    lo(b,-4.88,0,-6.02,-4.45,.50,-5.60,(.50,.50,.48),solid=True);lo(b,-4.72,.50,-5.86,-4.62,.62,-5.76,P['ME'],solid=False);q=part('nightlamp','glow',(-4.67,.7,-5.81),dyn=True);lo(q,-4.76,.62,-5.90,-4.58,.80,-5.72,(1,.85,.6),e=3.2,set=SETS['night'],glow=1)
    lo(b,-2.2,0,-5.2,-1.2,2.0,-4.62,(.44,.45,.47),solid=True);lo(b,-1.705,.1,-5.215,-1.695,1.95,-5.2,(.10,.10,.11),f='z',solid=False);[lo(b,a,.95,-5.23,a+.03,1.2,-5.2,P['ME'],solid=False) for a in(-1.80,-1.63)]
    q=part('sw_bed','bedroom',(-1.0,1.3,-5.65),dyn=True);lo(q,-1.018,1.24,-5.69,-1.0,1.36,-5.61,P['EN']);lo(q,-1.026,1.28,-5.665,-1.016,1.32,-5.635,(.5,.5,.48))
    # ================================================================== длинный коридор: далеко в стороне, x=20
    l=part('long','long');O=20;shell(l,O-.9,O+.9,-20,0,H,tiles((.16,.20,.19),(.62,.60,.54)),shine=True);W=paper(P['W'])
    FD=((1,-2.4),(-1,-7.4),(1,-9.0),(-1,-11.0),(1,-12.6),(-1,-17.6));wallz(l,O-.9,1,-20,0,H,W,(-5,),stop=True,fake=[z for s_,z in FD if s_<0]);wallz(l,O+.9,-1,-20,0,H,W,(-15,),stop=True,fake=[z for s_,z in FD if s_>0]);wallx(l,-20,1,O-.9,O+.9,H,W,True);wallx(l,0,-1,O-.9,O+.9,H,W,True)
    for gl,st,z in(('ll1','l1',-2.5),('ll2','l1',-7.5),('ll3','l2',-12.5),('ll4','l3',-17.5)):lamp(l,gl,O,z,H,st,9)
    for sd,z in FD:
        a=O+sd*.9
        for kk in(-1,1):lo(l,a,0,z+kk*.45,a-sd*.035,DH+.08,z+kk*.54,P['TR'],solid=False)
        lo(l,a,DH,z-.45,a-sd*.035,DH+.09,z+.45,P['TR'],solid=False);lo(l,a,.008,z-.45,a-sd*.012,DH,z+.45,doorface((.50,.50,.46)),f='x' if sd>0 else 'X',solid=False);box(l,(a-sd*.04,1.0,z+.35),(.03,.02,.05),(.5,.4,.18),solid=False)
    for sd,z,k_ in((-1,-3.6,0),(1,-5.0,1),(-1,-15.0,2),(1,-18.8,0),(-1,-10,1),(1,-10,2)):a=O+sd*.9;box(l,(a-sd*.012,1.58,z),(.012,.345,.285),(.10,.085,.08),solid=False);box(l,(a-sd*.026,1.58,z),(.002,.31,.25),portrait(k_,0),f='x' if sd>0 else 'X',solid=False)
    lo(l,O-.42,.001,-18.5,O+.42,.012,-1.5,fabric((.42,.08,.08),(.58,.34,.18)),f='YxXzZ',solid=False)
    for sd,z,nm in((-1,-5,'d_hide'),(1,-15,'d_his')):
        c=part('closet_'+nm[2:],'closet');a,d=O+sd*.95,O+sd*2.3;xa,xb=min(a,d),max(a,d);T=plaster((.34,.34,.32));shell(c,xa,xb,z-.75,z+.75,H,plaster((.24,.24,.23)));lo(c,d,0,z-.75,d+sd*.1,H,z+.75,T,f='X' if sd<0 else 'x',solid=True)
        for kk in(-1,1):lo(c,xa,0,z+kk*.75,xb,H,z+kk*.85,T,f='z' if kk>0 else 'Z',solid=True)
        [lo(c,xa,0,z+kk*DW,xa+.05 if sd>0 else xb-.0,H,z+kk*.75,T,f='X'+('z' if kk>0 else 'Z'),solid=True) if sd>0 else lo(c,xb-.05,0,z+kk*DW,xb,H,z+kk*.75,T,f='x'+('z' if kk>0 else 'Z'),solid=True) for kk in(-1,1)];lo(c,xa if sd>0 else xb-.05,DH,z-DW,xa+.05 if sd>0 else xb,H,z+DW,T,f='yX' if sd>0 else 'yx',solid=False)
        lo(c,(d-sd*.35),1.1,z-.7,d,1.13,z+.7,P['ME'],solid=False);[lo(c,min(d-sd*.32,d-sd*.05),1.13,z+a_,max(d-sd*.32,d-sd*.05),1.13+hh,z+a_+.22,cc,solid=False) for a_,hh,cc in((-.6,.22,(.40,.36,.26)),(-.25,.16,(.26,.30,.36)),(.2,.26,(.36,.24,.20)))]
        lo(c,O+sd*2.02,2.2,z-.04,O+sd*2.08,2.26,z+.04,P['ME'],solid=False);door(nm,O+sd*.95,-sd,z,(.50,.50,.46),'long')
    q=part('l_end','long',(O-.45,0,-19.95),dyn=True);[lo(l,O+kk*.45,0,-20,O+kk*.54,DH+.08,-19.940,P['TR'],solid=False) for kk in(-1,1)];lo(l,O-.45,DH,-20,O+.45,DH+.09,-19.940,P['TR'],solid=False);lo(q,O-.448,.008,-19.964,O+.448,DH-.002,-19.932,doorface((.30,.11,.10),.22));box(q,(O+.36,1.0,-19.90),(.05,.02,.025),(.5,.4,.18))
    q=part('l_black','void',(O,0,-20),dyn=True);lo(q,O-.45,0,-20,O+.45,DH,-19.966,P['BK'],f='Z')
    person()
CH=dict(hall=('moon','near','far','kit'),kitchen=('moon','kit','fridge','near'),study=('moon','study','crt','far'),bedroom=('moon','bed','night','far'),long=('moon','l1','l2','l3'),closet=('moon','l1','l2','l3'))
BACK=dict(d_study='study',d_bed='bed')
DIRS=dict(x=(0,-1),X=(0,1),y=(1,-1),Y=(1,1),z=(2,-1),Z=(2,1))
def faces():
    F=[]
    for q in B:
        for ch in q['f']:
            a,s=DIRS[ch];ax=[(2,1),(0,2),(0,1)][a];n=np.zeros(3);n[a]=s;hu,hv=q['h'][ax[0]],q['h'][ax[1]]
            if hu*hv<=0:continue
            U=np.zeros(3);V=np.zeros(3);U[ax[0]]=1;V[ax[1]]=1
            if np.dot(np.cross(U,V),n)<0:U=-U                       # рисунок слева направо, если смотреть снаружи
            c=n*q['h'];F.append(dict(q=q,n=q['r']@n,o=q['c']+q['r']@(c-U*hu-V*hv),U=q['r']@U,V=q['r']@V,w=2*hu,h=2*hv))
    return F
def inside(p,q):d=q['r'].T@(p-q['c']);return np.all(abs(d)<=q['h']+1e-5)
GRID=(.5,.004,.996,.03,.97,.15,.85,.25,.75,.35,.65)
def main():
    build();spp=int(sys.argv[1]) if len(sys.argv)>1 else 64;F=faces();keep=[]
    st=[q for q in B if not PART[q['p']]['dyn']]
    for f in F:                                                      # грани, целиком спрятанные в других коробках, не нужны
        if f['q']['keep']:keep.append(f);continue
        me=f['q'];own=st if not PART[me['p']]['dyn'] else [q for q in B if q['p']==me['p']];hid=True
        for a in GRID:
            for b in GRID:
                if not hid:break
                p=f['o']+f['U']*f['w']*a+f['V']*f['h']*b+f['n']*.002
                if hid and not any(q is not me and inside(p,q) for q in own):hid=False
        if not hid:keep.append(f)
    print('коробок',len(B),'граней',len(F),'нужно',len(keep))
    for f in keep:
        g=f['q']['glow'] or PART[f['q']['p']]['grp'] in('void','glow','screen');big=max(f['w'],f['h'])
        f['tw'],f['th']=(1,1) if g and PART[f['q']['p']]['grp']=='glow' else (max(1,math.ceil(f['w']*RL-1e-6)),max(1,math.ceil(f['h']*RL-1e-6)));f['g']=g
    pad=2;keep.sort(key=lambda f:(-f['th'],-f['tw']));
    for size in((512,512),(768,512),(640,640),(768,640),(784,640),(768,768),(832,768),(896,768),(896,896),(1024,1024)):
        x=y=row=0;ok=True
        for f in keep:
            w,h=f['tw']+2*pad,f['th']+2*pad
            if x+w>size[0]:x=0;y+=row;row=0
            if y+h>size[1]:ok=False;break
            f['x'],f['y']=x+pad,y+pad;x+=w;row=max(row,h)
        if ok:break
    LW,LH=size;print('лист света',size,'занято до',y+row,'лист цвета',(LW*K,LH*K))
    # точки света (с полями: за краем грани берём ближайшую точку на ней)
    pts=[];at=[];col=np.zeros((LH*K,LW*K,3))
    for f in keep:
        q=f['q'];pr=PART[q['p']];w,h=f['tw'],f['th']
        k=K;X,Y=np.meshgrid(np.arange(-pad*k,(w+pad)*k),np.arange(-pad*k,(h+pad)*k));u=(np.clip(X,0,w*k-1)+.5)/(w*k)*f['w'];v=(np.clip(Y,0,h*k-1)+.5)/(h*k)*f['h']
        c=q['tex'](u,v,f['w'],f['h'],int(abs(f['o'].sum())*37)%97);ys=(f['y']+h)*k-1-Y;xs=f['x']*k+X;col[ys,xs]=np.clip(c,0,1)
        if f['g']:continue
        X,Y=np.meshgrid(np.arange(-pad,w+pad),np.arange(-pad,h+pad));u=(np.clip(X+.5,.35,w-.35))/w*f['w'];v=(np.clip(Y+.5,.35,h-.35))/h*f['h']
        p=f['o']+f['U']*u[...,None]+f['V']*v[...,None]+f['n']*.004;ch=[SETS[a] for a in CH[pr['grp']]]
        if q['p'] in BACK:ch[3]=SETS[BACK[q['p']]]
        m=p.reshape(-1,3);N=len(m);pts.append(np.concatenate([m,np.tile(f['n'],(N,1)),np.full((N,1),pr['i'] if pr['dyn'] else 0),np.tile(ch,(N,1))],1).astype(np.float32));at.append(((f['y']+h-1-Y).ravel(),(f['x']+X).ravel()))
    pts=np.concatenate(pts);print('точек света',len(pts))
    bx=[];lampE=set()
    for q in B:
        pr=PART[q['p']];
        if not q['cast']:continue
        smp=q['alb'] if q['alb'] is not None else float(np.mean(q['tex'](np.full((3,3),.21),np.linspace(.1,.4,9).reshape(3,3),.5,.5,1)))
        dyn=0 if not pr['dyn'] or q['e']>0 else pr['i'];bx.append([*q['c'],*q['h'],*q['r'][:,0],*q['r'][:,1],*q['r'][:,2],min(.8,smp),q['e'],dyn,q['set'],0])
    with open('/tmp/bake.in','wb') as o:o.write(struct.pack('<4i',len(bx),len(pts),spp,0));o.write(np.array(bx,'<f4').tobytes());o.write(pts.astype('<f4').tobytes())
    subprocess.run(['gcc','-O3','-march=native','-ffast-math','-fopenmp',HERE+'/bake.c','-o','/tmp/bake','-lm'],check=True);'reuse' in sys.argv or subprocess.run(['/tmp/bake','/tmp/bake.in','/tmp/bake.out'],check=True)
    E=np.fromfile('/tmp/bake.out','<f4').reshape(-1,4);L=np.zeros((LH,LW,4));i=0
    for (ys,xs) in at:L[ys,xs]=E[i:i+len(ys)];i+=len(ys)
    np.save('/tmp/light.npy',L)
    # мягко убрать зерно: медиана внутри грани
    for f in keep:
        if f['g']:continue
        a=slice(f['y']-pad,f['y']+f['th']+pad),slice(f['x']-pad,f['x']+f['tw']+pad);t=L[a];p=np.pad(t,((1,1),(1,1),(0,0)),'edge');w=np.lib.stride_tricks.sliding_window_view(p,(3,3),(0,1)).reshape(*t.shape,9);med=np.median(w,-1);t=np.where(t.sum(-1,keepdims=True)>med.sum(-1,keepdims=True)*1.35+.002,med,t);p=np.pad(t,((1,1),(1,1),(0,0)),'edge');w=np.lib.stride_tricks.sliding_window_view(p,(3,3),(0,1)).reshape(*t.shape,9);L[a]=.5*med+.5*w.mean(-1)
    # точки внутри других коробок берут свет соседей, а торцы (их при выпечке закрывал косяк) — свет большой грани
    off=pts[:,6]==0;bad=np.zeros(len(pts),bool)
    for q in B:
        if PART[q['p']]['dyn'] or not q['cast']:continue
        d=(pts[:,:3]-q['c'])@q['r'];bad|=off&np.all(abs(d)<q['h']-2e-4,1)
    M=np.zeros((LH,LW),bool);i=0
    for (ys,xs) in at:M[ys,xs]=bad[i:i+len(ys)];i+=len(ys)
    best={};print('спрятано точек',bad.sum())
    for f in keep:
        if f['g']:continue
        a=slice(f['y']-pad,f['y']+f['th']+pad),slice(f['x']-pad,f['x']+f['tw']+pad);t,m=L[a],M[a].copy()
        if m.all():f['dead']=1;continue
        while m.any():
            s=np.zeros_like(t);n=np.zeros(m.shape)
            for dy,dx in((0,1),(0,-1),(1,0),(-1,0)):
                r=np.roll(~m,(dy,dx),(0,1));v=np.roll(t,(dy,dx),(0,1))
                if dy:r[0 if dy>0 else -1]=False
                else:r[:,0 if dx>0 else -1]=False
                s+=v*r[...,None];n+=r
            g=m&(n>0);t[g]=s[g]/n[g][:,None];m&=~g
        k=id(f['q']);v=t.mean((0,1));best[k]=max(best.get(k,v),v,key=lambda x:x.sum()) if min(f['w'],f['h'])>=.03 else best.get(k,v*0)
    for f in keep:
        if f['g'] or id(f['q']) not in best:continue
        door=f['q']['p'].startswith('d_') or f['q']['p']=='l_end'
        if f.get('dead') or min(f['w'],f['h'])<(.06 if door else .03):a=slice(f['y']-pad,f['y']+f['th']+pad),slice(f['x']-pad,f['x']+f['tw']+pad);L[a]=np.maximum(L[a],.55*best[id(f['q'])])
    print('ярче 4:',(L>4).mean((0,1)));A=np.sqrt(np.clip(L/4,0,1));os.makedirs(OUT+'textures/house',exist_ok=True);os.makedirs(OUT+'house',exist_ok=True)
    Image.fromarray((np.clip(A,0,1)*255+.5).astype(np.uint8),'RGBA').save(OUT+'textures/house/light.png');Image.fromarray((col**(1/2.2)*255+.5).astype(np.uint8)).save(OUT+'textures/house/color.png')
    # сетка
    for f in keep:
        o,U,V=f['o'],f['U']*f['w'],f['V']*f['h'];u0,u1=f['x']/LW,(f['x']+f['tw'])/LW;v0,v1=(f['y']+f['th'])/LH,f['y']/LH;PART[f['q']['p']]['q'].append((np.array((o,o+U,o+U+V,o+V)),(u0,v0,u1,v1) ))
    GR=['hall','kitchen','study','bedroom','long','closet','glow','void','screen','skin'];o=struct.pack('>ii',0x484F5553,len(PART));tri=0
    for n,p in PART.items():
        pv=np.array(p['pivot'],float);vs=[]
        for P4,uv in p['q']:
            u0,v0,u1,v1=uv
            if p['grp']=='skin':v0,v1=v1,v0
            UV=((u0,v0),(u1,v0),(u1,v1),(u0,v1));tri+=2
            for i in(0,1,2,0,2,3):vs+=[*(P4[i]-(pv if p['dyn'] else 0)),*UV[i]]
        nb=n.encode();o+=struct.pack('>H',len(nb))+nb+struct.pack('>b3fi',GR.index(p['grp']),*(pv if p['dyn'] else (0,0,0)),len(vs)//5)+np.array(vs,'>f4').tobytes()
    so=[]
    for q in B:
        if not q['solid']:continue
        P8=np.array([q['c']+q['r']@(q['h']*np.array((a,b,c))) for a in(-1,1) for b in(-1,1) for c in(-1,1)]);lo_,hi=P8.min(0),P8.max(0)
        if lo_[1]<1.6 and hi[1]>.2:so+=[lo_[0],lo_[2],hi[0],hi[2]]
    o+=struct.pack('>i',len(so)//4)+np.array(so,'>f4').tobytes();open(OUT+'house/house.bin','wb').write(o);print('деталей',len(PART),'треугольников',tri,'стен',len(so)//4,'байт',len(o))
if __name__=='__main__':main()
