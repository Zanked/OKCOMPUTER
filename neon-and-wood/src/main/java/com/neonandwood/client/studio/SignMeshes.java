package com.neonandwood.client.studio;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.neonandwood.NeonAndWood;
import com.neonandwood.studio.Canvas;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.Mesher;
import com.neonandwood.studio.Painter;
import com.neonandwood.studio.SignIcons;
import com.neonandwood.studio.Sprite;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.joml.Vector3f;

/**
 * Готовые грани вывесок. Одинаковые вывески делят одну сетку; считается она один раз, потом участки мира просто
 * берут список. Вызывается из потоков сборки участков, поэтому всё потокобезопасно.
 */
public final class SignMeshes {
    /** Лист значков — 256 px. */
    static final int SHEET = 256;
    private static final float P = 1F / Canvas.PX;

    private record Key(Design design, boolean lit) {}

    /** Сетка вывески: грани по клеткам и готовые списки для каждой стороны света. */
    static final class Mesh {
        final int w, h;
        final List<List<Mesher.Quad>> cells;
        private final AtomicReferenceArray<List<BakedQuad>> baked;
        private volatile List<BakedQuad> item;

        Mesh(Design d, boolean lit) {
            w = d.w();
            h = d.h();
            cells = new ArrayList<>(w * h);
            for (int i = 0; i < w * h; i++) cells.add(new ArrayList<>());
            for (Mesher.Quad q : Mesher.mesh(Painter.paint(d, lit))) cells.get(q.by() * w + q.bx()).add(q);
            baked = new AtomicReferenceArray<>(w * h * 4);
        }

        List<BakedQuad> block(int cx, int cy, Direction facing) {
            if (cx < 0 || cy < 0 || cx >= w || cy >= h) return List.of();
            int slot = (cy * w + cx) * 4 + facing.get2DDataValue();
            List<BakedQuad> l = baked.get(slot);
            if (l == null) {
                l = new ArrayList<>(cells.get(cy * w + cx).size());
                for (Mesher.Quad q : cells.get(cy * w + cx)) l.add(bake(q, facing, 0, 0, 1, false));
                baked.set(slot, l = List.copyOf(l));
            }
            return l;
        }

        /** Вся вывеска, вписанная в предмет: только лицо, боковин не видно. */
        List<BakedQuad> item() {
            List<BakedQuad> l = item;
            if (l == null) {
                l = new ArrayList<>();
                float s = 1F / Math.max(w, h), ox = (1 - w * s) / 2, oy = (1 - h * s) / 2;
                for (List<Mesher.Quad> c : cells) for (Mesher.Quad q : c)
                    if (q.side() == Mesher.Side.FRONT) l.add(bake(q, Direction.SOUTH, ox + q.bx() * s, oy + q.by() * s, s, true));
                item = l = List.copyOf(l);
            }
            return l;
        }
    }

    private static final Cache<Key, Mesh> CACHE = CacheBuilder.newBuilder().maximumSize(512).build();
    private static volatile TextureAtlasSprite[] sprites;

    static Mesh get(Design d, boolean lit) {
        Key k = new Key(d, lit);
        Mesh m = CACHE.getIfPresent(k);
        if (m == null) CACHE.put(k, m = new Mesh(d, lit));
        return m;
    }

    /** Текстуры перезагружены — старые координаты больше не годятся. */
    static void reset() {
        CACHE.invalidateAll();
        sprites = null;
    }

    /** Готовые вывески рисуем заранее в фоне: иначе все разом они рисуются в том кадре, где впервые открыли вкладку. */
    static void warm() {
        Thread t = new Thread(() -> {
            for (Design d : com.neonandwood.studio.Presets.ALL.values()) get(d, true);
        }, "neon-and-wood-warmup");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static ResourceLocation id(Sprite s) {
        return ResourceLocation.fromNamespaceAndPath(NeonAndWood.MODID, "block/studio_" + s.name().toLowerCase(Locale.ROOT));
    }

    static TextureAtlasSprite sprite(Sprite s) {
        TextureAtlasSprite[] all = sprites;
        if (all == null) {
            all = new TextureAtlasSprite[Sprite.values().length];
            for (Sprite x : Sprite.values()) all[x.ordinal()] = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id(x));
            sprites = all;
        }
        return all[s.ordinal()];
    }

