"""Тексты хоррор-аддона на двух языках."""
import json,os
A=os.path.dirname(os.path.abspath(__file__))+'/../../src/horror/resources/assets/retrotech_horror/lang/'
T='''
name|Не выключай|Don't Turn It Off
info|Без описания.|No description.
disc.hint|Подписи нет|No label
disc.signed|Подписано твоей рукой: %s|Signed in your own hand: %s
disc.note|Владелец: %s|Owner: %s
letter.disc.subject|Это твоё|This is yours
letter.disc.body|Ты забыл это у меня.\\n\\nПоставь, когда стемнеет. И не выключай, пока он не закончит.|You left this at my place.\\n\\nPut it in after dark. And don't turn it off until he is finished.
menu.enter|войти|enter
menu.enter_n|войти: ночь %s  < >|enter: night %s  < >
menu.settings|настройки|settings
menu.exit|выйти|leave
menu.exit_no|ещё нет|not yet
menu.run|запуск %s из 7|run %s of 7
menu.done|свет в окне погас|the light in the window is out
menu.sound|звук: %s%%|sound: %s%%
menu.sense|мышь: %s%%|mouse: %s%%
menu.jumps|резкие испуги: %s|sudden scares: %s
menu.yes|да|on
menu.no|нет|off
menu.haunt|жуть вне игры: %s|creepiness outside the game: %s
menu.haunt.0|никогда|never
menu.haunt.1|редко|rarely
menu.haunt.2|обычно|normal
menu.haunt.3|часто|often
menu.back|назад|back
menu.resume|продолжить|continue
menu.leave|в меню|to the menu
hint.keys|WASD идти    мышь смотреть    E трогать|WASD walk    mouse look    E use
do.light|свет|light
do.phone|ответить|answer
do.door|дверь|door
do.bed|лечь|go to bed
do.peep|посмотреть в глазок|look through the peephole
do.take|взять|take
do.open|открыть|open
do.close|закрыть|close
do.feel|нащупать|feel around
busy|Гудков нет.|No dial tone.
locked|Заперто.|Locked.
not_yet|Ещё рано.|Not yet.
r1.start|Поздно. Надо погасить свет и лечь.|It's late. Lights out, then bed.
r1.front|Заперто. Я сам запирал.|Locked. I locked it myself.
r1.h0|Свет горит на кухне и в кабинете.|The lights are on in the kitchen and the study.
r1.hall|Остался коридор. Выключатель у входа.|Just the hallway left. The switch is by the front door.
r1.h1|Выключатель справа от входной двери.|The switch is right next to the front door.
r1.h2|Спальня — последняя дверь слева.|The bedroom is the last door on the left.
r1.again|Я же выключил.|I turned that off.
r1.chair|Стул стоял не так.|The chair wasn't like that.
r2.h0|Телефон на тумбочке в коридоре.|The phone is on the little table in the hall.
r2.who|Кто звонит в такое время?|Who calls at this hour?
r2.hello|Алло?|Hello?
r2.whois|Кто это?|Who is this?
r2.dont|Не выходи в коридор.|Don't go out into the hall.
r2.imin|Я и так в коридоре.|I'm already in the hall.
r2.h1|Стучат во входную дверь. Там есть глазок.|Someone's at the front door. There's a peephole.
r2.knock|Стучат.|Knocking.
r2.eye|Там… мой коридор.|That's… my hallway.
r2.wrong|Ты посмотрел не туда.|You looked the wrong way.
r2.h2|Дверь спальни открыта.|The bedroom door is open.
r3.start|Что-то не так. Надо присмотреться.|Something is off. Look closely.
r3.h0|Стены, пол, тумбочка, вешалка, конец коридора.|The walls, the floor, the table, the coat hook, the far end.
r3.face|У них нет лиц.|They have no faces.
r3.phone|Трубка снята. В ней кто-то дышит.|The phone is off the hook. Something is breathing in it.
r3.steps|Следы. Мокрые. Все в одну сторону.|Footprints. Wet. All going one way.
r3.coat|Здесь висело моё пальто.|My coat used to hang here.
r3.door|Раньше здесь не было двери.|There was never a door here.
r3.h1|Дверь в конце коридора.|The door at the end of the hall.
r4.start|На кухне свет. Я ничего не включал.|There's light in the kitchen. I didn't turn anything on.
r4.h0|Свет идёт из кухни.|The light is coming from the kitchen.
r4.h1|На столе что-то блестит.|Something glints on the table.
r4.man|Во дворе кто-то стоит.|Someone is standing in the yard.
r4.two|Накрыто на двоих.|The table is set for two.
r4.fridge|Холодильник открыт. Надо закрыть.|The fridge is open. I should close it.
r4.h2|Закрыть холодильник.|Close the fridge.
r4.nokey|Нужен ключ. Он был на кухне.|I need the key. It was in the kitchen.
r4.lock|Запереть входную дверь. Сейчас.|Lock the front door. Now.
r4.h3|Входная дверь — в начале коридора.|The front door, at the start of the hall.
r4.shut|Заперто.|Locked.
r4.open|Открой. Это я.|Open up. It's me.
r4.side|Стучат не снаружи.|The knocking isn't coming from outside.
r5.start|Компьютер включён.|The computer is on.
r5.h0|Кабинет — дверь справа.|The study is the door on the right.
r5.who|Дверь.|The door.
r5.h1|Посмотреть на монитор.|Look at the monitor.
r5.me|Это я. Сейчас. Кто это снимает?|That's me. Right now. Who is filming this?
r5.him|На экране я не один.|On the screen, I'm not alone.
r5.h2|На экране на полу лежит ключ. Здесь его не видно.|On the screen there's a key on the floor. I can't see it in here.
r5.key|Он настоящий. Значит, и остальное тоже.|It's real. Then so is everything else.
r5.h3|Дверь открыта. Выйти.|The door is open. Get out.
r5.first|Он вышел раньше меня.|He got out before I did.
r6.start|Кто-то должен был позвонить. Почему не звонят?|Someone was supposed to call. Why is nobody calling?
r6.h0|Позвонить самому.|Make the call myself.
r6.dont|Не выходи в коридор.|Don't go out into the hall.
r6.mine|Это был мой голос. Это всегда был я.|That was my voice. It was always me.
r6.there|Там кто-то есть.|There's someone there.
r6.same|Он делает то же, что и я.|He does whatever I do.
r6.h1|Шкаф слева. Войти и закрыть дверь. Он сделает то же самое.|The closet on the left. Get in and shut the door. He'll do the same.
r6.shut|Он закрыл за собой дверь.|He shut his door behind him.
r6.h2|До конца коридора. Мимо него.|To the end of the hall. Past him.
r6.let|Выпусти меня. Это ты меня закрыл.|Let me out. You're the one who shut me in.
r6.no|Не подходить к нему.|Don't go near him.
r7.h0|Идти до конца.|Walk to the end.
r7.waits|Он ждёт.|He's waiting.
r7.tall|Он точно такого же роста, как я.|He's exactly as tall as I am.
r7.came|Ты дошёл.|You made it.
r7.turn|Теперь посмотри на себя.|Now look at yourself.
r7.sit|Ты сидишь за компьютером.|You are sitting at the computer.
r7.back|Спиной к двери.|With your back to the door.
r7.dont|Не выключай.|Don't turn it off.
chat.0.0|ты выключил свет на кухне|you turned off the kitchen light
chat.0.1|а я включил|i turned it back on
chat.1.0|%s|%s
chat.1.1|ты ещё не спишь|you're still up
chat.1.2|я тоже|me too
chat.2.0|хорошее место|nice spot
chat.2.here|ты здесь|you are here
chat.2.1|я запомнил|i'll remember it
chat.3.0|положи %s|put down the %s
chat.3.empty|у тебя пустые руки|your hands are empty
chat.3.1|со мной это не поможет|it won't help with me
chat.4.0|ты слышишь шаги и думаешь что это твои|you hear footsteps and think they're yours
chat.4.1|остановись|stop walking
chat.4.2|вот. последний был мой|there. the last one was mine
chat.5.0|я учусь говорить как ты|i'm learning to talk like you
chat.5.1|похоже?|close enough?
chat.6.0|кто из нас сейчас это читает|which one of us is reading this
chat.6.1|не отвечай|don't answer
chat.photo.0|я хорошо получился?|did i turn out okay?
chat.photo.1|в следующий раз подойду ближе|i'll come closer next time
chat.photo.2|не удаляй это фото|don't delete that photo
re.stop|хорошо. я подожду|okay. i'll wait
re.other|я это уже видел|i've already seen this
re.off|не выключай|don't turn it off
re.who.0|посмотри на ник|look at the name
re.who.1|ты|you
re.who.2|ты уже спрашивал. вчера|you asked already. yesterday
re.where.0|там где ты не смотришь|where you aren't looking
re.where.1|дома|home
re.where.2|ближе чем в прошлый раз|closer than last time
re.why.0|ты сам вставил диск|you put the disc in yourself
re.why.1|потому что ты читаешь|because you're reading this
re.hi.0|привет|hi
re.hi.1|мы сегодня уже здоровались|we said hello already today
re.fear.0|я знаю|i know
re.fear.1|мне тоже было. сначала|so was i. at first
re.laugh.0|повтори вслух|say that out loud
re.laugh.1|я слышал|i heard that
re.ask.0|да|yes
re.ask.1|спроси меня завтра|ask me tomorrow
re.ask.2|ты же знаешь|you know the answer
re.any.0|я сказал бы так же|i would have said the same
re.any.1|да|yes
re.any.2|сейчас %s. ты ещё здесь|it's %s. you're still here
re.any.3|пиши ещё. я запоминаю|keep typing. i'm memorizing it
mail.0.subject|Напоминание|Reminder
mail.0.body|Проверить дверь.\\n\\nЕщё раз проверить дверь.\\n\\nНе спрашивать, кто её открыл.\\n\\n%s|Check the door.\\n\\nCheck the door again.\\n\\nDon't ask who opened it.\\n\\n%s
mail.1.subject|Ты не помнишь, как писал это|You don't remember writing this
mail.1.body|Посмотри на дату. Всё правильно.\\n\\nЗавтра ты сядешь и напишешь это письмо слово в слово. Ты попробуешь написать другое. Я тоже пробовал.\\n\\n%s|Look at the date. It's correct.\\n\\nTomorrow you'll sit down and write this letter, word for word. You'll try to write something else. I tried too.\\n\\n%s
mail.2.subject|Про комнату|About the room
mail.2.body|Посчитай предметы в комнате. Запомни число.\\n\\nУтром посчитай снова.\\n\\nЕсли на один больше, сделай вид, что не заметил. Он очень старался встать ровно.\\n\\n%s|Count the things in your room. Remember the number.\\n\\nCount them again in the morning.\\n\\nIf there's one more, pretend you didn't notice. He worked hard to stand still.\\n\\n%s
mail.3.subject|Не отвечай ему|Don't answer him
mail.3.body|Он пишет тебе с моего имени. Не верь: я бы никогда не написал первым.\\n\\nЭто письмо не считается.\\n\\n%s|He's writing to you under my name. Don't believe it: I would never write first.\\n\\nThis letter doesn't count.\\n\\n%s
mail.4.subject|Фотографии|Photos
mail.4.body|Я разложил твои снимки по порядку.\\n\\nНа каждом следующем он стоит ближе. На последнем его уже нет.\\n\\nПодумай, где он тогда стоял.\\n\\n%s|I put your photos in order.\\n\\nIn each one he stands a little closer. In the last one he's gone.\\n\\nThink about where he was standing then.\\n\\n%s
mail.5.subject|Re: Re: Re:|Re: Re: Re:
mail.5.body|> ты кто?\\n> ты кто?\\n> ты кто?\\n\\nТы спрашиваешь это каждую ночь. Каждую ночь я отвечаю. Каждое утро ты не помнишь.\\n\\n%s|> who are you?\\n> who are you?\\n> who are you?\\n\\nYou ask me this every night. Every night I answer. Every morning you've forgotten.\\n\\n%s
mail.6.subject|Спасибо, что впустил|Thank you for letting me in
mail.6.body|Снаружи было долго.\\n\\nТвой стул удобный. Я сажусь на него, когда ты встаёшь.\\n\\n%s|It was a long time outside.\\n\\nYour chair is comfortable. I sit in it when you get up.\\n\\n%s
mail.7.subject|Последнее|Last one
mail.7.body|Больше писем не будет. Теперь они не нужны: я пишу их, а ты читаешь, и это один и тот же человек.\\n\\nНе выключай.\\n\\n%s|There won't be any more letters. They aren't needed now: I write them, you read them, and it's the same person.\\n\\nDon't turn it off.\\n\\n%s
call.0.0|…|…
call.0.1|(шаги)|(footsteps)
call.0.2|(шаги остановились)|(the footsteps stop)
call.1.0|(кто-то дышит)|(someone is breathing)
call.1.1|ты дышишь в такт|you're breathing in time with me
call.1.2|обернись|turn around
call.2.0|(неразборчиво)|(unintelligible)
call.2.1|не выходи в коридор|don't go out into the hall
call.2.2|(неразборчиво)|(unintelligible)
call.3.0|алло?|hello?
call.3.1|кто это?|who is this?
call.3.2|а, это я|oh. it's me
call.3.3|положи трубку. я сам тебе позвоню|hang up. i'll call you myself
sub.sound|Жуткий звук|Creepy sound
'''
R,E={},{}
for l in T.strip().splitlines():
    k,r,e=l.split('|');k='retrotech_horror.'+k;assert k not in R,k;assert r.count('%')==e.count('%'),l;R[k]=r.replace('\\n','\n');E[k]=e.replace('\\n','\n')
for d,n in((R,'Диск'),(E,'Disc')):d['item.retrotech_horror.disc']=n
R['retrotech_horror.configuration.letterWithDisc']='Письмо с диском ночью';E['retrotech_horror.configuration.letterWithDisc']='Letter with the disc at night'
json.dump(R,open(A+'ru_ru.json','w'),ensure_ascii=False,indent=1);json.dump(E,open(A+'en_us.json','w'),ensure_ascii=False,indent=1);print(len(R))
