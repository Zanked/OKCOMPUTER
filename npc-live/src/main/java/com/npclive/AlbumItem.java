package com.npclive;

import com.npclive.entity.Resident;
import com.npclive.net.Net;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Альбом: щелчок по земле — новый житель, по жителю — его страница, в воздух — список всех. */
public final class AlbumItem extends Item {
    public AlbumItem(Properties p) { super(p); }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (c.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        if (c.getPlayer() instanceof ServerPlayer p) {
            if (!NpcLive.edits(p)) {
                p.displayClientMessage(Component.translatable("message.npc_live.creative"), true);
                return InteractionResult.FAIL;
            }
            Vec3 at = c.getClickLocation();
            Resident r = Net.place(p, at, p.getYRot() + 180, Net.fresh(p));
            if (r != null) Net.edit(p, r);
        }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level lv, Player who, InteractionHand hand) {
        ItemStack s = who.getItemInHand(hand);
        if (who instanceof ServerPlayer p) {
            if (NpcLive.edits(p)) Net.town(p, true);
            else p.displayClientMessage(Component.translatable("message.npc_live.creative"), true);
        }
        return InteractionResultHolder.sidedSuccess(s, lv.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> l, TooltipFlag f) {
        for (int i = 1; i <= 3; i++) l.add(Component.translatable("item.npc_live.album.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
