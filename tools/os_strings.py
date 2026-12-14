# ParanoidOS strings: S(key, ru, en, max_px, bold). Executed by gen_os.py; each string must fit its box
# (max_px = the narrowest place the string is drawn, in OS pixels = Minecraft font pixels).

S("os.retrotech.name", "ParanoidOS", "ParanoidOS", 170, True)
S("os.retrotech.version", "Версия 3.1 «Груша»", "Version 3.1 “Pear”", 170)

# ---- shell: menu bar, menus, dock, control centre
S("os.retrotech.shell.desktop", "Рабочий стол", "Desktop", 200, True)
S("os.retrotech.shell.day", "День %s", "Day %s", 80)
S("os.retrotech.shell.about", "Об этом компьютере", "About This Computer", 140)
S("os.retrotech.shell.settings", "Настройки…", "Settings…", 140)
S("os.retrotech.shell.folder_open", "Папка с музыкой", "Music Folder", 140)
S("os.retrotech.shell.shutdown", "Выключить…", "Shut Down…", 140)
S("os.retrotech.shell.minimize", "Свернуть", "Minimize", 140)
S("os.retrotech.shell.quit", "Закрыть «%s»", "Quit %s", 160)
S("os.retrotech.shell.folder", "Музыка (папка)", "Music folder", 120)
S("os.retrotech.cc.theme", "Тема", "Theme", 40, True)
S("os.retrotech.cc.crt", "ЭЛТ", "CRT", 40, True)
S("os.retrotech.cc.on", "Вкл.", "On", 40)
S("os.retrotech.cc.off", "Выкл.", "Off", 40)
S("os.retrotech.cc.display", "Экран", "Display", 120, True)
S("os.retrotech.cc.sound", "Звук", "Sound", 120, True)

# ---- desktop widgets
S("os.retrotech.weather.clear", "Ясно", "Clear", 82)
S("os.retrotech.weather.night", "Ночь, ясно", "Clear night", 82)
S("os.retrotech.weather.rain", "Дождь", "Rain", 58)
S("os.retrotech.weather.snow", "Снег", "Snow", 58)
S("os.retrotech.weather.thunder", "Гроза", "Storm", 58)
S("os.retrotech.weather.hl", "%2$s … %1$s", "%2$s … %1$s", 82)
S("os.retrotech.widget.day", "ДЕНЬ", "DAY", 58, True)
S("os.retrotech.widget.daytime", "Светло", "Daytime", 58)
S("os.retrotech.widget.night", "Ночь", "Night", 58)
S("os.retrotech.widget.music", "МУЗЫКА", "MUSIC", 112, True)
S("os.retrotech.widget.playing", "СЕЙЧАС ИГРАЕТ", "NOW PLAYING", 112, True)
S("os.retrotech.widget.tap", "Нажми и выбери", "Click to choose", 112)
for k, ru, en in (("full", "Полнолуние", "Full moon"), ("waning_gibbous", "Убывает", "Waning"), ("third_quarter", "Четверть", "Last qtr"),
                  ("waning_crescent", "Старый серп", "Crescent"), ("new", "Новолуние", "New moon"), ("waxing_crescent", "Молодой серп", "Crescent"),
                  ("first_quarter", "Четверть", "First qtr"), ("waxing_gibbous", "Растёт", "Waxing")):
    S(f"os.retrotech.moon.{k}", ru, en, 72)

