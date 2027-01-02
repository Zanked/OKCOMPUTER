package com.npclive.client;

import com.npclive.NpcLive;
import com.npclive.client.ui.Ink;
import com.npclive.client.ui.Paper;
import com.npclive.entity.Resident;
import com.npclive.net.Net;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Разговор: фраза — открытка с маркой, ответы — бирки на ниточках. */
public final class TalkScreen extends Paper {
    private static final int ROWS = 3, STEP = 17, TEXT = 236;
    private final Resident npc;
    private Net.Talk talk;
    private Say say;
    private long since, answersAt;
    private int row, spoken, hot = -1;
    private boolean sent, over;
    private final RandomSource rnd = RandomSource.create();

    TalkScreen(Resident npc, Net.Talk t) {
        this.npc = npc;
        line(t);
    }

    Resident npc() { return npc; }

    void line(Net.Talk t) {
        talk = t;
        say = new Say(t.text(), TEXT);
        since = Util.getMillis() + (row == 0 && spoken == 0 && answersAt == 0 ? 380 : 90);
        row = 0;
        spoken = 0;
        answersAt = -1;
        sent = false;
        hot = -1;
    }

    /** Сервер закончил разговор. */
    void finish() {
        over = true;
        if (Minecraft.getInstance().screen == this) Minecraft.getInstance().setScreen(null);
    }

    @Override
    public void removed() {
        if (!over) PacketDistributor.sendToServer(new Net.Pick(-1));
        over = true;
        Cam.end();
    }

    private long ms() { return Util.getMillis() - since; }
    private int base() { return row == 0 ? 0 : say.shownAt(say.before(row)); }
    private int seen() { return Math.min(say.shown(ms() + base()), say.before(row + ROWS)); }
    private boolean full() { return seen() >= say.before(row + ROWS); }
    private boolean last() { return row + ROWS >= say.rows; }

    /** Щелчок: договорить сразу, перевернуть открытку или ничего. */
    private void hurry() {
        if (!full()) since = Util.getMillis() - 1_000_000;
        else if (!last()) {
            row += ROWS;
            since = Util.getMillis();
            sound("page", 1.1F);
        }
    }

    private void choose(int i) {
        if (sent || answersAt < 0 || i < 0 || i >= talk.answers().size()) return;
        sent = true;
        sound("pen", 1);
        PacketDistributor.sendToServer(new Net.Pick(i));
    }

    @Override
    public void tick() {
        if (npc.isRemoved() || minecraft.player == null || !minecraft.player.isAlive()) {
            onClose();
            return;
        }
        int n = seen();
        if (n > spoken && talk.voice() < 8 && ms() > 0) {
            char c = say.letter(n - 1);
            if (Character.isLetterOrDigit(c) && minecraft.level.getGameTime() % 2 == 0) {
                float p = talk.pitch() * (0.92F + rnd.nextFloat() * 0.18F + (Character.toLowerCase(c) % 7) * 0.014F);
                Vec3 m = npc.mouth();
                minecraft.getSoundManager().play(new SimpleSoundInstance(NpcLive.sound("voice" + talk.voice()), SoundSource.NEUTRAL, 0.75F, Mth.clamp(p, 0.5F, 2), rnd, m.x, m.y, m.z));
            }
        }
        spoken = n;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        int n = code - GLFW.GLFW_KEY_1;
        if (n >= 0 && n < 9) choose(n);
        else if (code == GLFW.GLFW_KEY_SPACE || code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_E) {
            if (answersAt >= 0 && hot >= 0) choose(hot);
            else hurry();
        } else if (code == GLFW.GLFW_KEY_DOWN || code == GLFW.GLFW_KEY_UP) hot = Math.floorMod(hot + (code == GLFW.GLFW_KEY_DOWN ? 1 : hot < 0 ? 0 : -1), talk.answers().size());
        else return super.keyPressed(code, scan, mods);
        return true;
    }

