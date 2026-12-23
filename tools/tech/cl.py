from ph import *
from shots import put,cam,text,home,scr,INK,SUB,CO,I
OUT='/tmp/'
SIL=(204,208,220);SID=(150,154,170);DK=(34,32,44)
D3={"1":(".#.","##.",".#.",".#.","###"),"2":("##.","..#",".#.","#..","###"),"3":("##.","..#",".#.","..#","##."),"4":("#.#","#.#","###","..#","..#"),"5":("###","#..","##.","..#","##."),
"6":(".##","#..","###","#.#","###"),"7":("###","..#",".#.",".#.",".#."),"8":("###","#.#","###","#.#","###"),"9":("###","#.#","###","..#","##."),"0":("###","#.#","#.#","#.#","###"),"*":("...","#.#",".#.","#.#","..."),"#":("#.#","###","#.#","###","#.#")}
W=30;PEAR=["..#..",".##..",".###.","#####","#####",".###."]
class Out(Vox):
    """Крышка снаружи в координатах закрытого телефона: низ — дальний от шарнира край, z — наружу."""
    def __init__(s,l,Hb,Hl,z0=0):s.l,s.q,s.z0=l,Hb+Hl-1,z0;s.scr=None
    def p(s,x,y,z,c,gl=.55,em=0):s.l.p(x,s.q-y,s.z0-z,c,gl,em)
def digits2(v,t,x,y,z,c,em=1.6):
    for ch in t:
        r=DIG.get(ch) or D3[ch]
        for j,q in enumerate(r):
            for i,k in enumerate(q):
                if k=='#':v.p(x+i,y+4-j,z,c,.2,em)
        x+=len(r[0])+1
def ring(v,cx,cy,r0,r1,z0,z1,f,gl=.6):
    for x in range(int(cx-r1)-1,int(cx+r1)+2):
        for y in range(int(cy-r1)-1,int(cy+r1)+2):
            d=math.hypot(x+.5-cx,y+.5-cy)
            if r0<=d<r1:
                for z in range(z0,z1):v.p(x,y,z,f(x,y),gl)
def hinge(b,l,Hb,z,R,c,cd,full=False,mid=None):
    """Валик: края держатся за корпус, середина — за крышку."""
    n=int(R+1)
    for y in range(-n,n):
        for q in range(-n,n):
            if (y+.5)**2+(q+.5)**2<=R*R+.6:
                for x in range(2 if full else 4,W-(2 if full else 4)):
                    e=x<8 or x>=W-8;(b if e else l).p(x,Hb+y,z+q,tone(cd,.8) if x in(8,W-9) else (c if e else mid or cd),.8)
def flipM(ang,Hb,z):return T(0,Hb,z)@rot(ang,'x')@T(0,-Hb,-z)
LAB=["123","456","789","*0#"]
def lidin(l,P,Hb,Hl,r,z1,body,sil=True):
    """Внутри крышки: тёмное стекло почти до краёв, экран, динамик."""
    l.slab(2,Hb+4,W-4,Hl-6,max(2,r-2),z1-1,z1,GL,0,0,gl=1,shade=0);l.screen(4,Hb+7,22,28,z1-1)
    for x in range(11,19):l.p(x,Hb+Hl-5,z1-1,SIL if x%2 else (90,88,104),.6)
