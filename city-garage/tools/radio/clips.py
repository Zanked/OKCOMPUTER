"""Everything on the air: who says what and where, in English and Russian. Builds ogg files, radio.json and the language keys."""
import json,re,subprocess,sys,os,numpy as np,soundfile as sf
import cat
from band import Song,eq,squeeze,reverb,old,lofi,SR
from retro import comp,pad,four,swingkit,KIT,K,S,RS,HH,OH,RD,CR
from night import ep,bass,beat
G='../../src/main/resources/assets/city_garage/'
old_json=json.loads(subprocess.run(['git','-C','.','show','fcfa0350:city-garage/src/main/resources/assets/city_garage/radio/radio.json'],capture_output=True,text=True).stdout)
# станция: c — Redstone FM, r — Ember Rock, n — Moonlight FM, o — Golden Paw AM
NEW=[ # id, станции, вид, голос, название en, ru, текст en, ru
('j4','r','jingle','ember','Ember Rock','Эмбер Рок',"Ember Rock! Loud enough to wake a warden.","Эмбер Рок! Так громко, что проснётся варден."),
('j5','r','jingle','ember','Ember Rock','Эмбер Рок',"You are on Ember Rock. Turn it up. No, more. There you go.","Вы на волне Эмбер Рок. Сделайте громче. Нет, ещё. Вот так."),
('j6','n','jingle','mochi','Moonlight FM','Лунный свет ФМ',"Moonlight FM. Quiet music for late roads.","Лунный свет ФМ. Тихая музыка для поздних дорог."),
('j7','n','jingle','mochi','Moonlight FM','Лунный свет ФМ',"Moonlight FM. Drive slowly. The night is not going anywhere.","Лунный свет ФМ. Не торопитесь. Ночь никуда не денется."),
('j8','o','jingle','biscuit','Golden Paw AM','Золотая лапа АМ',"Golden Paw AM! The songs your grandpaw danced to.","Золотая лапа АМ! Песни, под которые танцевали наши дедушки-коты."),
('j9','o','jingle','biscuit','Golden Paw AM','Золотая лапа АМ',"This is Golden Paw AM, coming to you through real glass tubes. Please do not lick the tubes.","Золотая лапа АМ. Вещаем через настоящие стеклянные лампы. Пожалуйста, не лижите лампы."),
('d4','r','host','ember','Ember','Эмбер',"Ember here. My neighbour asked me to turn it down. So I moved the amp closer to the wall. He can hear it better now.","С вами Эмбер. Сосед попросил сделать потише. Я придвинула усилитель к стене. Теперь ему слышно лучше."),
('d5','r','host','ember','Ember','Эмбер',"Somebody threw drumsticks into the crowd last night. The crowd threw back a drummer.","Вчера со сцены бросили в зал барабанные палочки. Зал бросил обратно барабанщика."),
('d6','r','host','ember','Ember','Эмбер',"People ask how I hit the high notes. Easy. Somebody steps on my tail.","Меня спрашивают, как я беру высокие ноты. Просто кто-то наступает мне на хвост."),
('d7','r','host','ember','Ember','Эмбер',"Rule one of the mosh pit: if someone falls, pick them up. Rule two: if it is a creeper, do not.","Правило слэма номер один: кто-то упал, подними. Правило номер два: если это крипер, не надо."),
('d8','n','host','mochi','Mochi','Моти',"Good evening, it's Mochi. If you are still driving, I am still here. We can be quiet together.","Добрый вечер, это Моти. Если вы ещё в пути, я всё ещё здесь. Можем помолчать вместе."),
('d9','n','host','mochi','Mochi','Моти',"A moth is sitting on my microphone. I asked it to leave. It said it was here first.","На моём микрофоне сидит мотылёк. Я попросила его улететь. Он сказал, что был тут первым."),
('d10','n','host','mochi','Mochi','Моти',"Here is a small thing to remember tonight. You did enough today. Yes, even if you only fed the cat.","Маленькое напоминание на вечер. Сегодня вы сделали достаточно. Да, даже если только покормили кота."),
('d11','n','host','mochi','Mochi','Моти',"Look up if you can. That star on the left is not a star. It is somebody's window. They are awake too.","Посмотрите вверх, если можно. Та звезда слева вовсе не звезда. Это чьё-то окно. Там тоже не спят."),
('d12','o','host','biscuit','Mr. Biscuit','Мистер Бисквит',"Good day, ladies and gentlecats. Mr. Biscuit speaking. I am wearing a bow tie. You will have to trust me on that.","Добрый день, дамы и господа коты. У микрофона мистер Бисквит. На мне бабочка. Придётся поверить на слово."),
('d13','o','host','biscuit','Mr. Biscuit','Мистер Бисквит',"In my day a car had four wheels, two seats and one opinion: loud. We loved it dearly.","В мои годы у машины было четыре колеса, два сиденья и одно мнение: громкое. Мы её обожали."),
('d14','o','host','biscuit','Mr. Biscuit','Мистер Бисквит',"A young listener asks what a record is. Picture a pancake that sings. Do not put syrup on it. I have tried.","Юный слушатель спрашивает, что такое пластинка. Представьте блин, который поёт. Сиропом не поливайте. Я пробовал."),
('d15','o','host','biscuit','Mr. Biscuit','Мистер Бисквит',"The next number is for everyone who hums at red lights. We see you. Carry on.","Следующая песня для всех, кто напевает на красный свет. Мы вас видим. Продолжайте."),
('a14','rc','ad','ember','Louder Amps','Усилители «Громче»',"Is your amp too quiet? Louder Amps! Ten on the dial, eleven in your heart, twelve at the neighbours.","Усилитель слишком тихий? Усилители Громче! Десять на ручке, одиннадцать в душе, двенадцать у соседей."),
('a15','r','ad','kitten','Spare Strings','Запасные струны',"Broke a string? Broke two? Broke the guitar? Spare Strings! We also sell guitars. We know you.","Порвали струну? Порвали две? Сломали гитару? Запасные струны! Гитары тоже есть. Мы вас знаем."),
('a16','rc','ad','aunt','Band Wanted','Ищем группу',"Wanted: a drummer who comes on time. Also wanted: a bass player. People keep forgetting to ask for one.","Нужен барабанщик, который приходит вовремя. Ещё нужен басист. О нём все забывают."),
('a17','n','ad','mochi','Hot Cocoa Stand','Киоск с какао',"The cocoa stand by the bridge is open all night. One cup for you. One for the person who cannot sleep either.","Киоск с какао у моста открыт всю ночь. Одна кружка вам. Одна тому, кому тоже не спится."),
('a18','n','ad','aunt','Night Lamps','Ночники',"Night Lamps. A small warm light for a large dark room. Monsters not included. Monsters not invited.","Ночники. Маленький тёплый свет для большой тёмной комнаты. Монстры не входят в набор. Монстров не звали."),
('a19','o','ad','biscuit','Sparkle Soda','Газировка «Искорка»',"Sparkle Soda! Six bubbles more than last year! Sparkle Soda. Our scientist counted every bubble. He is resting now.","Газировка Искорка! На шесть пузырьков больше, чем в прошлом году! Наш учёный пересчитал каждый. Сейчас он отдыхает."),
('a20','o','ad','aunt','The Electric Toaster','Электрический тостер',"The future is here, and it is golden brown! The Electric Toaster! Bread goes in, toast jumps out, the whole family claps!","Будущее наступило, и оно с золотистой корочкой! Электрический тостер! Хлеб внутрь, тост наружу, вся семья хлопает!"),
('a21','o','ad','biscuit','Whisker Wax','Воск для усов',"Gentlemen! Do your whiskers droop? Whisker Wax! One dab, and you point proudly at both walls.","Господа! Ваши усы повисли? Воск для усов! Одно касание, и вы гордо указываете на обе стены."),
('a22','o','ad','aunt','Drive-In Diner','Закусочная на колёсах',"The Drive-In Diner! We bring the milkshake right to your window. Kindly open the window first. Kindly.","Закусочная на колёсах! Принесём молочный коктейль прямо к окошку машины. Только сначала откройте окно. Очень просим."),
('a23','o','ad','kitten','The Moon Trip Contest','Конкурс «Полёт на Луну»',"Collect ten soda caps and win a trip to the Moon! The rocket is almost ready. It has been almost ready for some time.","Соберите десять крышек от газировки и выиграйте полёт на Луну! Ракета почти готова. Уже довольно давно почти готова."),
]
VOICE={'d1':'whiskers','d2':'whiskers','d3':'whiskers','j1':'whiskers','j2':'whiskers','j3':'whiskers','a1':'ember','a2':'aunt','a3':'kitten','a4':'biscuit','a5':'aunt','a6':'kitten','a7':'mochi','a8':'whiskers','a9':'aunt','a10':'biscuit','a11':'ember','a12':'kitten','a13':'biscuit',**{f'n{i}':('aunt' if i%2 else 'whiskers') for i in range(1,9)},'t1':'kitten','t2':'kitten','w_clear':'aunt','w_rain':'aunt','w_thunder':'aunt','w_night':'mochi'}
ST={'a1':'cr','a3':'cr','a6':'cr','a7':'cn','a8':'cn','a10':'cn','a11':'cr','w_night':'cn'}
TR=[ # id, станция, файл, en, ru, исполнитель
('r1','r','yard','Backyard Rock','Дворовый рок','Soundgarden'),('r2','r','clay','Plasticine','Пластилин','Soundgarden'),('r3','r','seconds','Forty Seconds','Сорок секунд','Soundgarden'),('r4','r','curfew','Past Curfew','После отбоя','Soundgarden'),
('r5','r','circuit','Short Circuit','Короткое замыкание','Soundgarden'),('r6','r','skate','Skate to the Corner Shop','На скейте в магазин','Soundgarden'),('r7','r','neighbour','Upstairs Neighbour','Сосед сверху','Soundgarden'),
('l1','n','window','Window Seat','Место у окна','Paper Lanterns'),('l2','n','train','Last Train Lights','Огни последнего поезда','Paper Lanterns'),('l3','n','rain','Rain Check','Переждать дождь','Slow Kettle'),('l4','n','milk','Warm Milk','Тёплое молоко','Slow Kettle'),('l5','n','signals','Sleeping Signals','Спящие светофоры','Paper Lanterns'),
('l6','n','evening','Warm Evening','Тёплый вечер','Soundgarden'),('l7','n','snow','Snow Till Morning','Снег до утра','Soundgarden'),
('o1','o','two_tone','Two-Tone Shoes','Двухцветные ботинки','The Fireside Orchestra'),('o2','o','moon','Moon over Main Street','Луна над главной улицей','The Fireside Orchestra'),('o3','o','hop','Jukebox Hop','Танцы у автомата','Red Hank and the Wheels'),('o4','o','milkshake','Milkshake for Two','Коктейль на двоих','The Velvet Paws'),
('o5','o','boogie','Chrome Bumper Boogie','Буги хромированного бампера','Fingers Malone'),('o6','o','mambo','Mambo at the Metro','Мамбо в метро','Tito Marble'),('o7','o','fog','Harbor Fog','Туман в гавани','The Midnight Four'),('o8','o','rocket','Radio Rocket','Радиоракета','Red Hank and the Wheels')]
NAME={'c':('Redstone FM','Редстоун ФМ'),'r':('Ember Rock','Эмбер Рок'),'n':('Moonlight FM','Лунный свет ФМ'),'o':('Golden Paw AM','Золотая лапа АМ')}
# ---------------------------------------------------------------- подложки под голос
def bed(kind):
    f=f'out/bed_{kind}.wav'
    if os.path.exists(f): return sf.read(f)[0]
    plain=lambda x: eq(reverb(x/np.abs(x).max(),.12,.6),60,9000,1)
    if kind=='city':
        s=Song(104,.54,seed=41); s.inst('bs',33,84); s.inst('dr',0,50,drum=True); s.inst('ep',4,74); s.inst('pd',89,26); c=s.chords('Fmaj9 | Em7 | Dm9 | C69 | Fmaj9 | Em7 | Dm9 | G13'); ep(s,c); bass(s,c); beat(s,8,0,0); p=plain
    elif kind=='news':
        s=Song(122,0,seed=42); s.inst('pz',45,80); s.inst('mr',12,60); s.inst('bs',32,70); s.inst('dr',0,26,drum=True); c=s.chords('Dm7 | Bbmaj7 | Gm7 | A7 | Dm7 | Bbmaj7 | Gm7 | A7')
        for b,d,r,q,_ in c:
            v=s.voic((b,d,r,q,''),62)
            for k in range(8): s.n('pz',b+k*.5,.3,v[[0,2,1,3,0,2,3,1][k]%len(v)],84 if k%2==0 else 66)
            for k in(0,1.5,3): s.n('mr',b+k,.3,v[-1]+12,70)
            s.n('bs',b,.8,33+((r-33)%12),84); s.n('bs',b+2,.8,33+((r-33)%12),74)
            for k in range(4): s.n('dr',b+k+.5,.1,42,70)
        p=plain
    elif kind=='ad':
        s=Song(132,.60,seed=43); s.inst('uk',24,80); s.inst('bs',32,80); s.inst('wh',78,34); s.inst('dr',0,40,drum=True); s.inst('gl',9,26); c=s.chords('G6 | Em7 | Am7 | D7 | G6 | Em7 | Am7 | D7')
        for b,d,r,q,_ in c:
            v=s.voic((b,d,r,q,''),62)
            for k in(0,1,1.5,2,3,3.5): [s.n('uk',b+k+.012*i,.3,p_,86 if k%1==0 else 66,hum=.002) for i,p_ in enumerate(v)]
            s.n('bs',b,.8,31+((r-31)%12),88); s.n('bs',b+2,.8,31+((r-31)%12)+7,78); s.n('dr',b,.2,K,80); s.n('dr',b+2,.2,K,70); s.n('dr',b+1,.2,39,70); s.n('dr',b+3,.2,39,74)
        s.mel('wh','g5.2 b5.1 d6.1 e6.2 d6.2 | b5.3 g5.1 e5.4 | a5.2 c6.1 e6.1 d6.2 c6.2 | a5.2 f#5.2 d5.4 | g5.2 b5.1 d6.1 g6.2 e6.2 | d6.3 b5.1 g5.4 | c6.2 b5.1 a5.1 f#5.2 a5.2 | d6.4 r.4',0,70); p=plain
    elif kind=='calm':
        s=Song(84,.5,seed=44); s.inst('vb',11,70); s.inst('ep',4,70); s.inst('bs',32,64); c=s.chords('Cmaj9 | Am9 | Fmaj9 | G13 | Cmaj9 | Am9 | Fmaj9 | G13'); ep(s,c,58); bass(s,c,70)
        for b,d,r,q,_ in c:
            v=s.voic((b,d,r,q,''),67); [s.n('vb',b+k*.5,.9,v[[0,1,2,3,2,1][k]%len(v)],60) for k in range(6)]
        p=plain
    elif kind=='night':
        s=Song(66,.5,seed=45); s.inst('ep',4,80); s.inst('pd',89,50); c=s.chords('Dm9 | Bbmaj9 | Fmaj9 | C69 | Dm9 | Bbmaj9'); ep(s,c,54,sec=False); pad(s,'pd',c,50,56); p=lofi
    elif kind=='retro':
        s=Song(150,.63,seed=46); s.inst('bs',32,84); s.inst('dr',KIT,50,drum=True); s.inst('gt',26,50); s.inst('cl',71,40); c=s.chords('F6 D7 | Gm7 C7 | F6 D7 | Gm7 C7 | F7 | Bb6 Bbm6 | F6 D7 | Gm7 C7'); s.walk('bs',c); four(s,'gt',c); swingkit(s,8,0,74)
        s.mel('cl','r.2 a5.1 c6.1 a5.2 f5.2 | g5.2 bb5.2 e5.4 | r.2 a5.1 c6.1 d6.2 c6.2 | bb5.1 a5.1 g5.1 e5.1 f5.4 | r.2 c6.1 a5.1 eb6.2 c6.2 | d6.3 bb5.1 db6.4 | c6.2 a5.2 f5.2 a5.2 | g5.2 e5.2 f5.4',0,66); p=lambda x:x/np.abs(x).max()
    elif kind=='rock':
        import rock; z=rock.mix('yard'); a=int(8.6*SR); x=z[a:a+int(15*SR)]; sf.write(f,x,SR); return x
    s.render(f[:-4],p,tail=1.2); return sf.read(f)[0]
