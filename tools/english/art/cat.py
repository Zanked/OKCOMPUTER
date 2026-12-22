#!/usr/bin/env python3
"""Сэр Мурр и предметы «Котоглиша»: 3D тем же движком, что игры аддона, кадры складываются в картинки.
cat.py [лист.png] → textures/gui/os/english_{cat,hats,things}.png и client/os/gen/EnglishArt.java"""
import sys,os,math,zlib
H0=os.path.dirname(os.path.abspath(__file__));R0=os.path.abspath(H0+'/../../..');sys.path.insert(0,R0+'/tools/games')
from loafs import *
import loafs
from PIL import Image
S9={}
def shot(f,px,cy=1.0,pitch=.10,ext=3.4):
    """кадр: картинка и смещение её левого верхнего угла от точки (0,0,0) — серединки низа"""
    D=16;s=Scene((0,cy+D*math.sin(pitch),D*math.cos(pitch)),0,-pitch,30);s.f=px*D;f(s);s.lamps=[]
    im=s.render(sun=(-.45,.72,.75),suncol=(.42,.38,.32),up=(.80,.79,.82),dn=(.66,.62,.70),ext=ext,cen=(0,cy,0),sm=1400,soft=.03,ao=.45,aor=.35,bloom=0)
    a=np.dstack([im,np.where(s.z<1e8,255,0)]).astype(np.uint8);i=Image.fromarray(a);b=i.getbbox();gx,gy=s.scr((0,0,0));return i.crop(b),b[0]-round(gx),b[1]-round(gy)
_ft=facetex
def face(co,look):
    if look=='talk':
        t=_ft(co,'open').copy();m=rgb('7A2A3A');k=t[13,11].copy();t[13:16,9:17]=np.array([*rgb(COATS[co].get('m') or COATS[co]['w']),255]);t[13:16,11:15]=[*m,255];t[15,12:14]=[*rgb('FF8FA8'),255];return t
    if look=='up':
        t=_ft(co,'open').copy();return t
    return _ft(co,look)
loafs.facetex=face
def cat3(s,co='ginger',look='happy',L='rest',R_='rest',bow='3E86F2',yaw=.15,tilt=0,hop=0,prop=None,wv=0,squash=0):
    M=ry(yaw);b=At(s,M,V3(0,hop,0),1);c=COATS[co];a=fur(c['a'],2);A=flat(c['a']);q_=1-squash
    for i,(y0,y1,q0,q1) in enumerate(((.0,.12,.90,1),(.12,.30,1,1),(.30,.42,1,.97),(.42,.56,.97,.91),(.56,.68,.91,.84),(.68,.86,.84,.72))):
        t=fur(c['b'],i+4) if i in(2,4) else a;s.prism(sup(.47*q0,.38*q0,16,.7),y0*q_,y1*q_,t,A if i==5 else None,A if i==0 else None,pts1=sup(.47*q1,.38*q1,16,.7),M=b.M,o=b.p(0,0,0),k=14)
    W_=flat(c['w']);s.prism(sup(.27,.06,12,.75),.08*q_,.74*q_,W_,W_,W_,pts1=sup(.17,.06,12,.75),M=b.M,o=b.p(0,0,.345),k=14)
    for sg in(-1,1):
        b.box(sg*.30-.17,.0,.10,sg*.30+.17,.22,.50,c['a']);b.box(sg*.30-.14,.0,.48,sg*.30+.14,.20,.64,c['w'])
        for e in(-1,1):b.box(sg*.30+e*.05-.012,.03,.635,sg*.30+e*.05+.012,.12,.648,dk(c['w'],.82))
    for sg,p in((-1,L),(1,R_)):
        S0=(sg*.36,.70*q_,.10);w=wv*.16
        E,Hd=dict(rest=((sg*.50,.46,.26),(sg*.26,.36,.44)),wave=((sg*.70,.66,.18),(sg*(.92+w),.98-abs(w)*.4,.24)),up=((sg*.66,.92,.12),(sg*(.86+w*.5),1.26,.14)),hold=((sg*.50,.42,.32),(sg*.25,.42,.58)),chin=((sg*.52,.50,.34),(sg*.20,.82,.62)),side=((sg*.60,.44,.22),(sg*.80,.42,.34)),grip=((sg*.62,.58,.28),(sg*.82,.78,.46)))[p]
        b.rod(S0,E,.115,c['a']);b.rod(E,tuple(.4*np.array(E)+.6*np.array(Hd)),.110,c['b'] if co!='tux' else c['a']);m=np.array(E)*.45+np.array(Hd)*.55;u=np.array(Hd)-np.array(E);u=u/np.linalg.norm(u);b.rod(tuple(m),tuple(np.array(Hd)+u*.10),.135,c['w'])
    P=[(0,.12,-.30),(.42,.10,-.42),(.72,.20,-.36),(.84,.46,-.30),(.80,.74,-.28),(.66,.90,-.28)];tailc(s,[b.p(*q) for q in P],.10,co)
    hy=1.30-squash;hM=M@rz(tilt);h=At(s,hM,b.p(0,hy,.12),1);chead(s,hM,b.p(0,hy,.12),co,1.16,look)
    if bow:
        by=-squash*.8
        for sg in(-1,1):b.box(sg*.05,.76+by,.40,sg*.25,.92+by,.50,bow);b.box(sg*.05,.79+by,.49,sg*.12,.89+by,.52,mix(bow,'1A1040',.25))
        b.box(-.055,.78+by,.42,.055,.90+by,.54,mix(bow,'FFFFFF',.25))
    if prop:PROP[prop](s,b,h)
# ---------------------------------------------------------------- наряды: b — туловище, h — голова (0,0,0 — её середина)
def mug(s,M,o,k):
    w=flat('FFFFFF');g=flat('E4E8F2');s.frus(.26*k,.34*k,0,.10*k,g,w,n=12,M=M,o=o);s.frus(.34*k,.37*k,.10*k,.52*k,w,None,n=12,M=M,o=o);s.frus(.37*k,.37*k,.52*k,.56*k,w,flat('B8693A'),n=12,M=M,o=o);b=At(s,M,o,k)
    b.box(.35,.38,-.05,.56,.47,.05,'FFFFFF');b.box(.49,.16,-.05,.58,.47,.05,'F2F4FA');b.box(.33,.12,-.05,.56,.21,.05,'E8ECF6')
