"""Телефон-раскладушка: модель предмета (рисуется кодом — builtin/entity), подписи и рецепт."""
import json, os
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
A = os.path.join(ROOT, "assets", "retrotech")
D = os.path.join(ROOT, "data", "retrotech")

# Геометрия в коде: телефон по центру блока, 0.5 блока в одной единице Blender (закрытый ~0.28 x 0.47 x 0.13).
# Экран и клавиатура смотрят на +Z, верх (шарнир) — +Y.
model = {
    "parent": "builtin/entity",
    "gui_light": "front",
    "textures": {"particle": "retrotech:item/phone"},
    "display": {
        "gui": {"rotation": [20, -30, 0], "translation": [0, 0, 0], "scale": [1.7, 1.7, 1.7]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.8, 0.8, 0.8]},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.5, 1.5, 1.5]},
        "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
        "thirdperson_righthand": {"rotation": [-15, 0, 0], "translation": [0, 3, 1.5], "scale": [0.85, 0.85, 0.85]},
        "thirdperson_lefthand": {"rotation": [-15, 0, 0], "translation": [0, 3, 1.5], "scale": [0.85, 0.85, 0.85]},
        "firstperson_righthand": {"rotation": [-10, -15, 0], "translation": [-2, 3.5, -1], "scale": [0.8, 0.8, 0.8]},
        "firstperson_lefthand": {"rotation": [-10, 15, 0], "translation": [-2, 3.5, -1], "scale": [0.8, 0.8, 0.8]},
    },
}
COLORS = [("phone", "sakura", "pink_dye", "сакура", "sakura"), ("phone_sky", "sky", "light_blue_dye", "голубой", "sky"),
          ("phone_honey", "honey", "yellow_dye", "мёд", "honey"), ("phone_cream", "cream", "white_dye", "классика", "classic")]
for item, color, dye, ru, en in COLORS:
    m = dict(model); m["textures"] = {"particle": f"retrotech:item/phone_{color}"}
    json.dump(m, open(os.path.join(A, "models", "item", f"{item}.json"), "w"), indent=2)

os.makedirs(os.path.join(D, "recipe"), exist_ok=True)
os.makedirs(os.path.join(D, "tags", "item"), exist_ok=True)
json.dump({"values": [f"retrotech:{c[0]}" for c in COLORS]}, open(os.path.join(D, "tags", "item", "phones.json"), "w"), indent=2)
for item, color, dye, ru, en in COLORS:
    recipe = {
        "type": "minecraft:crafting_shaped", "category": "misc", "group": "retrotech_phone",
        "pattern": ["AGA", "PRP", "III"],
        "key": {"A": {"item": "minecraft:amethyst_shard"}, "G": {"item": "minecraft:glass_pane"}, "P": {"item": f"minecraft:{dye}"},
                "R": {"item": "minecraft:redstone"}, "I": {"item": "minecraft:iron_ingot"}},
        "result": {"id": f"retrotech:{item}", "count": 1},
    }
    json.dump(recipe, open(os.path.join(D, "recipe", f"{item}.json"), "w"), indent=2)
    # перекраска: любой телефон + краситель
    json.dump({"type": "minecraft:crafting_shapeless", "category": "misc", "group": "retrotech_phone_dye",
               "ingredients": [{"tag": "retrotech:phones"}, {"item": f"minecraft:{dye}"}],
               "result": {"id": f"retrotech:{item}", "count": 1}},
              open(os.path.join(D, "recipe", f"{item}_dye.json"), "w"), indent=2)

LANG = {
    "tooltip.retrotech.phone.hint": ("ПКМ — открыть", "Right-click to open"),
}
for item, color, dye, ru, en in COLORS:
    LANG[f"item.retrotech.{item}"] = (f"Телефон-раскладушка ({ru})", f"Flip phone ({en})")
for lang, idx in (("ru_ru", 0), ("en_us", 1)):
    p = os.path.join(A, "lang", f"{lang}.json")
    d = json.load(open(p, encoding="utf-8"))
    for k, v in LANG.items(): d[k] = v[idx]
    json.dump(d, open(p, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("phone: model, recipe, lang")
