package com.gruppa.client;

import com.gruppa.block.GearBlockEntity;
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
 * и шейдеры его не перекрашивают: они берут его как молнию — светится сам, тени не отбрасывает.
 */
final class Glow {
    /** Свет складывается с тем, что под ним, и ничего собой не загораживает. */
    private static final class Shine extends RenderStateShard {
        static final RenderType TYPE = RenderType.create("gruppa_shine", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 17, false, false,
            RenderType.CompositeState.builder().setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private Shine() { super("", () -> {}, () -> {}); }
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
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (!GEAR.isEmpty() || !TORCHES.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            Vec3 cam = e.getCamera().getPosition();
            MultiBufferSource.BufferSource all = mc.renderBuffers().bufferSource();
            VertexConsumer v = all.getBuffer(Shine.TYPE);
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
            all.endBatch(Shine.TYPE);
        }
        clear();
    }

    private static void disc(VertexConsumer v, PoseStack.Pose p, float r, float a, int n) {
        for (int i = 0; i < n; i++) {
            double x = Math.PI * 2 * i / n, y = Math.PI * 2 * (i + 1) / n;
            v.addVertex(p, 0, 0, 0).setColor(1, 0.97F, 0.88F, Math.min(1, a));
            v.addVertex(p, 0, 0, 0).setColor(1, 0.97F, 0.88F, Math.min(1, a));
            v.addVertex(p, (float) Math.cos(y) * r, (float) Math.sin(y) * r, 0).setColor(1, 0.97F, 0.88F, 0);
            v.addVertex(p, (float) Math.cos(x) * r, (float) Math.sin(x) * r, 0).setColor(1, 0.97F, 0.88F, 0);
        }
    }

    // ---------------------------------------------------------------- шейдеры
    private static boolean asked;
    private static MethodHandle inShadow;

    /** Iris сейчас рисует карту теней: свету в ней делать нечего. Без Iris — всегда нет. */
    static boolean shadow() {
        if (!asked) {
            asked = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object it = api.getMethod("getInstance").invoke(null);
                inShadow = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).bindTo(it);
            } catch (ReflectiveOperationException | LinkageError x) {
                inShadow = null;
            }
        }
        try {
            return inShadow != null && (boolean) inShadow.invoke();
        } catch (Throwable x) {
            inShadow = null;
            return false;
        }
    }

    private Glow() {}
}
