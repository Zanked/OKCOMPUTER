package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.TallBlock;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.entity.BusSolid;
import com.cityvehicles.entity.TrainEntity;
import com.cityvehicles.net.Net;
import com.cityvehicles.ride.Rides;
import com.cityvehicles.world.Track;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Камера поездки: сама выбирает кадры — у дороги, сбоку, сверху, из салона, у остановки. Кадр берётся, только если автобус
 * из него видно (между ними нет стен и деревьев); если по пути что-то закрыло вид, камера переключается на другой.
 */
@EventBusSubscriber(modid = CityVehicles.ID, value = Dist.CLIENT)
public final class RideCam {
    enum Kind { ROAD, SIDE, INSIDE, HIGH, FRONT, ARRIVE, CAB, TAIL }

    private record Shot(Kind kind, int side, double far, double up, Vec3 fixed, int max) {}
    private record View(Vec3 pos, Vec3 look, float fov) {}

    private static final Kind[] LOOP = {Kind.SIDE, Kind.INSIDE, Kind.HIGH, Kind.FRONT, Kind.ROAD};

    /** Метро: в туннеле хороши кадры впереди поезда, из кабины и вслед, снаружи — сбоку и сверху. */
    private static final Kind[] METRO = {Kind.CAB, Kind.SIDE, Kind.FRONT, Kind.INSIDE, Kind.HIGH, Kind.TAIL, Kind.ROAD};

    static boolean on, seat, metro;
    static int stage, number = 1, color, skip, of = 1;
    static String title = "";
    static double stop;
    /** Затемнение: 1 — чёрный экран. */
    static float black, blackO;
    static int boardLeft = -1;
    private static int busId, waited = -1, ending = -1, lost, age, blocked, turn, boardAge;
    private static boolean wantBlack, shiftWas, jumpWas, dockingDone;
    private static Shot shot;
    private static float yaw, pitch, fov = 70;