# ---- shops
S("os.retrotech.shop.food", "Доставка еды", "Food Delivery", 200, True)
S("os.retrotech.shop.tools", "Инструменты", "Tools", 200, True)
S("os.retrotech.shop.food.kicker", "ХИТ НЕДЕЛИ", "BEST SELLER", 180, True)
S("os.retrotech.shop.food.title", "Целый торт", "Whole cake", 100, True)       # drawn 2x: 200 px
S("os.retrotech.shop.food.sub", "Свежий, всего за 1 изумруд", "Fresh, just 1 emerald", 200)
S("os.retrotech.shop.tools.kicker", "НОВИНКА", "NEW", 180, True)
S("os.retrotech.shop.tools.title", "Незерит", "Netherite", 100, True)
S("os.retrotech.shop.tools.sub", "Лучший меч в каталоге", "The best sword we sell", 200)
S("os.retrotech.shop.add", "В корзину", "Add to cart", 120, True)
S("os.retrotech.shop.nav.home", "Главная", "Home", 56)
S("os.retrotech.shop.nav.catalog", "Каталог", "Catalog", 56)
S("os.retrotech.shop.nav.cart", "Корзина", "Cart", 56)
S("os.retrotech.shop.wallet", "Кошелёк", "Wallet", 56, True)
S("os.retrotech.shop.categories", "Категории", "Categories", 200, True)
S("os.retrotech.shop.popular", "Популярное", "Popular", 200, True)
S("os.retrotech.shop.all", "Все", "See all", 60)
S("os.retrotech.shop.everything", "Все", "All", 56)
S("os.retrotech.shop.pcs", "%s шт.", "%s pcs", 60)
S("os.retrotech.shop.dur", "Прочн. %s", "Dur. %s", 60)       # %s up to 4 digits
S("os.retrotech.shop.added", "В корзине: %s", "Added: %s", 127)
S("os.retrotech.shop.done", "Доставлено!", "Delivered!", 96, True)
S("os.retrotech.shop.done2", "Загляни в инвентарь", "Check your inventory", 127)
S("os.retrotech.shell.now", "сейчас", "now", 40)
S("os.retrotech.shop.empty", "Корзина пуста", "Your cart is empty", 188, True)
S("os.retrotech.shop.empty2", "Загляни в каталог", "Browse the catalog", 188)
S("os.retrotech.shop.total", "Итого", "Total", 84, True)
S("os.retrotech.shop.have", "есть %s", "have %s", 50)
S("os.retrotech.shop.free", "Бесплатно", "Free (creative)", 84)
S("os.retrotech.shop.poor", "Не хватает", "Not enough", 84)
S("os.retrotech.shop.checkout", "Оформить", "Checkout", 78, True)
S("os.retrotech.shop.ok", "Готово!", "Done!", 78, True)
S("os.retrotech.shop.fail", "Не хватает", "Not enough", 78, True)
S("os.retrotech.shop.note1", "Оплата из рюкзака", "Paid from inventory", 106)
S("os.retrotech.shop.note2", "Товар сразу в руки", "Delivered instantly", 106)
for k, ru, en in (("lunch", "Обед", "Lunch"), ("meat", "Мясо", "Meat"), ("fish", "Рыба", "Fish"), ("cakes", "Сладкое", "Sweets"),
                  ("pickaxes", "Кирки", "Picks"), ("swords", "Мечи", "Swords"), ("axes", "Топоры", "Axes"), ("bows", "Луки", "Bows")):
    S(f"os.retrotech.cat.{k}", ru, en, 56, True)      # segmented control cell: 312 / 5 - 4
ITEMS = [("bread", "Хлеб", "Bread"), ("cookie", "Печенье", "Cookies"), ("melon_slice", "Арбуз", "Melon"),
         ("cooked_beef", "Стейк", "Steak"), ("cooked_porkchop", "Свинина", "Porkchop"), ("cooked_chicken", "Курица", "Chicken"),
         ("cooked_salmon", "Лосось", "Salmon"), ("cooked_cod", "Треска", "Cod"), ("rabbit_stew", "Рагу", "Stew"), ("dried_kelp", "Нори", "Kelp"),
         ("cake", "Торт", "Cake"), ("pumpkin_pie", "Пирог", "Pie"),
         ("stone_pickaxe", "Кам. кирка", "Stone pick"), ("iron_pickaxe", "Жел. кирка", "Iron pick"), ("diamond_pickaxe", "Алм. кирка", "Dia. pick"),
         ("stone_sword", "Кам. меч", "Stone sword"), ("iron_sword", "Жел. меч", "Iron sword"), ("diamond_sword", "Алм. меч", "Dia. sword"),
         ("stone_axe", "Кам. топор", "Stone axe"), ("iron_axe", "Жел. топор", "Iron axe"), ("diamond_axe", "Алм. топор", "Dia. axe"),
         ("bow", "Лук", "Bow"), ("crossbow", "Арбалет", "Crossbow"), ("arrow", "Стрелы", "Arrows"), ("netherite_sword", "Незер. меч", "Neth. sword")]
