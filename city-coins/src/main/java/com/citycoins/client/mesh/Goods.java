package com.citycoins.client.mesh;

import com.citycoins.block.Shelf;
import com.citycoins.block.VendingBlockEntity.Offer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColors;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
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
    private static final int MAX_QUADS = 4000;
    /** Краски предметов (зелья, кожаная броня): приходят от игры при загрузке. */
    public static ItemColors colors;

    /** Одна грань: 4 вершины по 8 чисел, как в BakedQuad. */
    record Face(int[] d, TextureAtlasSprite sprite, boolean glass) {}

    /**
     * Товар на месте: его грани и ценник. special — предмет рисуется своим кодом (щит, сундук), в мир его не запечь;
     * fresh — такой предмет ещё не пробовали снять в готовые грани (см. {@link #capture}).
     */
    public record Piece(List<Face> item, List<Face> tag, boolean special, boolean fresh) {}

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
            if (special) item.clear();
        } catch (Throwable t) {                                       // чужая модель не должна ронять мир: останется ценник
            item.clear();
            com.mojang.logging.LogUtils.getLogger().warn("Vending machine cannot show {}: {}", o.stack(), t.toString());
        }
        price(baked(tag, tex), o, x, y, floor, false);
        return new Piece(List.copyOf(item), List.copyOf(tag), special, special);
    }

    /** Есть ли предметы со своим кодом рисования, которые ещё не пробовали снять. */
    public static boolean waits(Shelf shelf, TextureAtlasSprite tex) {
        for (Piece p : of(shelf, tex)) if (p != null && p.fresh) return true;
        return false;
    }

    /**
     * Игрушки и техника рисуются своим кодом. Один раз (в тике, вне отрисовки мира) просим их нарисоваться в память и дальше
     * запекаем, как всё остальное. Кому нужны свои картинки (сундук, щит), остаются живыми. true — витрину надо пересобрать.
     */
    public static boolean capture(Shelf shelf, TextureAtlasSprite tex) {
        Piece[] at = of(shelf, tex).clone();
        boolean baked = false;
        for (int i = 0; i < at.length; i++) {
            Offer o = shelf.at(i);
            if (at[i] == null || !at[i].fresh || o == null) continue;
            List<Face> item = new ArrayList<>();
            boolean ok = false;
            try {
                ok = film(o.stack(), x(i), y(i) + UP, tex, item);
            } catch (Throwable t) {
                com.mojang.logging.LogUtils.getLogger().warn("Vending machine cannot bake {}: {}", o.stack(), t.toString());
            }
            at[i] = new Piece(ok ? List.copyOf(item) : List.of(), at[i].tag, !ok, false);
            baked |= ok;
        }
        synchronized (shelf) {
            shelf.pieces = new Cache(tex, at);
            shelf.lower = shelf.upper = null;
        }
        return baked;
    }

    /** Предмет со своим кодом рисования — в позе инвентаря, но без его приёмов (в инвентаре часть граней не рисуют). */
    public static boolean own(ItemStack stack, PoseStack ps, MultiBufferSource buffers) {
        BakedModel m = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0);
        m = m.applyTransform(ItemDisplayContext.GUI, ps, false);
        if (!m.isCustomRenderer()) return false;
        ps.translate(-0.5F, -0.5F, -0.5F);
        net.neoforged.neoforge.client.extensions.common.IClientItemExtensions.of(stack).getCustomRenderer()
                .renderByItem(stack, ItemDisplayContext.FIXED, ps, buffers, CashMesh.FULL_LIGHT, OverlayTexture.NO_OVERLAY);
        return true;
    }

    private static boolean film(ItemStack stack, float cx, float cy, TextureAtlasSprite tex, List<Face> out) {
        Film solid = new Film(false), glass = new Film(true);
        boolean[] strange = {false};
        MultiBufferSource buffers = type -> {
            if (type == Sheets.cutoutBlockSheet() || type == Sheets.solidBlockSheet()) return solid;
            if (type == Sheets.translucentCullBlockSheet() || type == Sheets.translucentItemSheet()) return glass;
            strange[0] = true;
            return new Film(false);
        };
        if (!own(stack, new PoseStack(), buffers) || strange[0]) return false;
        List<Raw> all = new ArrayList<>(solid.done());
        all.addAll(glass.done());
        if (all.isEmpty() || all.size() > MAX_QUADS) return false;
        fit(all, cx, cy, false, tex, out);
        return true;
    }

    /** Грань до установки на полку: 4 вершины x y z u v, готовые цвета (ABGR). */
    private record Raw(float[] p, int[] c, TextureAtlasSprite sprite, boolean glass) {}

    /** Записывает вершины вместо того, чтобы рисовать. */
    private static final class Film implements VertexConsumer {
        private final List<Raw> quads = new ArrayList<>();
        private final boolean glass;
        private float[] p = new float[20];
        private int[] c = new int[4];
        private int n = -1;

        Film(boolean glass) { this.glass = glass; }

        List<Raw> done() {
            if (n == 3) { quads.add(new Raw(p, c, null, glass)); n = -1; }
            return quads;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (++n == 4) {
                quads.add(new Raw(p, c, null, glass));
                p = new float[20];
                c = new int[4];
                n = 0;
            }
            p[n * 5] = x;
            p[n * 5 + 1] = y;
            p[n * 5 + 2] = z;
            c[n] = -1;
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { c[n] = a << 24 | b << 16 | g << 8 | r; return this; }
        @Override public VertexConsumer setUv(float u, float v) { p[n * 5 + 3] = u; p[n * 5 + 4] = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    /** Ценник под товаром; если за раз продаётся несколько штук — уголок с их числом. */
    public static void price(Signs.Sink out, Offer o, float x, float y, boolean floor, boolean lit) {
        float y0 = floor ? y + 0.05F : y - 1.9F, z = (floor ? 9.6F : 8.8F) + (lit ? 0.12F : 0);
        Signs.fill(out, x - 3.1F, y0, x + 3.1F, y0 + 0.25F, z, 0xCEBE9C);
        Signs.fill(out, x - 3.1F, y0 + 0.25F, x + 3.1F, y0 + 2.05F, z, lit ? 0xFFDE80 : 0xFFFBEE);
        Signs.text(out, com.citycoins.item.MoneyItem.format(o.price()), x, y0 + 1.18F, z + 0.06F, 0.25F, 5.7F, 0x463C48);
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
            to.add(new Face(d, tex, false));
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
            if (face.isEmpty() || !thin(all)) flat = false;
            else all = face;
        }
        if (all.isEmpty() || all.size() > MAX_QUADS) return false;
        List<Raw> raw = new ArrayList<>(all.size());
        Vector3f t = new Vector3f();
        for (BakedQuad q : all) {
            if (!q.getSprite().atlasLocation().equals(TextureAtlas.LOCATION_BLOCKS)) return false;
            int[] v = q.getVertices(), c = new int[4];
            float[] p = new float[20];
            for (int k = 0; k < 4; k++) {
                pose.transformPosition(t.set(Float.intBitsToFloat(v[k * 8]), Float.intBitsToFloat(v[k * 8 + 1]), Float.intBitsToFloat(v[k * 8 + 2])));
                p[k * 5] = t.x;
                p[k * 5 + 1] = t.y;
                p[k * 5 + 2] = t.z;
                p[k * 5 + 3] = Float.intBitsToFloat(v[k * 8 + 4]);
                p[k * 5 + 4] = Float.intBitsToFloat(v[k * 8 + 5]);
            }
            int tint = q.isTinted() && colors != null ? colors.getColor(stack, q.getTintIndex()) : -1;
            float shade = flat || !q.isShade() ? 1F : shade(p);       // у моделей с нарисованной тенью второй раз не затемняем
            for (int k = 0; k < 4; k++) {
                int o = v[k * 8 + 3];
                c[k] = 0xFF000000 | ch(o, 16, tint, shade) << 16 | ch(o, 8, tint >> 8, shade) << 8 | ch(o, 0, tint >> 16, shade);
            }
            raw.add(new Raw(p, c, q.getSprite(), false));
        }
        fit(raw, cx, cy, flat, null, out);
        return true;
    }

    /** Обычная «вырезанная из картинки» модель: вся толщиной в один пиксель. */
    private static boolean thin(List<BakedQuad> all) {
        float lo = 9, hi = -9;
        for (BakedQuad q : all) for (int k = 0; k < 4; k++) {
            float z = Float.intBitsToFloat(q.getVertices()[k * 8 + 2]);
            lo = Math.min(lo, z);
            hi = Math.max(hi, z);
        }
        return hi - lo < 0.08F;
    }

    /** Ставит предмет на его место: по размеру полки, глубину чуть сжимает, чтобы не вылез за пружину. */
    private static void fit(List<Raw> all, float cx, float cy, boolean flat, TextureAtlasSprite tex, List<Face> out) {
        float[] lo = {99, 99, 99}, hi = {-99, -99, -99};
        for (Raw q : all) for (int k = 0; k < 20; k++) {
            if (k % 5 > 2) continue;
            lo[k % 5] = Math.min(lo[k % 5], q.p[k]);
            hi[k % 5] = Math.max(hi[k % 5], q.p[k]);
        }
        float s = Math.min(6.2F, Math.min(SIZE / Math.max(0.01F, hi[0] - lo[0]), 6F / Math.max(0.01F, hi[1] - lo[1])));
        float sz = flat ? 0 : Math.min(s, 4.6F / Math.max(0.01F, hi[2] - lo[2]));
        float mx = (lo[0] + hi[0]) / 2, my = (lo[1] + hi[1]) / 2, mz = (lo[2] + hi[2]) / 2;
        for (int copy = flat ? 2 : 0; copy >= 0; copy--) {
            for (Raw q : all) {
                int[] d = new int[32];
                for (int k = 0; k < 4; k++) {
                    int c = q.c[k];
                    if (copy > 0) c = c & 0xFF000000 | Math.round((c >> 16 & 255) * 0.66F) << 16 | Math.round((c >> 8 & 255) * 0.66F) << 8 | Math.round((c & 255) * 0.66F);
                    put(d, k, cx + (q.p[k * 5] - mx) * s, cy + (q.p[k * 5 + 1] - my) * s, Z + (q.p[k * 5 + 2] - mz) * sz + (flat ? 0.4F - copy * 0.4F : 0), c, q.p[k * 5 + 3], q.p[k * 5 + 4]);
                }
                out.add(new Face(d, q.sprite == null ? tex : q.sprite, q.glass));
            }
        }
    }

    private static int ch(int abgr, int shift, int tint, float shade) {
        return Math.min(255, Math.round((abgr >> shift & 255) * (tint & 255) / 255F * shade));
    }

    /** Свет в витрине: сверху светлее, справа темнее, как у значков блоков. */
    private static float shade(float[] p) {
        float ax = p[5] - p[0], ay = p[6] - p[1], az = p[7] - p[2], bx = p[10] - p[5], by = p[11] - p[6], bz = p[12] - p[7];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9F) return 0.8F;
        return Math.max(0.5F, Math.min(1F, 0.74F + 0.3F * ny / l - 0.16F * nx / l + 0.06F * nz / l));
    }

    /** Грани одной половины автомата, повёрнутые вместе с блоком. */
    static List<BakedQuad> baked(Shelf shelf, Matrix4f turn, TextureAtlasSprite tex, boolean upper, boolean glass) {
        List<BakedQuad> out = new ArrayList<>();
        Piece[] at = of(shelf, tex);
        Vector3f t = turn.transformDirection(new Vector3f(0, 0, 1));
        int n = (Math.round(t.x * 127) & 255) | (Math.round(t.y * 127) & 255) << 8 | (Math.round(t.z * 127) & 255) << 16;
        for (int i = upper ? 0 : Shelf.SIZE / 2; i < (upper ? Shelf.SIZE / 2 : Shelf.SIZE); i++) {
            if (at[i] == null) continue;
            for (List<Face> l : List.of(at[i].item, at[i].tag)) {
                for (Face f : l) {
                    if (f.glass != glass) continue;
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

    /** Товар прямо в кадр (выдвинут под мышкой, падает, лежит в лотке); матрица — в единицах автомата. */
    public static void draw(Piece p, Matrix4f m, MultiBufferSource buffers) {
        draw(p, m, buffers.getBuffer(Sheets.cutoutBlockSheet()), false);
        for (Face f : p.item) if (f.glass) { draw(p, m, buffers.getBuffer(Sheets.translucentCullBlockSheet()), true); return; }
    }

    private static void draw(Piece p, Matrix4f m, VertexConsumer vc, boolean glass) {
        Vector3f t = new Vector3f();
        for (Face f : p.item) {
            if (f.glass != glass) continue;
            for (int o = 0; o < 32; o += 8) {
                m.transformPosition(t.set(Float.intBitsToFloat(f.d[o]), Float.intBitsToFloat(f.d[o + 1]), Float.intBitsToFloat(f.d[o + 2])));
                int c = f.d[o + 3];
                vc.addVertex(t.x, t.y, t.z, c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255, Float.intBitsToFloat(f.d[o + 4]),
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
