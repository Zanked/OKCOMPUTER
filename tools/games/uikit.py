"""Общие инструменты для картинок интерфейса: рисунки из строк, контур, шрифты, упаковка в один атлас."""
from kit import *
INK='3A2A5C'
def art(rows,pal):
    im=Image.new('RGBA',(max(map(len,rows)),len(rows)),(0,0,0,0))
    for j,r in enumerate(rows):
        for i,ch in enumerate(r):
            if ch in pal:im.putpixel((i,j),Px.c(pal[ch]))
    return im
def outline(im,c=INK,pad=1):
    b=Image.new('RGBA',(im.width+2*pad,im.height+2*pad),(0,0,0,0));b.paste(im,(pad,pad));a=np.asarray(b).copy();al=a[...,3]>0;p=np.pad(al,1);n=p[:-2,1:-1]|p[2:,1:-1]|p[1:-1,:-2]|p[1:-1,2:];a[n&~al]=[int(v) for v in rgb(c)]+[255];return Image.fromarray(a,'RGBA')
def crop(im):return im.crop(im.getbbox())
def same(ims):
    bb=[i.getbbox() for i in ims];b=(min(q[0] for q in bb),min(q[1] for q in bb),max(q[2] for q in bb),max(q[3] for q in bb));return [i.crop(b) for i in ims]
def pack(items,w,h):
    im=Image.new('RGBA',(w,h),(0,0,0,0));sky=[0]*w;pos={}
    for n,i in sorted(items.items(),key=lambda q:(-q[1].height,-q[1].width,q[0])):
        iw,ih=i.width+1,i.height+1;best=None;x=0
        while x+iw<=w:
            m=max(sky[x:x+iw])
            if best is None or m<best[0]:best=(m,x)
            x+=1
        y,x=best
        if y+ih>h:raise SystemExit(f'атлас интерфейса {w}x{h} мал: {n}')
        for q in range(x,x+iw):sky[q]=y+ih
        im.paste(i,(x,y));pos[n]=(x,y,i.width,i.height)
    return im,pos,max(sky)
# ---------------------------------------------------------------- шрифты: у заглавных Й и Ё точки — над строкой
CHARS=[chr(c) for c in range(33,127)]+[chr(c) for c in range(0x410,0x450)]+list('Ёё«»—…№×')
def glyph(ch,f):
    if f=='p8' and ch in'ЙЁ':
        m=Image.new('L',(8,10),0);m.paste(tmask('И' if ch=='Й' else 'Е','p8').crop((0,0,8,8)),(0,2))
        for x in((1,2,4,5) if ch=='Ё' else (2,3,4)):m.putpixel((x,0),255)
        if ch=='Й':m.putpixel((1,0),0)
        return m,8
    m=tmask(ch,f);o=Image.new('L',(8 if f=='p8' else m.width,10),0);o.paste(m.crop((0,0,o.width,9 if f=='t5' else 8)),(0,1 if f=='t5' else 2));return o,(8 if f=='p8' else m.width+1)
G={}
for f in('p8','t5'):
    for ch in CHARS:
        m,adv=glyph(ch,f);im=Image.new('RGBA',m.size,(255,255,255,0));im.putalpha(m);G[f,ch]=(im,adv)
