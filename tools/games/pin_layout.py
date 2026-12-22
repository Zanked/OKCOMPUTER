"""Поле «Мурбола»: где стоят стенки, грибки, мишени и горка. Отсюда берут размеры и рисунок, и правила:
python3 tools/games/pin_layout.py пишет Layout.java."""
import math,os
X0,X1,Z0,Z1=-6.,6.,-16.,2.4;CX=-.525;LX=4.95;R=.34
G=lambda sg,p:(CX+sg*p[0],p[1])
ARC=[(math.cos(math.pi+i/24*math.pi)*5.9,-10.3+math.sin(math.pi+i/24*math.pi)*5.5) for i in range(25)]
OUTER=[(-5.9,2.4),(-5.9,-10.3)]+ARC[1:-1]+[(5.9,-10.3),(5.9,2.4)]
LANE=[(LX,2.4),(LX,-8.6)]
GATE=[(LX,-8.6),(5.82,-9.7)];GATE2=[(-4.30,-13.95),(-3.35,-13.05)]
NOSE=[[(-5.9,-5.75),(-5.2,-4.95),(-5.9,-4.15)],[(LX,-5.75),(4.22,-4.95),(LX,-4.15)]]                         # выступы на стенках: шарик реже уходит в крайние проходы
GUIDE=[(4.345,-3.9),(4.345,-1.53),(2.25,-.156)]
SA,SB,SC=(3.275,-4.1),(3.275,-2.13),(2.10,-1.36)
PIVOT=(2.28,.28);PAW_L=1.58;PAW_R=.40;REST,UP=-.46,.50
BUMP=[(-2.55,-9.6),(1.15,-9.7),(CX,-7.7)];BUMP_R=.94
FISH=[(-4.1+.7*i,-6.75+.14*i) for i in range(4)];FISH_W=.35;FISH_A=math.atan2(.14,.7)
MOON=(CX,-4.35);LAMPS=[(MOON[0]+1.36*math.cos(-math.pi/2+i/10*2*math.pi),MOON[1]+1.36*math.sin(-math.pi/2+i/10*2*math.pi)) for i in range(10)]
LANES=[(-5.36,-2.35),(-4.39,-2.75),(3.34,-2.75),(4.36,-2.35)]
BOWL=(2.85,-11.15);BOWL_R=.85
CAT=(CX,-13.0);CAT_A,CAT_B=2.0,1.15
def sup(a,b,n=22,p=.6):
    o=[]
    for i in range(n):t=-(i+.5)/n*2*math.pi;c,q=math.cos(t),math.sin(t);o.append((a*math.copysign(abs(c)**p,c),b*math.copysign(abs(q)**p,q)))
    return o
ROOF=[(CX-2.02,-12.9),(CX-2.02,-13.4),(CX,-14.6),(CX+2.02,-13.4),(CX+2.02,-12.9)]
CTRL=[(1.35,.02,-4.8),(1.62,.06,-5.4),(2.12,.25,-6.6),(2.85,.88,-7.95),(3.75,1.5,-9.5),(4.45,1.9,-11.3),(3.7,2.1,-13.3),(1.6,2.2,-14.75),(CX,2.2,-15.05),(-2.6,2.1,-14.7),(-4.45,1.9,-13.0),(-5.1,1.7,-10.7),(-5.12,1.5,-8.0),(-4.95,1.25,-5.9),(-4.6,1.0,-4.5),(-4.39,.92,-3.6),(-4.3,.90,-3.0)]
def spline(C,step=.25):
    """Катмулл-Ром, точки через равные шаги"""
    out=[]
    for i in range(1,len(C)-2):
        a,b,c,d=C[i-1:i+3]
        for k in range(24):
            q=k/24;out.append(tuple(.5*(2*b[j]+(c[j]-a[j])*q+(2*a[j]-5*b[j]+4*c[j]-d[j])*q*q+(3*b[j]-a[j]-3*c[j]+d[j])*q**3) for j in range(3)))
    out.append(tuple(C[-2]));L=[0]
    for p,q in zip(out,out[1:]):L.append(L[-1]+math.dist(p,q))
    n=round(L[-1]/step);res=[];k=0
    for i in range(n+1):
        d=L[-1]*i/n
        while k<len(L)-2 and L[k+1]<d:k+=1
        t=(d-L[k])/(L[k+1]-L[k]);res.append(tuple(out[k][j]+(out[k+1][j]-out[k][j])*t for j in range(3)))
    return res,L[-1]
