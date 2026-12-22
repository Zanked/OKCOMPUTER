"""Картинки «Бомберов»: логотип с котобомбой вместо «О», режимы, карты, шапки, эмоции, значки."""
from uikit import *
from bombers_things import *
S={};PAW={}
# ---------------------------------------------------------------- логотип
def logo(word,cell=.25):
    q=Scene((0,1.3,13.2),0,-.06,50);q.f=13.2*20;side=flat('8A2A2C');w=len(word)*8-1;x0=-w*cell/2;yb=0
    for k,ch in enumerate(word):
        if ch in'ОO':continue
        m=np.asarray(G['p8',ch][0])[...,3]>0;on=lambda y,x:0<=y<10 and 0<=x<8 and m[y,x]
        lift=.12*math.sin(k*1.7)
        for y,x in zip(*np.where(m)):
            a=x0+(k*8+x)*cell;b=yb+lift+(9-y)*cell;t_=(y-2)/7;fc=flat(mix('FFE27A','FF7A3C',max(0,min(1,t_*1.15))));q.box(a,b,-.44,a+cell,b+cell,.36,side,front=fc,top=flat('FFF0D0'),skip=''.join(s for s,v in(('t',on(y-1,x)),('b',on(y+1,x)),('w',on(y,x-1)),('e',on(y,x+1))) if v),k=16)
            if not on(y-1,x):q.box(a,b+cell*.74,.36,a+cell,b+cell,.38,flat('FFFDF0'))
    z=nw();bomb(z,SEATC[3]);[tailp(z,SEATC[3],j) for j in range(4)];p=nw();spark(p,0);put(z,p,TAILP[4],k=1.15);put(q,z,(x0+(8+3.4)*cell,-.36,.1),ry(-.16)@rx(.05),2.62)
    q.render(ext=8,cen=(0,1,0),ao=.45,aor=.35,bloom=.4,sun=(-.45,.85,.75));m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=crop(Image.fromarray(a,'RGBA'))
    im=outline(outline(im,'FFFFFF'),INK);sh=Image.new('RGBA',(im.width+3,im.height+3),(0,0,0,0));k=Image.new('RGBA',im.size,(30,18,60,150));sh.paste(k,(3,3),im);sh.alpha_composite(im);return sh
S['BOMBERS_LOGO_RU']=logo('БОМБЕРЫ');S['BOMBERS_LOGO_EN']=logo('BOMBERS')
# ---------------------------------------------------------------- карты: кадр арены с ящиками
def shot(m,i):
    s=nw();ARENA[m](s);r=random.Random(i+2);bc=(5,4)
    for y in range(9):
        for x in range(11):
            if (y%2 and x%2) or min(x,10-x)+min(y,8-y)<=1 or x==bc[0] and abs(y-bc[1])<3 or y==bc[1] and abs(x-bc[0])<4 or r.random()<.52:continue
            g=nw();crate(g,m,(x*7+y)%2);put(s,g,(X(x),0,Z(y)))
    for d,(dx,dz,a) in enumerate(((1,0,0),(-1,0,math.pi),(0,1,-math.pi/2),(0,-1,math.pi/2))):
        for k in(1,2) if dz else(1,2,3):
            g=nw();blast(g,m,'e' if k==(2 if dz else 3) else 'h');put(s,g,(dx*k,0,dz*k),ry(a))
    g=nw();blast(g,m,'c');put(s,g)
    bg=sky_orbit()[30:350,40:520] if m=='orbit' else np.tile(rgb('120C30'),(H,W,1));s.render(bg=bg,ext=13,cen=(0,0,-1),sm=2000,bloom=.4,**{k:v for k,v in BL[m].items() if k!='bounce'})
    return Image.fromarray(np.clip(s.img,0,255).astype('uint8')).crop((45,8,435,268)).resize((84,56),Image.LANCZOS).convert('RGBA')
