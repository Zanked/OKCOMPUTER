package com.retrotech.client.os;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.api.GameDisc;
import com.retrotech.api.OsAddons;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.net.ModNetwork;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Диск в дисководе: значок на рабочем столе справа вверху и карточка «Играть / Извлечь». Карточка сама открывается,
 * когда диск только что вставили. Без диска здесь ничего не рисуется.
 */
final class DiscTray {
    private static final int IX = W - 62, IY = 20, IW = 56, IH = 54;
    private static final int PAD = 12, TEXT_W = 142;

    private final OsScreen os;
    /** Чей значок сейчас на столе и когда он появился. */
    private String shown = "";
    private long shownAt;
    private boolean open;
    private long openAt;
    private long autoUntil;

    DiscTray(OsScreen os) {
        this.os = os;
    }

    /** Диск в дисководе этого компьютера (пустой стек — нет). */
    private ItemStack stack() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(os.pos) instanceof ComputerBlockEntity be ? be.disc() : ItemStack.EMPTY;
    }

    private static OsAddons.Program programOf(ItemStack s) {
        return !s.isEmpty() && s.getItem() instanceof GameDisc d ? OsAddons.program(d.program(s)) : null;
    }

    /** Диск с этой программой ещё в дисководе. */
    boolean has(String program) {
        ItemStack s = stack();
        return !s.isEmpty() && s.getItem() instanceof GameDisc d && program.equals(d.program(s));
    }

    void autoplay() {
        autoUntil = System.nanoTime() + 180_000_000_000L;            // сначала ОС грузится, потом игрок снимает блокировку
    }

    // ------------------------------------------------------------------ значок на столе
    void renderIcon(GuiGraphics g, int mx, int my) {
        OsAddons.Program p = programOf(stack());
        String id = p == null ? "" : p.id();
        if (!id.equals(shown)) {
            shown = id;
            shownAt = System.nanoTime();
            if (p == null) open = false;
        }
        if (p == null) return;
        if (autoUntil != 0) {
            if (System.nanoTime() < autoUntil) openCard();
            autoUntil = 0;
        }
        boolean over = in(IX, IY, IW, IH, mx, my);
        float hv = Anim.to(Anim.key(IX, IY, 40), over, 1);
        if (hv > 0.02F) rect(g, IX, IY, IW, IH, 4, Theme.alpha(0xFFFFFFFF, (int) (50 * hv)));
        float pop = Anim.easeOutBack((System.nanoTime() - shownAt) / 1e9F / 0.4F);
        float sc = 0.4F + 0.6F * pop;
        int cx = IX + IW / 2;
        g.pose().pushPose();
        g.pose().translate(cx - 14 * sc, IY + 4 + 14 * (1 - sc), 0);
        Glass.appIcon(g, p.icon(), 0, 0, sc);
        g.pose().popPose();
        String t = tr(p.title());
        int cut = t.length() > 9 ? split(t) : -1;
        label(g, cut < 0 ? t : t.substring(0, cut), cx, IY + 35);
        if (cut >= 0) label(g, t.substring(cut + 1), cx, IY + 44);
    }

    /** Подпись под значком: белая с тенью, чтобы читалась на любых обоях. */
    private static void label(GuiGraphics g, String s, int cx, int y) {
        textCentered(g, s, cx + 1, y + 1, 0x90000000, false, IW + 4);
        textCentered(g, s, cx, y, Theme.WHITE, false, IW + 4);
    }

    /** Пробел ближе всего к середине (подпись в две строки); −1 — делить негде. */
    private static int split(String t) {
        int best = -1;
        for (int i = 1; i < t.length() - 1; i++)
            if (t.charAt(i) == ' ' && (best < 0 || Math.abs(2 * i - t.length()) < Math.abs(2 * best - t.length()))) best = i;
        return best;
    }

    boolean clickIcon(int x, int y) {
        if (shown.isEmpty() || !in(IX, IY, IW, IH, x, y)) return false;
        os.click();
        openCard();
        return true;
    }

    List<MenuItem> menu(int x, int y) {
        OsAddons.Program p = programOf(stack());
        if (p == null || !in(IX, IY, IW, IH, x, y)) return null;
        return List.of(MenuItem.of(tr("os.retrotech.disc.play"), OsAtlas.G_PLAY, () -> os.launch(p)),
                MenuItem.of(tr("os.retrotech.disc.open"), OsAtlas.G_INFO, this::openCard), MenuItem.SEP,
                MenuItem.of(tr("os.retrotech.disc.eject"), OsAtlas.G_BOX, this::eject));
    }

    // ------------------------------------------------------------------ карточка
    boolean cardOpen() {
        return open && !shown.isEmpty();
    }

    private void openCard() {
        if (!open) openAt = System.nanoTime();
        open = true;
    }

    void closeCard() {
        open = false;
    }

    /** Enter на открытой карточке — то же, что «Играть». */
    void play() {
        OsAddons.Program p = programOf(stack());
        if (p == null) return;
        os.click();
        open = false;
        os.launch(p);
    }

    private void eject() {
        open = false;
        PacketDistributor.sendToServer(new ModNetwork.DiscEject(os.pos));
    }

    /** {x, y, w, h} карточки. */
    private static int[] box(OsAddons.Program p) {
        int w = PAD * 3 + p.cover().w() + TEXT_W, h = Math.max(100, p.cover().h() + PAD * 2);
        return new int[] {(W - w) / 2, (H - h) / 2 - 6, w, h};
    }

    private static int[] playButton(OsAddons.Program p, int[] b) {
        return new int[] {b[0] + PAD * 2 + p.cover().w(), b[1] + b[3] - PAD - 16, 62, 16};
    }

    private static int[] ejectButton(OsAddons.Program p, int[] b) {
        int[] q = playButton(p, b);
        return new int[] {q[0] + q[2] + 6, q[1], Ui.buttonWidth(tr("os.retrotech.disc.eject"), null), 16};
    }

    void renderCard(GuiGraphics g, int mx, int my) {
        ItemStack s = stack();
        OsAddons.Program p = programOf(s);
        if (p == null) return;
        float a = Anim.easeOut((System.nanoTime() - openAt) / 1e9F / 0.18F), was = fade;
        fade = was * a;
        rawFill(g, 0, 0, W, H, 0x66000000);
        int[] b = box(p);
        g.pose().pushPose();
        g.pose().translate(0, 6 * (1 - a), 0);
        shadow(g, b[0], b[1], b[2], b[3], 4, 90);
        rect(g, b[0], b[1], b[2], b[3], 4, Theme.BG);
        outline(g, b[0], b[1], b[2], b[3], 4, Theme.dark ? 0x30FFFFFF : 0x20000000);
        int cx = b[0] + PAD, cy = b[1] + (b[3] - p.cover().h()) / 2, cw = p.cover().w(), ch = p.cover().h();
        sprite(g, p.cover(), cx, cy);
        roundCorners(g, cx, cy, cw, ch, Theme.BG);
        int tx = cx + cw + PAD, ty = b[1] + PAD + 1;
        text(g, tr("os.retrotech.disc.kicker"), tx, ty, Theme.ACCENT, true, TEXT_W - 14);
        text(g, tr(p.title()), tx, ty + 13, Theme.TEXT, true, TEXT_W);
        int y = ty + 25;
        for (String line : tr(p.info()).split("\n")) {
            text(g, line, tx, y, Theme.TEXT2, false, TEXT_W);
            y += 10;
        }
        String note = p.note().apply(s);
        if (!note.isEmpty()) {
            glyph(g, OsAtlas.G_STAR, tx, y + 3, 0xFFFFB800);
            text(g, note, tx + 10, y + 3, Theme.TEXT, false, TEXT_W - 10);
        }
        int[] q = playButton(p, b), e = ejectButton(p, b), x = closeButton(b);
        button(g, q, tr("os.retrotech.disc.play"), Theme.ACCENT, Theme.WHITE, OsAtlas.G_PLAY, in(q[0], q[1], q[2], q[3], mx, my), 41);
        button(g, e, tr("os.retrotech.disc.eject"), Theme.CONTROL, Theme.TEXT, null, in(e[0], e[1], e[2], e[3], mx, my), 42);
        Ui.iconButton(g, OsAtlas.G_X, x[0], x[1], x[2], Theme.TEXT2, in(x[0], x[1], x[2], x[3], mx, my));
        g.pose().popPose();
        fade = was;
    }

    private static int[] closeButton(int[] b) {
        return new int[] {b[0] + b[2] - 18, b[1] + 5, 13, 13};
    }

    private static void button(GuiGraphics g, int[] r, String label, int bg, int fg, Sprite icon, boolean over, int salt) {
        float h = Anim.hover(r[0], r[1], salt, over);
        pill(g, r[0], r[1], r[2], r[3], Theme.mix(bg, Theme.dark && bg == Theme.CONTROL ? 0xFFFFFFFF : 0xFF000000, 0.12F * h));
        int w = width(label, bg == Theme.ACCENT) + (icon != null ? icon.w() + 5 : 0), x = r[0] + (r[2] - w) / 2;
        if (icon != null) {
            glyph(g, icon, x, r[1] + (r[3] - icon.h()) / 2, fg);
            x += icon.w() + 5;
        }
        text(g, label, x, Ui.ty(r[1], r[3]), fg, bg == Theme.ACCENT, r[2]);
    }

    /** Карточка открыта — щелчок достаётся ей: мимо — закрыть. */
    boolean clickCard(int x, int y) {
        OsAddons.Program p = programOf(stack());
        if (p == null) return false;
        int[] b = box(p), q = playButton(p, b), e = ejectButton(p, b), c = closeButton(b);
        if (in(q[0], q[1], q[2], q[3], x, y)) play();
        else if (in(e[0], e[1], e[2], e[3], x, y)) {
            os.click();
            eject();
        } else if (!in(b[0], b[1], b[2], b[3], x, y) || in(c[0], c[1], c[2], c[3], x, y)) {
            os.click();
            open = false;
        }
        return true;
    }
}