RAMP,RAMP_LEN=spline(CTRL);RAMP_W=.58
def side(i,o):
    a,b=RAMP[max(0,i-1)],RAMP[min(len(RAMP)-1,i+1)];dx,dz=b[0]-a[0],b[2]-a[2];l=math.hypot(dx,dz);return RAMP[i][0]-dz/l*o,RAMP[i][2]+dx/l*o
LOW=next(i for i,p in enumerate(RAMP) if p[1]>.78)                             # до этого места горка низкая: шарик на поле в неё упирается
WALL,POST,SLING,GATEK,BUMPK,FISHK,BOWLK,MOUTH,RAIL=range(9)
SEG=[];CIR=[]
def line(pts,hw,k):
    for a,b in zip(pts,pts[1:]):SEG.append((*a,*b,hw,k))
line(OUTER,.12,WALL);line(LANE,.09,WALL);line(GATE,.04,GATEK);line(GATE2,.04,GATEK)
for q in NOSE:line(q,.08,POST)
for sg in(-1,1):
    line([G(sg,p) for p in GUIDE],.06,WALL);A,B,C=[G(sg,p) for p in(SA,SB,SC)];line([A,B,C],.12,POST);line([C,A],.12,SLING);CIR+=[(*p,.15,POST) for p in(A,B,C)]
CIR+=[(*p,BUMP_R,BUMPK) for p in BUMP]+[(*BOWL,BOWL_R,BOWLK)]
for x,z in FISH:c,s=math.cos(FISH_A)*FISH_W,math.sin(FISH_A)*FISH_W;SEG.append((x-c,z-s,x+c,z+s,.08,FISHK))
q=[(CAT[0]+x,CAT[1]+z) for x,z in sup(CAT_A,CAT_B)]
for a,b in zip(q,q[1:]+q[:1]):
    if a[1]<-13.1 or b[1]<-13.1:continue
    SEG.append((*a,*b,.0,MOUTH if a[1]>-12.4 and b[1]>-12.4 and max(abs(a[0]-CX),abs(b[0]-CX))<1.25 else WALL))
line(ROOF,.05,WALL)
for sg in(-1,1):line([side(i,sg*.62) for i in range(0,LOW+1,2)]+([side(LOW,sg*.62)] if LOW%2 else []),.06,RAIL)
SEG.append((*side(LOW,-.62),*side(LOW,.62),.06,RAIL))
if __name__=='__main__':
    f=lambda v:f'{v:.4f}F'.replace('.0000F','F') if isinstance(v,float) else str(v);o=['package com.retrotech.games.pinball;','','/** Размеры поля «Мурбола». Файл создаёт tools/games/pin_layout.py — руками не править. */','final class Layout {']
    o.append(f'    static final float CX = {f(CX)}, LANE = {f(LX)}, BALL = {f(R)}, PAW_L = {f(PAW_L)}, PAW_R = {f(PAW_R)}, REST = {f(REST)}, UP = {f(UP)}, PIVOT_X = {f(PIVOT[0])}, PIVOT_Z = {f(PIVOT[1])}, RAMP_W = {f(RAMP_W)}, RAMP_LEN = {f(RAMP_LEN)}, FISH_A = {f(FISH_A)};')
    o.append('    static final int '+', '.join(f'{n} = {i}' for i,n in enumerate(('WALL','POST','SLING','GATE','BUMP','FISH','BOWL','MOUTH','RAIL')))+f', LOW = {LOW};')
    def arr(name,rows,doc):
        o.append(f'    /** {doc} */');o.append(f'    static final float[][] {name} = {{')
        row='           '
        for r in rows:
            q=' {'+', '.join(f(float(v)) for v in r)+'},'
            if len(row+q)>150:o.append(row);row='           '
            row+=q
        o.extend([row,'    };'])
    arr('SEG',SEG,'Стенки: x0, z0, x1, z1, полутолщина, вид.');arr('CIR',CIR,'Круглое: x, z, радиус, вид.');arr('RAMP',RAMP,'Горка: x, y, z через равные шаги.')
    arr('FISHES',FISH,'Рыбки-мишени.');arr('LAMPS',LAMPS,'Огни вокруг луны.');arr('LANES',LANES,'Дорожки внизу: слева направо.');arr('BUMPS',BUMP,'Грибки-котики.');arr('SPOTS',[MOON,BOWL,CAT],'Луна, аквариум, обжора.')
    o+=['','    private Layout() {}','}'];p=os.path.dirname(os.path.abspath(__file__))+'/../../src/games/java/com/retrotech/games/pinball/Layout.java';os.makedirs(os.path.dirname(p),exist_ok=True);open(p,'w',encoding='utf-8').write('\n'.join(o)+'\n');print('стенок',len(SEG),'горка',len(RAMP),round(RAMP_LEN,2),'низкая до',LOW)
