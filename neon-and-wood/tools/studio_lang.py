"""Тексты мастерской вывесок: (английский, русский)."""
G = "gui.neon_and_wood.studio."
LANG = {"itemGroup.neon_and_wood.studio": ("Sign Studio", "Мастерская вывесок"), "block.neon_and_wood.sign_panel": ("Sign", "Вывеска"),
        "item.neon_and_wood.sign_studio": ("Sign Studio", "Мастерская вывесок"),
        "item.neon_and_wood.sign_studio.named": ("Sign “%s”", "Вывеска «%s»"),
        "item.neon_and_wood.sign_studio.desc": ("Hang a ready-made sign or design your own", "Повесь готовую вывеску или сделай свою"),
        "item.neon_and_wood.sign_studio.use": ("Right-click a wall: hang · Shift+right-click or air: design · on a sign: edit it", "ПКМ по стене — повесить · Shift+ПКМ или в воздух — редактор · по вывеске — изменить")}
def add(d, prefix=""): LANG.update({G + prefix + k: v for k, v in d.items()})
add({"title": ("Sign Studio", "Мастерская вывесок"), "ready": ("Ready-made", "Готовые"), "save": ("Save", "Сохранить"), "copy": ("Copy code", "Код"), "paste": ("Paste", "Вставить"),
     "done": ("Done", "Готово"), "width": ("Width", "Ширина"), "height": ("Height", "Высота"), "night": ("Night", "Ночь"), "blocks": ("%s×%s blocks", "%s×%s блоков"),
     "wall": ("Click a wall, not the floor", "Кликни по стене, а не по полу"), "blank": ("The sign is empty", "Вывеска пустая"), "noroom": ("Not enough room for this sign here", "Вывеска здесь не помещается"),
     "empty": ("Add a board, text, an icon or your own drawing on the left — or pick a ready-made sign above.", "Добавь слева фон, текст, значок или рисунок — или возьми готовую вывеску сверху."),
     "gallery": ("Click a sign to open it. Your saved signs come first.", "Щёлкни по вывеске, чтобы открыть. Свои сохранённые — первыми."),
     "sure": ("Shift+click ✕ to delete the saved sign", "Shift+клик по ✕ — удалить сохранённую"), "copied": ("Code copied — send it to a friend", "Код скопирован — отправь другу"),
     "saved": ("Saved: %s", "Сохранено: %s"), "failed": ("Could not read or write the file", "Не получилось прочитать или записать файл"), "badcode": ("This is not a sign code", "Это не код вывески"),
     "badfile": ("Only PNG pictures work", "Подходят только картинки PNG"), "big": ("The drawing is too complex, simplify it a little", "Рисунок слишком сложный, упрости немного"),
     "full": ("No more layers", "Больше слоёв нельзя"), "colors": ("32 colors is the limit, using the closest one", "Больше 32 цветов нельзя, беру ближайший"),
     "shape": ("Shape", "Форма"), "material": ("Material", "Материал"), "edge": ("Frame", "Рамка"), "bw": ("W", "Шир."), "bh": ("H", "Выс."), "size": ("Size", "Размер"), "arc": ("Arc", "Дуга"),
     "spacing": ("Gap", "Зазор"), "vertical": ("Stacked", "Столбик"), "rainbow": ("Rainbow", "Радуга"), "scale": ("Scale", "Крупность"), "brush": ("Brush", "Толщина"), "raise": ("Raise", "Объём"),
     "glow": ("Glows", "Светится"), "drop": ("Tip: drop a PNG onto the game window", "Можно перетащить PNG в окно игры")})
add({"board": ("Board", "Фон"), "edge": ("Frame", "Рамка"), "text": ("Letters", "Буквы"), "outline": ("Outline", "Обводка")}, "color.")
add({"board": ("Board", "Подложка"), "pixels": ("Drawing", "Рисунок")}, "layer.")
add({"board": ("+ Board", "+ Фон"), "text": ("+ Text", "+ Текст"), "icon": ("+ Icon", "+Значок"), "pixels": ("+ Draw", "+Рисунок")}, "add.")
add({"brush": ("Brush", "Кисть"), "eraser": ("Eraser", "Ластик"), "fill": ("Fill", "Заливка"), "pick": ("Pick", "Пипетка")}, "tool.")
add({"rect": ("Square", "Прямая"), "round": ("Rounded", "Мягкая"), "oval": ("Oval", "Овал"), "plaque": ("Plaque", "Табличка"), "arch": ("Arch", "Арка"), "ribbon": ("Ribbon", "Лента")}, "shape.")
add({"paint": ("Paint", "Краска"), "wood": ("Wood", "Дерево"), "metal": ("Metal", "Металл"), "gold": ("Gold", "Золото")}, "material.")
add({"none": ("None", "Нет"), "thin": ("Thin", "Тонкая"), "wide": ("Wide", "Широкая"), "gold": ("Gold", "Золото"), "bulbs": ("Bulbs", "Лампочки")}, "edge.")
add({"paint": ("Painted", "Краска"), "raised": ("Raised", "Объёмные"), "gold": ("Gold", "Золото"), "neon": ("Neon", "Неон"), "lit": ("Lit", "Светятся")}, "look.")
add({"cafe": ("Café emblem", "Эмблема кафе"), "bakery": ("Bakery emblem", "Эмблема пекарни"), "books": ("Books emblem", "Эмблема книг"), "florist": ("Florist emblem", "Эмблема цветов"),
     "fishmarket": ("Fish emblem", "Эмблема рыбы"), "pharmacy": ("Pharmacy emblem", "Эмблема аптеки"), "barber": ("Barber emblem", "Эмблема барбера"), "music": ("Music emblem", "Эмблема музыки"),
     "cup": ("Cup", "Чашка"), "bread": ("Bread", "Хлеб"), "burger": ("Burger", "Бургер"), "pizza": ("Pizza", "Пицца"), "icecream": ("Ice cream", "Мороженое"), "beer": ("Mug", "Кружка"), "fish": ("Fish", "Рыба"),
     "tulips": ("Tulips", "Тюльпаны"), "book": ("Book", "Книга"), "mortar": ("Mortar", "Ступка"), "key": ("Key", "Ключ"), "scissors": ("Scissors", "Ножницы"), "violin": ("Violin", "Скрипка"),
     "film": ("Clapper", "Хлопушка"), "dress": ("Dress", "Платье"), "apple": ("Apple", "Яблоко"), "lantern": ("Lantern", "Фонарь")}, "icon.")
