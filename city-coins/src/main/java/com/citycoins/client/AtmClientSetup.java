package com.citycoins.client;

import com.citycoins.CityCoins;
import com.citycoins.client.mesh.CashModel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

@EventBusSubscriber(modid = CityCoins.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AtmClientSetup {
    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CityCoins.ATM_BE.get(), AtmRenderer::new);
        event.registerBlockEntityRenderer(CityCoins.VENDING_BE.get(), VendingRenderer::new);
    }

    @SubscribeEvent
    public static void models(ModelEvent.RegisterGeometryLoaders event) {
        event.register(CashModel.ID, new CashModel.Loader());
    }

    /** Краски предметов нужны, чтобы зелья и броня на полках автомата были своего цвета. */
    @SubscribeEvent
    public static void colors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        com.citycoins.client.mesh.Goods.colors = event.getItemColors();
    }

    private AtmClientSetup() {}
}
