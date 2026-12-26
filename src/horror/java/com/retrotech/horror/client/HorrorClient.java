package com.retrotech.horror.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import com.retrotech.api.OsAddons;
import com.retrotech.client.os.Sprite;
import com.retrotech.horror.DiscItem;
import com.retrotech.horror.HorrorMod;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Клиентская половина: программа с диска и всё, что начинается после неё. */
@Mod(value = HorrorMod.MODID, dist = Dist.CLIENT)
public class HorrorClient {
    static final Haunt HAUNT = new Haunt();
    private static final int SHEET = 256;

    private static Sprite s(int u, int v, int w, int h) {
        return new Sprite(u, v, w, h, HorrorMod.id("textures/gui/horror.png"), SHEET);
    }

    public HorrorClient(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(HorrorClient::setup));
        modBus.addListener(HorrorClient::shaders);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> HAUNT.tick());
        NeoForge.EVENT_BUS.addListener(HAUNT.figure::stage);
    }

    private static void shaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), HorrorMod.id("house"), DefaultVertexFormat.POSITION_TEX), s -> Scene.shader = s);
        } catch (IOException x) {
            Scene.shader = null;
            LogUtils.getLogger().error("retrotech_horror: no house shader", x);
        }
    }

    private static void setup() {
        ItemProperties.register(HorrorMod.DISC.get(), HorrorMod.id("signed"), (stack, level, who, seed) -> DiscItem.owner(stack).isEmpty() ? 0 : 1);
        OsAddons.program(new OsAddons.Program(HorrorMod.GAME, "retrotech_horror.name", "retrotech_horror.info", s(140, 0, 28, 28), s(0, 0, 132, 88),
                disc -> DiscItem.owner(disc).isEmpty() ? "" : Game.tr("disc.note", DiscItem.owner(disc)), Game::new));
        OsAddons.glass(s(140, 0, 28, 28), s(140, 32, 28, 28));
        HAUNT.plug();
    }
}
