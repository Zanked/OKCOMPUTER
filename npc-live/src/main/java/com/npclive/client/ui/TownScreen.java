package com.npclive.client.ui;

import com.npclive.net.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.network.PacketDistributor;

/** Все жители города одним списком. */
public final class TownScreen extends Paper {
    record One(UUID id, String name, String job, String dim, int x, int y, int z) {
        String label() { return (name.isBlank() ? tr("talk.npc_live.nobody") : name) + (job.isBlank() ? "" : ", " + job); }
    }
    static final List<One> ALL = new ArrayList<>();
    private String find = "";

    public static void take(CompoundTag t) {
        ALL.clear();
        for (Tag e : t.getList("all", Tag.TAG_COMPOUND)) {
            CompoundTag q = (CompoundTag) e;
            ALL.add(new One(q.getUUID("id"), q.getString("name"), q.getString("job"), q.getString("dim"), q.getInt("x"), q.getInt("y"), q.getInt("z")));
        }
        ALL.sort(java.util.Comparator.comparing(One::label));
    }

    @Override
    protected void paint(GuiGraphics g, float pt) {
        g.fill(0, 0, W, H, 0x70181418);
        int w = 350, h = 280, x = (W - w) / 2, y = (H - h) / 2;
        g.fill(x + 4, y + 5, x + w + 4, y + h + 5, 0x50181418);
        Ink.pic(g, "cover", x, y, w, h);
        Ink.pic(g, "page", x + 7, y + 7, w - 14, h - 14);
        Ink.title(g, tr("town.npc_live.title"), x + 22, y + 23, Ink.INK, 0);
        Ink.text(g, String.valueOf(ALL.size()), x + 30 + Ink.wide(tr("town.npc_live.title")), y + 23, Ink.SOFT, 0);
        find = field(g, "town", find, x + 200, y + 17, 126, 30, tr("sound.npc_live.find"));
        List<One> l = new ArrayList<>();
        for (One o : ALL) if (o.label().toLowerCase(java.util.Locale.ROOT).contains(find.toLowerCase(java.util.Locale.ROOT).trim())) l.add(o);
        if (l.isEmpty()) {
            int i = 0;
            for (String s : Ink.wrap(tr("town.npc_live.none"), w - 60)) Ink.text(g, s, x + 22, y + 52 + i++ * 13, Ink.SOFT, 0);
        }
        int o = begin(g, "town", x + 20, y + 42, w - 44, h - 62, l.size() * 24);
        var me = Minecraft.getInstance().player;
        for (int i = 0; i < l.size(); i++) {
            One q = l.get(i);
            int yy = y + 42 + i * 24 - o;
            if (!visible(yy, 24)) continue;
            boolean here = q.dim.equals(me.level().dimension().location().toString());
            double d = Math.sqrt(me.distanceToSqr(q.x, q.y, q.z));
            g.fill(x + 20, yy + 22, x + w - 24, yy + 23, 0xFF000000 | Ink.LINE);
            Ink.text(g, Ink.fit(q.label(), 150), x + 23, yy + 8, Ink.INK, 0);
            Ink.text(g, here ? tr("hud.npc_live.far", Math.round(d)) : "…", x + 206, yy + 8, Ink.SOFT, 2);
            if (btn(g, tr("town.npc_live.go"), x + 212, yy + 2, 52, 17, false)) {
                PacketDistributor.sendToServer(new Net.Order(Net.VISIT, 0, q.id.toString()));
                onClose();
            }
            if (here && d < 70 && btn(g, tr("town.npc_live.open"), x + 268, yy + 2, 56, 17, false)) {
                PacketDistributor.sendToServer(new Net.Order(Net.OPEN, 0, q.id.toString()));
                onClose();
            }
        }
        end(g);
    }
}
