package com.neonandwood.client;

import com.neonandwood.NeonAndWood;
import com.neonandwood.gen.PaintingList;
import com.neonandwood.kit.KitNet;
import com.neonandwood.paint.ArtistBoxItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Ящик художника: сетка всех картин (мода, обычных и из других модов) настоящими миниатюрами, разделы, прокрутка.
 * Список собирается один раз при открытии; на сервер уходит одно сообщение при закрытии.
 */
public class ArtistBoxScreen extends Screen {
    private static final int W = 300, H = 222, COLS = 6, CELL = 44, GRID_H = 132;
    private static final int INK = 0xFF3B3346, SOFT = 0xFF8D8496, PAPER = 0xFFFBF7F2, LINE = 0xFFE4DAD0, PINK = 0xFFF4A6C0, PINK_D = 0xFFE07FA2;
    private static final String[] TABS = {"all", "masters", "sacred", "design", "posters", "vanilla"};

    private final InteractionHand hand;
    private final ResourceLocation initial;
    private ResourceLocation selected;
    private int tab;
    private final List<List<Holder.Reference<PaintingVariant>>> lists = new ArrayList<>();
    private float scroll, scrollTarget;
    private int left, top;

    public ArtistBoxScreen(InteractionHand hand) {
        super(Component.translatable("gui.neon_and_wood.box.title"));
        this.hand = hand;
        var mc = net.minecraft.client.Minecraft.getInstance();
        ItemStack stack = mc.player.getItemInHand(hand);
        this.initial = stack.getItem() instanceof ArtistBoxItem ? ArtistBoxItem.choice(stack) : ArtistBoxItem.DEFAULT;
        this.selected = initial;
        // разделы: все, мастера, дизайн, афиши, обычные (ванильные и из других модов)
        var reg = mc.level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT);
        List<Holder.Reference<PaintingVariant>> mine = new ArrayList<>(), others = new ArrayList<>();
        reg.holders().filter(h -> com.neonandwood.Legacy.painting(h.key().location()).equals(h.key().location())).forEach(h -> (h.key().location().getNamespace().equals(NeonAndWood.MODID) ? mine : others).add(h));
        mine.sort(Comparator.comparingInt(h -> {
            int i = PaintingList.NAMES.indexOf(h.key().location().getPath());
            return i < 0 ? Integer.MAX_VALUE : i;
        }));
        others.sort(Comparator.comparing((Holder.Reference<PaintingVariant> h) -> !h.key().location().getNamespace().equals("minecraft"))
                .thenComparing(h -> h.key().location().toString()));
        List<Holder.Reference<PaintingVariant>> all = new ArrayList<>(mine);
        all.addAll(others);
        lists.add(all);
        lists.add(filter(mine, PaintingList.MASTERS));
        lists.add(filter(mine, PaintingList.SACRED));
        lists.add(filter(mine, PaintingList.DESIGN));
        lists.add(filter(mine, PaintingList.POSTERS));
        lists.add(others);
    }

    private static List<Holder.Reference<PaintingVariant>> filter(List<Holder.Reference<PaintingVariant>> src, List<String> names) {
        return src.stream().filter(h -> names.contains(h.key().location().getPath())).toList();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(2, (height - H) / 2);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        if (!selected.equals(initial) && minecraft != null && minecraft.player != null) {
            ItemStack stack = minecraft.player.getItemInHand(hand);
            if (stack.getItem() instanceof ArtistBoxItem) stack.set(NeonAndWood.PAINTING_CHOICE.get(), selected);
            PacketDistributor.sendToServer(new KitNet.SetPainting(hand == InteractionHand.OFF_HAND, selected));
        }
    }

    private List<Holder.Reference<PaintingVariant>> list() {
        return lists.get(tab);
    }

    private int maxScroll() {
        int rows = (list().size() + COLS - 1) / COLS;
        return Math.max(0, rows * CELL - GRID_H);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private static Component title(ResourceLocation id) {
        return Component.translatable(id.toLanguageKey("painting", "title"));
    }

    private void centered(GuiGraphics g, Component c, int cx, int y, int color) {
        g.drawString(font, c, cx - font.width(c) / 2, y, color, false);
    }

    /** По центру; если надпись шире места — уменьшается, чтобы влезть. */
    private void fitted(GuiGraphics g, Component c, int cx, int y, int max, int color) {
        int w = font.width(c);
        if (w <= max) { centered(g, c, cx, y, color); return; }
        float k = max / (float) w;
        g.pose().pushPose();
        g.pose().translate(cx, y + 4 * (1 - k), 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, c, -w / 2, 0, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        scroll += (scrollTarget - scroll) * 0.35F;                                   // плавная прокрутка
        if (Math.abs(scrollTarget - scroll) < 0.5F) scroll = scrollTarget;
        int x = left, y = top;
        SignKitScreen.round(g, x + 2, y + 3, W, H, 0x40000000);
        SignKitScreen.card(g, x, y, W, H, PAPER, INK);
        g.drawString(font, title, x + 12, y + 10, INK, false);
        Component count = Component.translatable("gui.neon_and_wood.box.count", list().size());
        g.drawString(font, count, x + W - 12 - font.width(count), y + 10, SOFT, false);

        // разделы
        int tw = (W - 24) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + 12 + i * tw, ty = y + 24;
            boolean sel = i == tab, hov = in(mx, my, tx, ty, tw - 2, 16);
            SignKitScreen.card(g, tx, ty, tw - 2, 16, sel ? PINK : hov ? 0xFFF6EEF0 : 0xFFFFFFFF, sel ? PINK_D : LINE);
            fitted(g, Component.translatable("gui.neon_and_wood.box." + TABS[i]), tx + (tw - 2) / 2, ty + 4, tw - 6, INK);
        }

        // сетка миниатюр
        int gx = x + 12 + (W - 24 - COLS * CELL) / 2, gy = y + 46;
        SignKitScreen.card(g, x + 10, gy - 4, W - 20, GRID_H + 8, 0xFFEFE7DD, LINE);
        g.enableScissor(x + 11, gy - 3, x + W - 11, gy + GRID_H + 3);
        var tex = minecraft.getPaintingTextures();
        Holder.Reference<PaintingVariant> hovered = null;
        List<Holder.Reference<PaintingVariant>> l = list();
        int first = Math.max(0, (int) (scroll / CELL) * COLS), last = Math.min(l.size(), first + (GRID_H / CELL + 2) * COLS);
        for (int i = first; i < last; i++) {                                         // рисуются только видимые
            Holder.Reference<PaintingVariant> h = l.get(i);
            int cx = gx + (i % COLS) * CELL, cy = gy + (i / COLS) * CELL - Math.round(scroll);
            boolean sel = h.key().location().equals(selected);
            boolean hov = in(mx, my, cx, cy, CELL - 4, CELL - 4) && my >= gy && my < gy + GRID_H;
            if (hov) hovered = h;
            SignKitScreen.round(g, cx, cy, CELL - 4, CELL - 4, sel ? PINK_D : hov ? 0xFFD9CCC0 : 0xFFF8F3EC);
            if (sel) SignKitScreen.round(g, cx + 1, cy + 1, CELL - 6, CELL - 6, 0xFFFFF3F7);
            PaintingVariant v = h.value();
            float k = Math.min(32F / v.width(), 32F / v.height());
            int pw = Math.max(4, Math.round(v.width() * k)), ph = Math.max(4, Math.round(v.height() * k));
            int px = cx + (CELL - 4 - pw) / 2, py = cy + (CELL - 4 - ph) / 2;
            g.fill(px + 1, py + 1, px + pw + 1, py + ph + 1, 0x33000000);               // тень
            TextureAtlasSprite sprite = tex.get(v);
            g.blit(px, py, 0, pw, ph, sprite);
        }
        g.disableScissor();
        int ms = maxScroll();                                                        // полоса прокрутки
        if (ms > 0) {
            int bx = x + W - 14, bh = Math.max(16, GRID_H * GRID_H / (GRID_H + ms));
            int by = gy + Math.round((GRID_H - bh) * (scroll / ms));
            g.fill(bx, gy, bx + 2, gy + GRID_H, 0x22000000);
            g.fill(bx, by, bx + 2, by + bh, 0xFFB9AFC2);
        }

        // выбранная картина и «Готово»
        int by = y + 186;
        var sv = ArtistBoxItem.variant(minecraft.level, selected);
        Component name = title(selected);
        g.drawString(font, name, x + 12, by + 1, INK, false);
        sv.ifPresent(v -> g.drawString(font, Component.translatable("gui.neon_and_wood.box.size", v.value().width(), v.value().height()), x + 12, by + 12, SOFT, false));
        int dx = x + W - 12 - 84;
        boolean dh = in(mx, my, dx, by, 84, 18);
        SignKitScreen.card(g, dx, by, 84, 18, dh ? 0xFFF7B8CD : PINK, PINK_D);
        centered(g, Component.translatable("gui.neon_and_wood.box.done"), dx + 42, by + 5, INK);
        g.drawString(font, Component.translatable("gui.neon_and_wood.box.hint"), x + 12, y + H - 12, 0xFFB0A6B8, false);

        if (hovered != null) {
            ResourceLocation id = hovered.key().location();
            List<Component> tip = new ArrayList<>();
            tip.add(title(id));
            tip.add(Component.translatable(id.toLanguageKey("painting", "author")).withColor(0xFFB8AEC4));
            tip.add(Component.translatable("gui.neon_and_wood.box.size", hovered.value().width(), hovered.value().height()).withColor(0xFF9A90A6));
            g.renderComponentTooltip(font, tip, mx, my);
        }
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.35F));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) sy * CELL * 0.75F));
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        int x = left, y = top;
        int tw = (W - 24) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            if (in(mx, my, x + 12 + i * tw, y + 24, tw - 2, 16)) {
                tab = i;
                scroll = scrollTarget = 0;
                click();
                return true;
            }
        }
        int gx = x + 12 + (W - 24 - COLS * CELL) / 2, gy = y + 46;
        if (my >= gy && my < gy + GRID_H && mx >= gx && mx < gx + COLS * CELL) {
            int col = (int) ((mx - gx) / CELL), row = (int) ((my - gy + scroll) / CELL);
            int i = row * COLS + col;
            if (i >= 0 && i < list().size()) {
                selected = list().get(i).key().location();
                click();
                return true;
            }
        }
        if (in(mx, my, x + W - 12 - 84, y + 186, 84, 18)) {
            click();
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 257 || key == 335) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
