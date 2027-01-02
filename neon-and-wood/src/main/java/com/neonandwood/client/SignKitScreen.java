package com.neonandwood.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.neonandwood.NeonAndWoodClient;
import com.neonandwood.gen.SignSpecs;
import com.neonandwood.kit.KitNet;
import com.neonandwood.kit.SignKitItem;
import com.neonandwood.kit.SignPlacer;
import com.neonandwood.kit.SignText;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Меню набора вывесок: живое 3D-превью слова, поле ввода, стиль, 16 цветов + радуга, выравнивание.
 * Всё рисуется вручную в пастельном пиксельном стиле; на сервер уходит одно сообщение при закрытии.
 */
public class SignKitScreen extends Screen {
    private static final int W = 294, H = 204;
    private static final int INK = 0xFF3B3346, SOFT = 0xFF8D8496, PAPER = 0xFFFBF7F2, LINE = 0xFFE4DAD0, PINK = 0xFFF4A6C0, PINK_D = 0xFFE07FA2;

    private final InteractionHand hand;
    private final SignText initial;
    private EditBox box;
    private String style;
    private int color;
    private boolean center;
    private int left, top;
    /** Превью: блоки слова пересчитываются только при изменении. */
    private List<SignPlacer.Letter> preview = List.of();
    private String previewKey = "";

    public SignKitScreen(InteractionHand hand) {
        super(Component.translatable("gui.neon_and_wood.kit.title"));
        this.hand = hand;
        ItemStack stack = net.minecraft.client.Minecraft.getInstance().player.getItemInHand(hand);
        this.initial = stack.getItem() instanceof SignKitItem ? SignKitItem.text(stack) : SignText.DEFAULT;
        this.style = initial.style();
        this.color = initial.color();
        this.center = initial.center();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(2, (height - H) / 2);
        String old = box != null ? box.getValue() : initial.text();
        box = new EditBox(font, left + 18, top + 101, W - 36 - 44, 12, Component.translatable("gui.neon_and_wood.kit.placeholder"));
        box.setBordered(false);
        box.setMaxLength(SignText.MAX);
        box.setTextColor(0xFFFFF4F8);
        box.setHint(Component.translatable("gui.neon_and_wood.kit.placeholder").withColor(0xFF8A8296));
        box.setValue(old);
        box.setResponder(v -> {
            String n = SignText.normalize(v);
            if (!n.equals(v)) {
                int cur = box.getCursorPosition();
                box.setValue(n);
                box.setCursorPosition(Math.min(cur, n.length()));
            }
        });
        addRenderableWidget(box);
        setInitialFocus(box);
    }

