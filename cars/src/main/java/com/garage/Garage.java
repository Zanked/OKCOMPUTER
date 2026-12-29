package com.garage;

import com.garage.entity.CarEntity;
import com.garage.entity.TrunkMenu;
import com.garage.item.CarItem;
import com.garage.net.Net;
import com.garage.radio.Relay;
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
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Гараж: машина, которой управляет игрок, с дверями, багажником и радио, которое слышат все вокруг. */
@Mod(Garage.ID)
public final class Garage {
    public static final String ID = "garage";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final Map<Kind, DeferredHolder<EntityType<?>, EntityType<CarEntity>>> CARS = new EnumMap<>(Kind.class);
    public static final Map<Kind, DeferredItem<Item>> CAR_ITEMS = new EnumMap<>(Kind.class);
    public static final DeferredRegister.DataComponents DATA = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);
    /** Расцветка: номер красителя. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PAINT = DATA.registerComponentType("paint", b -> b.persistent(Codec.intRange(0, 15)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<MenuType<?>, MenuType<TrunkMenu>> TRUNK = MENUS.register("trunk", () -> new MenuType<>(TrunkMenu::new, FeatureFlags.DEFAULT_FLAGS)),
            BASKET = MENUS.register("basket", () -> new MenuType<>(TrunkMenu::basket, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<SoundEvent, SoundEvent> ENGINE = sound("engine"), ENGINE_HIGH = sound("engine_high"), START = sound("start"), SKID = sound("skid"),
            CRASH = sound("crash"), HORN = sound("horn"), DOOR_OPEN = sound("door_open"), DOOR_CLOSE = sound("door_close"), TRUNK_OPEN = sound("trunk_open"),
            TRUNK_CLOSE = sound("trunk_close"), RADIO_ON = sound("radio_on"), TAP = sound("tap"), BELL = sound("bell"), MOTO = sound("moto"), MOTO_HIGH = sound("moto_high"), MOTO_START = sound("moto_start");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    static {
        for (Kind k : Kind.values()) {
            CARS.put(k, ENTITIES.register(k.id, () -> EntityType.Builder.<CarEntity>of(CarEntity::new, MobCategory.MISC)
                    .fireImmune().sized((float) k.body.wide() * 2 - 0.1F, (float) k.body.high()).eyeHeight(1.1F).clientTrackingRange(10).updateInterval(2).setShouldReceiveVelocityUpdates(false).build(ID + ":" + k.id)));
            CAR_ITEMS.put(k, ITEMS.register(k.id, () -> new CarItem(new Item.Properties().stacksTo(1), k)));
        }
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.garage")).icon(() -> CAR_ITEMS.get(Kind.SHMEL).get().getDefaultInstance())
                .displayItems((params, out) -> {
                    for (Kind k : Kind.values()) for (int i : com.garage.item.Paint.all(k)) out.accept(CarItem.of(k, i));
                }).build());
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    public Garage(IEventBus bus) {
        DATA.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
        bus.addListener(Net::register);
        NeoForge.EVENT_BUS.register(Relay.class);
    }
}