def cone(h,r0,r1,y0,y1,c,x=0,z=0,n=12,**k):h.s.frus(r0*h.k,r1*h.k,y0*h.k,y1*h.k,flat(c),flat(c),flat(c),n=n,M=h.M/h.k,o=h.p(x,0,z),**k)
def p_cup(s,b,h):mug(s,b.M,b.p(0,.29,.66),.62)
def phones(s,b,h):
    for i in range(10):
        f=lambda q:(.80*math.cos(q),.06+.74*math.sin(q),.0);h.rod(f(.15+i*(math.pi-.3)/10),f(.15+(i+1)*(math.pi-.3)/10),.055,'F6F7FB')
    for sg in(-1,1):h.box(sg*.66,-.24,-.20,sg*.80,.24,.24,'F6F7FB');h.box(sg*.80,-.18,-.14,sg*.90,.18,.18,'3E86F2')
def p_headset(s,b,h):phones(s,b,h);h.rod((-.74,-.16,.16),(-.40,-.34,.52),.03,'3A3A4C');h.box(-.44,-.40,.48,-.30,-.28,.58,'3A3A4C')
def beret(h,c='D8445C'):cone(h,.34,.50,.50,.60,c,.06);cone(h,.50,.40,.60,.70,c,.06);h.box(.02,.70,-.04,.10,.80,.04,c)
def p_paint(s,b,h):
    beret(h);b.box(-.52,.40,.52,-.02,.80,.58,'D8A468')
    for x,y,c in((-.44,.66,'F2455A'),(-.28,.68,'FFC83C'),(-.13,.62,'3E86F2'),(-.44,.50,'5CC45A')):b.box(x-.05,y-.05,.575,x+.05,y+.05,.60,c)
    b.rod((.80,.70,.50),(.98,1.10,.56),.04,'C48A58');b.rod((.98,1.10,.56),(1.05,1.26,.58),.06,'3E86F2')
def p_hat(s,b,h):cone(h,.82,.80,.44,.50,'E8C070');cone(h,.46,.36,.50,.80,'F2D08A');cone(h,.475,.46,.50,.58,'E8505E')
def sheet(b,c,w=.46,y0=.30,y1=.86,z=.70):b.box(-w,y0,z,w,y1,z+.03,c)
def p_map(s,b,h):
    sheet(b,'F6E8C4')
    for x0,y0,x1,y1,c in((-.40,.36,-.08,.60,'9CD88A'),(.02,.52,.40,.80,'9CD88A'),(-.06,.34,.02,.82,'7CC4F2'),(-.30,.66,-.22,.74,'E8505E')):b.box(x0,y0,.728,x1,y1,.738,c)
    cone(h,.50,.44,.46,.66,'5A7ABC');h.box(-.42,.46,.30,.42,.52,.66,'3E5A98')
def p_umbrella(s,b,h):
    c,c2='E8505E','FFF3DC';p=b.p(.86,1.98,.30)
    for i in range(10):
        a0,a1=i/10*2*math.pi,(i+1)/10*2*math.pi
        for r0,r1,y0,y1 in((1,.86,0,.16),(.86,.5,.16,.36),(.5,.03,.36,.46)):
            q=lambda r,a,y:p+V3(r*math.cos(a),y,r*math.sin(a))*.95;am=(a0+a1)/2;s.poly([q(r1,a0,y1),q(r1,a1,y1),q(r0,a1,y0),q(r0,a0,y0)],[(0,0)]*4,flat(c if i%2 else c2),V3(math.cos(am),1,math.sin(am)),two=True)
    b.rod((.86,.70,.48),(.86,2.40,.30),.035,'8A5A44')
def p_guitar(s,b,h):
    w='D88A3E';M=b.M@rz(-.62);g=At(s,M,b.p(-.12,.42,.60),1);cone2=lambda x,r:s.prism([(r*math.cos(t),r*math.sin(t)) for t in np.linspace(0,-2*math.pi,13)[:-1]],0,.14,flat(dk(w,.8)),flat(w),flat(w),M=M@rx(math.pi/2),o=g.p(x,0,0))
    cone2(-.10,.36);cone2(.26,.28);g.box(.30,-.05,.13,1.25,.06,.20,'7A4A30');g.box(1.22,-.09,.11,1.44,.10,.20,'5A3420');g.box(-.24,-.10,.14,-.16,.12,.17,'5A3420');g.box(-.02,-.10,.145,.14,.10,.155,'5A3420')
def tool(b,head):
    b.rod((.80,.62,.48),(1.02,1.34,.52),.05,'8A5A34');head(b)
def p_pick(s,b,h):
    def hd(b):
        for x,y in((.70,1.24),(.82,1.36),(.94,1.42),(1.06,1.42),(1.18,1.36),(1.28,1.24)):b.box(x-.08,y-.07,.45,x+.08,y+.07,.59,'5CE0D8' if x<1.2 else '3CB8B0')
    tool(b,hd)
def p_case(s,b,h):
    b.box(.72,.0,.10,1.36,.62,.40,'B8703E');b.box(.70,.10,.09,.80,.52,.41,'8A4E2A');b.box(1.28,.10,.09,1.38,.52,.41,'8A4E2A');b.box(.94,.62,.22,1.14,.72,.28,'5A3420');b.box(.96,.28,.40,1.12,.42,.425,'FFD23F')
    cone(h,.80,.78,.44,.49,'7CC4F2');cone(h,.46,.40,.49,.72,'9CD8F8');cone(h,.475,.465,.49,.56,'FFF3DC')
def p_bag(s,b,h):
    b.box(.70,.0,.12,1.26,.60,.44,'FF8FB0');b.box(.86,.20,.44,1.10,.42,.455,'FFFFFF')
    for x in(.86,1.08):b.box(x,.60,.26,x+.04,.76,.30,'C8506E')
    b.box(.86,.74,.26,1.12,.78,.30,'C8506E')
def p_chef(s,b,h):
    cone(h,.38,.38,.46,.62,'F4F2F8');cone(h,.44,.54,.62,.78,'FFFFFF');cone(h,.54,.36,.78,.94,'F8F6FC');b.rod((.80,.66,.48),(.98,1.16,.54),.035,'B0B6C6');b.box(.90,1.10,.46,1.10,1.36,.60,'C8CEDC');b.box(-.24,.08,.41,.24,.60,.425,'FFFFFF')
