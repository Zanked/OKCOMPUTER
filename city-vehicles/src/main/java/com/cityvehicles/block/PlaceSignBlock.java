package com.cityvehicles.block;

import com.cityvehicles.net.Net;
import com.cityvehicles.world.Network;
import com.cityvehicles.world.TaxiData;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Табличка места: пока она стоит, это место есть у всех в приложении «Такси». */
public final class PlaceSignBlock extends TallBlock implements EntityBlock {
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 1);
    public static final MapCodec<PlaceSignBlock> CODEC = simpleCodec(PlaceSignBlock::new);

    public PlaceSignBlock(Properties props) { super(props); }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override public IntegerProperty level() { return LEVEL; }
    @Override public int height() { return 2; }

    @Override
    protected VoxelShape northShape(int level) {
        return level == 0 ? Shapes.or(Block.box(5.4, 0, 5.4, 10.6, 1, 10.6), Block.box(7.3, 1, 7.3, 8.7, 16, 8.7), Block.box(0.2, 14.2, 7.3, 15.8, 16, 8.7))
                : Shapes.or(Block.box(7.3, 0, 7.3, 8.7, 14, 8.7), Block.box(0.2, 0, 7.3, 15.8, 2.8, 8.7), Block.box(3.2, 4, 7.2, 12.8, 13.6, 8.8));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return state.getValue(LEVEL) == 0 ? new PlaceSignBlockEntity(pos, state) : null; }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel sl) || !(level.getBlockEntity(pos) instanceof PlaceSignBlockEntity be)) return;
        TaxiData.Place q = adopt(sl, be, placer instanceof ServerPlayer sp ? sp : null);
        if (placer instanceof ServerPlayer sp && q != null) Net.openPlace(sp, pos, q.name, q.icon);
    }

    /** Запись о месте у этой таблички; если её нет (скопированный дом, старый мир) — заводится. */
    static TaxiData.Place adopt(ServerLevel lv, PlaceSignBlockEntity be, ServerPlayer by) {
        TaxiData d = TaxiData.get(lv.getServer());
        TaxiData.Place q = d.sign(lv.dimension(), be.getBlockPos());
        if (q == null) q = d.add(by == null ? net.minecraft.Util.NIL_UUID : by.getUUID(), by == null ? "" : by.getGameProfile().getName(), lv, be.getBlockPos(), true, be.name().isBlank() ? Component.translatable("place.city_vehicles.default").getString() : be.name(), be.icon(), true);
        if (q != null) be.set(q.name, q.icon);
        return q;
    }

    public static void edit(ServerPlayer p, BlockPos pos, String name, int icon) {
        if (!p.mayBuild() || !p.level().isLoaded(pos) || p.distanceToSqr(Vec3.atCenterOf(pos)) > 100 || !(p.level().getBlockEntity(pos) instanceof PlaceSignBlockEntity be)) return;
        TaxiData.Place q = adopt(p.serverLevel(), be, p);
        if (q == null || !mine(p, q)) return;
        String n = Network.clean(name);
        if (!n.isEmpty() && !n.startsWith("@")) q.name = n;
        q.icon = Math.floorMod(icon, TaxiData.ICONS);
        TaxiData.get(p.server).setDirty();
        be.set(q.name, q.icon);
    }

    private static boolean mine(ServerPlayer p, TaxiData.Place q) { return q.owner.equals(p.getUUID()) || q.owner.equals(net.minecraft.Util.NIL_UUID) || p.hasPermissions(2); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && sp.serverLevel().getBlockEntity(base(state, pos)) instanceof PlaceSignBlockEntity be) {
            TaxiData.Place q = adopt(sp.serverLevel(), be, sp);
            if (q == null) return InteractionResult.CONSUME;
            if (mine(sp, q) && sp.mayBuild()) Net.openPlace(sp, be.getBlockPos(), q.name, q.icon);
            else sp.displayClientMessage(Component.translatable("msg.city_vehicles.place.other", q.by), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && state.getValue(LEVEL) == 0 && level instanceof ServerLevel sl) {
            TaxiData d = TaxiData.get(sl.getServer());
            TaxiData.Place q = d.sign(sl.dimension(), pos);
            if (q != null) d.remove(q.id);
        }
        super.onRemove(state, level, pos, now, moved);
    }
}
