package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.KioskBlock;
import com.cityvehicles.block.MetroKioskBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Экран терминала — настоящий: камера плавно встаёт перед стеклом (игрок остаётся на месте), интерфейс {@link KioskScreen}
 * рисуется в {@link KioskLayer} и проявляется прямо на модели, а мышь попадает в точку стекла лучом из камеры.
 */
@EventBusSubscriber(modid = CityVehicles.ID, value = Dist.CLIENT)
public final class KioskCam {
    /** Стекло в единицах модели (1/32 блока): где начинается плоскость, полширины, низ и высота вдоль неё; наклон назад в градусах. */
    private record Glass(float y, float z, float tilt, float half, float low, float high, float slotY, float topY) {}

    private static final Glass BUS = new Glass(34.3F, 9.6F, 9.5F, 9.6F, 2.2F, 22F, 11, 62), METRO = new Glass(0, 5, 0, 10.6F, 21, 31.4F, 2, 62);
    /** Насколько интерфейс выступает над нарисованным экраном, чтобы не мерцать с ним. */
    private static final float LIFT = 0.36F;
    private static final double FILL = 0.86, FOV = Math.toRadians(46);
    private static final float OPEN_S = 0.55F, CLOSE_S = 0.4F, PEEK_IN = 0.3F, PEEK_HOLD = 1.0F, PEEK_OUT = 0.45F;

    private static BlockPos pos = BlockPos.ZERO;
    private static Direction facing = Direction.NORTH;
    private static Glass glass = BUS;
    private static double dist;
    private static float from;
    private static boolean started, opening, captured;
    private static long changedAt, peekAt;
    private static CameraType prevType;
    private static final Matrix4f PROJ = new Matrix4f(), VIEW = new Matrix4f();
    private static Vec3 cam = Vec3.ZERO;

    // ================================================================ наезд
    /** false — на этом месте уже не терминал. */
    static boolean open(Level level, BlockPos p) {
        BlockState st = level.getBlockState(p);
        if (!(st.getBlock() instanceof KioskBlock)) return false;
        pos = p.immutable();
        facing = st.getValue(KioskBlock.FACING);
        glass = st.getBlock() instanceof MetroKioskBlock ? METRO : BUS;
        dist = halfScreen() / Math.tan(FOV / 2);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {                                             // напротив стена — камера встаёт ближе, перед ней
            Vec3 c = point(0.5, 0.5), n = normal(), a = c.add(n.scale(0.15)), b = c.add(n.scale(dist + 0.15));
            HitResult h = level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (h.getType() != HitResult.Type.MISS) dist = Math.max(0.35, h.getLocation().distanceTo(a));
        }
        from = started ? raw() : 0;
        started = opening = true;
        captured = false;
        peekAt = 0;
        changedAt = System.nanoTime();
        if (prevType == null) prevType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        return true;
    }

    static void close() {
        if (!started || !opening) return;
        from = raw();
        opening = false;
        changedAt = System.nanoTime();
    }

    private static void reset() {
        started = opening = false;
        if (prevType != null) Minecraft.getInstance().options.setCameraType(prevType);
        prevType = null;
    }

    /** Билет куплен: на миг опустить взгляд к щели. */
    static void peek() { peekAt = System.nanoTime(); }

    private static float raw() {
        if (!started) return 0;
        float s = (System.nanoTime() - changedAt) / 1e9F;
        return opening ? Math.min(1F, from + s / OPEN_S) : Math.max(0F, from - s / CLOSE_S);
    }

    private static float smooth(float t) { return t * t * (3 - 2 * t); }

    static float value() { return smooth(raw()); }
    public static boolean active() { return started && value() > 0.001F; }
    static boolean arrived() { return started && opening && raw() >= 1F; }

    private static float peeking() {
        if (peekAt == 0) return 0;
        float s = (System.nanoTime() - peekAt) / 1e9F, t = s < PEEK_IN ? s / PEEK_IN : s < PEEK_IN + PEEK_HOLD ? 1 : 1 - (s - PEEK_IN - PEEK_HOLD) / PEEK_OUT;
        if (t > 0) return smooth(t);
        peekAt = 0;
        return 0;
    }

    // ================================================================ геометрия
    private static Vec3 world(double x, double y, double z) {
        x /= 32;
        z /= 32;
        return new Vec3(pos.getX() + 0.5 + x * facing.getStepZ() + z * facing.getStepX(), pos.getY() + y / 32, pos.getZ() + 0.5 - x * facing.getStepX() + z * facing.getStepZ());
    }

    /** Точка стекла в мире: (0, 0) — левый верхний угол, (1, 1) — правый нижний. */
    static Vec3 point(double u, double v) {
        double a = Math.toRadians(glass.tilt), up = glass.low + glass.high * (1 - v);
        return world((u * 2 - 1) * glass.half, glass.y + up * Math.cos(a) + LIFT * Math.sin(a), glass.z - up * Math.sin(a) + LIFT * Math.cos(a));
    }

    private static Vec3 normal() {
        double a = Math.toRadians(glass.tilt);
        return new Vec3(facing.getStepX() * Math.cos(a), Math.sin(a), facing.getStepZ() * Math.cos(a));
    }

    /** Половина высоты кадра в блоках: стекло занимает FILL высоты, а в узком окне — и ширины. */
    private static double halfScreen() {
        var win = Minecraft.getInstance().getWindow();
        return Math.max(glass.high / 64.0, glass.half / 32.0 * win.getHeight() / Math.max(1, win.getWidth())) / FILL;
    }

