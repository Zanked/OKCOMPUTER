package com.neonandwood.client.studio;

import com.mojang.blaze3d.platform.NativeImage;
import com.neonandwood.sign.SignStudioItem;
import com.neonandwood.sign.StudioNet;
import com.neonandwood.studio.*;
import com.neonandwood.studio.Design.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Мастерская вывесок: слои слева, вывеска в натуральных пикселях, под ней настройки выбранного слоя.
 * Дизайн неизменяемый, поэтому отмена — просто стопка прежних. Кнопки описываются при рисовании: место и действие рядом.
 */
public class StudioScreen extends Screen {
    private static final int INK = 0xFF4A332B, SOFT = 0xFF94796A, PAPER = 0xFFFBF5EA, LINE = 0xFFDCCBB6, SEL = 0xFFE9B78E, SEL_D = 0xFFB4714A,
            HOVER = 0xFFF6E7D3, WHITE = 0xFFFFFDF8, RED = 0xFFB23A34, GREEN = 0xFFA9CBA0, GREEN_D = 0xFF6D9A66;
    /** Краски в духе вывесок старого города. */
    private static final int[] PALETTE = {0xF0E4CE, 0xD9C3A0, 0xC09A66, 0x9D6B3F, 0x7C4B2E, 0x4A2A20, 0xE1B050, 0xE08A3C, 0xB5452F, 0x8A3344, 0xE2A0B0, 0xC65F86,
            0xFFFFFF, 0xB9B4AC, 0x7A7470, 0x3A3240, 0x8DBBA4, 0x5E9C8C, 0x33573A, 0x7E9A4A, 0x9CC4DC, 0x4B86AE, 0x2D5873, 0x7A68B0};
    private static final String[] FONTS = SignFonts.names().toArray(new String[0]);
    private static final int UNDO = 80;

