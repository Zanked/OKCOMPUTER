"""Фотоаппарат-лисичка: модели предметов (рисуются кодом — builtin/entity), рецепты, подписи, звуки."""
import json, os
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
A = os.path.join(ROOT, "assets", "retrotech")
D = os.path.join(ROOT, "data", "retrotech")

# Геометрия в коде: центр по центру блока, 0.5 блока на единицу Blender (0.5 x 0.39 x 0.24 блока).
# Объектив смотрит на −Z, экран сзади на +Z, верх — +Y. Значения от первого лица повторяет CameraRenderer.renderAimed.
model = {
    "parent": "builtin/entity",
    "gui_light": "front",
    "display": {
        "gui": {"rotation": [15, 155, 0], "translation": [0, -0.5, 0], "scale": [1.55, 1.55, 1.55]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.7, 0.7, 0.7]},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.4, 1.4, 1.4]},
        "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
        "thirdperson_righthand": {"rotation": [90, 0, 0], "translation": [0, 1, 2.5], "scale": [0.7, 0.7, 0.7]},
        "thirdperson_lefthand": {"rotation": [90, 0, 0], "translation": [0, 1, 2.5], "scale": [0.7, 0.7, 0.7]},
        "firstperson_righthand": {"rotation": [6, -16, 0], "translation": [-1.5, 4.5, -1], "scale": [0.8, 0.8, 0.8]},
        "firstperson_lefthand": {"rotation": [6, -16, 0], "translation": [-1.5, 4.5, -1], "scale": [0.8, 0.8, 0.8]},
    },
}
COLORS = [("camera_sakura", "sakura", "pink_dye", "сакура", "sakura"), ("camera_sky", "sky", "light_blue_dye", "голубой", "sky"),
          ("camera_honey", "honey", "yellow_dye", "мёд", "honey"), ("camera_cream", "cream", "white_dye", "классика", "classic")]
for item, color, dye, ru, en in COLORS:
    m = dict(model); m["textures"] = {"particle": f"retrotech:item/camera_{color}"}
    json.dump(m, open(os.path.join(A, "models", "item", f"{item}.json"), "w"), indent=2)

os.makedirs(os.path.join(D, "recipe"), exist_ok=True)
os.makedirs(os.path.join(D, "tags", "item"), exist_ok=True)
json.dump({"values": [f"retrotech:{c[0]}" for c in COLORS]}, open(os.path.join(D, "tags", "item", "cameras.json"), "w"), indent=2)
for item, color, dye, ru, en in COLORS:
    json.dump({
        "type": "minecraft:crafting_shaped", "category": "misc", "group": "retrotech_camera",
        "pattern": [" D ", "IGI", "IRI"],
        "key": {"D": {"item": f"minecraft:{dye}"}, "I": {"item": "minecraft:iron_ingot"}, "G": {"item": "minecraft:glass"},
                "R": {"item": "minecraft:redstone"}},
        "result": {"id": f"retrotech:{item}", "count": 1},
    }, open(os.path.join(D, "recipe", f"{item}.json"), "w"), indent=2)
    json.dump({"type": "minecraft:crafting_shapeless", "category": "misc", "group": "retrotech_camera_dye",
               "ingredients": [{"tag": "retrotech:cameras"}, {"item": f"minecraft:{dye}"}],
               "result": {"id": f"retrotech:{item}", "count": 1}},
              open(os.path.join(D, "recipe", f"{item}_dye.json"), "w"), indent=2)

LANG = {
    "tooltip.retrotech.camera.hint": ("Держи ПКМ — видоискатель", "Hold right-click to aim"),
    "hud.retrotech.camera.shoot": ("ЛКМ — снимок", "LMB — shoot"),
    "hud.retrotech.camera.zoom": ("колесо — зум", "wheel — zoom"),
    "hud.retrotech.camera.saved": ("Снимок сохранён: %s", "Photo saved: %s"),
    "hud.retrotech.camera.failed": ("Не удалось сохранить снимок", "Could not save the photo"),
    "hud.retrotech.camera.selfie": ("Селфи", "Selfie"),
    "hud.retrotech.camera.selfie_hint": ("СКМ — селфи", "MMB — selfie"),
}
for item, color, dye, ru, en in COLORS:
    LANG[f"item.retrotech.{item}"] = (f"Фотоаппарат ({ru})", f"Camera ({en})")
for lang, idx in (("ru_ru", 0), ("en_us", 1)):
    p = os.path.join(A, "lang", f"{lang}.json")
    d = json.load(open(p, encoding="utf-8"))
    for k, v in LANG.items(): d[k] = v[idx]
    json.dump(d, open(p, "w", encoding="utf-8"), indent=2, ensure_ascii=False)

p = os.path.join(A, "sounds.json")
s = json.load(open(p))
s["camera_shutter"] = {"sounds": [{"name": "retrotech:camera_shutter"}]}
s["camera_focus"] = {"sounds": [{"name": "retrotech:camera_focus"}]}
json.dump(s, open(p, "w"), indent=2)
print("camera: model, recipe, lang, sounds")
