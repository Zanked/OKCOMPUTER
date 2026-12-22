"""Карты «Котынки»: тела карт без достоинства, рубашки, мелкие карты для телефона."""
from cats2d import *
CW,CH=43,59;MW,MH=16,22
RK={'Т':['#####','#####','..##.','..##.','..##.','..##.','..##.'],'В':['####.','##.##','##.##','####.','##.##','##.##','####.'],'Д':['..####.','.##.##.','.##.##.','.##.##.','.##.##.','#######','##...##'],'К':['##.##','##.##','####.','###..','####.','##.##','##.##'],
 'A':['.###.','##.##','##.##','#####','##.##','##.##','##.##'],'J':['...##','...##','...##','...##','##.##','##.##','.###.'],'Q':['.###..','##.##.','##.##.','##.##.','##.##.','##.##.','.##.##'],
 '2':['####.','...##','...##','.###.','##...','##...','#####'],'3':['####.','...##','...##','.###.','...##','...##','####.'],'4':['##.##','##.##','##.##','#####','...##','...##','...##'],'5':['#####','##...','####.','...##','...##','...##','####.'],'6':['.###.','##...','####.','##.##','##.##','##.##','.###.'],'7':['#####','...##','...##','..##.','..##.','.##..','.##..'],'8':['.###.','##.##','##.##','.###.','##.##','##.##','.###.'],'9':['.###.','##.##','##.##','.####','...##','...##','.###.'],'10':['.##..###.','###.##.##','.##.##.##','.##.##.##','.##.##.##','.##.##.##','####.###.']}
TK={'Т':['###','.#.','.#.','.#.','.#.'],'В':['##.','#.#','##.','#.#','##.'],'Д':['.##.','.##.','.##.','####','#..#'],'К':['#.#','#.#','##.','#.#','#.#'],'A':['.#.','#.#','###','#.#','#.#'],'J':['..#','..#','..#','#.#','.#.'],'Q':['.#..','#.#.','#.#.','###.','.###'],
 '2':['##.','..#','.#.','#..','###'],'3':['##.','..#','.#.','..#','##.'],'4':['#.#','#.#','###','..#','..#'],'5':['###','#..','##.','..#','##.'],'6':['.#.','#..','###','#.#','###'],'7':['###','..#','.#.','.#.','.#.'],'8':['###','#.#','###','#.#','###'],'9':['###','#.#','###','..#','##.'],'10':['#.###','#.#.#','#.#.#','#.#.#','#.###']}
RU=['Т','2','3','4','5','6','7','8','9','10','В','Д','К'];EN=['A','2','3','4','5','6','7','8','9','10','J','Q','К']
SU=[['.##.##.','#######','#######','#######','.#####.','..###..','...#...'],['...#...','..###..','.#####.','#######','.#####.','..###..','...#...'],['...#...','..###..','.#####.','#######','#######','##.#.##','..###..'],['..###..','..###..','.#.#.#.','#######','#######','.#.#.#.','..###..']]
SS=[['.#.#.','#####','#####','.###.','..#..'],['..#..','.###.','#####','.###.','..#..'],['..#..','.###.','#####','#####','..#..'],['..#..','.###.','#####','##.##','..#..']]
SCOL=['E0304E','E8542E','2C2650','1C5648']
white=lambda rows:art(rows,{'#':'FFFFFF'})
def bigsuit(s,n=25):
    im=Image.new('RGBA',(n,n),(0,0,0,0));p=im.load();c=hx(SCOL[s]);l=PX.light(c,.35);k=PX.dark(c,.3) if s<2 else PX.dark(c,.45)
    for y in range(n):
        for x in range(n):
            X,Y=(x+.5-n/2)/(n/2),(y+.5-n/2)/(n/2)
            if s==0:q=(abs(X)-.45)**2+(Y+.40)**2<.235 or (Y>-.42 and abs(X)<.93*(1-(Y+.30)/1.25) and Y<.95)
            elif s==1:q=abs(X)/.80+abs(Y)/1.0<=1
            elif s==2:q=(abs(X)-.45)**2+(Y-.28)**2<.215 or (Y<.42 and abs(X)<.90*(Y+.98)/1.24) or (Y>.3 and abs(X)<.08+.36*max(0,Y-.45)**1.1*1.6 and Y<.98)
            else:q=X*X+(Y+.50)**2<.19 or (abs(X)-.50)**2+(Y-.16)**2<.19 or (abs(X)<.22 and -.4<Y<.4) or (Y>.2 and abs(X)<.08+.36*max(0,Y-.45)**1.1*1.6 and Y<.98)
            if q:p[x,y]=l if X*.6+Y*.8<-.42 else k if X*.6+Y*.8>.50 else c
    return im
