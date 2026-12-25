package com.marshrut.client;

import com.marshrut.Marshrut;
import com.marshrut.block.StopSignBlock;
import com.marshrut.client.mesh.Mesh;
import com.marshrut.client.mesh.MeshModel;
import com.marshrut.client.mesh.RailModel;
import com.marshrut.item.TicketData;
import com.marshrut.item.TicketItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

@SuppressWarnings("removal")                                             // старым версиям NeoForge нужно явное указание
@EventBusSubscriber(modid = Marshrut.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    @SubscribeEvent
    public static void models(ModelEvent.RegisterGeometryLoaders e) { 
        e.register(MeshModel.ID, new MeshModel.Loader());
        e.register(RailModel.ID, new RailModel.Loader());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Marshrut.BUS.get(), BusRenderer::new);
        e.registerEntityRenderer(Marshrut.TAXI.get(), TaxiRenderer::new);
        e.registerEntityRenderer(Marshrut.TRAIN.get(), TrainRenderer::new);
        e.registerBlockEntityRenderer(Marshrut.PLACE_BE.get(), PlaceRenderer::new);
        e.registerBlockEntityRenderer(Marshrut.STOP_BE.get(), SignRenderer::new);
        e.registerBlockEntityRenderer(Marshrut.KIOSK_BE.get(), KioskRenderer::new);
    }

    @SubscribeEvent
    public static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, i) -> i == 0 ? StopSignBlock.tint(state, level, pos) : -1, Marshrut.STOP_SIGN.get(), Marshrut.METRO_SIGN.get());
    }

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item e) {
        e.register((stack, i) -> i == 0 ? 0xFF000000 | Marshrut.COLORS[0] : -1, Marshrut.STOP_SIGN_ITEM.get(), Marshrut.METRO_SIGN_ITEM.get());
        e.register((stack, i) -> {
            TicketData d = TicketItem.data(stack);
            return i == 1 ? 0xFF000000 | Marshrut.color(d == null ? 0 : d.color()) : -1;
        }, Marshrut.TICKET.get());
    }

    @SubscribeEvent
    public static void atlas(TextureAtlasStitchedEvent e) { Mesh.forget(); }

    private ClientSetup() {}
}
