"""Концепт техники 2: наряднее, кнопки и детали объёмные, но моделей всё так же немного (200–300 треугольников)."""
from tech import *
import shop,scipy.ndimage as nd
from mt import PMASK
KY=(252,246,230);DKP=(62,52,50)
def arch(x0,y0,w,h,rb,rt):
    """Контур: снизу срезанные углы, сверху скругление в два среза."""
    x1,y1=x0+w,y0+h;k=.30;return [(x0+rb,y0),(x1-rb,y0),(x1,y0+rb),(x1,y1-rt),(x1-k*rt,y1-k*rt),(x1-rt,y1),(x0+rt,y1),(x0+k*rt,y1-k*rt),(x0,y1-rt),(x0,y0+rb)]
def inset(o,d,c=None):
    xs=[p[0] for p in o];ys=[p[1] for p in o];cx,cy=(min(xs)+max(xs))/2,(min(ys)+max(ys))/2;w,h=max(xs)-min(xs),max(ys)-min(ys);return [(cx+(x-cx)*(w-2*d)/w,cy+(y-cy)*(h-2*d)/h) for x,y in o]
def maskp(im,o,x0,y0,w,h,th=.04):
    """Обрезает картинку по контуру o (картинка лежит на прямоугольнике x0,y0,w,h)."""
    k=8;a=Image.new('L',(im.width*k,im.height*k),0);ImageDraw.Draw(a).polygon([((x-x0)/w*im.width*k,(1-(y-y0)/h)*im.height*k) for x,y in o],fill=255);c=np.asarray(a).reshape(im.height,k,im.width,k).mean((1,3))/255;q=np.asarray(im).copy();q[c<th]=0;return Image.fromarray(q,'RGBA')
def bb(o):xs=[p[0] for p in o];ys=[p[1] for p in o];return min(xs),min(ys),max(xs)-min(xs),max(ys)-min(ys)
def pieces(o):
    """Режет простой многоугольник на выпуклые четырёхугольники и треугольники: [номера вершин]."""
    n=len(o);A=sum(o[i][0]*o[(i+1)%n][1]-o[(i+1)%n][0]*o[i][1] for i in range(n));q=[list(t if A>0 else t) for t in ears_(o)]
    cr=lambda a,b,c:(o[b][0]-o[a][0])*(o[c][1]-o[a][1])-(o[b][1]-o[a][1])*(o[c][0]-o[a][0]);out=[]
    while q:
        t=q.pop(0);best=None
        for k,u in enumerate(q):
            s=[v for v in t if v in u]
            if len(s)!=2:continue
            a=next(v for v in t if v not in s);d=next(v for v in u if v not in s);i=t.index(a);r=[a,t[(i+1)%3],d,t[(i+2)%3]]
            if all(cr(r[j],r[(j+1)%4],r[(j+2)%4])>1e-6 for j in range(4)):best=(k,r);break
        if best:q.pop(best[0]);out.append(best[1])
        else:out.append(t)
    return out
def poly(m,o,P,uv,mt):
    """Многоугольник с картинкой: o — контур на плоскости, P — его точки в модели, uv — места на картинке. Края ровные, а не ступеньками."""
    for t in pieces(o):
        t=t+t[-1:] if len(t)==3 else t;m.quad(*[P[i] for i in t],mt,tuple(c for i in t for c in uv[i]))
def face(m,o,z,im,back=0,em=None):
    """Лицо (или спинка) по контуру; картинка лежит на его прямоугольнике. em=None — с мягкой тенью, иначе просто картинка."""
    x,y,w,h=bb(o);im=im.convert('RGBA')
    if em is None:shop._pn[0]+=1;k=lm.mat(WH,.21,0,.3+shop._pn[0]*1e-6,0,texture(im));PAINT[k]=im
    else:k=lm.mat(WH,.3,0,.3,em,texture(im))
    uv=[((a-x)/w if not back else (x+w-a)/w,1-(b-y)/h) for a,b in o];O=[(x+u*w,y+h-v*h) for u,v in uv]
    if em is None:PMASK[k]=np.asarray(maskp(Image.new('RGBA',im.size,(255,)*4),O,x,y,w,h,.5))[:,:,3]>0
    poly(m,o,[(a,b,z) for a,b in o],uv,k)
def trace(im,eps=.8):
    """Контур рисунка (непрозрачное) в точках картинки, лесенка сглажена до прямых."""
    a=np.pad(np.asarray(im.convert('RGBA'))[:,:,3]>0,1);E={}
    for y,x in np.argwhere(a):
        for dx,dy,p,q in((0,-1,(x,y),(x+1,y)),(1,0,(x+1,y),(x+1,y+1)),(0,1,(x+1,y+1),(x,y+1)),(-1,0,(x,y+1),(x,y))):
            if not a[y+dy,x+dx]:E.setdefault(tuple(int(v) for v in p),[]).append(tuple(int(v) for v in q))
    L_=[]
    while E:
        s=next(iter(E));c=[s];p=s;d=None
        while 1:
            n=E[p];k=0
            if len(n)>1 and d:k=min(range(len(n)),key=lambda i:d[0]*(n[i][1]-p[1])-d[1]*(n[i][0]-p[0]))    # не перескакивать на соседнее пятно
            q=n.pop(k)
            if not n:del E[p]
            d=(q[0]-p[0],q[1]-p[1]);p=q
            if p==s:break
            c.append(p)
        L_.append(c)
    ar=lambda c:abs(sum(c[i-1][0]*c[i][1]-c[i][0]*c[i-1][1] for i in range(len(c))))/2
    c=max(L_,key=ar);c=[(x-1,y-1) for x,y in c];n=len(c);c=[c[i] for i in range(n) if (c[i][0]-c[i-1][0],c[i][1]-c[i-1][1])!=(c[(i+1)%n][0]-c[i][0],c[(i+1)%n][1]-c[i][1])]
    def dp(p):
        if len(p)<3:return p
        (x0,y0),(x1,y1)=p[0],p[-1];l=math.hypot(x1-x0,y1-y0) or 1;D=[abs((x-x0)*(y1-y0)-(y-y0)*(x1-x0))/l for x,y in p];i=max(range(len(p)),key=lambda i:D[i])
        return [p[0],p[-1]] if D[i]<=eps else dp(p[:i+1])[:-1]+dp(p[i:])
    i=max(range(len(c)),key=lambda i:(c[i][0]-c[0][0])**2+(c[i][1]-c[0][1])**2);j=max(range(len(c)),key=lambda j:(c[j][0]-c[i][0])**2+(c[j][1]-c[i][1])**2);i,j=min(i,j),max(i,j)
    return dp(c[i:j+1])[:-1]+dp(c[j:]+c[:i+1])[:-1]
