package com.retrotech.client;

import com.retrotech.RetroTech;
import com.retrotech.registry.ModBlockEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = RetroTech.MODID, value = Dist.CLIENT)   // шина выбирается по типу события
public final class ClientModEvents {
    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.COMPUTER.get(), ComputerRenderer::new);
    }

    private ClientModEvents() {}
}
