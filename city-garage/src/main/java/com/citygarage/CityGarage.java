package com.citygarage;

import com.citygarage.block.PumpBlock;
import com.citygarage.block.PumpBlockEntity;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.TrunkMenu;
import com.citygarage.item.CarItem;
import com.citygarage.net.Net;
import com.citygarage.radio.Relay;
import com.mojang.serialization.Codec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Гараж: машина, которой управляет игрок, с дверями, багажником и радио, которое слышат все вокруг. */
@Mod(CityGarage.ID)
public final class CityGarage {
    public static final String ID = "city_garage";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final Map<Kind, DeferredHolder<EntityType<?>, EntityType<CarEntity>>> CARS = new EnumMap<>(Kind.class);
    public static final Map<Kind, DeferredItem<Item>> CAR_ITEMS = new EnumMap<>(Kind.class);
    public static final DeferredRegister.DataComponents DATA = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    /** Расцветка: номер красителя. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PAINT = DATA.registerComponentType("paint", b -> b.persistent(Codec.intRange(0, 15)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** Сколько бензина осталось в баке, доля. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> FUEL = DATA.registerComponentType("fuel", b -> b.persistent(Codec.floatRange(0, 1)).networkSynchronized(ByteBufCodecs.FLOAT));
    /** Бензоколонка четырёх цветов; первая — та же, что была раньше. */
    public static final java.util.List<DeferredBlock<PumpBlock>> PUMPS = java.util.List.of(pump("pump", com.citygarage.item.Paint.RED), pump("pump_yellow", com.citygarage.item.Paint.YELLOW), pump("pump_blue", com.citygarage.item.Paint.SKY), pump("pump_mint", com.citygarage.item.Paint.MINT));
    public static final java.util.List<DeferredItem<BlockItem>> PUMP_ITEMS = PUMPS.stream().map(ITEMS::registerSimpleBlockItem).toList();
    public static final DeferredItem<BlockItem> PUMP_ITEM = PUMP_ITEMS.get(0);
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PumpBlockEntity>> PUMP_ENTITY = BLOCK_ENTITIES.register("pump", () -> BlockEntityType.Builder.of(PumpBlockEntity::new, PUMPS.stream().map(DeferredBlock::get).toArray(PumpBlock[]::new)).build(null));

    private static DeferredBlock<PumpBlock> pump(String name, int paint) {
        return BLOCKS.registerBlock(name, p -> new PumpBlock(p, paint), BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(2.5F, 6).sound(SoundType.METAL)
                .requiresCorrectToolForDrops().noOcclusion().pushReaction(PushReaction.BLOCK).lightLevel(s -> s.getValue(PumpBlock.HALF) == DoubleBlockHalf.UPPER ? 11 : 0));
    }

    public static final DeferredHolder<MenuType<?>, MenuType<TrunkMenu>> TRUNK = MENUS.register("trunk", () -> new MenuType<>(TrunkMenu::new, FeatureFlags.DEFAULT_FLAGS)),
            BASKET = MENUS.register("basket", () -> new MenuType<>(TrunkMenu::basket, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE = sound("engine"), ENGINE_HIGH = sound("engine_high"), START = sound("start"), SKID = sound("skid"),
            CRASH = sound("crash"), HORN = sound("horn"), DOOR_OPEN = sound("door_open"), DOOR_CLOSE = sound("door_close"), TRUNK_OPEN = sound("trunk_open"),
            TRUNK_CLOSE = sound("trunk_close"), RADIO_ON = sound("radio_on"), TAP = sound("tap"), BELL = sound("bell"), MOTORCYCLE = sound("motorcycle"), MOTORCYCLE_HIGH = sound("motorcycle_high"), MOTORCYCLE_START = sound("motorcycle_start"),
            ROLL = sound("roll"), CLICKS = sound("clicks"), CHAIN = sound("chain"), SQUEAK = sound("squeak"), STAND = sound("stand"),
            PUMP_TAKE = sound("pump_take"), PUMP_PLUG = sound("pump_plug"), PUMP_RUN = sound("pump_run"), PUMP_STOP = sound("pump_stop"), SPUTTER = sound("sputter"),
            GATE_ON = sound("gate_on"), GATE_PASS = sound("gate_pass"), GATE_OFF = sound("gate_off"), GONE = sound("gone");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    static {
        for (Kind k : Kind.values()) {
            CARS.put(k, ENTITIES.register(k.id, () -> EntityType.Builder.<CarEntity>of(CarEntity::new, MobCategory.MISC)
                    .fireImmune().sized((float) k.body.wide() * 2 - 0.1F, (float) k.body.high()).eyeHeight(1.1F).clientTrackingRange(10).updateInterval(2).setShouldReceiveVelocityUpdates(false).build(ID + ":" + k.id)));
            CAR_ITEMS.put(k, ITEMS.register(k.id, () -> new CarItem(new Item.Properties().stacksTo(1), k)));
        }
        String[][] was = {{"bumblebee", "shmel"}, {"bison", "bizon"}, {"bicycle", "velo"}, {"motorcycle", "moto"}};
        for (String[] w : was) {
            ENTITIES.addAlias(Legacy.old(w[1]), id(w[0]));
            ITEMS.addAlias(Legacy.old(w[1]), id(w[0]));
        }
        for (String old : new String[]{"flamingo", "vishenka", "baron"}) {      // машины прошлых версий становятся «Шмелём»: багажник, бак и радио целы
            ENTITIES.addAlias(Legacy.old(old), id("bumblebee"));
            ITEMS.addAlias(Legacy.old(old), id("bumblebee"));
        }
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.city_garage")).icon(() -> CAR_ITEMS.get(Kind.BUMBLEBEE).get().getDefaultInstance())
                .displayItems((params, out) -> {
                    for (Kind k : Kind.values()) for (int i : com.citygarage.item.Paint.all(k)) out.accept(CarItem.of(k, i));
                    for (var i : PUMP_ITEMS) out.accept(i.get());
                }).build());
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    public CityGarage(IEventBus bus) {
        Legacy.alias(DATA, BLOCKS, BLOCK_ENTITIES, ITEMS, ENTITIES, SOUNDS, MENUS, TABS);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Legacy.keys("key.garage.", "key.city_garage.");
        DATA.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
        NeoForge.EVENT_BUS.register(Relay.class);
    }
}
