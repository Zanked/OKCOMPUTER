package com.cinematicspawn.client;

import com.cinematicspawn.client.ui.Ink;
import com.cinematicspawn.client.ui.Paper;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import com.mojang.math.Axis;

/** Билет вместо экрана смерти: что случилось, где лежат вещи; оторвал корешок — вернулся. */
public final class DeathCard extends Paper {
    private static final int W0 = 318, H0 = 142, STUB = 96, LATE = 1500;
    private String cause;
    private final BlockPos at;
    private final long born = Util.getMillis();
    private long torn = -1;
    private boolean asked, sure, dead;

    public DeathCard(Component cause) {
        Minecraft mc = Minecraft.getInstance();
        this.cause = cause == null ? "" : cause.getString();
        at = mc.player == null ? BlockPos.ZERO : mc.player.blockPosition();
    }

    void cause(Component c) { if (cause.isEmpty() && c != null) cause = c.getString(); }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override
    public void tick() {
        if (minecraft.player == null) return;
        if (minecraft.player.isDeadOrDying()) dead = true;
        else if (dead || Util.getMillis() - born > 3000) {                   // билет может открыться чуть раньше, чем здоровье дойдёт до нуля
            minecraft.setScreen(null);
            return;
        }
        if (torn >= 0 && !asked && Util.getMillis() - torn > 420) {
            asked = true;
            minecraft.player.respawn();
        }
    }

    @Override
    protected void paint(GuiGraphics g, float pt) {
        long now = Util.getMillis();
        float in = Glow.soft((now - born - LATE) / 520F);
        if (in <= 0) return;
        int x = (W - W0 - STUB) / 2, y = Math.round(H * 0.60F - H0 / 2F + (1 - in) * (H * 0.5F));
        y = Math.min(y, H - H0 - Math.round(28 * in) + Math.round((1 - in) * H));
        boolean ready = in >= 1;
        // ---- билет
        Ink.pic(g, "dead", x + 3, y + 4, W0, H0, 0x50000000);
        Ink.pic(g, "dead", x, y, W0, H0);
        int tx = x + 124, w = W0 - 124 - 20;
        Ink.title(g, tr("death.cinematic_spawn.title"), tx, y + 16, 0xFFF4DE, 0);
        g.fill(tx, y + 33, tx + w, y + 34, 0xFF7C96CC);
        List<String> l = Ink.wrap(cause, w);
        for (int i = 0; i < Math.min(4, l.size()); i++) Ink.text(g, i == 3 && l.size() > 4 ? Ink.fit(l.get(i) + " …", w) : l.get(i), tx, y + 41 + i * 13, 0xD6E0F6, 0);
        Ink.icon(g, "pin", tx + 4, y + 104, 0xFFE28A72);
        Ink.text(g, tr("death.cinematic_spawn.where", at.getX(), at.getY(), at.getZ()), tx + 14, y + 101, 0xFFF4DE, 0);
        Ink.icon(g, "clock", tx + 4, y + 119, 0xFF9DB6EA);
        Ink.text(g, tr("death.cinematic_spawn.when", minecraft.level.getDayTime() / 24000 + 1, Title.clock()), tx + 14, y + 116, 0xD6E0F6, 0);
        // ---- корешок
        int sx = x + W0;
        boolean hot = ready && torn < 0 && over(sx, y, STUB, H0);
        float gone = torn < 0 ? 0 : (now - torn) / 420F;
        if (gone < 1.6F) {
            g.pose().pushPose();
            float dx = hot ? 2 : gone * 26, dy = gone * gone * 120, a = Math.max(0, 1 - gone / 1.5F);
            g.pose().translate(sx + dx + STUB / 2F, y + dy + H0 / 2F, 0);
            if (gone > 0) g.pose().mulPose(Axis.ZP.rotationDegrees(gone * 16));
            g.pose().translate(-STUB / 2F, -H0 / 2F, 0);
            Ink.pic(g, "dead_stub", 3, 4, STUB, H0, (int) (a * 80) << 24);
            Ink.pic(g, hot ? "dead_stub_hot" : "dead_stub", 0, 0, STUB, H0, (int) (a * 255) << 24 | 0xFFFFFF);
            if (a > 0.1F) {
                String s = tr("death.cinematic_spawn.back");
                if (Ink.wide(s) < STUB - 18) Ink.title(g, s, STUB / 2F - 2, 62, (int) (a * 255) << 24 | (hot ? Ink.RED : Ink.INK), 1);
                else Ink.text(g, Ink.fit(s, STUB - 16), STUB / 2F - 2, 64, (int) (a * 255) << 24 | (hot ? Ink.RED : Ink.INK), 1);
            }
            g.pose().popPose();
        }
        if (hot && clicked) {
            torn = now;
            sound("tear", 1);
        }
        // ---- в меню
        if (torn < 0) {
            String s = tr(sure ? "death.cinematic_spawn.sure" : "death.cinematic_spawn.menu");
            int bw = Ink.width(s) + 16, bx = (W - bw) / 2, by = y + H0 + 6;
            boolean o = ready && over(bx, by, bw, 15);
            Ink.text(g, s, W / 2F + 1, by + 5, 0x90101020, 1);
            Ink.text(g, s, W / 2F, by + 4, o ? 0xFFFFB4A0 : 0xC8E6EAF6, 1);
            if (o && clicked) {
                sound("tick", 1);
                if (sure) leave();
                else sure = true;
            }
        }
    }

    private void leave() {
        if (minecraft.level != null) minecraft.level.disconnect();
        minecraft.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
        minecraft.setScreen(new TitleScreen());
    }
}
