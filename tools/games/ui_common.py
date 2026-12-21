"""Картинки интерфейса, общие для всех игр: значки, частицы, звёзды итогов, лапки-курсоры."""
from uikit import *
from paw import paw_sprite
S={}
S['WHITE']=Image.new('RGBA',(4,4),(255,255,255,255))
# ---------------------------------------------------------------- мелочи интерфейса
HRT=['.##.##.','#######','#######','.#####.','..###..','...#...']
S['HEART']=art(['.oo.##.','oww####','ow#####','.#####.','..###..','...#...'],{'#':'FF566E','o':'FF7F92','w':'FFC2CC'});S['HEART_OFF']=art(HRT,{'#':'6A5790'})
S['HEART_L']=art(['.##....','###....','####...','.##....','..##...','...#...'],{'#':'FF566E'});S['HEART_R']=art(['....##.','...####','....###','...###.','....#..','.......'],{'#':'FF566E'})
C0={'#':'8A5A12','y':'FFC93C','w':'FFF1B0','d':'D99A1E'}
S['COIN_0']=art(['..####..','.#yyyy#.','#yywwyy#','#ywwyyd#','#ywyyyd#','#yyyydd#','#yyyddy#','.#yddy#.','..####..'],C0);S['COIN_1']=art(['..###...','.#yyy#..','#yywyy#.','#ywyyd#.','#ywyyd#.','#yyydd#.','#yyddy#.','.#ydy#..','..###...'],C0)
S['COIN_2']=art(['...##...','..#yd#..','..#wd#..','..#wd#..','..#yd#..','..#yd#..','..#yd#..','..#yd#..','...##...'],C0);S['COIN_3']=S['COIN_1'].transpose(Image.FLIP_LEFT_RIGHT)
S['CAKE16']=Image.open(f'{REPO}src/main/resources/assets/retrotech/textures/gui/os/emoji.png').convert('RGBA').crop((94%16*16,94//16*16,94%16*16+16,94//16*16+16))
S['TICK']=art(['......#','.....##','#...##.','##.##..','.###...','..#....'],{'#':'3FA85A'});S['CROSS']=art(['#...#','##.##','.###.','##.##','#...#'],{'#':'E8455E'})
S['LOCK']=outline(art(['..###..','.#...#.','.#...#.','#######','###o###','###o###','#######'],{'#':'8A7AA8','o':'3A2A5C'}))
S['CLOCK']=art(['.#####.','#wwkww#','#wwkww#','#wwkkk#','#wwwww#','#wwwww#','.#####.'],{'#':'3A2A5C','w':'FFFFFF','k':'E8455E'})
S['CLOCK_L']=art(['..###..','.#www#.','#wwdww#','#wwddw#','#wwwww#','.#www#.','..###..'],{'#':'FFD23F','w':'FFFFFF','d':'4A3A70'})
S['NOTE']=art(['...###','...#.#','...#.#','...#..','.###..','####..','.##...'],{'#':'FFFFFF'});S['NOTE_OFF']=art(['...##r','...#r#','...r.#','..r#..','.r##..','r###..','.##...'],{'#':'B9A9CC','r':'FF566E'})
S['BELL']=art(['...#...','..###..','.#####.','.#####.','.#####.','#######','...#...'],{'#':'FFFFFF'});S['BELL_OFF']=art(['...#..r','..###r.','.###r#.','.##r##.','.#r###.','#r#####','r..#...'],{'#':'B9A9CC','r':'FF566E'})
S['PAUSE']=art(['##.##','##.##','##.##','##.##','##.##','##.##'],{'#':'FFFFFF'})
S['ARROW']=outline(art(['...yyyy...','...yyyy...','...yyyy...','...yyyy...','yyyyyyyyyy','.yyyyyyyy.','..dyyyyd..','...dyyd...','....dd....'],{'y':'FFD23F','d':'E0A01E'}))
S['PLAY']=art(['##....','####..','######','######','####..','##....'],{'#':'FFFFFF'})
S['ANGER']=art(['..#..#..','..#..#..','###..###','........','........','###..###','..#..#..','..#..#..'],{'#':'E8455E'});S['SWEAT']=art(['..#..','..#..','.#w#.','#ww##','#w###','.###.'],{'#':'6FC3F2','w':'D8F2FF'})
S['PAWMARK']=art(['..##..##..','..##..##..','##..##..##','##.####.##','..######..','.########.','.########.','..##..##..'],{'#':'FFFFFF'})
S['CROWN']=art(['#...#...#','##.###.##','#########','#r##b##r#','#########'],{'#':'FFC93C','r':'E8455E','b':'5AA6EE'})
# ---- частицы
S['P_PLUS']=art(['..#..','..#..','#####','..#..','..#..'],{'#':'FFFFFF'});S['P_DOT']=art(['.#.','###','.#.'],{'#':'FFFFFF'})
S['P_STAR']=art(['...#...','...#...','.#####.','..###..','..###..','.##.##.','.#...#.'],{'#':'FFFFFF'});S['P_HEART']=art(HRT,{'#':'FFFFFF'})
S['P_SPARK']=art(['....#....','....#....','...###...','..#####..','#########','..#####..','...###...','....#....','....#....'],{'#':'FFFFFF'})
def pf(n,holes=False):
    p=Px(16,16);r=random.Random(3);q=[(8,8,n)]+[(8+n*.75*math.cos(a),8+n*.75*math.sin(a),n*.62) for a in(.2,1.4,2.7,3.9,5.1)]
    for y in range(16):
        for x in range(16):
            d=min(math.hypot(x+.5-a,y+.5-b)-c for a,b,c in q)
            if d<=0:p.p(x,y,'FFFFFF' if y<8+n*.5 else 'E9E0F2')
    if holes:
        for a,b,c in((8,8,n*.75),(4,10,2.2),(12,6,2)):
            for y in range(16):
                for x in range(16):
                    if math.hypot(x+.5-a,y+.5-b)<c:p.im.putpixel((x,y),(0,0,0,0))
    return p.im
S['PUFF_0']=pf(2.6);S['PUFF_1']=pf(3.8);S['PUFF_2']=pf(4.4);S['PUFF_3']=pf(4.6,True)
def steam(fl):
    p=Px(8,14);ys=[3,4,5,5,4,3,2,2,3,4,5,5,4,3];al=[.25,.4,.55,.7,.85,1,1,1,1,.9,.8,.6,.45,.3]
    for y in range(14):x=ys[y] if fl>0 else 6-ys[y];p.r(x,y,2,1,(255,255,255,int(255*al[y])))
    return p.im
S['STEAM_0']=steam(1);S['STEAM_1']=steam(-1)
gl=Image.new('RGBA',(32,20),(0,0,0,0))                                    # мягкое пятно света (свечение экранов)
for y in range(20):
    for x in range(32):d=max(0,1-math.hypot((x-15.5)/16,(y-9.5)/10));gl.putpixel((x,y),(255,255,255,int(255*d**1.6)))
S['GLOW']=gl
# ---- звёзды итогов, лапки-курсоры
def starpic(c,sz=34,emi=0):
    def f(q):
        pts=[((.5 if i%2==0 else .235)*math.sin(-i*math.pi/5),(.5 if i%2==0 else .235)*math.cos(-i*math.pi/5)) for i in range(10)];q.prism(pts,-.1,.1,flat(rgb(c)*.72),flat(c),flat(c),M=rx(-math.pi/2)@ry(0),o=(0,.42,0))
        q.prism([(a*.62,b*.62) for a,b in pts],.1,.13,flat(rgb(c)*.9),flat(np.minimum(255,rgb(c)*1.12+14)),None,M=rx(-math.pi/2),o=(0,.42,0))
    return icon(f,sz,1.02,.42,pitch=-.16,yaw=.0)
S['STAR_ON']=crop(starpic('FFD23F'));S['STAR_OFF']=crop(starpic('8A78B4'))
PAW={}
for c in('cream','grey'):
    im,t=paw_sprite(c,cuff=4.0,span=5.5);S['PAW_'+c.upper()]=im;PAW[c]=(int(round(t[0])),int(round(t[1])))
