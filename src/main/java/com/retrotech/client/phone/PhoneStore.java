package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import com.retrotech.money.Dollars;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * PearStore на телефоне, как App Store в iOS: «Сегодня» с приложением дня, список всех приложений, страница
 * приложения с оценками и живыми отзывами. На новом телефоне есть только «Настройки» и PearStore — остальное
 * скачивается здесь (кружок загрузки), удаляется тут же или долгим нажатием на значок.
 */
final class PhoneStore implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13, BAR = 20;
    private static final int BLUE = 0xFF0A84FF;

    record Rev(String nick, int stars, String title, String text, int days) {
        Rev {
            text = Dollars.words(text);
        }
    }

    /** cat: 0 общение, 1 развлечения, 2 финансы, 3 утилиты. */
    record App(String id, String dev, int cat, int size, int accent, int[] dist, String tagRu, String tagEn,
               String descRu, String descEn, List<Rev> ru, List<Rev> en) {
        App {
            dev = Dollars.words(dev);
            tagRu = Dollars.words(tagRu);
            tagEn = Dollars.words(tagEn);
            descRu = Dollars.words(descRu);
            descEn = Dollars.words(descEn);
        }

        String tag() {
            return PhoneStore.ru() ? tagRu : tagEn;
        }

        String desc() {
            return PhoneStore.ru() ? descRu : descEn;
        }

        List<Rev> reviews() {
            return PhoneStore.ru() ? ru : en;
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

    static boolean ru() {
        var o = Minecraft.getInstance().options;
        return o == null || o.languageCode == null || o.languageCode.startsWith("ru") || o.languageCode.startsWith("uk")
                || o.languageCode.startsWith("be");
    }

    private static Rev r(String nick, int stars, String title, String text, int days) {
        return new Rev(nick, stars, title, text, days);
    }

    static final List<App> APPS = java.util.stream.Stream.of(
            new App("a:msgs", "Chirp Team", 0, 6, 0xFF2DC653, new int[] {1420, 260, 58, 14, 21},
                    "Чирик теперь и в кармане", "Chirp, now in your pocket",
                    "Вся переписка с компьютера — на телефоне. Облачка, реакции, «печатает…», эмодзи и метки на карте: отправь своё место, и друг увидит маршрут.",
                    "All your Chirp chats from the computer, on the phone. Bubbles, reactions, typing, emoji and map pins: send your spot and a friend gets directions.",
                    List.of(r("Шипучка", 5, "наконец-то", "сидела в шахте и ответила другу не вылезая. это любовь", 2),
                            r("Noob228", 4, "норм", "стикер с котом лучший. сделайте ещё стикер с крипером пж", 5),
                            r("ГрибнойДождь", 5, "Маршрут спас", "кинули место деревни, нажал маршрут и дошёл сам. раньше бы заблудился ночью", 11)),
                    List.of(r("fizzy", 5, "finally", "answered my friend from a mine without going home. love it", 2),
                            r("Noob228", 4, "pretty good", "the cat sticker is the best. please add a creeper one", 5),
                            r("MushroomRain", 5, "Directions saved me", "got a village pin, tapped directions and made it at night on my own", 11))),
            new App("a:phone", "Paranoid Labs", 0, 3, 0xFF34C759, new int[] {980, 150, 40, 12, 9},
                    "Позвони тому, кто далеко", "Call someone far away",
                    "Звонки игрокам: с голосом, если стоит Simple Voice Chat, или сообщениями. Недавние, контакты онлайн и пропущенные — всё как надо.",
                    "Call other players: by voice with Simple Voice Chat, or by text. Recents, online contacts and missed calls.",
                    List.of(r("Alex", 5, "Голос огонь", "с войс чатом прям как настоящий телефон. позвонила другу из незера", 3),
                            r("Steve", 4, "", "иногда друг без телефона и не дозвонишься. но это честно наверное", 8)),
                    List.of(r("Alex", 5, "Voice is great", "with voice chat it feels like a real phone. called a friend from the Nether", 3),
                            r("Steve", 4, "", "sometimes my friend has no phone on him and I can't get through. fair I guess", 8))),
            new App("a:music", "Paranoid Labs", 1, 12, 0xFFFF2D55, new int[] {1210, 190, 51, 10, 17},
                    "Своя медиатека в руке", "Your library in your hand",
                    "Твои песни из папки paranoid/music: альбомы, исполнители, плейлисты и «Сейчас играет» с перемоткой. Играет, даже когда телефон убран.",
                    "Your songs from the paranoid/music folder: albums, artists, playlists and Now Playing with seeking. Keeps playing with the phone put away.",
                    List.of(r("Кексик", 5, "копаю под музыку", "закинула свои песни и копаю алмазы под них. телефон убрала, а музыка играет", 1),
                            r("Rohan", 4, "Красиво", "обложки и диски в альбомах как у взрослых. хочу эквалайзер", 6),
                            r("ТихийКрот", 3, "", "не сразу понял куда класть файлы. потом нашёл, работает", 14)),
                    List.of(r("Cupcake", 5, "mining with music", "dropped my songs in and now I dig for diamonds to them. phone away, music still on", 1),
                            r("Rohan", 4, "Looks great", "covers and disc numbers like a grown-up app. want an equalizer", 6),
                            r("QuietMole", 3, "", "took me a while to find where the files go. works after that", 14))),
            new App("a:notes", "Paranoid Labs", 3, 2, 0xFFE8A800, new int[] {760, 120, 22, 5, 6},
                    "Список дел перед вылазкой", "A checklist before you go",
                    "Заметки только на этом телефоне. Первая строка — заголовок, списки с кружками, закрепление важного.",
                    "Notes that live on this phone. The first line is the title, round checklists, pin what matters.",
                    List.of(r("Строитель_Петя", 5, "для стройки топ", "записал сколько блоков на мост и отмечаю кружочками. удобно", 4),
                            r("Мята", 5, "", "закрепила список ресурсов для портала. всегда под рукой", 9)),
                    List.of(r("BuilderPete", 5, "great for builds", "wrote how many blocks the bridge needs and tick them off. handy", 4),
                            r("Mint", 5, "", "pinned the portal materials list. always at hand", 9))),
            new App("a:bank", "Изумруд", 2, 8, 0xFF10B26C, new int[] {1105, 230, 66, 20, 28},
                    "Изумруды без лишних шагов", "Emeralds without the walk",
                    "Тот же счёт, что на компьютере: баланс, переводы игрокам онлайн, копилка и история. Пополнять — у компьютера.",
                    "The same account as on the computer: balance, transfers to online players, savings and history. Deposit at the computer.",
                    List.of(r("Торговец_Вася", 5, "перевёл за кирку", "друг продал кирку, перевёл ему прямо в шахте. быстро", 2),
                            r("Пиксель", 4, "", "жаль что пополнить нельзя с телефона, но перевод удобный", 7),
                            r("Злой_Голем", 2, "копилка", "положил всё в копилку и забыл. это не баг это я", 12)),
                    List.of(r("TraderVasya", 5, "paid for a pickaxe", "a friend sold me a pickaxe, paid him right in the mine. fast", 2),
                            r("Pixel", 4, "", "wish I could deposit from the phone, but transfers are handy", 7),
                            r("GrumpyGolem", 2, "savings", "put everything in savings and forgot. not a bug, that's me", 12))),
            new App("a:taxi", "Pear Rides", 3, 5, 0xFFF2B32E, new int[] {1640, 210, 47, 9, 15},
                    "Домой за пару минут", "Home in a couple of minutes",
                    "Заказывай такси прямо с телефона: домой, к сохранённому месту, на остановку или к другу. Цена видна сразу, водители вежливые. Машине нужен асфальт рядом.",
                    "Order a taxi from your phone: home, to a saved place, to a bus stop or to a friend. You see the price first and the drivers are friendly. The car needs asphalt nearby.",
                    List.of(r("Кексик", 5, "домой из шахты!", "вылезла ночью, вокруг зомби, а тут жёлтая машинка. уехала красиво", 1),
                            r("Ястреб", 5, "Кендзи лучший", "оставил чаевые, он пошутил про крипера. пять звёзд", 3),
                            r("Квадратик", 4, "", "у моей базы нет дороги, пришлось построить. теперь есть дорога", 7)),
                    List.of(r("Cupcake", 5, "home from the mine!", "climbed out at night, zombies everywhere, and there was the yellow car. left in style", 1),
                            r("Hawk", 5, "Kenji is the best", "left a tip and he joked about creepers. five stars", 3),
                            r("Squarey", 4, "", "my base had no road so I had to build one. now I have a road", 7))),
            new App("a:cars", "Pear Motors", 3, 6, 0xFF2AA198, new int[] {1870, 230, 52, 12, 19},
                    "Своя машина за минуту", "Your own car in a minute",
                    "Автосалон в кармане: пять машин, мотоцикл и велосипед. Покрути машину, выбери цвет и покажи, куда приехать, — она приедет сама. Свою можно перекрасить.",
                    "A showroom in your pocket: five cars, a motorcycle and a bicycle. Turn the car around, pick a colour and show where to bring it: it drives up by itself. You can repaint your own.",
                    List.of(r("Кексик", 5, "приехала сама!!", "купила вишенку, стою у дома, а она подъезжает и бибикает. чуть не расплакалась", 1),
                            r("Строитель_Петя", 5, "бизон огонь", "по песку едет как по дороге. друзья сзади помещаются", 4),
                            r("Квадратик", 4, "", "сначала не было места у базы, пришлось убрать забор. теперь есть парковка", 6)),
                    List.of(r("Cupcake", 5, "it came by itself!!", "bought the Cherry, I'm standing at my house and it drives up and honks. nearly cried", 1),
                            r("BuilderPete", 5, "the Bison rocks", "drives on sand like on a road. my friends fit in the back", 4),
                            r("Squarey", 4, "", "there was no room at my base so I had to remove the fence. now I have parking", 6))),
            new App("a:cat", "Мурлык Студия", 4, 18, 0xFFFF9A3D, new int[] {2210, 340, 80, 21, 37},
                    "Рыжий, говорящий, твой", "Ginger, chatty, yours",
                    "Живой 3D-кот в уютной комнате. Напиши ему что-нибудь — повторит смешным голоском. Гладь — замурчит, корми рыбкой, но не тыкай в уши и хвост: обидится. Если долго не заходить, загрустит.",
                    "A living 3D cat in a cosy room. Type something and he repeats it in a funny little voice. Pet him to hear him purr, feed him fish, but don't poke his ears or tail. Leave him alone too long and he gets sad.",
                    List.of(r("Котоман", 5, "мой рыжик лучший", "написала ему «я тебя люблю» он повторил писклявым голосом я чуть не упала", 1),
                            r("Алмазик", 5, "мурчит!!", "погладила по голове и он замурчал по настоящему. залипла на полчаса", 3),
                            r("Крипер_Вася", 4, "", "ткнул в хвост, он обиделся и отвернулся. справедливо. хочу чтобы он ещё в мяч играл", 6),
                            r("Пушинка", 3, "голодный всегда", "зашла утром а он уже хочет рыбку. кормлю каждый день как настоящего", 10)),
                    List.of(r("CatLover", 5, "best ginger ever", "typed \"I love you\" and he squeaked it back, I nearly fell off my chair", 1),
                            r("Diamondy", 5, "he purrs!!", "petted his head and he purred for real. lost half an hour", 3),
                            r("CreeperVasya", 4, "", "poked his tail, he got upset and turned away. fair. want him to play with a ball too", 6),
                            r("Fluffy", 3, "always hungry", "came in the morning and he already wants fish. feeding him daily like a real one", 10))),
            new App("a:blocks", "Пиксель Плэй", 4, 4, 0xFFB18BF2, new int[] {1890, 310, 66, 15, 22},
                    "Собери ряд, и он исчезнет", "Clear a line and watch it vanish",
                    "Падающие фигуры в пастельных цветах. Двигай пальцем, тапай для поворота, свайпни вниз — фигура упадёт сразу. Каждые десять линий — новый уровень и быстрее.",
                    "Falling pieces in pastel colours. Drag to move, tap to rotate, swipe down to drop. Every ten lines brings a new level and more speed.",
                    List.of(r("Тетрадка", 5, "затягивает", "сел на минутку, очнулся через час. четыре линии разом это кайф", 2),
                            r("Пиксель_Маша", 5, "цвета милые", "пастельные блоки очень приятные, глаза не устают", 5),
                            r("Строитель_Петя", 4, "", "на десятом уровне уже реально быстро. хочу кнопку держать фигуру", 9)),
                    List.of(r("Notebook", 5, "addictive", "sat down for a minute, woke up an hour later. four lines at once feels great", 2),
                            r("PixelMasha", 5, "cute colours", "the pastel blocks are easy on the eyes", 5),
                            r("BuilderPete", 4, "", "level ten gets really fast. would love a hold button", 9))),
            new App("a:bird", "Пиксель Плэй", 4, 3, 0xFF6CC7E8, new int[] {1460, 280, 90, 40, 75},
                    "Один тап — один взмах", "One tap, one flap",
                    "Помоги цыплёнку пролететь между трубами. Тап — взмах крыльями. Звучит просто, но попробуй набрать десять и получить медаль.",
                    "Help the chick fly between the pipes. Tap to flap. Sounds easy, but try getting ten for a medal.",
                    List.of(r("Пушистик", 5, "бесит и не отпускает", "разбилась на 9 раз двадцать подряд. но цыплёнок милый", 1),
                            r("Ястреб", 5, "золото!", "сорок очков и золотая медаль. гордость", 4),
                            r("Квадратик", 2, "сложно", "очень трудно, но наверное так и задумано", 8)),
                    List.of(r("Fluffy", 5, "rage but can't stop", "crashed at 9 twenty times in a row. the chick is cute though", 1),
                            r("Hawk", 5, "gold!", "forty points and the gold medal. so proud", 4),
                            r("Squarey", 2, "hard", "really difficult, but I guess that's the point", 8))),
            new App("a:snake", "Пиксель Плэй", 4, 2, 0xFF7FD3A6, new int[] {1320, 240, 50, 12, 14},
                    "Ешь ягоды, расти длиннее", "Eat berries, grow longer",
                    "Мятная змейка ест клубнику и становится длиннее и быстрее. Иногда появляется золотая — за неё три очка, но она быстро исчезает.",
                    "A mint snake eats strawberries and gets longer and faster. Sometimes a golden one appears: three points, but it vanishes fast.",
                    List.of(r("Удав_Кеша", 5, "классика", "как на старом телефоне только красивее. золотая клубника топ", 3),
                            r("Мятка", 4, "", "свайпать удобно, но иногда врезаюсь в себя от жадности", 6)),
                    List.of(r("BoaKesha", 5, "a classic", "like on an old phone but prettier. golden strawberry is the best", 3),
                            r("Minty", 4, "", "swiping is comfy, but I keep hitting myself out of greed", 6))),
            new App("a:english", "Кото-школа", 1, 24, 0xFF2F7BF6, new int[] {2140, 260, 44, 9, 12},
                    "Английский с котом", "English with a cat",
                    "От первых слов до свободной речи: 96 тем, больше 2600 слов, истории, правила и мини-игры. Всё озвучено живым английским голосом. Успехи общие с компьютером.",
                    "An English course for Russian speakers: 96 topics, over 2600 words, stories, grammar and mini-games, all with a real English voice. Shared with your computer.",
                    List.of(r("Второгодник_Вова", 5, "получил пятёрку!", "учу в вагонетке по дороге к шахте", 1),
                            r("Мила", 4, "", "кот грустит, когда я ошибаюсь. учу, чтобы он не грустил", 5)),
                    List.of(r("VovaRepeats", 5, "got an A!", "I study in a minecart on my way to the mine", 1),
                            r("Mila", 4, "", "the cat gets sad when I make mistakes. I study so he won't be", 5))),
            new App("a:jigsaw", "Пиксель Плэй", 4, 9, 0xFFFF9C3C, new int[] {1980, 230, 40, 10, 12},
                    "Собери картинку", "Put the picture together",
                    "Пазлы из 36 картинок и твоих фото: от 12 до 150 кусочков. Тяни кусочек из лотка вверх. Пазл дня, столы друзей и воришка Мурр. Начатое на компьютере продолжается здесь.",
                    "Puzzles from 36 pictures and your own photos, 12 to 150 pieces. Drag a piece up from the tray. A daily puzzle, friends' tables and Murr the thief. Continue what you started on the computer.",
                    List.of(r("Кусочек", 5, "Щёлк!", "собираю в вагонетке. с лупой даже 150 нормально", 2),
                            r("Бабушка_Зина", 5, "", "внук прислал фото, собрала из него пазл", 4)),
                    List.of(r("LastPiece", 5, "Click!", "I play in a minecart. with the magnifier even 150 is fine", 2),
                            r("Granny_Zina", 5, "", "my grandson sent a photo and I made it a puzzle", 4))),
            new App("a:mines", "Пиксель Плэй", 4, 3, 0xFF4FB43F, new int[] {1730, 240, 48, 11, 16},
                    "Не разбуди котобомбу", "Don't wake the kitty bombs",
                    "Сапёр с котиками. Касание копает, долгое касание ставит флажок. Поля без угадываний, поле дня и пять тем. Начатое на компьютере продолжается здесь.",
                    "Minesweeper with cats. Tap to dig, hold to plant a flag. No-guess fields, a daily field and five themes. Continue what you started on the computer.",
                    List.of(r("Шахтёр_Боря", 5, "как в детстве", "только котики. играю в шахте в игру про шахту", 1),
                            r("Ксюша", 5, "Котик объясняет!", "нажала лампочку и наконец поняла, как играть", 3),
                            r("Криперёнок", 3, "", "бабах. бабах. ладно ещё раз", 8)),
                    List.of(r("Miner_Bob", 5, "like the old days", "but with cats. playing a mine game in a mine", 1),
                            r("Kate", 5, "The cat explains!", "tapped the bulb and finally got how to play", 3),
                            r("creeperling", 3, "", "boom. boom. ok one more", 8))),
            new App("a:sudoku", "Пиксель Плэй", 4, 3, 0xFFE0608C, new int[] {1540, 215, 39, 8, 12},
                    "Цифры, карандаш и котик", "Digits, a pencil and a cat",
                    "Четыре уровня и судоку дня, пометки, отмена и подсказки с объяснением. Можно играть картинками вместо цифр.",
                    "Four levels and a daily puzzle, notes, undo and hints that explain themselves. You can play with pictures instead of digits.",
                    List.of(r("Тётя_Люда", 5, "Каждое утро", "решаю судоку дня, пока плавится железо", 2),
                            r("Пиксель_Маша", 5, "рыбки вместо цифр", "включила картинки, и дочка тоже втянулась", 4)),
                    List.of(r("Aunt_Lucy", 5, "Every morning", "I do the daily one while my iron smelts", 2),
                            r("PixelMasha", 5, "fish instead of digits", "turned on pictures and my daughter got hooked too", 4))),
            new App("a:tiles", "Пиксель Плэй", 4, 2, 0xFF6A5CD8, new int[] {1610, 220, 44, 10, 13},
                    "Вырасти звёздного кота", "Raise the star cat",
                    "Смахивай поле: одинаковые коты обнимаются и превращаются в следующего. Котёнок, повар, пират, король… а кто последний? Партия общая с компьютером.",
                    "Swipe the board: matching cats hug and turn into the next one. Kitten, chef, pirate, king… and who comes last? The game is shared with your computer.",
                    List.of(r("Числовик", 5, "Король есть!", "собрал короля в шахтёрском лифте. остался звёздный", 1),
                            r("Мила", 5, "ещё разок и спать", "третий час говорю себе ещё разок", 4)),
                    List.of(r("NumberNerd", 5, "Got the king!", "made the king while riding a minecart. the star cat is next", 1),
                            r("Mila", 5, "one more and off to bed", "been saying one more for three hours", 4))),
            new App("a:sweets", "Пиксель Плэй", 4, 4, 0xFFF2688E, new int[] {1820, 250, 52, 13, 17},
                    "Три в ряд в кондитерской", "Match three in a bakery",
                    "Собирай сладости по три, запускай рыбок-ракет, взрывай торты и буди котят, которые уснули в коробках. Шестьдесят уровней и уровень дня.",
                    "Line up sweets, launch rocket fish, blow up cakes and wake kittens asleep in their boxes. Sixty levels plus a daily one.",
                    List.of(r("Пончик_Лена", 5, "две рыбки сразу", "поменяла местами две рыбки и поле просто исчезло. ору", 2),
                            r("Сладкоежка", 4, "", "после игры всегда хочется есть, но котята милые", 5)),
                    List.of(r("DonutLena", 5, "two fish at once", "swapped two fish and the board just vanished. screaming", 2),
                            r("SweetTooth", 4, "", "always makes me hungry, but the kittens are adorable", 5))),
            new App("a:cards", "Пиксель Плэй", 4, 3, 0xFF2E9A6C, new int[] {1480, 190, 33, 7, 9},
                    "Косынка, где короли — коты", "Solitaire with cat kings",
                    "Косынка с котами вместо валетов, дам и королей. Все расклады сходятся, есть отмена, подсказки, пасьянс дня, пять рубашек и четыре цвета стола.",
                    "Klondike with cats for jacks, queens and kings. Every deal can be won, with undo, hints, a daily deal, five card backs and four table colours.",
                    List.of(r("Дед_Пихто", 5, "как на старом компьютере", "в конце карты прыгают! чуть не прослезился", 3),
                            r("Ася", 5, "все сходятся", "проверила двадцать раз, правда сходятся", 6)),
                    List.of(r("OldTimer", 5, "just like the old PC", "the cards bounce at the end! nearly shed a tear", 3),
                            r("Asya", 5, "they all work out", "checked twenty times, they really do", 6))),
            new App("a:photos", "Paranoid Labs", 1, 5, 0xFFFF9F0A, new int[] {1390, 200, 41, 9, 11},
                    "Те же снимки, что на ПК", "Same photos as on your computer",
                    "Медиатека снимков фотоаппарата и снимков экрана, всегда та же, что на компьютере. Воспоминания, избранное, фильтры, обои из фото и маршрут к месту съёмки.",
                    "Your camera photos and screenshots, always the same as on the computer. Memories, favorites, filters, wallpapers from photos and directions to where a shot was taken.",
                    List.of(r("Фотолис", 5, "как на айфоне", "листаю пальцем, двойной тап увеличивает. сердечко ставлю лучшим", 2),
                            r("Мира", 5, "", "поставила селфи с котиком на обои телефона, стекло красиво размывается", 4)),
                    List.of(r("Photofox", 5, "just like an iPhone", "swipe through, double tap to zoom. hearts on the best ones", 2),
                            r("Mira", 5, "", "put a selfie with my cat on the phone wallpaper, the glass blurs nicely", 4))),
            new App("a:store", "Paranoid Labs", 3, 5, 0xFF0A84FF, new int[] {402, 61, 12, 3, 4},
                    "Здесь всё начинается", "Where it all starts",
                    "Магазин приложений телефона. Всё бесплатно и работает без интернета.",
                    "The phone's app store. Everything is free and works offline.",
                    List.of(), List.of()),
            new App("a:settings", "Paranoid Labs", 3, 3, 0xFF8E8E93, new int[] {512, 70, 14, 3, 6},
                    "Сделай телефон своим", "Make the phone yours",
                    "Обои, тема, Liquid Glass, яркость, звуки и экран «Домой».",
                    "Wallpaper, theme, Liquid Glass, brightness, sounds and the Home Screen.",
                    List.of(), List.of())).filter(a -> PhonePrefs.known(a.id)).toList();

    static App find(String id) {
        for (App a : APPS) if (a.id.equals(id)) return a;
        return null;
    }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private enum Page { TODAY, APPS, DETAIL }

    private final String color;
    private final PhoneOs os;
    private final List<Hit> hits = new ArrayList<>();
    private Page page = Page.TODAY, back = Page.TODAY;
    private App detail;
    private long pageAt;
    private boolean forward = true;
    private float scroll, target, max;
    private boolean pressed, moved;
    private int pressY;
    private float scrollStart;
    /** Шапка: её низ и с какого номера в hits идут её кнопки (под шапкой содержимое не нажимается). */
    private int headerBottom = TOP, headerHits;
    /** Загрузки: id → {начало, длительность} в нс. */
    private final Map<String, long[]> downloads = new HashMap<>();

    PhoneStore(String color, PhoneOs os) {
        this.color = color;
        this.os = os;
    }

    private PhonePrefs.P prefs() {
        return PhonePrefs.get(color);
    }

    // ------------------------------------------------------------------ загрузки
    private float progress(String id) {
        long[] d = downloads.get(id);
        if (d == null) return -1;
        return Math.max(0, Math.min(1, (System.nanoTime() - d[0]) / (float) d[1]));
    }

    private void get(App a) {
        if (PhonePrefs.installed(prefs(), a.id) || downloads.containsKey(a.id)) return;
        long dur = (long) ((1.4 + Math.min(2.6, a.size * 0.22)) * 1e9);
        downloads.put(a.id, new long[] {System.nanoTime(), dur});
        PhoneOs.click(1.5F);
    }

    private void cancel(String id) {
        if (downloads.remove(id) != null) PhoneOs.click(0.9F);
    }

    /** Из кадра телефона: докачанное — ставим (даже если магазин закрыт). */
    void tick() {
        if (downloads.isEmpty()) return;
        var it = downloads.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (System.nanoTime() - e.getValue()[0] < e.getValue()[1]) continue;
            it.remove();
            PhonePrefs.install(prefs(), e.getKey());
            String name = PhoneHome.name(e.getKey());
            Notifs.PHONE.add(PhoneHome.appIcon(e.getKey()), tr("os.retrotech.app.store"), name, tr("os.retrotech.store.installed"), null);
        }
    }

    /** Открыть страницу приложения (из значка, которого ещё нет). */
    void show(String id) {
        App a = find(id);
        if (a == null) return;
        detail = a;
        back = page == Page.DETAIL ? back : page;
        page = Page.DETAIL;
        pageAt = System.nanoTime() - 1_000_000_000L;
        scroll = target = 0;
    }

    private void go(Page p, boolean fwd) {
        if (p == Page.DETAIL) back = page;
        page = p;
        forward = fwd;
        pageAt = System.nanoTime();
        scroll = target = 0;
        PhoneOs.click(1.3F);
    }

    private void open(App a) {
        detail = a;
        go(Page.DETAIL, true);
    }

    @Override
    public boolean back() {
        if (page != Page.DETAIL) return false;
        go(back, false);
        return true;
    }

    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        fill(g, 0, 0, W, H, Theme.BG);
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
        int bottom = page == Page.DETAIL ? H : H - BAR;
        int y0 = page == Page.DETAIL ? TOP + 14 : TOP + 1, y = y0 - Math.round(scroll), start = y;
        int imx = my < bottom ? mx : -999;
        g.pose().pushPose();
        g.pose().translate(Math.round((forward ? 16 : -16) * (1 - in)), 0, 0);
        try {
            y = switch (page) {
                case TODAY -> today(g, y, imx, my);
                case APPS -> apps(g, y, imx, my);
                case DETAIL -> detail(g, y, imx, my);
            };
        } finally {
            g.pose().popPose();
        }
        max = Math.max(0, y - start - (bottom - 4 - y0));
        target = Math.max(0, Math.min(max, target));
        fill(g, 0, 0, W, TOP, Theme.BG);
        headerHits = hits.size();
        headerBottom = page == Page.DETAIL ? TOP + 14 : scroll > 18 ? TOP + 11 : TOP;
        if (page == Page.DETAIL) {
            fill(g, 0, TOP, W, 14, Theme.BG);
            boolean ob = in(0, TOP, 60, 11, mx, my);
            int c = ob ? Theme.mix(BLUE, Theme.BG, 0.35F) : BLUE;
            glyph(g, OsAtlas.G_CHEV_L, 4, TOP + 3, c);
            text(g, tr("os.retrotech.phone.msg.back"), 11, TOP + 3, c, false, 40);
            hits.add(new Hit(0, TOP, 60, 12, this::back));
            if (scroll > 30 && detail != null) {                       // маленький значок и кнопка в шапке, как в iOS
                button(g, detail, W - 6, TOP + 1, mx, my, true);
            }
            if (scroll > 2) fill(g, 0, TOP + 14, W, 1, Theme.SEP);
        } else {
            if (scroll > 18) {
                fill(g, 0, TOP, W, 11, Theme.BG2);
                textCentered(g, tr(page == Page.TODAY ? "os.retrotech.phone.store.today" : "os.retrotech.phone.store.apps"), W / 2, TOP + 2, Theme.TEXT, true, W - 20);
                fill(g, 0, TOP + 11, W, 1, Theme.SEP);
            }
            tabBar(g, mx, my);
        }
    }

    /** Значок приложения в магазине — всегда цветной: на белом фоне стекла не видно. */
    private static void icon(GuiGraphics g, String id, int x, int y, float scale) {
        com.retrotech.client.os.Glass.plainIcon(g, PhoneHome.appIcon(id), x, y, scale);
    }

    private void tabBar(GuiGraphics g, int mx, int my) {
        int y = H - BAR;
        fill(g, 0, y, W, BAR, Theme.BG2);
        fill(g, 0, y, W, 1, Theme.SEP);
        tab(g, 0, y, OsAtlas.G_STAR, page == Page.TODAY, mx, my, () -> {
            if (page != Page.TODAY) go(Page.TODAY, false);
        });
        tab(g, W / 2, y, OsAtlas.G_GRID, page == Page.APPS, mx, my, () -> {
            if (page != Page.APPS) go(Page.APPS, true);
        });
    }

    private void tab(GuiGraphics g, int x, int y, com.retrotech.client.os.Sprite icon, boolean on, int mx, int my, Runnable r) {
        int w = W / 2;
        boolean over = in(x, y, w, BAR, mx, my);
        if (on) pill(g, x + w / 2 - 14, y + 4, 28, 12, Theme.alpha(BLUE, 0x26));
        else if (over) pill(g, x + w / 2 - 14, y + 4, 28, 12, Theme.HOVER);
        glyphCentered(g, icon, x + w / 2, y + 10, on ? BLUE : Theme.TEXT3);
        hits.add(new Hit(x, y, w, BAR, r));
    }

    private int bigTitle(GuiGraphics g, String s, int y, boolean face) {
        text(g, s, 7, y + 3, Theme.TEXT, true, W - 30);
        if (face) {
            var p = Minecraft.getInstance().player;
            if (p != null) {
                disc(g, W - 19, y + 1, 13, Theme.CONTROL);
                playerFace(g, p.getSkin(), W - 17, y + 3, 9);
            }
        }
        return y + 18;
    }

    // ------------------------------------------------------------------ «Сегодня»
    private int today(GuiGraphics g, int y, int mx, int my) {
        LocalDate d = LocalDate.now();
        Locale loc = ru() ? Locale.forLanguageTag("ru") : Locale.ENGLISH;
        String date = d.getDayOfWeek().getDisplayName(TextStyle.FULL, loc) + ", " + d.format(DateTimeFormatter.ofPattern("d MMMM", loc));
        if (width(date.toUpperCase(loc), false) > W - 14)                        // «Wednesday, 30 September» — день недели короче
            date = d.getDayOfWeek().getDisplayName(TextStyle.SHORT, loc) + ", " + d.format(DateTimeFormatter.ofPattern("d MMMM", loc));
        text(g, date.toUpperCase(loc), 7, y + 2, Theme.TEXT3, false, W - 14);
        y = bigTitle(g, tr("os.retrotech.phone.store.today"), y + 9, true);
        // приложение дня: меняется каждый день, сначала из тех, что ещё не стоят
        List<App> pool = new ArrayList<>();
        for (App a : APPS) if (!PhonePrefs.BUILTIN.contains(a.id)) pool.add(a);
        List<App> fresh = new ArrayList<>();
        for (App a : pool) if (!PhonePrefs.installed(prefs(), a.id)) fresh.add(a);
        List<App> from = fresh.isEmpty() ? pool : fresh;
        App day = from.get(Math.floorMod(d.getDayOfYear(), from.size()));
        y = feature(g, day, y, mx, my);
        y += 8;
        // «Самое нужное»: три других
        List<App> must = new ArrayList<>(pool);
        must.remove(day);
        int rh = 24, n = Math.min(3, must.size());
        rect(g, 6, y, W - 12, 15 + n * rh + 3, 8, Theme.CARD);
        text(g, tr("os.retrotech.phone.store.must"), 11, y + 5, Theme.TEXT, true, W - 22);
        int ry = y + 15;
        for (int i = 0; i < n; i++) {
            appRow(g, must.get(i), 6, ry, W - 12, rh, mx, my, i < n - 1);
            ry += rh;
        }
        y = ry + 3 + 10;
        text(g, tr("os.retrotech.phone.store.footer"), 7, y, Theme.TEXT3, false, W - 14);
        return y + 12;
    }

    private int feature(GuiGraphics g, App a, int y, int mx, int my) {
        int x = 6, w = W - 12, h = 86;
        boolean over = in(x, y, w, h, mx, my);
        int top = a.accent, bottom = Theme.mix(a.accent, 0xFF000000, 0.35F);
        int[] c = corner(8);
        for (int i = 0; i < h; i++) {
            int cut = i < c.length ? c[i] : i >= h - c.length ? c[h - 1 - i] : 0;
            fill(g, x + cut, y + i, w - 2 * cut, 1, Theme.mix(top, bottom, i / (float) h));
        }
        // пиксельный узор: крупные полупрозрачные клетки
        for (int i = 0; i < 6; i++) fill(g, x + w - 44 + (i % 3) * 13, y + 18 + (i / 3) * 13, 11, 11, 0x14FFFFFF);
        rect(g, x + w - 38, y + 25, 28, 28, 7, 0x26000000);
        icon(g, a.id, x + w - 38, y + 22, 1);
        text(g, tr("os.retrotech.phone.store.aotd"), x + 6, y + 6, 0xCCFFFFFF, true, w - 12);
        text(g, PhoneHome.name(a.id), x + 6, y + 18, Theme.WHITE, true, w - 50);
        List<String> tag = Wrap.clamp(a.tag(), w - 50, false, 3);
        for (int i = 0; i < tag.size(); i++) text(g, tag.get(i), x + 6, y + 29 + i * 9, 0xE6FFFFFF, false, w - 50);
        hits.add(new Hit(x, y, w, h, () -> open(a)));
        button(g, a, x + w - 6, y + h - 16, mx, my, true);
        if (over) outline(g, x, y, w, h, 8, 0x40FFFFFF);
        return y + h;
    }

    // ------------------------------------------------------------------ «Приложения»
    private int apps(GuiGraphics g, int y, int mx, int my) {
        y = bigTitle(g, tr("os.retrotech.phone.store.apps"), y, true);
        int rh = 24;
        List<App> list = new ArrayList<>();
        for (App a : APPS) if (!PhonePrefs.BUILTIN.contains(a.id)) list.add(a);
        for (App a : APPS) if (PhonePrefs.BUILTIN.contains(a.id)) list.add(a);
        rect(g, 6, y, W - 12, list.size() * rh, 8, Theme.CARD);
        for (int i = 0; i < list.size(); i++) appRow(g, list.get(i), 6, y + i * rh, W - 12, rh, mx, my, i < list.size() - 1);
        return y + list.size() * rh + 8;
    }

    /** Строка приложения: значок, название, категория, круглая кнопка (загрузить / кольцо / открыть). */
    private void appRow(GuiGraphics g, App a, int x, int y, int w, int rh, int mx, int my, boolean sep) {
        if (y + rh < TOP || y > H) return;
        if (in(x, y, w - 20, rh, mx, my)) fill(g, x, y + 1, w, rh - 2, Theme.HOVER);
        icon(g, a.id, x + 5, y + 3, 18 / 28F);
        text(g, PhoneHome.name(a.id), x + 28, y + 4, Theme.TEXT, true, w - 47);
        boolean builtin = PhonePrefs.BUILTIN.contains(a.id);
        String sub = builtin ? tr("os.retrotech.store.builtin") : tr("os.retrotech.phone.store.cat" + a.cat);
        text(g, sub, x + 28, y + 13, Theme.TEXT3, false, w - 52);
        if (sep) fill(g, x + 28, y + rh - 1, w - 28, 1, Theme.SEP);
        hits.add(new Hit(x, Math.max(y, TOP), w - 20, rh, () -> open(a)));
        roundButton(g, a, x + w - 18, y + (rh - 13) / 2, mx, my);
    }

    /** Круглая кнопка в строке списка. */
    private void roundButton(GuiGraphics g, App a, int x, int y, int mx, int my) {
        boolean inst = PhonePrefs.installed(prefs(), a.id);
        float p = progress(a.id);
        boolean over = in(x - 2, y - 2, 17, 17, mx, my);
        if (p >= 0) {
            ring(g, x, y, p);
            hits.add(new Hit(x - 2, y - 2, 17, 17, () -> cancel(a.id)));
        } else if (inst) {
            disc(g, x, y, 13, over ? Theme.CONTROL2 : Theme.CONTROL);
            glyphCentered(g, OsAtlas.G_CHEV_R, x + 7, y + 6, BLUE);
            hits.add(new Hit(x - 2, y - 2, 17, 17, () -> launch(a)));
        } else {
            disc(g, x, y, 13, over ? Theme.alpha(BLUE, 0x40) : Theme.alpha(BLUE, 0x26));
            glyphCentered(g, OsAtlas.G_DOWN, x + 6, y + 6, BLUE);
            hits.add(new Hit(x - 2, y - 2, 17, 17, () -> get(a)));
        }
    }

    /** Кольцо загрузки 13 px со «стоп» в середине. */
    private static void ring(GuiGraphics g, int x, int y, float p) {
        int cx = x + 6, cy = y + 6;
        for (int i = 0; i < 32; i++) {
            double ang = i / 32.0 * Math.PI * 2;
            int px = cx + (int) Math.round(Math.sin(ang) * 5.5), py = cy - (int) Math.round(Math.cos(ang) * 5.5);
            fill(g, px, py, 1, 1, i / 32F <= p ? BLUE : Theme.CONTROL2);
        }
        fill(g, cx - 1, cy - 1, 3, 3, BLUE);
    }

    private void launch(App a) {
        PhoneOs.click(1.3F);
        os.launchFromStore(a.id);
    }

    /** Кнопка-«пилюля» (Загрузить / Открыть / кольцо), прижатая правым краем к right. */
    private void button(GuiGraphics g, App a, int right, int y, int mx, int my, boolean onColor) {
        boolean inst = PhonePrefs.installed(prefs(), a.id);
        float p = progress(a.id);
        if (p >= 0) {
            ring(g, right - 13, y - 1, p);
            hits.add(new Hit(right - 16, y - 3, 19, 17, () -> cancel(a.id)));
            return;
        }
        String s = tr(inst ? "os.retrotech.store.open" : "os.retrotech.store.get");
        int w = width(s, true) + 10, x = right - w;
        boolean over = in(x, y, w, 11, mx, my);
        int bg = onColor && page != Page.DETAIL ? (over ? 0xFFFFFFFF : 0xF2FFFFFF) : over ? Theme.mix(BLUE, 0xFF000000, 0.15F) : BLUE;
        int fg = onColor && page != Page.DETAIL ? BLUE : Theme.WHITE;
        if (page == Page.DETAIL && inst) {
            bg = over ? Theme.CONTROL2 : Theme.CONTROL;
            fg = BLUE;
        }
        pill(g, x, y, w, 11, bg);
        text(g, s, x + 5, y + 2, fg, true, w - 8);
        hits.add(new Hit(x - 2, y - 2, w + 4, 15, () -> {
            if (inst) launch(a);
            else get(a);
        }));
    }

    // ------------------------------------------------------------------ страница приложения
    private int detail(GuiGraphics g, int y, int mx, int my) {
        App a = detail;
        if (a == null) return y;
        boolean builtin = PhonePrefs.BUILTIN.contains(a.id);
        icon(g, a.id, 7, y + 2, 32 / 28F);
        text(g, PhoneHome.name(a.id), 45, y + 3, Theme.TEXT, true, W - 51);
        text(g, com.retrotech.client.os.apps.StoreData.dev(a.dev), 45, y + 12, Theme.TEXT3, false, W - 51);
        button(g, a, W - 6, y + 23, mx, my, false);
        y += 42;
        fill(g, 7, y, W - 14, 1, Theme.SEP);
        // три колонки: рейтинг, размер, возраст
        int cw = (W - 14) / 3;
        String[] vals = {String.format(Locale.ROOT, "%.1f", a.rating()), String.valueOf(a.size), "4+"};
        String[] subs = {"", tr("os.retrotech.store.f.mb"), tr("os.retrotech.phone.store.years")};
        for (int i = 0; i < 3; i++) {
            int cx = 7 + i * cw + cw / 2;
            textCentered(g, vals[i], cx, y + 5, Theme.TEXT2, true, cw - 2);
            if (i == 0) stars(g, cx - 14, y + 16, a.rating(), 0xFFFF9F0A, false);
            else textCentered(g, subs[i], cx, y + 15, Theme.TEXT3, false, cw - 2);
            if (i > 0) fill(g, 7 + i * cw, y + 5, 1, 16, Theme.SEP);
        }
        y += 26;
        fill(g, 7, y, W - 14, 1, Theme.SEP);
        y += 6;
        // «скриншоты»: три маленьких экрана в цветах приложения
        for (int i = 0; i < 3; i++) shot(g, a, 7 + i * 38, y, i);
        y += 66;
        for (String l : Wrap.lines(a.desc(), W - 14, false)) {
            text(g, l, 7, y, Theme.TEXT, false, W - 14);
            y += 9;
        }
        y += 6;
        if (!a.reviews().isEmpty()) {
            text(g, tr("os.retrotech.phone.store.reviews"), 7, y, Theme.TEXT, true, W - 14);
            y += 11;
            textBig(g, String.format(Locale.ROOT, "%.1f", a.rating()), 7, y, Theme.TEXT, 2, true, 40);
            text(g, tr("os.retrotech.store.of5"), 7, y + 16, Theme.TEXT3, true, 40);
            bars(g, a, 46, y + 1);
            String n = tr("os.retrotech.phone.store.n", a.ratings());
            text(g, n, W - 7 - Math.min(76, width(n, false)), y + 22, Theme.TEXT3, false, 76);
            y += 33;
            for (Rev r : a.reviews()) y = review(g, r, y) + 5;
        }
        if (!builtin && PhonePrefs.installed(prefs(), a.id)) {
            boolean ov = in(6, y, W - 12, 15, mx, my);
            rect(g, 6, y, W - 12, 15, 6, ov ? Theme.HOVER : Theme.CARD);
            textCentered(g, tr("os.retrotech.phone.store.remove"), W / 2, y + 4, 0xFFFF3B30, false, W - 14);
            hits.add(new Hit(6, y, W - 12, 15, () -> {
                PhonePrefs.uninstall(prefs(), a.id);
                PhoneOs.click(1.0F);
            }));
            y += 21;
        }
        return y + 4;
    }

    private static void bars(GuiGraphics g, App a, int x, int y) {
        int total = Math.max(1, a.ratings()), bw = W - 7 - x;
        for (int i = 0; i < 5; i++) {
            int by = y + i * 4;
            fill(g, x, by, bw, 2, Theme.CONTROL);
            fill(g, x, by, Math.max(1, Math.round(bw * a.dist[i] / (float) total)), 2, Theme.TEXT3);
        }
    }

    private int review(GuiGraphics g, Rev r, int y) {
        List<String> lines = Wrap.clamp(r.text, W - 22, false, 4);
        int h = 28 + lines.size() * 9 + (r.title.isEmpty() ? 0 : 11);
        rect(g, 6, y, W - 12, h, 6, Theme.CARD);
        String title = r.title.isEmpty() ? r.nick : r.title;
        text(g, title, 11, y + 4, Theme.TEXT, true, W - 22);
        int sw = stars(g, 11, y + 14, r.stars, 0xFFFF9F0A, true);
        textRight(g, tr("os.retrotech.nc.days", r.days), W - 11, y + 14, Theme.TEXT3, false, W - 27 - sw);
        if (!r.title.isEmpty()) text(g, r.nick, 11, y + h - 12, Theme.TEXT3, false, W - 22);
        for (int i = 0; i < lines.size(); i++) text(g, lines.get(i), 11, y + 25 + i * 9, Theme.TEXT, false, W - 22);
        return y + h;
    }

    /** Схематичный экран приложения в его цветах. */
    private static void shot(GuiGraphics g, App a, int x, int y, int k) {
        int w = 34, h = 60;
        rect(g, x, y, w, h, 5, Theme.dark ? 0xFF1C1C1E : 0xFFF2F2F7);
        if (a.id.equals("a:english")) {
            com.retrotech.client.english.Showcase.phone(g, k, x + 1, y + 1, w - 2, h - 2);
            outline(g, x, y, w, h, 5, Theme.SEP);
            return;
        }
        if (a.id.equals("a:jigsaw")) {
            com.retrotech.client.jigsaw.Showcase.phone(g, k, x + 1, y + 1, w - 2, h - 2);
            outline(g, x, y, w, h, 5, Theme.SEP);
            return;
        }
        int play = List.of("a:tiles", "a:sweets", "a:cards").indexOf(a.id);
        if (play >= 0) {
            com.retrotech.client.puzzle.StoreShots.pocket(g, play, k, x + 1, y + 1, w - 2, h - 2);
            outline(g, x, y, w, h, 5, Theme.SEP);
            return;
        }
        if (a.id.equals("a:mines") || a.id.equals("a:sudoku")) {
            com.retrotech.client.puzzle.StoreShots.phone(g, a.id.equals("a:mines"), k, x + 1, y + 1, w - 2, h - 2);
            outline(g, x, y, w, h, 5, Theme.SEP);
            return;
        }
        outline(g, x, y, w, h, 5, Theme.SEP);
        int acc = a.accent;
        fill(g, x + 4, y + 5, 14, 3, Theme.TEXT2);
        switch (a.id) {
            case "a:msgs" -> {
                rect(g, x + 4, y + 13, 18, 7, 3, Theme.CONTROL2);
                rect(g, x + w - 22, y + 23, 18, 7, 3, acc);
                rect(g, x + 4, y + 33, 14, 7, 3, Theme.CONTROL2);
                rect(g, x + w - 18 - k * 2, y + 43, 14 + k * 2, 7, 3, acc);
            }
            case "a:music" -> {
                rect(g, x + 7, y + 12, 20, 20, 3, acc);
                fill(g, x + 7, y + 36, 20, 2, Theme.TEXT2);
                fill(g, x + 10, y + 41, 14, 1, Theme.TEXT3);
                fill(g, x + 5, y + 48, 24, 1, Theme.CONTROL2);
                fill(g, x + 5, y + 48, 8 + k * 5, 1, acc);
            }
            case "a:bank" -> {
                rect(g, x + 4, y + 12, w - 8, 16, 3, acc);
                fill(g, x + 7, y + 20, 12, 3, 0xCCFFFFFF);
                for (int i = 0; i < 3; i++) fill(g, x + 4, y + 33 + i * 7, w - 8, 4, Theme.CONTROL);
            }
            case "a:taxi" -> {
                rect(g, x + 4, y + 12, w - 8, 18, 3, Theme.CONTROL);
                for (int i = 0; i < 3; i++) fill(g, x + 4, y + 16 + i * 5, w - 8, 1, 0xFFFFFFFF);
                rect(g, x + 8 + k * 6, y + 18, 7, 4, 1, acc);
                for (int i = 0; i < 3; i++) {
                    rect(g, x + 4, y + 34 + i * 7, 5, 5, 1, i == k ? acc : Theme.CONTROL2);
                    fill(g, x + 11, y + 36 + i * 7, 14, 2, Theme.TEXT3);
                }
            }
            case "a:cars" -> {
                rect(g, x + 4, y + 12, w - 8, 20, 3, Theme.CONTROL);
                int c = k == 0 ? 0xFFE05852 : k == 1 ? 0xFFFABE48 : 0xFF68B0DE;
                rect(g, x + 10, y + 17, 12, 5, 2, c);
                rect(g, x + 7, y + 20, 18, 6, 2, c);
                rect(g, x + 9, y + 24, 5, 5, 2, 0xFF3A3642);
                rect(g, x + 18, y + 24, 5, 5, 2, 0xFF3A3642);
                for (int i = 0; i < 4; i++) rect(g, x + 4 + i * 6, y + 36, 5, 5, 1, new int[] {0xFFE05852, 0xFFFABE48, 0xFF68B0DE, 0xFFF0ECE2}[i]);
                rect(g, x + 4, y + 46, w - 8, 7, 2, acc);
            }
            case "a:notes" -> {
                for (int i = 0; i < 5; i++) {
                    outline(g, x + 4, y + 13 + i * 8, 4, 4, 2, acc);
                    fill(g, x + 11, y + 14 + i * 8, 12 + (i * 7 + k * 3) % 9, 2, Theme.TEXT3);
                }
            }
            default -> {
                for (int i = 0; i < 4; i++) {
                    disc(g, x + 4, y + 13 + i * 10, 6, acc);
                    fill(g, x + 13, y + 15 + i * 10, 16, 2, Theme.TEXT3);
                }
            }
        }
    }

    // ------------------------------------------------------------------ касания
    @Override
    public void press(int x, int y) {
        pressed = true;
        moved = false;
        pressY = y;
        scrollStart = target;
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved && y >= TOP) {
            int from = y < headerBottom ? headerHits : 0;
            for (int i = hits.size() - 1; i >= from; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    break;
                }
            }
        }
        pressed = false;
    }

    @Override
    public void scroll(double delta) {
        target = Math.max(0, Math.min(max, target - (float) delta * 14));
    }
}
