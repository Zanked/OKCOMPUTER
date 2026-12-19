package com.uyut;

import com.uyut.block.DecoBlock;
import com.uyut.gen.DecoShapes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.uyut.block.LetterBlock;
import com.uyut.block.LetterItem;
import com.uyut.block.LitLetterBlock;
import com.uyut.gen.SignSpecs;
import com.uyut.kit.SignKitItem;
import com.uyut.kit.SignText;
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

/** Уют: декор в миниатюрном стиле. Наборы «Современный дом» и «Двор и площадка», по 10 предметов в 4 расцветках. */
@Mod(Uyut.MODID)
public class Uyut {
    public static final String MODID = "uyut";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /** Блоки по наборам, в порядке вкладки: предмет за предметом, внутри — расцветки. */
    public static final Map<String, List<DeferredBlock<DecoBlock>>> BY_SET = new LinkedHashMap<>();

    static {
        for (DecoShapes.Spec spec : DecoShapes.ITEMS) {
            List<DeferredBlock<DecoBlock>> list = BY_SET.computeIfAbsent(spec.set(), k -> new ArrayList<>());
            for (String color : spec.colors()) {
                String name = spec.name() + "_" + color;
                DeferredBlock<DecoBlock> block = BLOCKS.register(name, () -> new DecoBlock(BlockBehaviour.Properties.of()
                        .mapColor(mapColor(color))
                        .strength(1.0F, 3.0F)
                        .sound(sound(spec.sound()))
                        .noOcclusion(), spec.name()));
                ITEMS.registerSimpleBlockItem(block);
                list.add(block);
            }
        }
    }

    /** Иконки вкладок: ноутбук для дома, горка для двора. */
    private static final Map<String, String> ICONS = Map.of("home", "laptop", "yard", "slide");

    static {
        for (String set : DecoShapes.SETS) {
            List<DeferredBlock<DecoBlock>> blocks = BY_SET.get(set);
            String iconName = ICONS.getOrDefault(set, "");
            TABS.register(set, () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.uyut." + set))
                    .icon(() -> new ItemStack(blocks.stream().filter(b -> b.getId().getPath().startsWith(iconName + "_"))
                            .findFirst().orElse(blocks.get(0)).get()))
                    .displayItems((params, out) -> blocks.forEach(b -> out.accept(b.get())))
                    .build());
        }
    }

    private static SoundType sound(String s) {
        return switch (s) {
            case "wood" -> SoundType.WOOD;
            case "stone" -> SoundType.STONE;
            default -> SoundType.METAL;
        };
    }

    private static MapColor mapColor(String color) {
        return switch (color) {
            case "graphite" -> MapColor.COLOR_GRAY;
            case "mint" -> MapColor.COLOR_LIGHT_GREEN;
            case "sun" -> MapColor.COLOR_YELLOW;
            case "sky" -> MapColor.COLOR_LIGHT_BLUE;
            case "sakura" -> MapColor.COLOR_PINK;
            default -> MapColor.SNOW;
        };
    }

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

    public static final DeferredItem<SignKitItem> SIGN_KIT = ITEMS.register("sign_kit", () -> new SignKitItem(new Item.Properties().stacksTo(1)));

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
        TABS.register("signs", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.uyut.signs"))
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

    /** Блок буквы по имени или null. */
    public static Block letter(String name) {
        DeferredBlock<? extends Block> b = LETTERS.get(name);
        return b == null ? null : b.get();
    }

    public Uyut(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
    }
}
