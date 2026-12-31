package com.gruppa.item;

import com.gruppa.Gruppa;
import com.gruppa.entity.DrumKit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/** Барабанная установка: ставится на пол котом к игроку. */
public class DrumKitItem extends TipItem {
    public final int color;

    public DrumKitItem(int color) {
        super(new Properties().stacksTo(1), "tip.gruppa.kit");
        this.color = color;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (c.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        Level l = c.getLevel();
        BlockPos p = new BlockPlaceContext(c).getClickedPos();
        DrumKit k = new DrumKit(Gruppa.DRUM_KIT.get(), l);
        k.setColor(color);
        Vec3 at = Vec3.atBottomCenterOf(p);
        float yaw = Math.round((c.getRotation() + 180) / 22.5F) * 22.5F;
        k.moveTo(at.x, at.y, at.z, yaw, 0);
        k.setYRot(yaw);
        if (!l.noCollision(k, k.getBoundingBox().deflate(0.05)) || !l.getEntities(k, k.getBoundingBox()).isEmpty()) return InteractionResult.FAIL;
        if (!l.isClientSide) {
            l.addFreshEntity(k);
            l.playSound(null, at.x, at.y, at.z, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8F, 0.8F);
            k.gameEvent(GameEvent.ENTITY_PLACE, c.getPlayer());
            c.getItemInHand().consume(1, c.getPlayer());
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
