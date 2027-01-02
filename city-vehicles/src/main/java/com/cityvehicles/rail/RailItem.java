package com.cityvehicles.rail;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.TallBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Рельсы метро: нажал в начале, нажал в конце — путь лёг сам. Дальше можно продолжать с того же конца. */
public final class RailItem extends Item {
    public RailItem(Properties p) { super(p); }

    private static void tell(Player p, String key, Object... a) { p.displayClientMessage(Component.translatable(key, a), true); }

    public static int count(Player p) {
        if (p.hasInfiniteMaterials()) return 99999;
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(CityVehicles.RAIL_ITEM.get())) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    private static boolean cancel(Player p) {
        if (Rails.start(p) == null) return false;
        Rails.start(p, null);
        if (!p.level().isClientSide) tell(p, "msg.city_vehicles.rail.cancel");
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level lv, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (p.isShiftKeyDown()) return cancel(p) ? InteractionResultHolder.sidedSuccess(s, lv.isClientSide) : InteractionResultHolder.pass(s);
        if (Rails.start(p) != null && p.mayBuild() && p.pick(FAR, 1, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK && !(lv.getBlockState(hit.getBlockPos()).getBlock() instanceof TallBlock)) {
            lay(lv, p, hit.getBlockPos(), hit.getDirection());
            return InteractionResultHolder.sidedSuccess(s, lv.isClientSide);
        }
        return InteractionResultHolder.pass(s);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player p = ctx.getPlayer();
        Level lv = ctx.getLevel();
        BlockPos at = ctx.getClickedPos();
        if (p == null || lv.getBlockState(at).getBlock() instanceof TallBlock) return InteractionResult.PASS;
        if (p.isShiftKeyDown()) return cancel(p) ? InteractionResult.sidedSuccess(lv.isClientSide) : InteractionResult.PASS;
        if (!p.mayBuild()) return InteractionResult.FAIL;
        lay(lv, p, at, ctx.getClickedFace());
        return InteractionResult.sidedSuccess(lv.isClientSide);
    }

    /** Конец пути можно указать и издалека: на сколько видно подсветку. */
    public static final double FAR = 48;

    private void lay(Level lv, Player p, BlockPos at, Direction face) {
        int look = RailPlan.heading(p.getYRot());
        Rails.Node n = Rails.node(lv, at, face, look);
        Rails.Start s = Rails.start(p);
        if (s == null) {
            Rails.start(p, new Rails.Start(lv.dimension(), n.at(), n.out(), look));
            if (!lv.isClientSide) {
                tell(p, "msg.city_vehicles.rail.from");
                lv.playSound(null, at, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 0.7F, 1.4F);
            }
            return;
        }
        RailPlan plan = Rails.plan(lv, s, n, look, Rails.into(p));
        int need = plan.items(), have = count(p);
        if (plan.error != null || have < need) {
            if (!lv.isClientSide) {
                if (plan.error != null) tell(p, "msg.city_vehicles.rail." + plan.error);
                else tell(p, "msg.city_vehicles.rail.need", need, have);
            }
            return;
        }
        Rails.start(p, n.open() ? null : new Rails.Start(lv.dimension(), plan.end, plan.endDir, look));       // продолжаем с конца; замкнули путь — закончили
        if (lv instanceof ServerLevel sl) {
            Rails.place(sl, plan);
            if (!p.hasInfiniteMaterials()) for (int i = 0; i < p.getInventory().getContainerSize() && need > 0; i++) {
                ItemStack q = p.getInventory().getItem(i);
                if (!q.is(this)) continue;
                int k = Math.min(need, q.getCount());
                q.shrink(k);
                need -= k;
            }
            lv.playSound(null, at, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1F, 0.8F);
            tell(p, plan.tight.isEmpty() ? "msg.city_vehicles.rail.done" : "msg.city_vehicles.rail.done.tight", plan.items());
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) tip.add(Component.translatable("tooltip.city_vehicles.rail." + i).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.city_vehicles.rail.4").withStyle(ChatFormatting.DARK_GRAY));
    }
}
