package com.gruppa;

import com.gruppa.block.AmpBlock;
import com.gruppa.block.AmpBlockEntity;
import com.gruppa.block.GearBlock;
import com.gruppa.block.GearBlockEntity;
import com.gruppa.block.PedalBlock;
import com.gruppa.block.PultBlock;
import com.gruppa.block.PultBlockEntity;
import com.gruppa.block.RackBlock;
import com.gruppa.block.RackBlockEntity;
import com.gruppa.block.SpeakerBlock;
import com.gruppa.block.SpeakerBlockEntity;
import com.gruppa.block.StudioBlock;
import com.gruppa.block.StudioBlockEntity;
import com.gruppa.block.TrussBlock;
import com.gruppa.entity.DrumKit;
import com.gruppa.entity.Person;
import com.gruppa.entity.Stand;
import com.gruppa.item.DrumKitItem;
import com.gruppa.item.InstrumentItem;
import com.gruppa.item.PersonItem;
import com.gruppa.item.StandItem;
import com.gruppa.item.TipBlockItem;
import com.gruppa.item.TipItem;
import com.gruppa.music.Hit;
import com.gruppa.net.Net;
import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

/** «Группа»: рок-группа и целый оркестр, на которых играют без экранов, музыканты и зрители. */
@Mod(Gruppa.ID)
public final class Gruppa {
    public static final String ID = "gruppa";
    public static final Logger LOG = LogUtils.getLogger();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final Supplier<EntityType<DrumKit>> DRUM_KIT = ENTITIES.register("drum_kit", () -> EntityType.Builder.<DrumKit>of(DrumKit::new, MobCategory.MISC).sized(1.7F, 1.1F).clientTrackingRange(8).updateInterval(20).build(ID + ":drum_kit"));
    public static final Supplier<EntityType<DrumKit>> DRUM_KIT_BIG = ENTITIES.register("drum_kit_big", () -> EntityType.Builder.<DrumKit>of(DrumKit::new, MobCategory.MISC).sized(2.2F, 1.2F).clientTrackingRange(8).updateInterval(20).build(ID + ":drum_kit_big"));
    public static final Supplier<EntityType<Person>> PERSON = ENTITIES.register("person", () -> EntityType.Builder.<Person>of(Person::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(8).updateInterval(3).build(ID + ":person"));

    public static final List<Supplier<EntityType<Stand>>> STANDS = IntStream.range(0, Stand.NAMES.length).<Supplier<EntityType<Stand>>>mapToObj(k -> ENTITIES.register(Stand.NAMES[k], () -> EntityType.Builder.<Stand>of(Stand::new, MobCategory.MISC).sized(Stand.SIZE[k][0], Stand.SIZE[k][1]).clientTrackingRange(8).updateInterval(20).build(ID + ":" + Stand.NAMES[k]))).toList();

    public static final DeferredBlock<PultBlock> PULT = BLOCKS.register("pult", () -> new PultBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> s.getValue(com.gruppa.block.DeskBlockEntity.ON) ? 7 : 0)));
    public static final DeferredBlock<AmpBlock> AMP_CREAM = amp("cream", MapColor.SAND), AMP_GRAPHITE = amp("graphite", MapColor.COLOR_BLACK);
    public static final DeferredBlock<RackBlock> RACK = BLOCKS.register("guitar_rack", () -> new RackBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.6F).sound(SoundType.METAL).noOcclusion()));

    public static final List<DeferredBlock<PedalBlock>> PEDALS = IntStream.range(0, 3).mapToObj(k -> BLOCKS.register("pedal_" + PedalBlock.NAMES[k], () -> new PedalBlock(k, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.4F).sound(SoundType.METAL).noOcclusion().lightLevel(s -> s.getValue(PedalBlock.ON) ? 2 : 0)))).toList();
    public static final DeferredBlock<GearBlock> SPOTLIGHT = gear("spotlight", GearBlock.SPOT), FOG_MACHINE = gear("fog_machine", GearBlock.FOG), SPARK_FOUNTAIN = gear("spark_fountain", GearBlock.SPARK),
        LASER = gear("laser", GearBlock.LASER), CONFETTI = gear("confetti_cannon", GearBlock.CONFETTI), FLAME = gear("flame_jet", GearBlock.FLAME), LED = gear("led_panel", GearBlock.LED), CONSOLE = gear("light_console", GearBlock.CONSOLE);
    public static final DeferredBlock<TrussBlock> TRUSS = BLOCKS.register("truss", () -> new TrussBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.8F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<StudioBlock> STUDIO = BLOCKS.register("studio", () -> new StudioBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.8F).sound(SoundType.WOOD).noOcclusion()));

    /** Колонки: имя — вид. */
    public static final List<DeferredBlock<SpeakerBlock>> SPEAKERS = List.of(speaker("speaker_cream", SpeakerBlock.BIG, MapColor.SAND), speaker("speaker_graphite", SpeakerBlock.BIG, MapColor.COLOR_BLACK), speaker("speaker_walnut", SpeakerBlock.BIG, MapColor.WOOD),
        speaker("subwoofer_cream", SpeakerBlock.SUB, MapColor.SAND), speaker("subwoofer_graphite", SpeakerBlock.SUB, MapColor.COLOR_BLACK),
        speaker("speaker_small_cherry", SpeakerBlock.SMALL, MapColor.COLOR_RED), speaker("speaker_small_mint", SpeakerBlock.SMALL, MapColor.COLOR_LIGHT_GREEN), speaker("speaker_small_walnut", SpeakerBlock.SMALL, MapColor.WOOD));
    public static final Supplier<BlockEntityType<SpeakerBlockEntity>> SPEAKER_BE = BLOCK_ENTITIES.register("speaker", () -> BlockEntityType.Builder.of(SpeakerBlockEntity::new, SPEAKERS.stream().map(Supplier::get).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));

    public static final Supplier<BlockEntityType<GearBlockEntity>> GEAR_BE = BLOCK_ENTITIES.register("stage_gear", () -> BlockEntityType.Builder.of(GearBlockEntity::new, SPOTLIGHT.get(), FOG_MACHINE.get(), SPARK_FOUNTAIN.get(), LASER.get(), CONFETTI.get(), FLAME.get(), LED.get(), CONSOLE.get()).build(null));
    public static final Supplier<BlockEntityType<StudioBlockEntity>> STUDIO_BE = BLOCK_ENTITIES.register("studio", () -> BlockEntityType.Builder.of(StudioBlockEntity::new, STUDIO.get()).build(null));
    public static final Supplier<BlockEntityType<AmpBlockEntity>> AMP_BE = BLOCK_ENTITIES.register("amp", () -> BlockEntityType.Builder.of(AmpBlockEntity::new, AMP_CREAM.get(), AMP_GRAPHITE.get()).build(null));
    public static final Supplier<BlockEntityType<PultBlockEntity>> PULT_BE = BLOCK_ENTITIES.register("pult", () -> BlockEntityType.Builder.of(PultBlockEntity::new, PULT.get()).build(null));
    public static final Supplier<BlockEntityType<RackBlockEntity>> RACK_BE = BLOCK_ENTITIES.register("guitar_rack", () -> BlockEntityType.Builder.of(RackBlockEntity::new, RACK.get()).build(null));

    public static final List<DeferredItem<InstrumentItem>> INSTRUMENTS = List.of(
        instrument("guitar_comet_cherry", Hit.GUITAR), instrument("guitar_comet_mint", Hit.GUITAR), instrument("guitar_comet_honey", Hit.GUITAR),
        instrument("guitar_arrow_graphite", Hit.GUITAR), instrument("guitar_arrow_sakura", Hit.GUITAR), instrument("bass_whale_sky", Hit.BASS), instrument("bass_whale_walnut", Hit.BASS));
    public static final DeferredItem<InstrumentItem> MICROPHONE = instrument("microphone", Hit.VOICE);
    public static final List<DeferredItem<InstrumentItem>> SYNTHS = List.of(instrument("synth_cherry", Hit.KEYS), instrument("synth_mint", Hit.KEYS));
    /** Оркестр: то, что держат в руках, по порядку в Hit; роза — оперный певец, палочка — дирижёр. */
    public static final List<DeferredItem<InstrumentItem>> ORCHESTRA = IntStream.of(Hit.VIOLIN, Hit.CELLO, Hit.CONTRABASS, Hit.FLUTE, Hit.OBOE, Hit.CLARINET, Hit.BASSOON, Hit.SAX, Hit.TRUMPET, Hit.HORN, Hit.TROMBONE, Hit.TUBA).mapToObj(k -> instrument(Hit.KIND_NAMES[k], k)).toList();
    public static final DeferredItem<InstrumentItem> ROSE = instrument("opera_rose", Hit.OPERA), BATON = instrument("baton", Hit.BATON);
    public static final List<DeferredItem<StandItem>> STAND_ITEMS = IntStream.range(0, Stand.NAMES.length).mapToObj(k -> ITEMS.register(Stand.NAMES[k], () -> new StandItem(k))).toList();
    public static final DeferredItem<Item> PULT_ITEM = ITEMS.register("pult", () -> new TipBlockItem(PULT.get(), "tip.gruppa.pult", "tip.gruppa.pult2"));
    public static final List<DeferredItem<DrumKitItem>> KITS = List.of(kit("cherry", 0, false), kit("mint", 1, false), kit("honey", 2, false), kit("big_graphite", 0, true), kit("big_cherry", 1, true), kit("big_sky", 2, true));
    public static final DeferredItem<Item> DRUMSTICKS = ITEMS.register("drumsticks", () -> new TipItem(new Item.Properties().stacksTo(1), "tip.gruppa.sticks"));
    public static final DeferredItem<Item> AMP_CREAM_ITEM = ITEMS.register("amp_cream", () -> new TipBlockItem(AMP_CREAM.get(), "tip.gruppa.amp")), AMP_GRAPHITE_ITEM = ITEMS.register("amp_graphite", () -> new TipBlockItem(AMP_GRAPHITE.get(), "tip.gruppa.amp"));
    public static final List<DeferredItem<Item>> SPEAKER_ITEMS = SPEAKERS.stream().map(b -> ITEMS.<Item>register(b.getId().getPath(), () -> new TipBlockItem(b.get(), b.get().kind == SpeakerBlock.SUB ? "tip.gruppa.subwoofer" : "tip.gruppa.speaker", "tip.gruppa.speaker2"))).toList();
    public static final DeferredItem<Item> RACK_ITEM = ITEMS.register("guitar_rack", () -> new TipBlockItem(RACK.get()));
    public static final List<DeferredItem<Item>> PEDAL_ITEMS = IntStream.range(0, 3).mapToObj(k -> ITEMS.<Item>register("pedal_" + PedalBlock.NAMES[k], () -> new TipBlockItem(PEDALS.get(k).get(), "tip.gruppa.pedal_" + PedalBlock.NAMES[k], "tip.gruppa.pedal"))).toList();
    public static final List<DeferredItem<Item>> STAGE_ITEMS = List.of(
        ITEMS.register("studio", () -> new TipBlockItem(STUDIO.get(), "tip.gruppa.studio", "tip.gruppa.studio2")), ITEMS.register("spotlight", () -> new TipBlockItem(SPOTLIGHT.get(), "tip.gruppa.spotlight", "tip.gruppa.spotlight2")),
        ITEMS.register("fog_machine", () -> new TipBlockItem(FOG_MACHINE.get(), "tip.gruppa.fog")), ITEMS.register("spark_fountain", () -> new TipBlockItem(SPARK_FOUNTAIN.get(), "tip.gruppa.sparks")),
        ITEMS.register("light_console", () -> new TipBlockItem(CONSOLE.get(), "tip.gruppa.console", "tip.gruppa.console2")), ITEMS.register("laser", () -> new TipBlockItem(LASER.get(), "tip.gruppa.laser")), ITEMS.register("led_panel", () -> new TipBlockItem(LED.get(), "tip.gruppa.led", "tip.gruppa.led2")),
        ITEMS.register("confetti_cannon", () -> new TipBlockItem(CONFETTI.get(), "tip.gruppa.confetti")), ITEMS.register("flame_jet", () -> new TipBlockItem(FLAME.get(), "tip.gruppa.flame")), ITEMS.register("truss", () -> new TipBlockItem(TRUSS.get(), "tip.gruppa.truss")));
    public static final DeferredItem<Item> PASS = ITEMS.register("musician_pass", () -> new PersonItem(Person.ROCK, "tip.gruppa.pass")), TICKET = ITEMS.register("concert_ticket", () -> new PersonItem(Person.FAN, "tip.gruppa.ticket")), INVITE = ITEMS.register("orchestra_pass", () -> new PersonItem(Person.ORCHESTRA, "tip.gruppa.invite"));

    public static final Supplier<SoundEvent> APPLAUSE = sound("crowd.applause"), KNOB = sound("amp.knob"), PLUG = sound("amp.plug"), ENCORE = sound("crowd.encore"), CHEER = sound("crowd.cheer"), FOG = sound("stage.fog"), SPARKS = sound("stage.sparks"), POP = sound("stage.pop"), BLAZE = sound("stage.blaze"), BATON_TAP = sound("stage.baton");

    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final Supplier<SimpleParticleType> HAZE = PARTICLES.register("haze", () -> new SimpleParticleType(true)), SPARK = PARTICLES.register("spark", () -> new SimpleParticleType(true)), PAPER = PARTICLES.register("paper", () -> new SimpleParticleType(true)), FIRE = PARTICLES.register("fire", () -> new SimpleParticleType(true));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.gruppa")).icon(() -> INSTRUMENTS.getFirst().toStack()).displayItems((p, out) -> {
        INSTRUMENTS.forEach(out::accept);
        SYNTHS.forEach(out::accept);
        out.accept(MICROPHONE);
        KITS.forEach(out::accept);
        for (DeferredItem<Item> i : List.of(DRUMSTICKS, AMP_CREAM_ITEM, AMP_GRAPHITE_ITEM, RACK_ITEM)) out.accept(i);
        SPEAKER_ITEMS.forEach(out::accept);
        PEDAL_ITEMS.forEach(out::accept);
        STAGE_ITEMS.forEach(out::accept);
        ORCHESTRA.forEach(out::accept);
        out.accept(ROSE);
        STAND_ITEMS.forEach(out::accept);
        out.accept(BATON);
        out.accept(PULT_ITEM);
        out.accept(INVITE);
        out.accept(PASS);
        out.accept(TICKET);
    }).build());

    public Gruppa(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        BLOCK_ENTITIES.register(bus);
        SOUNDS.register(bus);
        PARTICLES.register(bus);
        TABS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(PERSON.get(), Person.attributes().build()));
        bus.addListener(Net::register);
        Stage.listen(NeoForge.EVENT_BUS);
    }

    private static DeferredBlock<AmpBlock> amp(String c, MapColor m) {
        return BLOCKS.register("amp_" + c, () -> new AmpBlock(BlockBehaviour.Properties.of().mapColor(m).strength(1.2F).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> s.getValue(AmpBlock.ON) ? 4 : 0)));
    }

    private static DeferredBlock<SpeakerBlock> speaker(String n, int kind, MapColor m) { return BLOCKS.register(n, () -> new SpeakerBlock(kind, BlockBehaviour.Properties.of().mapColor(m).strength(1).sound(SoundType.WOOD).noOcclusion())); }

    private static DeferredBlock<GearBlock> gear(String n, int kind) {
        return BLOCKS.register(n, () -> new GearBlock(kind, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.8F).sound(SoundType.METAL).noOcclusion().lightLevel(s -> !s.getValue(GearBlock.LIT) ? kind == GearBlock.CONSOLE ? 3 : 0 : kind == GearBlock.SPOT ? 11 : kind == GearBlock.LED ? 6 : 0)));
    }

    private static DeferredItem<InstrumentItem> instrument(String n, int kind) { return ITEMS.register(n, () -> new InstrumentItem(kind)); }
    private static DeferredItem<DrumKitItem> kit(String c, int color, boolean big) { return ITEMS.register("drum_kit_" + c, () -> new DrumKitItem(color, big)); }
    private static Supplier<SoundEvent> sound(String n) { return SOUNDS.register(n, () -> SoundEvent.createVariableRangeEvent(id(n))); }
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }
}