def spread(im,n=4):
    """Прозрачные точки у края берут цвет ближайшей: ровный контур не показывает пустоту."""
    a=np.asarray(im.convert('RGBA')).copy();h=a[:,:,3]==0;ix=nd.distance_transform_edt(h,return_distances=False,return_indices=True);a=a[tuple(ix)];a[:,:,3]=255;return Image.fromarray(a,'RGBA')
def relief(m,im,x,y,z0,z1,s=.5,eps=.8,em=0,back=1,o=None,sk=.95,cut0=None,bc=None,side=None):
    """Рисунок целым куском: лицо, спинка и бока по контуру. x — середина, y — низ, s — размер точки.
    cut0=(высота, z): всё, что выше этой высоты, тянется назад до z."""
    w,h=im.width*s,im.height*s;o=o or trace(im,eps);f=spread(im);X0=x-w/2;P=[(X0+u*s,y+h-v*s) for u,v in o];n=len(P)
    if sum(P[i-1][0]*P[i][1]-P[i][0]*P[i-1][1] for i in range(n))<0:P=P[::-1]
    if cut0:
        Q=[]
        for i in range(n):
            a,b=P[i],P[(i+1)%n];Q.append(a)
            if (a[1]-cut0[0])*(b[1]-cut0[0])<-1e-9:t=(cut0[0]-a[1])/(b[1]-a[1]);Q.append((a[0]+t*(b[0]-a[0]),cut0[0]))
        P=Q;n=len(P)
    uv=[((a-X0)/w,1-(b-y)/h) for a,b in P];poly(m,P,[(a,b,z1) for a,b in P],uv,lm.mat(WH,.3,0,.3,em,texture(f)));A=np.asarray(f)
    for i in range(n):
        a,b=P[i],P[(i+1)%n];l=math.hypot(b[0]-a[0],b[1]-a[1]);nx,ny=(b[1]-a[1])/l,(a[0]-b[0])/l;C_=[]
        for k in range(1,8):
            u=(a[0]+(b[0]-a[0])*k/8-nx*s*.6-X0)/s;v=(y+h-(a[1]+(b[1]-a[1])*k/8-ny*s*.6))/s;C_.append(A[min(f.height-1,max(0,int(v))),min(f.width-1,max(0,int(u))),:3])
        c=np.median(np.array(C_,float),0) if side is None else side;zb=cut0[1] if cut0 and a[1]>=cut0[0]-1e-6 and b[1]>=cut0[0]-1e-6 and (a[1]+b[1])/2>cut0[0]+1e-6 else z0
        m.quad((*a,zb),(*b,zb),(*b,z1),(*a,z1),solid(tone(c,sk+.12*ny)),UV)
    if back:
        if cut0:
            for R_ in clip_up(P,cut0[0]):poly(m,R_,[(a,b,cut0[1]) for a,b in R_],[((a-X0)/w,1-(b-y)/h) for a,b in R_],lm.mat(WH,.3,0,.3,0,texture(Image.new('RGBA',(2,2),FL(bc)) if bc else f)))
        else:poly(m,P,[(a,b,z0) for a,b in P],uv,lm.mat(WH,.3,0,.3,0,texture(Image.new('RGBA',(2,2),FL(bc)) if bc else f)))
def clip_up(P,y0):
    """Куски контура выше прямой y0."""
    n=len(P);on=[p[1]>y0+1e-6 for p in P];out=[]
    for i in range(n):
        if on[i] and not on[i-1]:
            r=[P[i-1]];j=i
            while on[j%n]:r.append(P[j%n]);j+=1
            r.append(P[j%n]);out.append(r)
    return out
def solid(c,w=2,h=2):return tx(Image.new('RGBA',(w,h),FL(c)))
def bevim(w,h,c,mark=None):
    im=Image.new('RGBA',(w,h),FL(c));d=ImageDraw.Draw(im);d.line((0,0,w-1,0),fill=FL(lit(c,.38)));d.line((0,0,0,h-1),fill=FL(lit(c,.18)));d.line((0,h-1,w-1,h-1),fill=FL(tone(c,.88)))
    if mark:mark(im,d)
    return im
