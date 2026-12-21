"""Лапа-курсор: кошачья лапка в поварском рукаве."""
from kit import *
def paw_sprite(coat='cream',yaw=.42,size=(46,64),span=4.5,pitch=-.95,cuff=7.5,band='F2566B'):
    """кошачья лапа в поварском рукаве; кончик — в точке, которую возвращаем"""
    fur={'cream':('FFE9C8','EBCB9E'),'ginger':('FFB05C','DE7F3C'),'grey':('B9BFD0','8E95AB'),'tuxedo':('4A4A58','353542')}[coat]
    ft=tex(12,12,lambda x,y:rgb(fur[1]) if y%6 in(0,) and 2<x<10 else rgb(fur[0])*(1.03 if (x+y)%5==0 else 1))
    w=speck('FFFFFF',[-8,-4],5,p=.25);sl=tex(8,8,lambda x,y:rgb('FFFFFF')*(.97 if x%4==0 else 1))
    dist=16;e=np.array([0,math.sin(-pitch)*dist,math.cos(-pitch)*dist]);q=Scene(e,0,pitch,2*math.degrees(math.atan(H/2/(size[0]/span*dist))))
    M=ry(yaw)@rx(.10);k=6
    q.box(-.62,0,0,.62,1.05,2.0,ft,M=M,k=k)
    q.box(-.72,-.08,1.7,.72,1.18,cuff,sl,M=M,k=k);q.box(-.76,-.12,1.62,.76,1.22,1.98,flat(band),M=M,k=k)
    q.box(-.74,-.05,-1.15,.74,1.12,.35,w,M=M,k=k)
    for x in(-.47,0,.47):q.box(x-.215,.0,-1.62,x+.215,.98,-1.1,w,M=M,k=k)
    for x in(-.235,.235):q.box(x-.05,.4,-1.5,x+.05,1.135,-.62,flat('B79FC2'),M=M,k=k)
    q.render(ext=8,cen=(0,0,1.5),ao=.45,aor=.35,bloom=0,sun=(-.5,.9,.35),suncol=(.40,.36,.28),up=(.68,.66,.72),dn=(.60,.54,.64))
    m=q.z<1e8;a=np.dstack([q.img,m*255.]).astype('uint8');al=m;pad=np.pad(al,1);n=pad[:-2,1:-1]|pad[2:,1:-1]|pad[1:-1,:-2]|pad[1:-1,2:];e2=n&~al;a[e2]=[58,42,92,255]
    tip=q.scr(M@np.array([0,.5,-1.5]));ys,xs=np.where(a[...,3]>0);x0,x1,y0,y1=xs.min(),xs.max()+1,ys.min(),ys.max()+1
    im=Image.fromarray(a[y0:y1,x0:x1],'RGBA');return im,(tip[0]-x0,tip[1]-y0)
