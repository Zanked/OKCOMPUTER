package com.retrotech.client.english;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.gen.EnglishArt;
import net.minecraft.client.gui.GuiGraphics;

/** Заглушка: вместо предметов игры — серый квадрат. */
final class Pics {
    static boolean has(Course.Word w) {
        return PicList.thing(w.en()) >= 0 || PicList.item(w.en()) != null;
    }

    static void draw(GuiGraphics g, Course.Word w, int cx, int cy, int size) {
        int t = PicList.thing(w.en());
        if (t >= 0) Ui.pic(g, EnglishArt.THINGS_40[t], cx - EnglishArt.THINGS_40[t].w() / 2, cy - EnglishArt.THINGS_40[t].h() / 2);
        else if (PicList.item(w.en()) != null) OsDraw.rect(g, cx - 14, cy - 14, 28, 28, 4, 0xFFB0A090);
    }
}