def chime(st):
    """Позывной: коты поют четыре ноты поверх аккорда."""
    notes={'c':(67,72,76,79),'r':(64,67,69,76),'n':(72,71,67,64),'o':(65,69,72,77)}[st]; step={'c':.22,'r':.17,'n':.42,'o':.26}[st]; host={'c':'whiskers','r':'ember','n':'mochi','o':'biscuit'}[st]
    v=cat.song([(i*step,step*1.35 if i<3 else .9,m) for i,m in enumerate(notes)],host,7); s=Song(60/step/1.0,0,seed=9); s.inst('a',{'c':11,'r':29,'n':4,'o':9}[st],80); s.inst('b',{'c':4,'r':30,'n':89,'o':61}[st],46)
    for i,m in enumerate(notes): s.n('a',i,1.4 if i<3 else 4,m-(12 if st=='r' else 0),92)
    r={'c':('C69'),'r':'E7','n':'Cmaj9','o':'F6'}[st]; pad(s,'b',s.chords(r,3),70,52 if st!='r' else 45); s.render('/tmp/chime',lambda x:eq(reverb(x/np.abs(x).max(),.2,.9),70,8000,1),tail=1.0); x,_=sf.read('/tmp/chime.wav')
    n=max(len(x),len(v)); o=np.zeros(n); o[:len(x)]+=x*.55; o[:len(v)]+=v*.8; return o
