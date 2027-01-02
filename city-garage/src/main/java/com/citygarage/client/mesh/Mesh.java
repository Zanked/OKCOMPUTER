package com.citygarage.client.mesh;

import com.citygarage.CityGarage;
import com.citygarage.item.Paint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** Лоуполи-модель из meshes/*.bin: части с опорными точками, тень уже в рисунке, у каждой машины своя картинка в общем атласе. */
public final class Mesh {
    public static final int GLOW = 1, GLASS = 2, SMALL = 4, ACCENT = 8, STRIPE = 16, TINT = 32, PLATE = 64, INNER = 128, FULL_LIGHT = 0xF000F0;
    /** Крашеные грани нарисованы серым 232 — на столько цвет ярче множителя. */
    private static final float GREY = 255F / 232F;

    public static final class Part {
        public final float px, py, pz;
        public final int count;
        final float[] pos, normal, uv;
        final byte[] flags;
        final int[] color;
        /** Готовые цвета для каждой расцветки: красим один раз, а не каждый кадр. */
        private final int[][] painted = new int[16][];
        private final boolean colored;
        private final Skin skin;

        Part(DataInputStream in, float w, float h, Skin skin) throws IOException {
            this.skin = skin;
            px = in.readFloat();
            py = in.readFloat();
            pz = in.readFloat();
            count = in.readInt();
            pos = floats(in, count * 12);
            normal = floats(in, count * 3);
            byte[] shade = in.readNBytes(count * 4);
            flags = in.readNBytes(count);
            color = new int[count * 4];
            for (int q = 0; q < count; q++) {
                int rgb = in.readInt();
                for (int k = 0; k < 4; k++) {
                    int s = shade[q * 4 + k] & 255;
                    color[q * 4 + k] = 0xFF000000 | (rgb >> 16 & 255) * s / 255 << 16 | (rgb >> 8 & 255) * s / 255 << 8 | (rgb & 255) * s / 255;
                }
            }
            boolean any = false;
            for (byte f : flags) any |= (f & (TINT | STRIPE | ACCENT)) != 0;
            colored = any;
            uv = floats(in, count * 8);
            for (int i = 0; i < uv.length; i += 2) {
                uv[i] /= w;
                uv[i + 1] /= h;
            }
        }
    }

    private static int[] colors(Part p, int set) {
        if (!p.colored) return p.color;
        int[] a = p.painted[set];
        if (a != null) return a;
        a = p.color.clone();
        int[] c = p.skin.sets[set];
        for (int q = 0; q < p.count; q++) {
            int f = p.flags[q], t = (f & TINT) != 0 ? c[0] : (f & STRIPE) != 0 ? c[1] : (f & ACCENT) != 0 ? c[2] : -1;
            if (t >= 0) for (int k = 0; k < 4; k++) a[q * 4 + k] = paint(a[q * 4 + k], t);
        }
        return p.painted[set] = a;
    }

    private static final Map<String, Mesh> CACHE = new ConcurrentHashMap<>();
    private static final Matrix4f EYE = new Matrix4f();
    /** Рисуем в окне: глаза здесь нет, лишние грани отбросит видеокарта. */
    public static boolean flat;
    /** Сколько раз пересобирали атлас: по этому числу картинки понимают, что пора найти себя заново. */
    private static int stitched;

    /** Картинка машины и её набор красок. */
    private static final class Skin {
        final ResourceLocation id;
        final int[][] sets;
        private TextureAtlasSprite sprite;
        private int at = -1;

        Skin(String name) {
            id = CityGarage.id("block/" + name);
            sets = Paint.sets(name);
        }

        TextureAtlasSprite sprite() {
            if (at != stitched) {
                sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(id);
                at = stitched;
            }
            return sprite;
        }
    }

    private final Map<String, Part> parts = new LinkedHashMap<>();
    private final float sheetW, sheetH;

    private Mesh(DataInputStream in, Skin skin) throws IOException {
        if (in.readInt() != 0x4D534831) throw new IOException("not a MSH1 mesh");
        int n = in.readInt(), w = in.readInt(), h = in.readInt();
        sheetW = w;
        sheetH = h;
        for (int i = 0; i < n; i++) {
            String name = in.readUTF();
            parts.put(name, new Part(in, w, h, skin));
        }
    }

