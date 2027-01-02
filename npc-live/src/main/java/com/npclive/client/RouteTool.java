package com.npclive.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.npclive.client.ui.Ink;
import com.npclive.client.ui.Paper;
import com.npclive.entity.Paths;
import com.npclive.talk.Route;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Точки маршрута ставятся прямо на улице: щёлкнул по земле — точка, по лавке — там сядет. */
public final class RouteTool {
    private static Screen back;
    private static Route route;
    /** Одна точка: для шага «дойти» или «нажать на блок». */
    private static Consumer<BlockPos> one;
    private static String title = "";
    private static final List<List<Vec3>> WAY = new ArrayList<>();
    private static int hash;

    public static boolean on() { return back != null; }

    public static void start(Screen from, Route r, String name) {
        back = from;
        route = r;
        one = null;
        title = name;
        hash = 0;
        Minecraft.getInstance().setScreen(null);
    }

    public static void ask(Screen from, String name, Consumer<BlockPos> to) {
        back = from;
        route = null;
        one = to;
        title = name;
        Minecraft.getInstance().setScreen(null);
    }

    static void stop() {
        Screen s = back;
        cancel();
        if (s != null) Minecraft.getInstance().setScreen(s);
    }

    static void cancel() {
        back = null;
        route = null;
        one = null;
        WAY.clear();
    }