def key3(m,x,y,w,h,z0,z1,c,im,ins=.35,sc=None):
    """Объёмная клавиша: четыре скошенных бока и нарисованный верх."""
    r=[(x,y),(x+w,y),(x+w,y+h),(x,y+h)];q=[(x+ins,y+ins),(x+w-ins,y+ins),(x+w-ins,y+h-ins),(x+ins,y+h-ins)];sc=sc or c
    for i,k in((0,.62),(1,.78),(2,1.06),(3,.90)):
        j=(i+1)%4;m.quad((*r[i],z0),(*r[j],z0),(*q[j],z1),(*q[i],z1),solid(tone(sc,k)),UV)
    img(m,x+ins,y+ins,w-2*ins,h-2*ins,z1,im)
def coin3d(m,x,y,z,r,t=1.,back=False):
    o=[(x-r+a*2*r,y-r+b*2*r) for a,b in((.3,0),(.7,0),(1,.3),(1,.7),(.7,1),(.3,1),(0,.7),(0,.3))]
    for i in range(8):a,c=o[i],o[(i+1)%8];m.quad((*a,z),(*c,z),(*c,z+t),(*a,z+t),solid(tone(BRS,(.66,.74,.86,1.02,1.14,1.05,.9,.76)[i])),UV)
    pi=Image.new('RGBA',(26,26),(0,0,0,0));coin_on(pi,0,0);pi=pi.crop((1,1,25,25));img(m,x-r,y-r,2*r,2*r,z+t,pi)
    if back:m.quad((x+r,y-r,z),(x-r,y-r,z),(x-r,y+r,z),(x+r,y+r,z),tx(pi),UV)
def lofts(m,rings,mts):
    """Бока между контурами; у каждого пояса свой материал."""
    n=len(rings[0][0])
    for (a,za),(b,zb),mt in zip(rings,rings[1:],mts):
        for i in range(n):j=(i+1)%n;m.quad((*a[i],za),(*a[j],za),(*b[j],zb),(*b[i],zb),mt)
def chrome_ring(m,a,za,b,zb):
    n=len(a)
    for i in range(n):
        j=(i+1)%n;nx,ny=a[j][1]-a[i][1],a[i][0]-a[j][0];l=math.hypot(nx,ny);u=ny/l;k=1.02+.16*u if u>-.2 else .80;c=tone(CHR,k);im=Image.new('RGBA',(1,3));[im.putpixel((0,y),FL(v)) for y,v in enumerate((lit(c,.45),c,tone(c,.80)))]
        m.quad((*a[i],za),(*a[j],za),(*b[j],zb),(*b[i],zb),tx(im),UV)
