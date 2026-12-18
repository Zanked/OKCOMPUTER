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
json.dump(model, open(os.path.join(A, "models", "item", "phone.json"), "w"), indent=2)

os.makedirs(os.path.join(D, "recipe"), exist_ok=True)
recipe = {
    "type": "minecraft:crafting_shaped",
    "category": "misc",
    "pattern": ["AGA", "PRP", "III"],
    "key": {"A": {"item": "minecraft:amethyst_shard"}, "G": {"item": "minecraft:glass_pane"}, "P": {"item": "minecraft:pink_dye"},
            "R": {"item": "minecraft:redstone"}, "I": {"item": "minecraft:iron_ingot"}},
    "result": {"id": "retrotech:phone", "count": 1},
}
json.dump(recipe, open(os.path.join(D, "recipe", "phone.json"), "w"), indent=2)

LANG = {
    "item.retrotech.phone": ("Телефон-раскладушка", "Flip phone"),
    "tooltip.retrotech.phone.hint": ("ПКМ — открыть", "Right-click to open"),
}
for lang, idx in (("ru_ru", 0), ("en_us", 1)):
    p = os.path.join(A, "lang", f"{lang}.json")
    d = json.load(open(p, encoding="utf-8"))
    for k, v in LANG.items(): d[k] = v[idx]
    json.dump(d, open(p, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
print("phone: model, recipe, lang")