    /** Где камера: между глазами игрока и своим местом перед стеклом. */
    public static Vec3 at(Vec3 eyes) { return eyes.lerp(point(0.5, 0.5).add(normal().scale(dist)), value()); }

    private static Vec3 target() { return point(0.5, 0.5).lerp(world(0, (glass.slotY + glass.topY) / 2, glass.z), peeking()); }

    private static double fov() {
        double half = Mth.lerp(peeking(), halfScreen(), Math.max(halfScreen(), (glass.topY - glass.slotY) / 64.0 / 0.92));
        return Mth.clamp(Math.toDegrees(2 * Math.atan(half / dist)), 10, 120);
    }

    // ================================================================ мышь
    /** Мышь (в единицах GUI) -> доля стекла по ширине и высоте, или null, если мимо. */
    static double[] map(double mouseX, double mouseY) {
        if (!captured) return null;
        var win = Minecraft.getInstance().getWindow();
        double s = win.getGuiScale();
        Vector4f v = new Vector4f((float) (2 * mouseX * s / win.getWidth() - 1), (float) (1 - 2 * mouseY * s / win.getHeight()), 0.5F, 1);
        new Matrix4f(PROJ).mul(VIEW).invert().transform(v);
        if (Math.abs(v.w) < 1e-9F) return null;
        Vec3 d = new Vec3(v.x / v.w, v.y / v.w, v.z / v.w), o = point(0, 0), a = point(1, 0).subtract(o), b = point(0, 1).subtract(o), n = a.cross(b);
        double k = d.dot(n);
        if (Math.abs(k) < 1e-9) return null;
        double t = o.subtract(cam).dot(n) / k;
        if (t <= 0) return null;
        Vec3 h = cam.add(d.scale(t)).subtract(o);
        double x = h.dot(a) / a.lengthSqr(), y = h.dot(b) / b.lengthSqr();
        return x < 0 || x > 1 || y < 0 || y > 1 ? null : new double[] {x, y};
    }

    /** Наоборот: где на экране (в единицах GUI) видна точка стекла. Нужно проверкам. */
    public static double[] project(double u, double v) {
        Vec3 p = point(u, v).subtract(cam);
        Vector4f q = new Vector4f((float) p.x, (float) p.y, (float) p.z, 1);
        VIEW.transform(q);
        PROJ.transform(q);
        var win = Minecraft.getInstance().getWindow();
        double s = win.getGuiScale();
        return new double[] {(q.x / q.w + 1) / 2 * win.getWidth() / s, (1 - q.y / q.w) / 2 * win.getHeight() / s};
    }

    // ================================================================ стекло на модели
    /** Живой экран поверх нарисованного: проявляется вместе с наездом. pose — середина низа блока, лицо к +z. */
    static void draw(BlockPos p, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buf) {
        if (!started || !p.equals(pos) || !KioskLayer.ready(glass == METRO)) return;
        int a = Math.round(255 * value());
        if (a < 4) return;
        pose.pushPose();
        pose.translate(0, glass.y / 32, glass.z / 32);
        pose.mulPose(Axis.XP.rotationDegrees(-glass.tilt));
        VertexConsumer vc = buf.getBuffer(net.minecraft.client.renderer.RenderType.text(KioskLayer.id(glass == METRO)));
        Matrix4f m = pose.last().pose();
        for (int k = 0; k < 4; k++) {                                        // у буфера кадра строки идут снизу вверх
            boolean right = k == 1 || k == 2, top = k > 1;
            vc.addVertex(m, (right ? glass.half : -glass.half) / 32, (glass.low + (top ? glass.high : 0)) / 32, LIFT / 32).setColor(255, 255, 255, a).setUv(right ? 1 : 0, top ? 1 : 0).setLight(LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    // ================================================================ события
    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (!active()) return;
        Vec3 p = at(e.getCamera().getEntity().getEyePosition((float) e.getPartialTick())), d = target().subtract(p);     // место камеры ставит CameraMixin, здесь оно же
        float v = value(), yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F, pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
        e.setYaw(Mth.rotLerp(v, e.getYaw(), yaw));
        e.setPitch(Mth.lerp(v, e.getPitch(), pitch));
        e.setRoll(Mth.lerp(v, e.getRoll(), 0F));
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) { if (active() && e.usedConfiguredFov()) e.setFOV(Mth.lerp(value(), e.getFOV(), fov())); }

    @SubscribeEvent
    public static void matrices(RenderLevelStageEvent e) {
        if (!started || e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        PROJ.set(e.getProjectionMatrix());
        VIEW.set(e.getModelViewMatrix());
        cam = e.getCamera().getPosition();
        captured = true;
    }

    /** Интерфейс рисуется до мира, поэтому стекло показывает его без отставания. */
    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.screen instanceof KioskScreen s) s.renderLayer(e.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    @SubscribeEvent public static void hand(RenderHandEvent e) { if (active()) e.setCanceled(true); }
    @SubscribeEvent public static void hud(RenderGuiEvent.Pre e) { if (active()) e.setCanceled(true); }
    @SubscribeEvent public static void outline(RenderHighlightEvent.Block e) { if (active()) e.setCanceled(true); }

    /** Экран закрыли как угодно (другой экран, выход в меню) — камера всё равно возвращается. */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (!started) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !opening && raw() <= 0) reset();
        else if (!(mc.screen instanceof KioskScreen)) close();
    }

    private KioskCam() {}
}