    private SignText current() {
        return new SignText(box == null ? initial.text() : box.getValue(), style, color, center);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        SignText t = current();
        if (!t.equals(initial) && minecraft != null && minecraft.player != null) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.getItem() instanceof SignKitItem) stack.set(com.neonandwood.NeonAndWood.SIGN_TEXT.get(), t);   // сразу, без ожидания сервера
            PacketDistributor.sendToServer(new KitNet.SetKit(hand == InteractionHand.OFF_HAND, t));
        }
    }

    // ------------------------------------------------------------------ рисование
    /** Пиксельный скруглённый прямоугольник (углы срезаны на 1–2 px). */
    static void round(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 2, y, x + w - 2, y + h, c);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c);
        g.fill(x, y + 2, x + w, y + h - 2, c);
    }

    static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        round(g, x, y, w, h, border);
        round(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private void centered(GuiGraphics g, Component c, int cx, int y, int color) {
        g.drawString(font, c, cx - font.width(c) / 2, y, color, false);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = left, y = top;
        round(g, x + 2, y + 3, W, H, 0x40000000);                                     // тень
        card(g, x, y, W, H, PAPER, INK);
        // заголовок
        g.drawString(font, title, x + 12, y + 10, INK, false);
        SignText t = current();
        Component count = Component.translatable("gui.neon_and_wood.kit.letters", t.letters() + "/" + SignText.MAX);
        g.drawString(font, count, x + W - 12 - font.width(count), y + 10, SOFT, false);

        // превью
        int px = x + 10, py = y + 24, pw = W - 20, ph = 66;
        boolean dark = !style.equals("block");
        card(g, px, py, pw, ph, dark ? 0xFF221E2B : 0xFFEADFD2, dark ? 0xFF15121B : 0xFFD3C4B4);
        for (int ly = py + 9; ly < py + ph - 2; ly += 9) {                           // кладка стены
            g.fill(px + 2, ly, px + pw - 2, ly + 1, dark ? 0xFF27222F : 0xFFE1D4C5);
            int off = ((ly - py) / 9) % 2 == 0 ? 0 : 12;
            for (int lx = px + 6 + off; lx < px + pw - 4; lx += 24) g.fill(lx, ly - 8, lx + 1, ly, dark ? 0xFF27222F : 0xFFE1D4C5);
        }
        renderWord(g, t, px, py, pw, ph);

        // поле ввода
        card(g, x + 12, y + 96, W - 24 - 44, 20, 0xFF2B2633, INK);
        boolean hv = in(mx, my, x + W - 12 - 42, y + 96, 20, 20), hs = in(mx, my, x + W - 12 - 20, y + 96, 20, 20);
        card(g, x + W - 12 - 42, y + 96, 20, 20, hv ? 0xFFFFE3EC : 0xFFFFFFFF, INK);
        card(g, x + W - 12 - 20, y + 96, 20, 20, hs ? 0xFFFFF3CF : 0xFFFFFFFF, INK);
        centered(g, Component.literal("\u2665"), x + W - 12 - 32, y + 102, 0xFFE0567F);
        centered(g, Component.literal("\u2605"), x + W - 12 - 10, y + 102, 0xFFE7A92E);

        // стиль
        int sw = (W - 24) / 3;
        for (int i = 0; i < 3; i++) {
            String s = SignText.STYLES.get(i);
            int sx = x + 12 + i * sw, sy = y + 122;
            boolean sel = s.equals(style), hov = in(mx, my, sx, sy, sw - 2, 18);
            card(g, sx, sy, sw - 2, 18, sel ? PINK : hov ? 0xFFF6EEF0 : 0xFFFFFFFF, sel ? PINK_D : LINE);
            centered(g, Component.translatable("gui.neon_and_wood.kit.style." + s), sx + (sw - 2) / 2, sy + 5, INK);
        }

        // цвета: 16 из палитры стиля + радуга
        int[] pal = NeonAndWoodClient.palette(style);
        for (int i = 0; i <= 16; i++) {
            int cx = x + 12 + i * 16, cy = y + 146;
            int c = i < 16 ? i : SignText.RAINBOW;
            boolean sel = c == color, hov = in(mx, my, cx, cy, 14, 14);
            if (sel) round(g, cx - 1, cy - 1, 16, 16, INK);
            else if (hov) round(g, cx - 1, cy - 1, 16, 16, 0xFFB9AFC2);
            round(g, cx, cy, 14, 14, 0xFFFFFFFF);
            if (i < 16) round(g, cx + 1, cy + 1, 12, 12, 0xFF000000 | pal[i]);
            else for (int k = 0; k < 12; k++) {
                int rc = 0xFF000000 | pal[SignSpecs.RAINBOW[k * SignSpecs.RAINBOW.length / 12]];
                g.fill(cx + 1 + k, cy + (k == 0 || k == 11 ? 2 : 1), cx + 2 + k, cy + (k == 0 || k == 11 ? 12 : 13), rc);
            }
        }

        // выравнивание + готово
        int aw = 74;
        for (int i = 0; i < 2; i++) {
            int ax = x + 12 + i * aw, ay = y + 168;
            boolean sel = (i == 1) == center, hov = in(mx, my, ax, ay, aw - 2, 18);
            card(g, ax, ay, aw - 2, 18, sel ? 0xFFDCEBFA : hov ? 0xFFF4F1F6 : 0xFFFFFFFF, sel ? 0xFF8FB4DC : LINE);
            centered(g, Component.translatable(i == 0 ? "gui.neon_and_wood.kit.align.left" : "gui.neon_and_wood.kit.align.center"), ax + (aw - 2) / 2, ay + 5, INK);
        }
        int dx = x + W - 12 - 84, dy = y + 168;
        boolean dh = in(mx, my, dx, dy, 84, 18);
        card(g, dx, dy, 84, 18, dh ? 0xFFF7B8CD : PINK, PINK_D);
        centered(g, Component.translatable("gui.neon_and_wood.kit.done"), dx + 42, dy + 5, INK);

        g.drawString(font, Component.translatable("gui.neon_and_wood.kit.hint"), x + 12, y + 191, SOFT, false);
    }

    /** Слово настоящими моделями блоков, слегка покачивается. */
    private void renderWord(GuiGraphics g, SignText t, int px, int py, int pw, int ph) {
        String key = t.text() + "|" + t.style() + "|" + t.color();
        if (!key.equals(previewKey)) {
            previewKey = key;
            preview = SignPlacer.states(t, Direction.NORTH, true);
        }
        int n = preview.size();
        if (n == 0) {
            centered(g, Component.translatable("gui.neon_and_wood.kit.empty"), px + pw / 2, py + ph / 2 - 4, style.equals("block") ? SOFT : 0xFF7E7590);
            return;
        }
        float s = Math.min(36F, (pw - 18F) / n);
        double time = Util.getMillis() / 1000.0;
        float yaw = (float) Math.sin(time * 0.9) * 14F, pitch = -8F + (float) Math.sin(time * 0.6) * 3F;
        BlockRenderDispatcher br = minecraft.getBlockRenderer();
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(px + pw / 2F, py + ph / 2F, 120F);
        pose.scale(s, -s, s);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(180F + yaw));
        Lighting.setupFor3DItems();
        for (int i = 0; i < n; i++) {
            SignPlacer.Letter l = preview.get(i);
            if (l == null) continue;
            BlockState st = l.state();
            NeonAndWoodClient.previewColor = l.color();
            pose.pushPose();
            pose.translate((n - 1) / 2F - i - 0.5F, -0.5F, -0.5F);              // после поворота на 180° слева направо — по убыванию x
            br.renderSingleBlock(st, pose, g.bufferSource(), 0xF000F0, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        g.flush();
        NeonAndWoodClient.previewColor = -1;
        pose.popPose();
    }

    // ------------------------------------------------------------------ ввод
    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.35F));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = left, y = top;
        if (button == 0) {
            if (in(mx, my, x + W - 12 - 42, y + 96, 20, 20)) return insert("\u2665");
            if (in(mx, my, x + W - 12 - 20, y + 96, 20, 20)) return insert("\u2605");
            int sw = (W - 24) / 3;
            for (int i = 0; i < 3; i++) {
                if (in(mx, my, x + 12 + i * sw, y + 122, sw - 2, 18)) {
                    style = SignText.STYLES.get(i);
                    click();
                    return true;
                }
            }
            for (int i = 0; i <= 16; i++) {
                if (in(mx, my, x + 12 + i * 16 - 1, y + 145, 16, 16)) {
                    color = i < 16 ? i : SignText.RAINBOW;
                    click();
                    return true;
                }
            }
            for (int i = 0; i < 2; i++) {
                if (in(mx, my, x + 12 + i * 74, y + 168, 72, 18)) {
                    center = i == 1;
                    click();
                    return true;
                }
            }
            if (in(mx, my, x + W - 12 - 84, y + 168, 84, 18)) {
                click();
                onClose();
                return true;
            }
        }
        boolean r = super.mouseClicked(mx, my, button);
        setFocused(box);                                                             // поле всегда в фокусе
        box.setFocused(true);
        return r;
    }

    private boolean insert(String s) {
        box.insertText(s);
        setFocused(box);
        box.setFocused(true);
        click();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 257 || key == 335) {                                              // Enter
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