    @Override
    protected void paint(GuiGraphics g, float pt) {
        float in = Cam.bars();
        int bar = Math.round(22 * in);
        g.fill(0, 0, W, bar, 0xFF18141A);
        g.fill(0, H - bar, W, H, 0xFF18141A);
        int w = TEXT + 86, h = 98, x = Math.max(8, (W - w - 160) / 2), y = H - 28 - h + Math.round((1 - in) * 60);
        // ---- открытка
        g.fill(x + 3, y + 4, x + w + 3, y + h + 4, 0x50201A20);
        Ink.pic(g, "card", x, y, w, h);
        Ink.pic(g, "postmark", x + w - 80, y + 5, 70, 42, 0x70FFFFFF);
        portrait(g, x + 12, y + 12);
        int tx = x + 70, nw = Ink.title(g, npc.title().isEmpty() ? tr("talk.npc_live.nobody") : npc.title(), tx, y + 14, Ink.INK, 0);
        if (!npc.job().isEmpty()) Ink.text(g, npc.job(), tx + nw + 7, y + 14, Ink.SOFT, 0);
        for (int i = 0; i < ROWS; i++) g.fill(tx, y + 43 + i * STEP, x + w - 14, y + 44 + i * STEP, 0xFF000000 | Ink.LINE);
        int n = ms() < 0 ? 0 : seen();
        say.draw(g, tx, y + 32, row, ROWS, n, STEP, Dolls.age());
        if (full() && !last()) Ink.icon(g, "i_down", x + w - 18, y + h - 12 + Mth.sin(Dolls.age() * 0.3F) * 1.5F);
        if (full() && last() && answersAt < 0 && ms() > 0) answersAt = Util.getMillis();
        // ---- ответы
        boolean on = false;
        if (answersAt >= 0) {
            int c = talk.answers().size(), aw = 0;
            for (Net.Choice a : talk.answers()) aw = Math.max(aw, Ink.width(Say.local(a.text())) + 34 + (a.kind() == 1 ? 14 : 0));
            aw = Mth.clamp(aw, 110, Math.max(110, W - x - w - 26));
            for (int i = 0; i < c; i++) {
                Net.Choice a = talk.answers().get(i);
                float k = Mth.clamp((Util.getMillis() - answersAt - i * 70) / 190F, 0, 1);
                if (k <= 0) continue;
                k = 1 - (1 - k) * (1 - k);
                int ay = y + h - (c - i) * 28 + 2, ax = x + w + 13 + Math.round((1 - k) * 26);
                boolean o = over(ax, ay, aw, 25);
                if (o) hot = i;
                on |= o;
                boolean h2 = hot == i;
                if (h2) ax -= 4;
                g.fill(x + w - 3, ay + 12, ax + 7, ay + 13, 0xFF966854);
                g.fill(ax + 2, ay + 3, ax + aw + 2, ay + 27, 0x40201A20);
                Ink.pic(g, h2 ? "tag_hot" : "tag", ax, ay, aw, 25);
                Ink.text(g, Ink.fit(Say.local(a.text()), aw - 30 - (a.kind() == 1 ? 14 : 0)), ax + 19, ay + 9, h2 ? Ink.RED : Ink.INK, 0);
                if (a.kind() == 1) Ink.icon(g, "i_quest", ax + aw - 13, ay + 12);
                if (clicked && o) {
                    choose(i);
                    clicked = false;
                }
            }
        }
        if (clicked) hurry();
    }

    /** Лицо на марке. */
    private void portrait(GuiGraphics g, int x, int y) {
        g.fill(x + 5, y + 5, x + 41, y + 49, 0xFFCEDEE6);
        begin(g, "stamp", x + 7, y + 5, 32, 44, 1);
        Dolls.draw(g, "stamp", npc.look(), com.npclive.entity.Anim.STAND, npc.face(), net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.item.ItemStack.EMPTY, x + 23, y + 98, 42, 18 + Mth.sin(Dolls.age() * 0.05F) * 5, 2, Dolls.age());
        end(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        Ink.pic(g, "stampframe", x, y, 46, 54);
        g.pose().popPose();
    }
}
