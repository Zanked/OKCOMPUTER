package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RetroTech.MODID);
    /** Все расцветки компьютера, в порядке вкладки. */
    public static final List<DeferredBlock<ComputerBlock>> COMPUTERS = new ArrayList<>();

    public static final DeferredBlock<ComputerBlock> COMPUTER_CREAM = computer("computer_cream", MapColor.SAND);
    public static final DeferredBlock<ComputerBlock> COMPUTER_HONEY = computer("computer_honey", MapColor.COLOR_YELLOW);
    public static final DeferredBlock<ComputerBlock> COMPUTER_CITRUS = computer("computer_citrus", MapColor.COLOR_ORANGE);
    public static final DeferredBlock<ComputerBlock> COMPUTER_CHERRY = computer("computer_cherry", MapColor.COLOR_RED);
    public static final DeferredBlock<ComputerBlock> COMPUTER_SAKURA = computer("computer_sakura", MapColor.COLOR_PINK);
    public static final DeferredBlock<ComputerBlock> COMPUTER_LAVENDER = computer("computer_lavender", MapColor.COLOR_PURPLE);
    public static final DeferredBlock<ComputerBlock> COMPUTER_SKY = computer("computer_sky", MapColor.COLOR_LIGHT_BLUE);
    public static final DeferredBlock<ComputerBlock> COMPUTER_MINT = computer("computer_mint", MapColor.COLOR_LIGHT_GREEN);
    public static final DeferredBlock<ComputerBlock> COMPUTER_SNOW = computer("computer_snow", MapColor.SNOW);

    private static DeferredBlock<ComputerBlock> computer(String name, MapColor color) {
        DeferredBlock<ComputerBlock> block = BLOCKS.register(name, () -> new ComputerBlock(BlockBehaviour.Properties.of()
                .mapColor(color)
                .strength(1.5F, 6.0F)
                .sound(SoundType.METAL)
                .noOcclusion()));                                                    // модель не полный куб
        COMPUTERS.add(block);
        return block;
    }

    private ModBlocks() {}
}