    /** Щелчок по миру: true — съеден. */
    static void click(boolean use) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition(), far = eye.add(mc.player.getViewVector(1).scale(40));      // точку можно поставить и на той стороне улицы
        BlockHitResult h = mc.level.clip(new ClipContext(eye, far, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        if (h.getType() != HitResult.Type.BLOCK) return;
        if (one != null) {
            if (!use) return;
            Consumer<BlockPos> c = one;
            BlockPos p = h.getBlockPos();
            stop();
            c.accept(p);
            return;
        }
        Vec3 v = h.getLocation();
        if (!use || mc.player.isShiftKeyDown()) {
            int best = -1;
            double top = 2.5 * 2.5;
            for (int i = 0; i < route.points.size(); i++) {
                double d = route.points.get(i).at().distanceToSqr(v);
                if (d < top) {
                    top = d;
                    best = i;
                }
            }
            if (best >= 0) {
                route.points.remove(best);
                Paper.sound("page", 0.9F);
            }
            return;
        }
        if (route.points.size() >= Route.POINTS) return;
        if (h.getDirection() != Direction.UP) {
            BlockPos n = h.getBlockPos().relative(h.getDirection());
            v = new Vec3(v.x + h.getDirection().getStepX() * 0.3, n.getY(), v.z + h.getDirection().getStepZ() * 0.3);
        }
        Route.Point p = new Route.Point();
        double in = v.y - Math.floor(v.y);
        if (h.getDirection() == Direction.UP && in > 0.28 && in < 0.72) {         // лавка, стул, ступенька: здесь сидят
            p.x = h.getBlockPos().getX() + 0.5;
            p.y = v.y;
            p.z = h.getBlockPos().getZ() + 0.5;
            p.yaw = Math.round((mc.player.getYRot() + 180) / 45) * 45;
            p.wait = 12;
            p.anim = "sit";
        } else {
            p.x = Math.round(v.x * 16) / 16.0;
            p.y = v.y;
            p.z = Math.round(v.z * 16) / 16.0;
        }
        route.points.add(p);
        Paper.sound("pen", 0.9F + route.points.size() % 8 * 0.06F);
    }

    // ---------------------------------------------------------------- подсказки на экране
    static void hud(GuiGraphics g) {
        var win = Minecraft.getInstance().getWindow();
        double s = Math.max(1, Math.floor(Math.min(win.getWidth() / 640.0, win.getHeight() / 360.0)));
        float k = (float) (s / win.getGuiScale());
        int W = Mth.ceil(win.getWidth() / s), H = Mth.ceil(win.getHeight() / s);
        g.pose().pushPose();
        g.pose().scale(k, k, 1);
        int w = Ink.wide(title) + 30;
        Ink.pic(g, "tag", 10, 10, w, 24);
        Ink.title(g, title, 28, 18, Ink.INK, 0);
        String[][] t = one != null ? new String[][]{{"key.npc_live.right", "route.npc_live.block"}, {"key.npc_live.enter", "route.npc_live.back"}}
                : new String[][]{{"key.npc_live.right", "route.npc_live.add"}, {"key.npc_live.left", "route.npc_live.del"}, {"key.npc_live.enter", "route.npc_live.ready"}};
        int all = 0;
        for (String[] q : t) all += Ink.width(Paper.tr(q[0])) + Ink.width(Paper.tr(q[1])) + 34;
        int x = (W - all) / 2, y = H - 74;
        Ink.pic(g, "page", x - 8, y - 5, all + 6, 27);
        for (String[] q : t) {
            String a = Paper.tr(q[0]), b = Paper.tr(q[1]);
            int aw = Ink.width(a) + 12;
            Ink.pic(g, "btn", x, y, aw, 17);
            Ink.text(g, a, x + 6, y + 5, Ink.RED, 0);
            Ink.text(g, b, x + aw + 5, y + 5, Ink.INK, 0);
            x += aw + Ink.width(b) + 22;
        }
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- линии на земле
    static void world(PoseStack pose, Camera cam) {
        if (route == null) return;
        Minecraft mc = Minecraft.getInstance();
        List<Route.Point> l = route.points;
        int h = l.size() * 31 + (route.mode == Route.Mode.LOOP ? 1 : 0);
        for (Route.Point p : l) h = h * 31 + Double.hashCode(p.x * 3 + p.z * 7 + p.y);
        if (h != hash) {
            hash = h;
            WAY.clear();
            for (int i = 0; i + 1 < l.size(); i++) WAY.add(Paths.find(mc.level, l.get(i).at(), l.get(i + 1).at(), route.doors));
            if (route.mode == Route.Mode.LOOP && l.size() > 2) WAY.add(Paths.find(mc.level, l.get(l.size() - 1).at(), l.get(0).at(), route.doors));
        }
        Vec3 c = cam.getPosition();
        pose.pushPose();
        pose.translate(-c.x, -c.y, -c.z);
        Matrix4f m = pose.last().pose();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;
        for (List<Vec3> w : WAY) for (int i = 0; i + 1 < w.size(); i++) {
            Vec3 p = w.get(i), q = w.get(i + 1), d = q.subtract(p);
            double len = d.length();
            if (len < 0.05) continue;
            Vec3 u = d.scale(1 / len), n = new Vec3(-u.z, 0, u.x).normalize().scale(0.045);
            for (double t = 0.1; t < len - 0.05; t += 0.42) {
                quad(b, m, p.add(u.scale(t)), p.add(u.scale(Math.min(len, t + 0.24))), n, 0xFFC6564E);
                any = true;
            }
        }
        for (int i = 0; i < l.size(); i++) {
            Vec3 p = l.get(i).at();
            square(b, m, p, 0.24, 0.025, 0xFFFFF8E8);
            square(b, m, p, 0.17, 0.03, 0xFFC6564E);
            any = true;
        }
        if (any) BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        var buf = mc.renderBuffers().bufferSource();
        for (int pass = 0; pass < 2; pass++) {                               // сначала все бумажки, потом буквы на них
            for (int i = 0; i < l.size(); i++) {
                Route.Point p = l.get(i);
                pose.pushPose();
                pose.translate(p.x, p.y + 0.66, p.z);
                pose.mulPose(cam.rotation());
                float far = (float) Math.max(1, Math.sqrt(p.at().distanceToSqr(c)) / 9);
                pose.scale(0.026F * far, -0.026F * far, 0.026F * far);
                String s = String.valueOf(i + 1);
                label(pose, buf, Ink.title(s), Ink.wide(s), -4, pass, Ink.RED);
                if (p.wait > 0) {
                    String t = Paper.tr("anim.npc_live." + p.anim) + " · " + p.wait + " " + Paper.tr("unit.npc_live.sec");
                    pose.scale(0.62F, 0.62F, 0.62F);
                    label(pose, buf, Ink.text(t), Ink.width(t), 11, pass, Ink.INK);
                }
                pose.popPose();
            }
            buf.endBatch();
        }
        pose.popPose();
    }

    private static void label(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buf, net.minecraft.network.chat.Component t, int w, int y, int pass, int color) {
        if (pass == 0) Minecraft.getInstance().font.drawInBatch(t, -w / 2F, y, 0x01FFF8E8, false, pose.last().pose(), buf, Font.DisplayMode.SEE_THROUGH, 0xF2FFF8E8, LightTexture.FULL_BRIGHT);
        else Minecraft.getInstance().font.drawInBatch(t, -w / 2F, y, 0xFF000000 | color, false, pose.last().pose(), buf, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
    }

    private static void quad(BufferBuilder b, Matrix4f m, Vec3 p, Vec3 q, Vec3 n, int c) {
        float y = 0.03F;
        b.addVertex(m, (float) (p.x - n.x), (float) p.y + y, (float) (p.z - n.z)).setColor(c);
        b.addVertex(m, (float) (q.x - n.x), (float) q.y + y, (float) (q.z - n.z)).setColor(c);
        b.addVertex(m, (float) (q.x + n.x), (float) q.y + y, (float) (q.z + n.z)).setColor(c);
        b.addVertex(m, (float) (p.x + n.x), (float) p.y + y, (float) (p.z + n.z)).setColor(c);
    }

    private static void square(BufferBuilder b, Matrix4f m, Vec3 p, double r, double y, int c) { quad(b, m, p.add(0, y - 0.03, -r), p.add(0, y - 0.03, r), new Vec3(r, 0, 0), c); }

    private RouteTool() {}
}
