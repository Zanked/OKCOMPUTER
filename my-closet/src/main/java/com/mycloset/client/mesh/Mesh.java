package com.mycloset.client.mesh;

import com.mycloset.MyCloset;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Модель из meshes/*.bin: части с опорными точками. Весь мод — одна картинка block/cloth из общего атласа, поэтому всё рисуется одним заходом. */
public final class Mesh {
    public static final ResourceLocation TEXTURE = MyCloset.id("block/cloth");
    public static final int FULL_LIGHT = 0xF000F0;

    public static final class Part {
        public final float px, py, pz;
        public final int count;
        /** Габариты в блоках: низ, верх, полуширина, насколько выступает вперёд. */
        public final float low, high, side, front;
        final float[] pos, normal, uv;
        /** Яркость грани с нарисованным светом — для вещей и мебели в мире. */
        final int[] color;

        Part(DataInputStream in, float w, float h) throws IOException {
            px = in.readFloat();
            py = in.readFloat();
            pz = in.readFloat();
            count = in.readInt();
            pos = floats(in, count * 12);
            float lo = 9, hi = -9, si = 0, fr = 0;
            for (int i = 0; i < pos.length; i += 3) {
                lo = Math.min(lo, pos[i + 1]);
                hi = Math.max(hi, pos[i + 1]);
                si = Math.max(si, Math.abs(pos[i]));
                fr = Math.max(fr, Math.abs(pos[i + 2]));
            }
            low = lo;
            high = hi;
            side = si;
            front = fr;
            normal = floats(in, count * 3);
            byte[] shade = in.readNBytes(count * 4);
            in.skipNBytes(count * 5L);                                       // признаки и краска здесь не нужны
            color = new int[count];
            for (int q = 0; q < count; q++) color[q] = 0xFF000000 | (shade[q * 4] & 255) * 0x10101;
            uv = floats(in, count * 8);
            for (int i = 0; i < uv.length; i += 2) {
                uv[i] /= w;
                uv[i + 1] /= h;
            }
        }
    }

    private static final Map<String, Mesh> CACHE = new ConcurrentHashMap<>();
    private static final Vector3f N = new Vector3f();
    private static TextureAtlasSprite sprite;
    private final Map<String, Part> parts = new LinkedHashMap<>();

    private Mesh(DataInputStream in) throws IOException {
        if (in.readInt() != 0x4D534831) throw new IOException("not a MSH1 mesh");
        int n = in.readInt(), w = in.readInt(), h = in.readInt();
        for (int i = 0; i < n; i++) {
            String name = in.readUTF();
            parts.put(name, new Part(in, w, h));
        }
    }

    public static Mesh get(String name) {
        return CACHE.computeIfAbsent(name, k -> {
            String path = "/assets/" + MyCloset.ID + "/meshes/" + k + ".bin";
            try (InputStream raw = Mesh.class.getResourceAsStream(path)) {
                if (raw == null) throw new IOException("missing " + path);
                return new Mesh(new DataInputStream(new BufferedInputStream(raw, 1 << 16)));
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

    public boolean has(String name) { return parts.containsKey(name); }

    private static float[] floats(DataInputStream in, int n) throws IOException {
        float[] a = new float[n];
        ByteBuffer.wrap(in.readNBytes(n * 4)).asFloatBuffer().get(a);
        return a;
    }

    public static TextureAtlasSprite sprite() {
        if (sprite == null) sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(TEXTURE);
        return sprite;
    }

    /** Атлас пересобран — спрайт берём заново. */
    public static void forget() { sprite = null; }

    /** В мире: свет уже нарисован, игре остаётся только яркость места. */
    public static void draw(Part p, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay) { draw(p, pose, vc, light, overlay, false); }

    /** @param lit true — на игроке: грани затеняет сама игра, как и его кожу */
    public static void draw(Part p, PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, boolean lit) {
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        TextureAtlasSprite s = sprite();
        float u0 = s.getU0(), du = s.getU1() - u0, v0 = s.getV0(), dv = s.getV1() - v0;
        float[] pos = p.pos, nor = p.normal, uv = p.uv;
        for (int q = 0; q < p.count; q++) {
            int c = p.color[q];
            N.set(0, 1, 0);
            if (lit) {
                nm.transform(N.set(nor[q * 3], nor[q * 3 + 1], nor[q * 3 + 2])).normalize();
                c = -1;
            }
            for (int i = q * 4; i < q * 4 + 4; i++) {
                float x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
                vc.addVertex(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32, c, u0 + uv[i * 2] * du, v0 + uv[i * 2 + 1] * dv, overlay, light, N.x, N.y, N.z);
            }
        }
    }
}
