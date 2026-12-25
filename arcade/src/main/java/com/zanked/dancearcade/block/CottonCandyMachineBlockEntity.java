package com.zanked.dancearcade.block;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Plays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

public class CottonCandyMachineBlockEntity extends BlockEntity {
    public static final int SPIN_DURATION = 50; // 2.5 seconds of satisfying spinning!

    private static final DustParticleOptions[] SUGAR_DUST = {
            new DustParticleOptions(new Vector3f(1.00f, 0.68f, 0.85f), 0.90f),
            new DustParticleOptions(new Vector3f(0.52f, 0.86f, 1.00f), 0.90f),
            new DustParticleOptions(new Vector3f(0.52f, 0.96f, 0.84f), 0.90f),
            new DustParticleOptions(new Vector3f(1.00f, 0.88f, 0.68f), 0.90f)
    };

    private int flavor = 0; // 0=Pink, 1=Sky Blue, 2=Mint, 3=Rainbow
    private boolean spinning = false;
    private int spinTicks = 0;
    private float prevSpinProgress = 0f;
    private float spinProgress = 0f;
    private float turn = 0f, prevTurn = 0f, turnSpeed = 2.2f;       // поворот палочки: разгоняется и тормозит плавно
    @Nullable private UUID buyerUUID = null;

    public CottonCandyMachineBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.COTTON_CANDY_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, CottonCandyMachineBlockEntity be) {
        be.prevSpinProgress = be.spinProgress;
        if (level.isClientSide) {
            be.prevTurn = be.turn;
            be.turnSpeed += ((be.spinning ? 24f : 2.2f) - be.turnSpeed) * 0.2f;
            be.turn += be.turnSpeed;
            if (be.turn > 3600f) {
                be.turn -= 3600f;
                be.prevTurn -= 3600f;
            }
        }
        if (!be.spinning) {
            be.spinProgress = 0f;
            return;
        }

        be.spinTicks++;
        be.spinProgress = Mth.clamp(be.spinTicks / (float) SPIN_DURATION, 0f, 1f);

        if (level instanceof ServerLevel sl) {
            if (be.spinTicks % 9 == 1) {
                sl.playSound(null, pos, DanceArcadeMod.COTTON_SPIN.get(), SoundSource.BLOCKS, 0.55f, 0.92f + be.spinProgress * 0.30f);
            }
            if (be.spinTicks % 4 == 0) {
                Direction f = state.getValue(CottonCandyMachineBlock.FACING);
                double[] o = ArcSeat.turn(f, -0.20, 0);
                double px = pos.getX() + 0.5 + o[0];
                double py = pos.getY() + 1.40;
                double pz = pos.getZ() + 0.5 + o[1];
                sl.sendParticles(SUGAR_DUST[Math.floorMod(be.flavor, 4)], px, py, pz, 3, 0.12, 0.10, 0.12, 0.02);
            }
            if (be.spinTicks >= SPIN_DURATION) {
                be.dispenseCandy(sl, pos, state);
            }
        }
    }

    public void cycleFlavor(Player player) {
        if (spinning) return;
        flavor = (flavor + 1) % 4;
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.TAMA_BEEP.get(), SoundSource.BLOCKS, 0.65f, 0.95f + flavor * 0.12f);
        }
        sync();
    }

    public void startSpinning(Player player) {
        if (spinning || !Plays.spend(player)) return;
        spinning = true;
        spinTicks = 0;
        spinProgress = 0f;
        prevSpinProgress = 0f;
        buyerUUID = player.getUUID();
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.COTTON_SPIN.get(), SoundSource.BLOCKS, 0.65f, 0.95f);
        }
        sync();
    }

    private void dispenseCandy(ServerLevel sl, BlockPos pos, BlockState state) {
        spinning = false;
        spinTicks = 0;
        spinProgress = 0f;

        ItemStack candy = switch (Math.floorMod(flavor, 4)) {
            case 1 -> new ItemStack(DanceArcadeMod.COTTON_CANDY_BLUE.get());
            case 2 -> new ItemStack(DanceArcadeMod.COTTON_CANDY_MINT.get());
            case 3 -> new ItemStack(DanceArcadeMod.COTTON_CANDY_RAINBOW.get());
            default -> new ItemStack(DanceArcadeMod.COTTON_CANDY_PINK.get());
        };

        Player buyer = (buyerUUID != null) ? sl.getPlayerByUUID(buyerUUID) : null;
        buyerUUID = null;

        boolean gaveToPlayer = false;
        if (buyer != null && buyer.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 25.0) {
            gaveToPlayer = buyer.getInventory().add(candy);
        }
        if (!gaveToPlayer) {
            Direction f = state.getValue(CottonCandyMachineBlock.FACING);
            double[] o = ArcSeat.turn(f, -0.24, 0.56);
            double dx = pos.getX() + 0.5 + o[0];
            double dy = pos.getY() + 0.42;
            double dz = pos.getZ() + 0.5 + o[1];
            ItemEntity drop = new ItemEntity(sl, dx, dy, dz, candy);
            drop.setDeltaMovement(f.getStepX() * 0.08, 0.14, f.getStepZ() * 0.08);
            sl.addFreshEntity(drop);
        }

        sl.playSound(null, pos, DanceArcadeMod.COTTON_READY.get(), SoundSource.BLOCKS, 0.95f, 1.05f);
        sl.sendParticles(SUGAR_DUST[Math.floorMod(flavor, 4)], pos.getX() + 0.5, pos.getY() + 1.40, pos.getZ() + 0.5, 14, 0.25, 0.20, 0.25, 0.04);
        sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 1.55, pos.getZ() + 0.5, 4, 0.22, 0.15, 0.22, 0.02);

        // Gently auto-advance flavor next time so players naturally discover all 4 pastel clouds!
        flavor = (flavor + 1) % 4;
        sync();
    }

    public int getFlavor() { return flavor; }
    public boolean isSpinning() { return spinning; }
    public float getTurn(float pt) { return Mth.lerp(pt, prevTurn, turn); }
    public float getSpinProgress(float pt) { return Mth.lerp(pt, prevSpinProgress, spinProgress); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Flavor", flavor);
        tag.putBoolean("Spinning", spinning);
        tag.putInt("SpinTicks", spinTicks);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        flavor = Math.floorMod(tag.getInt("Flavor"), 4);
        spinning = tag.getBoolean("Spinning");
        spinTicks = tag.getInt("SpinTicks");
        spinProgress = spinning ? Mth.clamp(spinTicks / (float) SPIN_DURATION, 0f, 1f) : 0f;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
