package com.mycloset.client;

import com.mycloset.MyCloset;
import com.mycloset.client.mesh.Dress;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Outfit;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * Переодевание где угодно: камера встаёт перед игроком, вещи из сумки повисают вокруг него на плечиках.
 * Нажал на вещь — надел, нажал на себя — снял. Всё нарисовано в мире, окна нет: экран нужен только ради свободной мышки.
 */
final class Closet {
    private static final class Entry {
        int slot, cloth;
        float x, y, size, out;
        /** До этого времени вещь считается уже надетой: ждём ответа сервера. */
        long gone;
    }

    private record Fly(int cloth, float x, float y, long at) {}

    private static final int ROWS = 2, FLY = 260;
    private static final float[] PART_Y = {1.62F, 1.1F, 0.4F, 1.1F}, PART_H = {0.24F, 0.36F, 0.38F}, PART_W = {0.30F, 0.52F, 0.30F};

    static boolean on;
    /** 0 — обычная игра, 1 — камера встала на место. */
    static float open;
    private static CameraType was;
    private static float yaw0, yaw1, pitch0, tagSize;
    private static long last;
    private static int page, hoverPart = -1, tagPart = -1;
    private static Entry hover, tagEntry;
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final List<Fly> FLIES = new ArrayList<>();

    // ---------------------------------------------------------------- открыть и закрыть
    static void toggle() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (on) {
            close();
            return;
        }
        if (p == null || mc.screen != null || !p.isAlive() || p.isSpectator() || p.isPassenger() || p.isSleeping() || Satchel.open > 0) return;
        if (open <= 0) {
            was = mc.options.getCameraType();
            yaw0 = p.getYRot();
            pitch0 = p.getXRot();
            yaw1 = yaw0 + free(p);
            open = 0.001F;
        }
        on = true;
        page = 0;
        hoverPart = tagPart = -1;
        hover = tagEntry = null;
        tagSize = 0;
        ENTRIES.clear();
        FLIES.clear();
        mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        mc.setScreen(new Mouse());
        Aim.sound(MyCloset.HANGER.get(), 0.9F, 0.35F);
    }

    static void close() {
        on = false;
        if (Minecraft.getInstance().screen instanceof Mouse) Minecraft.getInstance().setScreen(null);
    }

    static void forget() {
        if (open > 0 && was != null) Minecraft.getInstance().options.setCameraType(was);
        on = false;
        open = 0;
        ENTRIES.clear();
        FLIES.clear();
    }

    /** На сколько повернуться, чтобы камере спереди хватило места. */
    private static float free(LocalPlayer p) {
        float best = 0;
        double far = 0;
        for (int a : new int[]{0, 45, -45, 90, -90, 135, -135, 180}) {
            Vec3 e = p.getEyePosition(), to = e.add(Vec3.directionFromRotation(0, p.getYRot() + a).scale(3.6));
            double d = p.level().clip(new ClipContext(e, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getLocation().distanceTo(e);
            if (d > far + 0.2) {
                far = d;
                best = a;
            }
            if (far > 3.4) break;
        }
        return best;
    }

    static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (on && (p == null || !p.isAlive() || p.hurtTime > 0 || p.isPassenger() || p.isSleeping())) close();
    }

    /** Перед кадром: камера и поза зависят только от того, насколько всё раскрылось. */
    static void frame() {
        if (open <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        long t = Util.getMillis();
        float dt = Math.min(0.05F, (t - last) / 1000F);
        last = t;
        open = Mth.clamp(open + (on ? dt / 0.45F : -dt / 0.22F), 0, 1);
        float e = RackRenderer.ease(open), yaw = Mth.rotLerp(e, yaw0, yaw1);
        p.setYRot(yaw);
        p.setXRot(Mth.lerp(e, pitch0, 0));
        p.yRotO = yaw;
        p.xRotO = p.getXRot();
        if (open <= 0) {
            if (mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) mc.options.setCameraType(was);
            ENTRIES.clear();
            FLIES.clear();
            return;
        }
        p.yBodyRot = p.yBodyRotO = yaw;
        p.yHeadRot = p.yHeadRotO = yaw - (on ? cursorX() * 32 * e : 0);       // смотрит на мышку
    }

    /** Чем шире угол обзора, тем ближе камера: игрок на экране всегда одного роста. */
    static float distance() {
        double fov = Minecraft.getInstance().options.fov().get();
        return Mth.lerp(RackRenderer.ease(open), 0.9F, (float) Mth.clamp(3.25 * Math.tan(Math.toRadians(35)) / Math.tan(Math.toRadians(fov / 2)), 2.2, 5));
    }

    private static float cursorX() {
        Minecraft mc = Minecraft.getInstance();
        return (float) (mc.mouseHandler.xpos() / Math.max(1, mc.getWindow().getScreenWidth()) * 2 - 1);
    }

    private static float cursorY() {
        Minecraft mc = Minecraft.getInstance();
        return (float) (1 - mc.mouseHandler.ypos() / Math.max(1, mc.getWindow().getScreenHeight()) * 2);
    }

    // ---------------------------------------------------------------- вещи вокруг
    private static int columns() {
        var w = Minecraft.getInstance().getWindow();
        return Mth.clamp((int) ((2.15F * w.getWidth() / Math.max(1, w.getHeight()) - 1.6F) / 0.86F) + 1, 1, 3);
    }

    private static int perPage() { return columns() * ROWS * 2; }
    private static int pages() { return Math.max(1, (ENTRIES.size() + perPage() - 1) / perPage()); }

    /** Свежий список из сумки; знакомые вещи остаются на месте, новые вылетают из игрока. */
    private static void sync(LocalPlayer p) {
        var inv = p.getInventory();
        for (Iterator<Entry> i = ENTRIES.iterator(); i.hasNext(); ) {
            Entry e = i.next();
            if (Cloth.index(inv.getItem(e.slot)) != e.cloth) i.remove();
        }
        for (int s = 0; s < inv.getContainerSize(); s++) {
            int c = Cloth.index(inv.getItem(s)), at = 0;
            if (c < 0) continue;
            while (at < ENTRIES.size() && ENTRIES.get(at).slot < s) at++;
            if (at < ENTRIES.size() && ENTRIES.get(at).slot == s) continue;
            Entry e = new Entry();
            e.slot = s;
            e.cloth = c;
            e.y = PART_Y[Cloth.of(c).kind()] + 0.3F;
            ENTRIES.add(at, e);
        }
        page = Mth.clamp(page, 0, pages() - 1);
    }

    static void render(Matrix4f view, Matrix4f projection, Vec3 camera, float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (open <= 0 || p == null) return;
        sync(p);
        long now = Util.getMillis();
        float dt = Math.min(0.05F, mc.getTimer().getRealtimeDeltaTicks() / 20), time = now % 1_000_000 / 50F, k = 1 - (float) Math.exp(-dt * 10), show = RackRenderer.ease(open);
        Vec3 at = p.getPosition(pt).subtract(camera);
        PoseStack pose = new PoseStack();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(-p.getYRot()));
        Net.Wear mine = ClientOutfits.mine();
        int[] seen = {-1, -1, -1};
        if (mine != null) for (int i = 0; i < 3; i++) seen[i] = Outfit.seen(mine.worn(), mine.trial(), i);

        // куда показывает мышка
        Matrix4f all = new Matrix4f(projection).mul(view).mul(pose.last().pose());
        hover = null;
        hoverPart = -1;
        int per = perPage(), first = page * per;
        if (on && open > 0.7F) {
            for (int i = first; i < Math.min(ENTRIES.size(), first + per); i++) {
                Entry e = ENTRIES.get(i);
                if (e.gone < now && over(all, e.x, e.y - 0.42F, 0.3F, e == tagEntry ? 0.46F : 0.40F, 0.46F)) hover = e;
            }
            if (hover == null) for (int i = 0; i < 3; i++) if (seen[i] >= 0 && over(all, 0, PART_Y[i], 0.1F, PART_W[i], PART_H[i])) hoverPart = i;
        }
        if (hover != null && hover != tagEntry) Aim.sound(MyCloset.HANGER.get(), 1.3F, 0.2F);
        if (hover != tagEntry || hoverPart != tagPart) tagSize = 0;
        tagEntry = hover;
        tagPart = hoverPart;
        tagSize += (1 - tagSize) * k;

        // рисуем поверх готового мира, поэтому стены вещам не мешают
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        buf.endBatch();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sort = RenderSystem.getVertexSorting();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity().mul(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        FogRenderer.setupNoFog();
        try {
            int l = LevelRenderer.getLightColor(p.level(), BlockPos.containing(p.getEyePosition())), light = LightTexture.pack(Math.max(12, LightTexture.block(l)), LightTexture.sky(l));
            VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
            Dress.Out out = (part, m) -> Mesh.draw(part, m, vc, light, OverlayTexture.NO_OVERLAY);
            for (int i = 0; i < ENTRIES.size(); i++) {
                Entry e = ENTRIES.get(i);
                int n = i - first;
                boolean here = on && n >= 0 && n < per && e.gone < now;
                float tx = e.x, ty = e.y;
                if (n >= 0 && n < per) {                                     // от игрока наружу: справа, слева, потом ряд ниже
                    tx = (n % 2 == 0 ? 1 : -1) * (1.14F + 0.86F * (n / (ROWS * 2)));
                    ty = 2.08F - 1.02F * (n / 2 % ROWS);
                }
                if (e.size < 0.02F && (n < 0 || n >= per)) continue;
                e.x += (tx - e.x) * k;
                e.y += (ty - e.y) * k;
                e.size += ((here ? 1 : 0) - e.size) * k;
                e.out += ((e == hover ? 1 : 0) - e.out) * k;
                if (e.gone >= now || e.size * show < 0.02F) continue;
                garment(Cloth.of(e.cloth), e.x, e.y, 0.2F + e.out * 0.28F, e.size * show * (1 + 0.12F * e.out), time + i * 9, 1 + e.out * 3, pose, out);
            }
            for (Iterator<Fly> i = FLIES.iterator(); i.hasNext(); ) {
                Fly f = i.next();
                float t = (now - f.at) / (float) FLY;
                if (t >= 1) {
                    i.remove();
                    continue;
                }
                float q = RackRenderer.ease(t);
                garment(Cloth.of(f.cloth), Mth.lerp(q, f.x, 0), Mth.lerp(q, f.y, PART_Y[Cloth.of(f.cloth).kind()] + 0.4F), 0.35F, (1 - q * 0.7F) * show, 0, 0, pose, out);
            }
            if (hover != null) {
                Cloth c = Cloth.of(hover.cloth);
                tag(hover.x - Math.signum(hover.x) * 0.36F, hover.y - 0.36F, 0.66F, tagSize, time, pose, buf, light, c.setName().getString(), c.partName().getString(), Ui.tr("tag.my_closet.wear"));
            } else if (hoverPart >= 0) {
                Cloth c = Cloth.of(seen[hoverPart]);
                tag(0.56F, PART_Y[hoverPart] + 0.22F, 0.55F, tagSize, time, pose, buf, light, c.setName().getString(), c.partName().getString(), Ui.tr(hoverPart == Cloth.HEAD && !mine.hood() ? "tag.my_closet.wear" : "tag.my_closet.off"));
            }
            if (ENTRIES.isEmpty()) tag(-1.2F, 1.75F, 0.3F, show, time, pose, buf, light, Ui.tr("tag.my_closet.bag"), Ui.tr("tag.my_closet.empty"), null);
            if (pages() > 1) tag(-0.62F, 0.32F, 0.75F, show * 0.8F, time, pose, buf, light, Ui.tr("tag.my_closet.wheel"), page + 1 + " / " + pages(), null);
            buf.endBatch();
        } finally {
            mv.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, sort);
        }
    }

    /** Плечики и вещь на них; шапка просто парит. */
    private static void garment(Cloth c, float x, float y, float z, float size, float time, float sway, PoseStack pose, Dress.Out out) {
        pose.pushPose();
        pose.translate(x, y + Mth.sin(time * 0.06F) * 0.012F, z);
        pose.mulPose(Axis.YP.rotationDegrees(-x * 9));
        pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time, 1.2F * sway)));
        if (c.kind() == Cloth.HEAD) {
            pose.translate(0, -0.45F * size, 0);
            pose.scale(size, size, size);
            pose.translate(0, -Dress.middle(c), 0);
            pose.mulPose(Axis.XP.rotationDegrees(6));
            Dress.draw(c, pose, out);
        } else {
            pose.scale(size, size, size);
            Dress.hang(c, pose, 0.82F, out);
        }
        pose.popPose();
    }

    private static void tag(float x, float y, float z, float size, float time, PoseStack pose, MultiBufferSource buf, int light, String a, String b, String c) {
        if (size < 0.03F) return;
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale(size * 1.3F, size * 1.3F, size * 1.3F);
        pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time, 2.5F)));
        List<Paper.Line> l = new ArrayList<>();
        l.add(new Paper.Line(a, Paper.FADED));
        l.add(new Paper.Line(b, Paper.INK));
        if (c != null) l.add(new Paper.Line(c, Paper.RED));
        Paper.tag(pose, buf, light, l);
        pose.popPose();
    }

    private static boolean over(Matrix4f all, float x, float y, float z, float w, float h) {
        Vector4f a = all.transform(new Vector4f(x - w, y - h, z, 1)), b = all.transform(new Vector4f(x + w, y + h, z, 1));
        if (a.w <= 0 || b.w <= 0) return false;
        float cx = cursorX(), cy = cursorY(), x0 = a.x / a.w, x1 = b.x / b.w, y0 = a.y / a.w, y1 = b.y / b.w;
        return cx > Math.min(x0, x1) && cx < Math.max(x0, x1) && cy > Math.min(y0, y1) && cy < Math.max(y0, y1);
    }

    // ---------------------------------------------------------------- мышка
    private static void click(boolean everything) {
        if (hover != null) {
            hover.gone = Util.getMillis() + 700;
            FLIES.add(new Fly(hover.cloth, hover.x, hover.y, Util.getMillis()));
            send(Net.WEAR, hover.slot);
        } else if (hoverPart >= 0) {
            Net.Wear v = ClientOutfits.mine();
            if (everything) send(Net.STRIP, 0);
            else send(hoverPart == Cloth.HEAD && v != null && !v.hood() ? Net.HOOD : Net.TAKE, hoverPart);
        }
    }

    private static void send(int what, int arg) { PacketDistributor.sendToServer(new Net.Act(what, BlockPos.ZERO, arg)); }

    /** Пустой прозрачный экран: игра отпускает мышку и не слышит клавиш. */
    private static final class Mouse extends Screen {
        Mouse() { super(Component.translatable("itemGroup.my_closet")); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public void render(GuiGraphics g, int x, int y, float pt) {}
        @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}
        @Override public void removed() { on = false; }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            if (button > 1) return false;
            click(hasShiftDown());
            return true;
        }

        @Override
        public boolean mouseScrolled(double x, double y, double dx, double dy) {
            page = Mth.clamp(page - (int) Math.signum(dy), 0, pages() - 1);
            return true;
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            var o = minecraft.options;
            for (var m : new net.minecraft.client.KeyMapping[]{ClientSetup.HOOD, o.keyInventory, o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump}) if (m.matches(key, scan)) {
                close();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
    }

    private Closet() {}
}
