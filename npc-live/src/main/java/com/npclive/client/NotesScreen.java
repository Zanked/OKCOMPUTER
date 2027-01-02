package com.npclive.client;

import com.npclive.client.ui.Ink;
import com.npclive.client.ui.Paper;
import com.npclive.net.Net;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.network.PacketDistributor;

/** Все взятые поручения: какое держать перед глазами и какое бросить. */
final class NotesScreen extends Paper {
    private String sure = "";

    @Override
    protected void paint(GuiGraphics g, float pt) {
        g.fill(0, 0, W, H, 0x88181418);
        List<Hud.Task> l = List.copyOf(Hud.TASKS);
        int n = Math.max(1, l.size()), w = 178, per = Math.max(1, Math.min(3, (W - 20) / (w + 10))), x0 = (W - Math.min(n, per) * (w + 10) + 10) / 2;
        Ink.title(g, tr("notes.npc_live.title"), W / 2F, 14, Ink.WHITE, 1);
        if (l.isEmpty()) Ink.text(g, tr("notes.npc_live.none"), W / 2F, 40, 0xD8CDBE, 1);
        int rows = (l.size() + per - 1) / per, o = begin(g, "notes", 4, 30, W - 20, H - 36, rows * 172 + 10);
        for (int i = 0; i < l.size(); i++) {
            Hud.Task t = l.get(i);
            int x = x0 + i % per * (w + 10), y = 36 + i / per * 172 - o, yy = y + 40;
            boolean on = Hud.shown == i;
            Ink.pic(g, "note", x, y, w, 162);
            Ink.icon(g, on ? "pin" : "pin_on", x + w / 2F, y);
            Ink.title(g, t.title(), x + 11, y + 13, Ink.INK, 0);
            Ink.text(g, t.who(), x + 11, y + 26, Ink.SOFT, 0);
            for (String s : Ink.wrap(t.text(), w - 24)) {
                if (yy > y + 76) break;
                Ink.text(g, s, x + 11, yy, Ink.INK, 0);
                yy += 12;
            }
            yy += 4;
            for (int j = Math.max(0, t.step() - 1); j < t.steps().size() && yy < y + 124; j++) {
                Ink.pic(g, j < t.step() ? "box_on" : "box", x + 10, yy - 3, 13, 13);
                for (String s : Ink.wrap(Hud.words(t.steps().get(j), t.who()), w - 42)) {
                    Ink.text(g, s, x + 28, yy, j == t.step() ? Ink.INK : Ink.SOFT, 0);
                    yy += 12;
                }
                yy += 3;
            }
            if (btn(g, tr(on ? "notes.npc_live.hide" : "notes.npc_live.show"), x + 10, y + 138, 86, 16, on)) Hud.shown = on ? -1 : i;
            boolean ask = sure.equals(t.key());
            if (btn(g, tr(ask ? "notes.npc_live.sure" : "notes.npc_live.drop"), x + 100, y + 138, 68, 16, ask)) {
                if (ask) PacketDistributor.sendToServer(new Net.Order(Net.DROP, 0, t.key()));
                sure = ask ? "" : t.key();
            }
        }
        end(g);
    }
}