LU=-17.0
def loud(x):
    sf.write('/tmp/lu.wav',x,SR); r=subprocess.run(['ffmpeg','-nostats','-i','/tmp/lu.wav','-af','ebur128','-f','null','-'],capture_output=True,text=True).stderr; return float(re.findall(r'I:\s+(-?[\d.]+) LUFS',r)[-1])
def level(x,target=LU):
    x=x*10**((target-loud(x))/20); k=.80; a=np.abs(x); return np.where(a>k,np.sign(x)*(k+(.97-k)*np.tanh((a-k)/(.97-k))),x)      # мягкий потолок
def save(i,x,q,sr=32000):
    p=G+f'radio/{i}.ogg'; subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-map_metadata','-1','-ar',str(sr),'-c:a','libvorbis','-q:a',str(q),p],input=x.astype(np.float32).tobytes(),check=True); return int(len(x)/SR*1000),os.path.getsize(p)
def clip(i,st,kind,host,text,seed):
    """Голос поверх музыки: вступление, музыка отходит назад, в конце возвращается."""
    v,e,r=cat.speak(text,host,seed); pre=0.0; parts=[]
    bd=bed({'news':'news','traffic':'news','weather':'calm'}.get(kind) or {'c':'city' if kind!='ad' else 'ad','r':'rock','n':'night','o':'retro'}[st[0]])
    lead=.75 if kind!='host' else .45; tail=.9; n=int((lead+tail)*SR)+len(v); o=np.zeros(n); rng=np.random.default_rng(seed)
    a=int(rng.choice([0,0,1])*0); b=np.resize(bd,n+a)[a:].copy(); b/=np.sqrt((b**2).mean())+1e-9; vs=v/np.sqrt((v[np.abs(v)>.02]**2).mean())
    t=np.arange(n)/SR; d=cat.smooth((t-(lead-.35))/.4)*cat.smooth(((n/SR-tail+.35)-t)/.4); low={'host':.10,'news':.13,'traffic':.13,'weather':.13}.get(kind,.15); hi=.42
    if kind=='host' and st=='n': low,hi=.12,.30
    o+=b*(hi*(1-d)+low*d); k=int(lead*SR); o[k:k+len(vs)]+=vs*.62
    o*=cat.smooth(t/.12)*cat.smooth((n/SR-t)/.5)
    if kind=='jingle':
        c=chime(st[0]); c=c/np.sqrt((c**2).mean())*.42; j=int(.35*SR); z=np.zeros(len(o)-j+len(c)); z[:len(o)]+=o; z[len(o)-j:]+=c; o=z
    if st[0]=='o': o=old(o*.9)
    return o,e,r
