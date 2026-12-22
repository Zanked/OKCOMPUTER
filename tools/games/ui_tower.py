"""Картинки «Башни котиков»: логотип с котами, мордочки, режимы, справка."""
from logo3 import *
from loafs import *
S={};PAW={}
def put(q,g,o=(0,0,0),M=N3,k=1):
    for P,UV,ti,n,e,a,two,cast in g.polys:q.poly((P*k)@M.T+np.array(o,float),UV,g.tx[ti],M@n,e,a,two,cast)
def cat(q,co,kind,o,side,look,k=1,M=N3):
    L,h,d=((2.5,1.0,1.28),(1.75,.82,1.10),(3.4,.92,1.22))[kind];g=Scene((0,0,0),0,0,40);loaf(g,co,L,h,d);hk=(1,.82,.98)[kind];hx=side*(L/2-.42*hk);chead(g,N3,(hx,h*.55,d/2+.1*hk),co,hk,look);p=Scene((0,0,0),0,0,40);pawpair(p,co);put(g,p,(hx,.09,d/2));t=Scene((0,0,0),0,0,40);tail(t,co,True);put(g,t,(-side*L/2*.94,h*.42,.1),np.diag([side,1.,1.]));put(q,g,o,M,k)
def logo(l1,l2):
    q=stage(18.5);letters(q,l1,1.9,.30,'FFE27A','FF8A3C','8A3A2C');letters(q,l2,-.95,.235,'FFFFFF','FFC2DC','A83A70',seed=2);w=len(l1)*8*.30/2
    cat(q,'grey',0,(-w-1.55,1.55,0),1,'happy',.86);cat(q,'ginger',1,(-w-1.5,2.42,.02),-1,'sleep',.86,rz(.05));cat(q,'cream',0,(w+1.6,1.55,0),-1,'open',.86);cat(q,'tux',1,(w+1.55,2.42,.02),1,'happy',.86,rz(-.05));return finish(q)
S['TOWER_LOGO_RU']=logo('БАШНЯ','КОТИКОВ');S['TOWER_LOGO_EN']=logo('CAT','TOWER')
CO=['ginger','grey','cream','tux','choco','calico','siam','snow','gold']
def head(co):
    """мини-мордочка 18x16"""
    c=COATS[co];p=Px(18,16);a,b,w=c['a'],c['b'],c['w'];el=c.get('m',b if co=='calico' else a);er=c.get('m',c.get('c',a))
    for ex,cc in((1,el),(13,er)):p.r(ex+1,0,2,1,cc).r(ex,1,4,4,cc).r(ex+1,2,2,2,c['ear'])
    p.r(2,4,14,11,a).r(1,5,16,9,a)
    if co=='calico':p.r(1,5,6,5,b).r(2,4,5,1,b).r(12,4,4,4,c['c']).r(13,5,4,3,c['c'])
    elif 'm' in c:p.r(6,8,6,6,c['m']).r(5,9,8,4,c['m'])
    elif co!='tux':p.r(6,4,1,2,b).r(8,4,2,3,b).r(11,4,1,2,b)
    if 'm' not in c:p.r(6,10,6,4,w).r(5,11,8,2,w)
    if co=='tux':p.r(8,5,2,5,w)
    for ex in(4,12):p.r(ex,7,2,3,c['eye'] if co in('tux','siam') else '2A1710').p(ex,7,'FFFFFF')
    p.r(8,10,2,1,'E8607E').r(8,12,2,1,'6A2A3A' if 'm' not in c else '1A1010').p(7,11,'6A2A3A').p(10,11,'6A2A3A');return outline(p.im,'2A1F48')
for i,co in enumerate(CO):S[f'THEAD_{i}']=head(co)
TM=[(['....##....','...####...','..######..','....##....','..######..','..#ww#w#..','.########.','.#w#ww##..','##########','##ww##ww##'],{'#':'FF9A5C','w':'FFE3C4'}),
 (['..yyyyyy..','.ywwwwwwy.','ywwwkwwwwy','ywwwkwwwwy','ywwwkkkwwy','ywwwwwwwwy','ywwwwwwwwy','.ywwwwwwy.','..yyyyyy..'],{'y':'FFD23F','w':'FFFFFF','k':'E8455E'}),
 (['#....bb...','##...bb.bb','##...bb.bb','##.#.bb.bb','####.bbbbb','####.bbbbb','####.bbbbb','####.bbbbb'],{'#':'FF7AB0','b':'5AA8F2'}),
 (['.oo.oo..bb.bb.','oooooooobbbbbb','.oo.oo..bb.bb.','..ooo....bbb..','.ooooo..bbbbb.','.ooooo..bbbbb.','..o.o....b.b..'],{'o':'FF8A3C','b':'5AA8F2'})]
for i,(r,p) in enumerate(TM):S[f'TMODE_{i}']=outline(art(r,p),'FFFFFF')
def pic(fn,w=44,h=30,sc=15,eye=(0,1.6,9)):
    q=Scene(eye,0,-.08,50);q.f=eye[2]*sc;fn(q);q.render(ext=6,cen=(0,1,0),ao=.45,aor=.35,bloom=.3,sun=(.5,.7,.8));m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');im=outline(crop(Image.fromarray(a,'RGBA')),INK);return im
S['TH_0']=pic(lambda q:(cat(q,'siam',1,(0,1.35,0),1,'oh'),cat(q,'grey',0,(0,0,0),-1,'open')),sc=11)
S['TH_1']=pic(lambda q:(cat(q,'cream',0,(0,.95,0),1,'happy'),cat(q,'tux',0,(0,0,0),-1,'happy')),sc=12)
S['TH_2']=pic(lambda q:(cat(q,'choco',0,(.75,.95,0),1,'oh',M=rz(-.10)),cat(q,'ginger',0,(-.2,0,0),-1,'squint')),sc=11.5)
def um(q):g=Scene((0,0,0),0,0,40);umbrella(g,'FF6E8C','FFF3DC');put(q,g,(0,1.2,0));g=Scene((0,0,0),0,0,40);kitten(g,'ginger','happy');put(q,g,(.05,.55,.1),k=.62)
S['TH_3']=pic(um,sc=11)
