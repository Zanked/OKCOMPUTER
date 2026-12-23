package com.cash.block;

import com.cash.Cash;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Только для рендера: на стекле нижней половины рисуется живой экран, пока за банкоматом стоит игрок. Ничего не хранит и не тикает. */
public class AtmBlockEntity extends BlockEntity {
    public AtmBlockEntity(BlockPos pos, BlockState state) {
        super(Cash.ATM_BE.get(), pos, state);
    }
}
