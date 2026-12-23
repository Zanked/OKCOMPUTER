package com.retrotech.client;

import com.retrotech.RetroTech;
import com.retrotech.client.gen.CourierMesh;
import com.retrotech.registry.ModBlockEntities;
import com.retrotech.registry.ModEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = RetroTech.MODID, value = Dist.CLIENT)   // шина выбирается по типу события
public final class ClientModEvents {
    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.COMPUTER.get(), ComputerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PARCEL.get(), ParcelRenderer::new);
        event.registerEntityRenderer(ModEntities.COURIER.get(), CourierRenderer::new);
        event.registerEntityRenderer(ModEntities.PICTURE.get(), com.retrotech.client.jigsaw.PictureRenderer::new);
    }

    @SubscribeEvent
    public static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CourierModel.LAYER, CourierMesh::create);
    }

    /** Компьютер — своя форма вместо коробок: запекается в чанк, как обычная модель. */
    @SubscribeEvent
    public static void onLoaders(net.neoforged.neoforge.client.event.ModelEvent.RegisterGeometryLoaders event) {
        event.register(com.retrotech.client.mesh.MeshModel.ID, new com.retrotech.client.mesh.MeshModel.Loader());
    }

    /** Телефон рисуется кодом: 3D-модель с раскрывающейся крышкой и живым экраном. */
    @SubscribeEvent
    public static void onClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            private com.retrotech.client.phone.PhoneRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new com.retrotech.client.phone.PhoneRenderer();
                return renderer;
            }
        }, com.retrotech.registry.ModItems.PHONES.stream().map(h -> h.get()).toArray(net.minecraft.world.item.Item[]::new));
        // фотоаппарат: 3D-модель кодом; пока в него смотрят — держат двумя руками у лица
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            private com.retrotech.client.camera.CameraRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new com.retrotech.client.camera.CameraRenderer();
                return renderer;
            }

            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.InteractionHand hand, net.minecraft.world.item.ItemStack stack) {
                if (entity.isUsingItem() && entity.getUsedItemHand() == hand) return net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD;
                return null;
            }
        }, com.retrotech.registry.ModItems.CAMERAS.stream().map(h -> h.get()).toArray(net.minecraft.world.item.Item[]::new));
        // собранный пазл показывает в инвентаре свою картинку
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            private com.retrotech.client.jigsaw.PictureRenderer.Hand renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new com.retrotech.client.jigsaw.PictureRenderer.Hand();
                return renderer;
            }
        }, com.retrotech.registry.ModItems.PICTURE.get());
    }

    private ClientModEvents() {}
}
