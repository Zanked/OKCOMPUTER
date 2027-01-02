package com.mycloset.client.mesh;

import com.mycloset.MyCloset;
import com.mycloset.block.RackBlockEntity;
import com.mycloset.wear.Cloth;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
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
 * Мебель как обычная модель блока: запекается в чанк и больше ничего не стоит. У вешалки вместе с ней запекаются и вещи.
 * {"loader": "my_closet:mesh", "mesh": "rack", "part": 0} — часть 0..3 мебели шириной в два блока.
 */
public record RackModel(String mesh, int part) implements IUnbakedGeometry<RackModel> {
    public static final ResourceLocation ID = MyCloset.id("mesh");

    public static final class Loader implements IGeometryLoader<RackModel> {
        @Override
        public RackModel read(JsonObject json, JsonDeserializationContext context) { return new RackModel(GsonHelper.getAsString(json, "mesh"), GsonHelper.getAsInt(json, "part", 0)); }
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        TextureAtlasSprite tex = sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, Mesh.TEXTURE));
        Matrix4f turn = new Matrix4f(state.getRotation().getMatrix());
        List<BakedQuad> body = new ArrayList<>();
        add(body, Mesh.get(mesh).part("body"), new Matrix4f(), turn, tex, part, !mesh.equals("counter"));
        return new Baked(List.copyOf(body), turn, tex, sprites.apply(context.getMaterial("particle")), mesh.equals("rack") && part == 0);
    }

    /** @param only часть мебели, грани которой берём; -1 — все
     *  @param tall есть ли второй этаж */
    private static void add(List<BakedQuad> out, Mesh.Part p, Matrix4f place, Matrix4f turn, TextureAtlasSprite tex, int only, boolean tall) {
        Vector3f t = new Vector3f(), n = new Vector3f();
        float[] v = new float[12];
        for (int q = 0; q < p.count; q++) {
            float cx = 0, cy = 0;
            for (int k = 0; k < 4; k++) {
                int i = (q * 4 + k) * 3;
                place.transformPosition(t.set(p.pos[i], p.pos[i + 1], p.pos[i + 2]));
                v[k * 3] = t.x;
                v[k * 3 + 1] = t.y;
                v[k * 3 + 2] = t.z;
                cx += t.x / 4;
                cy += t.y / 4;
            }
            if (only >= 0 && ((cx >= 0 ? 1 : 0) | (tall && cy >= 1 ? 2 : 0)) != only) continue;
            place.transformDirection(n.set(p.normal[q * 3], p.normal[q * 3 + 1], p.normal[q * 3 + 2]));
            turn.transformDirection(n).normalize();
            int pack = Math.round(n.x * 127) & 255 | (Math.round(n.y * 127) & 255) << 8 | (Math.round(n.z * 127) & 255) << 16, c = p.color[q];
            Direction side = Math.abs(n.y) > 0.9F ? Direction.NORTH : Direction.UP;          // свет — по своей клетке, а не по соседней
            int dx = only > 0 ? only & 1 : 0, dy = only > 0 ? only >> 1 : 0;
            int[] d = new int[32];
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k, o = k * 8;
                turn.transformPosition(t.set(v[k * 3] + 0.5F - dx, v[k * 3 + 1] - dy, v[k * 3 + 2]));
                d[o] = Float.floatToRawIntBits(t.x + 0.5F);
                d[o + 1] = Float.floatToRawIntBits(t.y);
                d[o + 2] = Float.floatToRawIntBits(t.z + 0.5F);
                d[o + 3] = c;
                d[o + 4] = Float.floatToRawIntBits(tex.getU(p.uv[i * 2]));
                d[o + 5] = Float.floatToRawIntBits(tex.getV(p.uv[i * 2 + 1]));
                d[o + 7] = pack;
            }
            out.add(new BakedQuad(d, -1, side, tex, false));
        }
    }

    private static final class Baked implements BakedModel {
        private static final ChunkRenderTypeSet CUT = ChunkRenderTypeSet.of(RenderType.cutout());
        private final List<BakedQuad> body;
        private final Matrix4f turn;
        private final TextureAtlasSprite tex, dust;
        private final boolean rack;
        /** Вещь на своём месте (место*1024 + номер): у всех вешалок, повёрнутых одинаково, грани общие. */
        private final Map<Integer, List<BakedQuad>> hung = new ConcurrentHashMap<>();

        Baked(List<BakedQuad> body, Matrix4f turn, TextureAtlasSprite tex, TextureAtlasSprite dust, boolean rack) {
            this.body = body;
            this.turn = turn;
            this.tex = tex;
            this.dust = dust;
            this.rack = rack;
        }

        private List<BakedQuad> hang(int key) {
            int slot = key / 1024;
            Cloth c = Cloth.of(key % 1024 - 1);
            List<BakedQuad> out = new ArrayList<>();
            PoseStack pose = new PoseStack();
            Dress.Out to = (p, at) -> add(out, p, at.pose(), turn, tex, -1, true);
            if (slot < RackBlockEntity.HANGERS) {
                pose.translate(Dress.hangerX(slot), Dress.HANGER_Y, 0);
                pose.mulPose(Axis.YP.rotationDegrees(90));
                Dress.hang(c, pose, Dress.HANG, to);
            } else if (c != null) {
                pose.translate(Dress.hatX(slot - RackBlockEntity.HANGERS), Dress.SHELF_Y + Dress.sink(c), 0);
                pose.scale(Dress.hat(c), Dress.hat(c), Dress.hat(c));
                Dress.draw(c, pose, to);
            }
            return List.copyOf(out);
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r) { return side == null ? body : List.of(); }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r, ModelData data, @Nullable RenderType type) {
            if (side != null) return List.of();
            int[] view = rack ? data.get(RackBlockEntity.VIEW) : null;
            if (view == null || view.length == 0) return body;
            List<BakedQuad> all = new ArrayList<>(body);
            for (int i = 0; i < view.length; i++) all.addAll(hung.computeIfAbsent(i * 1024 + view[i] + 1, this::hang));
            return all;
        }

        @Override public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData data) { return CUT; }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return false; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return dust; }
        @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
