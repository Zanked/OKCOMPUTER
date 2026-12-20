package com.cash;

import com.cash.bank.AtmNet;
import com.cash.bank.AtmServer;
import com.cash.bank.CardData;
import com.cash.block.AtmBlock;
import com.cash.block.AtmBlockEntity;
import com.cash.block.VendingBlock;
import com.cash.block.VendingBlockEntity;
import com.cash.item.SodaItem;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import com.cash.item.MoneyItem;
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
 * Деньги: купюры $1–$100, монеты 1¢–$1 и три банковские карточки. Модели lowpoly, текстуры 32x, размеры как в жизни
 * (см. tools/gen_cash.py). Всё меняется на всё по рецептам обмена, номинал и сумма стопки видны в подсказке.
 */
@Mod(Cash.MODID)
public class Cash {
    public static final String MODID = "cash";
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
    /** Банкоматы четырёх расцветок и их предметы. */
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

    /** Торговые автоматы четырёх расцветок и газировка из них. */
    public static final List<DeferredBlock<VendingBlock>> VENDING = new ArrayList<>();
    public static final List<DeferredItem<BlockItem>> VENDING_ITEMS = new ArrayList<>();
    public static final List<DeferredItem<Item>> SODAS = new ArrayList<>();

    private static void vending(String color, MapColor map) {
        DeferredBlock<VendingBlock> b = BLOCKS.register("vending_" + color, () -> new VendingBlock(BlockBehaviour.Properties.of()
                .mapColor(map).strength(2.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
        VENDING.add(b);
        VENDING_ITEMS.add(ITEMS.registerSimpleBlockItem("vending_" + color, b));
    }

    private static void soda(String flavor) {
        SODAS.add(ITEMS.register("soda_" + flavor, () -> new SodaItem(new Item.Properties().stacksTo(16).food(new FoodProperties.Builder()
                .nutrition(2).saturationModifier(0.3F).alwaysEdible().fast()
                .effect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 0), 1.0F).build()))));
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
        vending("cream", MapColor.SAND);
        vending("honey", MapColor.COLOR_YELLOW);
        vending("sky", MapColor.COLOR_LIGHT_BLUE);
        vending("sakura", MapColor.COLOR_PINK);
        for (String f : new String[] {"cherry", "lime", "berry", "orange"}) soda(f);
        TABS.register("money", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.cash.money"))
                .icon(() -> new ItemStack(BILL_100.get()))
                .displayItems((params, out) -> {
                    ALL.forEach(i -> out.accept(i.get()));
                    ATM_ITEMS.forEach(i -> out.accept(i.get()));
                    VENDING_ITEMS.forEach(i -> out.accept(i.get()));
                    SODAS.forEach(i -> out.accept(i.get()));
                })
                .build());
    }

    public Cash(IEventBus modBus) {
        ITEMS.register(modBus);
        BLOCKS.register(modBus);
        COMPONENTS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        modBus.addListener(AtmNet::register);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> AtmServer.forget(e.getEntity().getUUID()));
    }
}
