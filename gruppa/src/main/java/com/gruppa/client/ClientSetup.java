package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.Orchestra;
import com.gruppa.block.DeskBlockEntity;
import com.gruppa.item.InstrumentItem;
import com.gruppa.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Клиентская половина мода. */
@Mod(value = Gruppa.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    public ClientSetup(IEventBus bus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.CLIENT, DrumHints.CONFIG);
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(Gruppa.PERSON.get(), PersonRenderer::new);
            e.registerEntityRenderer(Gruppa.DRUM_KIT.get(), DrumKitRenderer::new);
            e.registerEntityRenderer(Gruppa.DRUM_KIT_BIG.get(), DrumKitRenderer::new);
            if (Orchestra.here) {
                Orchestra.STANDS.forEach(t -> e.registerEntityRenderer(t.get(), StandRenderer::new));
                e.registerBlockEntityRenderer(Orchestra.PULT_BE.get(), PultRenderer::new);
            }
            e.registerBlockEntityRenderer(Gruppa.RACK_BE.get(), RackRenderer::new);
            e.registerBlockEntityRenderer(Gruppa.GEAR_BE.get(), SpotRenderer::new);
            e.registerBlockEntityRenderer(Gruppa.SPEAKER_BE.get(), SpeakerRenderer::new);
            e.registerBlockEntityRenderer(Gruppa.STUDIO_BE.get(), StudioRenderer::new);
        });
        bus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> e.registerLayerDefinition(Knees.LAYER, Knees::mesh));
        bus.addListener((EntityRenderersEvent.AddLayers e) -> {
            Knees.bake(e.getEntityModels().bakeLayer(Knees.LAYER));
            for (PlayerSkin.Model m : e.getSkins()) if (e.getSkin(m) instanceof PlayerRenderer r) r.addLayer(new InstrumentLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>(r));
        });
        bus.addListener((ModelEvent.RegisterAdditional e) -> Baked.parts().forEach(n -> e.register(Baked.id(n))));

        bus.addListener((ModelEvent.BakingCompleted e) -> Baked.clear());
        bus.addListener(Puffs::register);
        bus.addListener((net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent e) -> Band.forget());

        InstrumentItem.pickUp = Jam::pickUp;
        com.gruppa.block.GearBlockEntity.CLIENT_TICK = Lights::tick;
        Net.onStance = s -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && s.who() == mc.player.getId()) {
                if (s.inst() < 0) Jam.refused();
            } else Band.stance(s.who(), s.inst(), s.real());
        };
        Net.onStrike = Band::remote;
        Net.onAsk = Library::answer;
        Net.onWant = Library::give;
        Net.onChunk = Library::take;
        DeskBlockEntity.OPEN = Shelf::open;

        var game = NeoForge.EVENT_BUS;
        game.addListener((RenderFrameEvent.Pre e) -> {
            float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            Jerks.frame();
            Jam.frame();
            Band.frame();
            Show.frame(pt);
            Tape.frame(pt);
            Crowd.frame();
        });
        game.addListener((ClientTickEvent.Post e) -> {
            Speakers.tick();
            Band.tick();
            Jam.tick();
            Crowd.tick();
            Lights.tick();
            Library.tick();
        });
        game.addListener(Jam::mouse);
        game.addListener(Jam::wheel);
        game.addListener(Jam::move);
        game.addListener(Jam::turn);
        game.addListener(Jam::screen);
        game.addListener(Jam::hud);
        game.addListener(FirstPerson::render);
        game.addListener(Glow::render);
        game.addListener((net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre e) -> {       // сидит на стуле — ниже
            e.getPoseStack().pushPose();
            e.getPoseStack().translate(0, -Play.drop(e.getEntity(), e.getPartialTick()), 0);
        });
        game.addListener((net.neoforged.neoforge.client.event.RenderPlayerEvent.Post e) -> e.getPoseStack().popPose());
        game.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            Jam.clear();
            Show.clear();
            Band.clear();
            Tape.clear();
            Lights.clear();
            Glow.clear();
            Speakers.clear();
            Crowd.clear();
            Puffs.clear();
            Library.clear();
            DeskBlockEntity.CLIENT.clear();
            com.gruppa.block.StudioBlockEntity.CLIENT.clear();
        });
        game.addListener((ClientPlayerNetworkEvent.Clone e) -> {
            Jam.clear();
            Puffs.clear();
        });
    }
}
