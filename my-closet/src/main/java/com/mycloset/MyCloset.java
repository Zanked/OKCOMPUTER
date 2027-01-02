package com.mycloset;

import com.mycloset.block.CounterBlock;
import com.mycloset.block.CounterBlockEntity;
import com.mycloset.block.MirrorBlock;
import com.mycloset.block.MirrorBlockEntity;
import com.mycloset.block.RackBlock;
import com.mycloset.block.RackBlockEntity;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.ClothItem;
import com.mycloset.wear.Outfit;
import com.mycloset.wear.Wardrobe;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Гардероб: одежда и магазин, где ничего не открывается окном — вешалка, зеркало с примеркой и прилавок с продавщицей. */
@Mod(MyCloset.ID)
public final class MyCloset {
    public static final String ID = "my_closet";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);

    /** Что надето. Переживает смерть: для ролеплея так удобнее. */
    public static final Supplier<AttachmentType<Outfit>> OUTFIT = ATTACHMENTS.register("outfit", () -> AttachmentType.builder(() -> new Outfit()).serialize(Outfit.CODEC).copyOnDeath().build());

    public static final DeferredBlock<RackBlock> RACK = BLOCKS.register("rack", () -> new RackBlock(props(MapColor.METAL)));
    public static final DeferredBlock<MirrorBlock> MIRROR = BLOCKS.register("mirror", () -> new MirrorBlock(props(MapColor.TERRACOTTA_WHITE)));
    public static final DeferredBlock<CounterBlock> COUNTER = BLOCKS.register("counter", () -> new CounterBlock(props(MapColor.TERRACOTTA_WHITE)));
    public static final DeferredItem<BlockItem> RACK_ITEM = ITEMS.registerSimpleBlockItem(RACK), MIRROR_ITEM = ITEMS.registerSimpleBlockItem(MIRROR), COUNTER_ITEM = ITEMS.registerSimpleBlockItem(COUNTER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RackBlockEntity>> RACK_BE = BLOCK_ENTITIES.register("rack", () -> BlockEntityType.Builder.of(RackBlockEntity::new, RACK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MirrorBlockEntity>> MIRROR_BE = BLOCK_ENTITIES.register("mirror", () -> BlockEntityType.Builder.of(MirrorBlockEntity::new, MIRROR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CounterBlockEntity>> COUNTER_BE = BLOCK_ENTITIES.register("counter", () -> BlockEntityType.Builder.of(CounterBlockEntity::new, COUNTER.get()).build(null));

    /** Вещи по номеру {@link Cloth#index}. */
    public static final List<DeferredItem<Item>> CLOTHES = new ArrayList<>();

    static {
        for (Cloth c : Cloth.ALL) CLOTHES.add(ITEMS.register(c.id(), () -> new ClothItem(c, new Item.Properties().stacksTo(1))));
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.my_closet")).icon(() -> CLOTHES.get(1).get().getDefaultInstance())
                .displayItems((params, out) -> {
                    out.accept(COUNTER_ITEM.get());
                    out.accept(RACK_ITEM.get());
                    out.accept(MIRROR_ITEM.get());
                    CLOTHES.forEach(i -> out.accept(i.get()));
                }).build());
    }

    public static final DeferredHolder<SoundEvent, SoundEvent> RUSTLE = sound("rustle"), HANGER = sound("hanger"), LAMP = sound("lamp"), PRINT = sound("print"), TEAR = sound("tear"), DING = sound("ding"), NO = sound("no"), ZIP = sound("zip");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) { return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name))); }

    private static BlockBehaviour.Properties props(MapColor c) { return BlockBehaviour.Properties.of().mapColor(c).strength(1.2F, 4F).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK).isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false); }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    public MyCloset(IEventBus bus) {
        Legacy.alias(BLOCKS, ITEMS, BLOCK_ENTITIES, SOUNDS, TABS, ATTACHMENTS);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) Legacy.keys("key.garderob.", "key.my_closet.");
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        ATTACHMENTS.register(bus);
        bus.addListener(Net::register);
        NeoForge.EVENT_BUS.register(Wardrobe.class);
    }
}
