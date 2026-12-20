package com.cash.client;

import com.cash.Cash;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = Cash.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AtmClientSetup {
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Cash.ATM_BE.get(), AtmRenderer::new);
    }

    private AtmClientSetup() {}
}
