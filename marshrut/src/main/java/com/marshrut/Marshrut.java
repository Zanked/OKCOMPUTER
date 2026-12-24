package com.marshrut;

import com.marshrut.block.KioskBlock;
import com.marshrut.block.KioskBlockEntity;
import com.marshrut.block.StopSignBlock;
import com.marshrut.block.StopSignBlockEntity;
import com.marshrut.block.PlaceSignBlock;
import com.marshrut.block.PlaceSignBlockEntity;
import com.marshrut.block.RoadBlock;
import com.marshrut.entity.BusEntity;
import com.marshrut.entity.TaxiEntity;
import com.marshrut.item.RouteSheetItem;
import com.marshrut.item.TicketData;
import com.marshrut.item.TicketItem;
import com.marshrut.net.Net;
import com.marshrut.ride.Rides;
import com.marshrut.ride.Taxis;
import com.marshrut.world.Recorder;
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
@Mod(Marshrut.ID)
public final class Marshrut {
    public static final String ID = "marshrut";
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
    /** Дорожные блоки: асфальт для такси они всегда, отмечать не надо. */
    public static final java.util.List<DeferredBlock<? extends net.minecraft.world.level.block.Block>> ROADS = java.util.List.of(
            BLOCKS.register("asphalt", () -> new net.minecraft.world.level.block.Block(road())), BLOCKS.register("asphalt_line", () -> new RoadBlock(road())),
            BLOCKS.register("asphalt_dash", () -> new RoadBlock(road())), BLOCKS.register("asphalt_zebra", () -> new RoadBlock(road())));

    private static BlockBehaviour.Properties road() { return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops(); }

    public static final DeferredItem<BlockItem> PLACE_ITEM = ITEMS.registerSimpleBlockItem("taxi_place", PLACE);
    public static final java.util.List<DeferredItem<BlockItem>> ROAD_ITEMS = ROADS.stream().map(b -> ITEMS.registerSimpleBlockItem(b.getId().getPath(), b)).toList();
    public static final DeferredItem<BlockItem> STOP_SIGN_ITEM = ITEMS.registerSimpleBlockItem("stop_sign", STOP_SIGN);
    public static final DeferredItem<BlockItem> KIOSK_ITEM = ITEMS.registerSimpleBlockItem("ticket_kiosk", KIOSK);
    public static final DeferredItem<Item> TICKET = ITEMS.register("ticket", () -> new TicketItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> ROUTE_SHEET = ITEMS.register("route_sheet", () -> new RouteSheetItem(new Item.Properties().stacksTo(1)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StopSignBlockEntity>> STOP_BE = BLOCK_ENTITIES.register("stop_sign",
            () -> BlockEntityType.Builder.of(StopSignBlockEntity::new, STOP_SIGN.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KioskBlockEntity>> KIOSK_BE = BLOCK_ENTITIES.register("ticket_kiosk",
            () -> BlockEntityType.Builder.of(KioskBlockEntity::new, KIOSK.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlaceSignBlockEntity>> PLACE_BE = BLOCK_ENTITIES.register("taxi_place",
            () -> BlockEntityType.Builder.of(PlaceSignBlockEntity::new, PLACE.get()).build(null));

    public static final DeferredHolder<EntityType<?>, EntityType<TaxiEntity>> TAXI = ENTITIES.register("taxi", () -> EntityType.Builder.<TaxiEntity>of(TaxiEntity::new, MobCategory.MISC)
            .sized(2.3F, 2.05F).eyeHeight(1.5F).clientTrackingRange(12).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().fireImmune().build(ID + ":taxi"));
    public static final DeferredHolder<EntityType<?>, EntityType<BusEntity>> BUS = ENTITIES.register("bus", () -> EntityType.Builder.<BusEntity>of(BusEntity::new, MobCategory.MISC)
            .sized(2.7F, 3.05F).eyeHeight(1.9F).clientTrackingRange(12).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().fireImmune().build(ID + ":bus"));

    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE = sound("engine"), DOOR_OPEN = sound("door_open"), DOOR_CLOSE = sound("door_close"),
            DING = sound("ding"), PRINT = sound("print"), HORN = sound("horn"), TAP = sound("tap"),
            CAR_OPEN = sound("car_open"), CAR_CLOSE = sound("car_close"), HONK = sound("honk");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.marshrut"))
                .icon(() -> STOP_SIGN_ITEM.get().getDefaultInstance())
                .displayItems((params, out) -> {
                    out.accept(STOP_SIGN_ITEM.get());
                    out.accept(KIOSK_ITEM.get());
                    out.accept(ROUTE_SHEET.get());
                    out.accept(PLACE_ITEM.get());
                    for (var i : ROAD_ITEMS) out.accept(i.get());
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

    public Marshrut(IEventBus bus) {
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
