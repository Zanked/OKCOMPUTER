package com.cash.client.mesh;

import com.cash.block.Shelf;
import com.cash.block.VendingBlockEntity.Offer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Настоящие товары на полках автомата вместе с ценниками. Считаются один раз, когда админ меняет витрину, и запекаются в мир
 * вместе с автоматом: на каждом кадре не рисуется ничего. Единица — 1/32 блока, середина низа автомата — начало, лицо — к +z.
 */
public final class Goods {
    /** Середины мест и высоты полок сверху вниз — как в модели (tools/machines/mon3.py). */
    public static final float[] COL = {-15.8F, -9.1F, -2.4F, 4.3F}, ROW = {46, 35, 24, 13};
    /** Середина товара: высота над полкой и глубина. */
    public static final float UP = 4.6F, Z = 5F;
    private static final float SIZE = 5.6F;
    private static final int MAX_QUADS = 2500;
    /** Краски предметов (зелья, кожаная броня): приходят от игры при загрузке. */
    public static ItemColors colors;

    /** Одна грань: 4 вершины по 8 чисел, как в BakedQuad. */
    record Face(int[] d, TextureAtlasSprite sprite) {}

    /** Товар на месте: его грани и ценник. special — предмет рисуется своим кодом (щит, сундук), в мир его не запечь. */
    public record Piece(List<Face> item, List<Face> tag, boolean special) {}

    private record Cache(TextureAtlasSprite tex, Piece[] at) {}

    public static float x(int slot) { return COL[slot % Shelf.COLS]; }
    public static float y(int slot) { return ROW[slot / Shelf.COLS]; }

    /** Грани всех 16 мест; null — место пустое. */
    public static Piece[] of(Shelf shelf, TextureAtlasSprite tex) {
        if (shelf.pieces instanceof Cache c && c.tex == tex) return c.at;
        synchronized (shelf) {
            if (shelf.pieces instanceof Cache c && c.tex == tex) return c.at;
            Piece[] at = new Piece[Shelf.SIZE];
            for (int i = 0; i < at.length; i++) {
                Offer o = shelf.at(i);
                if (o != null) at[i] = piece(o, x(i), y(i), i / Shelf.COLS == Shelf.ROWS - 1, tex);
            }
            shelf.pieces = new Cache(tex, at);
            return at;
        }
    }

    private static Piece piece(Offer o, float x, float y, boolean floor, TextureAtlasSprite tex) {
        List<Face> item = new ArrayList<>(), tag = new ArrayList<>();
        boolean special = false;
        try {
            special = !model(o.stack(), x, y + UP, item);
        } catch (Throwable t) {                                       // чужая модель не должна ронять мир: останется ценник
            item.clear();
            com.mojang.logging.LogUtils.getLogger().warn("Vending machine cannot show {}: {}", o.stack(), t.toString());
        }
        price(baked(tag, tex), o, x, y, floor, false);
        return new Piece(List.copyOf(item), List.copyOf(tag), special);
    }

    /** Ценник под товаром; если за раз продаётся несколько штук — уголок с их числом. */
    public static void price(Signs.Sink out, Offer o, float x, float y, boolean floor, boolean lit) {
        float y0 = floor ? y + 0.05F : y - 1.9F, z = (floor ? 9.6F : 8.8F) + (lit ? 0.12F : 0);
        Signs.fill(out, x - 3.1F, y0, x + 3.1F, y0 + 0.25F, z, 0xCEBE9C);
        Signs.fill(out, x - 3.1F, y0 + 0.25F, x + 3.1F, y0 + 2.05F, z, lit ? 0xFFDE80 : 0xFFFBEE);
        Signs.text(out, com.cash.item.MoneyItem.format(o.price()), x, y0 + 1.18F, z + 0.06F, 0.25F, 5.7F, 0x463C48);
        if (o.stack().getCount() > 1) {
            String n = "x" + o.stack().getCount();
            float w = Signs.width(n) * 0.2F + 0.6F, r = x + 3.1F, b = y0 + 2.35F;
            Signs.fill(out, r - w, b, r, b + 1.6F, z, 0x3C3A4C);
            Signs.text(out, n, r - w / 2, b + 0.8F, z + 0.06F, 0.2F, 5, 0xFFFBEE);
        }
    }