for item, ru, en in ITEMS:
    S(f"os.retrotech.item.{item}", ru, en, 62)   # card name (62 px); catalog tiles are 54 px and fit() trims there

# ---- music
S("os.retrotech.app.music", "Музыка", "Music", 200, True)
S("os.retrotech.music.library", "Медиатека", "Library", 90, True)
for k, (ru, en) in enumerate((("Главная", "Home"), ("Альбомы", "Albums"), ("Исполнители", "Artists"), ("Песни", "Songs"))):
    S(f"os.retrotech.music.nav{k}", ru, en, 77)
S("os.retrotech.music.playlists", "Плейлисты", "Playlists", 70, True)
S("os.retrotech.music.noplaylists", "Пока пусто", "None yet", 90)
S("os.retrotech.music.now", "СЕЙЧАС ИГРАЕТ", "NOW PLAYING", 200, True)
S("os.retrotech.music.paused", "НА ПАУЗЕ", "PAUSED", 120, True)
S("os.retrotech.music.upnext", "Далее", "Up Next", 80, True)
S("os.retrotech.music.open_now", "Открыть плеер", "Open Player", 100)
S("os.retrotech.music.mine", "Моя музыка", "My music", 100, True)
S("os.retrotech.music.none", "Нет музыки", "No music", 100, True)
S("os.retrotech.music.stats", "%s треков · %s альбомов", "%s tracks · %s albums", 200)
S("os.retrotech.music.count", "Треков: %s · исполнителей: %s · плейлистов: %s", "%s tracks · %s artists · %s playlists", 288)
S("os.retrotech.music.play", "Слушать", "Play", 90, True)
S("os.retrotech.music.pause", "Пауза", "Pause", 90, True)
S("os.retrotech.music.shuffle", "Перемешать", "Shuffle", 90, True)
S("os.retrotech.music.open", "Открыть папку", "Open folder", 120, True)
S("os.retrotech.music.all", "Все треки медиатеки", "Every track in your library", 214)
S("os.retrotech.music.folder", "Подпапка paranoid/music", "A paranoid/music subfolder", 214)
S("os.retrotech.music.playlist", "Плейлист", "Playlist", 214, True)
S("os.retrotech.music.album", "Альбом", "Album", 214, True)
S("os.retrotech.music.artist", "Исполнитель", "Artist", 214, True)
S("os.retrotech.music.albums", "Альбомы", "Albums", 100, True)
S("os.retrotech.music.artists", "Исполнители", "Artists", 100, True)
S("os.retrotech.music.tracks", "%s тр.", "%s tr.", 60)
S("os.retrotech.music.albumsn", "%s альб.", "%s alb.", 60)
S("os.retrotech.music.unknown", "Неизвестен", "Unknown", 66)
S("os.retrotech.music.singles", "Синглы", "Singles", 66, True)
S("os.retrotech.music.nothing", "Тишина", "Silence", 66, True)
S("os.retrotech.music.empty", "Положи .ogg в папку paranoid/music", "Put .ogg files into paranoid/music", 200)
S("os.retrotech.music.empty2", "Подпапки станут плейлистами", "Subfolders become playlists", 200)
S("os.retrotech.music.col.title", "НАЗВАНИЕ", "TITLE", 100)
S("os.retrotech.music.col.artist", "ИСПОЛНИТЕЛЬ", "ARTIST", 90)
S("os.retrotech.music.col.time", "ВРЕМЯ", "TIME", 50)

