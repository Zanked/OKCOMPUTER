"""Собрать картинки «Пазлов» в мод: assets/retrotech/jigsaw/<имя>.png (264x176, палитра) и список pics.txt.
Кадры: python3 scenes.py; ../games/preview/run.sh race.Puzzles /tmp/jp 0:402:0:-0.02:60:1.5:0 1:120:0:-0.02:62:1.5:3 2:60:0:-0.02:62:1.5:1 3:120:0:-0.02:62:1.5:2 4:60:0:-0.02:62:1.5:4 5:90:0:-0.02:64:1.5:5;
… tower.Puzzles /tmp/jp; … pinball.Puzzles /tmp/jp"""
import os
from PIL import Image
R=os.path.dirname(os.path.abspath(__file__))+'/../../src/main/resources/assets/retrotech/jigsaw/';os.makedirs(R,exist_ok=True)
S='/tmp/jp2/';J='/tmp/jp/'
A=[('town','Город котиков','Cat Town',[('city',J+'tower_0_4','Крыши','Rooftops',(200,112)),('towers',J+'tower_1_4','Котобашни','Cat Towers',(216,84)),('moonlit',J+'tower_2_6','Луна-кошка','Cat Moon',0),('street',S+'street','Флажки','Flag Street',0),('village',S+'village','Кошкин двор','Village',0),('balloons',S+'balloons','Котошары','Cat Balloons',0)]),
 ('sweet','Сладкий стол','Sweet Table',[('picnic',S+'picnic','Пикник','Picnic',0),('showcase',S+'showcase','Витрина','Showcase',0),('granny',S+'granny','У бабушки',"At Granny's",0),('factory',S+'factory','Фабрика','Cake Factory',0),('cafe',S+'cafe','Кафе','Evening Cafe',0),('bakery',S+'bakery','Шоколад','Chocolate',0)]),
 ('race','Кото-ралли','Cat Rally',[('start',J+'race_2','Побережье','Seaside',0),('table',J+'race_3','На столе','Tabletop',0),('ice',J+'race_4','Ледник','Icy Turn',0),('night',J+'race_5','Ночь','Night Race',0),('mine',J+'race_6','Старая шахта','Old Mine',0),('orbitrace',J+'race_7','Орбита','Orbit',0)]),
 ('space','Космос и неон','Space and Neon',[('moon',S+'moon','На Луне','On the Moon',0),('starway',S+'starway','Звёзды','Star Road',0),('orbit',S+'orbit','Станция','Station',0),('neon',S+'neon','Неон-сити','Neon City',0),('club',S+'club','Неон-клуб','Neon Club',0),('vending',S+'vending','Автоматы','Vending',0)]),
 ('nature','Море и снег','Sea and Snow',[('beach',S+'beach','Пляж','Beach',0),('reef',S+'reef','Сокровище','Treasure',0),('seaway',S+'seaway','Под водой','Undersea',0),('winter',S+'winter','Новый год','New Year',0),('rink',S+'rink','Каток','Ice Rink',0),('garden',S+'garden','Сад','Garden',0)]),
 ('games','Игровая','Game Room',[('desk',S+'desk','Старые компы','Old PCs',0),('discs',S+'discs','Диски','Disc Shelf',0),('podium',S+'podium','Победа!','Victory!',0),('pinball',J+'pin_0_1','Мурбол','Purrball',0),('pinspace',J+'pin_1_0','Звездопад','Starfall',0),('pinlava',J+'pin_2_1','Лава','Lava Table',0)])]
L=[];tot=0;W=Image.new('RGB',(6*268,6*180))
for f in os.listdir(R):os.remove(R+f)
for j,(aid,ru,en,P) in enumerate(A):
    L.append(f'#{aid}|{ru}|{en}')
    for i,(n,src,r,e,c) in enumerate(P):
        x,y=c or (108,72);im=Image.open(src+'.png').convert('RGB').crop((x,y,x+264,y+176));q=im.quantize(224,method=Image.Quantize.MEDIANCUT,dither=Image.Dither.NONE);q.save(R+n+'.png',optimize=True);tot+=os.path.getsize(R+n+'.png');L.append(f'{n}|{r}|{e}');W.paste(q.convert('RGB'),(i*268,j*180))
        px=im.load();assert all(px[a,b]!=(255,0,255) for a in(0,263) for b in range(176)),n
open(R+'pics.txt','w',encoding='utf8').write('\n'.join(L)+'\n');W.save('/tmp/en/allp.png');print(len(L)-len(A),'картинок',tot//1024,'КБ')
