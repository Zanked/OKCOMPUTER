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
    public static final String CAKES = "cakes";
    public static final DeferredItem<DiscItem> DISC_CAKES = ITEMS.register("disc_cakes", () -> new DiscItem(CAKES, 0xF7A9C6, new Item.Properties().stacksTo(1)));

    /** Номера товаров в магазине (меняться не должны: их помнят заказы в сохранениях). */
    public static final int GOODS_CAKES = Catalog.EXTRA_FROM;

    public RetroGames(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(RetroGames::goods));
        modBus.addListener((RegisterPayloadHandlersEvent e) -> SaveScore.register(e.registrar("1")));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey().equals(ModTabs.MAIN.getKey())) e.accept(DISC_CAKES.get());
        });
    }

    /** Товары магазина игр: один и тот же список на клиенте и сервере. */
    private static void goods() {
        Catalog.extend(new Catalog.Entry(GOODS_CAKES, "disc_cakes", DISC_CAKES.get(), 1, 3, Catalog.EMERALD), Order.GAMES);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