    private static Signs.Sink baked(List<Face> to, TextureAtlasSprite tex) {
        return (x0, y0, x1, y1, z, u0, v0, u1, v1, rgb) -> {
            int[] d = new int[32];
            for (int k = 0; k < 4; k++) {
                boolean right = k == 1 || k == 2, up = k > 1;
                put(d, k, right ? x1 : x0, up ? y1 : y0, z, 0xFF000000 | (rgb & 255) << 16 | rgb & 0xFF00 | rgb >> 16 & 255,
                        tex.getU((right ? u1 : u0) / CashMesh.texW()), tex.getV((up ? v1 : v0) / CashMesh.texH()));
            }
            to.add(new Face(d, tex));
        };
    }

    private static void put(int[] d, int k, float x, float y, float z, int abgr, float u, float v) {
        int o = k * 8;
        d[o] = Float.floatToRawIntBits(x);
        d[o + 1] = Float.floatToRawIntBits(y);
        d[o + 2] = Float.floatToRawIntBits(z);
        d[o + 3] = abgr;
        d[o + 4] = Float.floatToRawIntBits(u);
        d[o + 5] = Float.floatToRawIntBits(v);
        d[o + 6] = CashMesh.FULL_LIGHT;
    }

    /** Предмет таким, каким он виден в инвентаре. false — модель рисуется кодом или берёт не тот атлас. */
    private static boolean model(ItemStack stack, float cx, float cy, List<Face> out) {
        BakedModel m = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        PoseStack ps = new PoseStack();
        m = m.applyTransform(ItemDisplayContext.GUI, ps, false);
        if (m.isCustomRenderer()) return false;
        ps.translate(-0.5F, -0.5F, -0.5F);
        Matrix4f pose = ps.last().pose();
        boolean flat = !m.isGui3d();
        List<BakedQuad> all = new ArrayList<>();
        RandomSource rnd = RandomSource.create();
        for (BakedModel pass : m.getRenderPasses(stack, true)) {
            for (int s = 0; s <= 6; s++) {
                rnd.setSeed(42L);
                all.addAll(pass.getQuads(null, s == 6 ? null : Direction.values()[s], rnd, ModelData.EMPTY, null));
            }
        }
        if (flat) {                                                   // у плоских предметов хватает лица: толщину дадут две тени за ним
            List<BakedQuad> face = all.stream().filter(q -> q.getDirection() == Direction.SOUTH).toList();
            if (face.isEmpty()) flat = false;
            else all = face;
        }
        if (all.isEmpty() || all.size() > MAX_QUADS) return false;
        float[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        List<float[]> pos = new ArrayList<>(all.size());
        Vector3f t = new Vector3f();
        for (BakedQuad q : all) {
            if (!q.getSprite().atlasLocation().equals(TextureAtlas.LOCATION_BLOCKS)) return false;
            int[] v = q.getVertices();
            float[] p = new float[12];
            for (int k = 0; k < 4; k++) {
                pose.transformPosition(t.set(Float.intBitsToFloat(v[k * 8]), Float.intBitsToFloat(v[k * 8 + 1]), Float.intBitsToFloat(v[k * 8 + 2])));
                for (int a = 0; a < 3; a++) {
                    float c = t.get(a);
                    p[k * 3 + a] = c;
                    lo[a] = Math.min(lo[a], c);
                    hi[a] = Math.max(hi[a], c);
                }
            }
            pos.add(p);
        }
        float s = Math.min(6.2F, Math.min(SIZE / Math.max(0.01F, hi[0] - lo[0]), 6F / Math.max(0.01F, hi[1] - lo[1])));
        float sz = flat ? 0 : Math.min(s, 4.6F / Math.max(0.01F, hi[2] - lo[2]));
        float mx = (lo[0] + hi[0]) / 2, my = (lo[1] + hi[1]) / 2, mz = (lo[2] + hi[2]) / 2;
        for (int copy = flat ? 2 : 0; copy >= 0; copy--) {
            for (int i = 0; i < all.size(); i++) {
                BakedQuad q = all.get(i);
                float[] p = pos.get(i);
                int[] v = q.getVertices(), d = new int[32];
                int tint = q.isTinted() && colors != null ? colors.getColor(stack, q.getTintIndex()) : -1;
                float shade = copy > 0 ? 0.66F : flat ? 1F : shade(p);
                for (int k = 0; k < 4; k++) {
                    int c = v[k * 8 + 3];
                    int r = ch(c, 0, tint >> 16, shade), g = ch(c, 8, tint >> 8, shade), b = ch(c, 16, tint, shade);
                    put(d, k, cx + (p[k * 3] - mx) * s, cy + (p[k * 3 + 1] - my) * s, Z + (p[k * 3 + 2] - mz) * sz + (flat ? 0.4F - copy * 0.4F : 0),
                            0xFF000000 | b << 16 | g << 8 | r, Float.intBitsToFloat(v[k * 8 + 4]), Float.intBitsToFloat(v[k * 8 + 5]));
                }
                out.add(new Face(d, q.getSprite()));
            }
        }
        return true;
    }

    private static int ch(int abgr, int shift, int tint, float shade) {
        return Math.min(255, Math.round((abgr >> shift & 255) * (tint & 255) / 255F * shade));
    }

    /** Свет в витрине: сверху светлее, справа темнее, как у значков блоков. */
    private static float shade(float[] p) {
        float ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2], bx = p[6] - p[3], by = p[7] - p[4], bz = p[8] - p[5];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9F) return 0.8F;
        return Math.max(0.5F, Math.min(1F, 0.74F + 0.3F * ny / l - 0.16F * nx / l + 0.06F * nz / l));
    }

    /** Грани одной половины автомата, повёрнутые вместе с блоком. */
    static List<BakedQuad> baked(Shelf shelf, Matrix4f turn, TextureAtlasSprite tex, boolean upper) {
        List<BakedQuad> out = new ArrayList<>();
        Piece[] at = of(shelf, tex);
        Vector3f t = turn.transformDirection(new Vector3f(0, 0, 1));
        int n = (Math.round(t.x * 127) & 255) | (Math.round(t.y * 127) & 255) << 8 | (Math.round(t.z * 127) & 255) << 16;
        for (int i = upper ? 0 : Shelf.SIZE / 2; i < (upper ? Shelf.SIZE / 2 : Shelf.SIZE); i++) {
            if (at[i] == null) continue;
            for (List<Face> l : List.of(at[i].item, at[i].tag)) {
                for (Face f : l) {
                    int[] d = f.d.clone();
                    for (int o = 0; o < 32; o += 8) {
                        turn.transformPosition(t.set(Float.intBitsToFloat(d[o]) / 32F, Float.intBitsToFloat(d[o + 1]) / 32F, Float.intBitsToFloat(d[o + 2]) / 32F));
                        d[o] = Float.floatToRawIntBits(t.x + 0.5F);
                        d[o + 1] = Float.floatToRawIntBits(t.y - (upper ? 1F : 0F));
                        d[o + 2] = Float.floatToRawIntBits(t.z + 0.5F);
                        d[o + 7] = n;
                    }
                    out.add(new BakedQuad(d, -1, Direction.UP, f.sprite, false));
                }
            }
        }
        return out;
    }

    /** Товар прямо в кадр (выдвинут под мышкой); матрица — в единицах автомата. */
    public static void draw(Piece p, Matrix4f m, VertexConsumer vc) {
        Vector3f t = new Vector3f();
        for (Face f : p.item) {
            for (int o = 0; o < 32; o += 8) {
                m.transformPosition(t.set(Float.intBitsToFloat(f.d[o]), Float.intBitsToFloat(f.d[o + 1]), Float.intBitsToFloat(f.d[o + 2])));
                int c = f.d[o + 3];
                vc.addVertex(t.x, t.y, t.z, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255, Float.intBitsToFloat(f.d[o + 4]),
                        Float.intBitsToFloat(f.d[o + 5]), OverlayTexture.NO_OVERLAY, CashMesh.FULL_LIGHT, 0F, 1F, 0F);
            }
        }
    }

    /** Значки и прямоугольники прямо в кадр. */
    public static Signs.Sink live(Matrix4f m, VertexConsumer vc, TextureAtlasSprite tex) {
        Vector3f t = new Vector3f();
        return (x0, y0, x1, y1, z, u0, v0, u1, v1, rgb) -> {
            for (int k = 0; k < 4; k++) {
                boolean right = k == 1 || k == 2, up = k > 1;
                m.transformPosition(t.set(right ? x1 : x0, up ? y1 : y0, z));
                vc.addVertex(t.x, t.y, t.z, 0xFF000000 | rgb, tex.getU((right ? u1 : u0) / CashMesh.texW()), tex.getV((up ? v1 : v0) / CashMesh.texH()),
                        OverlayTexture.NO_OVERLAY, CashMesh.FULL_LIGHT, 0F, 1F, 0F);
            }
        };
    }

    private Goods() {}
}
