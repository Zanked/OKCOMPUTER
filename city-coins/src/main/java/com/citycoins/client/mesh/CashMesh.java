package com.citycoins.client.mesh;

import com.citycoins.CityCoins;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * Лоуполи-модель из файла meshes/*.bin: немного граней, а мелочи и тени нарисованы на них (32 или 64 точки на блок), у каждой
 * расцветки свои картинки. Все модели мода рисуются одной текстурой (block/machines) из общего атласа блоков.
 */
public final class CashMesh {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(CityCoins.MODID, "block/machines");
    /** Светится; стекло; грань верхнего блока; экран со своей текстурой; нарисованный товар в автомате. */
    public static final int GLOW = 1, GLASS = 2, UPPER = 8, SCREEN = 16, GOODS = 32, FULL_LIGHT = 0xF000F0;

    public final int variants, count;
    private final int width, height;
    /** Координаты в блоках: середина низа модели — начало, лицо — к +z. */
    final float[] pos, normal;
    final byte[] flags;
    /** [расцветка][вершина]: цвет вместе с тенью, 0xAARRGGBB; uv в долях текстуры. */
    final int[][] color;
    final float[][] uv;

    private static final Map<String, CashMesh> CACHE = new ConcurrentHashMap<>();

    private CashMesh(DataInputStream in) throws IOException {
        if (in.readInt() != 0x43415332) throw new IOException("not a CAS2 mesh");
        variants = in.readInt();
        count = in.readInt();
        width = in.readInt();
        height = in.readInt();
        float texW = width, texH = height;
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
            for (int q = 0; q < count; q++) {
                if ((flags[q] & SCREEN) != 0) continue;                       // у экрана координаты уже в долях своей картинки
                for (int i = q * 8; i < q * 8 + 8; i += 2) {
                    uv[v][i] /= texW;
                    uv[v][i + 1] /= texH;
                }
            }
        }
    }

    public static CashMesh get(String name) {
        return CACHE.computeIfAbsent(name, k -> {
            String path = "/assets/" + CityCoins.MODID + "/meshes/" + k + ".bin";
            try (InputStream raw = CashMesh.class.getResourceAsStream(path)) {
                if (raw == null) throw new IOException("missing " + path);
                return new CashMesh(new DataInputStream(new BufferedInputStream(raw, 1 << 16)));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    /** Размер общей текстуры и начало её последней полосы — со знаками. */
    static float texW() { return get("vending").width; }
    static float texH() { return get("vending").height; }
    static int stripY() { return get("vending").height - 16; }

    private static float[] floats(DataInputStream in, int n) throws IOException {
        float[] a = new float[n];
        ByteBuffer.wrap(in.readNBytes(n * 4)).asFloatBuffer().get(a);
        return a;
    }

    /** Рисует модель как есть; тень уже в цвете вершин, поэтому нормаль у всех граней одна — вверх. */
    public void draw(PoseStack.Pose pose, VertexConsumer vc, TextureAtlasSprite s, int light, int overlay) {
        Matrix4f m = pose.pose();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        float u0 = s.getU0(), du = s.getU1() - u0, v0 = s.getV0(), dv = s.getV1() - v0;
        int[] col = color[0];
        float[] t = uv[0];
        for (int i = 0; i < count * 4; i++) {
            float x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
            vc.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                    col[i], u0 + t[i * 2] * du, v0 + t[i * 2 + 1] * dv, overlay, (flags[i / 4] & GLOW) != 0 ? FULL_LIGHT : light, 0F, 1F, 0F);
        }
    }
}