# ---- settings
S("os.retrotech.settings", "Настройки", "Settings", 200, True)
S("os.retrotech.set.account", "Paranoid ID", "Paranoid ID", 80)
for k, (ru, en) in enumerate((("Обои", "Wallpaper"), ("Оформление", "Appearance"), ("Экран", "Display"), ("Звук", "Sound"), ("Основные", "General"))):
    S(f"os.retrotech.set.nav{k}", ru, en, 84)
S("os.retrotech.set.wall1", "Видны всем", "Everyone sees it", 102)
S("os.retrotech.set.wall2", "на мониторе в мире", "on the monitor", 102)
S("os.retrotech.set.random", "Случайные", "Shuffle", 100)
S("os.retrotech.set.mode", "Режим", "Mode", 200, True)
for k, (ru, en) in enumerate((("Светлое", "Light"), ("Тёмное", "Dark"), ("Авто", "Auto"))):
    S(f"os.retrotech.set.appearance{k}", ru, en, 42)
S("os.retrotech.set.accent", "Цвет акцента", "Accent colour", 120, True)
for k, ru, en in (("blue", "Синий", "Blue"), ("purple", "Фиолетовый", "Purple"), ("pink", "Розовый", "Pink"), ("red", "Красный", "Red"),
                  ("orange", "Оранжевый", "Orange"), ("yellow", "Жёлтый", "Yellow"), ("green", "Зелёный", "Green"), ("graphite", "Графит", "Graphite")):
    S(f"os.retrotech.accent.{k}", ru, en, 90)
S("os.retrotech.set.auto_note", "«Авто»: тёмное ночью в мире", "Auto: dark at night in the world", 230)
S("os.retrotech.set.brightness", "Яркость", "Brightness", 100)
S("os.retrotech.set.crt", "Эффект ЭЛТ", "CRT effect", 120)
S("os.retrotech.set.camera", "Анимация камеры", "Camera animation", 120)
S("os.retrotech.set.crt_note", "ЭЛТ: строки развёртки и включение", "CRT: scanlines and power-on", 230)
S("os.retrotech.set.volume", "Громкость музыки", "Music volume", 100)
S("os.retrotech.set.clicks", "Звук нажатий", "Click sounds", 120)
S("os.retrotech.set.music_note", "Музыка: .minecraft/paranoid/music", "Music comes from .minecraft/paranoid/music", 230)
S("os.retrotech.set.clock", "Часы", "Clock", 120)
S("os.retrotech.set.h12", "12 ч", "12 h", 31, True)
S("os.retrotech.set.h24", "24 ч", "24 h", 31, True)
S("os.retrotech.set.power", "Выключить компьютер", "Shut down", 150)
S("os.retrotech.about.computer", "Модель", "Model", 60)
S("os.retrotech.about.computer_v", "RetroTech 80", "RetroTech 80", 108)
S("os.retrotech.about.cpu", "Процессор", "Processor", 60)
S("os.retrotech.about.cpu_v", "Редстоун, 8 МГц", "Redstone, 8 MHz", 108)
S("os.retrotech.about.memory", "Память", "Memory", 60)
S("os.retrotech.about.memory_v", "64 КБ", "64 KB", 108)
S("os.retrotech.about.world", "Мир", "World", 60)