# ================================================================ компьютер
def comp2(p='mint',on=1):
    t=TH[p];b,ac,dk=t['b'],t['a'],t['d'];m=M2();B=E_(b);mid=MID(p);K=(46,38,36)
    # корпус: скос спереди, хромовая полоса, выступающий дисковод
    box(m,-12.2,0,-11.8,12.2,1.,6.8,E_(dk));ext(m,[(-11.6,1),(6.6,1),(6.6,6.6),(5.4,7.8),(-11.6,7.8)],-12,12,B)
    q=Pt(48,11,mid);q.d.rectangle((0,0,47,10),outline=FL(tone(b,.92)));q.R(1,1,46,1,lit(mid,.5));q.R(1,9,46,9,tone(mid,.82))
    for i in range(3):q.R(4,3+i*2,14,3+i*2,tone(mid,.52));q.R(4,4+i*2,14,4+i*2,lit(mid,.5))
    q.R(17,2,17,8,tone(mid,.8));q.R(18,2,18,8,lit(mid,.5));q.R(38,8,40,8,(120,200,110))
    paint(m,((-12,1.05,6.62),(12,1.05,6.62),(12,6.55,6.62),(-12,6.55,6.62)),q.im)
    def drv(im,d):
        d.rectangle((2,2,17,3),fill=FL(K));d.line((2,2,17,2),fill=FL((22,16,16)));d.rectangle((8,1,11,1),fill=FL(tone(CHR,.7)));d.rectangle((3,6,5,6),fill=FL((120,200,110)))
    key3(m,-2.4,1.7,10,4.2,6.62,7.7,CHR,bevim(20,8,CHR,drv),.25);key3(m,4.6,2.2,1.9,1.1,7.7,8.3,BRS,bevim(4,2,BRS),.2)
    key3(m,8.6,2.2,2.6,2.9,6.62,7.9,BRS,bevim(5,6,BRS,lambda im,d:d.rectangle((2,2,2,3),fill=FL(ac))),.45)
    for s in(-1,1):
        with m.at(side(12*s,s)):
            im=Image.new('RGBA',(26,9),(0,0,0,0));d=ImageDraw.Draw(im)
            for i in range(4):d.line((0,i*2,25,i*2),fill=FL(tone(b,.6)));d.line((0,i*2+1,25,i*2+1),fill=FL(lit(b,.4)))
            img(m,-9,2.4,13,4.5,.06,im)
    q=Pt(48,13,b,4);q.plate(4,3,16,9,CHR,0);[q.R(6+i*3,5,7+i*3,7,K) for i in range(3)];q.metal(22,4,28,9,CHR,0);q.R(24,6,26,7,K);[q.R(33+i*2,4,33+i*2,9,tone(b,.6)) for i in range(5)];paint(m,((12,1.05,-11.66),(-12,1.05,-11.66),(-12,7.75,-11.66),(12,7.75,-11.66)),q.im)
    # монитор: скруглённый верх, хромовый ободок, светлое лицо, монета на макушке
    box(m,-6.5,7.8,-7,6.5,9,3.4,Ch());y0,X,Hh=9,12,20.4;o=arch(-X,y0,2*X,Hh,1.8,4.2);oi=inset(o,.75);zf=6.2;bk=[(x*.66,(y-y0-Hh/2)*.66+y0+Hh/2-.6) for x,y in o]
    fl=solid(b);n=len(o)
    for i in range(n):j=(i+1)%n;m.quad((*bk[i],-10.6),(*bk[j],-10.6),(*o[j],-1.2),(*o[i],-1.2),*((B,) if i in(0,2,5,8) else (fl,UV)))
    lofts(m,[(o,-1.2),(o,5.2)],[B]);chrome_ring(m,o,5.2,oi,zf)
    q=Pt(32,27,b,5);q.groove(5,5,26,20)
    for i in range(6):q.R(9,8+i*2,23,8+i*2,tone(b,.56));q.R(9,9+i*2,23,9+i*2,lit(b,.4))
    face(m,bk,-10.62,q.im,1)
    x_,y_,w_,h_=bb(oi);W_,H_=45,38;u,v=w_/W_,h_/H_;q=Pt(W_,H_,mid,6);sx,sy,sw,sh=3,4,39,26;q.R(sx-1,sy-1,sx+sw,sy+sh,tone(mid,.60));q.d.line((sx-1,sy+sh,sx+sw,sy+sh),fill=FL(lit(mid,.6)));q.d.line((sx+sw,sy,sx+sw,sy+sh),fill=FL(lit(mid,.35)));q.d.rectangle((sx,sy,sx+sw-1,sy+sh-1),fill=(0,0,0,0))
    for i in range(7):q.R(15+i*2,33,15+i*2,35,tone(mid,.56))
    q.R(40,34,41,35,(120,206,110) if on else (120,110,96));face(m,oi,zf,q.im)
    a0,a1,c0,c1=x_+sx*u,x_+(sx+sw)*u,y_+h_-(sy+sh)*v,y_+h_-sy*v;g=.5;zz=4.9;R_=[solid(c) for c in((96,82,74),(52,44,42),(34,28,28),(66,56,52))];A_=[(a0,c0),(a1,c0),(a1,c1),(a0,c1)];C_=[(a0+g,c0+g),(a1-g,c0+g),(a1-g,c1-g),(a0+g,c1-g)]
    for i in range(4):j=(i+1)%4;m.quad((*A_[i],zf),(*A_[j],zf),(*C_[j],zz),(*C_[i],zz),R_[i],UV)
    im=osim(WALL[p]).copy();a=np.asarray(im).astype(float).copy();hh,ww=a.shape[:2];yy,xx=np.mgrid[0:hh,0:ww];k=xx+yy*.75;gl_=((k>40)&(k<150))|((k>172)&(k<196));a[:,:,:3]+=(255-a[:,:,:3])*(.10*gl_)[:,:,None];im=Image.fromarray(a.astype(np.uint8),'RGBA')
    img(m,a0+g,c0+g,a1-a0-2*g,c1-c0-2*g,zz,im,1.0)
    yb=y_+(H_-36)*v
    key3(m,-10,yb-.25,2.7,2.3,zf,zf+.9,(214,74,62),bevim(5,4,(214,74,62)),.35)
    for x in(4.4,7.):key3(m,x,yb-.1,2,2,zf,zf+1.1,BRS,bevim(4,4,BRS,lambda im,d:d.line((1,1,1,2),fill=FL(tone(BRS,.55)))),.35)
    coin3d(m,0,y0+Hh-.35,4.6,2.5,2.2,True)
    # клавиатура: клин и четыре ряда-ступеньки
    kx0,kx1,z0,z1,h0,h1=-14.4,7.6,15.7,8.4,1.0,2.6;L=math.hypot(z0-z1,h1-h0);an=math.degrees(math.atan2(h1-h0,z0-z1))
    q=Pt(44,15,mid,7);q.edge(0,0,43,14,mid);q.R(1,1,42,13,DKP);paint(m,((kx0,h0,z0),(kx1,h0,z0),(kx1,h1,z1),(kx0,h1,z1)),q.im)
    m.quad((kx0,0,z0),(kx1,0,z0),(kx1,h0,z0),(kx0,h0,z0),B);m.quad((kx1,0,z0),(kx1,0,z1),(kx1,h1,z1),(kx1,h0,z0),B);m.quad((kx0,0,z1),(kx0,0,z0),(kx0,h0,z0),(kx0,h1,z1),B);m.quad((kx1,0,z1),(kx0,0,z1),(kx0,h1,z1),(kx1,h1,z1),B)
    ROW=[[(ac if i==0 else b if i in(4,8,12) else KY,3) for i in range(13)],[(KY,3)]*12+[(b,3)],[(b,5)]+[(KY,3)]*9+[(b,7)],[(b,5),(b,4),(KY,21),(b,4),(b,5)]]
    with m.at(T(kx0,h0,z0)@rot(-90+an,'x')):
        for r,ks in enumerate(ROW):
            w=sum(k[1] for k in ks);im=Image.new('RGBA',(w-1,3));fr=Image.new('RGBA',(w-1,1));x=0
            for c,n_ in ks:
                for i in range(n_-1):
                    for j in range(3):im.putpixel((x+i,j),FL((lit(c,.45),c,tone(c,.86))[j]))
                    fr.putpixel((x+i,0),FL(tone(c,.56)))
                x+=n_
                if x-1<w-1:[im.putpixel((x-1,j),FL(DKP)) for j in range(3)];fr.putpixel((x-1,0),FL((40,32,32)))
            X0=1.25;W1=19.5;yy0=L-1.75-r*1.62;h=1.38;zt=.75;U0=(X0,yy0);bv=.18
            m.quad((X0,yy0,0),(X0+W1,yy0,0),(X0+W1,yy0+bv,zt),(X0,yy0+bv,zt),tx(fr),UV);m.quad((X0,yy0+bv,zt),(X0+W1,yy0+bv,zt),(X0+W1,yy0+h,zt),(X0,yy0+h,zt),tx(im),UV)
            m.quad((X0+W1,yy0,0),(X0+W1,yy0+h,0),(X0+W1,yy0+h,zt),(X0+W1,yy0+bv,zt),solid(tone(ks[-1][0],.75)),UV);m.quad((X0,yy0+h,0),(X0,yy0,0),(X0,yy0+bv,zt),(X0,yy0+h,zt),solid(tone(ks[0][0],.8)),UV)
    # коврик и мышка со скруглённой спинкой
    q=Pt(13,14,ac,8);q.edge(0,0,12,13,ac);q.d.rectangle((2,2,10,11),outline=FL(lit(ac,.3)));paint(m,((8.7,.25,15.7),(15.2,.25,15.7),(15.2,.25,8.7),(8.7,.25,8.7)),q.im)
    with m.at(T(11.95,.25,12.2)@rot(-90,'x')):
        r0=[(-1.6,-2.3),(1.6,-2.3),(1.6,2.3),(-1.6,2.3)];r1=[(-1.35,-1.95),(1.35,-1.95),(1.35,2.05),(-1.35,2.05)]
        for i in range(4):j=(i+1)%4;m.quad((*r0[i],0),(*r0[j],0),(*r0[j],.9),(*r0[i],.9),solid(tone(mid,(.80,.76,.9,.84)[i])),UV);m.quad((*r0[i],.9),(*r0[j],.9),(*r1[j],1.5),(*r1[i],1.5),solid(tone(mid,(.95,.88,1.04,.98)[i])),UV)
        im=Image.new('RGBA',(9,14),FL(lit(mid,.35)));d=ImageDraw.Draw(im);d.line((4,0,4,6),fill=FL(tone(mid,.62)));d.line((0,7,8,7),fill=FL(tone(mid,.72)));d.rectangle((3,2,5,4),fill=FL(ac));img(m,-1.35,-1.95,2.7,4.,1.5,im)
    m.quad((11.75,.32,9.95),(12.15,.32,9.95),(12.15,.32,6.8),(11.75,.32,6.8),solid((80,68,64)),UV)
    return m
