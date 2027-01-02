package com.cityvehicles;

import com.cityvehicles.block.KioskBlock;
import com.cityvehicles.block.KioskBlockEntity;
import com.cityvehicles.block.StopSignBlock;
import com.cityvehicles.block.StopSignBlockEntity;
import com.cityvehicles.block.PlaceSignBlock;
import com.cityvehicles.block.PlaceSignBlockEntity;
import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.entity.TaxiEntity;
import com.cityvehicles.entity.TrainEntity;
import com.cityvehicles.block.MetroKioskBlock;
import com.cityvehicles.block.MetroSignBlock;
import com.cityvehicles.rail.RailBlock;
import com.cityvehicles.rail.RailBlockEntity;
import com.cityvehicles.rail.RailItem;
import com.cityvehicles.item.RouteSheetItem;
import com.cityvehicles.item.TicketData;
import com.cityvehicles.item.TicketItem;
import com.cityvehicles.net.Net;
import com.cityvehicles.ride.Rides;
import com.cityvehicles.ride.Taxis;
import com.cityvehicles.world.Recorder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Транспорт: остановки, маршруты по записанной дороге, билеты в автомате и поездка на автобусе с камерами, как в кино.
 */
@Mod(CityVehicles.ID)
public final class CityVehicles {
    public static final String ID = "city_vehicles";
    /** Цвета маршрутов и остановок: голубой, мятный, красный, розовый, жёлтый, сиреневый. */
    public static final int[] COLORS = {0x74B0DE, 0x76C8B4, 0xEE8070, 0xF29EB8, 0xF6C45C, 0xAC96DE};
    /** Автобусов на всём сервере ровно столько, сколько здесь цветов: у каждого свой. */
    public static final int[] FLEET = {0, 1, 2, 4};

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TicketData>> TICKET_DATA = COMPONENTS.registerComponentType("ticket",
            b -> b.persistent(TicketData.CODEC).networkSynchronized(TicketData.STREAM));