    // ------------------------------------------------------------------ грань
    /** u — вправо, v — вниз (0..1 внутри клетки), d — от стены; ox, oy, s — сдвиг и масштаб (для предмета). */
    private static Vector3f at(Direction facing, float u, float v, float d, float ox, float oy, float s, boolean item) {
        u = ox + u * s;
        v = oy + v * s;
        d = item ? 0.5F + d * s : d;
        Direction r = facing.getCounterClockWise();
        return new Vector3f(0.5F + r.getStepX() * (u - 0.5F) + facing.getStepX() * (d - 0.5F), 1 - v,
                0.5F + r.getStepZ() * (u - 0.5F) + facing.getStepZ() * (d - 0.5F));
    }

    private static BakedQuad bake(Mesher.Quad q, Direction facing, float ox, float oy, float s, boolean item) {
        float x0 = q.x0() * P, x1 = q.x1() * P, y0 = q.y0() * P, y1 = q.y1() * P, z0 = q.z0() * P, z1 = q.z1() * P;
        float[][] v = switch (q.side()) {                                           // u, v, глубина и точка фактуры в пикселях клетки
            case FRONT -> new float[][] {{x0, y0, z1, q.x0(), q.y0()}, {x0, y1, z1, q.x0(), q.y1()}, {x1, y1, z1, q.x1(), q.y1()}, {x1, y0, z1, q.x1(), q.y0()}};
            case UP -> row(x0, x1, y0, z0, z1, q.x0(), q.x1(), q.y0());
            case DOWN -> row(x0, x1, y0, z0, z1, q.x0(), q.x1(), q.y0() - 1);
            case LEFT -> column(x0, y0, y1, z0, z1, q.x0(), q.y0(), q.y1());
            case RIGHT -> column(x0, y0, y1, z0, z1, q.x0() - 1, q.y0(), q.y1());
        };
        Direction dir = switch (q.side()) {
            case FRONT -> facing;
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case LEFT -> facing.getClockWise();
            case RIGHT -> facing.getCounterClockWise();
        };
        Vector3f[] p = new Vector3f[4];
        for (int i = 0; i < 4; i++) p[i] = at(facing, v[i][0], v[i][1], v[i][2], ox, oy, s, item);
        Vector3f n = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
        boolean flip = n.dot(dir.getStepX(), dir.getStepY(), dir.getStepZ()) < 0;   // лицом наружу
        Canvas.Surface f = q.surface();
        TextureAtlasSprite sp = sprite(f.sprite());
        int rgb = q.side() == Mesher.Side.FRONT ? f.rgb() : f.side();
        QuadBakingVertexConsumer out = new QuadBakingVertexConsumer();
        out.setSprite(sp);
        out.setDirection(dir);
        out.setTintIndex(-1);
        out.setShade(!f.glow());
        out.setHasAmbientOcclusion(false);
        for (int i = 0; i < 4; i++) {
            int k = flip ? 3 - i : i;
            float tu, tv;
            if (f.sprite() == Sprite.ICONS) {
                tu = (f.icon() % SignIcons.PER_ROW * 32 + clamp((q.bx() * 32 + v[k][3] - f.iconX()) / f.scale())) / SHEET;
                tv = (f.icon() / SignIcons.PER_ROW * 32 + clamp((q.by() * 32 + v[k][4] - f.iconY()) / f.scale())) / SHEET;
            } else {
                tu = v[k][3] / 32F;
                tv = v[k][4] / 32F;
            }
            out.addVertex(p[k].x, p[k].y, p[k].z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 255)
                    .setUv(sp.getU(tu), sp.getV(tv)).setUv2(f.glow() ? 240 : 0, f.glow() ? 240 : 0)
                    .setNormal(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        }
        return out.bakeQuad();
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(32, v));
    }

    private static float[][] row(float x0, float x1, float y, float z0, float z1, int tx0, int tx1, int ty) {
        return new float[][] {{x0, y, z0, tx0, ty}, {x0, y, z1, tx0, ty + 1}, {x1, y, z1, tx1, ty + 1}, {x1, y, z0, tx1, ty}};
    }

    private static float[][] column(float x, float y0, float y1, float z0, float z1, int tx, int ty0, int ty1) {
        return new float[][] {{x, y0, z0, tx, ty0}, {x, y1, z0, tx, ty1}, {x, y1, z1, tx + 1, ty1}, {x, y0, z1, tx + 1, ty0}};
    }

    private SignMeshes() {}
}
