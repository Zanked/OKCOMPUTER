package com.soundgarden.item;

import com.soundgarden.Soundgarden;
import com.soundgarden.entity.DrumKit;
import com.soundgarden.entity.Furniture;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/** Барабанная установка: ставится на пол лицом к залу. */
public class DrumKitItem extends TipItem {
    public final int color;
    private final boolean big;

    public DrumKitItem(int color, boolean big) {
        super(new Properties().stacksTo(1), big ? new String[]{"tip.soundgarden.kit_big", "tip.soundgarden.kit"} : new String[]{"tip.soundgarden.kit"});
        this.color = color;
        this.big = big;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (c.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        DrumKit k = new DrumKit((big ? Soundgarden.DRUM_KIT_BIG : Soundgarden.DRUM_KIT).get(), c.getLevel());
        k.setColor(color);
        return put(c, k, c.getRotation() + 180);
    }

    /** Поставить на пол, если место свободно. */
    static InteractionResult put(UseOnContext c, Furniture k, float yaw) {
        Level l = c.getLevel();
        Vec3 at = Vec3.atBottomCenterOf(new BlockPlaceContext(c).getClickedPos());
        yaw = Math.round(yaw / 22.5F) * 22.5F;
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
