package com.retrotech.games.client;

import com.retrotech.api.OsAddons;
import com.retrotech.games.RetroGames;
import com.retrotech.games.Scores;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Клиентская половина аддона: магазин игр в ParanoidOS и программы с дисков. */
@Mod(value = RetroGames.MODID, dist = Dist.CLIENT)
public class RetroGamesClient {
    public RetroGamesClient(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(RetroGamesClient::addons));
    }

    private static void addons() {
        OsAddons.app(new OsAddons.App("games", GamesArt.APP, GamesApp::new));
        program(RetroGames.CAKES, 0, com.retrotech.games.cakes.Game::new);
        program(RetroGames.LIDS, 1, com.retrotech.games.lids.Game::new);
        program(RetroGames.GRANNY, 2, com.retrotech.games.granny.Game::new);
    }

    /** Программа с диска; art — номер игры в картинках магазина. */
    private static void program(String id, int art, GameProgram.Maker maker) {
        OsAddons.program(new OsAddons.Program(id, "retrotech_games." + id + ".name", "retrotech_games." + id + ".info", GamesArt.DISC[art], GamesArt.cover(art),
                disc -> Scores.of(disc).top().stream().findFirst().map(s -> I18n.get("retrotech_games.disc.best", s.coins(), s.name())).orElse(""), os -> new GameProgram(os, id, maker)));
    }
}