    private record Hot(int x, int y, int w, int h, Runnable click, IntConsumer wheel) {
        boolean in(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    private enum Tool { BRUSH, ERASER, FILL, PICK }

    private final InteractionHand hand;
    private final BlockPos target;
    private final Design initial;
    private Design d;
    private int sel;
    private final Deque<Design> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private boolean lit = true, gallery, second, syncing;
    private Tool tool = Tool.BRUSH;
    private int brush = 1, color = PALETTE[8], scroll;
    private Component note;
    private long noteUntil;

    private final List<Hot> hots = new ArrayList<>();
    private EditBox textBox, hexBox;
    private int W, H, left, top, px, py, pw, ph, fx, fy, mx, my;
    private SignPicture.Textures textures;
    private SignPicture picture;
    private Design shown;
    private boolean shownLit;
    private final List<SignPicture> thumbs = new ArrayList<>();
    private final List<Design> thumbDesigns = new ArrayList<>();
    private final List<Path> thumbFiles = new ArrayList<>();
    private float scale, ox, oy;
    private int dragX, dragY, startX, startY, lastX, lastY;
    private boolean dragging, painting;

    public StudioScreen(InteractionHand hand, BlockPos target, Design design) {
        super(Component.translatable("gui.neon_and_wood.studio.title"));
        this.hand = hand;
        this.target = target;
        this.initial = design;
        this.d = design;
        this.sel = design.layers().size() - 1;
    }

    // ------------------------------------------------------------------ жизнь экрана
    @Override
    protected void init() {
        if (textures == null) textures = new SignPicture.Textures();
        W = Math.min(width - 6, 436);
        H = Math.min(height - 6, 256);
        left = (width - W) / 2;
        top = (height - H) / 2;
        px = left + 118;
        py = top + 24;
        pw = W - 126;
        ph = H - 154;
        textBox = box(Design.MAX_TEXT);
        textBox.setFilter(s -> s.chars().allMatch(c -> SignFonts.has((char) c)));
        textBox.setResponder(s -> {
            if (!syncing && layer() instanceof Text t && !t.text().equals(s)) change(text(t, s, t.font(), t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing(), t.maxW(), t.vertical(), t.rainbow()));
        });
        hexBox = box(6);
        hexBox.setFilter(s -> s.matches("[0-9a-fA-F]*"));
        hexBox.setResponder(s -> {
            if (!syncing && s.length() == 6) paintWith(Integer.parseInt(s, 16));
        });
        sync();
    }

    private EditBox box(int max) {
        EditBox b = new EditBox(font, 0, 0, 60, 10, Component.empty());
        b.setBordered(false);
        b.setMaxLength(max);
        b.setTextColor(0xFFFFF6E8);
        b.setVisible(false);
        addRenderableWidget(b);
        return b;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (gallery) {
            gallery = false;
            return;
        }
        if (!d.equals(initial) && SignCode.encode(d).length > SignCode.MAX_BYTES) {   // не отправить — не теряем работу
            say("gui.neon_and_wood.studio.big");
            return;
        }
        super.onClose();
    }

    @Override
    public void removed() {
        if (picture != null) picture.close();
        picture = null;
        clearThumbs();
        if (textures != null) textures.close();
        textures = null;
        if (d.equals(initial) || minecraft == null || minecraft.player == null || minecraft.getConnection() == null || SignCode.encode(d).length > SignCode.MAX_BYTES) return;
        if (target != null) {
            PacketDistributor.sendToServer(new StudioNet.EditSign(target, d));
            return;
        }
        ItemStack stack = minecraft.player.getItemInHand(hand);
        if (stack.getItem() instanceof SignStudioItem) stack.set(com.neonandwood.NeonAndWood.DESIGN.get(), d);   // сразу, без ожидания сервера
        PacketDistributor.sendToServer(new StudioNet.SetDesign(hand == InteractionHand.OFF_HAND, d));
    }

    // ------------------------------------------------------------------ правка
    private Layer layer() {
        return sel >= 0 && sel < d.layers().size() ? d.layers().get(sel) : null;
    }

    private void remember() {
        undo.push(d);
        while (undo.size() > UNDO) undo.removeLast();
        redo.clear();
    }

    private void set(Design n) {
        if (n.equals(d)) return;
        remember();
        d = n;
        sel = Math.min(sel, d.layers().size() - 1);
        sync();
    }

    private Design with(Layer l) {
        List<Layer> all = new ArrayList<>(d.layers());
        all.set(sel, l);
        return new Design(d.w(), d.h(), all);
    }

    private void change(Layer l) {
        set(with(l));
    }

    /** Поля ввода показывают выбранный слой. */
    private void sync() {
        if (textBox == null) return;
        syncing = true;
        String t = layer() instanceof Text x ? x.text() : "";
        if (!textBox.getValue().equals(t)) {
            textBox.setWidth(Math.min(150, pw) - 9);                                // сначала ширина: по ней поле решает, что прокрутить
            textBox.setValue(t);
        }
        String hex = String.format("%06X", current());
        if (!hexBox.getValue().equalsIgnoreCase(hex)) hexBox.setValue(hex);
        syncing = false;
    }

    private void step(Deque<Design> from, Deque<Design> to) {
        if (from.isEmpty()) return;
        to.push(d);
        d = from.pop();
        sel = Math.min(sel < 0 ? 0 : sel, d.layers().size() - 1);
        sync();
    }

    private void add(Layer l) {
        if (d.layers().size() >= Design.MAX_LAYERS) {
            say("gui.neon_and_wood.studio.full");
            return;
        }
        List<Layer> all = new ArrayList<>(d.layers());
        int at = l instanceof Board ? 0 : all.size();                               // подложка — вниз, остальное — поверх
        all.add(at, l);
        remember();
        d = new Design(d.w(), d.h(), all);
        sel = at;
        scroll = 0;
        sync();
    }

    private void move(int by) {
        int to = sel + by;
        if (layer() == null || to < 0 || to >= d.layers().size()) return;
        List<Layer> all = new ArrayList<>(d.layers());
        all.add(to, all.remove(sel));
        set(new Design(d.w(), d.h(), all));
        sel = to;
        sync();
    }

    private void delete() {
        if (layer() == null) return;
        List<Layer> all = new ArrayList<>(d.layers());
        all.remove(sel);
        set(new Design(d.w(), d.h(), all));
    }

    /** Новый размер: правая и нижняя части сдвигаются, широкие подложки растягиваются. */
    private void resize(int w, int h) {
        w = Math.max(1, Math.min(Design.MAX_W, w));
        h = Math.max(1, Math.min(Design.MAX_H, h));
        int dx = (w - d.w()) * 32, dy = (h - d.h()) * 32, cw = d.w() * 32, ch = d.h() * 32, nw = w * 32, nh = h * 32;
        List<Layer> all = new ArrayList<>();
        for (Layer l : d.layers()) {
            all.add(switch (l) {
                case Board b -> {
                    boolean wide = b.bw() * 2 > cw, high = b.bh() * 2 > ch;
                    yield new Board(b.shape(), wide ? b.x() : shift(b.x(), cw, dx), high ? b.y() : shift(b.y(), ch, dy), wide ? b.bw() + dx : b.bw(), high ? b.bh() + dy : b.bh(),
                            b.sprite(), b.color(), b.edge(), b.edgeColor());
                }
                case Text t -> new Text(t.font(), t.text(), shift(t.x(), cw, dx), shift(t.y(), ch, dy), t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing(),
                        t.maxW() == 0 ? 0 : Math.max(16, t.maxW() + dx), t.vertical(), t.rainbow());
                case Icon i -> new Icon(i.icon(), shift(i.x(), cw, dx), shift(i.y(), ch, dy), i.scale());
                case Pixels p -> crop(p, nw, nh);
            });
        }
        set(new Design(w, h, all));
    }

    private static int shift(int v, int size, int by) {
        return Math.max(0, v * 3 < size ? v : v * 3 > size * 2 ? v + by : v + by / 2);
    }

    /** Рисунок на весь холст w x h. */
    private static Pixels crop(Pixels p, int w, int h) {
        byte[] n = new byte[w * h];
        for (int y = 0; y < p.ph(); y++) for (int x = 0; x < p.pw(); x++) {
            int X = x + p.x(), Y = y + p.y();
            if (X < w && Y < h) n[Y * w + X] = p.data()[y * p.pw() + x];
        }
        return new Pixels(0, 0, w, h, p.palette(), n, p.raise(), p.glow());
    }

    private static Text text(Text t, String s, String f, int size, Look look, int c, int o, int arc, int sp, int maxW, boolean v, boolean r) {
        return new Text(f, s, t.x(), t.y(), size, look, c, o, arc, sp, maxW, v, r);
    }

    private int current() {
        return switch (layer()) {
            case Board b -> second ? b.edgeColor() : b.color();
            case Text t -> second && t.outline() >= 0 ? t.outline() : t.look() == Look.GOLD ? Painter.GOLD : t.color();
            case null, default -> color;
        };
    }

    private void paintWith(int c) {
        color = c;
        switch (layer()) {
            case Board b -> change(second ? new Board(b.shape(), b.x(), b.y(), b.bw(), b.bh(), b.sprite(), b.color(), b.edge() == Edge.NONE || b.edge() == Edge.GOLD ? Edge.WIDE : b.edge(), c)
                    : new Board(b.shape(), b.x(), b.y(), b.bw(), b.bh(), b.sprite(), c, b.edge(), b.edgeColor()));
            case Text t -> change(text(t, t.text(), t.font(), t.size(), t.look() == Look.GOLD && !second ? Look.RAISED : t.look(), second ? t.color() : c, second ? c : t.outline(), t.arc(), t.spacing(), t.maxW(), t.vertical(), !second ? false : t.rainbow()));
            case null, default -> { }
        }
        sync();
    }

    private void say(String key, Object... args) {
        note = Component.translatable(key, args);
        noteUntil = Util.getMillis() + 3500;
    }

    // ------------------------------------------------------------------ рисование меню
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        mx = mouseX;
        my = mouseY;
        textBox.setVisible(false);
        hexBox.setVisible(false);
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {
        super.renderBackground(g, mouseX, mouseY, pt);
        hots.clear();
        g.fill(left + 3, top + 4, left + W + 3, top + H + 4, 0x40000000);
        card(g, left, top, W, H, PAPER, INK);
        header(g);
        if (gallery) {
            gallery(g);
            return;
        }
        layers(g);
        preview(g);
        fx = px;
        fy = py + ph + 5;
        switch (layer()) {
            case Board b -> board(g, b);
            case Text t -> text(g, t);
            case Icon i -> icon(g, i);
            case Pixels p -> pixels(g, p);
            case null -> g.drawWordWrap(font, Component.translatable("gui.neon_and_wood.studio.empty"), px + 2, fy + 4, pw - 4, SOFT);
        }
        footer(g);
    }

    private static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x + 1, y, x + w - 1, y + h, border);
        g.fill(x, y + 1, x + w, y + h - 1, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private void hot(int x, int y, int w, int h, Runnable click, IntConsumer wheel) {
        hots.add(new Hot(x, y, w, h, click, wheel));
    }

    private void button(GuiGraphics g, int x, int y, int w, Component label, boolean on, Runnable click) {
        card(g, x, y, w, 15, on ? SEL : over(x, y, w, 15) ? HOVER : WHITE, on ? SEL_D : LINE);
        String s = font.plainSubstrByWidth(label.getString(), w - 4);
        g.drawString(font, s, x + (w - font.width(s)) / 2 + 1, y + 4, INK, false);
        hot(x, y, w, 15, click, null);
    }

    /** Место под элемент шириной w: слева направо с переносом. */
    private int place(int w) {
        if (fx > px && fx + w > px + pw) {
            fx = px;
            fy += 17;
        }
        int x = fx;
        fx += w + 3;
        return x;
    }

    private void newRow() {
        if (fx == px) return;
        fx = px;
        fy += 17;
    }

    private void toggle(GuiGraphics g, String key, boolean on, Runnable click) {
        Component c = Component.translatable("gui.neon_and_wood.studio." + key);
        int w = font.width(c) + 10, x = place(w);
        button(g, x, fy, w, c, on, click);
    }

    /** «Название ‹ значение ›»: щелчок по краям или колёсико; Shift — по 5. */
    private void stepper(GuiGraphics g, String key, int v, IntConsumer by) {
        Component c = Component.translatable("gui.neon_and_wood.studio." + key);
        value(g, c, Integer.toString(v), 20, n -> by.accept(n * (hasShiftDown() ? 5 : 1)));
    }

    private void cycle(GuiGraphics g, String key, String shown, int width, IntConsumer by) {
        value(g, key == null ? Component.empty() : Component.translatable("gui.neon_and_wood.studio." + key), shown, width, by);
    }

    private void value(GuiGraphics g, Component c, String s, int width, IntConsumer by) {
        int lw = font.width(c), gap = lw == 0 ? 0 : 3, w = lw + gap + width + 22, x = place(w), y = fy;
        g.drawString(font, c, x, y + 4, SOFT, false);
        int bx = x + lw + gap;
        card(g, bx, y, width + 22, 15, WHITE, LINE);
        for (int i = 0; i < 2; i++) {
            int ax = i == 0 ? bx : bx + width + 11;
            if (over(ax, y, 11, 15)) g.fill(ax + 1, y + 1, ax + 10, y + 14, HOVER);
            g.drawString(font, i == 0 ? "<" : ">", ax + 3, y + 4, SEL_D, false);
            int n = i == 0 ? -1 : 1;
            hot(ax, y, 11, 15, () -> by.accept(n), null);
        }
        s = font.plainSubstrByWidth(s, width);
        g.drawString(font, s, bx + 11 + (width - font.width(s)) / 2, y + 4, INK, false);
        hot(bx + 11, y, width, 15, () -> by.accept(1), by);
    }

    private static <T extends Enum<T>> T next(T[] all, T v, int by) {
        return all[Math.floorMod(v.ordinal() + by, all.length)];
    }

    private static String name(String group, Enum<?> v) {
        return Component.translatable("gui.neon_and_wood.studio." + group + "." + v.name().toLowerCase(java.util.Locale.ROOT)).getString();
    }

    private void palette(GuiGraphics g) {
        newRow();
        int cur = current(), y = fy, n = 12;
        for (int i = 0; i < PALETTE.length; i++) {
            int c = PALETTE[i], x = px + i % n * 13, cy = y + i / n * 13;
            card(g, x, cy, 12, 12, 0xFF000000 | c, c == cur ? 0xFF000000 : over(x, cy, 12, 12) ? SEL_D : LINE);
            hot(x, cy, 12, 12, () -> paintWith(c), null);
        }
        int hx = px + n * 13 + 4;
        if (hx + 46 <= px + pw) {
            card(g, hx, y, 46, 12, 0xFF3A2C28, INK);
            place(hexBox, hx + 5, y + 2, 40);
            card(g, hx, y + 13, 46, 12, 0xFF000000 | cur, INK);
        }
    }

    private void place(EditBox b, int x, int y, int w) {
        b.setX(x);
        b.setY(y);
        b.setWidth(w);
        b.setVisible(true);
    }

    // ------------------------------------------------------------------ части
    private void header(GuiGraphics g) {
        g.drawString(font, title, left + 9, top + 9, INK, false);
        int x = left + W - 7;
        record B(String key, boolean on, Runnable run) {}
        for (B b : new B[] {new B("paste", false, this::paste), new B("copy", false, () -> {
            minecraft.keyboardHandler.setClipboard(SignCode.toText(d));
            say("gui.neon_and_wood.studio.copied");
        }), new B("save", false, this::save), new B("ready", gallery, () -> {
            gallery = !gallery;
            scroll = 0;
            if (gallery) loadThumbs();
        })}) {
            Component c = Component.translatable("gui.neon_and_wood.studio." + b.key());
            int w = font.width(c) + 10;
            x -= w;
            button(g, x, top + 5, w, c, b.on(), b.run());
            x -= 3;
        }
    }

    private void footer(GuiGraphics g) {
        int y = top + H - 20;
        fx = left + 8;
        fy = y;
        int keepX = px, keepW = pw;
        px = left + 8;
        pw = W - 90;
        stepper(g, "width", d.w(), n -> resize(d.w() + Integer.signum(n), d.h()));
        stepper(g, "height", d.h(), n -> resize(d.w(), d.h() + Integer.signum(n)));
        toggle(g, "night", !lit, () -> lit = !lit);
        px = keepX;
        pw = keepW;
        int dx = left + W - 78;
        card(g, dx, y, 70, 15, over(dx, y, 70, 15) ? 0xFFBEDAB6 : GREEN, GREEN_D);
        Component done = Component.translatable("gui.neon_and_wood.studio.done");
        g.drawString(font, done, dx + 35 - font.width(done) / 2, y + 4, INK, false);
        hot(dx, y, 70, 15, this::onClose, null);
        if (note != null && Util.getMillis() < noteUntil) {
            int w = Math.min(pw - 8, font.width(note) + 12);
            card(g, px + (pw - w) / 2, py + 4, w, 15, 0xFF4A332B, 0xFF2C1D18);
            g.drawString(font, font.plainSubstrByWidth(note.getString(), w - 8), px + (pw - w) / 2 + 6, py + 8, 0xFFFFF1DC, false);
        }
    }

    private Component label(Layer l) {
        return switch (l) {
            case Board b -> Component.translatable("gui.neon_and_wood.studio.layer.board");
            case Text t -> Component.literal("«" + t.text() + "»");
            case Icon i -> Component.translatable("gui.neon_and_wood.studio.icon." + i.icon());
            case Pixels p -> Component.translatable("gui.neon_and_wood.studio.layer.pixels");
        };
    }

    private void layers(GuiGraphics g) {
        int x = left + 8, w = 104, y = top + 24, rows = Math.max(3, (H - 24 - 80) / 14), n = d.layers().size();
        card(g, x, y, w, rows * 14 + 4, 0xFFF3E8D8, LINE);
        scroll = Math.max(0, Math.min(scroll, n - rows));
        hot(x, y, w, rows * 14 + 4, () -> { }, by -> scroll -= Integer.signum(by));
        for (int i = 0; i < Math.min(rows, n - scroll); i++) {                       // верхний слой — первым
            int k = n - 1 - scroll - i, ry = y + 2 + i * 14;
            boolean on = k == sel;
            if (on || over(x + 2, ry, w - 4, 13)) g.fill(x + 2, ry, x + w - 2, ry + 13, on ? SEL : HOVER);
            g.drawString(font, font.plainSubstrByWidth(label(d.layers().get(k)).getString(), w - 10), x + 5, ry + 3, INK, false);
            hot(x + 2, ry, w - 4, 13, () -> {
                sel = k;
                second = false;
                sync();
            }, by -> scroll -= Integer.signum(by));
        }
        y += rows * 14 + 7;
        button(g, x, y, 33, Component.literal("▲"), false, () -> move(1));
        button(g, x + 35, y, 34, Component.literal("▼"), false, () -> move(-1));
        button(g, x + 71, y, 33, Component.literal("✕"), false, this::delete);
        y += 17;
        int cw = d.w() * 32, ch = d.h() * 32;
        button(g, x, y, 51, Component.translatable("gui.neon_and_wood.studio.add.board"), false, () -> add(new Board(Shape.ROUND, 2, 2, cw - 4, ch - 4, Sprite.WOOD, 0x7C4B2E, Edge.WIDE, 0x4A2A20)));
        button(g, x + 53, y, 51, Component.translatable("gui.neon_and_wood.studio.add.text"), false, () -> add(new Text("lobster", "Sign", cw / 2, ch / 2, Math.min(26, ch / 2), Look.RAISED, 0xF0E4CE, 0x4A2A20, 0, 0, 0, false, false)));
        y += 17;
        button(g, x, y, 51, Component.translatable("gui.neon_and_wood.studio.add.icon"), false, () -> add(new Icon("cup", cw / 2, ch / 2, 1)));
        button(g, x + 53, y, 51, Component.translatable("gui.neon_and_wood.studio.add.pixels"), false, () -> add(new Pixels(0, 0, cw, ch, new int[0], new byte[cw * ch], 1, false)));
    }

    private void preview(GuiGraphics g) {
        card(g, px, py, pw, ph, lit ? 0xFFCDB99E : 0xFF3A332F, INK);
        int light = lit ? 0xFFC0AA8D : 0xFF332C29;
        for (int y = py + 8, r = 0; y < py + ph - 1; y += 8, r++) {                  // спокойная кладка
            g.fill(px + 1, y, px + pw - 1, y + 1, light);
            for (int x = px + 8 + (r & 1) * 9; x < px + pw - 1; x += 18) g.fill(x, y - 7, x + 1, y, light);
        }
        if (picture == null || shown != d || shownLit != lit) {
            if (picture != null) picture.close();
            picture = new SignPicture(textures, d, lit);
            shown = d;
            shownLit = lit;
        }
        double gs = minecraft.getWindow().getGuiScale();
        double k = Math.min((pw - 8) / (double) picture.w, (ph - 8) / (double) picture.h);
        scale = (float) (k * gs >= 1 ? Math.floor(k * gs) / gs : k);                 // целое число точек экрана на пиксель вывески
        ox = (float) (Math.round((px + (pw - picture.w * scale) / 2) * gs) / gs);
        oy = (float) (Math.round((py + (ph - picture.h * scale) / 2) * gs) / gs);
        picture.draw(g, ox, oy, scale);
        int x0 = (int) ox, y0 = (int) oy, x1 = Math.round(ox + picture.w * scale), y1 = Math.round(oy + picture.h * scale), c = lit ? 0x60FFFFFF : 0x30FFFFFF;
        g.fill(x0 - 1, y0 - 1, x1 + 1, y0, c);
        g.fill(x0 - 1, y1, x1 + 1, y1 + 1, c);
        g.fill(x0 - 1, y0, x0, y1, c);
        g.fill(x1, y0, x1 + 1, y1, c);
        if (layer() instanceof Pixels && tool != Tool.PICK && over(px, py, pw, ph)) {   // след кисти
            int r = tool == Tool.FILL ? 1 : brush, bx = canvasX(mx) - (r - 1) / 2, by = canvasY(my) - (r - 1) / 2;
            int sx = Math.round(ox + bx * scale), sy = Math.round(oy + by * scale), ex = Math.max(sx + 1, Math.round(ox + (bx + r) * scale)), ey = Math.max(sy + 1, Math.round(oy + (by + r) * scale));
            g.fill(sx, sy, ex, ey, tool == Tool.ERASER ? 0x80FFFFFF : 0xC0000000 | color);
        }
    }

    private int canvasX(double x) {
        return (int) Math.floor((x - ox) / scale);
    }

    private int canvasY(double y) {
        return (int) Math.floor((y - oy) / scale);
    }

    private void board(GuiGraphics g, Board b) {
        cycle(g, "shape", name("shape", b.shape()), 48, n -> change(new Board(next(Shape.values(), b.shape(), n), b.x(), b.y(), b.bw(), b.bh(), b.sprite(), b.color(), b.edge(), b.edgeColor())));
        Sprite[] mats = {Sprite.PAINT, Sprite.WOOD, Sprite.METAL, Sprite.GOLD};
        cycle(g, "material", name("material", b.sprite()), 42, n -> change(new Board(b.shape(), b.x(), b.y(), b.bw(), b.bh(), mats[Math.floorMod(b.sprite().ordinal() + n, 4)], b.color(), b.edge(), b.edgeColor())));
        cycle(g, "edge", name("edge", b.edge()), 48, n -> change(new Board(b.shape(), b.x(), b.y(), b.bw(), b.bh(), b.sprite(), b.color(), next(Edge.values(), b.edge(), n), b.edgeColor())));
        stepper(g, "bw", b.bw(), n -> change(new Board(b.shape(), b.x(), b.y(), b.bw() + n, b.bh(), b.sprite(), b.color(), b.edge(), b.edgeColor())));
        stepper(g, "bh", b.bh(), n -> change(new Board(b.shape(), b.x(), b.y(), b.bw(), b.bh() + n, b.sprite(), b.color(), b.edge(), b.edgeColor())));
        toggle(g, "color.board", !second, () -> aim(false));
        toggle(g, "color.edge", second, () -> aim(true));
        palette(g);
    }

    private void aim(boolean s) {
        second = s;
        sync();
    }

    private void text(GuiGraphics g, Text t) {
        int bw = Math.min(150, pw), x = place(bw);
        card(g, x, fy, bw, 15, 0xFF3A2C28, INK);
        place(textBox, x + 5, fy + 4, bw - 9);
        int f = List.of(FONTS).indexOf(t.font());
        cycle(g, null, Character.toUpperCase(t.font().charAt(0)) + t.font().substring(1), 54, n -> change(text(t, t.text(), FONTS[Math.floorMod(f + n, FONTS.length)], t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing(), t.maxW(), t.vertical(), t.rainbow())));
        cycle(g, null, name("look", t.look()), 56, n -> change(text(t, t.text(), t.font(), t.size(), next(Look.values(), t.look(), n), t.color(), t.outline(), t.arc(), t.spacing(), t.maxW(), t.vertical(), t.rainbow())));
        stepper(g, "size", t.size(), n -> change(text(t, t.text(), t.font(), t.size() + n, t.look(), t.color(), t.outline(), t.arc(), t.spacing(), 0, t.vertical(), t.rainbow())));
        stepper(g, "arc", t.arc(), n -> change(text(t, t.text(), t.font(), t.size(), t.look(), t.color(), t.outline(), t.arc() + n, t.spacing(), t.maxW(), t.vertical(), t.rainbow())));
        stepper(g, "spacing", t.spacing(), n -> change(text(t, t.text(), t.font(), t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing() + n, t.maxW(), t.vertical(), t.rainbow())));
        toggle(g, "vertical", t.vertical(), () -> change(text(t, t.text(), t.font(), t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing(), t.maxW(), !t.vertical(), t.rainbow())));
        toggle(g, "rainbow", t.rainbow(), () -> change(text(t, t.text(), t.font(), t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing(), t.maxW(), t.vertical(), !t.rainbow())));
        toggle(g, "color.text", !second, () -> aim(false));
        toggle(g, "color.outline", second, () -> {
            if (t.outline() >= 0 && second) {                                       // второй щелчок — убрать обводку
                aim(false);
                change(text(t, t.text(), t.font(), t.size(), t.look(), t.color(), -1, t.arc(), t.spacing(), t.maxW(), t.vertical(), t.rainbow()));
            } else {
                if (t.outline() < 0) change(text(t, t.text(), t.font(), t.size(), t.look(), t.color(), 0x4A2A20, t.arc(), t.spacing(), t.maxW(), t.vertical(), t.rainbow()));
                aim(true);
            }
        });
        palette(g);
    }

    private void icon(GuiGraphics g, Icon i) {
        stepper(g, "scale", i.scale(), n -> change(new Icon(i.icon(), i.x(), i.y(), i.scale() + Integer.signum(n))));
        newRow();
        List<String> names = SignIcons.names();
        int step = 22, cols = Math.max(1, pw / step), y = fy + 1;
        for (int k = 0; k < names.size(); k++) {
            int x = px + k % cols * step, iy = y + k / cols * step;
            if (iy + 20 > top + H - 22) break;
            String n = names.get(k);
            boolean on = n.equals(i.icon());
            card(g, x, iy, 20, 20, on ? SEL : over(x, iy, 20, 20) ? HOVER : WHITE, on ? SEL_D : LINE);
            iconPicture(k).draw(g, x + 2, iy + 2, 0.5F);
            hot(x, iy, 20, 20, () -> change(new Icon(n, i.x(), i.y(), i.scale())), null);
        }
    }

    private final java.util.Map<Integer, SignPicture> icons = new java.util.HashMap<>();

    private SignPicture iconPicture(int k) {
        return icons.computeIfAbsent(k, n -> new SignPicture(textures, new Design(1, 1, List.of(new Icon(SignIcons.names().get(n), 16, 16, 1))), true));
    }

    private void pixels(GuiGraphics g, Pixels p) {
        for (Tool t : Tool.values()) toggle(g, "tool." + t.name().toLowerCase(java.util.Locale.ROOT), tool == t, () -> tool = t);
        stepper(g, "brush", brush, n -> brush = Math.max(1, Math.min(8, brush + Integer.signum(n))));
        stepper(g, "raise", p.raise(), n -> change(new Pixels(p.x(), p.y(), p.pw(), p.ph(), p.palette(), p.data(), p.raise() + Integer.signum(n), p.glow())));
        toggle(g, "glow", p.glow(), () -> change(new Pixels(p.x(), p.y(), p.pw(), p.ph(), p.palette(), p.data(), p.raise(), !p.glow())));
        palette(g);
        if (fy + 30 + 9 < top + H - 20) g.drawString(font, font.plainSubstrByWidth(Component.translatable("gui.neon_and_wood.studio.drop").getString(), pw), px, fy + 29, SOFT, false);
    }

    // ------------------------------------------------------------------ готовые и свои вывески
    private Path folder() {
        return minecraft.gameDirectory.toPath().resolve("neon_and_wood").resolve("signs");
    }

    private void save() {
        try {
            Files.createDirectories(folder());
            String base = SignStudioItem.caption(d).replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "");
            if (base.isEmpty()) base = "sign";
            Path f = folder().resolve(base + ".txt");
            for (int i = 2; Files.exists(f); i++) f = folder().resolve(base + "-" + i + ".txt");
            Files.writeString(f, SignCode.toText(d));
            say("gui.neon_and_wood.studio.saved", f.getFileName().toString());
        } catch (IOException e) {
            say("gui.neon_and_wood.studio.failed");
        }
    }

