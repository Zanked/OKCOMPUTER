package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Готовые модели деталей: установка, тарелки, палочка. Грани разобраны один раз, а те, что повёрнуты от глаз, не отправляются вовсе:
 * видеокарта их всё равно выбросит, так что картинка та же, а работы вдвое меньше.
 */
final class Baked {
    private static final List<String> BAND = List.of("kit_cherry", "kit_mint", "kit_honey", "kit_hat", "kit_crash", "kit_ride", "kit_beater", "kit_china", "kit_splash", "kit_big_graphite", "kit_big_cherry", "kit_big_sky"),
        SMALL = List.of("stick", "mic", "spot_yoke", "spot_clamp", "spot_head", "spot_lens", "phone", "cone_speaker_cream", "cone_speaker_graphite", "cone_speaker_walnut", "cone_subwoofer_cream", "cone_subwoofer_graphite", "cone_speaker_small_cherry", "cone_speaker_small_mint", "cone_speaker_small_walnut"),
        ORCH = List.of("held_violin", "held_cello", "held_contrabass", "held_flute", "held_oboe", "held_clarinet", "held_bassoon", "held_sax", "held_trumpet", "held_horn", "held_trombone", "held_slide", "held_tuba", "chair", "big_grand_piano", "big_upright_piano", "big_harp", "big_timpani", "big_orchestra_drums"),
        ORCH_SMALL = List.of("held_opera_rose", "held_baton", "held_bow", "held_mallet");
    /** У кого есть упрощённая копия для дальних: имя — имя копии. */
    private static final Map<String, String> FAR = new HashMap<>();
    /** С какого расстояния рисуем копию, блоки (при обычном угле обзора). */
    static float reach = 16;

    static {
        for (List<String> l : List.of(BAND, ORCH)) for (String n : l) FAR.put(n, "far_" + n);
    }

    /** Все модели деталей; оркестр — только вместе с аддоном. */
    static List<String> parts() {
        List<String> l = new ArrayList<>(BAND);
        l.addAll(SMALL);
        if (com.soundgarden.Orchestra.here) {
            l.addAll(ORCH);
            l.addAll(ORCH_SMALL);
        }
        for (String n : List.copyOf(l)) if (FAR.containsKey(n)) l.add(FAR.get(n));
        return l;
    }

    /** Далеко — значит, хватит и упрощённой. В подзорную трубу «далеко» начинается дальше, а в окнах игры его нет. */
    private static String pick(String name, PoseStack pose) {
        String f = FAR.get(name);
        if (f == null) return name;
        Matrix4f p = RenderSystem.getProjectionMatrix(), m = pose.last().pose();
        boolean shadow = Glow.shadow();
        if (Math.abs(p.m23()) <= 0.5F && !shadow) return name;
        float r = reach * (shadow ? 1 : Math.max(1, p.m11() / 1.4281F));
        return m.m30() * m.m30() + m.m31() * m.m31() + m.m32() * m.m32() > r * r ? f : name;
    }

    static ModelResourceLocation id(String n) { return ModelResourceLocation.standalone(Soundgarden.id("item/" + n)); }

    // ---------------------------------------------------------------- разобранная модель
    /** Грань: четыре вершины по x y z u v, нормаль, плоскость (наружу) и собственный свет. */
    private static final int VERTEX = 5, SIZE = 4 * VERTEX + 3 + 4;

    private static final class Shape {
        final float[] d;
        final int[] glow;
        final int n;

        Shape(BakedModel m) {
            List<BakedQuad> l = new ArrayList<>();                         // в том же порядке, что и сама игра
            for (Direction f : Direction.values()) l.addAll(m.getQuads(null, f, RANDOM, ModelData.EMPTY, null));
            l.addAll(m.getQuads(null, null, RANDOM, ModelData.EMPTY, null));
            n = l.size();
            d = new float[n * SIZE];
            glow = new int[n * 4];
            for (int q = 0; q < n; q++) {
                int[] v = l.get(q).getVertices();
                int o = q * SIZE, step = v.length / 4;
                for (int i = 0; i < 4; i++) {
                    for (int k = 0; k < 3; k++) d[o + i * VERTEX + k] = Float.intBitsToFloat(v[i * step + k]);
                    for (int k = 0; k < 2; k++) d[o + i * VERTEX + 3 + k] = Float.intBitsToFloat(v[i * step + 4 + k]);
                    glow[q * 4 + i] = v[i * step + 6];
                }
                // наружу смотрит та сторона, которую видеокарта считает лицом: берём её из порядка вершин
                Vector3f a = at(o, 2).sub(at(o, 0)), b = at(o, 3).sub(at(o, 1)), out = a.cross(b);
                if (out.lengthSquared() > 0) out.normalize();
                int p = o + 4 * VERTEX, c = v[7];
                Vector3f shade = new Vector3f((byte) c / 127F, (byte) (c >> 8) / 127F, (byte) (c >> 16) / 127F);
                if (shade.lengthSquared() == 0) shade.set(l.get(q).getDirection().step());
                d[p] = shade.x;
                d[p + 1] = shade.y;
                d[p + 2] = shade.z;
                d[p + 3] = out.x;
                d[p + 4] = out.y;
                d[p + 5] = out.z;
                float far = -1e9F;                                         // у чуть кривой грани — по самой выступающей вершине
                for (int i = 0; i < 4; i++) far = Math.max(far, -out.dot(at(o, i)));
                d[p + 6] = far;
            }
        }

        private Vector3f at(int o, int i) { return new Vector3f(d[o + i * VERTEX], d[o + i * VERTEX + 1], d[o + i * VERTEX + 2]); }
    }

