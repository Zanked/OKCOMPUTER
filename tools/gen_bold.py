# жирные буквы, у которых обычная «жирность» закрашивает просветы: нарисованы шире, штрихи по 2 точки, просветы целые
from PIL import Image
import json,os,sys
G={
'ж':["","","XX.XX.XX",".XXXXXX.","..XXXX..",".XXXXXX.","XX.XX.XX"],
'ш':["","","XX.XX.XX","XX.XX.XX","XX.XX.XX","XX.XX.XX","XXXXXXXX"],
'щ':["","","XX.XX.XX.","XX.XX.XX.","XX.XX.XX.","XX.XX.XX.","XXXXXXXXX",".......XX"],
'ф':["","...XX...",".XXXXXX.","XX.XX.XX","XX.XX.XX",".XXXXXX.","...XX...","...XX..."],
'м':["","","XX...XX","XXX.XXX","XXXXXXX","XX.X.XX","XX...XX"],
'ю':["","","XX..XXX.","XX.XX.XX","XXXXX.XX","XX.XX.XX","XX..XXX."],
'ы':["","","XX....XX","XX....XX","XXXX..XX","XX.XX.XX","XXXX..XX"],
'Ж':["XX.XX.XX","XX.XX.XX",".XXXXXX.","..XXXX..",".XXXXXX.","XX.XX.XX","XX.XX.XX"],
'Ш':["XX.XX.XX"]*6+["XXXXXXXX"],
'Щ':["XX.XX.XX."]*6+["XXXXXXXXX",".......XX"],
'Ф':["...XX...",".XXXXXX.","XX.XX.XX","XX.XX.XX","XX.XX.XX",".XXXXXX.","...XX..."],
'М':["XX...XX","XXX.XXX","XXXXXXX","XX.X.XX","XX...XX","XX...XX","XX...XX"],
'Ю':["XX..XXX.","XX.XX.XX","XX.XX.XX","XXXXX.XX","XX.XX.XX","XX.XX.XX","XX..XXX."],
'Ы':["XX....XX","XX....XX","XX....XX","XXXX..XX","XX.XX.XX","XX.XX.XX","XXXX..XX"],
'm':["","","XXXXXXX.","XX.XX.XX","XX.XX.XX","XX.XX.XX","XX.XX.XX"],
'w':["","","XX.XX.XX","XX.XX.XX","XX.XX.XX","XX.XX.XX",".XXXXXXX"],
'M':["XX...XX","XXX.XXX","XXXXXXX","XX.X.XX","XX...XX","XX...XX","XX...XX"],
'W':["XX...XX","XX...XX","XX...XX","XX.X.XX","XXXXXXX","XXX.XXX","XX...XX"],
'%':["XX...XX","XX..XX.","...XX..","..XX...",".XX....","XX..XX.","X...XX."],
}
del G['%']
def make(png):
    ks=list(G);im=Image.new('RGBA',(10*len(ks),8),(0,0,0,0))
    for i,k in enumerate(ks):
        for y,r in enumerate(G[k]):
            for x,c in enumerate(r):
                if c=='X':im.putpixel((i*10+x,y),(255,255,255,255))
    os.makedirs(os.path.dirname(png),exist_ok=True);im.save(png);return ''.join(ks)
if __name__=='__main__':
    for root,ns in (('/home/claude/okcomputer/src/main/resources/assets/retrotech','retrotech'),('/home/claude/okmar/marshrut/src/main/resources/assets/marshrut','marshrut')):
        s=make(root+'/textures/font/bold.png');os.makedirs(root+'/font',exist_ok=True)
        json.dump({"providers":[{"type":"bitmap","file":ns+":font/bold.png","height":8,"ascent":7,"chars":[s]}]},open(root+'/font/bold.json','w',encoding='utf8'),ensure_ascii=False,indent=2);print(s,len(s))
