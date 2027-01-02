package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.Orchestra;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.item.InstrumentItem;
import com.soundgarden.net.Net;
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
@Mod(value = Soundgarden.ID, dist = Dist.CLIENT)
public final class ClientSetup {
    public ClientSetup(IEventBus bus, ModContainer mod) {
        mod.registerConfig(ModConfig.Type.CLIENT, DrumHints.CONFIG);
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(Soundgarden.PERSON.get(), PersonRenderer::new);
            e.registerEntityRenderer(Soundgarden.DRUM_KIT.get(), DrumKitRenderer::new);
            e.registerEntityRenderer(Soundgarden.DRUM_KIT_BIG.get(), DrumKitRenderer::new);
            if (Orchestra.here) {
                Orchestra.STANDS.forEach(t -> e.registerEntityRenderer(t.get(), StandRenderer::new));
                e.registerBlockEntityRenderer(Orchestra.PODIUM_BE.get(), PodiumRenderer::new);
            }
            e.registerBlockEntityRenderer(Soundgarden.RACK_BE.get(), RackRenderer::new);
            e.registerBlockEntityRenderer(Soundgarden.GEAR_BE.get(), SpotRenderer::new);
            e.registerBlockEntityRenderer(Soundgarden.SPEAKER_BE.get(), SpeakerRenderer::new);
            e.registerBlockEntityRenderer(Soundgarden.STUDIO_BE.get(), StudioRenderer::new);
        });
        bus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model m : e.getSkins()) if (e.getSkin(m) instanceof PlayerRenderer r) r.addLayer(new InstrumentLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>(r));
        });
        bus.addListener((ModelEvent.RegisterAdditional e) -> Baked.parts().forEach(n -> e.register(Baked.id(n))));

        bus.addListener((ModelEvent.BakingCompleted e) -> Baked.clear());
        bus.addListener(Puffs::register);
        bus.addListener((net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent e) -> Band.forget());

        InstrumentItem.pickUp = Jam::pickUp;
        com.soundgarden.block.GearBlockEntity.CLIENT_TICK = Lights::tick;
        Net.onStance = s -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && s.who() == mc.player.getId()) {
                if (s.inst() < 0) Jam.refused();
            } else Band.stance(s.who(), s.inst(), s.real());
        };
        Net.onStrike = Band::remote;
        Net.onTrick = Tricks::remote;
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
            Tricks.frame();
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
            Tricks.clear();
            Puffs.clear();
            Library.clear();
            DeskBlockEntity.CLIENT.clear();
            com.soundgarden.block.StudioBlockEntity.CLIENT.clear();
        });
        game.addListener((ClientPlayerNetworkEvent.Clone e) -> {
            Jam.clear();
            Puffs.clear();
        });
    }
}
