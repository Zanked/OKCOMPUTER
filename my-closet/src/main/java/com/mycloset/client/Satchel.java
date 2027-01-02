package com.mycloset.client;

import com.mycloset.MyCloset;
import com.mycloset.client.mesh.Dress;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Outfit;
import com.mycloset.wear.Satchels;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/** Открытый рюкзак: он висит перед глазами с откинутой крышкой, рядом — его вещи и твои. Нажал — переложил. */
final class Satchel {
    private record Fly(ItemStack stack, float x0, float y0, float x1, float y1, long at) {}

    /** Всё лежит в плоскости в двух блоках от глаз; HALF — половина её высоты на экране. */
    private static final float AWAY = 2, HALF = 1.4F, CELL = 0.235F, ITEM = 0.19F, BAG_X = 1.22F, BAG_Y = 0.26F;
    /** Места по порядку: 0..17 — рюкзак, 18..53 — сумка игрока. */
    private static final int BAG = Satchels.SIZE, ALL = BAG + 36, SELF = ALL;

    static boolean on;
    static float open;
    static List<ItemStack> items = List.of();
    private static long last;
    private static int hover = -1;
    private static float tagSize;
    private static final int[] SEEN = new int[ALL];
    private static final float[] POP = new float[ALL];
    private static final List<Fly> FLIES = new ArrayList<>();

