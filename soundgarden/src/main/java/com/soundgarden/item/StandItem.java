package com.soundgarden.item;

import com.soundgarden.Orchestra;
import com.soundgarden.entity.Stand;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;

/** Большой инструмент: пианино и рояль встают клавишами к игроку, остальные — лицом к нему. */
public class StandItem extends TipItem {
    private final int kind;

    public StandItem(int kind) {
        super(new Properties().stacksTo(1), "tip.soundgarden." + Stand.NAMES[kind], "tip.soundgarden.stand");
        this.kind = kind;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (c.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        return DrumKitItem.put(c, new Stand(Orchestra.STANDS.get(kind).get(), c.getLevel()), c.getRotation() + (kind <= Stand.UPRIGHT ? 0 : 180));
    }
}
