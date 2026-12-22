#!/usr/bin/env python3
"""«Котоглиш»: проверка курса и сборка ресурса.
build.py check            — только проверить
build.py write            — записать src/main/resources/assets/retrotech/english/course.txt
build.py say out.txt      — список фраз для озвучки: ключ, голос, текст
"""
import sys,os,re,glob,hashlib
H=os.path.dirname(os.path.abspath(__file__));R=os.path.abspath(H+'/../..')
OUT=R+'/src/main/resources/assets/retrotech/english/'
LV=('a1','a2','b1','b2','c1','c2')
CH=set("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 .,!?'\"-:;()—/%«»é…")|set('АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя')|{'=','+'}
def parse():
    L=[]
    for l in LV:
        U=None;lev=None
        for n,s in enumerate(open(f'{H}/course/{l}.txt',encoding='utf8').read().split('\n'),1):
            if not s:continue
            w=f'{l}:{n}'
            if s.startswith('#l '):a=s[3:].split('|');lev=dict(id=a[0],name=a[1],sub=a[2],units=[]);L.append(lev)
            elif s.startswith('#u '):a=s[3:].split('|');assert len(a)==4,w;U=dict(id=a[0],name=a[1],sub=a[2],prop=a[3],w=[],s=[],r=None,g=[],t=None,q=[]);lev['units'].append(U)
            elif s[:2]=='w ':
                for p in s[2:].split(';'):assert p.count('=')==1,(w,p);U['w'].append(tuple(p.split('=')))
            elif s[:2]=='s ':assert s.count('=')==1,(w,s);U['s'].append(tuple(s[2:].split('=')))
            elif s[:2]=='r ':U['r']=s[2:].split('|')
            elif s[:2]=='g ':
                a,b=s[2:].rsplit('=',1);m=re.search(r'\{(.*)\}',a);assert m,(w,s);o=m[1].split('/');assert len(o)==3 and len(set(o))==3,(w,o);U['g'].append((a,b,o))
            elif s[:2]=='t ':U['t']=[s[2:],[]]
            elif s[:3] in('A: ','B: '):assert s.count('=')==1,(w,s);a,b=s[3:].split('=');U['t'][1].append((s[0],a,b))
            elif s[:2]=='? ':q=s[2:].split('|');assert len(q)==4,(w,s);U['q'].append(q)
            else:raise SystemExit(f'{w}: непонятная строка {s}')
    return L
def clean(a):return re.sub(r'\{([^/}]*)/[^}]*\}',lambda m:'' if m[1]=='—' else m[1],a).replace('  ',' ').strip()
def key(t):return hashlib.sha1(t.encode()).hexdigest()[:10]
def check(L):
    bad=0;seen={};ids=set()
    def e(*a):
        nonlocal bad;bad+=1;print('!',*a)
    for l in L:
        if len(l['units'])!=16:e(l['id'],'тем',len(l['units']))
        for u in l['units']:
            i=l['id']+'/'+u['id']
            if u['id'] in ids:e(i,'повтор id')
            ids.add(u['id'])
            if len(u['s'])!=12 or len(u['g'])!=5 or len(u['q'])!=2 or not u['r'] or len(u['w'])<26:e(i,'мало',len(u['w']),len(u['s']),len(u['g']),len(u['q']))
            for a,b in u['w']:
                if a.lower() in seen:pass
                else:seen[a.lower()]=(i,b)
                if len(b)>38 or len(a)>38:e(i,'длинное слово',a,b)
            for a,b in u['s']+[(clean(a),b) for a,b,_ in u['g']]+[(a,b) for _,a,b in u['t'][1]]:
                if len(a)>72 or len(b)>78:e(i,'длинная фраза',len(a),len(b),a)
                for t in(a,b):
                    x=set(t)-CH
                    if x:e(i,'символы',x,t)
                if re.search('[А-Яа-я]',a):e(i,'русские буквы в английском',a)
            for q in u['q']:
                if len(set(q[1:]))<3:e(i,'ответы повторяются',q)
                if max(map(len,q[1:]))>40:e(i,'длинный ответ',q)
            for t in u['r']:
                if set(t)-CH:e(i,'символы',set(t)-CH,t)
    return bad
def uniq(L):
    """слово учится один раз — там, где встретилось впервые; разные значения одного слова остаются"""
    seen={}
    for l in L:
        for u in l['units']:
            k=[]
            for a,b in u['w']:
                if (a.lower(),b) in seen or a.lower() in seen:
                    continue
                seen[a.lower()]=1;k.append((a,b))
            u['w']=k