    private void paste() {
        Design n = SignCode.fromText(minecraft.keyboardHandler.getClipboard());
        if (n == null) say("gui.neon_and_wood.studio.badcode");
        else open(n);
    }

    private void open(Design n) {
        gallery = false;
        set(n);
        sel = d.layers().size() - 1;
        second = false;
        sync();
    }

    private void loadThumbs() {
        clearThumbs();
        if (Files.isDirectory(folder())) {                                          // свои — первыми
            try (Stream<Path> s = Files.list(folder())) {
                for (Path f : s.filter(q -> q.toString().endsWith(".txt")).sorted().limit(200).toList()) {
                    if (Files.size(f) > SignCode.MAX_BYTES * 2L) continue;
                    Design x = SignCode.fromText(Files.readString(f));
                    if (x != null) thumb(x, f);
                }
            } catch (IOException | RuntimeException e) {
                say("gui.neon_and_wood.studio.failed");
            }
        }
        Presets.ALL.values().forEach(x -> thumb(x, null));
    }

    private void thumb(Design x, Path f) {
        thumbDesigns.add(x);
        thumbFiles.add(f);
        thumbs.add(new SignPicture(textures, x, true));
    }

    private void clearThumbs() {
        thumbs.forEach(SignPicture::close);
        thumbs.clear();
        thumbDesigns.clear();
        thumbFiles.clear();
        icons.values().forEach(SignPicture::close);
        icons.clear();
    }