for i,m in enumerate(ST):S[f'ARENA_{i}']=shot(m,i)
# ---------------------------------------------------------------- шапки на голове котика
def head(i):
    def f(q):
        c=nw();c.cat((0,0,0),scale=2/32,T=catT(COATS[i%4],WHO_[i%4]),hide=('lids','parcel','scooter')+(('cap',) if i else ()),only=['head','ear_l','ear_r','cap']);h=nw()
        if i:
            g=nw();hat(g,i)
            if i==10:p=nw();propel(p);put(g,p,(0,4.4,0),ry(.5))
            put(h,g,(0,26,-.5),ry(math.pi),1);put(c,h,(0,0,0),N3,2/32)
        put(q,c,(0,-1.0,0),ry(math.pi+.38))
    return icon(f,size=34,span=1.36,cy=.44,pitch=-.16,out='3A2A5C')
WHO_=('food','games','tools','food')
for i in range(HATS):S[f'HAT_{i}']=head(i)
# ---------------------------------------------------------------- режимы: бомба, две лапы, рыбка, капля краски, пылесос
BM=[(['......##..y.','.....#..#yyy','...####...y.','..######....','.########...','##w##w####..','##k##k####..','##########..','.########...','..######....'],{'#':'4A3A7A','w':'FFFFFF','k':'FF8AD8','y':'FFD23F'}),
 (['.oo.oo..bb.bb.','oooooooobbbbbb','.oo.oo..bb.bb.','..ooo....bbb..','.ooooo..bbbbb.','.ooooo..bbbbb.','..o.o....b.b..'],{'o':'FF8A3C','b':'5AA8F2'}),
 (['...yyyy....o','..yyyyyy..oo','.yywyyyyyooo','yyykyyyyyyo.','.yyyyyyyyooo','..yyyyyy..oo','...yyyy....o'],{'y':'FFD23F','o':'F29A1F','k':'3A2A10','w':'FFFFFF'}),
 (['.....p......','....ppp.....','...ppppp....','..pppppppb..','..pwppppbbb.','..pwpppbbbbb','..pppppbwbbb','...ppp.bwbbb','........bbb.'],{'p':'FF7AB0','b':'5AA8F2','w':'FFFFFF'}),
 (['....######....','..##rrrrrr##..','.#rkkrrrrkkr#.','#rrwkrrrrkwrr#','#rrkkrrrrkkrr#','#yyyyyyyyyyyy#','.#rrrrrrrrrr#.','..##########..'],{'#':'5A1828','r':'E0566A','k':'2A1A2C','w':'FF8A8A','y':'FFC94A'})]
for i,(r,p) in enumerate(BM):S[f'BMODE_{i}']=outline(art(r,p),'FFFFFF')
# ---------------------------------------------------------------- лица, звёздочки, значки в плашках
F_=['##....##','#p#..#p#','########','##k##k##','##k##k##','#rwnnwr#','.######.']
for i,(a,b) in enumerate((('F2A05A','FFE3C4'),('9AA6BC','E6ECF6'),('F6E6D0','FFFFFF'),('5E5680','FFFFFF'))):S[f'BFACE_{i}']=art(F_,{'#':a,'p':'FFB3C6','k':'2A1A3C' if i<3 else 'FFE27A','w':b,'n':'FF8FA8','r':'FF9AB4'}).resize((16,14),0)
st=['...#...','#######','.#####.','.##.##.'];S['WIN_ON']=art(st,{'#':'FFD23F'});S['WIN_OFF']=art(st,{'#':'5A4878'})
for i,k in enumerate((0,1,2,3,4,5,7)):r,p,_=IC[k];p=dict(p);p['#']='9A86D8' if k==0 else p.get('#','FFFFFF');S[f'STAT_{i}']=art(r,p)
S['BOT']=art(['....#....','.#######.','.#w###w#.','.#k###k#.','##.....##','.#######.','..#...#..'][0:7],{'#':'9AA8C8','w':'FFFFFF','k':'5CE8F2'});S['FRIENDS']=art(['#...#.#...#','#####.#####','#.#.#.#.#.#','#####.#####','.###...###.'],{'#':'FFFFFF'})
S['SKULL']=art(['.#####.','#######','#.###.#','#######','.##.##.','.#.#.#.'],{'#':'FFFFFF'})
# ---------------------------------------------------------------- эмоции: мордочки 15x14
def emo(eyes_,mouth,extra=(),fur='FFC24A',dark='D98A1E'):
    p=Px(15,14);p.art(0,0,['.##.........##.','.###.......###.','.#p##.....##p#.','.#############.','###############','###############','###############','###############','###############','###############','.#############.','..###########..','....#######....'],{'#':fur,'p':'FF9AB4'})
    for x,y,c in eyes_:p.p(x,y,c)
    for x,y,c in mouth:p.p(x,y,c)
    for x,y,c in extra:p.p(x,y,c)
    return outline(p.im,INK)
