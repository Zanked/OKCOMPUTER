package com.retrotech.jigsaw;

import com.retrotech.registry.ModComponents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/** Собранный пазл: вешается на стену, как картина. */
public final class PictureItem extends Item {
    public PictureItem(Properties p) {
        super(p);
    }

    public static ItemStack of(Item item, Picture p) {
        ItemStack s = new ItemStack(item);
        s.set(ModComponents.PICTURE.get(), p);
        return s;
    }

    public static Picture get(ItemStack s) {
        Picture p = s.get(ModComponents.PICTURE.get());
        return p == null ? Picture.NONE : p.safe();
    }

    @Override
    public Component getName(ItemStack s) {
        String t = get(s).title();
        return t.isEmpty() ? super.getName(s) : Component.translatable("item.retrotech.picture.named", t);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> l, TooltipFlag flag) {
        l.add(Component.translatable("item.retrotech.picture.pieces", JigBoard.count(get(s).size())).withStyle(ChatFormatting.GRAY));
        l.add(Component.translatable("item.retrotech.picture.tip").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Direction d = c.getClickedFace();
        BlockPos pos = c.getClickedPos().relative(d);
        Player who = c.getPlayer();
        ItemStack s = c.getItemInHand();
        Level level = c.getLevel();
        if (d.getAxis().isVertical() || who != null && (level.isOutsideBuildHeight(pos) || !who.mayUseItemAt(pos, d, s))) return InteractionResult.FAIL;
        PictureEntity e = PictureEntity.place(level, pos, d, get(s));
        if (e == null) {
            if (who != null && !level.isClientSide) who.displayClientMessage(Component.translatable("item.retrotech.picture.narrow"), true);
            return InteractionResult.CONSUME;
        }
        if (!level.isClientSide) {
            e.playPlacementSound();
            level.gameEvent(who, GameEvent.ENTITY_PLACE, e.position());
            level.addFreshEntity(e);
        }
        s.shrink(1);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
