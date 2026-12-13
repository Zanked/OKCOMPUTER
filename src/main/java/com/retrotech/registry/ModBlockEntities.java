package com.retrotech.registry;

import com.retrotech.RetroTech;
import com.retrotech.block.ComputerBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, RetroTech.MODID);

    public static final Supplier<BlockEntityType<ComputerBlockEntity>> COMPUTER = BLOCK_ENTITIES.register("computer",
            () -> BlockEntityType.Builder.of(ComputerBlockEntity::new,
                    ModBlocks.COMPUTERS.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    private ModBlockEntities() {}
}
