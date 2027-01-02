package com.soundgarden.item;

import com.soundgarden.Soundgarden;
import com.soundgarden.entity.Person;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** Билет зовёт зрителя, проходка — рокера, приглашение — музыканта оркестра. */
public class PersonItem extends TipItem {
    /** Кто придёт: Person.ROCK, FAN или ORCHESTRA. */
    private final int who;

    public PersonItem(int who, String tip) {
        super(new Properties().stacksTo(16), tip, "tip.soundgarden.person");
        this.who = who;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel l)) return InteractionResult.SUCCESS;
        BlockPos p = c.getClickedPos();
        Vec3 at = c.getClickedFace() == Direction.UP ? c.getClickLocation() : Vec3.atBottomCenterOf(l.getBlockState(p).getCollisionShape(l, p).isEmpty() ? p : p.relative(c.getClickedFace()));
        Person e = new Person(Soundgarden.PERSON.get(), l);
        e.moveTo(at.x, at.y, at.z, c.getRotation() + 180, 0);
        if (!l.noCollision(e, e.getBoundingBox().deflate(0.05))) return InteractionResult.FAIL;
        e.arrive(who, c.getRotation() + 180);
        l.addFreshEntity(e);
        c.getItemInHand().consume(1, c.getPlayer());
        return InteractionResult.CONSUME;
    }
}
