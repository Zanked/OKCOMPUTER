package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Педаль: наступил — включилась, наступил ещё раз — выключилась. Звук меняется у всех музыкантов рядом. */
public class PedalBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty ON = BooleanProperty.create("on");
    public static final int ECHO = 0, WAH = 1, OCTAVE = 2;
    public static final String[] NAMES = {"echo", "wah", "octave"};
    private static final MapCodec<PedalBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.INT.fieldOf("kind").forGetter(b -> b.kind), propertiesCodec()).apply(i, PedalBlock::new));
    private static final VoxelShape NS = Block.box(4, 0, 3, 12, 2.5, 13), WE = Block.box(3, 0, 4, 13, 2.5, 12);
    public final int kind;

    public PedalBlock(int kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ON, false));
    }

    @Override protected MapCodec<PedalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ON); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FACING).getAxis() == Direction.Axis.Z ? NS : WE; }
    /** Зрители педали обходят: включать их — дело музыканта. */
    @Override protected boolean isPathfindable(BlockState s, net.minecraft.world.level.pathfinder.PathComputationType t) { return false; }
    @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return canSupportCenter(l, p.below(), Direction.UP); }
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos q) { return d == Direction.DOWN && !s.canSurvive(l, p) ? Blocks.AIR.defaultBlockState() : s; }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (!l.isClientSide) toggle(s, l, p, who);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    public void toggle(BlockState s, Level l, BlockPos p, Player who) {
        boolean on = !s.getValue(ON);
        l.setBlock(p, s.setValue(ON, on), 3);
        l.playSound(null, p, Soundgarden.KNOB.get(), SoundSource.BLOCKS, 0.9F, on ? 1.25F : 0.95F);
        who.displayClientMessage(Component.translatable("pedal.soundgarden." + (on ? "switch_on" : "switch_off"), Component.translatable("pedal.soundgarden." + NAMES[kind])), true);
    }
}