    public static BusEntity bus() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getEntity(busId) instanceof BusEntity b ? b : null;
    }

    /** Сценка идёт (камера наша или вид с места). */
    public static boolean active() { return on; }

    /** Игра показывает кадр сценки, а не глаза игрока. */
    public static boolean filming() { return on && !seat && shot != null; }

    static void command(Net.Cine c) {
        switch (c.kind()) {
            case Net.C_STAGE -> {
                if (!on) before = Minecraft.getInstance().options.getCameraType();
                else if (busId != c.bus() && bus() != null) for (BusEntity b : bus().cars()) b.hidden = true;
                on = true;
                busId = c.bus();
                if (bus() != null) metro = bus().metro();
                stage = c.a();
                stop = c.stop();
                title = com.cityvehicles.ride.Taxis.name(c.title()).getString();
                number = c.number();
                color = c.color();
                skip = c.n();
                of = Math.max(1, c.of());
                boardLeft = -1;
                shot = null;
                dockingDone = false;
                turn = stage == Rides.S_WHOLE ? 0 : stage == Rides.S_LAST ? 2 : 0;
                waited = stage == Rides.S_MID || stage == Rides.S_LAST ? 0 : -1;
                ending = -1;
                lost = 0;
            }
            case Net.C_GO -> {
                waited = -1;
                wantBlack = false;
            }
            case Net.C_FADE -> wantBlack = true;
            case Net.C_END -> {
                back();
                on = false;
                seat = false;
                shot = null;
                waited = -1;
                boardLeft = -1;
                ending = 0;
            }
            case Net.C_BOARD -> {
                skip = c.n();
                of = Math.max(1, c.of());
                if (c.a() >= 0) {
                    if (boardLeft < 0) Minecraft.getInstance().gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
                    boardLeft = c.a();
                    boardAge = 0;
                    title = com.cityvehicles.ride.Taxis.name(c.title()).getString();
                    number = c.number();
                    color = c.color();
                }
            }
            default -> { }
        }
    }

    static void reset() {
        RideHud.say("");
        if (on) back();
        on = seat = wantBlack = false;
        shot = null;
        black = blackO = 0;
        aboard = null;
        aim = -1;
        waited = ending = boardLeft = -1;
    }

    /** Вид игрока, какой был до поездки. */
    private static CameraType before = CameraType.FIRST_PERSON;

    private static void back() { if (seat) Minecraft.getInstance().options.setCameraType(before); }

    /** F5 в поездке: камера → с места → снаружи, за автобусом → снова камера. */
    private static void turnView(LocalPlayer me) {
        Options o = Minecraft.getInstance().options;
        if (!seat) {
            seat = true;
            o.setCameraType(CameraType.FIRST_PERSON);
        } else if (o.getCameraType().isFirstPerson()) {
            o.setCameraType(CameraType.THIRD_PERSON_BACK);
            me.setXRot(18);
            me.xRotO = 18;
        } else {
            seat = false;
            o.setCameraType(before);
        }
    }

    static boolean outside() { return seat && !Minecraft.getInstance().options.getCameraType().isFirstPerson(); }

    /** Вид от третьего лица в автобусе: камера отъезжает дальше, за кузов, а не застревает в салоне. */
    @SubscribeEvent
    public static void distance(CalculateDetachedCameraDistanceEvent e) { if (e.getCamera().getEntity() != null && e.getCamera().getEntity().getVehicle() instanceof BusEntity) e.setDistance(Math.max(e.getDistance(), e.getCamera().getEntity().getVehicle() instanceof com.cityvehicles.entity.TaxiEntity ? 6.5F : 9.5F)); }

    public static boolean aims(BusEntity b) {
        net.minecraft.world.entity.Entity me = Minecraft.getInstance().getCameraEntity();
        if (me instanceof net.minecraft.world.entity.player.Player p && BusSolid.around(p) == b) return b.aimedSeat(me.getEyePosition(), me.getViewVector(1)) >= 0;   // в салоне нажимают на кресло, а не на автобус
        return me != null && b.aimed(me.getEyePosition(), me.getViewVector(1));
    }

    /** Автобус, в котором мы стоим, и кресло под прицелом. */
    static BusEntity aboard;
    static int aim = -1;

    /** ПКМ по креслу в салоне. */
    public static void sit(BusEntity b) {
        LocalPlayer me = Minecraft.getInstance().player;
        if (me == null || BusSolid.around(me) != b) return;
        int i = b.aimedSeat(me.getEyePosition(), me.getViewVector(1));
        if (i >= 0) PacketDistributor.sendToServer(new Net.Key(Net.KEY_SEAT, i));
    }

    // ================================================================ кадры
    private static View view(Shot s, Track.Pose p, BusEntity b, double at) {
        boolean taxi = b.taxi();
        if (b.metro()) return switch (s.kind) {
            case ROAD, ARRIVE -> new View(s.fixed, p.local(0, 1.95, 1.2), s.kind == Kind.ROAD ? 52 : 56);
            case SIDE -> new View(p.local(s.side * 8.6 * s.far, 2.9 * s.up, 4.5), p.local(0, 1.7, -3.4), 58);
            case HIGH -> new View(p.local(s.side * 4.4 * s.far, 7.4 * s.up, -17.5 * s.far), p.local(0, 1.2, 2), 56);
            case FRONT -> new View(b.track().pose(at + 11.5 * s.far).local(s.side * 1.1, 2.15 * s.up, 0), p.local(0, 1.9, 2.5), 54);
            case TAIL -> new View(b.track().pose(at - TrainEntity.GAP - 12 * s.far).local(s.side * 0.9, 2.5 * s.up, 0), p.local(0, 1.8, -TrainEntity.GAP), 54);
            case INSIDE -> new View(p.local(s.side * 0.42, 2.84, -3.75), p.local(s.side * -0.10, 1.95, 1.6), 74);
            case CAB -> new View(p.local(-0.52, 2.5, 3.3), p.local(-0.3, 1.95, 12), 74);
        };
        if (taxi) return switch (s.kind) {                                    // машина меньше — камера ближе и ниже
            case ROAD, ARRIVE -> new View(s.fixed, p.local(0, 0.95, 0.5), s.kind == Kind.ROAD ? 44 : 48);
            case SIDE -> new View(p.local(s.side * 5.1 * s.far, 1.5 * s.up, 1.8), p.local(0, 0.95, 0.1), 52);
            case HIGH -> new View(p.local(s.side * 2.6 * s.far, 4.4 * s.up, -6.6 * s.far), p.local(0, 0.8, 2.8), 58);
            case FRONT -> new View(p.local(s.side * 2.0, 1.05 * s.up, 6.6 * s.far), p.local(0, 1.0, 0), 48);
            case INSIDE -> new View(p.local(-0.06, 1.52, -1.0), p.local(-0.02, 1.27, 2.2), 74);
            default -> new View(p.local(-0.06, 1.52, -1.0), p.local(-0.02, 1.27, 2.2), 74);
        };
        return switch (s.kind) {
            case ROAD, ARRIVE -> new View(s.fixed, p.local(0, 1.45, 0.9), s.kind == Kind.ROAD ? 46 : 50);
            case SIDE -> new View(p.local(s.side * 7.4 * s.far, 2.2 * s.up, 2.6), p.local(0, 1.45, 0.2), 52);
            case HIGH -> new View(p.local(s.side * 3.6 * s.far, 6.4 * s.up, -9.5 * s.far), p.local(0, 1.1, 4), 58);
            case FRONT -> new View(p.local(s.side * 2.8, 1.35 * s.up, 9.4 * s.far), p.local(0, 1.5, 0), 48);
            default -> new View(p.local(0.05, 2.12, -2.3), p.local(0, 1.72, 2.6), 68);
        };
    }

    private static Shot make(Kind k, int side, double far, double up, BusEntity b) {
        Vec3 at = Vec3.ZERO;
        if (k == Kind.INSIDE && b.metro() && Minecraft.getInstance().player != null) {   // с другой стороны от нас: иначе наше плечо закрывает весь вагон
            Vec3 d = Minecraft.getInstance().player.position().subtract(b.position()), l = b.track().pose(b.s()).local(1, 0, 0).subtract(b.track().pose(b.s()).pos());
            side = d.dot(l) > 0 ? -1 : 1;
        }
        if (k == Kind.ROAD) {
            Track.Pose p = b.track().pose(b.s() + (b.metro() ? 17 : 13));
            at = b.metro() ? p.local(side * 3.7 * far, 2.3 * up, 0) : b.taxi() ? p.local(side * 3.4 * far, 1.1 * up, -2) : p.local(side * 4.6 * far, 1.5 * up, 0);
        } else if (k == Kind.ARRIVE) {
            Track.Pose p = b.track().pose(stop);
            at = b.metro() ? p.local(side * 4.3 * far, 2.95 * up, 8.6) : b.taxi() ? p.local(side * 4.2 * far, 1.3 * up, 4.8) : p.local(side * 5.4 * far, 1.75 * up, 6.6);
        }
        return new Shot(k, side, far, up, at, switch (k) { case ROAD -> 78; case SIDE -> 92; case INSIDE -> 84; case HIGH -> 84; case FRONT -> 74; case CAB -> 96; case TAIL -> 70; case ARRIVE -> 100000; });
    }

    private static boolean clear(Vec3 a, Vec3 b) {
        Minecraft mc = Minecraft.getInstance();
        BlockHitResult hit = mc.level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof TallBlock;   // знак и автомат в кадре — это красиво
    }

    private static boolean sees(Shot s, Track.Pose p, BusEntity b, double at) {
        if (s.kind == Kind.INSIDE || s.kind == Kind.CAB) return true;
        boolean taxi = b.taxi();
        if (s.kind == Kind.FRONT && b.metro() && at + 11.5 * s.far > b.track().length() || s.kind == Kind.TAIL && at - TrainEntity.GAP - 12 * s.far < 0) return false;
        Vec3 c = view(s, p, b, at).pos;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.level.noCollision(new AABB(c, c).inflate(0.3)) || !mc.level.getFluidState(BlockPos.containing(c)).isEmpty()) return false;
        if (b.metro()) return (s.kind == Kind.TAIL || clear(c, p.local(0, 2.5, s.kind == Kind.HIGH ? -3 : 4.2))) && (s.kind == Kind.FRONT || clear(c, p.local(0, 2.5, s.kind == Kind.TAIL ? -13 : s.kind == Kind.HIGH || s.kind == Kind.SIDE ? -9 : 0)));
        return taxi ? clear(c, p.local(0, 1.4, 0)) && clear(c, p.local(0, 1.2, 1.9)) : clear(c, p.local(0, 1.9, 0)) && clear(c, p.local(0, 1.9, 2.9));
    }

    /** Видно ли автобус из этого кадра ближайшие секунды. */
    private static boolean good(Shot s, BusEntity b) {
        for (int t : new int[]{0, 10, 24, 40, 60}) {
            double at = b.s() + Math.max(b.speed(), stage == Rides.S_DEPART || stage == Rides.S_WHOLE ? 0.3 : 0.45) * t;
            if (stage == Rides.S_WHOLE || stage == Rides.S_LAST) at = Math.min(at, stop);
            if (s.kind == Kind.ROAD && s.fixed.distanceTo(b.track().at(at)) > (b.metro() ? 21 : 17)) break;
            if (!sees(s, b.track().pose(at), b, at)) return false;
        }
        return true;
    }

    private static final double[][] TRIES = {{1, 1}, {0.8, 1}, {0.62, 1.25}, {1, 1.7}, {1.25, 1.4}, {0.7, 2.1}};

    private static Shot pick(Kind k, BusEntity b) {
        int first = (turn & 1) == 0 ? b.side() : -b.side();                  // сначала — со стороны двери
        if (k == Kind.ARRIVE) first = b.side();
        for (double[] t : TRIES) for (int side : new int[]{first, -first}) {
            Shot s = make(k, side, t[0], t[1], b);
            if (good(s, b)) return s;
            if (k == Kind.INSIDE || k == Kind.CAB) return s;
        }
        return null;
    }

    private static void cut(BusEntity b) {
        age = 0;
        blocked = 0;
        boolean ends = stage == Rides.S_WHOLE || stage == Rides.S_LAST;
        if (ends && stop - b.s() < 19 && !dockingDone) {
            dockingDone = true;
            shot = pick(Kind.ARRIVE, b);
            if (shot != null) return;
        }
        if (stage == Rides.S_MID) {
            shot = make(b.metro() ? Kind.CAB : Kind.INSIDE, 1, 1, 1, b);
            return;
        }
        if (shot == null && stage != Rides.S_LAST && ((shot = pick(Kind.ROAD, b)) != null || b.metro() && (shot = pick(Kind.FRONT, b)) != null)) return;   // отъезд снимаем с обочины
        Kind before = shot == null ? null : shot.kind;
        Kind[] loop = b.metro() ? METRO : LOOP;
        for (int i = 0; i < loop.length; i++) {
            Kind k = loop[Math.floorMod(turn++, loop.length)];
            if (k == before) continue;
            Shot s = pick(k, b);
            if (s != null) {
                shot = s;
                return;
            }
        }
        shot = make(Kind.INSIDE, 1, 1, 1, b);
    }

    /** Вид снаружи на поезд: ходим вокруг его середины; в туннеле, где сбоку места нет, — вдоль пути позади него (спереди — перед ним). */
    private static Vec3 train(BusEntity b, float pt, boolean front) {
        Minecraft mc = Minecraft.getInstance();
        Track.Pose q = b.pose(pt);
        Vec3 c = q.local(0, 2.3, -TrainEntity.GAP / 2);
        yaw = mc.player.getViewYRot(pt) + (front ? 180 : 0);
        pitch = Mth.clamp(front ? -mc.player.getViewXRot(pt) : mc.player.getViewXRot(pt), 6, 80);
        double turn = Math.toRadians(yaw - q.yaw()), flat = Math.min(1.5 / Math.max(1e-3, Math.abs(Math.sin(turn))), 9.4 / Math.max(1e-3, Math.abs(Math.cos(turn))));
        double need = Math.min(flat / Math.cos(Math.toRadians(pitch)), 1.4 / Math.sin(Math.toRadians(pitch))) + 1.2, d = free(c, yaw, pitch, 14);
        if (d >= need) return c.subtract(Vec3.directionFromRotation(pitch, yaw).scale(d));
        double s = b.s(pt), at = front ? s + 12 : s - TrainEntity.GAP - 12.5;
        if (at < 0 || at > b.track().length()) at = front ? s - TrainEntity.GAP - 12.5 : s + 12;
        if (at < 0 || at > b.track().length()) return c.subtract(Vec3.directionFromRotation(pitch, yaw).scale(d));
        Vec3 from = b.track().pose(at).local(0, 2.6, 0), to = q.local(0, 1.9, at > s ? 3 : -TrainEntity.GAP), v = to.subtract(from);
        yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
        pitch = (float) -Math.toDegrees(Math.atan2(v.y, Math.hypot(v.x, v.z)));
        return from;
    }

    private static float lift;
    private static long liftAt;

    /** F5 в машине: камера ходит вокруг всей машины. Обычная упиралась в землю и оказывалась внутри кузова, стоило посмотреть чуть вверх. */
    private static Vec3 around(float pt) {
        Minecraft mc = Minecraft.getInstance();
        CameraType type = mc.options.getCameraType();
        if (type.isFirstPerson() || mc.level == null || mc.player == null || mc.getCameraEntity() != mc.player || !(mc.player.getVehicle() instanceof BusEntity b)) return null;
        boolean front = type.isMirrored();
        if (b.metro()) return train(b.lead(), pt, front);
        Vec3 c = b.pose(pt).local(0, b.high() * 0.6, 0);
        float y = mc.player.getViewYRot(pt) + (front ? 180 : 0), p = Mth.clamp(front ? -mc.player.getViewXRot(pt) : mc.player.getViewXRot(pt), 5, 80);
        double far = b.taxi() ? 6.4 : 9.8, need = Math.hypot(b.wide(), b.length()) + 1, best = -1;
        float up = p;
        for (float t = p; ; t = Math.min(80, t + 9)) {                       // дом или дерево рядом — камера поднимается над машиной, а не лезет в салон
            double d = free(c, y, t, far);
            if (d > best + 0.05) {
                best = d;
                up = t;
            }
            if (d >= need || t >= 80) break;
        }
        long now = net.minecraft.Util.getMillis();
        float k = now - liftAt > 400 ? 1 : 1 - (float) Math.exp(-(now - liftAt) / 90.0);
        liftAt = now;
        lift += (up - p - lift) * k;
        yaw = y;
        pitch = Mth.clamp(p + lift, 5, 80);
        return c.subtract(Vec3.directionFromRotation(pitch, yaw).scale(free(c, yaw, pitch, far)));
    }

    /** Сколько места позади камеры, если смотреть на машину под этим углом. */
    private static double free(Vec3 c, float yaw, float pitch, double far) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 d = Vec3.directionFromRotation(pitch, yaw).scale(-1);
        double r = far;
        for (int i = 0; i < 4; i++) {                                         // четыре угла кадра, как у обычной камеры
            Vec3 o = c.add((i & 1) * 0.3 - 0.15, (i >> 1) * 0.3 - 0.15, (i & 1) * 0.3 - 0.15);
            HitResult hit = mc.level.clip(new ClipContext(o, o.add(d.scale(far + 0.2)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() != HitResult.Type.MISS) r = Math.min(r, hit.getLocation().distanceTo(o) - 0.2);
        }
        return Math.max(0.2, r);
    }

    /** Место камеры в этом кадре; null — обычная камера. */
    public static Vec3 frame(float pt) {
        if (!filming()) return around(pt);
        BusEntity b = bus();
        if (b == null) return null;
        View v = view(shot, b.pose(pt), b, b.s(pt));
        Vec3 d = v.look.subtract(v.pos);
        yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        fov = v.fov;
        return v.pos;
    }

    // ================================================================ события
    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        if (frame((float) e.getPartialTick()) == null) return;                // считаем здесь же: иначе первый кадр после смены плана смотрел бы не туда
        boolean flip = Minecraft.getInstance().options.getCameraType().isMirrored();   // вид спереди игра после нас разворачивает сама — разворачиваем заранее обратно
        e.setYaw(flip ? yaw + 180 : yaw);
        e.setPitch(flip ? -pitch : pitch);
        e.setRoll(0);
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (filming() && e.usedConfiguredFov() && bus() != null) e.setFOV(fov);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) { if (on) e.setCanceled(true); }

    /** Ники в кадре не нужны. */
    @SubscribeEvent
    public static void names(RenderNameTagEvent e) { if (filming()) e.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE); }

    @SubscribeEvent
    public static void outline(RenderHighlightEvent.Block e) { if (on) e.setCanceled(true); }

    /** Раньше игры: иначе она сама забирает F5 и переключает вид, которого в сценке не видно. */
    @SubscribeEvent
    public static void keys(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (on && mc.player != null && mc.screen == null) while (mc.options.keyTogglePerspective.consumeClick()) turnView(mc.player);
    }

    private static boolean holds(BusEntity b, LocalPlayer me) { return me.getVehicle() instanceof BusEntity c && c.lead() == b.lead(); }

    private static boolean built(Vec3 p) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos b = BlockPos.containing(p);
        return mc.level.isLoaded(b) && mc.levelRenderer.isSectionCompiled(b);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        aboard = me.isSpectator() ? null : BusSolid.around(me);
        aim = aboard == null ? -1 : aboard.aimedSeat(me.getEyePosition(), me.getViewVector(1));
        blackO = black;
        black = Mth.clamp(black + (wantBlack ? 0.1F : -0.085F), 0, 1);
        if (boardLeft >= 0 && (++boardAge > 40 || boardAge > 6 && !me.isPassenger())) boardLeft = -1;
        if (ending >= 0 && (++ending > 60 || ending > 5 && built(me.position()) && built(me.position().add(me.getLookAngle().scale(12))))) {
            ending = -1;
            wantBlack = false;
        }
        boolean shift = mc.options.keyShift.isDown() && mc.screen == null, jump = mc.options.keyJump.isDown() && mc.screen == null;
        if (boardLeft >= 0 && jump && !jumpWas) PacketDistributor.sendToServer(new Net.Key(Net.KEY_GO, 0));
        if (on && shift && !shiftWas && waited < 0 && !wantBlack) PacketDistributor.sendToServer(new Net.Key(Net.KEY_SKIP, 0));
        shiftWas = shift;
        jumpWas = jump;
        if (!on) return;
        BusEntity b = bus();
        lost = b != null && holds(b, me) ? 0 : lost + 1;
        if (lost > 200) {                                                    // что-то пошло не так — отдаём управление
            reset();
            return;
        }
        if (b == null) return;
        metro = b.metro();
        if (shot == null) cut(b);
        if (waited >= 0) {                                                   // экран тёмный: ждём, пока новое место прогрузится
            waited++;
            boolean ready = holds(b, me) && built(b.position()) && built(b.track().at(b.s() + 14)) && built(b.track().at(b.s() + 28));
            if (waited > 8 && ready || waited > 110) {
                waited = -1;
                shot = null;
                cut(b);
                PacketDistributor.sendToServer(new Net.Key(Net.KEY_READY, stage));
            }
            return;
        }
        age++;
        boolean ends = stage == Rides.S_WHOLE || stage == Rides.S_LAST, dock = ends && !dockingDone && stop - b.s() < 19 && age > 24;
        blocked = sees(shot, b.track().pose(b.s()), b, b.s()) ? 0 : blocked + 1;
        boolean passed = shot.kind == Kind.ROAD && age > 30 && shot.fixed.distanceTo(b.position()) > (b.metro() ? 19 : 15);
        if (age > shot.max || dock || passed || blocked > 5 && age > 10) cut(b);
    }

    /** Для проверок. */
    public static float dark() { return black; }
    public static String debug() { return (on ? "stage " + stage + " " : "off ") + (shot == null ? "-" : shot.kind + " side " + shot.side + " far " + shot.far + " up " + shot.up) + " black " + black + " board " + boardLeft; }
    public static boolean seatView() { return seat; }

    private RideCam() {}
}
