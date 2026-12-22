"""Собирает картинки интерфейса всех игр в один атлас ui.png и пишет координаты в Art.java — чтобы интерфейс рисовался одним
вызовом. usage: python3 tools/games/gen_ui.py"""
import importlib,pickle,time
from uikit import *
OUT=REPO+'src/games/resources/assets/retrotech_games/textures/ui.png';JAVA=REPO+'src/games/java/com/retrotech/games/engine/Art.java';W0=1024
def load(m):
    """картинки одного набора; пока его исходники не менялись — готовые из временной папки"""
    src=''.join(open(HERE+f+'.py',encoding='utf-8').read() for f in(m,'uikit','kit','r3','paw')+{'ui_common':(),'ui_cakes':('cakes_scene',),'ui_lids':('lids_scene',),'ui_granny':('granny_scene',),'ui_courier':('courier_scene','courier_things'),'ui_bombers':('courier_scene','courier_things','bombers_scene','bombers_things'),'ui_race':('race_things','race_karts','race_items','bombers_things'),'ui_tower':('logo3','loafs'),'ui_pinball':('logo3','loafs')}[m])+(''.join(hashlib.md5(open(HERE+f'art/art_race_map_{i}.png','rb').read()).hexdigest() for i in range(6)) if m=='ui_race' else '')+(''.join(hashlib.md5(open(HERE+f'art/art_pinball_{i}.png','rb').read()).hexdigest() for i in range(3) if os.path.exists(HERE+f'art/art_pinball_{i}.png')) if m=='ui_pinball' else '');c=f'{tempfile.gettempdir()}/rt_ui_{m}_{hashlib.md5(src.encode()).hexdigest()[:12]}.pkl'
    if not os.path.exists(c):q=importlib.import_module(m);pickle.dump((q.S,getattr(q,'PAW',{})),open(c,'wb'))
    return pickle.load(open(c,'rb'))
t0=time.time();S={};PAW={};NOTE=[]
for m in('ui_common','ui_cakes','ui_lids','ui_granny','ui_courier','ui_bombers','ui_race','ui_tower','ui_pinball'):
    if not os.path.exists(HERE+m+'.py'):continue
    QS,QP=load(m)
    for k in QS:assert k not in S,k
    S.update(QS);PAW.update(QP);NOTE.append(f'{m} {len(QS)}')
al=dict(S)
for (f,ch),(i,a) in G.items():al[f'~{f}{ord(ch):05d}']=i
im,pos,used=pack(al,W0,1024);H0=next(h for h in(256,512,1024) if used<=h);im=im.crop((0,0,W0,H0));im.save(OUT)
j=['package com.retrotech.games.engine;','','/** Координаты картинок в textures/ui.png. Файл создаёт tools/games/gen_ui.py — руками не править. */','public final class Art {',f'    public static final int W = {W0}, H = {H0};']
groups={}
for n in S:
    b,_,k=n.rpartition('_')
    if k.isdigit():groups.setdefault(b,[]).append(n)
    else:x=pos[n];j.append(f'    public static final Spr {n} = new Spr({x[0]}, {x[1]}, {x[2]}, {x[3]});')
for b,ns in groups.items():
    ns.sort(key=lambda n:int(n.rsplit('_',1)[1]));assert [int(n.rsplit('_',1)[1]) for n in ns]==list(range(len(ns))),b
    j.append(f'    public static final Spr[] {b} = {{');row='           '
    for n in ns:
        q=f' new Spr({", ".join(map(str,pos[n]))}),'
        if len(row+q)>150:j.append(row);row='           '
        row+=q
    j+=[row,'    };']
for c,t in PAW.items():j.append(f'    /** Кончик лапы внутри картинки. */\n    public static final int PAW_{c.upper()}_X = {t[0]}, PAW_{c.upper()}_Y = {t[1]};')
esc=''.join('\\\\' if c=='\\' else '\\"' if c=='"' else c for c in CHARS);j.append(f'    public static final String CHARS = "{esc}";')
for f,nm,t in(('p8','P8','Крупный шрифт (Press Start 2P)'),('t5','T5','Мелкий шрифт (Tiny5)')):
    j.append(f'    /** {t}: на букву — u, v, ширина картинки, шаг. */');j.append(f'    public static final short[] {nm} = {{');row='           '
    for ch in CHARS:
        x=pos[f'~{f}{ord(ch):05d}'];q=f' {x[0]}, {x[1]}, {x[2]}, {G[f,ch][1]},'
        if len(row+q)>150:j.append(row);row='           '
        row+=q
    j+=[row,'    };']
j+=['','    private Art() {}','}'];open(JAVA,'w',encoding='utf-8').write('\n'.join(j)+'\n')
bg=Image.new('RGBA',im.size,(120,110,140,255));bg.alpha_composite(im);bg.save('/tmp/rt_ui.png');print('атлас интерфейса',im.size,'занято',used,os.path.getsize(OUT)//1024,'KB;',', '.join(NOTE),round(time.time()-t0,1),'с')
