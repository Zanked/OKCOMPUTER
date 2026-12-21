"""Картинки «Под крышкой»: логотип-вывеска с лампочками, галочка, пятно света, значки справки, рыжая лапа."""
from lids_scene import *
from uikit import *
from paw import paw_sprite
S={}
# ---------------------------------------------------------------- логотип: буквы вечерней вывески, рядом крышка-котик
def sign(l1,l2,x1,lid,cell=.25):
    q=Scene((0,2.05,13.2),0,-.118,2*math.degrees(math.atan(H/2/(13.2*20))));q.f=13.2*20;side=flat('B23A6E')
    def word(t,yb,cx,seed):
        ms=[np.asarray(G['p8',c][0])[...,3]>0 if c!=' ' else np.zeros((10,8),bool) for c in t];w=len(t)*8-1;x0=-w*cell/2+cx
        for k,m in enumerate(ms):
            on=lambda y,x:0<=y<10 and 0<=x<8 and m[y,x]
            for y,x in zip(*np.where(m)):
                a=x0+(k*8+x)*cell;b=yb+(9-y)*cell;t_=(y-2)/7;fc=flat(mix('FFE7A0','FF8FBC',max(0,min(1,t_*1.1))))
                q.box(a,b,-.40,a+cell,b+cell,.34,side,front=fc,top=flat('FFD0E4'),skip=''.join(s for s,v in(('t',on(y-1,x)),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
                up=not on(y-1,x)
                if up:q.box(a,b+cell*.74,.34,a+cell,b+cell,.36,flat('FFF8DC'))
                if (x+y+k)%2==0 and not up:q.ball(.052,flat('FFFBE0'),n=6,m=4,o=(a+cell/2,b+cell/2,.36),emi=1.12,cast=False)
    word(l1,.62,x1,2);word(l2,-1.55,0,5)
    if lid:
        x,y,k,tl=lid;z=Scene((0,0,0),0,0,40);dome(z,k*LK);lear(z,-1,k*LK);lear(z,1,k*LK);lface(z,'happy',k*LK);M=rz(tl)@rx(.10)
        for P,UV,ti,n,e,al,two,cast in z.polys:q.poly(P@M.T+np.array([x,y,.1]),UV,z.tx[ti],M@n,e,al,two,cast)
        cupcake(q,(x-.05,.62,.0),'FF9CC0',1.42)
    q.render(ext=8,cen=(0,.5,0),ao=.45,aor=.35,bloom=.55,sun=(-.45,.85,.75));m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(a,'RGBA'))
    im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(30,18,60,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
S['LIDS_LOGO_RU']=sign('ПОД','КРЫШКОЙ',-1.75,(2.75,1.74,2.35,-.16));S['LIDS_LOGO_EN']=sign('UNDER','THE LID',-1.35,(5.05,1.74,2.35,-.16))
# ---------------------------------------------------------------- мелочи
S['BADGE']=art(['.#######.','#ggggggw#','#gggggww#','#wgggwwg#','#wwgwwgg#','#gwwwggg#','#ggwgggg#','.#######.'],{'#':'2F7A4A','g':'5FCB7C','w':'FFFFFF'})
S['P_Z']=art(['#####','...#.','..#..','.#...','#####'],{'#':'FFFFFF'});S['P_NOTE']=art(['..###','..#.#','..#..','###..','###..'],{'#':'FFFFFF'})
def radial(w,h,f):
    im=Image.new('RGBA',(w,h),(0,0,0,0));px=im.load()
    for y in range(h):
        for x in range(w):px[x,y]=(255,255,255,int(255*max(0,min(1,f(x,y)))))
    return im
S['GLOW_R']=radial(24,24,lambda x,y:max(0,1-math.hypot(x-11.5,y-11.5)/12)**1.7)
BY=[[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]]
def spot(x,y):
    """дырка в темноте: прозрачно в середине, к краю темнеет ступеньками"""
    d=math.hypot(x-47.5,y-47.5)/47.5;t=max(0,min(1,(d-.52)/.46));t=t*t*(3-2*t);return min(1,math.floor(t*7+(BY[y%4][x%4]+.5)/16)/7)
S['SPOT']=radial(96,96,spot)
# ---- значки справки
def lidpic(face,dish=None,tilt=0,up=0):
    def f(q):
        def at(fn,p,M=np.eye(3)):
            z=Scene((0,0,0),0,0,40);fn(z)
            for P,UV,ti,n,e,al,two,cast in z.polys:q.poly(P@M.T+np.array(p,float),UV,z.tx[ti],M@n,e,al,two,cast)
        at(plate0,(0,0,0))
        if dish:at(dict(DISH)[dish],(0,.065,0))
        if face:at(lambda z:(dome(z),lear(z,-1),lear(z,1),lface(z,face)),(tilt*.6,.055+up,-up*.2),rx(-.3*bool(up))@rz(-tilt))
    return f
S['H_LID']=crop(icon(lidpic('sleep'),30,1.32,.26,pitch=-.42,lamp=None));S['H_PAIR']=crop(icon(lidpic(None,'cup'),22,1.22,.40,pitch=-.42));S['H_COFFEE']=crop(icon(lidpic(None,'cof'),20,1.2,.18,pitch=-.5));S['H_BELL']=crop(icon(lidpic(None,'bell'),20,1.2,.2,pitch=-.42))
def thiefpic(q):q.cat((0,-.95,0),scale=2.6/32,yaw=math.pi+.25,T=masked(2),hide=('lids','parcel','scooter','cap','bag'),rot={'head':(.1,0,.1)},only=HED)
S['H_THIEF']=crop(icon(thiefpic,30,1.42,.74,pitch=-.12))
# ---------------------------------------------------------------- лапа
PAW={};im,t=paw_sprite('ginger',cuff=4.0,span=5.5,band='F29A3C');S['PAW_GINGER']=im;PAW['ginger']=(int(round(t[0])),int(round(t[1])))
if __name__=='__main__':
    w=max(i.width for i in S.values());o=Image.new('RGBA',(620,420),(120,110,140,255));x=y=h=0
    for n,i in S.items():
        if x+i.width>620:x=0;y+=h+4;h=0
        o.alpha_composite(i,(x,y));x+=i.width+4;h=max(h,i.height)
    o.resize((1240,840),0).save('/tmp/g4/_pv.png')
