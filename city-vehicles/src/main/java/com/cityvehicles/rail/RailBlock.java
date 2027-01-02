package com.cityvehicles.rail;

import com.cityvehicles.CityVehicles;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Клетка под рельсами. Почти все клетки пустые и ничего не стоят; кусок пути рисует одна из них. */
public final class RailBlock extends Block implements EntityBlock {
    /** Высота полотна в клетке, в шестнадцатых (на подъёмах). */
    public static final IntegerProperty RISE = IntegerProperty.create("rise", 0, 15);
    /** Эта клетка рисует кусок пути. */
    public static final BooleanProperty DRAWS = BooleanProperty.create("draws");
    private static final VoxelShape[] FLOOR = new VoxelShape[16], FRAME = new VoxelShape[16];

    static {
        for (int i = 0; i < 16; i++) {
            FLOOR[i] = Block.box(0, 0, 0, 16, i + 0.75, 16);
            FRAME[i] = Block.box(0, 0, 0, 16, Math.min(16, i + 3), 16);
        }
    }

    public RailBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(RISE, 0).setValue(DRAWS, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(RISE, DRAWS); }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(DRAWS) ? RenderShape.MODEL : RenderShape.INVISIBLE; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return FRAME[s.getValue(RISE)]; }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return FLOOR[s.getValue(RISE)]; }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return net.minecraft.world.phys.shapes.Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected boolean isPathfindable(BlockState s, PathComputationType t) { return true; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(DRAWS) ? new RailBlockEntity(p, s) : null; }
    @Override public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader l, BlockPos p, net.minecraft.world.entity.player.Player pl) { return new ItemStack(CityVehicles.RAIL_ITEM.get()); }

    /** С рельсами в руке и Shift убирается всё, что положили за один раз. */
    @Override
    public BlockState playerWillDestroy(Level lv, BlockPos pos, BlockState s, net.minecraft.world.entity.player.Player p) {
        if (!lv.isClientSide) Rails.whole(p.isShiftKeyDown() && p.getMainHandItem().getItem() instanceof RailItem ? pos : null);
        return super.playerWillDestroy(lv, pos, s, p);
    }

    /** Сломали одну клетку — снимается весь кусок, рельсы возвращаются. */
    @Override
    protected void onRemove(BlockState s, Level lv, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && lv instanceof ServerLevel sl) Rails.broken(sl, pos);
        super.onRemove(s, lv, pos, now, moved);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState s, LootParams.Builder b) {
        net.minecraft.world.phys.Vec3 at = b.getOptionalParameter(LootContextParams.ORIGIN);
        int n = at == null ? 0 : Rails.drops(b.getLevel(), BlockPos.containing(at));
        List<ItemStack> o = new java.util.ArrayList<>();
        for (; n > 0; n -= 64) o.add(new ItemStack(CityVehicles.RAIL_ITEM.get(), Math.min(64, n)));
        return o;
    }
}
