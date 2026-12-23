package com.retrotech.client.mesh;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.retrotech.RetroTech;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
 * Блок с произвольной формой: четырёхугольники из models/computer/*.mesh (tools/tech), немного граней, а мелочи и тени
 * нарисованы на них. Запекается в чанк один раз, как обычная модель, и не тратит время на каждом кадре.
 * JSON: {"loader": "retrotech:mesh", "mesh": "computer", "variant": 0}.
 */
public record MeshModel(String mesh, int variant) implements IUnbakedGeometry<MeshModel> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "mesh");
    private static final Map<String, Mesh> CACHE = new ConcurrentHashMap<>();

    public static final class Loader implements IGeometryLoader<MeshModel> {
        @Override
        public MeshModel read(JsonObject json, JsonDeserializationContext context) {
            return new MeshModel(GsonHelper.getAsString(json, "mesh"), GsonHelper.getAsInt(json, "variant", 0));
        }
    }

    /** Координаты в блоках (модель смотрит на север), тень вершины, uv своей расцветки в долях текстуры. */
    private record Mesh(int count, float[] pos, float[] normal, byte[] shade, float[][] uv) {
        static Mesh read(String name) {
            String path = "/assets/" + RetroTech.MODID + "/models/computer/" + name + ".mesh";
            try (InputStream raw = MeshModel.class.getResourceAsStream(path)) {
                if (raw == null) throw new IOException("missing " + path);
                DataInputStream in = new DataInputStream(new BufferedInputStream(raw, 1 << 15));
                if (in.readInt() != 0x52544D31) throw new IOException("not an RTM1 mesh: " + path);
                int variants = in.readInt(), count = in.readInt();
                in.readInt();                                                       // размер текстуры: uv уже в её долях
                in.readInt();
                float[] pos = floats(in, count * 12), normal = floats(in, count * 3);
                byte[] shade = in.readNBytes(count * 4);
                float[][] uv = new float[variants][];
                for (int v = 0; v < variants; v++) uv[v] = floats(in, count * 8);
                return new Mesh(count, pos, normal, shade, uv);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static float[] floats(DataInputStream in, int n) throws IOException {
            float[] a = new float[n];
            java.nio.ByteBuffer.wrap(in.readNBytes(n * 4)).asFloatBuffer().get(a);
            return a;
        }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        TextureAtlasSprite tex = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "block/" + mesh + "s")));
        TextureAtlasSprite dust = sprites.apply(context.getMaterial("particle"));
        Mesh m = CACHE.computeIfAbsent(mesh, Mesh::read);
        Matrix4f turn = state.getRotation().getMatrix();
        return new Baked(quads(m, turn, tex, false), quads(m, turn, tex, true), dust, context.getTransforms());
    }

    private List<BakedQuad> quads(Mesh m, Matrix4f turn, TextureAtlasSprite tex, boolean item) {
        List<BakedQuad> out = new ArrayList<>(m.count);
        float[] uv = m.uv[Math.floorMod(variant, m.uv.length)];
        Vector3f t = new Vector3f();
        for (int q = 0; q < m.count; q++) {
            // тень уже нарисована: предмету отдаём нормаль «вверх», чтобы игра не затемнила его второй раз
            if (item) t.set(0F, 1F, 0F);
            else turn.transformDirection(t.set(m.normal[q * 3], m.normal[q * 3 + 1], m.normal[q * 3 + 2]));
            int n = (Math.round(t.x * 127) & 255) | (Math.round(t.y * 127) & 255) << 8 | (Math.round(t.z * 127) & 255) << 16;
            // грань на самой границе блока взяла бы свет у соседа (пол) — называем другую сторону, и свет берётся по своей клетке
            Direction side = !item && Math.abs(t.y) > 0.9F ? Direction.NORTH : Direction.UP;
            int[] d = new int[32];
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, o = k * 8, s = m.shade[i] & 255;
                // поворот состояния — вокруг середины блока
                turn.transformPosition(t.set(m.pos[i * 3] - 0.5F, m.pos[i * 3 + 1] - 0.5F, m.pos[i * 3 + 2] - 0.5F));
                d[o] = Float.floatToRawIntBits(t.x + 0.5F);
                d[o + 1] = Float.floatToRawIntBits(t.y + 0.5F);
                d[o + 2] = Float.floatToRawIntBits(t.z + 0.5F);
                d[o + 3] = 0xFF000000 | s << 16 | s << 8 | s;
                d[o + 4] = Float.floatToRawIntBits(tex.getU(uv[i * 2]));
                d[o + 5] = Float.floatToRawIntBits(tex.getV(uv[i * 2 + 1]));
                d[o + 7] = n;
            }
            out.add(new BakedQuad(d, -1, side, tex, false));
        }
        return List.copyOf(out);
    }

    private record Baked(List<BakedQuad> block, List<BakedQuad> item, TextureAtlasSprite dust, ItemTransforms transforms) implements BakedModel {
        private static final ChunkRenderTypeSet CUTOUT = ChunkRenderTypeSet.of(RenderType.cutout());
        private static final List<RenderType> ITEM = List.of(Sheets.cutoutBlockSheet());

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return side != null ? List.of() : state == null ? item : block;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
            return getQuads(state, side, random);
        }

        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) { return CUTOUT; }
        @Override public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) { return ITEM; }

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
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