# ---- delivery (shop app «Заказы»)
S("os.retrotech.shop.nav.orders", "Заказы", "Orders", 56)
S("os.retrotech.shop.busy", "3 заказа!", "Max 3", 78, True)
S("os.retrotech.order.placed", "Заказ оформлен", "Order placed", 96, True)
S("os.retrotech.order.placed2", "Котик скоро выедет", "A cat is on it", 127)
S("os.retrotech.order.none", "Заказов пока нет", "No orders yet", 300, True)
S("os.retrotech.order.none2", "Котик-курьер привезёт всё прямо к тебе", "A cat on a scooter brings it right to you", 300)
S("os.retrotech.order.num", "№%s", "#%s", 60)
for k, ru, en in ((0, "Собираем заказ", "Packing order"), (1, "Скоро в путь", "Almost ready"), (2, "%s в пути", "%s is on the way"),
                  (3, "%s у тебя!", "%s is here!"), (4, "Доставлено", "Delivered"), (5, "У компьютера", "By your computer")):
    S(f"os.retrotech.order.s{k}", ru, en, 111, True)       # drawn 2x
for k, ru, en in ((0, "Котик выедет через %s", "The courier leaves in %s"), (1, "Котик выезжает, как только ты будешь в игре", "The courier leaves once you are in the game"),
                  (2, "%s едет к тебе на самокате", "%s is scooting over to you"), (3, "Нажми ПКМ на котика, чтобы забрать коробку", "Right-click the cat to take the box"),
                  (4, "Посылка у тебя. %2$s", "The box is yours. %2$s"), (5, "%s не смог доехать и оставил коробку", "%s could not reach you and left the box")):
    S(f"os.retrotech.order.d{k}", ru, en, 288)
S("os.retrotech.order.meal", "Приятного аппетита!", "Enjoy your meal!", 150)
S("os.retrotech.order.work", "Удачной работы!", "Happy crafting!", 150)
for k, ru, en in ((0, "Оформлен", "Placed"), (1, "Собираем", "Packing"), (2, "В пути", "On the way"), (3, "У тебя", "Delivered")):
    S(f"os.retrotech.order.step{k}", ru, en, 84)
S("os.retrotech.order.courier", "Курьер ·", "Courier ·", 70)
S("os.retrotech.order.tip", "Чаевые котику", "Tip the cat", 132, True)
S("os.retrotech.order.tipped", "Мур, спасибо!", "Purr, thanks!", 120, True)
S("os.retrotech.order.tipped2", "В коробке будет подарок", "There'll be a gift inside", 132)
S("os.retrotech.order.cancel", "Отменить заказ", "Cancel order", 120)
S("os.retrotech.order.hint_route", "Отменить уже нельзя", "Too late to cancel", 132)
S("os.retrotech.order.hint_here", "Котик ждёт рядом", "The cat waits next to you", 132)
S("os.retrotech.order.rate", "Оцени курьера", "Rate the courier", 132, True)
S("os.retrotech.order.rated", "Спасибо за оценку!", "Thanks for rating!", 132, True)
S("os.retrotech.order.gift", "В коробке печенье", "The cat added cookies", 120)
S("os.retrotech.order.box", "В посылке", "In the box", 132, True)
S("os.retrotech.order.paid", "Оплачено", "Paid", 60)
for k, ru, en, rb, eb in (("route", "%s выехал", "%s left", "Едет к тебе", "Scooting over to you"),
                          ("here", "%s у тебя!", "%s is here!", "ПКМ на котика", "Right-click the cat"),
                          ("done", "Посылка у тебя", "Box delivered", "Поставь её и открой", "Place it and open it"),
                          ("left", "У компьютера", "At computer", "%s не смог доехать", "%s could not reach you")):
    S(f"os.retrotech.order.n.{k}.t", ru, en, 96, True)
    S(f"os.retrotech.order.n.{k}", rb, eb, 127)

