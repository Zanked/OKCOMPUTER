package com.uyut;

import com.uyut.block.DecoBlock;
import com.uyut.gen.DecoShapes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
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
    /** Блоки букв и вывесок по вкладкам: letters, neon, signs. */
    public static final Map<String, List<DeferredBlock<? extends net.minecraft.world.level.block.Block>>> SIGN_SETS = new LinkedHashMap<>();
    /** Стиль каждого блока букв — клиенту для палитры. */
    public static final Map<String, String> STYLE = new java.util.HashMap<>();

    static {
        for (com.uyut.gen.SignSpecs.Spec spec : com.uyut.gen.SignSpecs.ITEMS) {
            String style = spec.style();
            int color = spec.color();
            DeferredBlock<? extends net.minecraft.world.level.block.Block> block = switch (style) {
                case "hang" -> BLOCKS.register(spec.name(), () -> new com.uyut.block.HangSignBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.WOOD).strength(1.0F, 3.0F).sound(SoundType.WOOD).noOcclusion()));
                case "block" -> BLOCKS.register(spec.name(), () -> new com.uyut.block.LetterBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.SNOW).strength(0.8F, 3.0F).sound(SoundType.WOOD).noOcclusion(), color));
                default -> {
                    int light = style.equals("neon") ? 9 : 12;
                    yield BLOCKS.register(spec.name(), () -> new com.uyut.block.LitLetterBlock(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.SNOW).strength(0.8F, 3.0F)
                            .sound(style.equals("neon") ? SoundType.GLASS : SoundType.METAL).noOcclusion()
                            .lightLevel(st -> st.getValue(com.uyut.block.LitLetterBlock.LIT) ? light : 0), color));
                }
            };
            if (style.equals("hang")) ITEMS.registerSimpleBlockItem(block);
            else ITEMS.register(spec.name(), () -> new com.uyut.block.LetterItem(block.get(), new net.minecraft.world.item.Item.Properties()));
            SIGN_SETS.computeIfAbsent(spec.set(), k -> new ArrayList<>()).add(block);
            STYLE.put(spec.name(), style);
        }
        Map<String, String> icons = Map.of("letters", "marquee_a", "neon", "neon_icon_heart", "signs", "hang_coffee");
        for (String set : com.uyut.gen.SignSpecs.SETS) {
            List<DeferredBlock<? extends net.minecraft.world.level.block.Block>> blocks = SIGN_SETS.get(set);
            TABS.register(set, () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.uyut." + set))
                    .icon(() -> new ItemStack(blocks.stream().filter(b -> b.getId().getPath().equals(icons.get(set)))
                            .findFirst().orElse(blocks.get(0)).get()))
                    .displayItems((params, out) -> blocks.forEach(b -> out.accept(b.get())))
                    .build());
        }
    }

    public Uyut(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