    private void gallery(GuiGraphics g) {
        int x0 = left + 8, y0 = top + 25, gw = W - 16, cols = Math.max(2, gw / 100), cw = gw / cols, chh = 52, rows = (H - 46) / chh;
        int lines = (thumbs.size() + cols - 1) / cols;
        scroll = Math.max(0, Math.min(scroll, lines - rows));
        hot(x0, y0, gw, rows * chh, () -> { }, by -> scroll -= Integer.signum(by));
        double gs = minecraft.getWindow().getGuiScale();
        for (int i = scroll * cols; i < Math.min(thumbs.size(), (scroll + rows) * cols); i++) {
            int x = x0 + i % cols * cw, y = y0 + (i / cols - scroll) * chh, w = cw - 4, h = chh - 4, k = i;
            boolean mine = thumbFiles.get(i) != null;
            card(g, x, y, w, h, over(x, y, w, h) ? 0xFFD9C6AC : 0xFFCDB99E, over(x, y, w, h) ? SEL_D : LINE);
            SignPicture p = thumbs.get(i);
            double s = Math.min((w - 8) / (double) p.w, (h - 8) / (double) p.h);
            if (s * gs >= 1) s = Math.floor(s * gs) / gs;
            p.draw(g, (float) (x + (w - p.w * s) / 2), (float) (y + (h - p.h * s) / 2), (float) s);
            hot(x, y, w, h, () -> open(thumbDesigns.get(k)), by -> scroll -= Integer.signum(by));
            if (mine) {
                g.drawString(font, "✕", x + w - 9, y + 3, over(x + w - 11, y + 1, 10, 11) ? RED : INK, false);
                hot(x + w - 11, y + 1, 10, 11, () -> {
                    if (!hasShiftDown()) {
                        say("gui.neon_and_wood.studio.sure");
                        return;
                    }
                    try {
                        Files.deleteIfExists(thumbFiles.get(k));
                    } catch (IOException e) {
                        say("gui.neon_and_wood.studio.failed");
                    }
                    loadThumbs();
                }, null);
            }
        }
        g.drawString(font, note != null && Util.getMillis() < noteUntil ? note : Component.translatable("gui.neon_and_wood.studio.gallery"), x0, top + H - 14, SOFT, false);
    }

