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
 * Лоуполи-модель автомата из файла meshes/*.bin: части с опорными точками, запечённая тень в вершинах, четыре расцветки.
 * Все автоматы рисуются одной текстурой (block/arcade) из общего атласа блоков, поэтому попадают в один вызов отрисовки.
 */
public final class ArcMesh {
    /** Сетка нарисована для текстуры такого размера. */
    public static final float TEX_W = 512f, TEX_H = 256f;
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "block/arcade");
    public static final int GLOW = 1, GLASS = 2, SMALL = 4, FULL_LIGHT = 0xF000F0;

    /** Часть модели; координаты в блоках относительно опорной точки (px, py, pz). */
    public static final class Part {
        public final float px, py, pz;
        public final int count;
        public final float[] pos, normal;
        public final byte[] flags;
        /** [расцветка][вершина] — цвет вместе с тенью, 0xAARRGGBB. */
        public final int[][] color;
        public final float[][] uv;

        Part(DataInputStream in, int variants) throws IOException {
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
                    int rgb = in.readInt();
                    for (int k = 0; k < 4; k++) {
                        int s = shade[q * 4 + k] & 255;
                        int r = (rgb >> 16 & 255) * s / 255, g = (rgb >> 8 & 255) * s / 255, b = (rgb & 255) * s / 255;
                        color[v][q * 4 + k] = 0xFF000000 | r << 16 | g << 8 | b;
                    }
                }
                uv[v] = floats(in, count * 8);
                for (int i = 0; i < uv[v].length; i += 2) {
                    uv[v][i] /= TEX_W;
                    uv[v][i + 1] /= TEX_H;
                }
            }
        }
    }

    private static final Map<String, ArcMesh> CACHE = new ConcurrentHashMap<>();
    private static TextureAtlasSprite sprite;
    private static final Matrix4f EYE = new Matrix4f();
    /** С шейдерами те же вершины идут и в тень от солнца — там нужны все грани. */
    private static final boolean CULL = !net.neoforged.fml.ModList.get().isLoaded("iris") && !net.neoforged.fml.ModList.get().isLoaded("oculus");

    private final Map<String, Part> parts = new LinkedHashMap<>();
    public final int variants;

    private ArcMesh(DataInputStream in) throws IOException {
        if (in.readInt() != 0x41524331) throw new IOException("not an ARC1 mesh");
        variants = in.readInt();
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            String name = in.readUTF();
            parts.put(name, new Part(in, variants));
        }
    }

    public static ArcMesh get(String name) {
        return CACHE.computeIfAbsent(name, k -> {
            String path = "/assets/" + DanceArcadeMod.MODID + "/meshes/" + k + ".bin";
            try (InputStream raw = ArcMesh.class.getResourceAsStream(path)) {
                if (raw == null) throw new IOException("missing " + path);
                return new ArcMesh(new DataInputStream(new BufferedInputStream(raw, 1 << 16)));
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
        java.nio.ByteBuffer.wrap(in.readNBytes(n * 4)).asFloatBuffer().get(a);
        return a;
    }

    /** Атлас пересобран (сменили ресурспак) — спрайт берём заново. */
    public static void forgetSprite() {
        sprite = null;
    }

    static TextureAtlasSprite sprite() {
        if (sprite == null) sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(TEXTURE);
        return sprite;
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

    /** Для предмета: «вверх» поворачивается вместе с ним, иначе в инвентаре он был бы тёмным. */
    public static void drawItem(Part p, int variant, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay) {
        org.joml.Vector3f up = pose.normal().transform(new org.joml.Vector3f(0f, 1f, 0f)).normalize();
        draw(p, variant, pose, vc, light, overlay, 0xFFFFFF, false, true, false, up.x, up.y, up.z);
    }

    private static void draw(Part p, int variant, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int tint, boolean glass, boolean all, boolean cull, float nx, float ny, float nz) {
        Matrix4f m = pose.pose();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        TextureAtlasSprite s = sprite();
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
                if (tinted) c = 0xFF000000 | (c >> 16 & 255) * tr / 255 << 16 | (c >> 8 & 255) * tg / 255 << 8 | (c & 255) * tb / 255;
                vc.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                        c, u0 + uv[i * 2] * du, v0 + uv[i * 2 + 1] * dv, overlay, li, nx, ny, nz);
            }
        }
    }
}
