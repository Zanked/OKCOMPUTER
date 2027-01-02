import sys,sc2
from sc2 import *
from v3 import *
sc2.vend2_=vend2
def N3(f,*a):
    sc2.vend2=f
    try:return N(f,*a)
    finally:sc2.vend2=vend2
from cnt import cnt
if __name__=='__main__':
    A=N(vend2,'red');B=N3(vend3,'red');C=N3(vend3,'red',True);n=[cnt(q) for q in(A,B,C)];print(n)
    im=comp([room(),(A,1/32,T(-1.95,0,.8)@Y(6)),(B,1/32,T(0,0,.8)),(C,1/32,T(1.95,0,.8)@Y(-6))],(0,1.62,4.6),(0,1.2,0),56)
    label(im,[(133,12,'931',True,'c'),(133,34,'на прошлой картинке',False,'c'),(320,12,'%d'%n[1],True,'c'),(320,34,'напитки объёмные',False,'c'),(507,12,'%d'%n[2],True,'c'),(507,34,'напитки плоские',False,'c')]).save('/tmp/dn/V1.png')
    label(comp([room(),(B,1/32,T(-.95,0,.9)@Y(-28)),(C,1/32,T(1.0,0,.9)@Y(-28))],(-.2,1.7,3.6),(0,1.25,.5),52),[(16,12,'%d'%n[1],True,'l'),(624,12,'%d'%n[2],True,'r')]).save('/tmp/dn/V2.png')
