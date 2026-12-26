package com.zanked.dancearcade.client.arc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zanked.dancearcade.DanceArcadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Лоуполи-модель автомата из файла meshes/*.bin: части с опорными точками, запечённая тень, расцветки.
 * Картинки лежат в общем атласе блоков, поэтому попадают в один вызов отрисовки.
 */
public final class ArcMesh {
    /** Картинка сетки в общем атласе блоков и размер, под который она нарисована. */
    public static final class Tex {
        public final ResourceLocation id;
        final float w, h;
        private TextureAtlasSprite sprite;

        Tex(String name, float w, float h) {
            id = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, name);
            this.w = w;
            this.h = h;
        }

        TextureAtlasSprite sprite() {
            if (sprite == null) sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(id);
            return sprite;
        }
    }

    private static final Tex ARCADE = new Tex("block/arcade", 512f, 256f), TOYS = new Tex("block/toys", 1024f, 1600f), MACHINES = new Tex("block/machines", 2048f, 1232f);
    /** Эти модели рисуются общей картинкой автоматов, следующие — общей картинкой игрушек; у билетов своя. */
    private static final java.util.Set<String> PAINTED = java.util.Set.of("claw", "hockey", "mole", "ducks", "catslap", "capy", "hammer", "boxing", "cotton", "vata", "tag", "dance", "shop"),
            WITH_TOYS = java.util.Set.of("toys", "plush", "dino");
    public static final int GLOW = 1, GLASS = 2, SMALL = 4, FULL_LIGHT = 0xF000F0;

    /** Часть модели; координаты в блоках относительно опорной точки (px, py, pz). */
    public static final class Part {
        public final Tex tex;
        public final float px, py, pz;
        public final int count;
        public final float[] pos, normal;
        public final byte[] flags;
        /** [расцветка][вершина] — цвет вместе с тенью, 0xAARRGGBB. */
        public final int[][] color;
        public final float[][] uv;

        Part(DataInputStream in, int variants, Tex tex) throws IOException {
            this.tex = tex;
            px = in.readFloat();
            py = in.readFloat();
            pz = in.readFloat();
            count = in.readInt();
            pos = floats(in, count * 12);
            normal = floats(in, count * 3);
            byte[] shade = in.readNBytes(count * 4);
            flags = in.readNBytes(count);
            color = new int[variants][count * 4];
            uv = new float[variants][];
            for (int v = 0; v < variants; v++) {
                for (int q = 0; q < count; q++) {
                    int rgb = in.readInt(), al = rgb >>> 24 == 0 ? 0xFF000000 : rgb & 0xFF000000;   // прозрачность бывает только у желе
                    for (int k = 0; k < 4; k++) {
                        int s = shade[q * 4 + k] & 255;
                        int r = (rgb >> 16 & 255) * s / 255, g = (rgb >> 8 & 255) * s / 255, b = (rgb & 255) * s / 255;
                        color[v][q * 4 + k] = al | r << 16 | g << 8 | b;
                    }
                }
                uv[v] = floats(in, count * 8);
                for (int i = 0; i < uv[v].length; i += 2) {
                    uv[v][i] /= tex.w;
                    uv[v][i + 1] /= tex.h;
                }
            }
        }
    }

    private static final Map<String, ArcMesh> CACHE = new ConcurrentHashMap<>();
    private static final Matrix4f EYE = new Matrix4f();
    /** С шейдерами те же вершины идут и в тень от солнца — там нужны все грани. */
    public static final boolean CULL = !net.neoforged.fml.ModList.get().isLoaded("iris") && !net.neoforged.fml.ModList.get().isLoaded("oculus");

    private final Map<String, Part> parts = new LinkedHashMap<>();
    public final int variants;

    private ArcMesh(DataInputStream in, Tex tex) throws IOException {
        if (in.readInt() != 0x41524331) throw new IOException("not an ARC1 mesh");
        variants = in.readInt();
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            String name = in.readUTF();
            parts.put(name, new Part(in, variants, tex));
        }
    }

    public static ArcMesh get(String name) {
        return CACHE.computeIfAbsent(name, k -> {
            String path = "/assets/" + DanceArcadeMod.MODID + "/meshes/" + k + ".bin";
            try (InputStream raw = ArcMesh.class.getResourceAsStream(path)) {
                if (raw == null) throw new IOException("missing " + path);
                return new ArcMesh(new DataInputStream(new BufferedInputStream(raw, 1 << 16)), WITH_TOYS.contains(k) ? TOYS : PAINTED.contains(k) ? MACHINES : ARCADE);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    public Part part(String name) {
        Part p = parts.get(name);
        if (p == null) throw new IllegalArgumentException("no part " + name);
        return p;
    }

    /** Есть ли у модели такая часть. */
    public boolean has(String name) { return parts.containsKey(name); }

    private static float[] floats(DataInputStream in, int n) throws IOException {
        float[] a = new float[n];
        java.nio.ByteBuffer.wrap(in.readNBytes(n * 4)).asFloatBuffer().get(a);
        return a;
    }

    /** Атлас пересобран (сменили ресурспак) — спрайт берём заново. */
    public static void forgetSprite() {
        ARCADE.sprite = null;
        TOYS.sprite = null;
        MACHINES.sprite = null;
    }

    /**
     * Рисует часть. Тень уже в цвете вершин, поэтому нормаль у всех одна — вверх: игра не затеняет второй раз,
     * и подвижные части выглядят так же, как корпус, запечённый в чанк.
     *
     * @param tint  множитель цвета 0xRRGGBB
     * @param glass true — рисовать только стекло, false — только остальное
     * @param all   false — пропускать мелочь (для вида издалека)
     */
    public static void draw(Part p, int variant, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int tint, boolean glass, boolean all) {
        draw(p, variant, pose, vc, light, overlay, tint, glass, all, false, 0f, 1f, 0f);
    }

    /** Как draw, но без граней, отвёрнутых от камеры: видеокарта их всё равно отбросит, а так о них не надо и считать. */
    public static void drawFacing(Part p, int variant, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int tint, boolean all) {
        draw(p, variant, pose, vc, light, overlay, tint, false, all, CULL, 0f, 1f, 0f);
    }

    /** Какие грани предмета можно не считать: никакие, отвёрнутые от глаза (в руке), то же в мире, отвёрнутые от экрана (инвентарь). */
    public enum Cull { NONE, EYE, WORLD, FLAT }

    private static final org.joml.Vector3f EYE_AT = new org.joml.Vector3f();
    private static float[] bent = new float[0], dim = new float[0];

    /**
     * Рисует часть игрушки. Тень уже в вершинах, поэтому нормаль у всех частей общая: иначе наклонённая крышка была бы темнее банки.
     *
     * @param up    нормаль, одна на всю игрушку
     * @param press вмятина от пальца или null; грани при этом гнутся вместе, поэтому щелей не бывает
     */
    public static void drawToy(Part p, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int tint, org.joml.Vector3f up, Cull cull, @org.jetbrains.annotations.Nullable Press press) {
        float nx = up.x, ny = up.y, nz = up.z;
        float[] pos = p.pos, nor = p.normal, uv = p.uv[0];
        boolean soft = press != null && press.force > 0.001f;
        if (soft) {
            press.bend(p);
            pos = bent;
            cull = Cull.NONE;
        }
        if (p.count < 5) cull = Cull.NONE;                                    // у крошечной части дольше искать глаз, чем нарисовать всё
        Matrix4f m = pose.pose();
        if (cull == Cull.EYE || cull == Cull.WORLD) EYE.set(m).invertAffine().transformPosition(EYE_AT.set(0f, 0f, 0f));
        else if (cull == Cull.FLAT) EYE.set(m).invertAffine().transformDirection(EYE_AT.set(0f, 0f, 1f)).normalize();
        float ex = EYE_AT.x, ey = EYE_AT.y, ez = EYE_AT.z;
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        TextureAtlasSprite s = p.tex.sprite();
        float u0 = s.getU0(), du = s.getU1() - u0, v0 = s.getV0(), dv = s.getV1() - v0;
        int[] col = p.color[0];
        boolean tinted = tint != 0xFFFFFF;
        float slack = cull == Cull.WORLD ? -0.3f : -0.02f;
        int tr = tint >> 16 & 255, tg = tint >> 8 & 255, tb = tint & 255;
        for (int q = 0; q < p.count; q++) {
            int a = q * 12, b = q * 3;
            // небольшой запас — на чуть изогнутые четырёхугольники, а в мире ещё и на покачивание камеры
            if (cull == Cull.EYE || cull == Cull.WORLD) {
                if (nor[b] * (ex - pos[a]) + nor[b + 1] * (ey - pos[a + 1]) + nor[b + 2] * (ez - pos[a + 2]) < slack) continue;
            } else if (cull == Cull.FLAT && nor[b] * ex + nor[b + 1] * ey + nor[b + 2] * ez < -0.1f) continue;
            int li = (p.flags[q] & GLOW) != 0 ? FULL_LIGHT : light;
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, o = i * 3;
                float x = pos[o], y = pos[o + 1], z = pos[o + 2];
                int c = col[i];
                if (soft) {
                    float d = dim[i];
                    c = c & 0xFF000000 | (int) ((c >> 16 & 255) * d) << 16 | (int) ((c >> 8 & 255) * d) << 8 | (int) ((c & 255) * d);
                }
                if (tinted) c = c & 0xFF000000 | (c >> 16 & 255) * tr / 255 << 16 | (c >> 8 & 255) * tg / 255 << 8 | (c & 255) * tb / 255;
                vc.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                        c, u0 + uv[i * 2] * du, v0 + uv[i * 2 + 1] * dv, overlay, li, nx, ny, nz);
            }
        }
    }

    /**
     * Мягкая вмятина: палец давит сверху (или спереди) в точку, материал проседает, а бока чуть раздаются.
     * Высота внутри вмятины только сжимается, порядок точек не меняется — модель не выворачивается.
     */
    public static final class Press {
        final boolean front;
        final float cx, cw, lo, hi, depth, bend, rx, rw;
        float force;

        /** Всё в блоках: середина вмятины, дно и верх игрушки, глубина, прогиб целиком, ширина вмятины. */
        public Press(boolean front, float cx, float cw, float lo, float hi, float depth, float bend, float rx, float rw) {
            this.front = front;
            this.cx = cx;
            this.cw = cw;
            this.lo = lo;
            this.hi = hi;
            this.depth = depth;
            this.bend = bend;
            this.rx = rx;
            this.rw = rw;
        }

        public Press with(float force) {
            this.force = force;
            return this;
        }

        void bend(Part p) {
            int n = p.count * 4;
            if (bent.length < n * 3) {
                bent = new float[n * 3];
                dim = new float[n];
            }
            int h = front ? 2 : 1, w = front ? 1 : 2;
            for (int i = 0; i < n; i++) {
                int o = i * 3;
                float x = p.pos[o] - cx, d = p.pos[o + w] - cw, y = p.pos[o + h];
                float g = force * (float) Math.exp(-(x * x) / (rx * rx) - d * d / (rw * rw));
                float t = Math.min(1f, Math.max(0f, (y - lo) / (hi - lo))), side = g * 0.5f * t * (1f - t);
                bent[o] = p.pos[o] + x * side;
                bent[o + w] = p.pos[o + w] + d * side;
                bent[o + h] = y - g * (depth * t + bend);
                dim[i] = 1f - 0.2f * g * t;
            }
        }
    }

    private static void draw(Part p, int variant, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int tint, boolean glass, boolean all, boolean cull, float nx, float ny, float nz) {
        Matrix4f m = pose.pose();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        TextureAtlasSprite s = p.tex.sprite();
        float u0 = s.getU0(), du = s.getU1() - u0, v0 = s.getV0(), dv = s.getV1() - v0;
        int va = Math.floorMod(variant, p.color.length);
        int[] col = p.color[va];
        float[] uv = p.uv[va], pos = p.pos;
        boolean tinted = tint != 0xFFFFFF;
        int tr = tint >> 16 & 255, tg = tint >> 8 & 255, tb = tint & 255;
        // камера стоит в начале координат; переводим её в координаты части
        float cx = 0f, cy = 0f, cz = 0f;
        float[] nor = p.normal;
        if (cull) {
            EYE.set(m).invertAffine();
            cx = EYE.m30();
            cy = EYE.m31();
            cz = EYE.m32();
        }
        for (int q = 0; q < p.count; q++) {
            int f = p.flags[q];
            if ((f & GLASS) != 0 != glass || !all && (f & SMALL) != 0) continue;
            if (cull) {
                int a = q * 12, b = q * 3;
                // запас — на покачивание камеры при ходьбе и чуть изогнутые четырёхугольники
                if (nor[b] * (cx - pos[a]) + nor[b + 1] * (cy - pos[a + 1]) + nor[b + 2] * (cz - pos[a + 2]) < -0.15f) continue;
            }
            int li = (f & GLOW) != 0 ? FULL_LIGHT : light;
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, a = i * 3;
                float x = pos[a], y = pos[a + 1], z = pos[a + 2];
                int c = col[i];
                if (tinted) c = c & 0xFF000000 | (c >> 16 & 255) * tr / 255 << 16 | (c >> 8 & 255) * tg / 255 << 8 | (c & 255) * tb / 255;
                vc.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                        c, u0 + uv[i * 2] * du, v0 + uv[i * 2 + 1] * dv, overlay, li, nx, ny, nz);
            }
        }
    }
}