def blank(c='FFFDF7',w=CW,h=CH,r=4):
    im=Image.new('RGBA',(w,h),(0,0,0,0));d=ImageDraw.Draw(im);d.rounded_rectangle((0,0,w-1,h-1),r,fill=hx('5A4668'));d.rounded_rectangle((1,1,w-2,h-2),r-1,fill=hx(c));d.line((r-1,h-2,w-r,h-2),fill=hx('E2D6E0'));return im
FC={0:('ginger','FFD6DC','E8455E','FFE08A'),1:('cream','FFE6C0','F0803C','FFF0C8'),2:('black','D9D4F6','4E3FB0','FFD23F'),3:('grey','CDEBDC','2E8C6C','FFE08A')}
def face(r,s):
    co,bg,rb,tr=FC[s];w,h=33,37;L=Image.new('RGBA',(w,h),hx(bg));d=ImageDraw.Draw(L)
    for y in range(0,h,6):
        for x in range((y//6%2)*4,w,8):d.rectangle((x,y,x+1,y),fill=pmix(hx(bg),(255,255,255,255),.75))
    cx,cy=w//2,19
    d.ellipse((cx-14,h-10,cx+13,h+12),fill=hx(rb));d.arc((cx-14,h-10,cx+13,h+12),180,360,fill=PX.dark(hx(rb),.4))
    if r==13:d.rectangle((cx-13,h-6,cx+12,h-4),fill=hx('FFFFFF'));[d.point((cx+q,h-5),fill=hx('2A1F48')) for q in range(-11,12,4)];d.rectangle((cx-2,h-4,cx+1,h),fill=hx(tr))
    elif r==12:[d.ellipse((cx+q-1,h-6-abs(q)//5,cx+q+1,h-4-abs(q)//5),fill=hx('FFFFFF')) for q in(-9,-5,-1,3,7)];d.rectangle((cx-1,h-4,cx+1,h-2),fill=hx(tr))
    else:d.polygon([(cx-7,h-9),(cx,h-3),(cx+6,h-9)],fill=hx('FFFFFF'));d.rectangle((cx-1,h-5,cx,h),fill=hx(tr))
    hd,hx_,hy_=khead(co,11.5,9.5,look={13:'open',12:'happy',11:'wink'}[r],eye='FFE27A' if co=='black' else None);T=Image.new('RGBA',(w,h+10),(0,0,0,0));T.alpha_composite(L,(0,10));T.alpha_composite(hd,(cx-hx_,cy+10-hy_));gear(T,{13:'crown',12:'tiara',11:'feather'}[r],cx,cy+10-(6 if r>11 else 5))
    if r==11:                                                                 # ушки поверх шапки
        p1,p2=T.load(),hd.load()
        for y in range(hd.height):
            for x in range(hd.width):
                if p2[x,y][3] and abs(x-hx_+.5)>=5 and y<hy_-6:p1[x+cx-hx_,y+cy+10-hy_]=p2[x,y]
    return T.crop((0,10,w,h+10))
PIP={2:[(1,0),(1,3)],3:[(1,0),(1,1.5),(1,3)],4:[(0,0),(2,0),(0,3),(2,3)]};PIP[5]=PIP[4]+[(1,1.5)];PIP[6]=PIP[4]+[(0,1.5),(2,1.5)];PIP[7]=PIP[6]+[(1,.75)];PIP[8]=PIP[7]+[(1,2.25)];PIP[9]=[(a,b) for a in(0,2) for b in(0,1,2,3)]+[(1,1.5)];PIP[10]=[(a,b) for a in(0,2) for b in(0,1,2,3)]+[(1,.5),(1,2.5)]
def body(r,s):
    im=blank();c=SCOL[s];su=art(SU[s],{'#':c})
    if r>10:d=ImageDraw.Draw(im);d.rectangle((4,11,38,49),fill=hx('8A7A98'));im.alpha_composite(face(r,s),(5,12))
    elif r==1:
        im.alpha_composite(outline(bigsuit(s),'5A2038' if s<2 else '17122E'),(CW//2-13,CH//2-13));d=ImageDraw.Draw(im);X,Y=CW//2-5,CH//2-4+(2 if s==2 else 0)
        for a,b in((0,2),(3,0),(6,0),(9,2)):d.rectangle((X+a,Y+b,X+a+1,Y+b+2),fill=hx('FFFFFF'))
        d.rectangle((X+3,Y+5,X+7,Y+8),fill=hx('FFFFFF'));d.rectangle((X+2,Y+6,X+8,Y+8),fill=hx('FFFFFF'))
    else:
        for a,b in PIP[r]:im.alpha_composite(su if b<=1.5 else su.transpose(1),(8+a*10,int(round(13+b*9))))
    return im
BACKS=[('3E5CC8','6C8CF0','paw'),('D8456E','FF9CB8','fish'),('7A48C0','B08CF0','star'),('2A8AA8','7CDCEC','wave'),('E89A34','FFD27A','check')]
PAWM={(1,2),(3,1),(5,1),(7,2),(3,4),(4,4),(5,4),(2,5),(3,5),(4,5),(5,5),(6,5),(3,6),(5,6),(4,6)};FISHM={(2,3),(3,2),(4,2),(5,2),(3,3),(4,3),(5,3),(6,3),(3,4),(4,4),(5,4),(7,2),(7,4),(8,1),(8,5),(1,3)}
def back(i,w=CW,h=CH):
    c,c2,kind=BACKS[i];small=w<30;im=blank(w=w,h=h,r=2 if small else 4);m=1 if small else 3;d=ImageDraw.Draw(im);d.rectangle((m+(1 if small else 0),m+(1 if small else 0),w-m-1-(1 if small else 0),h-m-1-(1 if small else 0)),fill=hx(c));p=im.load();m+=1
    for y in range(m+(1 if small else 0),h-m-(1 if small else 0)):
        for x in range(m+(1 if small else 0),w-m-(1 if small else 0)):
            X,Y=x-m,y-m
            if kind=='paw':q=(X%9,(Y+(X//9%2)*4)%9) in PAWM
            elif kind=='fish':q=(X%12,(Y+(X//12%2)*4)%8) in FISHM
            elif kind=='wave':q=(y+int(2*math.sin(x/3)))%6<2
            elif kind=='star':q=(x*7+y*13)%(31 if small else 53)==0 or (not small and (x*7+y*13)%53 in(7,46) and False)
            else:q=(X//(3 if small else 5)+Y//(3 if small else 5))%2
            if q:p[x,y]=hx(c2)
    if not small:d.rectangle((4,4,w-5,h-5),outline=hx(c2))
    return im
def mini(r,s):
    im=blank(w=MW,h=MH,r=2)
    if r>10:
        co=FC[s][0];d=ImageDraw.Draw(im);d.rectangle((1,9,MW-2,MH-3),fill=hx(FC[s][1]));h,cx,cy=khead(co,6,5,look='open',eye='FFE27A' if co=='black' else None,stripes=False);t=Image.new('RGBA',(MW,MH),(0,0,0,0));t.alpha_composite(h,(8-cx,15-cy)) if 8-cx>=0 else t.paste(h.crop((cx-8,0,h.width,h.height)),(0,15-cy));d=ImageDraw.Draw(t)
        if r==13:d.rectangle((5,8,10,10),fill=hx('FFC23A'));[d.point((q,7),fill=hx('FFC23A')) for q in(5,7,8,10)];d.point((7,9),fill=hx('F2455A'))
        elif r==12:d.rectangle((6,9,9,9),fill=hx('FFD98A'));d.rectangle((7,8,8,8),fill=hx('FF5C8A'))
        else:d.rectangle((4,9,11,10),fill=hx('E8455E'));d.line((9,8,12,6),fill=hx('FFFFFF'))
        q=t.crop((1,0,MW-1,MH-2));im.alpha_composite(q,(1,0));d=ImageDraw.Draw(im);d.rectangle((1,1,MW-2,7),fill=hx('FFFDF7')) if False else None
    else:
        su=art(SU[s],{'#':SCOL[s]});im.alpha_composite(su,(MW//2-4,11))
        if r==1:d=ImageDraw.Draw(im);[d.point(q,fill=hx('FFFFFF')) for q in((6,13),(8,13),(7,14),(6,15),(7,15),(8,15))] if False else None
    return im
