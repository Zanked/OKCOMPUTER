package com.retrotech.client.os.apps;

import com.retrotech.money.Dollars;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Витрина PearStore: карточки приложений, описания и отзывы. Длинные тексты здесь (на двух языках), а не в
 * lang-файлах: их всё равно переносит вёрстка, а проверять ширину одной строкой бессмысленно.
 */
public final class StoreData {
    /** Отзыв: ник, звёзды, заголовок, текст, сколько дней назад, ответ разработчика (или null). */
    record Review(String nick, int stars, String title, String text, int daysAgo, String reply) {}

    /**
     * cat: 0 — работа, 1 — развлечения, 2 — утилиты. shot: вид «скриншотов». dist: сколько оценок 5..1.
     */
    record Info(String id, String dev, int cat, int sizeMb, String version, int shot, int accent, int[] dist,
                String descRu, String descEn, String newRu, String newEn, List<Review> reviewsRu, List<Review> reviewsEn) {
        Info {
            dev = Dollars.words(dev);
            descRu = Dollars.words(descRu);
            descEn = Dollars.words(descEn);
            newRu = Dollars.words(newRu);
            newEn = Dollars.words(newEn);
        }

        /** Имя для показа ({@link #dev} — как в списке). */
        String maker() {
            return StoreData.dev(dev);
        }

        String desc() {
            return StoreData.ru() ? descRu : descEn;
        }

        String news() {
            return StoreData.ru() ? newRu : newEn;
        }

        List<Review> reviews() {
            return StoreData.ru() ? reviewsRu : reviewsEn;
        }

        int ratings() {
            int n = 0;
            for (int v : dist) n += v;
            return n;
        }

        float rating() {
            int n = 0, s = 0;
            for (int i = 0; i < 5; i++) {
                n += dist[i];
                s += dist[i] * (5 - i);
            }
            return n == 0 ? 0 : s / (float) n;
        }
    }

    /** Имя разработчика на языке игры. */
    public static String dev(String name) {
        if (ru()) return name;
        return switch (name) {
            case "Пиксель Плэй" -> "Pixel Play";
            case "Котокурьер" -> "Cat Courier";
            case "Кото-школа" -> "Cat School";
            case "Изумруд" -> "Emerald";
            case "Мурлык Студия" -> "Purr Studio";
            default -> name;
        };
    }

    static boolean ru() {
        var o = Minecraft.getInstance().options;
        return o == null || o.languageCode == null || o.languageCode.startsWith("ru") || o.languageCode.startsWith("uk")
                || o.languageCode.startsWith("be");
    }

    private static Review r(String nick, int stars, String title, String text, int days) {
        return new Review(nick, stars, title, Dollars.words(text), days, null);
    }

    private static Review r(String nick, int stars, String title, String text, int days, String reply) {
        return new Review(nick, stars, title, Dollars.words(text), days, Dollars.words(reply));
    }

