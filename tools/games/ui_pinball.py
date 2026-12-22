"""Картинки «Мурбола»: логотип с шариком, режимы, шарики, справка."""
from logo3 import *
from loafs import *
S={};PAW={}
def ball(q,o,r):
    n,m=22,14;ld=V3(-.30,.72,.62);ld/=np.linalg.norm(ld);vw=V3(0,.1,1);o=V3(*o);P=lambda i,j:V3(math.cos(-math.pi/2+math.pi*j/m)*math.cos(2*math.pi*i/n),math.sin(-math.pi/2+math.pi*j/m),math.cos(-math.pi/2+math.pi*j/m)*math.sin(2*math.pi*i/n))
    for i in range(n):
        for j in range(m):
            p=[P(i,j),P(i+1,j),P(i+1,j+1),P(i,j+1)];nn=sum(p)/4;nn/=np.linalg.norm(nn);e=float(nn@vw);l=float(nn@ld);c=mix('3E4A80','A8B6E0',max(0,min(1,(e-.1)/.75)));c=mix(c,'F2F6FF',max(0,min(1,(l-.62)/.3)));c=rgb('FFFFFF') if l>.955 else c
            if .28<e<.42:c=mix(c,'FF8AC4',.45)
            q.poly([o+v*r for v in p],[(0,0)]*4,flat(np.round(c/6)*6),nn,emi=1.0,two=True)
def logo(word,hole,c=.27):
    q=stage(21);
    for x,y in letters(q,word,0,c,'8CF0FF','4E7CF2','2A2A8C',skip=hole):ball(q,(x,y+.05,.1),3.63*c)
    w=len(word)*8*c/2;chead(q,ry(.25)@rz(.10),(-w-1.15,1.0,.1),'ginger',1.55,'happy');chead(q,ry(-.25)@rz(-.10),(w+1.0,1.0,.1),'tux',1.55,'open');return finish(q)
S['PIN_LOGO_RU']=logo('МУРБОЛ','О');S['PIN_LOGO_EN']=logo('PURRBALL','_',.205)
B_=['...###....','.#######..','.#oo####..','##oo####d.','#######dd.','#######dd.','.#####dd..','.###dddd..','...ddd....'];S['BALL_ON']=art(B_,{'#':'B8C4E8','o':'FFFFFF','d':'6E7CB0'});S['BALL_OFF']=art(['...###....','.##...##..','.#.....#..','#.......#.','#.......#.','#.......#.','.#.....#..','.##...##..','...###....'],{'#':'5A4C80'})
PM=[(B_,{'#':'B8C4E8','o':'FFFFFF','d':'6E7CB0'}),(['..yyyyyy..','.ywwwwwwy.','ywwwkwwwwy','ywwwkwwwwy','ywwwkkkwwy','ywwwwwwwwy','ywwwwwwwwy','.ywwwwwwy.','..yyyyyy..'],{'y':'FFD23F','w':'FFFFFF','k':'E8455E'}),(['.##.##.','#######','#######','.#####.','..###..','...#...'],{'#':'FF566E'})]
for i,(r,p) in enumerate(PM):S[f'PMODE_{i}']=outline(art(r,p),'FFFFFF')
S['P_LEFT']=art(['...#...','..##...','.######','..##...','...#...'],{'#':'FFFFFF'});S['P_RIGHT']=S['P_LEFT'].transpose(0)
S['PH_0']=outline(art(['...oooooooo..www..','.oooodooodoowwwwww','oyyoodooodoowwwpww','oyyoodooodoowwwwww','.oooodooodoowwwpww','...oooooooo..www..'],{'o':'F5A04A','d':'D9782A','y':'FFD23F','w':'FFF1DC','p':'FFA2B8'}),INK)
S['PH_1']=outline(art(['..#.......#..','.###.....###.','.###########.','#############','##kk#####kk##','##kk#####kk##','#####www#####','.####wpw####.','..#########..','.yyyyyyyyyyy.','yyyyyyyyyyyyy','.yyyyyyyyyyy.'],{'#':'98A4BE','k':'2A1710','w':'F2F4FC','p':'E8607E','y':'FFD23F'}),INK)
S['PH_2']=outline(art(['..#.......#..','.###.....###.','.###########.','#############','##kk#####kk##','##kk#####kk##','####rrrrr####','.###rrprr###.','.###rrrrr###.','..#########..'],{'#':'F2953F','k':'2A1710','r':'4A1428','p':'FF7A9C'}),INK)
S['PH_3']=outline(art(['....wwwwww...','...w......w..','..wbbbbbbbbw.','.wbbbbyyb.bbw','.wbbyyyyyybbw','.wbbbbyybbbbw','..wbbbbbbbbw.','...wwwwwwww..','..yyyyyyyyyy.'],{'w':'DDF6FF','b':'4EA8F0','y':'FFC23A'}),INK)
# ---------------------------------------------------------------- столы: кадры самой игры, их снимает pinball.Poster
for i in range(3):
    p=f'{HERE}art/art_pinball_{i}.png';S[f'TABLE_{i}']=Image.open(p).convert('RGBA').crop((130,30,350,130)).resize((120,55),Image.LANCZOS) if os.path.exists(p) else Image.new('RGBA',(120,55),(60,60,120,255))
