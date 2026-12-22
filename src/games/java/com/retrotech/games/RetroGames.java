package com.retrotech.games;

import com.retrotech.delivery.Order;
import com.retrotech.registry.ModTabs;
import com.retrotech.shop.Catalog;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Аддон «Игры»: дискеты с играми, которые покупают в магазине игр на компьютере (везёт котик-курьер) и вставляют в
 * дисковод. Ставится по желанию: основной мод без него работает как обычно.
 */
@Mod(RetroGames.MODID)
public class RetroGames {
    public static final String MODID = "retrotech_games";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);

    /** Рекорды записаны на самом диске: его можно подарить или унести на другой компьютер вместе с ними. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Scores>> SCORES = COMPONENTS.registerComponentType("scores",
            b -> b.persistent(Scores.CODEC).networkSynchronized(Scores.STREAM_CODEC));

    /** Номера игр на дисках. */
    public static final String CAKES = "cakes", LIDS = "lids", GRANNY = "granny", COURIER = "courier", BOMBERS = "bombers", RACE = "race", TOWER = "tower", PINBALL = "pinball";
    public static final DeferredItem<DiscItem> DISC_CAKES = disc(CAKES, 0xF7A9C6), DISC_LIDS = disc(LIDS, 0x9A86E0), DISC_GRANNY = disc(GRANNY, 0x7CC8B4), DISC_COURIER = disc(COURIER, 0x5C8CE8),
            DISC_BOMBERS = disc(BOMBERS, 0xF7B04A), DISC_RACE = disc(RACE, 0xF25A62),
            DISC_TOWER = disc(TOWER, 0xF28A5C), DISC_PINBALL = disc(PINBALL, 0x4A6CE0);

    /** Номера товаров в магазине (меняться не должны: их помнят заказы в сохранениях). */
    public static final int GOODS_CAKES = Catalog.EXTRA_FROM, GOODS_LIDS = GOODS_CAKES + 1, GOODS_GRANNY = GOODS_CAKES + 2, GOODS_COURIER = GOODS_CAKES + 3, GOODS_BOMBERS = GOODS_CAKES + 4, GOODS_RACE = GOODS_CAKES + 5,
            GOODS_TOWER = GOODS_CAKES + 6, GOODS_PINBALL = GOODS_CAKES + 7;

    public RetroGames(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(RetroGames::goods));
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            SaveScore.register(e.registrar("2"));
            BombersNet.register(e.registrar("2"));
            RaceNet.register(e.registrar("2"));
            TowerNet.register(e.registrar("2").optional());
        });
        BombersNet.events();
        RaceNet.events();
        TowerNet.events();
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (!e.getTabKey().equals(ModTabs.MAIN.getKey())) return;
            e.accept(DISC_CAKES.get());
            e.accept(DISC_LIDS.get());
            e.accept(DISC_GRANNY.get());
            e.accept(DISC_COURIER.get());
            e.accept(DISC_BOMBERS.get());
            e.accept(DISC_RACE.get());
            e.accept(DISC_TOWER.get());
            e.accept(DISC_PINBALL.get());
        });
    }

    /** Товары магазина игр: один и тот же список на клиенте и сервере. */
    private static void goods() {
        Catalog.extend(new Catalog.Entry(GOODS_CAKES, "disc_cakes", DISC_CAKES.get(), 1, 3, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_LIDS, "disc_lids", DISC_LIDS.get(), 1, 3, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_GRANNY, "disc_granny", DISC_GRANNY.get(), 1, 3, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_COURIER, "disc_courier", DISC_COURIER.get(), 1, 4, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_BOMBERS, "disc_bombers", DISC_BOMBERS.get(), 1, 5, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_RACE, "disc_race", DISC_RACE.get(), 1, 5, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_TOWER, "disc_tower", DISC_TOWER.get(), 1, 4, Catalog.EMERALD), Order.GAMES);
        Catalog.extend(new Catalog.Entry(GOODS_PINBALL, "disc_pinball", DISC_PINBALL.get(), 1, 4, Catalog.EMERALD), Order.GAMES);
    }

    private static DeferredItem<DiscItem> disc(String game, int shell) {
        return ITEMS.register("disc_" + game, () -> new DiscItem(game, shell, new Item.Properties().stacksTo(1)));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
