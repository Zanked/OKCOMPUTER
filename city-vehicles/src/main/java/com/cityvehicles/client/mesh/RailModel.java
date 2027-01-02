package com.cityvehicles.client.mesh;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.cityvehicles.CityVehicles;
import com.cityvehicles.rail.RailBlock;
import com.cityvehicles.rail.RailBlockEntity;
import com.cityvehicles.rail.RailPiece;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.jetbrains.annotations.Nullable;

/**
 * Рельсы: кусок на четыре блока — полотно с нарисованными шпалами и два объёмных рельса, семь граней. Они запекаются
 * в мир вместе с блоками. Грань больше блока, поэтому свет в её углах считаем сами, чтобы на стыках не было ступенек.
 */
public record RailModel() implements IUnbakedGeometry<RailModel> {
    public static final ResourceLocation ID = CityVehicles.id("rail");
    private static final ModelProperty<List<BakedQuad>> QUADS = new ModelProperty<>();
    private static final float S = 128;
    /** Полотно, верх рельса, бок рельса: от и до по картинке. */
    private static final float[] BED = {0, 96}, TOP = {103, 109}, SIDE = {115, 125};
    private static final double GAUGE = 0.75, LOW = 1.5 / 32, HIGH = 6 / 32.0;

    public static final class Loader implements IGeometryLoader<RailModel> {
        @Override public RailModel read(JsonObject json, JsonDeserializationContext context) { return new RailModel(); }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        return new Baked(sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, CityVehicles.id("block/metro_rail"))), sprites.apply(context.getMaterial("particle")));
    }

    private record Vert(double x, double y, double z, double u, double v) {
        Vert to(Vert o, double t) { return new Vert(Mth.lerp(t, x, o.x), Mth.lerp(t, y, o.y), Mth.lerp(t, z, o.z), Mth.lerp(t, u, o.u), Mth.lerp(t, v, o.v)); }
    }

    private static final class Baked implements IDynamicBakedModel {
        private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.solid());
        private final TextureAtlasSprite tex, dust;

        Baked(TextureAtlasSprite tex, TextureAtlasSprite dust) {
            this.tex = tex;
            this.dust = dust;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter lv, BlockPos pos, BlockState state, ModelData data) {
            if (!(lv.getBlockEntity(pos) instanceof RailBlockEntity be)) return data;
            List<BakedQuad> out = new ArrayList<>();
            for (RailPiece p : be.pieces()) piece(out, lv, pos, p);
            return ModelData.builder().with(QUADS, out).build();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r, ModelData data, @Nullable RenderType type) {
            List<BakedQuad> q = side == null ? data.get(QUADS) : null;
            return q == null ? List.of() : q;
        }

        private void piece(List<BakedQuad> out, BlockAndTintGetter lv, BlockPos pos, RailPiece p) {
            double up = (p.id & 3) * 0.0015;                                 // на стрелках полотна лежат друг на друге и не мерцают
            strip(out, lv, pos, p, -RailPiece.HALF, LOW + up, RailPiece.HALF, LOW + up, BED);
            for (int s = -1; s <= 1; s += 2) {
                double g = s * GAUGE;
                strip(out, lv, pos, p, g - 0.05, HIGH + up, g + 0.05, HIGH + up, TOP);
                strip(out, lv, pos, p, g - 0.0625, LOW, g - 0.05, HIGH + up, new float[]{SIDE[1], SIDE[0]});
                strip(out, lv, pos, p, g + 0.05, HIGH + up, g + 0.0625, LOW, SIDE);
            }
            Vec3 c = p.at(0.5);
            if (!lv.getBlockState(BlockPos.containing(c.x, c.y - 0.5, c.z)).isSolidRender(lv, pos)) strip(out, lv, pos, p, RailPiece.HALF, 0.01, -RailPiece.HALF, 0.01, BED);   // мост: видно снизу
        }

        /** Полоса вдоль куска между двумя линиями: поперёк o0…o1 на высоте y0…y1. Режется по границам участка мира. */
        private void strip(List<BakedQuad> out, BlockAndTintGetter lv, BlockPos pos, RailPiece p, double o0, double y0, double o1, double y1, float[] u) {
            List<Vert> v = new ArrayList<>(List.of(vert(p, false, o0, y0, u[0], p.v0), vert(p, false, o1, y1, u[1], p.v0), vert(p, true, o1, y1, u[1], p.v1), vert(p, true, o0, y0, u[0], p.v1)));
            int bx = pos.getX() & ~15, bz = pos.getZ() & ~15;
            v = clip(clip(clip(clip(v, 1, 0, -bx), -1, 0, bx + 16), 0, 1, -bz), 0, -1, bz + 16);
            for (int i = 1; i + 1 < v.size(); i += 2) quad(out, lv, pos, v.get(0), v.get(i), v.get(i + 1), v.get(Math.min(i + 2, v.size() - 1)));
        }

        private static Vert vert(RailPiece p, boolean end, double o, double y, double u, double v) {
            Vec3 c = end ? p.b : p.a;
            double dx = end ? p.bx : p.ax, dz = end ? p.bz : p.az;
            return new Vert(c.x - dz * o, c.y + y, c.z + dx * o, u, v * 32);
        }

        private static List<Vert> clip(List<Vert> v, double nx, double nz, double d) {
            List<Vert> o = new ArrayList<>();
            for (int i = 0; i < v.size(); i++) {
                Vert a = v.get(i), b = v.get((i + 1) % v.size());
                double da = a.x * nx + a.z * nz + d, db = b.x * nx + b.z * nz + d;
                if (da >= -1e-9) o.add(a);
                if (da > 1e-9 && db < -1e-9 || da < -1e-9 && db > 1e-9) o.add(a.to(b, da / (da - db)));
            }
            return o.size() < 3 ? List.of() : o;
        }

        private void quad(List<BakedQuad> out, BlockAndTintGetter lv, BlockPos pos, Vert... v) {
            int[] d = new int[32];
            Vec3 a = new Vec3(v[1].x - v[0].x, v[1].y - v[0].y, v[1].z - v[0].z), b = new Vec3(v[2].x - v[0].x, v[2].y - v[0].y, v[2].z - v[0].z), n = a.cross(b);
            if (n.lengthSqr() < 1e-12) return;
            n = n.normalize();
            int nor = (int) Math.round(n.x * 127) & 255 | ((int) Math.round(n.y * 127) & 255) << 8 | ((int) Math.round(n.z * 127) & 255) << 16;
            int ob = lv.getBrightness(LightLayer.BLOCK, pos), os = lv.getBrightness(LightLayer.SKY, pos);
            for (int k = 0; k < 4; k++) {
                int o = k * 8;
                float[] l = light(lv, v[k]);
                int lb = Math.round(l[0]), ls = Math.round(l[1]);
                float have = curve(Math.max(ob, l[0])) + curve(Math.max(os, l[1])) + 0.06F, want = curve(l[0]) + curve(l[1]) + 0.06F;
                int c = Math.round(255 * Math.min(1, want / have));
                d[o] = Float.floatToRawIntBits((float) (v[k].x - pos.getX()));
                d[o + 1] = Float.floatToRawIntBits((float) (v[k].y - pos.getY()));
                d[o + 2] = Float.floatToRawIntBits((float) (v[k].z - pos.getZ()));
                d[o + 3] = 0xFF000000 | c << 16 | c << 8 | c;
                d[o + 4] = Float.floatToRawIntBits(tex.getU((float) v[k].u / S));
                d[o + 5] = Float.floatToRawIntBits(tex.getV((float) v[k].v / S));
                d[o + 6] = lb << 4 | ls << 20;
                d[o + 7] = nor;
            }
            out.add(new BakedQuad(d, -1, Direction.NORTH, tex, false, false));
        }

        private static float curve(float l) {
            float f = l / 15F;
            return f / (4 - 3 * f);
        }

        /** Свет в точке: среднее по четырём клеткам вокруг, стены не считаются. */
        private static float[] light(BlockAndTintGetter lv, Vert v) {
            double x = v.x - 0.5, z = v.z - 0.5, fx = x - Math.floor(x), fz = z - Math.floor(z);
            float b = 0, s = 0, w = 0;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int i = 0; i < 4; i++) {
                p.set(Mth.floor(x) + (i & 1), Mth.floor(v.y + 0.3), Mth.floor(z) + (i >> 1));
                float k = (float) (((i & 1) == 0 ? 1 - fx : fx) * ((i >> 1) == 0 ? 1 - fz : fz));
                if (k < 1e-4F || lv.getBlockState(p).isSolidRender(lv, p)) continue;
                b += k * lv.getBrightness(LightLayer.BLOCK, p);
                s += k * lv.getBrightness(LightLayer.SKY, p);
                w += k;
            }
            return w < 1e-4F ? new float[]{0, 0} : new float[]{b / w, s / w};
        }

        @Override public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData d) { return SOLID; }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return false; }
        @Override public boolean usesBlockLight() { return false; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return dust; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