# ---------------------------------------------------------------- А. Классика
def classic(col,edge=1):
    P=PAL[col];B,Ld=P['body'],P['lid'];Hb,Hl,b,l=50,42,Vox(),Vox()
    b.slab(0,0,W,Hb,7,0,6,B);b.slab(0,0,W,Hb,7,3,4,SIL,0,0,gl=.9,shade=0)                 # серебряный поясок
    b.slab(1,1,W-2,Hb-4,6,5,6,lit(B,.42),0,0)
    for r in range(4):
        for c in range(3):
            k=mix(KEY,P['b1'],.0) if r<3 or c==1 else lit(P['b2'],.45);x,y=2+c*9,23-r*7
            b.slab(x,y,8,6,2,6,7,tone(k,.9),0,0,shade=0);b.slab(x,y,8,6,2,7,8,k,0,0,shade=0)
            digits2(b,LAB[r][c],x+3 if 0 else x+2,y,8-1,mix(P['deep'],DK,.45),0)
    ring(b,15,38,2.4,6.2,6,8,lambda x,y:SIL,gl=.9)
    b.slab(13,36,4,4,1,6,9,P['b1'],0,0)
    for x,y in((14,42),(15,42),(14,33),(15,33),(10,37),(10,38),(19,37),(19,38)):b.p(x,y,7,DK)
    for x,c in((2,P['b2']),(21,P['b2'])):b.slab(x,41,7,3,1,6,8,lit(c,.2),0,0)
    b.slab(2,34,6,4,1,6,8,GREEN,0,0);b.slab(22,34,6,4,1,6,8,RED,0,0)
    b.p(15,1,6-1,DK)
    # спинка: батарейный отсек, камера
    b.slab(3,4,24,28,3,-1,0,lit(B,.22),0,0)
    for x in range(12,18):b.p(x,30,-2,tone(B,.7))
    b.art(PEAR,12,15,-2,{'#':(SIL,.9)});b.p(15,21,-2,SIL,.9)
    for x in(9,12,15,18):b.p(x,40,-1,DK);b.p(x+1,40,-1,DK)
    for y in(20,21,22,23):b.p(W,y,2,SIL,.9);b.p(W,y,3,SIL,.9)
    l.slab(0,Hb,W,Hl,7,1,6,Ld);l.slab(0,Hb,W,Hl,7,3,4,SIL,0,0,gl=.9,shade=0);lidin(l,P,Hb,Hl,7,6,Ld)
    hinge(b,l,Hb,6,2.9,B,SIL,mid=SIL)
    for y in range(8):                                                                    # антенна
        for x in(25,26):
            for z in(1,2):b.p(x,Hb+y,z,DK if y>5 else SIL if y<2 else tone(SIL,.86),.8)
    o=Out(l,Hb,Hl)
    o.slab(4,17,22,15,4,0,1,SIL,0,0,gl=.9,shade=0);o.slab(5,18,20,13,3,0,1,GL,0,0,gl=1,shade=0);digits2(o,'12:47',7,23,0,lit(P['b2'],.1))
    for x in range(7,24):
        if x%2:o.p(x,20,0,mix(GL,P['b2'],.55),.2,.6)
    ring(o,15,36.5,1.7,3.3,0,1,lambda x,y:SIL,gl=.9);ring(o,15,36.5,0,1.8,0,1,lambda x,y:GL,gl=1);o.p(14,37,0,(150,200,255),1,.8)
    o.p(21,36,0,(255,244,200),.5,.5);o.p(22,36,0,(255,244,200),.5,.5)
    o.art(PEAR,12,6,0,{'#':(SIL,.9)});o.p(15,12,0,SIL,.9)
    return b,l,Hb,6