# ---------------------------------------------------------------- русская подсказка произношения из настоящей транскрипции
V={'ɑː':'а','iː':'и','uː':'у','ɔː':'о','ɜː':'ё','eɪ':'эй','aɪ':'ай','ɔɪ':'ой','əʊ':'оу','aʊ':'ау','ɪə':'иэ','iə':'иэ','eə':'эа','ʊə':'уэ','aɪə':'айэ','aʊə':'ауэ','æ':'э','a':'э','ʌ':'а','ɒ':'о','ə':'э','ɐ':'э','ɪ':'и','i':'и','ʊ':'у','u':'у','e':'э','ɛ':'э','ɛː':'эа','ɚ':'э','oː':'о','o':'о','ᵻ':'и','ɔ':'о'}
K={'tʃ':'ч','dʒ':'дж','ʃ':'ш','ʒ':'ж','θ':'th','ð':'th','ŋ':'нг','j':'й','w':'у','ɹ':'р','r':'р','h':'х','ɡ':'г','g':'г','b':'б','d':'д','f':'ф','k':'к','l':'л','m':'м','n':'н','p':'п','s':'с','t':'т','v':'в','z':'з','ɾ':'т','x':'х','ʔ':'т','n̩':'эн','l̩':'эл','əl':'эл'}
def rus(ipa):
    o=[];i=0;st=False;nv=0;ks=sorted(list(V)+list(K),key=len,reverse=True)
    for w in ipa.split(' '):
        r='';i=0;st=False;syl=0
        for k in range(len(w)):0
        while i<len(w):
            c=w[i]
            if c=='ˈ':st=True;i+=1;continue
            if c in'ˌ,.-ˑ͡‍ː':i+=1;continue
            for k in ks:
                if w.startswith(k,i):break
            else:raise SystemExit(f'звук {c!r} в {ipa}')
            i+=len(k)
            if k in V:
                v=V[k];syl+=1
                if st:v=v[0].upper()+v[1:];st=False
                r+=v
            else:r+=K[k]
        for a,b in(('йу','ю'),('йУ','Ю'),('йо','йо'),('йа','я'),('йА','Я'),('йё','йо')):r=r.replace(a,b)
        o.append(r if syl>1 else r.lower())
    return ' '.join(o)
def ipas(words):
    from phonemizer.backend import EspeakBackend
    from phonemizer.backend.espeak.wrapper import EspeakWrapper
    import espeakng_loader;EspeakWrapper.set_library(espeakng_loader.get_library_path());EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
    b=EspeakBackend('en-gb',with_stress=True,language_switch='remove-flags');return [x.strip() for x in b.phonemize(words,strip=True)]
def speech(L):
    """(ключ, голос, текст): f — слова, фразы и A в историях, m — B и часть фраз"""
    S={}
    def add(v,t):
        t=t.replace('—','-').strip();S.setdefault(v+key(t),(v,t))
    for l in L:
        for u in l['units']:
            for a,_ in u['w']:add('f',a)
            for i,(a,_) in enumerate(u['s']):add('fm'[i%2],a)
            for a,_,_ in u['g']:add('f',clean(a).lstrip('— '))
            for w,a,_ in u['t'][1]:add('f' if w=='A' else 'm',a)
    return S
if __name__=='__main__':
    L=parse();b=check(L);uniq(L);n=sum(len(u['w']) for l in L for u in l['units']);S=speech(L)
    print('тем',sum(len(l['units']) for l in L),'слов',n,'фраз',sum(len(u['s'])+len(u['g']) for l in L for u in l['units']),'реплик',sum(len(u['t'][1]) for l in L for u in l['units']),'озвучить',len(S),'символов',sum(len(t) for _,t in S.values()),'ошибок',b)
    print('мало новых слов:',[(u['id'],len(u['w'])) for l in L for u in l['units'] if len(u['w'])<20])
    c=sys.argv[1] if len(sys.argv)>1 else 'check'
    if c=='say':
        with open(sys.argv[2],'w') as f:
            for k,(v,t) in S.items():f.write(f'{k}\t{v}\t{t}\n')
    if c=='write':
        W=[a for l in L for u in l['units'] for a,_ in u['w']];P=dict(zip(W,ipas([re.sub(r'\bsb\b','somebody',w) for w in W])));os.makedirs(OUT,exist_ok=True)
        with open(OUT+'course.txt','w',encoding='utf8') as f:
            for l in L:
                f.write(f"L{l['id']}|{l['name']}|{l['sub']}\n")
                for u in l['units']:
                    f.write(f"U{u['id']}|{u['name']}|{u['sub']}|{u['prop']}\n")
                    for a,b in u['w']:f.write(f"W{a}|{b}|{rus(P[a]) if a.count(' ')<2 else ''}\n")
                    for a,b in u['s']:f.write(f"S{a}|{b}\n")
                    f.write('R'+'|'.join(u['r'])+'\n')
                    for a,b,o in u['g']:f.write(f"G{a}|{b}\n")
                    f.write('T'+u['t'][0]+'\n')
                    for w,a,b_ in u['t'][1]:f.write(f"{w}{a}|{b_}\n")
                    for q in u['q']:f.write('Q'+'|'.join(q)+'\n')
        print('записано',os.path.getsize(OUT+'course.txt'))
    sys.exit(1 if b else 0)
