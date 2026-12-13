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

    private ClientModEvents() {}
}