# ================================================================ телефон
def charm(m,x,y,z,L=9,r=3.4):
    """Брелок: шнурок и золотая груша."""
    im=Image.new('RGBA',(2,9));[im.putpixel((i,j),FL((206,74,62) if (i+j)%2 else (240,130,110))) for i in range(2) for j in range(9)]
    for s in(1,-1):m.quad((x-.5*s,y-L,z),(x+.5*s,y-L,z),(x+.5*s,y,z),(x-.5*s,y,z),tx(im),UV)
    coin3d(m,x,y-L-r+.4,z-.6,r,1.2,True)
def phone2(p='mint',ang=16,ch=1):
    t=TH[p];b,ac=t['b'],t['a'];m=M2();x0=-PW/2;hz=6.4;fl=solid
    def shell(o,z0,z1,out):
        """Половинка: снаружи фаска со светлой кромкой."""
        oi=inset(o,1.5);n=len(o);rr=[(oi,z0),(o,z0+1.6),(o,z1)] if out<0 else [(o,z0),(o,z1-1.6),(oi,z1)]
        for (a,za),(c,zc) in zip(rr,rr[1:]):
            for i in range(n):
                j=(i+1)%n;nx,ny=a[j][1]-a[i][1],a[i][0]-a[j][0];l=math.hypot(nx,ny);u=ny/l;sl=a is oi or c is oi;m.quad((*a[i],za),(*a[j],za),(*c[j],zc),(*c[i],zc),fl(tone(lit(b,.20) if sl else b,.93+.13*u)),UV)
        return oi
    o=arch(x0,0,PW,PB-1,3,7);o=[(x,PB-1-y) for x,y in o][::-1]                                # скругление — внизу корпуса
    oi=shell(o,0,6,-1);face(m,o,6,base2(p));x_,y_,w_,h_=bb(oi);face(m,oi,0,base_back(p).crop((2,2,PW-2,PB-2)),1)
    # клавиши: четыре ряда, крестовина, трубки
    for r in range(4):
        y=PB-1-31-r*9;im=Image.new('RGBA',(32,8));q=Pt(32,8,KY);q.im=im;q.d=ImageDraw.Draw(im)
        for i in range(3):
            X0=i*11;w=10;q.R(X0,0,X0+w-1,7,KY);q.d.line((X0,0,X0+w-1,0),fill=FL((255,255,250)));q.d.line((X0,7,X0+w-1,7),fill=FL(tone(KY,.84)));gl(q,X0+3,1,'123456789*0#'[r*3+i],(74,54,46))
            if i<2:q.R(X0+10,0,X0+10,7,DKP)
        key3(m,-16.3,y,32.6,8.2,6,7.5,KY,im,.3)
    HS=lambda rows:(lambda im,d:[im.putpixel((2+i,1+j),FL((255,250,236))) for j,r in enumerate(rows) for i,v in enumerate(r) if v=='#'])
    key3(m,-16.3,PB-1-21,9.4,8,6,7.5,(104,172,104),bevim(9,7,(104,172,104),HS((".##..",".#...",".#...",".#...",".##.."))),.3);key3(m,6.9,PB-1-21,9.4,8,6,7.5,(206,74,62),bevim(9,7,(206,74,62),HS((".....",".###.","#####","#...#"))),.3)
    def dp(im,d):
        for a in((5,1,6,1),(5,10,6,10),(1,5,1,6),(10,5,10,6)):d.rectangle(a,fill=FL((104,94,90)))
    key3(m,-6,PB-1-20.6,12,12,6,7.3,CHR,bevim(12,12,CHR,dp),.4);key3(m,-2.8,PB-1-17.4,5.6,5.6,7.3,8.6,BRS,bevim(6,6,BRS,lambda im,d:d.rectangle((2,2,3,3),fill=FL((255,236,170)))),.6)
    with m.at(T(0,PB,hz)):
        o6=[(math.cos(math.radians(30+60*i))*3.8,math.sin(math.radians(30+60*i))*3.8) for i in range(6)]
        with m.at(rot(90,'y')):
            for z0,z1,c in((-18.5,-11,CHR),(-11,11,b),(11,18.5,CHR)):
                for i in range(6):
                    a,c_=o6[i],o6[(i+1)%6];am=math.radians(60*i+60);m.quad((*a,z0),(*c_,z0),(*c_,z1),(*a,z1),fl(tone(c,.86+.22*math.sin(am))),UV)
            for z,s in((-18.5,-1),(18.5,1)):
                im=Image.new('RGBA',(8,8),FL(tone(CHR,.86)));ImageDraw.Draw(im).rectangle((3,3,4,4),fill=FL(BRS));P=((-3.8,-3.8,z),(3.8,-3.8,z),(3.8,3.8,z),(-3.8,3.8,z)) if s>0 else ((3.8,-3.8,z),(-3.8,-3.8,z),(-3.8,3.8,z),(3.8,3.8,z));m.quad(*P,tx(maskp(im,o6,-3.8,-3.8,7.6,7.6,.5)),UV)
        with m.at((rot(-ang,'x') if ang!=180 else rot(180,'x'))@T(0,0,-hz)):
            o=arch(x0,1,PW,PL,3,7);oi=shell(o,1,6,-1);face(m,o,6,lid_in2(p));img(m,-14.5,8,29,41,6.06,phim(),1.0)
            with m.at(T(0,0,1)@rot(180,'y')):
                w=PW-3;q=lid_out2(p);face(m,oi,0,q)
                o8=oct8(-14,19.6,8,8,2.4);[m.quad((*o8[i],0),(*o8[(i+1)%8],0),(*o8[(i+1)%8],1.8),(*o8[i],1.8),fl(tone(BRS,(1.1,1.05,.9,.8,.7,.75,.85,1.)[i])),UV) for i in range(8)]
                im=Image.new('RGBA',(18,18),FL(BRS));d=ImageDraw.Draw(im);d.line((5,0,12,0),fill=FL(lit(BRS,.5)));d.ellipse((3,3,14,14),fill=FL((40,32,34)));d.ellipse((5,5,12,12),fill=FL((62,74,130)));d.rectangle((6,6,8,8),fill=FL((190,216,250)));d.rectangle((10,10,11,11),fill=FL((120,96,170)));img(m,-14,19.6,8,8,1.8,cut(im,5.4).transpose(Image.ROTATE_180))
                with m.at(T(0,43.5,0)@rot(180,'z')):coin3d(m,0,0,0,8.6,1.2)
    if ch:charm(m,-x0+1.2,PB-3,hz)
    return m