def p_party(s,b,h):
    for i in range(4):cone(h,.34-.08*i,.26-.08*i,.46+.17*i,.63+.17*i,('FF6E8C','FFE27A','5CC4F2','FF6E8C')[i])
    h.s.ball(.09,flat('FFFFFF'),n=8,m=5,o=h.p(0,1.16,0));b.rod((.88,.86,.48),(1.02,1.62,.42),.014,'8A86B4');s.ball(.30,flat('8A6CF0'),n=12,m=8,sy=1.15,o=b.p(1.04,1.92,.40));b.box(.98,1.94,.66,1.04,2.06,.70,'C8B8FF',cast=False)
def p_cap(s,b,h):
    cone(h,.44,.44,.44,.58,'33405E');h.box(-.62,.58,-.62,.62,.65,.62,'3E4E72');h.box(.50,.42,.44,.56,.62,.50,'FFD23F');h.box(.47,.26,.42,.59,.44,.53,'FFD23F')
def p_film(s,b,h):
    b.box(-.42,.28,.64,.42,.76,.72,'33333F');
    for i in range(5):b.box(-.42+i*.17,.78,.63,-.34+i*.17,.90,.73,'FFFFFF' if i%2==0 else '33333F')
    for i in range(5):b.box(-.34+i*.17,.78,.63,-.25+i*.17,.90,.73,'33333F')
    b.box(-.34,.60,.715,.34,.64,.73,'C8C8D8');b.box(-.34,.44,.715,.10,.48,.73,'C8C8D8')
def p_doctor(s,b,h):
    cone(h,.66,.66,.24,.32,'F4F6FC');h.box(-.14,.22,.40,.14,.46,.47,'FFFFFF');h.box(-.035,.25,.465,.035,.43,.485,'E8404E');h.box(-.10,.31,.465,.10,.37,.485,'E8404E')
    b.rod((-.22,.74,.38),(-.10,.40,.46),.03,'4A5A78');b.rod((.22,.74,.38),(.06,.40,.46),.03,'4A5A78');b.box(-.12,.30,.42,.08,.42,.50,'C8D2E4')
def p_helmet(s,b,h):cone(h,.72,.70,.36,.43,'FFC23A');cone(h,.60,.58,.42,.56,'FFD060');cone(h,.58,.34,.56,.74,'FFD060');h.box(-.07,.44,-.50,.07,.80,.56,'FFE08A')
def p_space(s,b,h):
    c=h.p(0,.04,.0);s.ball(.98,flat('CFEFFF'),n=16,m=9,o=c,a=.26,emi=1.05,cast=False);cone(h,.72,.80,-.62,-.44,'E8ECF6',n=14);cone(h,.66,.66,-.70,-.60,'5C86F0',n=14)
    for a,d,q in((-.52,.50,.16),(-.40,.66,.10)):h.box(a,d,.62,a+q,d+q*.8,.64,'FFFFFF',a=.85,emi=1,cast=False)
def p_camera(s,b,h):
    b.box(-.36,.34,.60,.36,.80,.82,'3E4458');b.box(-.30,.80,.64,-.06,.88,.78,'5A6078');b.box(.12,.80,.66,.28,.87,.76,'E8505E');M=b.M@rx(math.pi/2)
    for r,z,c in((.21,.10,'6A7088'),(.17,.16,'22283A'),(.10,.17,'5CA8F0')):s.prism([(r*math.cos(t),r*math.sin(t)) for t in np.linspace(0,-2*math.pi,13)[:-1]],0,z,flat(c),flat(c),None,M=M,o=b.p(0,.56,.82))
def p_paper(s,b,h):
    sheet(b,'F2F0EA',.50,.26,.88);b.box(-.44,.74,.728,.44,.82,.738,'4A4A5C')
    for i in range(3):b.box(.02,.62-i*.11,.728,.42,.66-i*.11,.738,'A8A8B8')
    b.box(-.42,.36,.728,-.06,.66,.738,'8CB8E8')
def glasses(h,c='2E2E3C'):
    for sg in(-1,1):
        x=sg*.29
        for x0,y0,x1,y1 in((-.17,.15,.17,.19),(-.17,-.13,.17,-.09),(-.19,-.11,-.15,.17),(.15,-.11,.19,.17)):h.box(x+x0,y0+.05,.44,x+x1,y1+.05,.48,c)
    h.box(-.12,.06,.44,.12,.10,.48,c)
def p_tie(s,b,h):glasses(h);b.box(-.07,.74,.40,.07,.84,.50,'C83A50');b.box(-.10,.24,.415,.10,.72,.46,'E8505E');b.box(-.06,.16,.415,.06,.26,.46,'E8505E');b.box(.80,.02,.30,1.34,.42,.50,'7A4A30');b.box(.98,.42,.38,1.16,.50,.42,'5A3420');b.box(1.02,.20,.50,1.12,.28,.52,'FFD23F')
def p_gamepad(s,b,h):
    b.box(-.42,.38,.66,.42,.66,.80,'F4F6FC');b.box(-.46,.26,.66,-.22,.50,.80,'E4E8F2');b.box(.22,.26,.66,.46,.50,.80,'E4E8F2');b.box(-.32,.52,.80,-.16,.57,.82,'3E4458');b.box(-.265,.465,.80,-.215,.625,.82,'3E4458')
    for x,y,c in((.20,.54,'5CC45A'),(.32,.54,'E8505E'),(.26,.60,'FFC83C'),(.26,.48,'3E86F2')):b.box(x-.03,y-.03,.80,x+.03,y+.03,.82,c)
def p_coin(s,b,h):
    M=b.M@rx(math.pi/2);C=lambda r,z0,z1,c:s.prism([(r*math.cos(t),r*math.sin(t)) for t in np.linspace(0,-2*math.pi,17)[:-1]],z0,z1,flat(dk(c,.8)),flat(c),None,M=M,o=b.p(0,.58,.68));C(.36,0,.10,'F2A92A');C(.29,.09,.115,'FFD860')
    for x0,y0,x1,y1 in((-.15,-.07,.10,.07),(.08,-.11,.16,.11)):b.box(x0,.58+y0,.795,x1,.58+y1,.81,'E0981E')
def heart(b,o,k,c='FF5A76'):
    for j,r in enumerate(('.##.##.','#######','#######','.#####.','..###..','...#...')):
        for i,v in enumerate(r):
            if v=='#':b.box(o[0]+(i-3.5)*k,o[1]+(3-j)*k,o[2],o[0]+(i-2.5)*k,o[1]+(4-j)*k,o[2]+k*1.6,lt(c,.4) if (i,j) in((1,1),(1,0)) else c)
