package com.cityvehicles.client.mesh;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.cityvehicles.CityVehicles;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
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
import net.minecraft.world.item.ItemDisplayContext;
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

/**
 * Сетка как обычная модель блока: запекается в чанк и больше ничего не стоит.
 * {"loader": "city_vehicles:mesh", "mesh": "stop", "level": 1} — этаж блока; без level — предмет целиком.
 */
public record MeshModel(String mesh, int level) implements IUnbakedGeometry<MeshModel> {
    public static final ResourceLocation ID = CityVehicles.id("mesh");

    public static final class Loader implements IGeometryLoader<MeshModel> {
        @Override
        public MeshModel read(JsonObject json, JsonDeserializationContext context) {
            return new MeshModel(GsonHelper.getAsString(json, "mesh"), GsonHelper.getAsInt(json, "level", -1));   // картинка для инвентаря — textures.icon
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        TextureAtlasSprite tex = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, Mesh.TEXTURE));
        Baked icon = context.hasMaterial("icon") ? flat(sprites.apply(context.getMaterial("icon"))) : null;
        return new Baked(quads(state.getRotation().getMatrix(), tex), sprites.apply(context.getMaterial("particle")), context.getTransforms(), icon);
    }

    /** Плоский значок предмета: в клетке инвентаря высокий столбик иначе превращается в палочку. */
    private static Baked flat(TextureAtlasSprite tex) {
        int[] d = new int[32];
        float[][] v = {{0, 1, 0, 0}, {0, 0, 0, 1}, {1, 0, 1, 1}, {1, 1, 1, 0}};
        for (int k = 0; k < 4; k++) {
            int o = k * 8;
            d[o] = Float.floatToRawIntBits(v[k][0]);
            d[o + 1] = Float.floatToRawIntBits(v[k][1]);
            d[o + 2] = Float.floatToRawIntBits(0.5F);
            d[o + 3] = -1;
            d[o + 4] = Float.floatToRawIntBits(tex.getU(v[k][2]));
            d[o + 5] = Float.floatToRawIntBits(tex.getV(v[k][3]));
            d[o + 7] = 127 << 16;
        }
        return new Baked(List.of(new BakedQuad(d, -1, Direction.SOUTH, tex, false)), tex, ItemTransforms.NO_TRANSFORMS, null);
    }

    private List<BakedQuad> quads(Matrix4f turn, TextureAtlasSprite tex) {
        List<BakedQuad> out = new ArrayList<>();
        Mesh.Part p = Mesh.get(mesh).part("body");
        boolean item = level < 0;
        Vector3f t = new Vector3f();
        for (int q = 0; q < p.count; q++) {
            int f = p.flags[q];
            if (!item && (f >> 3 & 3) != level) continue;
            int[] d = new int[32];
            // тень уже нарисована: предмету даём нормаль «вверх», чтобы игра не затемнила его второй раз
            if (item) t.set(0F, 1F, 0F);
            else turn.transformDirection(t.set(p.normal[q * 3], p.normal[q * 3 + 1], p.normal[q * 3 + 2]));
            int n = Math.round(t.x * 127) & 255 | (Math.round(t.y * 127) & 255) << 8 | (Math.round(t.z * 127) & 255) << 16;
            Direction side = !item && Math.abs(t.y) > 0.9F ? Direction.NORTH : Direction.UP;         // свет — по своей клетке, а не по соседней
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, o = k * 8;
                turn.transformPosition(t.set(p.pos[i * 3], p.pos[i * 3 + 1], p.pos[i * 3 + 2]));
                d[o] = Float.floatToRawIntBits(t.x + 0.5F);
                d[o + 1] = Float.floatToRawIntBits(t.y - Math.max(0, level));
                d[o + 2] = Float.floatToRawIntBits(t.z + 0.5F);
                int c = (f & Mesh.TINT) != 0 ? Mesh.paint(p.color[i], 0xFFFFFF) : p.color[i];
                d[o + 3] = 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255;
                d[o + 4] = Float.floatToRawIntBits(tex.getU(p.uv[i * 2]));
                d[o + 5] = Float.floatToRawIntBits(tex.getV(p.uv[i * 2 + 1]));
                d[o + 6] = (f & Mesh.GLOW) != 0 ? Mesh.FULL_LIGHT : 0;
                d[o + 7] = n;
            }
            out.add(new BakedQuad(d, (f & Mesh.TINT) != 0 ? 0 : -1, side, tex, false));
        }
        return out;
    }

    private static final class Baked implements BakedModel {
        private static final ChunkRenderTypeSet SOLID = ChunkRenderTypeSet.of(RenderType.cutout());
        private static final List<RenderType> ITEM = List.of(Sheets.cutoutBlockSheet());
        private final List<BakedQuad> quads;
        private final TextureAtlasSprite dust;
        private final ItemTransforms transforms;
        private final Baked icon;

        Baked(List<BakedQuad> quads, TextureAtlasSprite dust, ItemTransforms transforms, @Nullable Baked icon) {
            this.icon = icon;
            this.quads = List.copyOf(quads);
            this.dust = dust;
            this.transforms = transforms;
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) { return side == null ? quads : List.of(); }
        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) { return SOLID; }
        @Override public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) { return ITEM; }

        @Override
        public BakedModel applyTransform(ItemDisplayContext ctx, PoseStack pose, boolean leftHand) {
            if (ctx == ItemDisplayContext.GUI && icon != null) return icon;
            transforms.getTransform(ctx).apply(leftHand, pose);
            return this;
        }

        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return icon == null && transforms != ItemTransforms.NO_TRANSFORMS; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return dust; }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
