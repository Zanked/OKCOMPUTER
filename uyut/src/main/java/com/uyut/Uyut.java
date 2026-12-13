package com.uyut;

import com.uyut.block.DecoBlock;
import com.uyut.gen.DecoShapes;
import java.util.ArrayList;
import java.util.List;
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
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Уют: декор в миниатюрном стиле. Набор «Современный дом» — 10 предметов в 4 расцветках. */
@Mod(Uyut.MODID)
public class Uyut {
    public static final String MODID = "uyut";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    /** Все блоки в порядке вкладки: предмет за предметом, внутри — расцветки. */
    public static final List<DeferredBlock<DecoBlock>> ALL = new ArrayList<>();

    static {
        for (DecoShapes.Spec spec : DecoShapes.ITEMS) {
            for (String color : DecoShapes.COLORS) {
                String name = spec.name() + "_" + color;
                DeferredBlock<DecoBlock> block = BLOCKS.register(name, () -> new DecoBlock(BlockBehaviour.Properties.of()
                        .mapColor(mapColor(color))
                        .strength(1.0F, 3.0F)
                        .sound("wood".equals(spec.sound()) ? SoundType.WOOD : SoundType.METAL)
                        .noOcclusion(), spec.name()));
                ITEMS.registerSimpleBlockItem(block);
                ALL.add(block);
            }
        }
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.uyut"))
            .icon(() -> new ItemStack(ALL.get(DecoShapes.COLORS.size() * 2).get()))      // ноутбук
            .displayItems((params, out) -> ALL.forEach(b -> out.accept(b.get())))
            .build());

    private static MapColor mapColor(String color) {
        return switch (color) {
            case "graphite" -> MapColor.COLOR_GRAY;
            case "sky" -> MapColor.COLOR_LIGHT_BLUE;
            case "sakura" -> MapColor.COLOR_PINK;
            default -> MapColor.SNOW;
        };
    }

    public Uyut(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }
}