    static void toggle() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (on) {
            close();
            return;
        }
        if (p == null || mc.screen != null || !p.isAlive() || p.isSpectator() || Closet.open > 0) return;
        if (bag() < 0) {
            p.displayClientMessage(Component.translatable("msg.my_closet.no_bag"), true);
            return;
        }
        on = true;
        open = Math.max(open, 0.001F);
        last = Util.getMillis();
        hover = -1;
        FLIES.clear();
        java.util.Arrays.fill(SEEN, -1);
        java.util.Arrays.fill(POP, 0);
        mc.setScreen(new Mouse());
        send(Net.OPEN, 0, false);
        Aim.sound(MyCloset.ZIP.get(), 1, 0.5F);
    }

    static void close() {
        if (on) Aim.sound(MyCloset.ZIP.get(), 1.25F, 0.4F);
        on = false;
        if (Minecraft.getInstance().screen instanceof Mouse) Minecraft.getInstance().setScreen(null);
    }

    static void forget() {
        on = false;
        open = 0;
        items = List.of();
        FLIES.clear();
    }

    /** Номер своего рюкзака на спине или -1; примерка из магазина не открывается. */
    private static int bag() {
        Net.Wear v = ClientOutfits.mine();
        return v == null || v.trial()[Cloth.BACK] != Outfit.NONE ? -1 : v.worn()[Cloth.BACK];
    }

    static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (on && (p == null || !p.isAlive() || p.hurtTime > 0 || bag() < 0)) close();
    }

    // ---------------------------------------------------------------- где что
    private static float aspect() {
        var w = Minecraft.getInstance().getWindow();
        return (float) w.getWidth() / Math.max(1, w.getHeight());
    }

    private static float scale() { return Math.min(1, HALF * aspect() / 2.5F); }

    private static float x(int i) { return i < BAG ? BAG_X + (i % 6 - 2.5F) * CELL : -1.38F + ((i - BAG) % 9 - 4) * CELL; }

    private static float y(int i) {
        if (i < BAG) return 0.92F - i / 6 * CELL;
        int s = i - BAG;
        return s < 9 ? -0.36F : 0.60F - s / 9 * CELL;                         // быстрые места — отдельным рядом снизу, как привык
    }

    private static ItemStack stack(LocalPlayer p, int i) { return i >= BAG ? p.getInventory().getItem(i - BAG) : i < items.size() ? items.get(i) : ItemStack.EMPTY; }

    static void render() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (open <= 0 || p == null) return;
        long now = Util.getMillis();
        float dt = Math.min(0.05F, (now - last) / 1000F), time = now % 1_000_000 / 50F, k = 1 - (float) Math.exp(-dt * 14);
        last = now;
        open = Mth.clamp(open + (on ? dt / 0.5F : -dt / 0.2F), 0, 1);
        int worn = bag();
        if (open <= 0 || worn < 0) {
            open = 0;
            FLIES.clear();
            return;
        }
        Cloth c = Cloth.of(worn);
        float e = RackRenderer.ease(open), s = scale(), lid = RackRenderer.ease(Mth.clamp((open - 0.4F) / 0.6F, 0, 1));
        float mx = (float) (mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth()) * 2 - 1) * HALF * aspect() / s;
        float my = (float) (1 - mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight()) * 2) * HALF / s;
        int was = hover;
        hover = -1;
        if (on && open > 0.6F) {
            for (int i = 0; i < ALL; i++) if (Math.abs(mx - x(i)) < CELL / 2 && Math.abs(my - y(i)) < CELL / 2) hover = i;
            if (hover < 0 && Math.abs(mx - BAG_X) < 0.36F && my < BAG_Y + 0.05F && my > BAG_Y - 0.85F) hover = SELF;
        }
        if (hover != was) tagSize = 0;
        tagSize += (1 - tagSize) * k;

        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        buf.endBatch();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Matrix4f old = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sort = RenderSystem.getVertexSorting();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setPerspective(2 * (float) Math.atan(HALF / AWAY), aspect(), 0.05F, 10), VertexSorting.DISTANCE_TO_ORIGIN);
        FogRenderer.setupNoFog();
        Lighting.setupLevel();
        try {
            int l = LevelRenderer.getLightColor(p.level(), BlockPos.containing(p.getEyePosition())), light = LightTexture.pack(Math.max(13, LightTexture.block(l)), LightTexture.sky(l));
            PoseStack pose = new PoseStack();
            pose.translate(0, 0, -AWAY);
            pose.scale(s, s, s);

            // сам рюкзак
            VertexConsumer bags = buf.getBuffer(Sheets.cutoutBlockSheet());
            pose.pushPose();
            pose.translate(BAG_X, BAG_Y - (1 - e) * 1.6F + Mth.sin(time * 0.05F) * 0.006F, -0.12F);
            pose.mulPose(Axis.XP.rotationDegrees(12));
            pose.mulPose(Axis.YP.rotationDegrees(-10 + (hover == SELF ? 5 : 0) + Mth.sin(time * 0.04F) * 1.5F));
            pose.scale(1.02F, 1.02F, 1.02F);
            Dress.bag(c, pose, lid, Mth.sin(time * 0.12F) * 9, (part, m) -> Mesh.draw(part, m, bags, light, OverlayTexture.NO_OVERLAY));
            pose.popPose();
            buf.endBatch();
            // дальше без перспективы: у края экрана цифры не должны съезжать с вещей
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-HALF * aspect(), HALF * aspect(), -HALF, HALF, 0.05F, 10), VertexSorting.ORTHOGRAPHIC_Z);

            // ячейки: бумажные — твои, тёмные кармашки — рюкзак; вылетают по очереди
            Mesh paper = Mesh.get("paper");
            VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
            for (int i = 0; i < ALL; i++) {
                float g = grow(i, lid, e);
                if (g < 0.02F) continue;
                pose.pushPose();
                pose.translate(px(i, g, e), py(i, g), -0.06F);
                float w = CELL * 0.95F * (i < BAG ? g : 1) * (i == hover ? 1.08F : 1);
                pose.scale(w * 16, w * 16, w);
                Mesh.draw(paper.part(i < BAG ? "pocket" : "cell"), pose.last(), vc, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            for (int i = 0; i < ALL; i++) {
                ItemStack t = stack(p, i);
                int n = t.isEmpty() ? 0 : t.getCount() + System.identityHashCode(t.getItem()) % 100_000 * 128;
                if (SEEN[i] >= 0 && SEEN[i] != n && n != 0) POP[i] = 1;
                SEEN[i] = n;
                POP[i] = Math.max(0, POP[i] - dt * 5);
                float g = grow(i, lid, e);
                if (t.isEmpty() || g < 0.05F) continue;
                item(t, px(i, g, e), py(i, g), i == hover ? 0.05F : 0, ITEM * (i < BAG ? g : 1) * (i == hover ? 1.2F : 1) * (1 + 0.3F * POP[i]), pose, buf, light, true);
            }
            for (Iterator<Fly> i = FLIES.iterator(); i.hasNext(); ) {
                Fly f = i.next();
                float t = (now - f.at) / 240F;
                if (t >= 1) {
                    i.remove();
                    continue;
                }
                float q = RackRenderer.ease(t);
                item(f.stack, Mth.lerp(q, f.x0, f.x1), Mth.lerp(q, f.y0, f.y1) + Mth.sin(q * Mth.PI) * 0.22F, 0.12F, ITEM * 1.1F, pose, buf, light, false);
            }
            if (hover == SELF) tag(BAG_X - 0.52F, BAG_Y - 0.1F, c.setName().getString(), Ui.tr("tag.my_closet.off"), time, pose, buf, light);
            else if (hover >= 0 && !stack(p, hover).isEmpty()) {
                boolean left = x(hover) * s > HALF * aspect() - 0.75F;
                tag(x(hover) + (left ? -0.36F : 0.36F), y(hover) + 0.10F, stack(p, hover).getHoverName().getString(), Ui.tr(hover < BAG ? "tag.my_closet.take" : Satchels.fits(stack(p, hover)) ? "tag.my_closet.put" : "tag.my_closet.no"), time, pose, buf, light);
            }
            buf.endBatch();
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(old, sort);
        }
    }

    /** Насколько ячейка уже вылетела: из рюкзака — по одной, вслед за крышкой. */
    private static float grow(int i, float lid, float e) { return i >= BAG ? e : RackRenderer.ease(Mth.clamp(lid * 2.2F - i * 0.06F, 0, 1)); }
    private static float px(int i, float g, float e) { return i >= BAG ? x(i) - (1 - e) * 2.2F : Mth.lerp(g, BAG_X, x(i)); }
    private static float py(int i, float g) { return i >= BAG ? y(i) : Mth.lerp(g, BAG_Y - 0.3F, y(i)); }

    private static void item(ItemStack t, float x, float y, float z, float size, PoseStack pose, MultiBufferSource buf, int light, boolean marks) {
        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(x, y, z);
        pose.pushPose();
        pose.scale(size, size, size * 0.5F);
        mc.getItemRenderer().renderStatic(t, ItemDisplayContext.GUI, light, OverlayTexture.NO_OVERLAY, pose, buf, mc.level, 0);
        pose.popPose();
        if (marks && t.isBarVisible()) {
            VertexConsumer q = buf.getBuffer(RenderType.debugQuads());
            float u = size / 16;
            bar(q, pose, -6 * u, -7 * u, 13 * u, 2 * u, 0.10F, 0xFF2A2428);
            bar(q, pose, -6 * u, -6 * u, t.getBarWidth() * u, u, 0.102F, 0xFF000000 | t.getBarColor());
        }
        if (marks && t.getCount() != 1) {
            Font f = mc.font;
            String n = String.valueOf(t.getCount());
            pose.translate(size * 0.56F, -size * 0.56F, 0.11F);
            pose.scale(size / 15, -size / 15, size / 15);
            f.drawInBatch(n, -f.width(n), -8, 0xFF4A3B40, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            pose.translate(-0.7F, -0.7F, 0.05F);
            f.drawInBatch(n, -f.width(n), -8, 0xFFFFF8EA, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    private static void bar(VertexConsumer q, PoseStack pose, float x, float y, float w, float h, float z, int c) {
        Matrix4f m = pose.last().pose();
        q.addVertex(m, x, y, z).setColor(c);
        q.addVertex(m, x + w, y, z).setColor(c);
        q.addVertex(m, x + w, y + h, z).setColor(c);
        q.addVertex(m, x, y + h, z).setColor(c);
    }

    /** Бирка с названием; длинное делится на две строки по пробелу. */
    private static void tag(float x, float y, String name, String what, float time, PoseStack pose, MultiBufferSource buf, int light) {
        if (tagSize < 0.03F) return;
        List<Paper.Line> l = new ArrayList<>();
        int cut = -1;
        if (Minecraft.getInstance().font.width(name) > 58) for (int i = name.indexOf(' '); i > 0; i = name.indexOf(' ', i + 1)) if (cut < 0 || Math.abs(i - name.length() / 2) < Math.abs(cut - name.length() / 2)) cut = i;
        l.add(new Paper.Line(cut < 0 ? name : name.substring(0, cut), Paper.INK));
        if (cut > 0) l.add(new Paper.Line(name.substring(cut + 1), Paper.INK));
        l.add(new Paper.Line(what, Paper.RED));
        pose.pushPose();
        pose.translate(x, y, 0.2F);
        pose.scale(tagSize, tagSize, tagSize);
        pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time, 2)));
        Paper.tag(pose, buf, light, l);
        pose.popPose();
    }

    // ---------------------------------------------------------------- мышка
    private static void click(boolean one) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || hover < 0) return;
        if (hover == SELF) {
            PacketDistributor.sendToServer(new Net.Act(Net.TAKE, BlockPos.ZERO, Cloth.BACK));
            close();
            return;
        }
        ItemStack t = stack(p, hover);
        if (t.isEmpty()) return;
        int to = hover < BAG ? place(p, t, BAG, ALL) : Satchels.fits(t) ? place(p, t, 0, BAG) : -1;
        if (to < 0) {
            Aim.sound(MyCloset.NO.get(), 1, 0.35F);
            return;
        }
        FLIES.add(new Fly(t.copy(), x(hover), y(hover), x(to), y(to), Util.getMillis()));
        Aim.sound(MyCloset.RUSTLE.get(), 1.35F, 0.25F);
        send(Net.MOVE, hover, one);
    }

    /** Куда ляжет вещь: к таким же или на пустое место. Решает всё равно сервер, это только для полёта. */
    private static int place(LocalPlayer p, ItemStack t, int from, int to) {
        for (int i = from; i < to; i++) if (ItemStack.isSameItemSameComponents(stack(p, i), t) && stack(p, i).getCount() < stack(p, i).getMaxStackSize()) return i;
        for (int i = from; i < to; i++) {
            int q = from == BAG ? BAG + (i - BAG + 9) % 36 : i;
            if (stack(p, q).isEmpty()) return q;
        }
        return -1;
    }

    private static void send(int what, int arg, boolean one) { PacketDistributor.sendToServer(new Net.Act(what, one ? new BlockPos(1, 0, 0) : BlockPos.ZERO, arg)); }

    private static final class Mouse extends Screen {
        Mouse() { super(Component.translatable("part.my_closet.bag")); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public void render(GuiGraphics g, int x, int y, float pt) {}
        @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}
        @Override public void removed() { on = false; }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (button > 1) return false;
            click(button == 1);
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            var o = minecraft.options;
            for (KeyMapping m : new KeyMapping[]{ClientSetup.BAG, o.keyInventory, o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump}) if (m.matches(key, scan)) {
                close();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
    }

    private Satchel() {}
}
