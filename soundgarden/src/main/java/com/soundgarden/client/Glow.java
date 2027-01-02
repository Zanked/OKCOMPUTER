package com.soundgarden.client;

import com.soundgarden.block.GearBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/**
 * Весь свет сцены — лучи, лазеры, пятна, фонарики — рисуется одним проходом, когда мир уже готов. Так он ложится поверх воды и неба,
 * и шейдеры его не перекрашивают: светится сам, тени не отбрасывает.
 */
final class Glow {
    /** Свет складывается с тем, что под ним, и ничего собой не загораживает. */
    private static final class Shine extends RenderStateShard {
        /** Обычная игра: как молния, с туманом вдали. */
        static final RenderType PLAIN = of("soundgarden_shine", RENDERTYPE_LIGHTNING_SHADER);
        /** С шейдерами: простая заливка. Молнию многие паки красят по-своему и слепят ею, а заливку не трогает никто. */
        static final RenderType PACK = of("soundgarden_shine_pack", POSITION_COLOR_SHADER);

        private static RenderType of(String name, ShaderStateShard shader) {
            return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 17, false, false,
                RenderType.CompositeState.builder().setShaderState(shader).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }

        private Shine() { super("", () -> {}, () -> {}); }
    }

    /** Во сколько раз поднять свет: шейдеры приглушают его вместе со всем кадром. */
    private static float gain = 1;

    /** Одна вершина света. */
    static void put(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, float r, float g, float b, float a) {
        v.addVertex(p, x, y, z).setColor(r, g, b, Math.max(0, Math.min(1, a * gain)));
    }

    private record Torch(Vector3f at, float power) {}

    private static final Set<GearBlockEntity> GEAR = new LinkedHashSet<>();
    private static final List<Torch> TORCHES = new ArrayList<>();

    /** Прибор попал в кадр. */
    static void see(GearBlockEntity e) { if (!shadow()) GEAR.add(e); }

    /** Фонарик в руке зрителя; место — относительно камеры. */
    static void torch(Vector3f at, float power) { if (!shadow() && TORCHES.size() < 200) TORCHES.add(new Torch(at, power)); }

    static void clear() {
        GEAR.clear();
        TORCHES.clear();
    }

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (!GEAR.isEmpty() || !TORCHES.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = e.getCamera().getPosition();
            MultiBufferSource.BufferSource all = mc.renderBuffers().bufferSource();
            boolean pack = pack();
            RenderType type = pack ? Shine.PACK : Shine.PLAIN;
            gain = pack ? 1.5F : 1;
            VertexConsumer v = all.getBuffer(type);
            PoseStack pose = new PoseStack();
            for (GearBlockEntity g : GEAR) {
                Vec3 at = g.getBlockPos().getCenter().subtract(cam);
                pose.pushPose();
                pose.translate(at.x, at.y, at.z);
                Beams.draw(g, pose, v, new Vector3f((float) -at.x, (float) -at.y, (float) -at.z));
                pose.popPose();
            }
            for (Torch t : TORCHES) {
                pose.pushPose();
                pose.translate(t.at.x, t.at.y, t.at.z);
                pose.mulPose(e.getCamera().rotation());
                disc(v, pose.last(), 0.10F, 0.95F * t.power, 8);
                disc(v, pose.last(), 0.34F, 0.30F * t.power, 8);
                pose.popPose();
            }
            all.endBatch(type);
        }
        clear();
    }

    private static void disc(VertexConsumer v, PoseStack.Pose p, float r, float a, int n) {
        for (int i = 0; i < n; i++) {
            double x = Math.PI * 2 * i / n, y = Math.PI * 2 * (i + 1) / n;
            put(v, p, 0, 0, 0, 1, 0.97F, 0.88F, a);
            put(v, p, 0, 0, 0, 1, 0.97F, 0.88F, a);
            put(v, p, (float) Math.cos(y) * r, (float) Math.sin(y) * r, 0, 1, 0.97F, 0.88F, 0);
            put(v, p, (float) Math.cos(x) * r, (float) Math.sin(x) * r, 0, 1, 0.97F, 0.88F, 0);
        }
    }

    // ---------------------------------------------------------------- шейдеры
    private static boolean asked;
    private static MethodHandle inShadow, inUse;

    /** Iris сейчас рисует карту теней: свету в ней делать нечего. Без Iris — всегда нет. */
    static boolean shadow() {
        find();
        return ask(inShadow);
    }

    /** Включён ли шейдер-пак. */
    static boolean pack() {
        find();
        return ask(inUse);
    }

    private static void find() {
        if (asked) return;
        asked = true;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object it = api.getMethod("getInstance").invoke(null);
            MethodType yes = MethodType.methodType(boolean.class);
            inShadow = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", yes).bindTo(it);
            inUse = MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", yes).bindTo(it);
        } catch (ReflectiveOperationException | LinkageError x) {
            // Iris не стоит
        }
    }

    private static boolean ask(MethodHandle h) {
        try {
            return h != null && (boolean) h.invoke();
        } catch (Throwable x) {
            return false;
        }
    }

    private Glow() {}
}
