package com.marshrut.item;

import com.marshrut.Marshrut;
import com.marshrut.block.TallBlock;
import com.marshrut.world.Recorder;
import com.marshrut.world.TaxiData;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.block.state.BlockState;

/** Маршрутный лист: клик по одной остановке, прогулка по дороге, клик по другой — путь записан. */
public final class RouteSheetItem extends Item {
    public RouteSheetItem(Properties props) { super(props); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) Recorder.inAir(sp);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Shift + ПКМ по блоку: теперь это асфальт для такси (или больше не асфальт). */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        BlockPos at = ctx.getClickedPos();
        BlockState s = level.getBlockState(at);
        if (player == null || !player.isShiftKeyDown() || s.getBlock() instanceof TallBlock) return InteractionResult.PASS;
        if (level.isClientSide) return com.marshrut.client.ClientHooks.recording() ? InteractionResult.PASS : InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer p) || Recorder.recording(p)) return InteractionResult.PASS;
        if (!p.mayBuild()) return InteractionResult.FAIL;
        if (low(s, level, at) && !low(level.getBlockState(at.below()), level, at.below())) s = level.getBlockState(at = at.below());   // нажали по ковру — имелась в виду дорога под ним
        for (var r : Marshrut.ROADS) if (s.is(r.get())) {
            p.displayClientMessage(Component.translatable("msg.marshrut.asphalt.own"), true);
            return InteractionResult.CONSUME;
        }
        if (low(s, level, at)) return InteractionResult.FAIL;
        boolean on = TaxiData.get(p.server).toggle(s.getBlock());
        com.marshrut.ride.Taxis.forget();
        p.displayClientMessage(Component.translatable(on ? "msg.marshrut.asphalt.on" : "msg.marshrut.asphalt.off", s.getBlock().getName()), true);
        p.playNotifySound(Marshrut.TAP.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 0.9F, on ? 1.4F : 0.8F);
        return InteractionResult.CONSUME;
    }

    /** Ковёр, трава и всё, по чему не ездят. */
    private static boolean low(BlockState s, Level level, BlockPos at) {
        var v = s.getCollisionShape(level, at);
        return v.isEmpty() || v.max(net.minecraft.core.Direction.Axis.Y) < 0.4;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) tip.add(Component.translatable("tooltip.marshrut.sheet." + i).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.marshrut.sheet.5").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.marshrut.sheet.4").withStyle(ChatFormatting.DARK_GRAY));
    }
}
