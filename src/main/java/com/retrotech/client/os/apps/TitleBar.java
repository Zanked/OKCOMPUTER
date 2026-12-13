package com.retrotech.client.os.apps;

import static com.retrotech.client.os.gen.OsLayout.*;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.gui.GuiGraphics;

/** Заголовок окна приложения: значок, название, «свернуть» и «закрыть» (оба ведут на рабочий стол). */
final class TitleBar {
    static void render(GuiGraphics g, Sprite icon, String title, int mx, int my) {
        OsDraw.sprite(g, icon, A_TITLE_ICON[0] - 2, A_TITLE_ICON[1] - 2);
        OsDraw.text(g, title, A_TITLE_T[0], A_TITLE_T[1], OsDraw.WHITE, true, 200);
        for (int[] p : new int[][] {A_MIN, A_CLOSE}) {
            if (OsDraw.near(p, 9, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, p[0] - 9, p[1] - 9, 18, 18);
        }
    }

    static boolean click(OsScreen os, int mx, int my) {
        if (OsDraw.near(A_MIN, 9, mx, my) || OsDraw.near(A_CLOSE, 9, mx, my)) {
            os.openDesktop();
            return true;
        }
        return false;
    }

    private TitleBar() {}
}
