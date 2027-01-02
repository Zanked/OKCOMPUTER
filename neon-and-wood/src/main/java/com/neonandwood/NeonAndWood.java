package com.neonandwood;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import com.neonandwood.block.LetterBlock;
import com.neonandwood.block.LetterItem;
import com.neonandwood.block.LitLetterBlock;
import com.neonandwood.gen.SignSpecs;
import com.neonandwood.kit.SignKitItem;
import com.neonandwood.kit.SignText;
import java.util.HashMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Вывески: буквы и неон. Набор вывесок пишет слово целиком — цветными, лампочными или неоновыми буквами; плюс неоновые картинки. */
@Mod(NeonAndWood.MODID)
public class NeonAndWood {
    public static final String MODID = "neon_and_wood";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // ------------------------------------------------------------------ буквы и вывески
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);
    /** Слово, стиль и цвет в наборе вывесок. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SignText>> SIGN_TEXT = COMPONENTS.registerComponentType("sign_text",
            b -> b.persistent(SignText.CODEC).networkSynchronized(SignText.STREAM_CODEC));

    /** Все блоки букв по имени (block_a, neon_heart, …) — набор ставит их сам, во вкладке их нет. */
    private static final Map<String, DeferredBlock<? extends Block>> LETTERS = new HashMap<>();
    /** Вкладка «Вывески»: неоновые картинки. */
    public static final List<DeferredBlock<? extends Block>> SIGNS = new ArrayList<>();
    /** Стиль каждого блока букв — клиенту для палитры. */
    public static final Map<String, String> STYLE = new HashMap<>();
    /** Все буквы и картинки — для раскраски на клиенте. */
    public static final List<DeferredBlock<? extends Block>> TINTED = new ArrayList<>();

    /** Выбранная картина в ящике художника. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.resources.ResourceLocation>> PAINTING_CHOICE =
            COMPONENTS.registerComponentType("painting_choice",
                    b -> b.persistent(net.minecraft.resources.ResourceLocation.CODEC.xmap(Legacy::painting, v -> v)).networkSynchronized(net.minecraft.resources.ResourceLocation.STREAM_CODEC));
    public static final DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> BE_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    /** Цвет и режим света букв. */
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<com.neonandwood.block.LetterBlockEntity>> LETTER_BE =
            BE_TYPES.register("letter", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(com.neonandwood.block.LetterBlockEntity::new,
                    TINTED.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    public static final DeferredItem<com.neonandwood.paint.ArtistBoxItem> ARTIST_BOX = ITEMS.register("artist_box",
            () -> new com.neonandwood.paint.ArtistBoxItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<SignKitItem> SIGN_KIT = ITEMS.register("sign_kit", () -> new SignKitItem(new Item.Properties().stacksTo(1)));

    // ------------------------------------------------------------------ мастерская вывесок
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.neonandwood.studio.Design>> DESIGN = COMPONENTS.registerComponentType("sign_design",
            b -> b.persistent(com.neonandwood.sign.StudioNet.CODEC).networkSynchronized(com.neonandwood.sign.StudioNet.STREAM_CODEC).cacheEncoding());
    public static final DeferredBlock<com.neonandwood.sign.SignPanelBlock> SIGN_PANEL = BLOCKS.register("sign_panel",
            () -> new com.neonandwood.sign.SignPanelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8F, 3.0F).sound(SoundType.WOOD)
                    .noOcclusion().noCollission().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .lightLevel(s -> s.getValue(com.neonandwood.sign.SignPanelBlock.GLOWS) && s.getValue(com.neonandwood.sign.SignPanelBlock.LIT) ? 10 : 0)));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<com.neonandwood.sign.SignPanelBlockEntity>> SIGN_PANEL_BE =
            BE_TYPES.register("sign_panel", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(com.neonandwood.sign.SignPanelBlockEntity::new, SIGN_PANEL.get()).build(null));
    public static final DeferredItem<com.neonandwood.sign.SignStudioItem> SIGN_STUDIO = ITEMS.register("sign_studio",
            () -> new com.neonandwood.sign.SignStudioItem(new Item.Properties().stacksTo(1)));

    static {
        for (SignSpecs.Spec spec : SignSpecs.ITEMS) {
            String style = spec.style();
            int color = spec.color();
            DeferredBlock<? extends Block> block;
            if (style.equals("block")) {
                block = BLOCKS.register(spec.name(), () -> new LetterBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.SNOW).strength(0.8F, 3.0F).sound(SoundType.WOOD).noOcclusion(), color));
            } else {
                int light = style.equals("neon") ? 9 : 12;
                block = BLOCKS.register(spec.name(), () -> new LitLetterBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.SNOW).strength(0.8F, 3.0F)
                        .sound(style.equals("neon") ? SoundType.GLASS : SoundType.METAL).noOcclusion()
                        .lightLevel(st -> st.getValue(LitLetterBlock.LIT) ? light : 0), color));
            }
            DeferredBlock<? extends Block> b = block;
            ITEMS.register(spec.name(), () -> new LetterItem(b.get(), new Item.Properties()));
            if (spec.set().equals("signs")) SIGNS.add(block);
            else LETTERS.put(spec.name(), block);
            STYLE.put(spec.name(), style);
            TINTED.add(block);
        }
        TABS.register("studio", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.neon_and_wood.studio"))
                .icon(() -> com.neonandwood.sign.SignStudioItem.of(com.neonandwood.studio.Presets.ALL.get("emblem_cafe")))
                .displayItems((params, out) -> com.neonandwood.studio.Presets.ALL.values().forEach(d -> out.accept(com.neonandwood.sign.SignStudioItem.of(d))))
                .build());
        TABS.register("signs", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.neon_and_wood.signs"))
                .icon(() -> new ItemStack(SIGN_KIT.get()))
                .displayItems((params, out) -> {
                    for (String st : SignText.STYLES) {                    // набор — сразу в трёх стилях
                        ItemStack kit = new ItemStack(SIGN_KIT.get());
                        kit.set(SIGN_TEXT.get(), switch (st) {
                            case "block" -> new SignText("HELLO", st, SignText.RAINBOW, true);
                            case "marquee" -> new SignText("BAR", st, 4, true);
                            default -> SignText.DEFAULT;
                        });
                        out.accept(kit);
                    }
                    SIGNS.forEach(s -> out.accept(s.get()));
                })
                .build());
    }

    // ------------------------------------------------------------------ картины
    static {
        TABS.register("paintings", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.neon_and_wood.paintings"))
                .icon(() -> new ItemStack(ARTIST_BOX.get()))
                .displayItems((params, out) -> {
                    out.accept(ARTIST_BOX.get());
                    com.neonandwood.gen.PaintingList.NAMES.forEach(n -> out.accept(painting(n)));
                })
                .build());
    }

    /** Обычная ванильная картина с заданным сюжетом мода (neon_and_wood:<имя>). */
    public static ItemStack painting(String name) {
        ItemStack stack = new ItemStack(net.minecraft.world.item.Items.PAINTING);
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("id", "minecraft:painting");
        tag.putString("variant", MODID + ":" + name);
        stack.set(net.minecraft.core.component.DataComponents.ENTITY_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return stack;
    }

    /** Блок буквы по имени или null. */
    public static Block letter(String name) {
        DeferredBlock<? extends Block> b = LETTERS.get(name);
        return b == null ? null : b.get();
    }

    public NeonAndWood(IEventBus modBus) {
        Legacy.alias(BLOCKS, ITEMS, TABS, COMPONENTS, BE_TYPES);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            java.nio.file.Path d = net.neoforged.fml.loading.FMLPaths.GAMEDIR.get();
            Legacy.move(d.resolve("vyveski"), d.resolve("neon_and_wood"));
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Legacy::hang);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
        BE_TYPES.register(modBus);
    }
}