def p_heart(s,b,h):heart(b,(0,.56,.66),.11)
def p_lab(s,b,h):
    for sg in(-1,1):h.box(sg*.10,.22,.40,sg*.46,.46,.50,'5A6078');h.box(sg*.15,.26,.50,sg*.41,.42,.52,'9CE8F8')
    h.box(-.66,.30,-.36,.66,.38,.44,'3E4458');cone(b,.24,.24,.36,.40,'DDF2FA',0,.70);cone(b,.25,.10,.40,.72,'6CE08A',0,.70);cone(b,.085,.085,.72,.90,'E4F6FC',0,.70);s.ball(.05,flat('A8F4B8'),n=6,m=4,o=b.p(.05,1.00,.74))
def p_robot(s,b,h):
    b.box(.78,.10,.06,1.30,.52,.44,'C8D2E4');b.box(.82,.56,.08,1.26,.94,.44,'E4EAF6');b.box(.88,.64,.44,1.20,.84,.46,'22344A')
    for x in(.96,1.12):b.box(x-.04,.70,.46,x+.04,.80,.475,'5CF0E0',emi=1.1)
    b.rod((1.04,.94,.26),(1.04,1.10,.26),.02,'8A96AC');s.ball(.06,flat('FF6E6E'),n=8,m=5,o=b.p(1.04,1.15,.26));b.box(.80,.0,.10,.96,.10,.42,'5A6880');b.box(1.12,.0,.10,1.28,.10,.42,'5A6880');b.box(.98,.24,.44,1.10,.36,.455,'FFC83C')
def p_megaphone(s,b,h):
    M=b.M@ry(.5)@rx(math.pi/2-.25);o=b.p(.78,.86,.50)
    for r0,r1,z0,z1,c in((.09,.13,0,.18,'F4F6FC'),(.13,.32,.18,.52,'F2566A'),(.34,.34,.52,.58,'FFFFFF')):s.frus(r0,r1,z0,z1,flat(c),flat(dk(c,.55)) if z1>.5 else None,n=12,M=M,o=o)
def p_brain(s,b,h):
    glasses(h,'7A4AB0');s.ball(.24,flat('FFE27A'),n=12,m=8,emi=1.02,o=h.p(.50,1.02,0));cone(h,.11,.09,.66,.80,'9AA2B8',.50)
def p_book(s,b,h):
    for sg in(-1,1):b.box(sg*.02,.30,.62,sg*.50,.78,.68,'3E6ED0');b.box(sg*.02,.34,.67,sg*.46,.75,.72,'FFF8E8');[b.box(sg*.08,.66-i*.10,.72,sg*.40,.69-i*.10,.728,'C8B898') for i in range(3)]
def p_crown(s,b,h):
    cone(h,.44,.46,.44,.58,'FFC23A')
    for i in range(6):
        a=i/6*2*math.pi+.52;x,z=.44*math.cos(a),.44*math.sin(a);h.box(x-.07,.56,z-.07,x+.07,.76,z+.07,'FFD860');h.box(x-.035,.76,z-.035,x+.035,.84,z+.035,('FF5A76','5CC4F2')[i%2])
    b.box(-.52,.60,-.44,.52,.72,-.38,'D8445C')
PROP=dict(cup=p_cup,paint=p_paint,hat=p_hat,map=p_map,umbrella=p_umbrella,guitar=p_guitar,pick=p_pick,suitcase=p_case,bag=p_bag,chef=p_chef,party=p_party,cap=p_cap,film=p_film,doctor=p_doctor,headset=p_headset,helmet=p_helmet,space=p_space,camera=p_camera,paper=p_paper,tie=p_tie,gamepad=p_gamepad,coin=p_coin,heart=p_heart,lab=p_lab,robot=p_robot,megaphone=p_megaphone,brain=p_brain,book=p_book,crown=p_crown,phones=phones)
ARMS=dict(cup=('hold','hold'),paint=('rest','grip'),map=('side','side'),umbrella=('rest','grip'),guitar=('hold','grip'),pick=('rest','grip'),chef=('rest','grip'),party=('up','grip'),film=('side','side'),camera=('side','side'),paper=('side','side'),gamepad=('side','side'),coin=('side','side'),heart=('side','side'),lab=('side','side'),megaphone=('rest','grip'),book=('side','side'),brain=('chin','rest'),helmet=('rest','wave'),hat=('rest','wave'),space=('wave','rest'),crown=('rest','wave'),tie=('chin','rest'),headset=('rest','wave'),cap=('rest','wave'),doctor=('rest','wave'),robot=('wave','rest'),suitcase=('wave','rest'),bag=('wave','rest'))
IDS=['bow']+[k for k in PROP if k!='phones']
# ---------------------------------------------------------------- предметы для слов
def bx(*L):
    def f(s,yaw=-.45):
        b=At(s,ry(yaw),V3(0,0,0))
        for q in L:b.box(*q[:7])
    return f
def t_cup(s):mug(s,ry(-.4),V3(0,0,0),2.2)
def t_ball(c,sy=1,y=.55,r=.55):return lambda s:s.ball(r,flat(c),n=12,m=9,sy=sy,o=(0,y,0))
def t_apple(s):s.ball(.62,flat('EE4458'),n=12,m=9,sy=.92,o=(0,.56,0));s.box(-.04,1.06,-.04,.05,1.38,.05,flat('7A4E30'));b=At(s,rz(.45),V3(.05,1.20,0));b.box(.02,-.02,-.10,.42,.05,.10,'5CC45A');s.box(-.40,.78,.36,-.24,.92,.42,flat('FFB4BC'),cast=False)
def t_cheese(s):
    t=tex(16,8,lambda x,y:rgb('E8A02E') if (x in(3,4) and y in(2,3)) or (x in(10,11,12) and y in(4,5,6)) or (x==7 and y==6) else rgb('FFC83C'));s.prism([(-.75,.45),(.75,.45),(.35,-.6)],0,.62,t,flat('FFDC6E'),flat('E8A02E'),M=ry(-.15),k=11,vfit=True)
def t_sun(s):
    s.ball(.42,flat('FFD23F'),n=12,m=9,o=(0,.7,0))
    for i in range(10):a=i/10*2*math.pi;s.rod((.54*math.cos(a),.7+.54*math.sin(a),0),(.74*math.cos(a),.7+.74*math.sin(a),0),.06,flat('FFA82E'))
