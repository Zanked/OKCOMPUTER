package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RetroTech.MODID);
    public static final List<DeferredItem<BlockItem>> COMPUTERS = new ArrayList<>();

    static {
        for (DeferredBlock<ComputerBlock> block : ModBlocks.COMPUTERS) {
            COMPUTERS.add(ITEMS.registerSimpleBlockItem(block.getId().getPath(), block));
        }
    }

    private ModItems() {}
}
