#!/usr/bin/env python3
"""Записи (out/*.ogg из say.py) → assets/retrotech/english/voice/<тема>.bin. pack.py папка_с_ogg"""
import sys,os,glob,struct;sys.path.insert(0,os.path.dirname(os.path.abspath(__file__))+'/..')
import build as b
D=sys.argv[1];O=b.OUT+'voice/';os.makedirs(O,exist_ok=True)
for f in glob.glob(O+'*.bin'):os.remove(f)
def split(d):
    """страницы Ogg: первые две — заголовки, у всех записей одинаковые"""
    i=0
    for _ in range(2):n=d[i+26];i+=27+n+sum(d[i+27:i+27+n])
    return d[:i],d[i:]
C={};head=None
for f in glob.glob(D+'/*.ogg'):
    h,x=split(open(f,'rb').read());head=head or h;assert h==head,f;k=os.path.basename(f)[:-4];C.setdefault(k[1:],{})[k[0]]=x
open(O+'head.bin','wb').write(head);L=b.parse();b.uniq(L);tot=0;miss=[]
for l in L:
    for u in l['units']:
        T=[]
        T+=[('f',a) for a,_ in u['w']];T+=[('fm'[i%2],a) for i,(a,_) in enumerate(u['s'])];T+=[('f',b.clean(a).lstrip('— ')) for a,_,_ in u['g']];T+=[('f' if w=='A' else 'm',a) for w,a,_ in u['t'][1]]
        full=[b.clean(a) for a,_,_ in u['g']];seen={}
        for i,(v,t) in enumerate(T):
            c=C.get(b.key(t.replace('—','-').strip()),{});d=c.get(v) or next(iter(c.values()),None)
            if d is None:miss.append(t);continue
            seen.setdefault(b.key(t.replace('—','-').strip()),d)
        for t in full:                                              # ключ — как у игры: фраза целиком, вместе с тире диалога
            k=b.key(t.replace('—','-').strip());c=C.get(b.key(t.lstrip('— ').replace('—','-').strip()),{})
            if c:seen.setdefault(k,c.get('f') or next(iter(c.values())))
        with open(O+u['id']+'.bin','wb') as f:
            f.write(struct.pack('>h',len(seen)))
            for k,d in seen.items():f.write(bytes.fromhex(k)+struct.pack('>i',len(d))+d)
        tot+=os.path.getsize(O+u['id']+'.bin')
print('записей',len(C),'размер МБ',round(tot/1e6,1),'не хватает',len(miss),miss[:10])