# ---- PearTube (видео)
S("os.retrotech.app.tube", "PearTube", "PearTube", 200, True)
S("os.retrotech.tube.home", "Главная", "Home", 70)
S("os.retrotech.tube.subs", "Подписки", "Subscriptions", 74)
S("os.retrotech.tube.later", "Смотреть позже", "Watch Later", 84)
S("os.retrotech.tube.history", "История", "History", 70)
S("os.retrotech.tube.search", "Поиск видео", "Search videos", 120)
S("os.retrotech.tube.chip.all", "Всё", "All", 60, True)
S("os.retrotech.tube.chip.minecraft", "Minecraft", "Minecraft", 60, True)
S("os.retrotech.tube.chip.music", "Музыка", "Music", 60, True)
S("os.retrotech.tube.chip.games", "Игры", "Gaming", 60, True)
S("os.retrotech.tube.chip.fun", "Юмор", "Comedy", 60, True)
S("os.retrotech.tube.chip.science", "Наука", "Science", 60, True)
S("os.retrotech.tube.chip.news", "Новости", "News", 60, True)
S("os.retrotech.tube.continue", "ПРОДОЛЖИТЬ ПРОСМОТР", "CONTINUE WATCHING", 160, True)
S("os.retrotech.tube.views", "%s просм.", "%s views", 90)
S("os.retrotech.tube.watching", "%s смотрят", "%s watching", 90)
S("os.retrotech.tube.k", "%s тыс.", "%sK", 60)
S("os.retrotech.tube.m", "%s млн", "%sM", 60)
S("os.retrotech.tube.b", "%s млрд", "%sB", 60)
S("os.retrotech.tube.subs_count", "%s подписчиков", "%s subscribers", 120)
S("os.retrotech.tube.subscribe", "Подписаться", "Subscribe", 80, True)
S("os.retrotech.tube.subscribed", "Вы подписаны", "Subscribed", 90, True)
S("os.retrotech.tube.later_add", "Позже", "Later", 50, True)
S("os.retrotech.tube.later_added", "Сохранено", "Saved", 66, True)
S("os.retrotech.tube.more", "ещё", "more", 40, True)
S("os.retrotech.tube.less", "Свернуть", "Show less", 60, True)
S("os.retrotech.tube.up_next", "Далее", "Up next", 80, True)
S("os.retrotech.tube.next_in", "Далее через %s", "Next in %s", 110, True)
S("os.retrotech.tube.cancel", "Отмена", "Cancel", 60, True)
S("os.retrotech.tube.live", "ЭФИР", "LIVE", 30, True)
S("os.retrotech.tube.loading", "Загрузка…", "Loading…", 120)
S("os.retrotech.tube.err.title", "Не удалось загрузить", "Couldn't load", 200, True)
S("os.retrotech.tube.err.bot", "YouTube просит подтвердить, что вы не робот", "YouTube wants to check you're not a bot", 260)
S("os.retrotech.tube.err.net", "Нет связи с YouTube", "Can't reach YouTube", 260)
S("os.retrotech.tube.err.video", "Это видео не удаётся воспроизвести", "This video can't be played", 260)
S("os.retrotech.tube.err.later", "Попробуйте ещё раз чуть позже", "Try again a bit later", 260)
S("os.retrotech.tube.retry", "Повторить", "Try again", 70, True)
S("os.retrotech.tube.empty.subs", "Подпишитесь на каналы — их видео будут здесь", "Subscribe to channels to see their videos here", 260)
S("os.retrotech.tube.empty.later", "Жмите «Позже» под видео, чтобы сохранить его", "Press Later under a video to save it here", 260)
S("os.retrotech.tube.empty.history", "Здесь появятся просмотренные видео", "Videos you watch will show up here", 260)
S("os.retrotech.tube.clear", "Очистить", "Clear", 60, True)
S("os.retrotech.tube.channels", "Каналы", "Channels", 120, True)
S("os.retrotech.tube.videos", "Видео", "Videos", 120, True)
S("os.retrotech.tube.no_results", "Ничего не нашлось", "No results", 200, True)
S("os.retrotech.tube.did_you_mean", "Возможно, вы имели в виду: %s", "Did you mean: %s", 260)
S("os.retrotech.tube.quality", "Качество", "Quality", 70, True)
S("os.retrotech.tube.paste", "Вставьте ссылку или введите запрос", "Paste a link or type a search", 200)