    private static final Map<String, Shape> SHAPES = new HashMap<>();
    private static final Map<BakedModel, Shape> ITEMS = new IdentityHashMap<>();
    private static final Matrix4f BACK = new Matrix4f();
    private static final Vector3f EYE = new Vector3f(), P = new Vector3f(), N = new Vector3f();
    /** Глаза при ходьбе покачиваются, а поза об этом не знает: грани почти с ребра на всякий случай рисуем, блоки. */
    private static final float SLACK = 0.25F;

    /** Ресурсы перезагрузились: модели новые. */
    static void clear() {
        SHAPES.clear();
        ITEMS.clear();
    }

    private static Shape shape(String name) {
        Shape s = SHAPES.get(name);
        if (s == null) SHAPES.put(name, s = new Shape(Minecraft.getInstance().getModelManager().getModel(id(name))));
        return s;
    }

    /** Глаза в начале координат только в самом мире: в окнах игры и в карте теней у шейдеров смотрят иначе. */
    private static boolean eyes() { return Math.abs(RenderSystem.getProjectionMatrix().m23()) > 0.5F && !Glow.shadow(); }

    private static void write(Shape s, PoseStack.Pose pose, VertexConsumer v, int light, int overlay, int color, boolean cull) {
        Matrix4f m = pose.pose();
        Matrix3f turn = pose.normal();
        float side = 1, slack = 0;
        if (cull) {
            float det = m.determinant3x3();
            if (Math.abs(det) < 1e-12F) cull = false;
            else {
                m.invertAffine(BACK).getTranslation(EYE);
                side = Math.signum(det);                                   // отражённую модель видно с изнанки
                slack = SLACK / (float) Math.cbrt(Math.abs(det));
            }
        }
        float[] d = s.d;
        int block = light & 0xFFFF, sky = light >>> 16;
        for (int q = 0, o = 0; q < s.n; q++, o += SIZE) {
            int p = o + 4 * VERTEX;
            if (cull && side * (d[p + 3] * EYE.x + d[p + 4] * EYE.y + d[p + 5] * EYE.z + d[p + 6]) < -slack) continue;
            N.set(d[p], d[p + 1], d[p + 2]).mul(turn);
            for (int i = 0; i < 4; i++) {
                int k = o + i * VERTEX, g = s.glow[q * 4 + i];
                P.set(d[k], d[k + 1], d[k + 2]).mulPosition(m);
                v.addVertex(P.x, P.y, P.z, color, d[k + 3], d[k + 4], overlay, Math.max(block, g & 0xFFFF) | Math.max(sky, g >>> 16) << 16, N.x, N.y, N.z);
            }
        }
    }

    // ---------------------------------------------------------------- рисовать
    /** Только для замеров: рисовать, как раньше, средствами самой игры. */
    static boolean old;

    static void draw(String name, PoseStack pose, MultiBufferSource buf, int light) {
        if (old) {
            Minecraft mc = Minecraft.getInstance();
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), null, mc.getModelManager().getModel(id(name)), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            return;
        }
        write(shape(pick(name, pose)), pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), light, OverlayTexture.NO_OVERLAY, -1, eyes());
    }

    /** Деталь, подкрашенная цветом. */
    static void draw(String name, PoseStack pose, MultiBufferSource buf, int light, float r, float g, float b) {
        int c = 0xFF000000 | byte_(r) << 16 | byte_(g) << 8 | byte_(b);
        write(shape(pick(name, pose)), pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), light, OverlayTexture.NO_OVERLAY, c, eyes());
    }

    private static int byte_(float f) { return Math.max(0, Math.min(255, (int) (f * 255))); }

    /** Предмет, как его рисует игра без рук и рамок; зачарованный отдаём ей самой — ради блеска. */
    static void item(ItemStack i, PoseStack pose, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (i.isEmpty()) return;
        BakedModel m = old || i.hasFoil() ? null : mc.getItemRenderer().getModel(i, mc.level, null, 0);
        if (m == null || m.isCustomRenderer()) {
            mc.getItemRenderer().renderStatic(i, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buf, mc.level, 0);
            return;
        }
        pose.pushPose();
        m = m.applyTransform(ItemDisplayContext.NONE, pose, false);
        pose.translate(-0.5F, -0.5F, -0.5F);
        write(ITEMS.computeIfAbsent(m, Shape::new), pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), light, OverlayTexture.NO_OVERLAY, -1, eyes());
        pose.popPose();
    }

    private static final net.minecraft.util.RandomSource RANDOM = net.minecraft.util.RandomSource.create();

    /** Повернуть оси: x, y, z — куда смотрят оси модели. */
    static void axes(PoseStack pose, Matrix3f m) { pose.mulPose(new Matrix4f().set(m)); }

    /** Палочка в кисти: начало — у ладони, y — вдоль руки. */
    static void stick(PoseStack pose, MultiBufferSource buf, int light, float bend) {
        pose.mulPose(Axis.XP.rotation(-bend));
        pose.scale(0.9F, 0.9F, 0.9F);
        pose.translate(0, -1.4F / 16, 0);
        draw("stick", pose, buf, light);
    }

    /** Микрофон в кисти: up — куда смотрит головка; начало — там, где его держат. */
    static void mic(PoseStack pose, MultiBufferSource buf, int light, Vector3f up, float scale) {
        Vector3f y = new Vector3f(up), x = new Vector3f(1, 0, 0);
        x.sub(new Vector3f(y).mul(x.dot(y))).normalize();
        axes(pose, new Matrix3f(x, y, new Vector3f(x).cross(y)));
        pose.scale(scale, scale, scale);
        pose.translate(0, -2.2F / 16, 0);
        draw("mic", pose, buf, light);
    }

    private Baked() {}
}
