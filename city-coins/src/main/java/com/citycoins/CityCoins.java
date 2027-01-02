package com.citycoins;

import com.citycoins.bank.AtmNet;
import com.citycoins.bank.AtmServer;
import com.citycoins.bank.CardData;
import com.citycoins.block.AtmBlock;
import com.citycoins.block.AtmBlockEntity;
import com.citycoins.block.VendingBlock;
import com.citycoins.block.VendingBlockEntity;
import com.citycoins.item.MoneyItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Деньги: купюры $1–$100, монеты 1¢–$1 и банковские карточки. Немного граней, мелочи нарисованы на них
 * (см. tools/machines). Всё меняется на всё по рецептам обмена, номинал и сумма стопки видны в подсказке.
 */
@Mod(CityCoins.MODID)
public class CityCoins {
    public static final String MODID = "city_coins";
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    /** Владелец карты (после активации в банкомате). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CardData>> CARD_DATA = COMPONENTS.registerComponentType("card",
            b -> b.persistent(CardData.CODEC).networkSynchronized(CardData.STREAM));
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /** Всё, что лежит во вкладке, по возрастанию номинала: монеты, купюры, карточки. */
    public static final List<DeferredItem<Item>> ALL = new ArrayList<>();
    /** Только деньги (без карточек), по возрастанию номинала. */
    public static final List<DeferredItem<Item>> MONEY = new ArrayList<>();
    /** Банкоматы пяти расцветок и их предметы. */
    public static final List<DeferredBlock<AtmBlock>> ATMS = new ArrayList<>();
    public static final List<DeferredItem<BlockItem>> ATM_ITEMS = new ArrayList<>();

    private static DeferredItem<Item> money(String name, long cents) {
        DeferredItem<Item> i = ITEMS.register(name, () -> new MoneyItem(new Item.Properties(), cents));
        ALL.add(i);
        MONEY.add(i);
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
    public static final DeferredItem<Item> BILL_1 = money("bill_1", 100);
    public static final DeferredItem<Item> BILL_5 = money("bill_5", 500);
    public static final DeferredItem<Item> BILL_10 = money("bill_10", 1000);
    public static final DeferredItem<Item> BILL_20 = money("bill_20", 2000);
    public static final DeferredItem<Item> BILL_50 = money("bill_50", 5000);
    public static final DeferredItem<Item> BILL_100 = money("bill_100", 10000);
    public static final DeferredItem<Item> CARD_CLASSIC = card("card_classic");
    public static final DeferredItem<Item> CARD_GOLD = card("card_gold");
    public static final DeferredItem<Item> CARD_BLACK = card("card_black");
    public static final DeferredItem<Item> CARD_SAKURA = card("card_sakura");

    /** Торговые автоматы пяти расцветок. */
    public static final List<DeferredBlock<VendingBlock>> VENDING = new ArrayList<>();
    public static final List<DeferredItem<BlockItem>> VENDING_ITEMS = new ArrayList<>();

    private static void vending(String color, MapColor map) {
        DeferredBlock<VendingBlock> b = BLOCKS.register("vending_" + color, () -> new VendingBlock(BlockBehaviour.Properties.of()
                .mapColor(map).strength(2.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
        VENDING.add(b);
        VENDING_ITEMS.add(ITEMS.registerSimpleBlockItem("vending_" + color, b));
    }

    private static DeferredBlock<AtmBlock> atm(String color, MapColor map) {
        DeferredBlock<AtmBlock> b = BLOCKS.register("atm_" + color, () -> new AtmBlock(BlockBehaviour.Properties.of()
                .mapColor(map).strength(2.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
        ATMS.add(b);
        ATM_ITEMS.add(ITEMS.registerSimpleBlockItem("atm_" + color, b));
        return b;
    }

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AtmBlockEntity>> ATM_BE = BLOCK_ENTITIES.register("atm",
            () -> BlockEntityType.Builder.of(AtmBlockEntity::new, ATMS.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VendingBlockEntity>> VENDING_BE = BLOCK_ENTITIES.register("vending",
            () -> BlockEntityType.Builder.of(VendingBlockEntity::new, VENDING.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    static {
        atm("cream", MapColor.SAND);
        atm("honey", MapColor.COLOR_YELLOW);
        atm("sky", MapColor.COLOR_LIGHT_BLUE);
        atm("sakura", MapColor.COLOR_PINK);
        atm("mint", MapColor.COLOR_CYAN);
        vending("cream", MapColor.SAND);
        vending("honey", MapColor.COLOR_YELLOW);
        vending("sky", MapColor.COLOR_LIGHT_BLUE);
        vending("sakura", MapColor.COLOR_RED);
        vending("mint", MapColor.COLOR_CYAN);
        TABS.register("money", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.city_coins.money"))
                .icon(() -> new ItemStack(BILL_100.get()))
                .displayItems((params, out) -> {
                    ALL.forEach(i -> out.accept(i.get()));
                    ATM_ITEMS.forEach(i -> out.accept(i.get()));
                    VENDING_ITEMS.forEach(i -> out.accept(i.get()));
                })
                .build());
    }

    public CityCoins(IEventBus modBus) {
        Legacy.alias(ITEMS, BLOCKS, COMPONENTS, BLOCK_ENTITIES, TABS);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> Legacy.data(e.getServer(), "cash_bank", "city_coins_bank"));
        ITEMS.register(modBus);
        BLOCKS.register(modBus);
        COMPONENTS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        modBus.addListener(AtmNet::register);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> AtmServer.forget(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(com.citycoins.bank.Fx::tick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> com.citycoins.bank.Fx.finish());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> com.citycoins.bank.Fx.clear());
    }
}