K_='3A2230';W_='FFFFFF';R_='E8384C'
line=lambda pts,c=K_:[(x,y,c) for x,y in pts]
S['EMO_0']=emo(line([(3,6),(4,5),(5,6),(9,6),(10,5),(11,6)]),line([(5,8),(6,9),(7,8),(8,9),(9,8)]),[(2,8,'FF9AB4'),(12,8,'FF9AB4')])
S['EMO_1']=emo(line([(3,5),(4,6),(3,7),(11,5),(10,6),(11,7)]),line([(5,8),(6,8),(7,8),(8,8),(9,8)],K_)+line([(5,9),(6,9),(7,9),(8,9),(9,9)],R_)+line([(6,10),(7,10),(8,10)],K_),[(1,7,'6FC3F2'),(1,8,'6FC3F2'),(13,7,'6FC3F2'),(13,8,'6FC3F2')])
S['EMO_2']=emo([(x,y,R_) for x0 in(2,9) for x,y in((x0,5),(x0+2,5),(x0,6),(x0+1,6),(x0+2,6),(x0+3,5) if 0 else (x0+1,7))],line([(5,9),(6,10),(7,10),(8,10),(9,9)]),[(1,8,'FF9AB4'),(13,8,'FF9AB4')])
S['EMO_3']=emo(line([(3,4),(4,5),(5,6),(11,4),(10,5),(9,6),(4,7),(10,7)]),line([(5,10),(6,9),(7,9),(8,9),(9,10)]),fur='FF7A5A')
S['EMO_4']=emo([(x,y,W_) for x0 in(3,9) for x in(x0,x0+1,x0+2) for y in(5,6,7)]+line([(4,6),(10,6)]),line([(6,9),(7,9),(8,9),(6,10),(8,10),(7,10),(6,11),(7,11),(8,11)]),fur='9AC8F2')
S['EMO_5']=emo(line([(3,6),(4,6),(5,6),(9,6),(10,6),(11,6)]),line([(5,10),(6,9),(7,9),(8,9),(9,10)]),[(x,y,'5AB4F2') for x in(4,10) for y in(7,8,9,10)])
# ---------------------------------------------------------------- справка
key=lambda c:(lambda p:(p.r(0,0,11,12,INK),p.r(1,1,9,9,'FFFFFF'),p.r(1,10,9,1,'C9BFE0'),p.text(2,2,c,INK),p)[-1].im)(Px(11,12))
def wasd():
    im=Image.new('RGBA',(35,25),(0,0,0,0));im.alpha_composite(key('W'),(12,0))
    for i,c in enumerate('ASD'):im.alpha_composite(key(c),(i*12,13))
    return im
S['H_WASD']=wasd();S['H_E']=key('E')
if __name__=='__main__':
    x=y=4;h=0;B_=Image.new('RGBA',(520,420),(120,110,150,255))
    for k,im in S.items():
        if x+im.width>516:x=4;y+=h+4;h=0
        B_.alpha_composite(im,(x,y));x+=im.width+4;h=max(h,im.height)
    B_.resize((1560,1260),0).save('/tmp/rb/s.png')