    static final List<Info> APPS = List.of(
            new Info("tube", "Pear Media", 1, 24, "2.4", 1, 0xFFFF3B30, new int[] {1874, 402, 96, 31, 58},
                    "Настоящие видео в пиксельной обёртке. Подписки, шортсы, плейлисты и комментарии, субтитры и кликабельные таймкоды. Мини-плеер остаётся с вами, пока вы переписываетесь или считаете ресурсы.",
                    "Real videos in a pixel shell. Subscriptions, Shorts, playlists, comments, subtitles and clickable timestamps. The mini player stays with you while you chat or count resources.",
                    "Мини-плеер можно таскать по экрану. Громкость запоминается. Исправили зависание на длинных плейлистах.",
                    "The mini player can be dragged around. Volume is remembered. Fixed a hang on long playlists.",
                    List.of(r("kotletka_228", 5, "наконец то", "смотрю летсплеи прямо не выходя из мира, сижу у печки и жду пока плавится железо. мини-плеер вообще топ", 3),
                            r("Анна С.", 4, "Хорошо, но", "Всё работает, субтитры есть. Не хватает только списка «смотреть позже», а так пользуюсь каждый день.", 9,
                                    "Спасибо, Анна! «Смотреть позже» уже в планах."),
                            r("dimon_kraft", 5, "шортсы залипательные", "хотел на 5 минут зайти, очнулся а уже ночь и меня взорвал крипер. рекомендую", 12),
                            r("Lera_W", 3, "иногда долго грузит", "Видео норм, но первые секунды бывает крутится колёсико. Интернет у меня так себе, может из-за этого.", 20)),
                    List.of(r("kotletka_228", 5, "finally", "watching lets plays without leaving my world, sitting by the furnace waiting for iron to smelt. mini player is the best", 3),
                            r("Anna S.", 4, "Good, but", "Everything works, subtitles too. Only missing a watch later list, otherwise I use it every day.", 9,
                                    "Thanks, Anna! Watch later is already planned."),
                            r("dimon_kraft", 5, "shorts are addictive", "went in for 5 minutes, woke up and it was night and a creeper blew me up. recommend", 12),
                            r("Lera_W", 3, "sometimes slow to load", "Videos are fine but the spinner shows for a few seconds sometimes. My internet isn't great, maybe that's why.", 20))),
            new Info("chat", "Chirp Team", 1, 9, "1.3", 2, 0xFF1DA1F2, new int[] {1210, 233, 61, 12, 27},
                    "Мессенджер для вашего сервера: личные чаты, группы и общий чат. Отправляйте координаты с маршрутом на экране, видео, эмодзи и даже посылки — их доставит кот на самокате.",
                    "A messenger for your server: direct chats, groups and a global chat. Send coordinates with an on-screen route, videos, emoji and even parcels, delivered by a cat on a scooter.",
                    "Реакции на сообщения, «печатает…» и галочки прочтения. Больше сотни пиксельных эмодзи.",
                    "Reactions, typing indicator and read receipts. Over a hundred pixel emoji.",
                    List.of(r("Mishanya", 5, "пишем всей деревней", "сделали группу на сервер, кидаем друг другу коорды и посылки котом. кот лучший", 1),
                            r("steve_not_alex", 4, "норм", "стикеры смешные. верните пожалуйста возможность редактировать сообщения а то я написал глупость", 4,
                                    "Записали! Спасибо, что пишете нам."),
                            r("Ксюша", 5, "Галочки прочитано", "Теперь видно, что брат прочитал и игнорит. Очень полезная функция :)", 6)),
                    List.of(r("Mishanya", 5, "whole village uses it", "made a group for the server, we send coords and parcels by cat. cat is the best", 1),
                            r("steve_not_alex", 4, "ok", "stickers are funny. please add editing messages because i wrote something dumb", 4,
                                    "Noted! Thanks for writing to us."),
                            r("Ksenia", 5, "Read receipts", "Now I can see my brother read my message and ignored it. Very useful feature :)", 6))),
            new Info("music", "Paranoid Labs", 1, 14, "3.1", 5, 0xFFFF2D55, new int[] {980, 160, 44, 9, 20},
                    "Пластинки, ваша папка с музыкой и режим YouTube Music. Экран «Сейчас играет» с плавным переливающимся фоном. Музыка играет, даже когда компьютер выключен.",
                    "Discs, your own music folder and a YouTube Music mode. A Now Playing screen with a smooth shifting background. Music keeps playing when the computer is off.",
                    "Перемотка стала точной. Новый фон «Сейчас играет».",
                    "Seeking is precise now. New Now Playing background.",
                    List.of(r("BeatBlock", 5, "Фон переливается", "Включаю и просто смотрю на экран под C418. Атмосферно.", 9),
                            r("vanya2011", 4, "", "добавьте пожалуйста свою музыку загружать... а, уже есть папка, сорян. 5 звёзд не поставлю из принципа", 15),
                            r("Олег П.", 5, "Режим YouTube Music", "Нашёл всё, что обычно слушаю. Перемотка теперь работает нормально.", 30)),
                    List.of(r("BeatBlock", 5, "The background shimmers", "I turn on C418 and just stare at the screen. So much atmosphere.", 9),
                            r("vanya2011", 4, "", "please add uploading your own music... oh there's already a folder, sorry. not giving 5 stars on principle", 15),
                            r("Oleg P.", 5, "YouTube Music mode", "Found everything I usually listen to. Seeking works fine now.", 30))),
            new Info("notes", "Paranoid Labs", 0, 4, "1.0", 0, 0xFFE8A800, new int[] {640, 92, 18, 4, 7},
                    "Записывайте идеи, списки ресурсов и планы построек. Флажки для дел, теги через #, закреплённые заметки, папки и поиск. Всё сохраняется само.",
                    "Write down ideas, resource lists and build plans. Checklists, #tags, pinned notes, folders and search. Everything saves itself.",
                    "Первая версия! Флажки, теги, вид сеткой и «Недавно удалённые».",
                    "First release! Checklists, tags, gallery view and Recently Deleted.",
                    List.of(r("Строитель_Гена", 5, "список ресурсов", "записываю сколько надо камня и стекла на башню, галочками отмечаю что уже накопал. удобно", 2),
                            r("marina.k", 5, "Как на маке", "Даже теги есть. Сделала #рецепты и #сервер, всё разложено по полочкам.", 7),
                            r("xXEnderXx", 4, "", "норм но можно было бы картинки вставлять", 10, "Подумаем над этим. Пока можно описать словами :)")),
                    List.of(r("Builder_Gena", 5, "resource list", "i write how much stone and glass the tower needs and tick off what i already mined. handy", 2),
                            r("marina.k", 5, "Just like on a Mac", "Even has tags. Made #recipes and #server, everything is sorted.", 7),
                            r("xXEnderXx", 4, "", "ok but would be nice to paste pictures", 10, "We'll think about it. For now, describe it in words :)"))),
            new Info("calc", "Paranoid Labs", 0, 2, "1.0", 3, 0xFFFF9500, new int[] {512, 61, 12, 3, 5},
                    "Простой, когда нужно сложить, и научный, когда растянете окно. История, память, градусы и радианы. Под ответом — сколько это стаков и шалкеров.",
                    "Simple for quick sums, scientific when you widen the window. History, memory, degrees and radians. Below the answer: how many stacks and shulkers that is.",
                    "Первая версия! Научный режим и счёт в стаках.",
                    "First release! Scientific mode and stack counting.",
                    List.of(r("redstone_inzh", 5, "стаки!!", "он сам пишет сколько это стаков и шалкеров. я плакал", 4),
                            r("Пётр Ильич", 4, "Удобно", "Научный режим открывается, если растянуть окно. Не сразу догадался, напишите об этом где-нибудь.", 11,
                                    "Хорошая идея, спасибо! Добавим подсказку."),
                            r("Sonya", 5, "", "считаю сколько золота на маяк. жизнь стала проще", 25)),
                    List.of(r("redstone_eng", 5, "stacks!!", "it tells you how many stacks and shulkers it is. i cried", 4),
                            r("Peter I.", 4, "Handy", "Scientific mode opens when you widen the window. Took me a while to figure out, please mention it somewhere.", 11,
                                    "Good idea, thanks! We'll add a hint."),
                            r("Sonya", 5, "", "counting gold for a beacon. life got easier", 25))),
            new Info("calendar", "Paranoid Labs", 0, 5, "1.0", 4, 0xFFFF3B30, new int[] {433, 70, 22, 6, 4},
                    "День, неделя и месяц. События с цветом и напоминаниями — они придут даже в игре. Слева — игровой день, время, фаза луны и сколько до заката.",
                    "Day, week and month. Colored events with reminders that reach you even in game. On the left: game day, time, moon phase and time until dusk.",
                    "Первая версия! Напоминания, праздники и карточка мира.",
                    "First release! Reminders, holidays and the world card.",
                    List.of(r("Алексей", 5, "Напоминалки работают", "Поставил «рейд на крепость в 20:00», в игре всплыло уведомление. Больше не пропускаю.", 1),
                            r("lizaveta", 4, "Милота", "Показывает фазу луны и сколько до заката. Жду, когда можно будет приглашать друзей.", 5),
                            r("kirill_bad_wifi", 3, "", "неделю листать колёсиком неудобно, а так норм", 14)),
                    List.of(r("Alexey", 5, "Reminders work", "Set a fortress raid at 8 pm and got a notification right in the game. Not missing it anymore.", 1),
                            r("lizaveta", 4, "Cute", "Shows the moon phase and time until dusk. Waiting for inviting friends.", 5),
                            r("kirill_bad_wifi", 3, "", "scrolling weeks with the wheel is awkward, otherwise fine", 14))),
            new Info("mail", "Paranoid Labs", 0, 6, "1.0", 0, 0xFF0A84FF, new int[] {702, 118, 25, 6, 9},
                    "Письма игрокам вашего сервера, как в настоящей почте: ящики, ответы цепочкой, избранное и поиск. Вложите до трёх стопок предметов — получатель заберёт их к себе, даже если сейчас не в игре.",
                    "Letters to players on your server, like real email: mailboxes, threaded replies, favourites and search. Attach up to three stacks of items and the recipient picks them up, even if they're offline right now.",
                    "Первая версия! Подсказки имён, ответить всем, переслать и вложения.",
                    "First release! Name suggestions, reply all, forward and attachments.",
                    List.of(r("Пашка_Шахтёр", 5, "отправил алмазы другу", "он был не в сети, зашёл вечером и забрал из письма. лучше чем сундук у спавна который все тырят", 1),
                            r("Ksenia_M", 5, "Наконец-то нормальная переписка", "В чате всё теряется, а тут написала соседям по городу письмо про ферму и все прочитали. Цепочка ответов очень удобная.", 4),
                            r("dark_creeper07", 4, "", "норм, но хочу чтобы можно было больше трёх стопок вложить", 6,
                                    "Три стопки — чтобы письмо не превращалось в сундук. Но мы вас услышали!"),
                            r("tolik", 3, "", "думал можно письмо мобу отправить, нельзя((", 9)),
                    List.of(r("Pasha_Miner", 5, "sent diamonds to a friend", "he was offline, logged in in the evening and grabbed them from the letter. better than the chest at spawn everyone steals from", 1),
                            r("Ksenia_M", 5, "Finally proper messages", "Everything gets lost in chat, here I wrote my town neighbours about the farm and everyone read it. Threaded replies are very handy.", 4),
                            r("dark_creeper07", 4, "", "ok but i want to attach more than three stacks", 6,
                                    "Three stacks keeps a letter from turning into a chest. But we hear you!"),
                            r("tolik", 3, "", "thought i could mail a mob, cant((", 9))),
            new Info("weather", "Paranoid Labs", 2, 7, "1.0", 6, 0xFF2F7DE1, new int[] {1105, 190, 41, 8, 12},
                    "Прогноз, который не врёт: он берётся из таймеров погоды самого мира. Когда начнётся и закончится дождь, будет ли гроза, сколько слизней выйдет на болота и где сейчас опасно — мобы появляются в темноте.",
                    "A forecast that doesn't lie: it comes from the world's own weather timers. When rain starts and stops, whether a storm is coming, how many slimes will show up in swamps and where it's dangerous right now.",
                    "Сохраняйте места, смотрите прогноз на 5 дней и фазы луны.",
                    "Save places, see the 5-day forecast and moon phases.",
                    List.of(r("Вика_Рыбачка", 5, "для рыбалки топ", "в дождь клюёт лучше, теперь знаю когда он начнётся и сижу у воды заранее", 2),
                            r("Слизень_Олег", 5, "полнолуние", "фармлю слизней на болоте, смотрю в приложении когда полная луна. работает!", 5),
                            r("Nastya.builds", 4, "Красиво", "Облака плывут, ночью звёзды мерцают. Сижу просто смотрю на небо в приложении вместо настоящего, ахах", 8),
                            r("grisha_pvp", 3, "", "ветер вроде ни на что не влияет но выглядит прикольно", 12,
                                    "Ветер — для настроения. А вот опасность мобов считается по настоящему свету вокруг вас.")),
                    List.of(r("Vika_Fisher", 5, "great for fishing", "fish bite better in the rain, now i know when it starts and sit by the water in advance", 2),
                            r("Slime_Oleg", 5, "full moon", "i farm slimes in the swamp and check the app for the full moon. it works!", 5),
                            r("Nastya.builds", 4, "Pretty", "Clouds drift, stars twinkle at night. I just sit and watch the sky in the app instead of the real one, haha", 8),
                            r("grisha_pvp", 3, "", "wind doesnt seem to do anything but looks cool", 12,
                                    "Wind is for the mood. Mob danger, though, is calculated from the real light around you."))),
            new Info("photos", "Paranoid Labs", 1, 6, "1.0", 8, 0xFFFF9F0A, new int[] {1480, 210, 44, 9, 12},
                    "Все снимки фотоаппарата и снимки экрана в одной медиатеке — те же, что на телефоне. Избранное, «Воспоминания» со слайд-шоу, фильтры, обои из любого фото и сведения о месте съёмки с маршрутом туда.",
                    "Every camera photo and screenshot in one library, the same as on your phone. Favorites, Memories slideshows, filters, wallpapers from any photo and where each shot was taken, with directions back there.",
                    "Первая версия! Воспоминания, фильтры и маршрут к месту съёмки.",
                    "First release! Memories, filters and directions to where a photo was taken.",
                    List.of(r("Лиса_Алиса", 5, "маршрут к фото — гениально", "сфоткала деревню и забыла где она. открыла сведения, нажала «маршрут» и дошла", 2),
                            r("BuildMaster", 5, "Пиксельный фильтр", "Скриншоты стали как картинки из 2010. Ставлю обоями на комп", 5),
                            r("тихий_шахтёр", 4, "", "воспоминания показывают мой дом под дождём, грустно и красиво", 9)),
                    List.of(r("Fox_Alice", 5, "directions to a photo is genius", "took a pic of a village and forgot where it was. opened info, tapped directions and walked there", 2),
                            r("BuildMaster", 5, "Pixel filter", "Screenshots look like pictures from 2010. Using one as my desktop wallpaper", 5),
                            r("quiet_miner", 4, "", "memories show my house in the rain, sad and pretty", 9))),
            new Info("paint", "Paranoid Labs", 1, 3, "1.0", 9, 0xFFFF2D55, new int[] {410, 120, 31, 6, 9},
                    "Пиксельная рисовалка: карандаш, кисть, спрей, ластик, линии, рамки, заливка и пипетка. Ползунки оттенка, насыщенности и яркости, палитра из 16 цветов, отмена на 40 шагов. Рисунок сохраняется прямо в «Фото» — и его можно поставить обоями.",
                    "A pixel paint app: pencil, brush, spray, eraser, lines, rectangles, fill and an eyedropper. Hue, saturation and brightness sliders, a 16-color palette and 40 steps of undo. Drawings save straight to Photos, and you can use one as a wallpaper.",
                    "Первая версия! Колесо мыши меняет размер кисти, Ctrl+Z и Ctrl+Y — отмена и возврат.",
                    "First release! The mouse wheel changes brush size, Ctrl+Z and Ctrl+Y undo and redo.",
                    List.of(r("Пиксель_Лиса", 5, "Рисую иконки для сервера", "Нарисовала флаг нашей деревни, сохранила — он сразу в «Фото». Поставила на обои.", 1),
                            r("Строитель_Гена", 5, "Эскиз перед стройкой", "Рисую план дома пикселями, потом строю по картинке. Заливка и линии — вообще кайф.", 3),
                            r("xXEnderXx", 4, "", "ластик и спрей классные, но хотелось бы слои", 6, "Слои — в планах. Пока можно рисовать по шагам и возвращаться Ctrl+Z.")),
                    List.of(r("Pixel_Fox", 5, "Drawing icons for our server", "Drew our village flag and saved it — it's instantly in Photos. Set it as my wallpaper.", 1),
                            r("Builder_Gena", 5, "Sketches before building", "I draw a house plan in pixels and then build from the picture. Fill and lines are great.", 3),
                            r("xXEnderXx", 4, "", "eraser and spray are cool but i'd like layers", 6, "Layers are planned. For now draw in steps and roll back with Ctrl+Z."))),
            new Info("english", "Кото-школа", 0, 28, "1.0", 15, 0xFF2F7BF6, new int[] {2140, 260, 44, 9, 12},
                    "Английский с котом Мурром — с самого нуля до свободной речи. 96 тем: кафе и путешествия, техника, архитектура, дизайн, игры, космос и, конечно, Майнкрафт. Больше 2600 слов с картинками, 576 уроков, вся грамматика простыми словами и 96 смешных историй. Каждое слово и фраза озвучены живым английским голосом, есть «помедленнее». Слова, которые начали забываться, сами приходят на повторение. А ещё мини-игры, экзамены, клубок за дни подряд и тридцать нарядов для Мурра.",
                    "An English course for Russian speakers: the lessons and the interface are in Russian. 96 topics from the very first words to fluency, over 2600 words, 576 lessons, 96 funny stories and a real English voice for everything.",
                    "Первая версия! Начни с нуля или проверь свой уровень. Успехи общие с телефоном и со всеми мирами.",
                    "First release! Progress is shared with your phone and all your worlds.",
                    List.of(r("Второгодник_Вова", 5, "получил пятёрку!", "англичанка спросила, где занимаюсь. сказал — в шахте", 1),
                            r("Архитектор_Ян", 5, "cantilever!", "Нашёл тему про архитектуру и пропал на вечер. Теперь знаю, как называется моя крыша.", 3),
                            r("Мила", 4, "", "кот грустит, когда я ошибаюсь. учу слова, чтобы он не грустил", 5)),
                    List.of(r("VovaRepeats", 5, "got an A!", "my teacher asked where I study. I said: in a mine", 1),
                            r("Yan_the_Architect", 5, "cantilever!", "Found the architecture topic and lost the whole evening. Now I know what my roof is called.", 3),
                            r("Mila", 4, "", "the cat gets sad when I make mistakes. I study so he won't be", 5))),
            new Info("jigsaw", "Пиксель Плэй", 1, 9, "1.0", 16, 0xFFFF9C3C, new int[] {1980, 230, 40, 10, 12},
                    "Настоящий пазл: бери кусочек, подноси к месту — щёлк! Кусочки соединяются и прямо на столе. 36 картинок и любая твоя фотография, от 12 до 150 кусочков. Собирайте вместе с друзьями на одном столе — видно, кто что несёт. Пазл дня у всех один: сравни своё время. А готовую картину можно повесить на стену в мире. И следи за Мурром: он ворует кусочки!",
                    "A real jigsaw: pick up a piece, bring it close and click! Pieces also join right on the table. 36 pictures plus any photo of yours, from 12 to 150 pieces. Build together with friends at one table and see who carries what. The daily puzzle is the same for everyone, so compare your times. Hang finished pictures on a wall in the world. And watch out for Murr: he steals pieces!",
                    "Первая версия! Начатое продолжается на телефоне. Мурра-воришку можно выключить слева внизу.",
                    "First release! Continue on your phone. Murr's pranks can be turned off at the bottom left.",
                    List.of(r("Бабушка_Зина", 5, "внук поставил", "собрала его дом из фотографии. повесила над печкой", 1),
                            r("Кусочек", 5, "Щёлк!", "Обожаю этот звук. Вчетвером за вечер собрали 150 кусочков.", 3),
                            r("xXEnderXx", 4, "", "кот украл последний кусочек. я гонялся за ним по всему окну", 5)),
                    List.of(r("Granny_Zina", 5, "my grandson set it up", "made a puzzle of his house from a photo. it hangs above the furnace", 1),
                            r("LastPiece", 5, "Click!", "I love that sound. Four of us finished 150 pieces in one evening.", 3),
                            r("xXEnderXx", 4, "", "the cat stole the last piece. i chased him all over the window", 5))),
            new Info("mines", "Пиксель Плэй", 1, 3, "1.0", 10, 0xFF4FB43F, new int[] {1730, 240, 48, 11, 16},
                    "Классический сапёр, только под клетками спят котобомбы. Три уровня и поле дня, одинаковое у всех. Поля без угадываний: каждое можно пройти головой, а застрял — котик покажет следующий ход и объяснит, почему там чисто. Пять тем: сад, море, сакура, ночной город и ретро.",
                    "Classic minesweeper, except kitty bombs sleep under the tiles. Three levels plus a daily field that is the same for everyone. No guessing: every field can be solved by logic, and if you get stuck the cat shows the next move and explains why it's safe. Five themes: garden, seaside, sakura, night city and retro.",
                    "Первая версия! Начатое поле можно продолжить на телефоне.",
                    "First release! Continue a field you started on your phone.",
                    List.of(r("Шахтёр_Боря", 5, "как в детстве", "только котики. сидел в шахте, а играл в сапёра про шахту", 1),
                            r("Ксюша", 5, "Подсказки объясняют!", "Наконец-то поняла, как играть. Котик показывает две цифры и говорит, почему тут чисто.", 3),
                            r("speedrun_leha", 4, "40 секунд на лёгком", "поле дня огонь, соревнуемся с друзьями кто быстрее", 6),
                            r("Криперёнок", 3, "", "бабах. бабах. бабах. ладно ещё раз", 8, "Бывает! Попробуйте лампочку, котик поможет.")),
                    List.of(r("Miner_Bob", 5, "just like the old days", "but with cats. sat in a mine playing a game about mines", 1),
                            r("Kate", 5, "Hints explain things!", "I finally get how to play. The cat points at two numbers and says why it's clear.", 3),
                            r("speedrun_leo", 4, "40 seconds on easy", "the daily field is great, racing my friends for the best time", 6),
                            r("creeperling", 3, "", "boom. boom. boom. ok one more", 8, "It happens! Try the bulb, the cat will help."))),
            new Info("sudoku", "Пиксель Плэй", 1, 3, "1.0", 11, 0xFFE0608C, new int[] {1540, 215, 39, 8, 12},
                    "Судоку с котиком-помощником. Четыре уровня сложности и судоку дня, пометки карандашом, отмена, рекорды. Подсказка не просто ставит цифру, а объясняет ход. А ещё вместо цифр можно включить картинки: рыбку, лапку, клубок и других.",
                    "Sudoku with a cat for a helper. Four difficulty levels and a daily puzzle, pencil notes, undo and records. Hints don't just place a digit, they explain the move. You can even swap digits for pictures: a fish, a paw, a ball of yarn and more.",
                    "Первая версия! Начатое можно продолжить на телефоне.",
                    "First release! Continue on your phone where you left off.",
                    List.of(r("Тётя_Люда", 5, "Каждое утро с чаем", "Решаю судоку дня, пока плавится железо. Уже две недели подряд!", 2),
                            r("Пиксель_Маша", 5, "рыбки вместо цифр", "включила картинки и дочка тоже втянулась. сакура красивая", 4),
                            r("mozg_2000", 4, "", "эксперт реально сложный. котик объяснил про уголки прямоугольника, теперь я умный", 9)),
                    List.of(r("Aunt_Lucy", 5, "Every morning with tea", "I do the daily sudoku while my iron smelts. Two weeks in a row!", 2),
                            r("PixelMasha", 5, "fish instead of digits", "turned on pictures and my daughter got hooked too. sakura is lovely", 4),
                            r("brain_2000", 4, "", "expert is really hard. the cat explained the rectangle corners trick, now i'm smart", 9))),
            new Info("tiles", "Пиксель Плэй", 1, 2, "1.0", 12, 0xFF6A5CD8, new int[] {1610, 220, 44, 10, 13},
                    "Те самые 2048, но с котами. Одинаковые коты обнимаются и превращаются в следующего: котёнок, модница, курьер, повар, пират, волшебник, космонавт, принцесса, король… а последнего надо увидеть самому. Обычное поле, большое 5×5 и задание дня.",
                    "The 2048 you know, but with cats. Matching cats hug and turn into the next one: kitten, chef, pirate, wizard, astronaut, princess, king… and the last one you have to see for yourself. A classic board, a big 5×5 one and a daily challenge.",
                    "Первая версия! Партию можно продолжить на телефоне.",
                    "First release! Continue your game on the phone.",
                    List.of(r("Числовик", 5, "Король есть!", "Держу короля в углу, никому не отдаю. Остался звёздный.", 1),
                            r("Мила", 5, "ещё разок и спать", "третий час говорю себе ещё разок", 4),
                            r("speedrun_leha", 4, "", "задание дня за 240 ходов, кто меньше", 7)),
                    List.of(r("NumberNerd", 5, "Got the king!", "He lives in the corner and nobody gets him. The star cat is next.", 1),
                            r("Mila", 5, "one more and off to bed", "been saying one more for three hours", 4),
                            r("speedrun_leo", 4, "", "daily done in 240 moves, beat that", 7))),
            new Info("sweets", "Пиксель Плэй", 1, 4, "1.0", 13, 0xFFF2688E, new int[] {1820, 250, 52, 13, 17},
                    "Кондитерская «три в ряд». Четыре сладости дают рыбку-ракету, угол — торт, а пять в ряд — клубок. Буди котят в коробках, слизывай сироп, ломай вафли. Шестьдесят уровней, уровень дня и трое помощников: лапка, скалка и клубок.",
                    "A match-three bakery. Four sweets make a rocket fish, a corner makes a cake, five in a row make a ball of yarn. Wake kittens in boxes, lick up syrup, crunch waffles. Sixty levels, a daily one and three helpers: a paw, a rolling pin and yarn.",
                    "Первая версия! Уровни общие с телефоном.",
                    "First release! Progress is shared with your phone.",
                    List.of(r("Пончик_Лена", 5, "две рыбки сразу", "Поменяла местами две рыбки, и поле просто исчезло!", 2),
                            r("Сладкоежка", 4, "", "после игры всегда хочется есть, но котята милые", 5),
                            r("Гриша_П", 4, "42 уровень", "застрял на неделю, потом понял, что торт надо ставить к коробке", 9)),
                    List.of(r("DonutLena", 5, "two fish at once", "Swapped two fish and the board just vanished!", 2),
                            r("SweetTooth", 4, "", "always makes me hungry, but the kittens are adorable", 5),
                            r("GregP", 4, "level 42", "stuck for a week, then I learned to put cakes next to boxes", 9))),
            new Info("cards", "Пиксель Плэй", 1, 3, "1.0", 14, 0xFF2E9A6C, new int[] {1480, 190, 33, 7, 9},
                    "Косынка, где валеты, дамы и короли — коты. Все расклады проверены и точно сходятся. По одной карте или по три, пасьянс дня, отмена, подсказки, пять рубашек и четыре цвета стола. А в конце карты прыгают, как в старые добрые времена.",
                    "Klondike where jacks, queens and kings are cats. Every deal has been checked and can be won. Draw one or three, a daily deal, undo, hints, five card backs and four table colours. And at the end the cards bounce, just like the good old days.",
                    "Первая версия! Кот на столе настоящий, не будите.",
                    "First release! The cat on the table is real, let him sleep.",
                    List.of(r("Дед_Пихто", 5, "как на старом компьютере", "В конце карты прыгают! Чуть не прослезился.", 3),
                            r("Ася", 5, "все сходятся", "проверила двадцать раз, правда сходятся", 6),
                            r("Криперёнок", 4, "", "а можно кота на столе погладить", 8, "Можно, но он спит.")),
                    List.of(r("OldTimer", 5, "just like the old PC", "The cards bounce at the end! Nearly shed a tear.", 3),
                            r("Asya", 5, "they all work out", "checked twenty times, they really do", 6),
                            r("creeperling", 4, "", "can i pet the cat on the table", 8, "You can, but he's asleep."))),
            new Info("bank", "Изумруд", 2, 8, "1.0", 7, 0xFF10B26C, new int[] {1320, 260, 70, 22, 31},
                    "Банк для ваших изумрудов. Внесите их на счёт и платите картой за доставку, переводите друзьям за пару секунд, откладывайте в копилку — каждое игровое утро начисляются проценты.",
                    "A bank for your emeralds. Deposit them and pay for deliveries by card, send money to friends in seconds, and put some in savings: interest arrives every in-game morning.",
                    "Копилка с процентами, переводы с отслеживанием и оплата доставки картой.",
                    "Interest savings, tracked transfers and card payments for deliveries.",
                    List.of(r("Денис_Торговец", 5, "держу всё на счету", "раньше носил изумруды с собой и потерял стак в лаве. теперь всё на карте, доставку оплачиваю прямо с неё", 3),
                            r("мама_строителя", 5, "Перевожу сыну на еду", "Сын играет со мной на сервере, кидаю ему изумруды на торт через перевод. Видно когда дошло.", 6),
                            r("Exe_Kid", 4, "проценты маленькие", "2% в день и не больше 8. но за неделю набежало прилично", 9,
                                    "Иначе на сервере случилась бы инфляция изумрудов :)"),
                            r("ironfarmer", 2, "", "хотел перевести самому себе чтобы удвоилось, не дало", 13)),
                    List.of(r("Denis_Trader", 5, "keep everything in the bank", "used to carry emeralds around and lost a stack in lava. now it's all on the card, i pay for deliveries right from it", 3),
                            r("builders_mom", 5, "Sending my son lunch money", "My son plays with me on the server, I send him emeralds for cake. You can see when it arrives.", 6),
                            r("Exe_Kid", 4, "small interest", "2% a day and no more than 8. but it added up nicely over a week", 9,
                                    "Otherwise the server would get emerald inflation :)"),
                            r("ironfarmer", 2, "", "tried to send money to myself to double it, didnt work", 13))),
            new Info("food", "Котокурьер", 2, 6, "2.0", 0, 0xFFFF9500, new int[] {1530, 210, 70, 25, 33},
                    "Еда с доставкой прямо к вам. Курьер — кот на самокате: он найдёт вас где угодно и вручит коробку. Можно оставить чаевые.",
                    "Food delivered right to you. The courier is a cat on a scooter: he'll find you anywhere and hand over the box. Tips welcome.",
                    "Отслеживание кота на карте и бонусы за заказы.",
                    "Track the cat on the map and earn order bonuses.",
                    List.of(r("Бабушка_Зина", 5, "Котик!", "Привёз торт на самокате и так мило отдал коробку. Заказываю ещё.", 2),
                            r("hungryboi", 4, "", "доставка долгая но кот милый так что прощаю", 6),
                            r("Влад", 5, "Чаевые", "Оставил коту на чай изумруд. По-моему, он был доволен.", 19)),
                    List.of(r("Grandma_Zina", 5, "Kitty!", "Brought a cake on a scooter and handed over the box so sweetly. Ordering again.", 2),
                            r("hungryboi", 4, "", "delivery is slow but the cat is cute so i forgive it", 6),
                            r("Vlad", 5, "Tips", "Tipped the cat an emerald. I think he was happy.", 19))),
            new Info("tools", "Котокурьер", 2, 6, "2.0", 0, 0xFF5E8E3E, new int[] {880, 140, 40, 12, 18},
                    "Кирки, мечи и броня с доставкой. Тот же кот, тот же самокат, только коробка тяжелее.",
                    "Pickaxes, swords and armor delivered. Same cat, same scooter, just a heavier box.",
                    "Незерит в каталоге. Быстрее оформление заказа.",
                    "Netherite in stock. Faster checkout.",
                    List.of(r("MinerMax", 5, "кирка в шахту", "заказал алмазную кирку пока сидел в шахте, кот нашёл меня под землёй. как??", 3),
                            r("Дарья", 4, "Хороший выбор", "Иногда хочется скидок. Но приходит быстро.", 13, "Скидки бывают на выходных. Следите за баннерами!")),
                    List.of(r("MinerMax", 5, "pickaxe to the mine", "ordered a diamond pickaxe while in a mine, the cat found me underground. how??", 3),
                            r("Daria", 4, "Good selection", "Would love some discounts. But it arrives fast.", 13, "Discounts happen on weekends. Watch the banners!"))),
            new Info("store", "Paranoid Labs", 2, 11, "1.0", 1, 0xFF34A853, new int[] {301, 44, 9, 2, 3},
                    "Здесь живут приложения для ParanoidOS. Подборки, отзывы, загрузка и удаление в одно нажатие.",
                    "This is where ParanoidOS apps live. Collections, reviews, one-click download and removal.",
                    "Первая версия магазина.",
                    "The store's first release.",
                    List.of(r("nika", 5, "Красиво", "Баннеры как в настоящем магазине. Скачала всё, что было.", 3),
                            r("Тёма", 4, "", "жду камеру и карту. нажал напомнить", 8)),
                    List.of(r("nika", 5, "Pretty", "Banners like a real store. Downloaded everything there was.", 3),
                            r("Tyoma", 4, "", "waiting for camera and maps. pressed remind me", 8))),
            new Info("settings", "Paranoid Labs", 2, 3, "3.1", 0, 0xFF8E8E93, new int[] {402, 58, 11, 3, 6},
                    "Обои, тёмная тема, цвет акцента, яркость, громкость и эффект ЭЛТ-монитора.",
                    "Wallpapers, dark mode, accent color, brightness, volume and a CRT monitor effect.",
                    "Новые обои и плитки оформления.",
                    "New wallpapers and appearance tiles.",
                    List.of(r("pixel_fan", 5, "обои", "поменял обои и тёмную тему, теперь как у взрослых", 10),
                            r("Игорь", 4, "", "ЭЛТ режим огонь, но глаза к вечеру устают", 21)),
                    List.of(r("pixel_fan", 5, "wallpapers", "changed wallpaper and dark mode, now it's like a grown-up computer", 10),
                            r("Igor", 4, "", "CRT mode is fire but my eyes get tired by evening", 21))));

    static Info get(String id) {
        for (Info i : APPS) if (i.id().equals(id)) return i;
        return APPS.get(0);
    }

    private StoreData() {}
}
