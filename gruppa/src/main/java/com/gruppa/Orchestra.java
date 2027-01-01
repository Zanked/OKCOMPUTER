package com.gruppa;

import com.gruppa.block.PultBlock;
import com.gruppa.block.PultBlockEntity;
import com.gruppa.entity.Person;
import com.gruppa.entity.Stand;
import com.gruppa.item.InstrumentItem;
import com.gruppa.item.PersonItem;
import com.gruppa.item.StandItem;
import com.gruppa.item.TipBlockItem;
import com.gruppa.music.Classics;
import com.gruppa.music.Hit;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Оркестр. Его модели, звуки, ноты и рецепты лежат в аддоне «Группа: Оркестр»; аддон же и включает эту половину.
 * Имена предметов остались прежними (gruppa:violin), поэтому старые миры ничего не теряют.
 */
public final class Orchestra {
    /** Стоит ли аддон. */
    public static boolean here;

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Gruppa.ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Gruppa.ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Gruppa.ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Gruppa.ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, Gruppa.ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Gruppa.ID);

    public static final List<Supplier<EntityType<Stand>>> STANDS = IntStream.range(0, Stand.NAMES.length).<Supplier<EntityType<Stand>>>mapToObj(k -> ENTITIES.register(Stand.NAMES[k], () -> EntityType.Builder.<Stand>of(Stand::new, MobCategory.MISC).sized(Stand.SIZE[k][0], Stand.SIZE[k][1]).clientTrackingRange(8).updateInterval(20).build(Gruppa.ID + ":" + Stand.NAMES[k]))).toList();
    public static final DeferredBlock<PultBlock> PULT = BLOCKS.register("pult", () -> new PultBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> s.getValue(com.gruppa.block.DeskBlockEntity.ON) ? 7 : 0)));
    public static final Supplier<BlockEntityType<PultBlockEntity>> PULT_BE = BLOCK_ENTITIES.register("pult", () -> BlockEntityType.Builder.of(PultBlockEntity::new, PULT.get()).build(null));

    /** Оркестр: то, что держат в руках, по порядку в Hit; роза — оперный певец, палочка — дирижёр. */
    public static final List<DeferredItem<InstrumentItem>> ORCHESTRA = IntStream.of(Hit.VIOLIN, Hit.CELLO, Hit.CONTRABASS, Hit.FLUTE, Hit.OBOE, Hit.CLARINET, Hit.BASSOON, Hit.SAX, Hit.TRUMPET, Hit.HORN, Hit.TROMBONE, Hit.TUBA).mapToObj(k -> Gruppa.instrument(ITEMS, Hit.KIND_NAMES[k], k)).toList();
    public static final DeferredItem<InstrumentItem> ROSE = Gruppa.instrument(ITEMS, "opera_rose", Hit.OPERA), BATON = Gruppa.instrument(ITEMS, "baton", Hit.BATON);
    public static final List<DeferredItem<StandItem>> STAND_ITEMS = IntStream.range(0, Stand.NAMES.length).mapToObj(k -> ITEMS.register(Stand.NAMES[k], () -> new StandItem(k))).toList();
    public static final DeferredItem<Item> PULT_ITEM = ITEMS.register("pult", () -> new TipBlockItem(PULT.get(), "tip.gruppa.pult", "tip.gruppa.pult2"));
    public static final DeferredItem<Item> INVITE = ITEMS.register("orchestra_pass", () -> new PersonItem(Person.ORCHESTRA, "tip.gruppa.invite"));
    public static final Supplier<SoundEvent> BATON_TAP = SOUNDS.register("stage.baton", () -> SoundEvent.createVariableRangeEvent(Gruppa.id("stage.baton")));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("orchestra", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.gruppa_orkestr")).withTabsBefore(Gruppa.id("main")).icon(() -> ORCHESTRA.getFirst().toStack()).displayItems((p, out) -> {
        ORCHESTRA.forEach(out::accept);
        out.accept(ROSE);
        STAND_ITEMS.forEach(out::accept);
        out.accept(BATON);
        out.accept(PULT_ITEM);
        out.accept(INVITE);
    }).build());

    /** Зовёт аддон: home — класс из его jar, рядом с которым лежат ноты. */
    public static void join(IEventBus bus, Class<?> home) {
        here = true;
        Classics.home = home;
        for (DeferredRegister<?> r : List.of(BLOCKS, ITEMS, ENTITIES, BLOCK_ENTITIES, SOUNDS, TABS)) r.register(bus);
    }

    private Orchestra() {}
}