    // ------------------------------------------------------------------ мышь и клавиши
    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.3F));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        setFocused(null);
        if (button == 0 || button == 1 && !gallery) {
            if (!gallery && x >= px && y >= py && x < px + pw && y < py + ph) {
                press(x, y, button);
                return true;
            }
        }
        if (button != 0) return false;
        for (int i = hots.size() - 1; i >= 0; i--) if (hots.get(i).in(x, y)) {
            Runnable r = hots.get(i).click();
            click();
            r.run();
            return true;
        }
        return false;
    }

    private void press(double x, double y, int button) {
        int cx = canvasX(x), cy = canvasY(y);
        if (layer() instanceof Pixels p) {
            Pixels q = crop(p, d.w() * 32, d.h() * 32);
            boolean erase = tool == Tool.ERASER || button == 1;
            if (tool == Tool.PICK && !erase) {
                int c = pick(q, cx, cy);
                if (c >= 0) color = c;
                tool = Tool.BRUSH;
                sync();
                return;
            }
            remember();
            if (tool == Tool.FILL && !erase) {
                d = with(fill(q, cx, cy));
                return;
            }
            painting = true;
            lastX = cx;
            lastY = cy;
            d = with(stroke(q, cx, cy, cx, cy, erase));
            return;
        }
        if (button != 0) return;
        int hit = at(cx, cy);
        if (hit >= 0 && hit != sel) {
            sel = hit;
            second = false;
            sync();
        }
        if (layer() == null || layer() instanceof Pixels) return;
        remember();
        dragging = true;
        dragX = cx;
        dragY = cy;
        startX = layer() instanceof Board b ? b.x() : layer() instanceof Text t ? t.x() : ((Icon) layer()).x();
        startY = layer() instanceof Board b ? b.y() : layer() instanceof Text t ? t.y() : ((Icon) layer()).y();
    }

    /** Верхний слой под точкой. Рисунок не выбирается щелчком: он закрывал бы всё остальное. */
    private int at(int x, int y) {
        for (int i = d.layers().size() - 1; i >= 0; i--) {
            boolean in = switch (d.layers().get(i)) {
                case Board b -> x >= b.x() && y >= b.y() && x < b.x() + b.bw() && y < b.y() + b.bh();
                case Icon c -> Math.abs(x - c.x()) <= 16 * c.scale() && Math.abs(y - c.y()) <= 16 * c.scale();
                case Text t -> {
                    double w = SignFonts.width(SignFonts.face(t.font()), t.text(), t.size(), t.spacing()), max = t.maxW() > 0 ? t.maxW() : d.w() * 32 - 4;
                    yield t.vertical() ? Math.abs(x - t.x()) <= t.size() / 2 + 2 && Math.abs(y - t.y()) <= t.text().length() * (t.size() + 2 + t.spacing()) / 2
                            : Math.abs(x - t.x()) <= Math.min(w, max) / 2 + 2 && Math.abs(y - t.y()) <= t.size() / 2 + 3;
                }
                case Pixels p -> false;
            };
            if (in) return i;
        }
        return -1;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        int cx = canvasX(x), cy = canvasY(y);
        if (painting && layer() instanceof Pixels p) {
            d = with(stroke(p, lastX, lastY, cx, cy, tool == Tool.ERASER || button == 1));
            lastX = cx;
            lastY = cy;
            return true;
        }
        if (dragging) {
            int nx = startX + cx - dragX, ny = startY + cy - dragY, w = d.w() * 32, h = d.h() * 32;
            d = with(switch (layer()) {
                case Board b -> new Board(b.shape(), snap(nx, (w - b.bw()) / 2), snap(ny, (h - b.bh()) / 2), b.bw(), b.bh(), b.sprite(), b.color(), b.edge(), b.edgeColor());
                case Text t -> new Text(t.font(), t.text(), snap(nx, w / 2), snap(ny, h / 2), t.size(), t.look(), t.color(), t.outline(), t.arc(), t.spacing(), t.maxW(), t.vertical(), t.rainbow());
                case Icon i -> new Icon(i.icon(), snap(nx, w / 2), snap(ny, h / 2), i.scale());
                case Pixels p -> p;
            });
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    /** Прилипание к середине; Shift — без него. */
    private static int snap(int v, int mid) {
        return !hasShiftDown() && Math.abs(v - mid) <= 2 ? mid : v;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if ((dragging || painting) && !undo.isEmpty() && undo.peek().equals(d)) undo.pop();   // просто щёлкнули — отменять нечего
        dragging = painting = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int by = sy > 0 ? 1 : sy < 0 ? -1 : 0;
        if (by != 0) for (int i = hots.size() - 1; i >= 0; i--) if (hots.get(i).wheel() != null && hots.get(i).in(x, y)) {
            hots.get(i).wheel().accept(by);
            return true;
        }
        return super.mouseScrolled(x, y, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean typing = textBox.isFocused() || hexBox.isFocused();
        if (hasControlDown() && !typing) {
            if (key == GLFW.GLFW_KEY_Z && !hasShiftDown()) step(undo, redo);
            else if (key == GLFW.GLFW_KEY_Y || key == GLFW.GLFW_KEY_Z) step(redo, undo);
            else if (key == GLFW.GLFW_KEY_V) paste();
            else return super.keyPressed(key, scan, mods);
            return true;
        }
        if (typing && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            setFocused(null);
            return true;
        }
        if (!typing && key == GLFW.GLFW_KEY_DELETE) {
            delete();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // ------------------------------------------------------------------ свой рисунок
    private static int pick(Pixels p, int x, int y) {
        if (x < 0 || y < 0 || x >= p.pw() || y >= p.ph()) return -1;
        int v = p.data()[y * p.pw() + x];
        return v == 0 ? -1 : p.palette()[v - 1];
    }

    /** Номер цвета в палитре рисунка; если мест нет — ближайший. */
    private record Ink(int[] palette, byte index) {}

    private Ink ink(Pixels p) {
        int[] pal = p.palette();
        for (int i = 0; i < pal.length; i++) if (pal[i] == color) return new Ink(pal, (byte) (i + 1));
        if (pal.length >= 32) {
            boolean[] used = new boolean[33];
            for (byte b : p.data()) used[b] = true;
            for (int i = 1; i <= 32; i++) if (!used[i]) {                            // место освободилось
                int[] n = pal.clone();
                n[i - 1] = color;
                return new Ink(n, (byte) i);
            }
            say("gui.neon_and_wood.studio.colors");
            return new Ink(pal, (byte) (Quantizer.nearest(pal, color) + 1));
        }
        int[] n = java.util.Arrays.copyOf(pal, pal.length + 1);
        n[pal.length] = color;
        return new Ink(n, (byte) n.length);
    }

    private Pixels stroke(Pixels p, int x0, int y0, int x1, int y1, boolean erase) {
        Ink ink = erase ? new Ink(p.palette(), (byte) 0) : ink(p);
        byte[] data = p.data().clone();
        int n = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            int bx = x0 + Math.round((x1 - x0) * i / (float) n) - (brush - 1) / 2, by = y0 + Math.round((y1 - y0) * i / (float) n) - (brush - 1) / 2;
            for (int y = by; y < by + brush; y++) for (int x = bx; x < bx + brush; x++)
                if (x >= 0 && y >= 0 && x < p.pw() && y < p.ph()) data[y * p.pw() + x] = ink.index();
        }
        return new Pixels(p.x(), p.y(), p.pw(), p.ph(), ink.palette(), data, p.raise(), p.glow());
    }

    private Pixels fill(Pixels p, int x, int y) {
        if (x < 0 || y < 0 || x >= p.pw() || y >= p.ph()) return p;
        byte from = p.data()[y * p.pw() + x];
        Ink ink = ink(p);
        if (from == ink.index()) return p;
        byte[] data = p.data().clone();
        ArrayDeque<Integer> q = new ArrayDeque<>();
        q.add(y * p.pw() + x);
        data[y * p.pw() + x] = ink.index();
        while (!q.isEmpty()) {
            int o = q.poll(), cx = o % p.pw(), cy = o / p.pw();
            for (int k = 0; k < 4; k++) {
                int nx = cx + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = cy + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= p.pw() || ny >= p.ph() || data[ny * p.pw() + nx] != from) continue;
                data[ny * p.pw() + nx] = ink.index();
                q.add(ny * p.pw() + nx);
            }
        }
        return new Pixels(p.x(), p.y(), p.pw(), p.ph(), ink.palette(), data, p.raise(), p.glow());
    }

    /** Картинку PNG или файл с кодом можно перетащить прямо в окно игры. */
    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        Path f = files.getFirst();
        try {
            if (Files.size(f) > 16_000_000) {
                say("gui.neon_and_wood.studio.badfile");
                return;
            }
            if (f.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".txt")) {
                Design n = Files.size(f) > SignCode.MAX_BYTES * 2L ? null : SignCode.fromText(Files.readString(f));
                if (n == null) say("gui.neon_and_wood.studio.badcode");
                else open(n);
                return;
            }
            try (InputStream in = Files.newInputStream(f); NativeImage im = NativeImage.read(in)) {
                int w = im.getWidth(), h = im.getHeight();
                int[] argb = new int[w * h];
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int c = im.getPixelRGBA(x, y);
                    argb[y * w + x] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255;
                }
                Pixels p = Quantizer.toPixels(argb, w, h, d.w() * 32, d.h() * 32);
                gallery = false;
                if (p == null) say("gui.neon_and_wood.studio.badfile");
                else add(p);
            }
        } catch (IOException | RuntimeException e) {
            say("gui.neon_and_wood.studio.badfile");
        }
    }
}
