from ph import *
from ui import S as Ui
OUT='/tmp/'
def cam(s,bg,spp,W=1920,H=1080,half=62,cy=0,ex=26,ey=30):
    D=420;return s.render(W,H,(ex,cy+ey,D),(0,cy,0),half/D,bg,spp=spp,floor=-half-14,sunk=1.25,sun=(-.5,.8,1.0))
def put(s,parts,x,y,z=0,yaw=0,pitch=0,roll=0,k=1,c=(15,42,5)):
    """parts: [(фигура, своя матрица, картинка)], c — центр фигуры."""
    M=T(x,y,z)@rot(roll,'z')@rot(yaw,'y')@rot(pitch,'x')@S_(k)@T(-c[0],-c[1],-c[2])
    for v,m,t in parts:s.add(v,M@m,t)
I=np.eye(4)
def F_(col,ang,t=None):b,l=flip(col);return [(b,I,None),(l,flipM(ang),t)]
def Sl(col,up,t=None):a,b=slider(col);return [(a,I,None),(b,T(0,up,0),t)]
def Mo(col,t=None):return [(mono(col),I,t)]
def text(im,items):
    u=Ui(im,im.width//3,im.height//3)
    for x,y,t,c,b,k,al in items:u.t(x,y,t,c,b=b,k=k,al=al)
    u.flush();return u.big.convert('RGB')
CO=['sakura','sky','honey','cream']
INK='3A3148';SUB='7C7190'
def one(spp):
    s=Scene()
    put(s,F_('sakura',20,home()),-66,-13,yaw=20,pitch=-6,k=1.02)
    put(s,F_('sakura',20),-22,-6,yaw=202,pitch=4,k=.92)
    put(s,F_('sky',180),20,-22,yaw=-20,pitch=-10,roll=180,k=1.05,c=(15,21,6))
    ts=[None,scr('p_12_table'),scr('p_01_PICS'),scr('p_20_murr')]
    for i,c in enumerate(CO):put(s,F_(c,16,[home(),scr('p_12_table'),scr('p_01_PICS'),home()][i]),56+(i%2)*34,(23,-31)[i//2]+0,yaw=-14,pitch=-5,k=.6)
    im=cam(s,(240,222,234),spp)
    return text(im,[(18,14,'1. Котораскладушка',INK,False,3,'l'),(18,48,'круглая, с ушками, снаружи мордочка с часами',SUB,False,1,'l'),(18,61,'лапка: пальчики - стрелки, подушечка - ОК',SUB,False,1,'l')])
def two(spp):
    s=Scene()
    put(s,Sl('sakura',19,scr('p_01_PICS')),-66,-12,yaw=20,pitch=-6,k=1.25,c=(14,32,5))
    put(s,Sl('sakura',19),-20,-8,yaw=200,pitch=2,k=1.1,c=(14,32,3))
    put(s,Sl('sky',0,home()),19,-16,yaw=-22,pitch=-8,k=1.12,c=(14,23,5))
    for i,c in enumerate(CO):put(s,Sl(c,18,[home(),scr('p_12_table'),scr('p_01_PICS'),home()][i]),58+(i%2)*32,(24,-30)[i//2],yaw=-14,pitch=-5,k=.76,c=(14,32,5))
    im=cam(s,(246,234,214),spp)
    return text(im,[(18,14,'2. Мороженое',INK,False,3,'l'),(18,48,'слайдер: глазурь с экраном едет вверх,',SUB,False,1,'l'),(18,61,'под ней вафля с кнопками',SUB,False,1,'l')])
def three(spp):
    s=Scene()
    put(s,Mo('sakura',home()),-78,-12,yaw=20,pitch=-6,k=1.5,c=(15,23,3))
    put(s,Mo('sakura'),-6,-12,yaw=202,pitch=2,k=1.36,c=(15,23,3))
    put(s,Mo('sakura',home()),26,-12,yaw=84,pitch=0,k=1.25,c=(15,23,3))
    for i,c in enumerate(CO):put(s,Mo(c,[home(),scr('p_12_table'),scr('p_01_PICS'),home()][i]),50+(i%2)*36,(23,-29)[i//2],yaw=-14,pitch=-5,k=.82,c=(15,23,3))
    im=cam(s,(220,232,244),spp)
    return text(im,[(18,14,'3. Лапка',INK,False,3,'l'),(18,48,'тонкий, почти весь - экран, кнопка-лапка светится',SUB,False,1,'l'),(18,61,'сзади камера-лапка, сбоку хвостик',SUB,False,1,'l')])
def all3(spp):
    s=Scene()
    put(s,F_('sakura',20,home()),-64,-8,yaw=18,pitch=-6,k=1.02)
    put(s,Sl('honey',19,scr('p_01_PICS')),0,-8,yaw=6,pitch=-6,k=1.28,c=(14,32,5))
    put(s,Mo('sky',scr('p_12_table')),64,-10,yaw=-16,pitch=-6,k=1.55,c=(15,23,3))
    im=cam(s,(232,228,242),spp,half=66);u=[(320,14,'Новые телефоны: три идеи',INK,False,2,'c')]
    for x,t in((122,'1. Котораскладушка'),(318,'2. Мороженое'),(508,'3. Лапка')):u.append((x,338,t,INK,False,1,'c'))
    return text(im,u)
if __name__=='__main__':
    import time
    d=len(sys.argv)>1 and sys.argv[1]=='draft'
    for n,f in(('0-vse-tri',all3),('1-kotoraskladushka',one),('2-morozhenoe',two),('3-lapka',three)):
        t=time.time();im=f(20 if d else 220);im.save((f'/tmp/jw/k{n[0]}.png') if d else f'{OUT}koncept-telefon-{n}.png');print(n,time.time()-t)