def base2(p):
    t=TH[p];b,mid=t['b'],MID(p);q=Pt(PW,PB-1,b,2);h=PB-2;q.edge(0,0,PW-1,h,b);q.d.rectangle((2,3,37,58),outline=FL(tone(b,.70)));q.R(3,4,36,57,DKP);q.d.line((3,4,36,4),fill=FL((38,30,30)));q.d.line((2,58,37,58),fill=FL(lit(b,.45)));q.d.line((37,4,37,58),fill=FL(lit(b,.25)))
    for x in(4,27):q.R(x,6,x+8,9,KY);q.d.line((x,6,x+8,6),fill=FL((255,255,250)));q.d.line((x,9,x+8,9),fill=FL(tone(KY,.7)));q.R(x+3,7,x+5,7,(120,96,80))
    q.R(16,61,23,61,tone(b,.6));q.R(16,62,23,62,lit(b,.4));return q.im
def lid_in2(p):
    im=lid_in(p);d=ImageDraw.Draw(im);return im
def lid_out2(p,clock='12:47'):
    """Как видно на закрытом телефоне (шарнир сверху), потом переворачиваем: модель крышки растёт от шарнира вверх."""
    t=TH[p];b=t['b'];q=Pt(PW-3,PL-3,b,5);W=PW-3;q.d.rectangle((2,2,W-3,27),fill=FL(CHR));q.d.line((2,2,W-3,2),fill=FL(lit(CHR,.6)));q.d.line((2,27,W-3,27),fill=FL(tone(CHR,.66)));q.R(3,3,W-4,26,(44,36,36));q.d.line((3,3,W-4,3),fill=FL((24,18,18)))
    for y in range(4,27):
        for x in range(4,W-4):
            k=x+y
            if 38<k<46 or 48<k<50:q.im.putpixel((x,y),FL((66,56,56)))
    x=3
    for ch in clock:gl(q,x,6,ch,(255,248,226),2);x+=7 if ch!=':' else 3
    for i,c in enumerate(((236,112,122),(244,190,84),(126,200,116))):q.R(5+i*5,20,7+i*5,22,c);q.d.line((5+i*5,20,7+i*5,20),fill=FL(lit(c,.5)))
    q.R(3,30,W-4,30,tone(b,.70));q.R(3,31,W-4,31,lit(b,.5));q.groove(4,33,W-6,51)
    return q.im.transpose(Image.ROTATE_180)
