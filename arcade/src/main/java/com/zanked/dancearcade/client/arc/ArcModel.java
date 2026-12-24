package com.zanked.dancearcade.client.arc;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.ArcColor;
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
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Корпус автомата как обычная модель блока: запекается в чанк один раз и больше не тратит время на каждом кадре.
 * JSON: {"loader": "dancearcade:arcade", "mesh": "claw", "variant": 0} — для блока, с "item": true — для предмета
 * (все расцветки сразу, вместе с подвижными частями в спокойной позе и без мелочи, которую в ячейке не видно).
 */
public record ArcModel(String mesh, int variant, boolean item) implements IUnbakedGeometry<ArcModel> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(DanceArcadeMod.MODID, "arcade");

    public static final class Loader implements IGeometryLoader<ArcModel> {
        @Override
        public ArcModel read(JsonObject json, JsonDeserializationContext context) {
            return new ArcModel(GsonHelper.getAsString(json, "mesh"), GsonHelper.getAsInt(json, "variant", 0), GsonHelper.getAsBoolean(json, "item", false));
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        ArcMesh m = ArcMesh.get(mesh);
        TextureAtlasSprite tex = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, m.part("body").tex.id));
        TextureAtlasSprite dust = sprites.apply(context.getMaterial("particle"));
        Matrix4f turn = state.getRotation().getMatrix();
        ItemTransforms tr = context.getTransforms();
        if (!item) {
            List<BakedQuad> solid = quads(m, variant, turn, tex, false), still = List.of();
            if (m.has("idle")) {                                               // вдалеке подвижные части стоят и тоже запекаются в чанк
                still = new ArrayList<>(solid);
                add(still, m.part("idle"), variant, turn, tex, false);
            }
            return new Baked(solid, quads(m, variant, turn, tex, true), still, dust, tr, ItemOverrides.EMPTY);
        }
        BakedModel[] all = new BakedModel[m.variants];
        for (int v = 0; v < all.length; v++) all[v] = new Baked(quads(m, v, turn, tex, false), List.of(), List.of(), dust, tr, ItemOverrides.EMPTY);
        Baked first = (Baked) all[variant];
        return new Baked(first.solid, first.glass, List.of(), dust, tr, new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
                return all[Math.floorMod(ArcColor.of(stack, variant), all.length)];
            }
        });
    }

    private List<BakedQuad> quads(ArcMesh m, int v, Matrix4f turn, TextureAtlasSprite tex, boolean glass) {
        List<BakedQuad> out = new ArrayList<>();
        add(out, m.part("body"), v, turn, tex, glass);
        if (item) add(out, m.part("rest"), v, turn, tex, glass);
        return out;
    }

    private void add(List<BakedQuad> out, ArcMesh.Part p, int v, Matrix4f turn, TextureAtlasSprite tex, boolean glass) {
        Vector3f t = new Vector3f();
        for (int q = 0; q < p.count; q++) {
            int f = p.flags[q];
            if ((f & ArcMesh.GLASS) != 0 != glass || item && (f & ArcMesh.SMALL) != 0) continue;
            int[] d = new int[32];
            // тень уже запечена: предмету отдаём нормаль «вверх», чтобы игра не затемнила его второй раз
            if (item) t.set(0f, 1f, 0f);
            else turn.transformDirection(t.set(p.normal[q * 3], p.normal[q * 3 + 1], p.normal[q * 3 + 2]));
            int n = (Math.round(t.x * 127) & 255) | (Math.round(t.y * 127) & 255) << 8 | (Math.round(t.z * 127) & 255) << 16;
            // Свет игра берёт у соседнего блока, если грань лежит на его границе. Называем другую сторону — и весь автомат
            // освещён одинаково, по своей клетке; на затенение это не влияет: тень уже запечена.
            Direction side = !item && Math.abs(t.y) > 0.9f ? Direction.NORTH : Direction.UP;
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, o = k * 8;
                turn.transformPosition(t.set(p.pos[i * 3], p.pos[i * 3 + 1], p.pos[i * 3 + 2]));
                d[o] = Float.floatToRawIntBits(t.x + 0.5f);
                d[o + 1] = Float.floatToRawIntBits(t.y);
                d[o + 2] = Float.floatToRawIntBits(t.z + 0.5f);
                int c = p.color[v][i];
                d[o + 3] = 0xFF000000 | (c & 255) << 16 | (c & 0xFF00) | c >> 16 & 255;
                d[o + 4] = Float.floatToRawIntBits(tex.getU(p.uv[v][i * 2]));
                d[o + 5] = Float.floatToRawIntBits(tex.getV(p.uv[v][i * 2 + 1]));
                d[o + 6] = (f & ArcMesh.GLOW) != 0 ? ArcMesh.FULL_LIGHT : 0;
                d[o + 7] = n;
            }
            out.add(new BakedQuad(d, -1, side, tex, false));
        }
    }

    private static final class Baked implements BakedModel {
        private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.cutout());
        private static final ChunkRenderTypeSet BOTH = ChunkRenderTypeSet.of(RenderType.cutout(), RenderType.translucent());
        private static final List<RenderType> ITEM = List.of(Sheets.cutoutBlockSheet());

        /** still — корпус вместе с замершими подвижными частями; пусто, если автомат так не умеет. */
        final List<BakedQuad> solid, glass, still;
        private final TextureAtlasSprite dust;
        private final ItemTransforms transforms;
        private final ItemOverrides overrides;

        Baked(List<BakedQuad> solid, List<BakedQuad> glass, List<BakedQuad> still, TextureAtlasSprite dust, ItemTransforms transforms, ItemOverrides overrides) {
            this.solid = List.copyOf(solid);
            this.glass = List.copyOf(glass);
            this.still = List.copyOf(still);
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
            if (type == RenderType.translucent()) return glass;
            return !still.isEmpty() && Boolean.TRUE.equals(data.get(ArcColor.STILL)) ? still : solid;
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            return glass.isEmpty() ? SOLID : BOTH;
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return ITEM;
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
