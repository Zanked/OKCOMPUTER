package com.zanked.dancearcade.block;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.Tickets;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

public class BoxingMachineBlockEntity extends BlockEntity {
    private static final DustParticleOptions RED_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.35f, 0.22f), 1.0f);
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.88f, 0.25f), 1.0f);

    private int lastScore = 0;
    private int highScore = 700;
    private int cooldown = 0;
    private int punchId = 0;

    // Realistic damped spring pendulum for the hanging black speed bag (runs locally at 20Hz + partialTick!)
    private float bagAngle = 0f, prevBagAngle = 0f, bagVel = 0f;
    private float displayScore = 0f, prevDisplayScore = 0f;
    private float shake = 0f, prevShake = 0f;
    @Nullable private UUID activePlayer = null;
    /** Одна игра с карточки — три удара; недобитые остаются за тем, кто заплатил. */
    public static final int HITS = 3;
    private int left = 0;
    @Nullable private UUID payer = null;

    public BoxingMachineBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.BOXING_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, BoxingMachineBlockEntity be) {
        be.prevBagAngle = be.bagAngle;
        be.prevDisplayScore = be.displayScore;
        be.prevShake = be.shake;

        // Smooth spring pendulum back toward 0 deg (clamped max 108 deg inside hood!)
        be.bagVel += -be.bagAngle * 0.22f;
        be.bagVel *= 0.80f;
        be.bagAngle += be.bagVel;
        if (be.bagAngle > 108f) { be.bagAngle = 108f; be.bagVel = -Math.abs(be.bagVel) * 0.45f; }
        if (be.bagAngle < -28f) { be.bagAngle = -28f; be.bagVel =  Math.abs(be.bagVel) * 0.45f; }

        be.displayScore += (be.lastScore - be.displayScore) * 0.28f;
        be.shake *= 0.76f; if (be.shake < 0.005f) be.shake = 0f;
        if (be.cooldown > 0) be.cooldown--;

        if (level.isClientSide) return;
        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p == null || p.isRemoved() || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                be.activePlayer = null;
                be.sync();
            }
        }
    }

    public boolean joinPlayer(Player player) {
        if (!ArcSeat.free(level, worldPosition, activePlayer, player)) return false;
        if (!owns(player) && !Plays.ready(player)) return false;
        activePlayer = player.getUUID();
        sync();
        return true;
    }

    public void leavePlayer(Player player) {
        if (activePlayer != null && activePlayer.equals(player.getUUID())) {
            activePlayer = null;
            sync();
        }
    }

    private boolean owns(Player player) { return left > 0 && player.getUUID().equals(payer); }
    public int getHitsLeft() { return left; }

    public void triggerPunch(Player player, float power01) {
        if (cooldown > 12 || !player.getUUID().equals(activePlayer) || !Float.isFinite(power01)) return;
        if (!owns(player)) {
            if (!Plays.spend(player)) return;
            left = HITS;
            payer = player.getUUID();
        }
        left--;
        float p = Mth.clamp(power01, 0.10f, 1.0f);
        lastScore = Math.round(140f + p * 859f);
        if (lastScore > highScore) highScore = lastScore;
        bagVel = 34f + p * 54f;
        displayScore = 0f;
        shake = 0.45f + p * 0.60f;
        cooldown = 40;
        punchId++;

        if (level instanceof ServerLevel sl) {
            Tickets.award(sl, worldPosition, player, "boxing", lastScore >= 990 ? 4 : lastScore >= 960 ? 3 : lastScore >= 880 ? 2 : 1, lastScore >= 997);
            double[] o = ArcSeat.turn(getBlockState().getValue(BoxingMachineBlock.FACING), 0, 0.30);
            double wx = worldPosition.getX() + 0.5 + o[0], wy = worldPosition.getY() + 1.30, wz = worldPosition.getZ() + 0.5 + o[1];
            sl.playSound(null, worldPosition, DanceArcadeMod.HOCKEY_HIT.get(), SoundSource.BLOCKS, 1.0f, 0.58f + p * 0.22f);
            sl.sendParticles(RED_SPARK, wx, wy, wz, 12 + (int) (p * 10), 0.25, 0.20, 0.25, 0.06);
            sl.sendParticles(ParticleTypes.CRIT, wx, wy, wz, 10, 0.22, 0.22, 0.22, 0.14);
            if (lastScore >= 880) {
                sl.playSound(null, worldPosition, DanceArcadeMod.CLAW_WIN.get(), SoundSource.BLOCKS, 0.95f, 1.15f);
                sl.sendParticles(GOLD_SPARK, wx, wy + 1.00, wz, 22, 0.34, 0.26, 0.34, 0.05);
            } else {
                sl.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.72f, 0.85f + p * 0.40f);
            }
        }
        sync();
    }

    public int getLastScore() { return lastScore; }
    public int getDisplayScore(float pt) { return Math.round(Mth.lerp(pt, prevDisplayScore, displayScore)); }
    public int getHighScore() { return highScore; }
    public boolean isBusy() { return cooldown > 14; }
    public float getBagAngle(float pt) { return Mth.lerp(pt, prevBagAngle, bagAngle); }
    public float getShake(float pt) { return Mth.lerp(pt, prevShake, shake); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putInt("Left", left);
        if (payer != null) tag.putUUID("Payer", payer);
        tag.putInt("Last", lastScore); tag.putInt("High", highScore);
        tag.putInt("CD", cooldown); tag.putInt("PId", punchId);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        left = tag.getInt("Left");
        payer = tag.hasUUID("Payer") ? tag.getUUID("Payer") : null;
        lastScore = tag.getInt("Last"); highScore = Math.max(700, tag.getInt("High"));
        cooldown = tag.getInt("CD");
        int pid = tag.getInt("PId");
        if (pid != punchId) {
            punchId = pid;
            if (cooldown <= 34) return;                          // старый удар при входе в мир не повторяем
            float p = Mth.clamp((lastScore - 140f) / 859f, 0.1f, 1.0f);
            bagVel = 34f + p * 54f;
            displayScore = 0f;
            shake = 0.85f;
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
