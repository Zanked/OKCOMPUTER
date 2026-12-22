package com.retrotech.client.english;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.EnglishArt;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Картинки слов: свои 3D-предметы или предметы игры — английский узнаётся по знакомым вещам. */
final class Pics {
    private static final Map<String, ItemStack> ITEMS = new HashMap<>();

    static boolean has(Course.Word w) {
        return PicList.thing(w.en()) >= 0 || PicList.item(w.en()) != null;
    }

    /** Картинка серединой в (cx, cy); size — 32 или 40. */
    static void draw(GuiGraphics g, Course.Word w, int cx, int cy, int size) {
        int t = PicList.thing(w.en());
        if (t >= 0) {
            Sprite s = EnglishArt.THINGS_40[t];
            Ui.pic(g, s, cx - s.w() / 2, cy - s.h() / 2);
            return;
        }
        String id = PicList.item(w.en());
        if (id == null) return;
        ItemStack st = ITEMS.computeIfAbsent(id, k -> new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(k))));
        OsDraw.item(g, st, cx - 16, cy - 16, 32);
    }

    private Pics() {}
}