# ---------------------------------------------------------------- Б. Тонкая
def slim(col):
    P=PAL[col];B,Ld=P['body'],P['lid'];Hb,Hl,b,l=52,43,Vox(),Vox();MET=mix(SIL,B,.35)
    b.slab(0,0,W,Hb,4,0,4,B);b.slab(0,0,W,8,4,4,6,B,1,0);b.slab(10,2,10,2,1,6,7,SIL,0,0,gl=.9)
    b.slab(1,8,W-2,Hb-11,2,3,4,(60,56,74),0,0,shade=0)                                     # тёмная подложка: светится в щелях
    g=mix(P['b2'],W_,.1)
    for x in range(1,W-1):
        for y in range(8,Hb-3):b.p(x,y,3,g,.2,.55)
    for r in range(4):
        for c in range(3):
            x,y=1+[0,10,19][c],30-r*7;w=[9,8,9][c];b.slab(x,y,w,6,1,4,5,MET,0,0,gl=.85,shade=.03);digits2(b,LAB[r][c],x+(w-3)//2,y,4,DK,0)
    ring(b,15,43,0,5.6,4,5,lambda x,y:MET,gl=.85);ring(b,15,43,2.2,3.0,4,5,lambda x,y:g,gl=.3);b.slab(13,41,4,4,1,4,5,P['b1'],0,0)
    for x,y,q in((1,44,MET),(21,44,MET),(1,38,GREEN),(21,38,RED)):b.slab(x,y,8,5,1,4,5,q,0,0,gl=.85)
    for x,y in((4,46),(5,46),(24,46),(25,46)):b.p(x,y,4,DK)
    b.slab(4,12,22,30,2,-1,0,lit(B,.18),0,0);b.art(PEAR,12,24,-2,{'#':(SIL,.9)});b.p(15,30,-2,SIL,.9)
    l.slab(0,Hb,W,Hl,4,1,4,Ld);l.slab(1,Hb+3,W-2,Hl-4,3,3,4,GL,0,0,gl=1,shade=0);l.screen(4,Hb+8,22,28,3)
    for x in range(10,20):l.p(x,Hb+Hl-4,3,SIL if x%2 else (90,88,104),.6)
    hinge(b,l,Hb,4,2.6,SIL,B,full=True,mid=mix(B,SIL,.2))
    o=Out(l,Hb,Hl)
    o.slab(3,19,24,15,2,0,1,GL,0,0,gl=1,shade=0);digits2(o,'12:47',5,26,0,W_,1.2)
    for i,x in enumerate((5,8,11)):o.p(x,22,0,[P['b1'],P['b2'],GREEN][i],.3,1.2);o.p(x+1,22,0,[P['b1'],P['b2'],GREEN][i],.3,1.2)
    ring(o,22.5,23,0,2.6,0,1,lambda x,y:SIL,gl=.9);ring(o,22.5,23,0,1.5,0,1,lambda x,y:(20,20,40),gl=1);o.p(22,23,0,(150,200,255),1,.8)
    for x in range(3,27):o.p(x,13,0,SIL,.9)
    o.art(PEAR,12,5,0,{'#':(SIL,.9)});o.p(15,11,0,SIL,.9)
    return b,l,Hb,4
# ---------------------------------------------------------------- В. Музыкальная
def music(col):
    P=PAL[col];B,Ld=P['body'],P['lid'];Hb,Hl,b,l=50,43,Vox(),Vox();WHT=(250,247,248)
    b.slab(0,0,W,Hb,9,0,6,WHT);b.slab(0,0,W,Hb,9,2,4,P['b1'],0,0,gl=.6,shade=0)            # цветной кант
    for r in range(4):
        for c in range(3):
            x,y=2+c*9+(1 if c==0 and r==3 else -1 if c==2 and r==3 else 0),22-r*6-(0);k=lit(P['body'],.15) if r<3 or c==1 else P['b2']
            b.slab(x,y+1,8,5,2,6,7,tone(k,.9),0,0,shade=0);b.slab(x,y+1,8,5,2,7,8,k,0,0,shade=0);digits2(b,LAB[r][c],x+2 if 0 else x+3,y+1,7,WHT if r<3 or c==1 else DK,0)
    ring(b,15,37.5,2.9,7.2,6,8,lambda x,y:P['b1'],gl=.8);ring(b,15,37.5,0,2.3,6,8,lambda x,y:WHT,gl=.8)
    b.art(["#..","##.","###","##.","#.."],14,35,8-1,{'#':DK})
    for x,y in((9,37),(20,37),(14,43),(15,43),(14,31),(15,31)):b.p(x,y,7,WHT)
    b.slab(1,40,5,4,1,6,7,GREEN,0,0);b.slab(24,40,5,4,1,6,7,RED,0,0)
    for x,s in((0,1),(W-1,-1)):
        for y in range(24,38,2):b.p(x-(1 if s>0 else -1)*0,y,4,DK);b.p(x,y,5 if 0 else 1,DK)
    b.slab(4,6,22,34,6,-1,0,(238,234,238),0,0);b.art(PEAR,12,20,-2,{'#':P['b1']});b.p(15,26,-2,P['b1'])
    l.slab(0,Hb,W,Hl,9,1,6,WHT);l.slab(0,Hb,W,Hl,9,3,5,P['b1'],0,0,gl=.6,shade=0)
    l.slab(1,Hb+4,W-2,Hl-6,7,5,6,GL,0,0,gl=1,shade=0);l.screen(4,Hb+8,22,28,5)
    for x in range(11,19):l.p(x,Hb+Hl-5,5,SIL if x%2 else (90,88,104),.6)
    hinge(b,l,Hb,6,2.9,WHT,P['b1'],mid=P['b1'])
    o=Out(l,Hb,Hl);cx,cy=15,24
    ring(o,cx,cy,8.4,11.3,0,1,lambda x,y:tone(P['body'],.92 if (x+y)%2 else 1),gl=.5)      # сетка динамика
    ring(o,cx,cy,7.2,8.5,0,2,lambda x,y:SIL,gl=.9);ring(o,cx,cy,0,7.3,0,1,lambda x,y:GL,gl=1)
    for i,h in enumerate((2,5,3,7,4,6,2)):
        for j in range(h):o.p(9+i*2-1,20+j,0,mix(P['b1'],P['b2'],j/6),.2,1.4)
    for x,a in((6,["#.#","##.","#.."] if 0 else ["..#",".##","###",".##","..#"]),(13,["#..","##.","###","##.","#.."]),(21,["#.#","#.#","#.#","#.#","#.#"])):o.art(a,x,4,0,{'#':P['b1']})
    o.slab(12,37,6,3,1,0,1,SIL,0,0,gl=.9);o.p(14,38,0,DK);o.p(15,38,0,DK)
    return b,l,Hb,6
def F(fn,col,ang,t=None):b,l,Hb,z=fn(col);return [(b,I,None),(l,flipM(ang,Hb,z),t)]
def board(fn,bg,items,spp,c0='sakura',c1='sky'):
    s=Scene();c=(15,47,5);cc=(15,25,6)
    put(s,F(fn,c0,20,home()),-72,-13,yaw=22,pitch=-6,k=1.0,c=c)
    put(s,F(fn,c0,180),-34,-18,yaw=-20,pitch=-6,k=1.18,c=cc)
    put(s,F(fn,c1,180),10,-18,yaw=158,pitch=-4,k=1.18,c=cc)
    for i,q in enumerate(CO):put(s,F(fn,q,18,[home(),scr('p_12_table'),scr('p_01_PICS'),home()][i]),54+(i%2)*34,(26,-32)[i//2],yaw=-15,pitch=-5,k=.57,c=c)
    return text(cam(s,bg,spp),items)
def tt(a,b,c):return [(18,14,a,INK,False,3,'l'),(18,48,b,SUB,False,1,'l'),(18,61,c,SUB,False,1,'l')]
def A(n):return board(classic,(238,226,234),tt('А. Классика','серебряный поясок, антенна, крупные цифры','снаружи часы и камера со вспышкой'),n)
def B_(n):return board(slim,(222,230,242),tt('Б. Тонкая','металл, плоские кнопки, свет в щелях','снаружи тёмное стекло с часами'),n)
def C_(n):return board(music,(244,234,216),tt('В. Музыкальная','белый корпус с цветным кантом, кнопка-колесо','снаружи динамик с эквалайзером, плеер'),n)
def all3(n):
    s=Scene();c=(15,47,5)
    put(s,F(classic,'sakura',20,home()),-62,-8,yaw=18,pitch=-6,k=1.02,c=c)
    put(s,F(slim,'sky',20,scr('p_12_table')),0,-8,yaw=5,pitch=-6,k=1.02,c=c)
    put(s,F(music,'honey',20,scr('p_01_PICS')),62,-8,yaw=-16,pitch=-6,k=1.02,c=c)
    u=[(320,12,'Раскладушка: три варианта',INK,False,2,'c')]
    for x,t in((128,'А. Классика'),(318,'Б. Тонкая'),(508,'В. Музыкальная')):u.append((x,342,t,INK,False,1,'c'))
    return text(cam(s,(232,228,240),n,half=66),u)
if __name__=='__main__':
    d=len(sys.argv)>1
    for n,f in(('0-vse',all3),('A-klassika',A),('B-tonkaya',B_),('V-muzykalnaya',C_)):
        im=f(20 if d else 220);im.save(f'/tmp/jw/c{n[0]}.png' if d else f'{OUT}raskladushka-{n}.png');print(n,flush=True)
    if d:
        s=Image.new('RGB',(1920,1080))
        for i,k in enumerate('0ABV'):s.paste(Image.open(f'/tmp/jw/c{k}.png').resize((960,540),Image.BOX),(i%2*960,i//2*540))
        s.save('/tmp/jw/c.png')
