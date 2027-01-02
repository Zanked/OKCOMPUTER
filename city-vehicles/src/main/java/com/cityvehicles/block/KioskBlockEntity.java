package com.cityvehicles.block;

import com.cityvehicles.CityVehicles;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Хранит только картинку: когда на клиенте начал вылезать билет и какого он цвета. */
public final class KioskBlockEntity extends BlockEntity {
    public static final int PRINT_TICKS = 30;
    private long printAt = -1000;
    private int printColor;

    public KioskBlockEntity(BlockPos pos, BlockState state) { super(CityVehicles.KIOSK_BE.get(), pos, state); }

    @Override
    public boolean triggerEvent(int id, int arg) {
        if (id != 1) return false;
        if (level != null && level.isClientSide) {
            printAt = level.getGameTime();
            printColor = arg;
        }
        return true;
    }

    /** Сколько тиков печатается билет; меньше нуля или больше {@link #PRINT_TICKS} — не печатается. */
    public float printing(float pt) { return level == null ? -1 : level.getGameTime() - printAt + pt; }

    public int printColor() { return printColor; }
}
