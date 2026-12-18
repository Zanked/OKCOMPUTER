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
    }

    @SubscribeEvent
    public static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CourierModel.LAYER, CourierMesh::create);
    }

    /** Телефон рисуется кодом: 3D-модель из Blender с раскрывающейся крышкой и живым экраном. */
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
    }

    private ClientModEvents() {}
}
