package com.zanked.dancearcade.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.network.DinoFocusPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public class DinoDentistBlock extends BaseEntityBlock {
    public static final MapCodec<DinoDentistBlock> CODEC = RecordCodecBuilder.mapCodec(inst ->
            inst.group(
                    propertiesCodec(),
                    Codec.INT.optionalFieldOf("variant", 0).forGetter(b -> b.variant)
            ).apply(inst, DinoDentistBlock::new)
    );
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    // Compact tabletop toy hitbox!
    private static final VoxelShape SOUTH = Block.box(4.3, 0.0, 0.0, 11.7, 7.0, 12.6), NORTH = Block.box(4.3, 0.0, 3.4, 11.7, 7.0, 16.0);
    private static final VoxelShape EAST = Block.box(0.0, 0.0, 4.3, 12.6, 7.0, 11.7), WEST = Block.box(3.4, 0.0, 4.3, 16.0, 7.0, 11.7);

    public final int variant;

    public DinoDentistBlock(Properties properties, int variant) {
        super(properties);
        this.variant = variant;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) { case NORTH -> NORTH; case EAST -> EAST; case WEST -> WEST; default -> SOUTH; };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DinoDentistBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, DanceArcadeMod.DINO_BE.get(), DinoDentistBlockEntity::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DinoDentistBlockEntity be) {
            if (player.isShiftKeyDown()) {
                be.resetGame(player);
            } else {
                be.joinPlayer(player);
                if (player instanceof ServerPlayer sp) {
                    PacketDistributor.sendToPlayer(sp, new DinoFocusPayload(pos, true));
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
