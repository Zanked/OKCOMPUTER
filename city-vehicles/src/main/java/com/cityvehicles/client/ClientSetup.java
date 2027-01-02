package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.StopSignBlock;
import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.client.mesh.MeshModel;
import com.cityvehicles.client.mesh.RailModel;
import com.cityvehicles.item.TicketData;
import com.cityvehicles.item.TicketItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

@SuppressWarnings("removal")                                             // старым версиям NeoForge нужно явное указание
@EventBusSubscriber(modid = CityVehicles.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    @SubscribeEvent
    public static void models(ModelEvent.RegisterGeometryLoaders e) { 
        e.register(MeshModel.ID, new MeshModel.Loader());
        e.register(RailModel.ID, new RailModel.Loader());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(CityVehicles.BUS.get(), BusRenderer::new);
        e.registerEntityRenderer(CityVehicles.TAXI.get(), TaxiRenderer::new);
        e.registerEntityRenderer(CityVehicles.TRAIN.get(), TrainRenderer::new);
        e.registerBlockEntityRenderer(CityVehicles.PLACE_BE.get(), PlaceRenderer::new);
        e.registerBlockEntityRenderer(CityVehicles.STOP_BE.get(), SignRenderer::new);
        e.registerBlockEntityRenderer(CityVehicles.KIOSK_BE.get(), KioskRenderer::new);
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, i) -> i == 0 ? StopSignBlock.tint(state, level, pos) : -1, CityVehicles.STOP_SIGN.get(), CityVehicles.METRO_SIGN.get());
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((stack, i) -> i == 0 ? 0xFF000000 | CityVehicles.COLORS[0] : -1, CityVehicles.STOP_SIGN_ITEM.get(), CityVehicles.METRO_SIGN_ITEM.get());
        e.register((stack, i) -> {
            TicketData d = TicketItem.data(stack);
            return i == 0 ? 0xFF000000 | CityVehicles.color(d == null ? 0 : d.color()) : -1;
        }, CityVehicles.TICKET.get());
    }

    @SubscribeEvent
    public static void atlas(TextureAtlasStitchedEvent e) { Mesh.forget(); }

    private ClientSetup() {}
}