def t_moon(s):t=tex(16,16,lambda x,y:rgb('D8D2C4') if (x*7+y*5)%11<2 else rgb('F2EEE0'));s.ball(.6,t,n=12,m=9,o=(0,.65,0))
def t_star(s):
    P=[((.68 if i%2==0 else .30)*math.sin(i*math.pi/5),(.68 if i%2==0 else .30)*math.cos(i*math.pi/5)) for i in range(10)];s.prism(P[::-1],0,.22,flat('E8A02E'),flat('FFD23F'),flat('FFD23F'),M=ry(-.3)@rx(math.pi/2),o=(0,.62,-.1)) if 0 else [s.poly([V3(P[i][0],P[i][1]+.65,.0),V3(P[(i+1)%10][0],P[(i+1)%10][1]+.65,0),V3(0,.65,.24)],[(0,0)]*3,flat('FFD23F' if i%2 else 'FFE27A'),V3(math.sin((i+.5)*math.pi/5)*.6,math.cos((i+.5)*math.pi/5)*.6,.8),two=True) for i in range(10)]
def t_flower(s):
    s.rod((0,0,0),(0,.8,0),.05,flat('4AA04A'));s.box(.04,.28,-.06,.34,.36,.06,flat('5CC45A'))
    for i in range(6):a=i/6*2*math.pi;s.ball(.17,flat('FF8FB4'),n=8,m=6,o=(.25*math.cos(a),.98+.25*math.sin(a),0))
    s.ball(.16,flat('FFD23F'),n=8,m=6,o=(0,.98,.10))
def t_tree(s):s.box(-.10,0,-.10,.10,.5,.10,flat('8A5A34'));b=speck('5CB45A',[-14,12],3);s.box(-.5,.42,-.5,.5,.95,.5,b);s.box(-.32,.95,-.32,.32,1.28,.32,b)
def wheels(b,xs,z,r=.16):
    for x in xs:b.s.prism([(r*math.cos(t),r*math.sin(t)) for t in np.linspace(0,-2*math.pi,11)[:-1]],0,.12,flat('2E2E3C'),flat('C8CEDC'),None,M=b.M@rx(math.pi/2),o=b.p(x,r,z-.04))
def t_car(s):b=At(s,ry(-.5),V3(0,0,0));b.box(-.8,.14,-.34,.8,.48,.34,'E8505E');b.box(-.42,.48,-.30,.42,.80,.30,'E8505E');b.box(-.36,.50,.30,-.03,.74,.315,'BFE8FF');b.box(.03,.50,.30,.36,.74,.315,'BFE8FF');b.box(-.81,.50,-.24,-.415,.51,.24,'C83A50');b.box(.42,.50,-.24,.435,.74,.24,'BFE8FF');b.box(.80,.28,.12,.815,.40,.28,'FFE27A');wheels(b,(-.5,.5),.34)
def t_bus(s):
    b=At(s,ry(-.5),V3(0,0,0));b.box(-.85,.14,-.32,.85,1.22,.32,'E8384C');b.box(-.86,.62,-.33,.86,.68,.33,'FFF1DC')
    for y in(.36,.80):
        for i in range(4):b.box(-.74+i*.39,y,.32,-.46+i*.39,y+.24,.335,'BFE8FF')
    b.box(.85,.36,-.22,.865,.58,.22,'BFE8FF');b.box(.85,.80,-.22,.865,1.04,.22,'BFE8FF');wheels(b,(-.5,.5),.32)
def t_train(s):
    b=At(s,ry(-.5),V3(0,0,0));b.box(-.9,.16,-.30,.7,.92,.30,'3E86F2');b.box(.7,.16,-.30,.92,.62,.30,'3E86F2');b.box(-.9,.92,-.24,.66,1.0,.24,'D8E2F2');b.box(-.91,.30,-.31,.71,.38,.31,'FFD23F')
    for i in range(4):b.box(-.80+i*.36,.52,.30,-.54+i*.36,.78,.315,'E4F6FF')
    wheels(b,(-.6,-.1,.45),.30,.13)
def t_plane(s):b=At(s,ry(-.5)@rz(.14),V3(0,.45,0));b.box(-.85,-.14,-.14,.70,.16,.14,'F4F6FC');b.box(.70,-.08,-.10,.88,.10,.10,'DDE4F0');b.box(-.20,-.06,-.95,.18,.0,.95,'C8D2E4');b.box(-.85,.16,-.03,-.60,.50,.03,'E8505E');b.box(-.85,.04,-.36,-.62,.09,.36,'C8D2E4');[b.box(-.40+i*.24,.02,.14,-.30+i*.24,.10,.15,'5CA8F0') for i in range(4)]
def t_ship(s):b=At(s,ry(-.5),V3(0,0,0));b.s.prism([(-.75,.30),(.55,.30),(.95,0),(.55,-.30),(-.75,-.30)],0,.40,flat('3E5A98'),flat('E8D8B8'),None,M=b.M,o=b.o);b.box(-.45,.40,-.18,.30,.68,.18,'FFFFFF');b.box(-.20,.68,-.10,.02,1.0,.10,'E8505E');b.box(-.36,.48,.18,.22,.58,.19,'5CA8F0')
def t_rocket(s):
    s.frus(.26,.30,.24,.60,flat('F4F6FC'),n=12);s.frus(.30,.24,.60,1.0,flat('F4F6FC'),n=12);s.frus(.24,.02,1.0,1.42,flat('E8505E'),n=12);s.frus(.16,.20,.12,.24,flat('5A6078'),n=12);s.box(-.09,.68,.24,.09,.86,.30,flat('5CC4F2'))
    for a in(.4,2.5,4.6):M=ry(a);s.box(.22,.10,-.04,.50,.42,.04,flat('E8505E'),M=M)
    s.frus(.02,.12,-.14,.12,flat('FFC23A'),n=8,emi=1.05)
def t_house(s):
    b=At(s,ry(-.45),V3(0,0,0));b.box(-.6,0,-.45,.6,.72,.45,'FFE6C8');t=flat('E0604E')
    for sg in(-1,1):s.poly([b.p(-.72,1.22,0),b.p(.72,1.22,0),b.p(.72,.64,sg*.60),b.p(-.72,.64,sg*.60)],[(0,0)]*4,t,b.M@V3(0,.6,sg*.58),two=True)
    for x in(-.6,.6):s.poly([b.p(x,1.18,0),b.p(x,.72,.45),b.p(x,.72,-.45)],[(0,0)]*3,flat('FFE6C8'),b.M@V3(1 if x>0 else -1,0,0),two=True)
    b.box(-.12,0,.45,.14,.44,.47,'8A5A34');b.box(-.46,.26,.45,-.22,.50,.465,'8CD0F4');b.box(.24,.26,.45,.48,.50,.465,'8CD0F4');b.box(.60,.28,-.14,.615,.52,.14,'8CD0F4')