# ================================================================ фотоаппарат
OR,ORD,ORL,WT=(240,162,52),(196,112,30),(252,196,96),(255,248,234)
def foxface():
    """Мордочка вокруг объектива: 38x40, сверху глаза, по бокам белые щёки."""
    im=Image.new('RGBA',(38,40),FL(OR));d=ImageDraw.Draw(im);R=lambda x0,y0,x1,y1,c:d.rectangle((x0,y0,x1,y1),fill=FL(c))
    for y in range(40):
        for x in range(38):im.putpixel((x,y),FL(tone(OR,1.07-.17*y/40)))
    d.polygon([(0,20),(6,21),(9,26),(11,33),(15,39),(0,39)],fill=FL(WT));d.polygon([(37,20),(31,21),(28,26),(26,33),(22,39),(37,39)],fill=FL(WT));R(17,0,20,3,ORL);R(18,4,19,5,ORL)
    for x in(8,25):
        R(x,7,x+4,13,(48,36,38));R(x+1,6,x+3,6,(48,36,38));R(x+1,14,x+3,14,(48,36,38));R(x+(1 if x<19 else 2),7,x+(2 if x<19 else 3),9,(255,255,255));R(x+(3 if x<19 else 1),12,x+(3 if x<19 else 1),12,(150,130,140));R(x+1,2,x+3,3,WT)
    for x in(3,32):R(x,17,x+2,18,(250,150,120))
    for y in range(40):
        for x in(0,37):im.putpixel((x,y),FL(ORD))
    d.line((0,39,37,39),fill=FL(ORD));return im
