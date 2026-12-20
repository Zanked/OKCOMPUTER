package com.cash;

import com.cash.item.MoneyItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Деньги: купюры $1–$100, монеты 1¢–$1 и три банковские карточки. Модели lowpoly, текстуры 32x, размеры как в жизни
 * (см. tools/gen_cash.py). Всё меняется на всё по рецептам обмена, номинал и сумма стопки видны в подсказке.
 */
@Mod(Cash.MODID)
public class Cash {
    public static final String MODID = "cash";
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /** Всё, что лежит во вкладке, по возрастанию номинала: монеты, купюры, карточки. */
    public static final List<DeferredItem<Item>> ALL = new ArrayList<>();

    private static DeferredItem<Item> money(String name, long cents) {
        DeferredItem<Item> i = ITEMS.register(name, () -> new MoneyItem(new Item.Properties(), cents));
        ALL.add(i);
        return i;
    }

    private static DeferredItem<Item> card(String name) {
        DeferredItem<Item> i = ITEMS.register(name, () -> new MoneyItem(new Item.Properties().stacksTo(1), 0));
        ALL.add(i);
        return i;
    }

    public static final DeferredItem<Item> COIN_1C = money("coin_1c", 1);
    public static final DeferredItem<Item> COIN_5C = money("coin_5c", 5);
    public static final DeferredItem<Item> COIN_10C = money("coin_10c", 10);
    public static final DeferredItem<Item> COIN_25C = money("coin_25c", 25);
    public static final DeferredItem<Item> COIN_1D = money("coin_1d", 100);
    public static final DeferredItem<Item> BILL_1 = money("bill_1", 100);
    public static final DeferredItem<Item> BILL_5 = money("bill_5", 500);
    public static final DeferredItem<Item> BILL_10 = money("bill_10", 1000);
    public static final DeferredItem<Item> BILL_20 = money("bill_20", 2000);
    public static final DeferredItem<Item> BILL_50 = money("bill_50", 5000);
    public static final DeferredItem<Item> BILL_100 = money("bill_100", 10000);
    public static final DeferredItem<Item> CARD_CLASSIC = card("card_classic");
    public static final DeferredItem<Item> CARD_GOLD = card("card_gold");
    public static final DeferredItem<Item> CARD_BLACK = card("card_black");

    static {
        TABS.register("money", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.cash.money"))
                .icon(() -> new ItemStack(BILL_100.get()))
                .displayItems((params, out) -> ALL.forEach(i -> out.accept(i.get())))
                .build());
    }

    public Cash(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
