package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.net.Net;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Маршрутный лист в руке: дороги видны на земле лентой со стрелками, а записываемый путь тянется за игроком. */
@EventBusSubscriber(modid = CityVehicles.ID, value = Dist.CLIENT)
public final class SheetClient {
    static boolean recording;
    static String from = "";
    static double length;
    private static int color;
    private static final List<Vec3> PTS = new ArrayList<>();
    private static List<Net.Road> roads = List.of();

    static void record(Net.Record v) {
        switch (v.kind()) {
            case Net.REC_START -> {
                recording = true;
                from = v.name();
                color = v.color();
                PTS.clear();
                length = 0;
            }
            case Net.REC_POINT -> {
                if (!PTS.isEmpty()) length += PTS.get(PTS.size() - 1).distanceTo(v.at());
                PTS.add(v.at());
            }
            default -> {
                recording = false;
                PTS.clear();
            }
        }
    }

    static void roads(List<Net.Road> r) { roads = r; }

    static boolean held() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && (mc.player.getMainHandItem().is(CityVehicles.ROUTE_SHEET.get()) || mc.player.getOffhandItem().is(CityVehicles.ROUTE_SHEET.get()));
    }

    @SubscribeEvent
    public static void out(ClientPlayerNetworkEvent.LoggingOut e) {
        recording = false;
        PTS.clear();
        roads = List.of();
        RideCam.reset();
        TaxiPhone.clear();
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !recording && (roads.isEmpty() || !held())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || RideCam.active()) return;
        Vec3 c = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(-c.x, -c.y, -c.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(RenderType.debugQuads());
        float t = (mc.level.getGameTime() % 1000 + e.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.06F;
        if (held()) for (Net.Road r : roads) ribbon(pose.last().pose(), vc, r.pts(), CityVehicles.color(r.color()), c, t, 0.75F);
        if (recording) ribbon(pose.last().pose(), vc, PTS, CityVehicles.color(color), c, t, 0.95F);
        buf.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    /** Лента из стрелок: каждая вторая точка — уголок, яркость бежит вперёд по дороге. */
    private static void ribbon(Matrix4f m, VertexConsumer vc, List<Vec3> p, int color, Vec3 eye, float t, float alpha) {
        int rgb = Ui.mix(0xFF000000 | color, 0xFFFFFFFF, 0.25F) & 0xFFFFFF;
        for (int i = 1; i < p.size(); i++) {
            Vec3 a = p.get(i - 1), b = p.get(i);
            double far = a.distanceToSqr(eye);
            if (far > 72 * 72) continue;
            double dx = b.x - a.x, dz = b.z - a.z, l = Math.hypot(dx, dz);
            if (l < 1e-3) continue;
            dx /= l;
            dz /= l;
            float wave = 0.5F + 0.5F * (float) Math.sin((i * 0.55F - t * 3) * 1.2F), k = alpha * (0.55F + 0.45F * wave) * (float) Math.min(1, 1.4 - far / (72 * 72));
            int col = (int) (Math.max(0, Math.min(1, k)) * 255) << 24 | rgb;
            double y = Math.max(a.y, b.y) + 0.07, mx = (a.x + b.x) / 2, mz = (a.z + b.z) / 2;
            for (int s = -1; s <= 1; s += 2) {                               // две половинки уголка
                double sx = -dz * s * 0.42, sz = dx * s * 0.42;
                double[][] q = {{mx + dx * 0.36, mz + dz * 0.36}, {mx + sx - dx * 0.06, mz + sz - dz * 0.06}, {mx + sx - dx * 0.36, mz + sz - dz * 0.36}, {mx + dx * 0.06, mz + dz * 0.06}};
                for (int j = 0; j < 4; j++) {
                    int n = s > 0 ? j : 3 - j;
                    vc.addVertex(m, (float) q[n][0], (float) y, (float) q[n][1]).setColor(col);
                }
            }
        }
    }

    private SheetClient() {}
}