    public static Mesh get(String name) {
        return CACHE.computeIfAbsent(name, k -> {
            String path = "/assets/" + CityGarage.ID + "/meshes/" + k + ".bin";
            try (InputStream raw = Mesh.class.getResourceAsStream(path)) {
                if (raw == null) throw new IOException("missing " + path);
                return new Mesh(new DataInputStream(new BufferedInputStream(raw, 1 << 16)), new Skin(k.equals("far") ? "car" : k.replace("_far", "")));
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

    private static float[] floats(DataInputStream in, int n) throws IOException {
        float[] a = new float[n];
        ByteBuffer.wrap(in.readNBytes(n * 4)).asFloatBuffer().get(a);
        return a;
    }

    /** Атлас пересобран (сменили ресурспак) — спрайт берём заново. */
    public static void forget() { stitched++; }

    static int paint(int c, int tint) {
        float r = (c >> 16 & 255) * (tint >> 16 & 255) / 255F * GREY, g = (c >> 8 & 255) * (tint >> 8 & 255) / 255F * GREY, b = (c & 255) * (tint & 255) / 255F * GREY;
        return c & 0xFF000000 | (int) Math.min(255, r) << 16 | (int) Math.min(255, g) << 8 | (int) Math.min(255, b);
    }

    // ---------------------------------------------------------------- срез плоскостью (пока машина проезжает сквозь рамку)
    /** Видно то, где nx·x + ny·y + nz·z + nw ≥ 0; координаты — те же, в которых рисуется модель. */
    private static boolean cutting;
    private static float nx, ny, nz, nw;
    private static final float[] V = new float[20], W = new float[30];
    private static final int[] VC = new int[4], WC = new int[6];

    public static void cut(float x, float y, float z, float w) {
        cutting = true;
        nx = x;
        ny = y;
        nz = z;
        nw = w;
    }

    public static void whole() { cutting = false; }

    /** Точка (уже в координатах кадра) не срезана. */
    public static boolean seen(float x, float y, float z) { return !cutting || nx * x + ny * y + nz * z + nw >= 0; }

    /** Грань у плоскости: рисуется только видимая часть. V — четыре угла (место и картинка), VC — их цвета. */
    private static void clipped(VertexConsumer vc, int overlay, int light) {
        int n = 0;
        for (int k = 0; k < 4; k++) {
            int j = k + 1 & 3, a = k * 5, b = j * 5;
            float da = nx * V[a] + ny * V[a + 1] + nz * V[a + 2] + nw, db = nx * V[b] + ny * V[b + 1] + nz * V[b + 2] + nw;
            if (da >= 0) {
                System.arraycopy(V, a, W, n * 5, 5);
                WC[n++] = VC[k];
            }
            if (da >= 0 != db >= 0) {
                float t = da / (da - db);
                for (int i = 0; i < 5; i++) W[n * 5 + i] = V[a + i] + (V[b + i] - V[a + i]) * t;
                WC[n++] = VC[t < 0.5F ? k : j];
            }
        }
        for (int i = 1; i < n - 1; i += 2) {                                 // веером по два треугольника
            corner(vc, 0, overlay, light);
            corner(vc, i, overlay, light);
            corner(vc, i + 1, overlay, light);
            corner(vc, Math.min(i + 2, n - 1), overlay, light);
        }
    }

    private static void corner(VertexConsumer vc, int i, int overlay, int light) {
        int c = WC[i];
        i *= 5;
        vc.addVertex(W[i], W[i + 1], W[i + 2], c, W[i + 3], W[i + 4], overlay, light, 0F, 1F, 0F);
    }

    /** Белая точка картинки: ею рисуют шланг и другие одноцветные мелочи. */
    public float[] white() {
        Part p = parts.values().iterator().next();
        TextureAtlasSprite s = p.skin.sprite();
        return new float[]{s.getU(2.5F / sheetW), s.getV(2.5F / sheetH)};
    }

    /** Загрузить заранее, не задерживая кадр. */
    public static void warm(String... names) {
        java.util.concurrent.CompletableFuture.runAsync(() -> { for (String n : names) get(n); }, net.minecraft.Util.backgroundExecutor());
    }

    /**
     * Рисует часть. Грани, отвёрнутые от камеры, пропускаются сразу: видеокарта их всё равно отбросит.
     *
     * @param glass true — только стекло, false — остальное
     * @param small рисовать ли мелочь (издалека не видна)
     */
    public static void draw(Part p, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int set, boolean glass, boolean small) { draw(p, pose, vc, light, light, overlay, set, glass, small, true); }

    /**
     * @param inner свет в салоне
     * @param room рисовать ли салон (совсем издалека его не видно)
     */
    public static void draw(Part p, PoseStack.Pose pose, VertexConsumer vc, int light, int inner, int overlay, int set, boolean glass, boolean small, boolean room) {
        Matrix4f m = pose.pose();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        TextureAtlasSprite s = p.skin.sprite();
        float u0 = s.getU0(), du = s.getU1() - u0, v0 = s.getV0(), dv = s.getV1() - v0;
        float[] pos = p.pos, nor = p.normal, uv = p.uv;
        int[] color = colors(p, set);
        EYE.set(m).invertAffine();
        float ex = EYE.m30(), ey = EYE.m31(), ez = EYE.m32();
        boolean flat = Mesh.flat, mirror = !flat && m.determinant3x3() < 0;                            // зеркало: порядок углов обратный
        for (int q = 0; q < p.count; q++) {
            int f = p.flags[q];
            boolean plate = mirror && (f & PLATE) != 0;
            if ((f & GLASS) != 0 != glass || !small && (f & SMALL) != 0 || !room && (f & INNER) != 0) continue;
            int a = q * 12, b = q * 3;
            if (!flat && !glass && !plate && nor[b] * (ex - pos[a]) + nor[b + 1] * (ey - pos[a + 1]) + nor[b + 2] * (ez - pos[a + 2]) < -0.2F) continue;
            int li = (f & GLOW) != 0 ? FULL_LIGHT : (f & INNER) != 0 ? inner : light;
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + (mirror && !plate ? 3 - k : k), o = i * 3;
                float x = plate ? -pos[o] : pos[o], y = pos[o + 1], z = pos[o + 2];
                int c = color[i];
                if (cutting) {
                    int v = k * 5;
                    V[v] = m00 * x + m10 * y + m20 * z + m30;
                    V[v + 1] = m01 * x + m11 * y + m21 * z + m31;
                    V[v + 2] = m02 * x + m12 * y + m22 * z + m32;
                    V[v + 3] = u0 + uv[i * 2] * du;
                    V[v + 4] = v0 + uv[i * 2 + 1] * dv;
                    VC[k] = c;
                    continue;
                }
                vc.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32, c, u0 + uv[i * 2] * du, v0 + uv[i * 2 + 1] * dv, overlay, li, 0F, 1F, 0F);
            }
            if (cutting) clipped(vc, overlay, li);
        }
    }
}
