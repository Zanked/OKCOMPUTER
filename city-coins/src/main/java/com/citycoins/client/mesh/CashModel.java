package com.citycoins.client.mesh;

import com.citycoins.CityCoins;
import com.citycoins.block.Shelf;
import com.citycoins.block.VendingBlockEntity;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Сетка как обычная модель: автоматы запекаются в чанк один раз и не тратят время на каждом кадре.
 * JSON: {"loader": "city_coins:mesh", "mesh": "atm", "variant": 0, "half": "lower"} — половина блока; без half — предмет целиком.
 * У купюр ещё "many" и "many_from": с этого числа в стопке показывается пачка с лентой.
 */
public record CashModel(String mesh, int variant, @Nullable String half, @Nullable String many, int manyFrom) implements IUnbakedGeometry<CashModel> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CityCoins.MODID, "mesh");

    public static final class Loader implements IGeometryLoader<CashModel> {
        @Override
        public CashModel read(JsonObject json, JsonDeserializationContext context) {
            return new CashModel(GsonHelper.getAsString(json, "mesh"), GsonHelper.getAsInt(json, "variant", 0), json.has("half") ? GsonHelper.getAsString(json, "half") : null,
                    json.has("many") ? GsonHelper.getAsString(json, "many") : null, GsonHelper.getAsInt(json, "many_from", 16));
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        TextureAtlasSprite tex = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, CashMesh.TEXTURE));
        TextureAtlasSprite screen = context.hasMaterial("screen") ? sprites.apply(context.getMaterial("screen")) : tex;
        TextureAtlasSprite dust = sprites.apply(context.getMaterial("particle"));
        Matrix4f turn = state.getRotation().getMatrix();
        ItemTransforms tr = context.getTransforms();
        CashMesh m = CashMesh.get(mesh);
        if (half != null) {
            List<BakedQuad> all = quads(m, turn, tex, screen, false), glass = quads(m, turn, tex, screen, true);
            if (!mesh.equals("vending")) return new Baked(all, glass, dust, tr, ItemOverrides.EMPTY);
            List<BakedQuad> bare = new ArrayList<>();
            boolean upper = half.equals("upper");
            for (int q = 0, i = 0; q < m.count; q++) {                       // те же грани в том же порядке, но без нарисованных товаров
                int f = m.flags[q];
                if ((f & CashMesh.GLASS) != 0 || (f & CashMesh.UPPER) != 0 != upper) continue;
                if ((f & CashMesh.GOODS) == 0) bare.add(all.get(i));
                i++;
            }
            return new Vending(all, bare, glass, dust, tr, upper, turn, tex);
        }
        if (many == null) return new Baked(quads(m, turn, tex, screen, false), List.of(), dust, tr, ItemOverrides.EMPTY);
        BakedModel pack = new Baked(quads(CashMesh.get(many), turn, tex, screen, false), List.of(), dust, tr, ItemOverrides.EMPTY);
        return new Baked(quads(m, turn, tex, screen, false), List.of(), dust, tr, new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                return stack.getCount() >= manyFrom ? pack : model;
            }
        });
    }

    private List<BakedQuad> quads(CashMesh m, Matrix4f turn, TextureAtlasSprite tex, TextureAtlasSprite screen, boolean glass) {
        List<BakedQuad> out = new ArrayList<>();
        boolean item = half == null, upper = "upper".equals(half);
        int[] color = m.color[Math.floorMod(variant, m.variants)];
        float[] uv = m.uv[Math.floorMod(variant, m.variants)];
        Vector3f t = new Vector3f();
        for (int q = 0; q < m.count; q++) {
            int f = m.flags[q];
            if ((f & CashMesh.GLASS) != 0 != glass) continue;
            // каждая половина рисует свои грани: если виден только один из двух участков мира, автомат не пропадёт
            if (!item && (f & CashMesh.UPPER) != 0 != upper) continue;
            int[] d = new int[32];
            // тень уже запечена: предмету отдаём нормаль «вверх», чтобы игра не затемнила его второй раз
            if (item) t.set(0F, 1F, 0F);
            else turn.transformDirection(t.set(m.normal[q * 3], m.normal[q * 3 + 1], m.normal[q * 3 + 2]));
            int n = (Math.round(t.x * 127) & 255) | (Math.round(t.y * 127) & 255) << 8 | (Math.round(t.z * 127) & 255) << 16;
            // Если грань лежит на границе блока, свет игра взяла бы у соседа. Называем другую сторону — и весь автомат освещён по своей клетке.
            Direction side = !item && Math.abs(t.y) > 0.9F ? Direction.NORTH : Direction.UP;
            TextureAtlasSprite s = (f & CashMesh.SCREEN) != 0 ? screen : tex;
            float down = upper ? 1F : 0F;
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, o = k * 8;
                turn.transformPosition(t.set(m.pos[i * 3], m.pos[i * 3 + 1], m.pos[i * 3 + 2]));
                d[o] = Float.floatToRawIntBits(t.x + 0.5F);
                d[o + 1] = Float.floatToRawIntBits(t.y - down);
                d[o + 2] = Float.floatToRawIntBits(t.z + 0.5F);
                int c = color[i];
                d[o + 3] = 0xFF000000 | (c & 255) << 16 | (c & 0xFF00) | c >> 16 & 255;
                d[o + 4] = Float.floatToRawIntBits(s.getU(uv[i * 2]));
                d[o + 5] = Float.floatToRawIntBits(s.getV(uv[i * 2 + 1]));
                d[o + 6] = (f & CashMesh.GLOW) != 0 ? CashMesh.FULL_LIGHT : 0;
                d[o + 7] = n;
            }
            out.add(new BakedQuad(d, -1, side, s, false));
        }
        return out;
    }

    /** Автомат, на полках которого — настоящий товар админа; пока товаров нет, видны нарисованные. */
    private static final class Vending extends Baked {
        private static final ModelProperty<Shelf> SHELF = new ModelProperty<>();
        private record Ready(Vending by, List<BakedQuad> quads, List<BakedQuad> glass) {}

        private final List<BakedQuad> bare;
        private final boolean upper;
        private final Matrix4f turn;
        private final TextureAtlasSprite tex;

        Vending(List<BakedQuad> all, List<BakedQuad> bare, List<BakedQuad> glass, TextureAtlasSprite dust, ItemTransforms tr, boolean upper, Matrix4f turn, TextureAtlasSprite tex) {
            super(all, glass, dust, tr, ItemOverrides.EMPTY);
            this.bare = List.copyOf(bare);
            this.upper = upper;
            this.turn = new Matrix4f(turn);
            this.tex = tex;
        }

        /** Товары хранит нижний блок; верхний спрашивает у него. */
        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            if (!(level.getBlockEntity(upper ? pos.below() : pos) instanceof VendingBlockEntity v)) return data;
            Shelf s = v.shelf();
            return s.isEmpty() && !v.bare ? data : data.derive().with(SHELF, s).build();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
            Shelf s = side == null ? data.get(SHELF) : null;
            boolean clear = type == RenderType.translucent();
            if (s == null || clear && s.isEmpty()) return super.getQuads(state, side, random, data, type);
            if (s.isEmpty()) return bare;
            Ready r = (upper ? s.upper : s.lower) instanceof Ready had && had.by == this ? had : null;
            if (r == null) {
                Object seen = s.pieces;
                List<BakedQuad> out = new ArrayList<>(bare), glass = new ArrayList<>(Goods.baked(s, turn, tex, upper, true));
                out.addAll(Goods.baked(s, turn, tex, upper, false));
                glass.addAll(super.getQuads(state, null, random, data, type == null ? null : RenderType.translucent()));
                r = new Ready(this, List.copyOf(out), List.copyOf(glass));
                if (seen == null || seen == s.pieces) {                      // пока считали, товары могли переснять
                    if (upper) s.upper = r;
                    else s.lower = r;
                }
            }
            return clear ? r.glass : r.quads;
        }
    }

    private static class Baked implements BakedModel {
        private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.cutout());
        private static final ChunkRenderTypeSet BOTH = ChunkRenderTypeSet.of(RenderType.cutout(), RenderType.translucent());
        private static final List<RenderType> ITEM = List.of(Sheets.cutoutBlockSheet());

        private final List<BakedQuad> solid, glass;
        private final TextureAtlasSprite dust;
        private final ItemTransforms transforms;
        private final ItemOverrides overrides;

        Baked(List<BakedQuad> solid, List<BakedQuad> glass, TextureAtlasSprite dust, ItemTransforms transforms, ItemOverrides overrides) {
            this.solid = List.copyOf(solid);
            this.glass = List.copyOf(glass);
            this.dust = dust;
            this.transforms = transforms;
            this.overrides = overrides;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return side == null ? solid : List.of();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
            if (side != null) return List.of();
            return type == RenderType.translucent() ? glass : solid;
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            return glass.isEmpty() ? SOLID : BOTH;
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return ITEM;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext ctx, PoseStack pose, boolean leftHand) {
            transforms.getTransform(ctx).apply(leftHand, pose);
            return this;
        }

        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return dust; }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public ItemOverrides getOverrides() { return overrides; }
    }
}