def main():
    en=json.load(open(G+'lang/en_us.json')); ru=json.load(open(G+'lang/ru_ru.json')); out=[]; tot=0
    allc=[(o['id'],ST.get(o['id'],'c'),o['kind'],VOICE[o['id']],en['radio.city_garage.'+o['id']],ru['radio.city_garage.'+o['id']],en['radio.city_garage.'+o['id']+'.text'],ru['radio.city_garage.'+o['id']+'.text']) for o in old_json if o['kind']!='music']+NEW
    only=set(sys.argv[1:])
    LE={};LR={}; cj=json.load(open('clips.cache.json')) if os.path.exists('clips.cache.json') else {}
    for i,st,kind,host,te,tr,xe,xr in allc:
        if i not in cj or i in only or 'all' in only:
            z,e,r=clip(i,st,kind,host,xe,sum(map(ord,i))*7+len(xe)); ms,sz=save(i,level(z),0,32000 if st[0]!='o' else 22050); cj[i]=dict(ms=ms,e=e,r=r); print(i,host,ms,sz); json.dump(cj,open('clips.cache.json','w'),ensure_ascii=False)
        out.append(dict(id=i,on=st,kind=kind,title=te,ms=cj[i]['ms'])); k='radio.city_garage.'+i; LE[k],LR[k]=te,tr; LE[k+'.text'],LR[k+'.text']=xe,xr; LE[k+'.cat'],LR[k+'.cat']=cj[i]['e'],cj[i]['r']
    for o in old_json:
        if o['kind']=='music': k='radio.city_garage.'+o['id']; out.append(dict(id=o['id'],on='c',kind='music',title=o['title'],artist='Redstone FM',ms=o['ms'])); LE[k],LR[k]=en[k],ru[k]
    for i,st,f,te,tr,art in TR:
        if i not in cj or i in only or 'tracks' in only:
            z,_=sf.read(f'out/{f}.wav'); ms,sz=save(i,level(z),{'r':1,'n':0,'o':0}[st],32000 if st!='o' else 22050); cj[i]=dict(ms=ms); print(i,f,ms,sz)
        out.append(dict(id=i,on=st,kind='music',title=te,artist=art,ms=cj[i]['ms'])); k='radio.city_garage.'+i; LE[k],LR[k]=te,tr
    json.dump(cj,open('clips.cache.json','w'),ensure_ascii=False)
    for a,(x,y) in NAME.items(): LE['radio.city_garage.station.'+a],LR['radio.city_garage.station.'+a]=x,y
    open(G+'radio/radio.json','w').write('[\n'+',\n'.join(' '+json.dumps(x) for x in out)+'\n]\n')
    for L,add in((en,LE),(ru,LR)):
        keep={k:v for k,v in L.items() if not k.startswith('radio.city_garage.') or '.kind.' in k or '.genre.' in k}; keep.update(add); f=G+'lang/'+('en_us' if L is en else 'ru_ru')+'.json'
        open(f,'w',encoding='utf8').write('{\n'+',\n'.join('  %s: %s'%(json.dumps(k),json.dumps(v,ensure_ascii=False)) for k,v in keep.items())+'\n}\n')
    assert not re.search('[А-Яа-я]',open(G+'lang/en_us.json').read()+open(G+'radio/radio.json').read())
if __name__=='__main__': main()
