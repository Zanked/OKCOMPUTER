package com.neonandwood.client.studio;

import com.neonandwood.NeonAndWood;
import com.neonandwood.sign.SignPanelBlock;
import com.neonandwood.sign.SignPanelBlockEntity;
import com.neonandwood.sign.SignStudioItem;
import com.neonandwood.studio.Sprite;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Модели вывески (клетка в мире) и мастерской (в руке и в инвентаре виден сам дизайн). */
@EventBusSubscriber(modid = NeonAndWood.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SignModels {
    @SubscribeEvent
    static void models(ModelEvent.ModifyBakingResult event) {
        SignMeshes.reset();
        event.getModels().replaceAll((id, model) -> {
            if (!id.id().getNamespace().equals(NeonAndWood.MODID)) return model;
            if (id.id().getPath().equals("sign_panel")) return new Panel(model);
            if (id.id().getPath().equals("sign_studio") && id.variant().equals(ModelResourceLocation.INVENTORY_VARIANT)) return new Studio(model);
            return model;
        });
    }

    @SubscribeEvent
    static void baked(ModelEvent.BakingCompleted event) {
        SignMeshes.reset();
        SignMeshes.warm();
    }

    /** Клетка вывески: грани берутся по дизайну из блок-энтити. */
    private static final class Panel extends BakedModelWrapper<BakedModel> {
        Panel(BakedModel base) {
            super(base);
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType type) {
            SignPanelBlockEntity.Part part = data.get(SignPanelBlockEntity.PART);
            if (side != null || part == null || state == null || !(state.getBlock() instanceof SignPanelBlock)) return List.of();
            boolean lit = state.getValue(SignPanelBlock.LIT) || !state.getValue(SignPanelBlock.GLOWS);
            return SignMeshes.get(part.design(), lit).block(part.cx(), part.cy(), state.getValue(SignPanelBlock.FACING));
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            return ChunkRenderTypeSet.of(RenderType.solid());
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon(ModelData data) {
            return SignMeshes.sprite(Sprite.WOOD);
        }
    }

    private static final class Studio extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                List<BakedQuad> quads = SignMeshes.get(SignStudioItem.design(stack), true).item();
                return quads.isEmpty() ? originalModel : new Shown(originalModel, quads);
            }
        };

        Studio(BakedModel base) {
            super(base);
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    private static final class Shown extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> quads;

        Shown(BakedModel base, List<BakedQuad> quads) {
            super(base);
            this.quads = quads;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            return side == null ? quads : List.of();
        }

        @Override
        public BakedModel applyTransform(net.minecraft.world.item.ItemDisplayContext ctx, com.mojang.blaze3d.vertex.PoseStack pose, boolean left) {
            originalModel.applyTransform(ctx, pose, left);
            return this;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }
    }

    private SignModels() {}
}