def cam2(p='mint',ch=1):
    t=TH[p];b,ac,mid=t['b'],t['a'],MID(p);m=M2();B=E_(b);W_,H_=64,44;Z0,Z1=-9,9;fl=solid
    def bands(q):
        q.edge(0,0,63,43,mid);q.R(0,0,63,9,b);q.d.line((0,0,63,0),fill=FL(lit(b,.5)));q.R(0,10,63,10,CHR);q.d.line((0,11,63,11),fill=FL(tone(mid,.70)));q.R(0,37,63,43,b);q.R(0,36,63,36,CHR);q.d.line((0,43,63,43),fill=FL(tone(b,.68)))
        for y in range(13,35):
            for x in range(1,63):
                if (x+y)%3==0 and (x-y)%3==0:q.im.putpixel((x,y),FL(tone(mid,.92)))
    q=Pt(64,44,mid,2);bands(q)
    [q.R(59,27+i*2,62,27+i*2,tone(mid,.60)) for i in range(4)]
    r=Pt(64,44,mid,3);bands(r);r.metal(5,3,15,6,CHR,0);[r.R(47+i*2,3,47+i*2,6,tone(b,.6)) for i in range(5)]
    r.d.rectangle((4,12,41,35),fill=FL(CHR));r.d.line((4,12,41,12),fill=FL(lit(CHR,.6)));r.d.line((4,35,41,35),fill=FL(tone(CHR,.66)));r.R(5,13,40,34,(44,36,36))
    o=oct8(-32,0,64,44,5);oi=inset(o,1.3)
    for a,za,c,zc,k in((oi,Z0,o,Z0+1.5,.2),(o,Z0+1.5,o,Z1-1.5,0),(o,Z1-1.5,oi,Z1,.35)):
        for i in range(8):
            j=(i+1)%8;ny=(a[i][0]-a[j][0])/math.hypot(a[j][1]-a[i][1],a[i][0]-a[j][0]);m.quad((*a[i],za),(*a[j],za),(*c[j],zc),(*c[i],zc),*((B,) if k==0 and i%2==0 else (fl(tone(lit(b,k),.92+.13*ny)),UV)))
    face(m,oi,Z1,q.im);face(m,oi,Z0,r.im,1)
    # сзади: снимок, крестовина, две кнопки
    with m.at(T(0,0,Z0)@rot(180,'y')):
        ph=Image.new('RGBA',(29,20));[ph.putpixel((i,j),(*ART.getpixel((81+i,225+j)),255)) for j in range(20) for i in range(29)]
        img(m,-26,10.2,32,20,.07,ph,1.0)
        def dp(im,d):
            for a in((5,1,6,1),(5,10,6,10),(1,5,1,6),(10,5,10,6)):d.rectangle(a,fill=FL((104,94,90)))
        key3(m,14,19,13,13,0,1.3,CHR,bevim(12,12,CHR,dp),.4);key3(m,17.6,22.6,5.8,5.8,1.3,2.6,BRS,bevim(6,6,BRS),.6)
        for x,c in((14,(206,74,62)),(21.4,(104,172,104))):key3(m,x,10.6,5.6,5.4,0,1.5,c,bevim(5,5,c),.5)
    # ручка
    g=Pt(13,40,b,5);d=g.d
    for i in range(7):g.R(2,17+i*3,10,17+i*3,tone(b,.62));g.R(2,18+i*3,10,18+i*3,lit(b,.45))
    key3(m,-30.4,3.4,14,37.4,Z1,Z1+3.6,b,g.im.crop((0,2,13,38)),1.0);coin3d(m,-23.4,34.2,Z1+3.6,4.2,.8)
    # лисичка: рельефная мордочка, ушки, объектив
    CXF=10;PX,PY=CXF-19,3.4;of=oct8(PX,PY,38,40.6,7);zp=Z1+1.8
    for i in range(8):j=(i+1)%8;m.quad((*of[i],Z1),(*of[j],Z1),(*of[j],zp),(*of[i],zp),fl(tone(OR,(.55,.62,.72,.95,1.05,.95,.8,.62)[i])),UV)
    face(m,of,zp,foxface())
    for s in(-1,1):
        cx=CXF+s*11.4;A=[(cx-6.4,42.6),(cx+6.4,42.6),(cx+s*3.4,55)];A=[A[0],A[1],A[2]];z0,z1=2.5,zp-.3
        im=Image.new('RGBA',(26,26),(0,0,0,0));d=ImageDraw.Draw(im);X=lambda x:(x-(cx-6.5))*2;Y=lambda y:(55.6-y)*2;d.polygon([(X(x),Y(y)) for x,y in A],fill=FL(tone(OR,1.05)),outline=FL(ORD));c=np.mean(A,0);I_=[(c[0]+(x-c[0])*.5,c[1]-1+(y-c[1])*.55) for x,y in A];d.polygon([(X(x),Y(y)) for x,y in I_],fill=FL((255,226,196)))
        d.polygon([(X(c[0]+(x-c[0])*.99),Y(y)) for x,y in(A[2],(A[2][0]-1.7,51),(A[2][0]+1.7-s*1.2,51))],fill=FL((92,56,40)))
        m.tri((*A[0],z1),(*A[1],z1),(*A[2],z1),tx(im),((A[0][0]-cx+6.5)/13,(55.6-A[0][1])/13,(A[1][0]-cx+6.5)/13,(55.6-A[1][1])/13,(A[2][0]-cx+6.5)/13,(55.6-A[2][1])/13,(A[2][0]-cx+6.5)/13,(55.6-A[2][1])/13)) if 0 else img(m,cx-6.5,42.6,13,13,z1,im)
        for i,k in((1,.86),(2,.98)):a,c_=A[i],A[(i+1)%3];m.quad((*a,z0),(*c_,z0),(*c_,z1),(*a,z1),fl(tone(OR,k)),UV)
        m.quad((*A[1],z0),(*A[0],z0),(*A[2],z0),(*A[2],z0),fl(ORD),UV)
    LX,LY=CXF,17.2;O=lambda r:oct8(LX-r,LY-r,2*r,2*r,r*.586)
    rib=Image.new('RGBA',(12,6))
    for i in range(12):
        for j in range(6):rib.putpixel((i,j),FL(tone(CHR,.70) if i%3==0 else lit(CHR,.45) if i%3==1 else CHR))
    L8=(.62,.66,.80,.95,1.08,1.02,.9,.72);a,c=O(13.6),O(12.2)
    for i in range(8):
        j=(i+1)%8;m.quad((*a[i],zp),(*a[j],zp),(*a[j],zp+5.4),(*a[i],zp+5.4),tx(Image.fromarray(np.clip(np.asarray(rib)*np.array([L8[i]]*3+[1]),0,255).astype(np.uint8),'RGBA')),UV);m.quad((*a[i],zp+5.4),(*a[j],zp+5.4),(*c[j],zp+6.8),(*c[i],zp+6.8),fl(tone(lit(b,.25),.80+.30*L8[i]-.02)),UV)
    f=Pt(25,25,b,6)
    for k_ in range(8):k=k_*math.pi/4;x,y=round(12+11*math.cos(k)),round(12+11*math.sin(k));f.R(x,y,x,y,BRS)
    face(m,c,zp+6.8,f.im);e=O(9.4)
    for i in range(8):j=(i+1)%8;m.quad((*e[i],zp+6.8),(*e[j],zp+6.8),(*e[j],zp+9.6),(*e[i],zp+9.6),fl(tone(CHR,.25+.8*L8[i])),UV)
    img(m,LX-9.4,LY-9.4,18.8,18.8,zp+9.6,cut(lens_im(),6.2))
    # сверху: спуск, колёсико, вспышка
    with m.at(T(0,44,0)@rot(-90,'x')):
        key3(m,-28.4,-4,9.6,9,0,1.6,CHR,bevim(10,9,CHR),.5);key3(m,-26.6,-2.4,6,5.8,1.6,3.6,(206,74,62),bevim(6,6,(206,74,62)),.6)
    with m.at(T(0,0,-6)):
        key3(m,-17,42,9.5,8.2,0,10,CHR,Image.new('RGBA',(2,2),FL(CHR)),.01)
        im=Image.new('RGBA',(8,6),FL((255,246,214)));d=ImageDraw.Draw(im);[d.line((x,0,x,5),fill=FL((236,216,166))) for x in(1,3,5,7)];d.rectangle((0,0,7,0),fill=FL((255,255,255)));img(m,-15.9,44.4,7.3,5.,10.1,im)
        m.quad((-7.51,42,0),(-16.99,42,0),(-16.99,50.2,0),(-7.51,50.2,0),fl(tone(CHR,.8)),UV)
    if ch:
        box(m,-33.8,34,-1.6,-32,37.6,1.6,Br());charm(m,-33.4,34.4,0,11,4.2)
    return m
