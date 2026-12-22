package com.retrotech.games.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import com.retrotech.api.OsAddons;
import com.retrotech.games.RetroGames;
import com.retrotech.games.Scores;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** Клиентская половина аддона: магазин игр в ParanoidOS и программы с дисков. */
@Mod(value = RetroGames.MODID, dist = Dist.CLIENT)
public class RetroGamesClient {
    public RetroGamesClient(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(RetroGamesClient::addons));
        modBus.addListener(RetroGamesClient::shaders);
    }

    /** Туман и изгиб дороги в «Котике-курьере» и «Кото-ралли». */
    private static void shaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), RetroGames.id("road"), DefaultVertexFormat.POSITION_TEX), s -> GlStage.road = s);
        } catch (IOException x) {                                // без него игра всё равно идёт, просто без тумана
            GlStage.road = null;
            LogUtils.getLogger().warn("retrotech_games: no road shader", x);
        }
    }

    private static void addons() {
        OsAddons.app(new OsAddons.App("games", GamesArt.APP, GamesApp::new));
        program(RetroGames.CAKES, 0, com.retrotech.games.cakes.Game::new);
        program(RetroGames.LIDS, 1, com.retrotech.games.lids.Game::new);
        program(RetroGames.GRANNY, 2, com.retrotech.games.granny.Game::new);
        program(RetroGames.COURIER, 3, com.retrotech.games.courier.Game::new);
        program(RetroGames.BOMBERS, 4, com.retrotech.games.bombers.Game::new);
        program(RetroGames.RACE, 5, com.retrotech.games.race.Game::new);
        program(RetroGames.TOWER, 6, com.retrotech.games.tower.Game::new);
        program(RetroGames.PINBALL, 7, com.retrotech.games.pinball.Game::new);
    }

    /** Программа с диска; art — номер игры в картинках магазина. */
    private static void program(String id, int art, GameProgram.Maker maker) {
        OsAddons.program(new OsAddons.Program(id, "retrotech_games." + id + ".name", "retrotech_games." + id + ".info", GamesArt.DISC[art], GamesArt.cover(art),
                disc -> Scores.of(disc).top().stream().findFirst().map(s -> I18n.get("retrotech_games.disc.best", s.coins(), s.name())).orElse(""), os -> new GameProgram(os, id, maker)));
    }
}