    public static final DeferredBlock<StopSignBlock> STOP_SIGN = BLOCKS.register("stop_sign", () -> new StopSignBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<KioskBlock> KIOSK = BLOCKS.register("ticket_kiosk", () -> new KioskBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.QUARTZ).strength(2.5F, 6.0F).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 6)));
    public static final DeferredBlock<PlaceSignBlock> PLACE = BLOCKS.register("taxi_place", () -> new PlaceSignBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_YELLOW).strength(1.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<MetroSignBlock> METRO_SIGN = BLOCKS.register("metro_sign", () -> new MetroSignBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN).strength(1.5F, 6.0F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<MetroKioskBlock> METRO_KIOSK = BLOCKS.register("metro_kiosk", () -> new MetroKioskBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN).strength(2.5F, 6.0F).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 6)));
    public static final DeferredBlock<RailBlock> RAIL = BLOCKS.register("metro_rail", () -> new RailBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE).strength(0F, 6.0F).sound(SoundType.METAL).noOcclusion().forceSolidOn().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    public static final DeferredItem<RailItem> RAIL_ITEM = ITEMS.register("metro_rail", () -> new RailItem(new Item.Properties()));
    public static final DeferredItem<BlockItem> METRO_SIGN_ITEM = ITEMS.registerSimpleBlockItem("metro_sign", METRO_SIGN);
    public static final DeferredItem<BlockItem> METRO_KIOSK_ITEM = ITEMS.registerSimpleBlockItem("metro_kiosk", METRO_KIOSK);
    public static final DeferredItem<BlockItem> PLACE_ITEM = ITEMS.registerSimpleBlockItem("taxi_place", PLACE);
    public static final DeferredItem<BlockItem> STOP_SIGN_ITEM = ITEMS.registerSimpleBlockItem("stop_sign", STOP_SIGN);
    public static final DeferredItem<BlockItem> KIOSK_ITEM = ITEMS.registerSimpleBlockItem("ticket_kiosk", KIOSK);
    public static final DeferredItem<Item> TICKET = ITEMS.register("ticket", () -> new TicketItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> ROUTE_SHEET = ITEMS.register("route_sheet", () -> new RouteSheetItem(new Item.Properties().stacksTo(1)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StopSignBlockEntity>> STOP_BE = BLOCK_ENTITIES.register("stop_sign",
            () -> BlockEntityType.Builder.of(StopSignBlockEntity::new, STOP_SIGN.get(), METRO_SIGN.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KioskBlockEntity>> KIOSK_BE = BLOCK_ENTITIES.register("ticket_kiosk",
            () -> BlockEntityType.Builder.of(KioskBlockEntity::new, KIOSK.get(), METRO_KIOSK.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlaceSignBlockEntity>> PLACE_BE = BLOCK_ENTITIES.register("taxi_place",
            () -> BlockEntityType.Builder.of(PlaceSignBlockEntity::new, PLACE.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RailBlockEntity>> RAIL_BE = BLOCK_ENTITIES.register("metro_rail",
            () -> BlockEntityType.Builder.of(RailBlockEntity::new, RAIL.get()).build(null));

    public static final DeferredHolder<EntityType<?>, EntityType<TrainEntity>> TRAIN = ENTITIES.register("train", () -> EntityType.Builder.<TrainEntity>of(TrainEntity::new, MobCategory.MISC)
            .sized(2.8F, 3.55F).eyeHeight(2.4F).clientTrackingRange(12).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().fireImmune().build(ID + ":train"));
    public static final DeferredHolder<EntityType<?>, EntityType<TaxiEntity>> TAXI = ENTITIES.register("taxi", () -> EntityType.Builder.<TaxiEntity>of(TaxiEntity::new, MobCategory.MISC)
            .sized(2.3F, 2.05F).eyeHeight(1.5F).clientTrackingRange(12).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().fireImmune().build(ID + ":taxi"));
    public static final DeferredHolder<EntityType<?>, EntityType<BusEntity>> BUS = ENTITIES.register("bus", () -> EntityType.Builder.<BusEntity>of(BusEntity::new, MobCategory.MISC)
            .sized(2.7F, 3.05F).eyeHeight(1.9F).clientTrackingRange(12).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().fireImmune().build(ID + ":bus"));

    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE = sound("engine"), DOOR_OPEN = sound("door_open"), DOOR_CLOSE = sound("door_close"),
            DING = sound("ding"), PRINT = sound("print"), HORN = sound("horn"), TAP = sound("tap"),
            CAR_OPEN = sound("car_open"), CAR_CLOSE = sound("car_close"), HONK = sound("honk"),
            TRAIN_RUN = sound("train"), SLIDE_OPEN = sound("slide_open"), SLIDE_CLOSE = sound("slide_close"), CHIME = sound("chime"),
            GATE_ON = sound("gate_on"), GATE_PASS = sound("gate_pass"), GATE_OFF = sound("gate_off"), PIN_ON = sound("pin_on"), PIN_UP = sound("pin_up"), PIN_DOWN = sound("pin_down");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.city_vehicles"))
                .icon(() -> STOP_SIGN_ITEM.get().getDefaultInstance())
                .displayItems((params, out) -> {
                    out.accept(STOP_SIGN_ITEM.get());
                    out.accept(KIOSK_ITEM.get());
                    out.accept(ROUTE_SHEET.get());
                    out.accept(PLACE_ITEM.get());
                    out.accept(RAIL_ITEM.get());
                    out.accept(METRO_SIGN_ITEM.get());
                    out.accept(METRO_KIOSK_ITEM.get());
                })
                .build());
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    /** Цвет по номеру; чужой номер не роняет игру. */
    public static int color(int i) {
        return COLORS[Math.floorMod(i, COLORS.length)];
    }

    public CityVehicles(IEventBus bus) {
        Legacy.alias(ITEMS, BLOCKS, COMPONENTS, BLOCK_ENTITIES, ENTITIES, SOUNDS, TABS);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> Legacy.data(e.getServer(), "marshrut", "city_vehicles", "marshrut_taxi", "city_vehicles_taxi", "marshrut_rails", "city_vehicles_rails"));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e) -> {
            Legacy.tag(e.getEntity().getPersistentData(), "marshrut_taxi", "city_vehicles_taxi");
            Legacy.tag(e.getEntity().getPersistentData(), "marshrut_ride", "city_vehicles_ride");
        });
        ITEMS.register(bus);
        BLOCKS.register(bus);
        COMPONENTS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
        NeoForge.EVENT_BUS.register(Recorder.class);
        NeoForge.EVENT_BUS.register(Rides.class);
        NeoForge.EVENT_BUS.register(Taxis.class);
    }
}