def t_phone(s):b=At(s,ry(-.4),V3(0,0,0));b.box(-.34,0,-.05,.34,1.24,.05,'2E3344');b.box(-.29,.08,.05,.29,1.16,.06,'5CA8F0');[b.box(-.20+i%2*.24,.76-i//2*.26,.06,-.04+i%2*.24,.92-i//2*.26,.07,c) for i,c in enumerate(('FFFFFF','FFD23F','6CE08A','FF8FB0'))]
def t_pc(s):b=At(s,ry(-.45),V3(0,0,0));b.box(-.62,.32,-.30,.62,1.22,.24,'E8E2D4');b.box(-.50,.46,.24,.50,1.10,.255,'22344A');b.box(-.42,.56,.255,.10,.62,.262,'6CE08A');b.box(-.42,.70,.255,.30,.76,.262,'6CE08A');b.box(-.42,.84,.255,-.06,.90,.262,'6CE08A');b.box(-.70,.0,-.34,.70,.30,.34,'DDD6C6');b.box(.20,.12,.34,.56,.18,.35,'4A4A5C')
def t_key(s):b=At(s,ry(-.3)@rz(.5),V3(0,.55,0));c='FFC23A';b.box(-.72,-.20,-.05,-.62,.20,.05,c);b.box(-.40,-.20,-.05,-.30,.20,.05,c);b.box(-.72,.14,-.05,-.30,.24,.05,c);b.box(-.72,-.24,-.05,-.30,-.14,.05,c);b.box(-.30,-.06,-.05,.72,.06,.05,c);b.box(.56,-.26,-.05,.66,-.06,.05,c);b.box(.34,-.20,-.05,.44,-.06,.05,c)
def t_chair(s):b=At(s,ry(-.5),V3(0,0,0));w='C48A58';[b.box(x-.05,0,z-.05,x+.05,.50,z+.05,dk(w,.85)) for x in(-.30,.30) for z in(-.28,.28)];b.box(-.38,.50,-.36,.38,.60,.36,w);b.box(-.38,.60,-.36,-.28,1.26,-.26,w);b.box(.28,.60,-.36,.38,1.26,-.26,w);b.box(-.30,.96,-.35,.30,1.20,-.27,lt(w,.2))
def t_table(s):b=At(s,ry(-.5),V3(0,0,0));w='B87A4A';[b.box(x-.06,0,z-.06,x+.06,.62,z+.06,dk(w,.8)) for x in(-.62,.62) for z in(-.36,.36)];b.box(-.75,.62,-.48,.75,.74,.48,w)
def t_lamp(s):s.frus(.26,.22,0,.08,flat('8A6CF0'),flat('A88CFF'),n=12);s.rod((0,.08,0),(0,.62,0),.04,flat('8A86B4'));s.frus(.46,.26,.60,1.12,flat('FFE8A0'),flat('FFF6D0'),n=12,emi=1.0)
def t_door(s):b=At(s,ry(-.4),V3(0,0,0));b.box(-.48,0,-.10,.48,1.36,.04,'7A4A30');b.box(-.38,0,.0,.38,1.27,.08,'C4824E');b.box(-.28,.70,.08,.28,1.14,.10,'B0703E');b.box(-.28,.12,.08,.28,.56,.10,'B0703E');b.box(.24,.58,.08,.33,.68,.15,'FFD23F')
def t_window(s):b=At(s,ry(-.4),V3(0,0,0));b.box(-.62,.10,-.06,.62,1.26,.06,'FFFFFF');b.box(-.52,.20,.03,-.04,1.16,.07,'8CD8F8');b.box(.04,.20,.03,.52,1.16,.07,'8CD8F8');b.box(-.70,.02,-.08,.70,.12,.18,'E4E8F2');b.box(-.44,.86,.07,-.24,1.06,.075,'E4FAFF')
def t_bed(s):b=At(s,ry(-.6),V3(0,0,0));b.box(-.85,.10,-.42,.85,.34,.42,'B0703E');b.box(-.80,.34,-.40,.80,.52,.40,'F4F6FC');b.box(-.25,.36,-.43,.82,.58,.43,'5C94F0');b.box(-.74,.52,-.28,-.36,.66,.28,'FFFFFF');b.box(-.92,.10,-.44,-.82,.90,.44,'8A5230')
def t_gift(s):b=At(s,ry(-.45),V3(0,0,0));b.box(-.50,0,-.50,.50,.70,.50,'FF6E8C');b.box(-.54,.66,-.54,.54,.84,.54,'FF8FA8');b.box(-.09,0,-.51,.09,.85,.51,'FFE27A');b.box(-.55,.66,-.09,.55,.85,.09,'FFE27A');b.box(-.51,0,-.09,.51,.66,.09,'FFE27A');b.box(-.28,.84,-.07,-.03,1.04,.07,'FFD23F');b.box(.03,.84,-.07,.28,1.04,.07,'FFD23F')
def t_bridge(s):
    b=At(s,ry(-.5),V3(0,0,0));c='C46E58'
    for i in range(9):x=-.9+i*.2;y=.34+.22*math.cos((i-4)*.36);b.box(x,y,-.28,x+.2,y+.12,.28,c);b.box(x,y+.12,.22,x+.2,y+.26,.28,dk(c,.85))
    b.box(-.95,0,-.28,-.7,.5,.28,dk(c,.8));b.box(.7,0,-.28,.95,.5,.28,dk(c,.8))
def t_tower(s):
    b=At(s,ry(-.45),V3(0,0,0));b.box(-.26,0,-.26,.26,1.10,.26,'E8C98C');b.box(-.33,1.10,-.33,.33,1.52,.33,'F4DCA6');b.box(-.20,1.18,.33,.20,1.46,.345,'FFFFFF');b.box(-.015,1.30,.345,.02,1.43,.35,'3A2A4C');b.box(0,1.295,.345,.10,1.33,.35,'3A2A4C');s.prism([(-.38,.38),(.38,.38),(.38,-.38),(-.38,-.38)],1.52,2.0,flat('5A78B8'),None,None,pts1=[(-.02,.02),(.02,.02),(.02,-.02),(-.02,-.02)],M=b.M);b.box(-.10,0,.26,.10,.30,.275,'7A4A3A')
def t_book(s):b=At(s,ry(-.5),V3(0,0,0));b.box(-.55,0,-.40,.55,.08,.40,'3E6ED0');b.box(-.50,.08,-.36,.55,.28,.37,'FFF8E8');b.box(-.55,.28,-.40,.55,.36,.40,'3E6ED0');b.box(-.60,0,-.40,-.50,.36,.40,'2E56B0');b.box(-.24,.36,-.10,.24,.375,.10,'FFD23F')
def t_robot(s):b=At(s,ry(-.35),V3(-1.04,0,0));p_robot(s,At(s,ry(-.35),ry(-.35)@V3(-1.04,0,-.25)),None)
def t_snow(s):s.ball(.42,flat('F4F8FF'),n=12,m=8,o=(0,.40,0));s.ball(.30,flat('FFFFFF'),n=12,m=8,o=(0,.98,0));s.box(-.12,1.02,.26,-.05,1.09,.31,flat('2E2E3C'));s.box(.05,1.02,.26,.12,1.09,.31,flat('2E2E3C'));s.rod((0,.94,.28),(0,.90,.56),.045,flat('FF9A3E'));s.frus(.32,.32,.72,.80,flat('E8505E'),n=12);s.frus(.24,.22,1.22,1.46,flat('33405E'),flat('33405E'),n=12);s.frus(.36,.36,1.18,1.23,flat('33405E'),flat('33405E'),n=12)
def t_umb(s):b=At(s,N3,V3(-.86,-1.22,-.3));p_umbrella(s,b,None)
def t_guitar(s):b=At(s,N3,V3(.12,.05,-.5));p_guitar(s,At(s,N3,V3(-.25,.05,-.6)),None)
def t_cam(s):p_camera(s,At(s,ry(-.35),V3(.2,-.34,-.6)),None)
def t_bag(s):p_case(s,At(s,ry(-.35),V3(-1.0,0,0)),At(s,N3,V3(0,-50,0)))
def t_heart(s):heart(At(s,ry(-.3),V3(0,0,0)),(0,.62,0),.19)
def t_coin(s):p_coin(s,At(s,ry(-.4),V3(.3,-.42,-.6),1.4) if 0 else At(s,ry(-.4),V3(.28,.0,-.6)),None)
def t_glass(s):s.frus(.26,.34,0,.62,flat('6CB8F4'),flat('8CD0FA'),n=12);s.frus(.34,.38,.62,.95,flat('E4F4FC'),None,n=12,a=.75)
def t_shirt(s):b=At(s,ry(-.3),V3(0,0,0));c='5C94F0';b.box(-.36,0,-.12,.36,.86,.12,c);M=rz(.6);b.box(-.66,.52,-.11,-.34,.84,.11,c);b.box(.34,.52,-.11,.66,.84,.11,c);b.box(-.14,.76,.115,.14,.87,.125,lt(c,.6))
def t_shoes(s):
    for x in(-.32,.32):b=At(s,ry(-.5),V3(x*.9,0,x*.5));b.box(-.16,0,-.38,.16,.10,.42,'FFFFFF');b.box(-.15,.10,-.38,.15,.30,.40,'E8505E');b.box(-.15,.30,-.38,.15,.52,.06,'E8505E');b.box(-.08,.30,.06,.08,.34,.30,'FFFFFF')
def t_hat(s):h=At(s,rz(.0),V3(0,-.44,0));p_hat(s,None,h)
def yarn(s):
    t=tex(16,16,lambda x,y:rgb('FF6E5E')*(.80 if (x+y)%4==0 else 1.08 if (x+y)%4==1 else 1));s.ball(.55,t,n=12,m=9,o=(0,.55,0))
    for p,q in zip([(.3,.05,.3),(.7,.05,.4)],[(.7,.05,.4),(.95,.05,.2)]):s.rod(p,q,.05,flat('FF6E5E'))
def fsh(s):
    g,d,w='FFD23F','F29A1F','FFF3B0';M=ry(.25);b=At(s,M,V3(0,.4,0),2.4)
    for q in((-.24,-.12,-.05,.14,.12,.05,g),(-.16,-.17,-.05,.06,.17,.05,g),(.14,-.05,-.05,.2,.05,.05,d),(.2,-.17,-.05,.28,.17,.05,d),(-.2,.0,-.06,-.14,.06,.06,'4A2A10'),(-.12,.06,-.06,.04,.11,.06,w)):b.box(*q)
TH=dict(cup=t_cup,ball=t_ball('FF9A3E'),apple=t_apple,cheese=t_cheese,sun=t_sun,moon=t_moon,star=t_star,flower=t_flower,tree=t_tree,car=t_car,bus=t_bus,train=t_train,plane=t_plane,ship=t_ship,rocket=t_rocket,house=t_house,phone=t_phone,computer=t_pc,key=t_key,chair=t_chair,table=t_table,lamp=t_lamp,door=t_door,window=t_window,bed=t_bed,present=t_gift,bridge=t_bridge,tower=t_tower,book=t_book,robot=t_robot,snow=t_snow,umbrella=t_umb,guitar=t_guitar,camera=t_cam,suitcase=t_bag,heart=t_heart,coin=t_coin,glass=t_glass,shirt=t_shirt,shoes=t_shoes,hat=t_hat)
def thing(f,box=40):
    """предмет по размеру клетки: сначала примерка, потом рисуем тем же движком в нужном масштабе"""
    i,_,_=shot(f,30,.6,.28);k=min(box/i.width,box/i.height)*30;return shot(f,k,.6,.28)[0]
# ---------------------------------------------------------------- лица, кадры, картинки
def frames(px):
    F={}
    def a(n,**k):F.setdefault(n,[]).append(shot(lambda s:cat3(s,**k),px))
    a('idle',look='open');a('idle',look='open',squash=.02);a('blink',look='sleep')
    for w in(-1,0,1):a('wave',look='happy',R_='wave',wv=w,tilt=-.05)
    a('yay',look='happy',L='up',R_='up',yaw=0);a('yay',look='happy',L='up',R_='up',yaw=0,wv=1,tilt=.05);a('yay',look='happy',L='up',R_='up',yaw=0,squash=.05)
    a('sad',look='squint',tilt=.10,squash=.04);a('sad',look='squint',tilt=.06,squash=.05)
    a('talk',look='talk',L='side');a('talk',look='open',L='side')
    a('listen',look='sleep',prop='phones',tilt=-.08);a('listen',look='sleep',prop='phones',tilt=.04)
    a('think',look='open',L='chin',tilt=.12);a('sleep',look='sleep',tilt=.14,squash=.06);return F
def pack(items,size):
    """полками, самые высокие вперёд; {ключ: (картинка)} -> картинка и места"""
    im=Image.new('RGBA',(size,size),(0,0,0,0));pos={};x=y=0;h=0;seen={}
    for k,i in sorted(items.items(),key=lambda q:(-q[1].height,-q[1].width)):
        z=(i.size,zlib.crc32(i.tobytes()))
        if z in seen:pos[k]=seen[z];continue
        if x+i.width+1>size:x=0;y+=h+1;h=0
        assert y+i.height<=size,(size,'мало места',k);im.paste(i,(x,y));pos[k]=seen[z]=(x,y,i.width,i.height);x+=i.width+1;h=max(h,i.height)
    print(size,'занято по высоте',y+h);return im,pos
if __name__=='__main__':
    os.makedirs('/tmp/en',exist_ok=True);cats={};off={};java=[]
    for nm,px in(('BIG',64),('MID',46),('SMALL',30)):
        for n,L in frames(px).items():
            for i,(im,dx,dy) in enumerate(L):cats[f'{nm}_{n}_{i}']=im;off[f'{nm}_{n}_{i}']=(dx,dy)
    for co in('ginger','grey','cream','tux'):
        for l in('open','talk','happy','squint'):
            im,dx,dy=shot(lambda s:chead(s,ry(.12 if co=='ginger' else -.12),(0,.5,0),co,1,l),26,.5,.04);cats[f'HEAD_{co}_{l}']=im;off[f'HEAD_{co}_{l}']=(dx,dy)
    hats={}
    for p in IDS:
        L,R_=ARMS.get(p,('rest','wave'))
        for nm,px in(('HOME',50),('HOMES',24)):
            for i,l in enumerate(('happy','open')):
                if nm=='HOMES' and i:continue
                im,dx,dy=shot(lambda s:cat3(s,look=l,L=L,R_=R_,yaw=.16,tilt=-.04 if L!='chin' else .06,bow=None if p=='tie' else '3E86F2',prop=None if p=='bow' else p),px);hats[f'{nm}_{p}_{i}']=im;off[f'{nm}_{p}_{i}']=(dx,dy)
    things={n:thing(f) for n,f in TH.items()}
    for n in('yarn','fish','coin','yarn_s'):things['i_'+n]=thing(dict(yarn=yarn,fish=fsh,coin=t_coin,yarn_s=yarn)[n],{'yarn':22,'fish':15,'coin':14,'yarn_s':13}[n])
    J=['package com.retrotech.client.os.gen;','','import com.retrotech.client.os.Sprite;','import net.minecraft.resources.ResourceLocation;','','/** Картинки «Котоглиша»: собрано tools/english/art/cat.py, руками не править. */','public final class EnglishArt {',
       '    /** Кадр кота: картинка и её левый верхний угол от точки между задними лапами. */','    public record Fr(Sprite s, int dx, int dy) {}','','    private static ResourceLocation t(String n) {','        return com.retrotech.client.os.OsDraw.tex("english_" + n);','    }','']
    D=R0+'/src/main/resources/assets/retrotech/textures/gui/os/'
    for nm,items,size in(('cat',cats,1024),('hats',hats,1024),('things',things,512)):
        im,pos=pack(items,size);q=im.quantize(255,method=Image.Quantize.FASTOCTREE,dither=0) if 0 else im;im.save(D+f'english_{nm}.png',optimize=True);U=nm.upper();J.append(f'    private static final ResourceLocation {U} = t("{nm}");')
        sp=lambda k,U=U,pos=pos,size=size:'new Sprite({}, {}, {}, {}, {}, {})'.format(*pos[k],U,size);fr=lambda k:f'new Fr({sp(k)}, {off[k][0]}, {off[k][1]})'
        if nm=='cat':
            N=list(dict.fromkeys(k.split('_')[1] for k in cats if k.startswith('BIG')));J.append('    /** Движения: '+', '.join(f'{i} — {n}' for i,n in enumerate(N))+'. Размеры: 0 — большой, 1 — средний, 2 — для телефона. */');J+= [f'    public static final int {n.upper()} = {i};' for i,n in enumerate(N)]
            J.append('    public static final Fr[][][] CATS = {')
            for z in('BIG','MID','SMALL'):J.append('        {');J+=['            {'+', '.join(fr(k) for k in cats if k.startswith(f'{z}_{n}_'))+'},' for n in N];J.append('        },')
            J.append('    };');J.append('    /** Головы для разговоров: рыжий, серый, кремовый, чёрный; спокоен, говорит, рад, расстроен. */');J.append('    public static final Fr[][] HEADS = {');J+=['        {'+', '.join(fr(f'HEAD_{c}_{l}') for l in('open','talk','happy','squint'))+'},' for c in('ginger','grey','cream','tux')];J.append('    };')
        if nm=='hats':
            J.append('    public static final String[] LOOK_IDS = {'+', '.join(f'"{p}"' for p in IDS)+'};');J.append('    /** Наряды: радостный и спокойный кадр для компьютера, кадр для телефона. */');J.append('    public static final Fr[][] LOOKS = {');J+=['        {'+', '.join(fr(k) for k in(f'HOME_{p}_0',f'HOME_{p}_1',f'HOMES_{p}_0'))+'},' for p in IDS];J.append('    };')
        if nm=='things':
            J.append('    public static final String[] THING_IDS = {'+', '.join(f'"{p}"' for p in TH)+'};');J.append('    public static final Sprite[] THINGS_40 = {');J+=[f'        {sp(p)},' for p in TH];J.append('    };');J+=[f'    public static final Sprite {n.upper()} = {sp("i_"+n)};' for n in('yarn','fish','coin','yarn_s')]
    J+=['','    private EnglishArt() {}','}'];open(R0+'/src/main/java/com/retrotech/client/os/gen/EnglishArt.java','w').write('\n'.join(J)+'\n')
    os.system(f'ls -la {D}english_*')
    # значок приложения: голова Мурра в шапочке учёного
    def ico(s):
        chead(s,ry(0),(0,.62,0),'ginger',1,'open');h=At(s,ry(0),V3(0,.62,0),1/1.16*1.0);p_cap(s,None,h)
    im,_,_=shot(ico,18,.7,.04);k=Image.new('RGBA',(28,28),(0,0,0,0));k.alpha_composite(im,((28-im.width)//2,26-im.height));k.save(H0+'/icon_english.png');print('значок',im.size)
