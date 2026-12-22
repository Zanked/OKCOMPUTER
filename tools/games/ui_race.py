"""Картинки «Кото-ралли»: логотип, трассы, режимы, предметы, кузова, колёса, шапки, лица. Кадры трасс в art/ делает
проверочная программа race.Thumbs."""
from uikit import *
from race_items import *
import struct
S={};PAW={}
def sc():return Scene((0,0,0),0,0,40)
# ---------------------------------------------------------------- логотип: две строки и карт
def logo(a,b,cell=.25):
    q=Scene((0,1.3,13.2),0,-.06,50);q.f=13.2*20
    def word(w_,x0,yb,c0,c1,side,wheels=''):
        for k,ch in enumerate(w_):
            if ch in wheels:
                z=sc();wheel(z,(1,2)[w_[:k].count(ch)%2])
                for P,UV,ti,n,e,al,two,cast in z.polys:M=ry(-math.pi/2);q.poly((P*np.array([.55,.92,.92]))@M.T+V3(x0+(k*8+3.5)*cell,yb+4.4*cell,0),UV,z.tx[ti],M@n,e,al,two,cast)
                continue
            if ch=='-':continue
            m=np.asarray(G['p8',ch][0])[...,3]>0;on=lambda y,x:0<=y<10 and 0<=x<8 and m[y,x];lift=.10*math.sin(k*1.7)
            for y,x in zip(*np.where(m)):
                a_=x0+(k*8+x)*cell;b_=yb+lift+(9-y)*cell;t_=(y-2)/7;fc=flat(mix(c0,c1,max(0,min(1,t_*1.15))));q.box(a_,b_,-.44,a_+cell,b_+cell,.36,flat(side),front=fc,top=flat(lt(c0,.6)),skip=''.join(s for s,v in(('t',on(y-1,x)),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
                if not on(y-1,x):q.box(a_,b_+cell*.74,.36,a_+cell,b_+cell,.38,flat('FFFFFF'))
    W2=len(b)*8*cell;word(a,-W2/2-.6,1.45,'FFF0A0','FF8A3C','9A2A3C','ОO');word(b,-W2/2-.6,-.85,'C8F4FF','4A8CFF','24309A')
    # клетчатая лента под словами
    n=int((W2+1.6)/.30)
    for i in range(n):
        for j in range(2):q.box(-W2/2-1.0+i*.30,-1.42+j*.24,-.30,-W2/2-.70+i*.30,-1.18+j*.24,.05,flat('FFFFFF' if (i+j)%2 else '2A2440'))
    z=sc();show(z,0,0,0,0,0,(0,0,0),0,.35)
    M=ry(math.pi+.62)
    for P,UV,ti,n_,e,al,two,cast in z.polys:q.poly((P*2.05)@M.T+V3(W2/2+.35,1.02,1.2),UV,z.tx[ti],M@n_,e,al,two,cast)
    q.render(ext=9,cen=(0,1,0),ao=.45,aor=.35,bloom=.35,sun=(-.45,.85,.75));m=q.z<1e8;r=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(r,'RGBA'));im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(30,18,60,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
S['RACE_LOGO_RU']=logo('КОТО-','РАЛЛИ');S['RACE_LOGO_EN']=logo('CAT-','RALLY')
# ---------------------------------------------------------------- трассы: кадр и линия для маленькой карты
for i in range(6):S[f'RMAP_{i}']=Image.open(HERE+f'art/art_race_map_{i}.png').convert('RGB').crop((30,30,450,310)).resize((84,56),Image.LANCZOS).convert('RGBA')
def line(i):
    """та же раскладка, что в race.Hud: дорога вписана в 62x46 с полями"""
    b=open(REPO+f"src/games/resources/assets/retrotech_games/race/{('coast','table','snow','neon','mine','orbit')[i]}.trk",'rb').read();at=[4];rd=lambda f:(struct.unpack_from('>'+f,b,at[0])[0],at.__setitem__(0,at[0]+struct.calcsize(f)))[0];rd('f');ways=[]
    for _ in range(rd('b')):
        closed=rd('b');rd('b');rd('b');n=rd('i');rd('f');rd('f');rd('f');P=[]
        for k in range(n):x,y,z=rd('f'),rd('f'),rd('f');[rd('f') for _ in range(6)];[rd('b') for _ in range(4)];P.append((x,z))
        ways.append((closed,P))
    X=[p[0] for p in ways[0][1]];Z=[p[1] for p in ways[0][1]];k=min(62/(max(X)-min(X)),46/(max(Z)-min(Z)));cx,cz=(max(X)+min(X))/2,(max(Z)+min(Z))/2;im=Image.new('RGBA',(70,54),(0,0,0,0));a=np.asarray(im).copy()
    def dot(x,z,r,c):
        u,v=35+(x-cx)*k,27+(z-cz)*k
        for yy in range(54):
            if abs(yy+.5-v)<=r:
                for xx in range(70):
                    if (xx+.5-u)**2+(yy+.5-v)**2<=r*r:a[yy,xx]=[int(q) for q in rgb(c)]+[255]
    for r,c,l in((2.4,'2A1F48',ways),(1.15,'9A8CC8',ways[1:]),(1.5,'FFFFFF',ways[:1])):
        for closed,P in l:
            for x,z in P:dot(x,z,r,c)
    x,z=ways[0][1][0];u,v=int(35+(x-cx)*k),int(27+(z-cz)*k);a[v,u-3:u+4]=[255,90,120,255];return Image.fromarray(a,'RGBA')
for i in range(6):S[f'RLINE_{i}']=line(i)
# ---------------------------------------------------------------- режимы: кубок, флаг, на вылет, рыбка, бомба, часы
RM=[(['.yyyyyyyyy.','yywyyyyyyyy','y.wyyyyyy.y','yywyyyyyyyy','.ywyyyyyyy.','..wyyyyyy..','...yyyyy...','....yyy....','.....y.....','...yyyyy...','..bbbbbbb..'],{'y':'FFC93C','w':'FFF6C8','b':'6A4AB8'}),
 (['kkwwkkwwkk.','kkwwkkwwkk.','wwkkwwkkww.','wwkkwwkkww.','kkwwkkwwkk.','kkwwkkwwkk.','p..........','p..........','p..........','p..........'],{'k':'3A2A5C','w':'F6F0FF','p':'C98F55'}),
 (['.rr.....rr.','rppr...rppr','rrrrrrrrrrr','rrwwrrrwwrr','rrwkrrrwkrr','rrrrrkrrrrr','.rrkrrrkrr.','..rrkkkrr..','...rrrrr...'],{'r':'F2607A','p':'FFC0D0','w':'FFFFFF','k':'3A1A2C'}),
 (['...yyyy....o','..yyyyyy..oo','.yywyyyyyooo','yyykyyyyyyo.','.yyyyyyyyooo','..yyyyyy..oo','...yyyy....o'],{'y':'FFD23F','o':'F29A1F','k':'3A2A10','w':'FFFFFF'}),
 (['......##..y.','.....#..#yyy','...####...y.','..######....','.########...','##w##w####..','##k##k####..','##########..','.########...','..######....'],{'#':'4A3A7A','w':'FFFFFF','k':'FF8AD8','y':'FFD23F'}),
 (['....bbb....','.....b.....','..bbbbbbb..','.bwwwwwwwb.','bwwwwkwwwwb','bwwwwkwwwwb','bwwwwkkkwwb','bwwwwwwwwwb','bwwwwwwwwwb','.bwwwwwwwb.','..bbbbbbb..'],{'b':'3E8CD8','w':'FFFFFF','k':'E2455A'})]
for i,(r,p) in enumerate(RM):S[f'RMODE_{i}']=outline(art(r,p),'FFFFFF')
# ---------------------------------------------------------------- предметы 26x26
def bottle(s,c,cap,leaf=False):
    s.frus(.24,.26,0,.44,flat(c),None,n=12);s.frus(.26,.12,.44,.62,flat(c),None,n=12);s.frus(.12,.12,.62,.76,flat(c),None,n=12);s.frus(.15,.15,.74,.86,flat(cap),flat(lt(cap,.4)),n=12);s.frus(.268,.268,.10,.34,flat('FFFFFF' if leaf else '5AB4F2'),None,n=12)
    if leaf:quad(s,[(-.16,.36,.27),(.16,.36,.27),(.16,.08,.27),(-.16,.08,.27)],Px(9,9).art(1,1,['...g...','.g.g.g.','.ggggg.','ggggggg','.ggggg.','..ggg..','...g...'],{'g':'2E9A4A'}).t(),(0,0,1))
    else:quad(s,[(-.15,.35,.27),(.15,.35,.27),(.15,.09,.27),(-.15,.09,.27)],paw_t('FFFFFF',None,9,1),(0,0,1))
def nose(p,l=.0):
    """указка: корпус и луч"""
    p.rod((-.36,.12,.1),(.10,.40,0),.10,flat('5A5080'));p.rod((.06,.375,.01),(.17,.44,-.01),.085,flat('FFC93C'));p.rod((.17,.44,-.01),(.62,.72,-.1),.03,flat('FF3A4A'),emi=1.3);p.ball(.09,flat('FF5A6E'),n=8,m=5,o=(.62,.72,-.1),emi=1.3);p.box(-.16,.32,-.06,-.02,.40,.06,flat('F2455A'))
def shout(p):
    """котик кричит «мяу»"""
    c=sc();c.cat((0,0,0),scale=1.45/32,T=eyes(CATS['ginger'],3),hide=('lids','parcel','scooter','cap'),only=['head','ear_l','ear_r']);put_(p,c,(-.12,-.62,0),ry(math.pi+.45))
    for i,r in enumerate((.42,.60)):
        for j in range(5):a0,a1=-.8+j*.32,-.8+(j+1)*.32;p.rod((.10+r*math.cos(a0),.12+r*math.sin(a0),.3),(.10+r*math.cos(a1),.12+r*math.sin(a1),.3),.035,flat(('FFE27A','FF8AD8')[i]),emi=1.2)
def put_(p,q,o,M,k=1):
    for P,UV,ti,n,e,al,two,cast in q.polys:p.poly((P*k)@M.T+V3(*o),UV,q.tx[ti],M@n,e,al,two,cast)
def at(fn,*a,o=(0,0,0),yaw=0,k=1.):
    def f(p):q=sc();fn(q,*a);put_(p,q,o,ry(yaw),k)
    return f
IT=[None,(at(yarn,'FF7AB8',o=(0,.44,0)),1.06,.44),(at(mouse,yaw=math.pi*.72),1.25,.40),(at(bottle,'F8FBFF','3E9CF2'),1.06,.44),(at(bottle,'8CE89A','FFC93C',True),1.06,.44),(at(carton,yaw=.6,k=.5),1.40,.22),(shout,1.36,.10),(nose,1.24,.42),(at(vac,yaw=math.pi+.4,k=.52),1.36,.20)]
for i,t in enumerate(IT):S[f'RITEM_{i}']=icon(t[0],size=26,span=t[1],cy=t[2],pitch=-.34,out='3A2A5C') if t else outline(art(['.###.','##.##','...##','..##.','.....','..##.'],{'#':'8E82AE'}))
# ---------------------------------------------------------------- кузова: краска отдельно, чтобы красить в игре
def body(i):
    def f(which):
        def g(p):
            P,T=sc(),sc();BODY[i](At(P),At(T));M=ry(math.pi+.70)
            put_(p,P,(0,0,0),M);put_(p,T,(0,0,0),M)
            for sg in(-1,1):
                for x,y,z,r,w in((.49,.19,-.60,.19,.18),(.53,.25,.48,.25,.24)):
                    q=sc();wheel(q,0)
                    for P_,UV,ti,n,e,al,two,cast in q.polys:p.poly((P_*np.array([w,r,r])+V3(sg*x,y,z))@M.T,UV,q.tx[ti],M@n,e,al,two,cast)
            f.paint=len(P.polys)
        return g
    im=icon(f(0),size=46,span=2.3,cy=.36,pitch=-.42,out=None);n=f.paint
    # где краска: та же сцена, но всё, кроме краски, чёрное, а краска белая
    def mask(p):
        q=sc();f(0)(q)
        for j,(P_,UV,ti,nn,e,al,two,cast) in enumerate(q.polys):p.poly(P_,UV,flat('FFFFFF' if j<n else '000000'),nn,1,1,two,False)
    m=np.asarray(icon(mask,size=46,span=2.3,cy=.36,pitch=-.42,out=None,bloom=0))[...,0]>128;a=np.asarray(im).copy();pa=a.copy();pa[~m]=0;tr=a.copy();tr[m]=0;full=Image.fromarray(a,'RGBA');bb=full.getbbox();o=outline(full.crop(bb));on=np.asarray(o).copy();pp=Image.new('RGBA',o.size,(0,0,0,0));pp.paste(Image.fromarray(pa,'RGBA').crop(bb),(1,1));tt=on;ma=np.asarray(pp)[...,3]>0;tt[ma]=0;return pp,Image.fromarray(tt,'RGBA')
for i in range(8):S[f'RBODYP_{i}'],S[f'RBODYT_{i}']=body(i)
for i in range(6):S[f'RWHEEL_{i}']=icon(at(wheel,i,yaw=.95),size=26,span=2.5,cy=0,pitch=-.12,out='3A2A5C')
# ---------------------------------------------------------------- шапки на голове и лица
def head(i):
    def f(p):
        q=sc();c=(0,2,3,1,4,5,0,2)[i];driver(q,c,['head']+(['ear_l','ear_r'] if i else []))
        if i==0:onhead(q,helm_p);onhead(q,helm_t);onhead(q,helm_e,FUR[c])
        elif HATS[i]:cap(q,HATS[i])
        for P,UV,ti,n,e,al,two,cast in q.polys:
            t=q.tx[ti];M=ry(math.pi+.42);p.poly((P-V3(*HO))@M.T*1.4,UV,t*np.array([1.,.36,.46,1.],np.float32) if i==0 and t.shape[0]==1 and abs(float(t[0,0,0])-float(t[0,0,1]))<8 and float(t[0,0,0])<=240 else t,M@n,e,al,two,cast)
    return icon(f,size=34,span=1.36,cy=.44,pitch=-.16,out='3A2A5C')
for i in range(8):S[f'RHAT_{i}']=head(i)
F_=['##....##','#p#..#p#','########','##k##k##','##k##k##','#rwnnwr#','.######.'];FC=(('F2A05A','FFE3C4','2A1A3C'),('9AA6BC','E6ECF6','2A1A3C'),('F6E6D0','FFFFFF','2A1A3C'),('5E5680','FFFFFF','9CF27A'),('FFF6EE','FFFFFF','2A1A3C'),('34344E','5A5A78','FFC43A'))
for i,(a,b,k) in enumerate(FC):
    im=art(F_,{'#':a,'p':'FFB3C6','k':k,'w':b,'n':'FF8FA8','r':'FF9AB4'}).resize((16,14),0)
    if i==4:
        for x,y,c in((2,5,'F2A05A'),(3,5,'F2A05A'),(2,6,'F2A05A'),(12,4,'4A4462'),(13,4,'4A4462'),(13,5,'4A4462'),(6,4,'F2A05A'),(7,4,'F2A05A')):im.putpixel((x,y),Px.c(c))
    S[f'RFACE_{i}']=im
# ---------------------------------------------------------------- значки
S['MEDAL']=art(['rr.....rr','.rr...rr.','..rr.rr..','...rrr...','..#####..','.#######.','.##www##.','.##www##.','.##www##.','.#######.','..#####..'],{'r':'C8BCE4','#':'FFFFFF','w':'C8C0DC'})
def medal(c):
    """большая медаль: лента и диск с лапкой"""
    im=Image.new('RGBA',(30,40),(0,0,0,0));p=im.load();C=lambda h,k=1.:tuple(int(max(0,min(255,v*k))) for v in rgb(h))+(255,)
    for y in range(19):
        for x in range(8):
            for sg in(0,1):
                q=1+int(y*.52)+x;q=29-q if sg else q;p[q,y]=C('FFFFFF' if x in(3,4) else 'E8405C',1.-.012*y)
    for y in range(40):
        for x in range(30):
            dx=x-14.5;dy=y-27;d=math.hypot(dx,dy)
            if d<=11.6:
                k=1.12-.018*(dx+dy+8) if d>9 else 1.02-.012*(dx+dy);p[x,y]=C(c,k*(.86 if 8.2<d<=9.4 else 1.))
    for cx,cy,rx,ry in((14.5,30,4.2,3.4),(9.6,25.6,1.5,2.),(13,23.2,1.5,2.1),(16.4,23.2,1.5,2.1),(19.6,25.6,1.5,2.)):
        for y in range(40):
            for x in range(30):
                if ((x-cx)/rx)**2+((y-cy)/ry)**2<=1:p[x,y]=C(c,.62)
    return outline(crop(im),INK)
for i,c in enumerate(('FFD23F','DCE6F6','E8A468')):S[f'RMEDAL_{i}']=medal(c)
S['FLAG']=art(['kkwwkkww','kkwwkkww','wwkkwwkk','wwkkwwkk','p.......','p.......','p.......'],{'k':'3A2A5C','w':'FFFFFF','p':'FFFFFF'})
S['GHOST']=art(['..####..','.######.','##k##k##','##k##k##','########','########','##.##.##'],{'#':'DCEBFF','k':'3A2A5C'})
S['TURN']=art(['....##......','..####......','.###########','############','.###########','..####....##','....##....##','..........##','.....#######','.....######.'],{'#':'FFFFFF'})
S['BOLT']=art(['...##','..##.','.##..','#####','..##.','.##..','.#...'],{'#':'FFD23F'})
S['H_DRIFT']=art(['..kkkk......','.k....k.....','k.rrr..k....','k.rrrr.k..b.','..rrrrr..b.b','...rrr..b...','.....b.b..b.','....b.b.b...','...b...b....'],{'k':'6A5A9A','r':'F2455A','b':'5CC8F2'})
if __name__=='__main__':
    x=y=4;h=0;B_=Image.new('RGBA',(620,560),(120,110,150,255))
    for k,im in S.items():
        if x+im.width>616:x=4;y+=h+4;h=0
        B_.alpha_composite(im,(x,y));x+=im.width+4;h=max(h,im.height)
    B_.resize((1860,1680),0).save('/tmp/rc/s.png')
