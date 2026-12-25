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

public class KingHammerBlockEntity extends BlockEntity {
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.88f, 0.25f), 1.0f);

    private int lastScore = 0;
    private int highScore = 750;
    private int cooldown = 0;
    private int swingId = 0;

    // Silky local animations on both client & server
    private float anvilPress = 0f, prevAnvilPress = 0f;
    private float barLevel = 0f, prevBarLevel = 0f;   // 0..10 glowing star tiers!
    private float targetBarLevel = 0f;
    private float shake = 0f, prevShake = 0f;
    private float ready = 0f, prevReady = 0f;                       // 1 — игрок подошёл, молоток поднят над кнопкой
    private float smash = 0f, prevSmash = 0f;                       // 1 — молоток опущен
    private float bell = 0f, prevBell = 0f;
    private int swingAge = 99;                                      // тиков с начала удара
    private static final int HIT_TICK = 3;
    private boolean occupied = false;
    @Nullable private UUID activePlayer = null;
    /** Одна игра с карточки — три удара; недобитые остаются за тем, кто заплатил. */
    public static final int HITS = 3;
    private int left = 0;
    @Nullable private UUID payer = null;

    public KingHammerBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.KING_HAMMER_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, KingHammerBlockEntity be) {
        be.prevAnvilPress = be.anvilPress;
        be.prevBarLevel = be.barLevel;
        be.prevShake = be.shake;
        be.prevReady = be.ready;
        be.prevSmash = be.smash;
        be.prevBell = be.bell;
        be.bell *= 0.93f;
        if (be.swingAge < 99) be.swingAge++;
        be.ready = Mth.clamp(be.ready + (be.occupied || be.swingAge < 26 ? 0.14f : -0.09f), 0f, 1f);
        if (be.swingAge <= HIT_TICK) be.smash = be.swingAge * be.swingAge / (float) (HIT_TICK * HIT_TICK);   // разгоняется к удару
        else if (be.swingAge < 9) be.smash = 1f - 0.10f * Mth.sin((be.swingAge - HIT_TICK) / 6f * Mth.PI);    // чуть отскочил
        else be.smash = Math.max(0f, be.smash - 0.12f);
        if (be.swingAge == HIT_TICK) be.impact();

        be.anvilPress *= 0.72f; if (be.anvilPress < 0.005f) be.anvilPress = 0f;
        be.shake *= 0.76f;      if (be.shake < 0.005f) be.shake = 0f;

        if (be.cooldown > 0) {
            be.cooldown--;
            if (be.swingAge >= HIT_TICK) be.barLevel += (be.targetBarLevel - be.barLevel) * 0.24f;
        } else {
            be.barLevel *= 0.90f;
            if (be.barLevel < 0.05f) be.barLevel = 0f;
        }

        if (level.isClientSide) return;
        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p == null || p.isRemoved() || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                be.activePlayer = null;
                be.occupied = false;
                be.sync();
            }
        }
    }

    public boolean joinPlayer(Player player) {
        if (!ArcSeat.free(level, worldPosition, activePlayer, player)) return false;
        if (!owns(player) && !Plays.ready(player)) return false;
        activePlayer = player.getUUID();
        occupied = true;
        sync();
        return true;
    }

    public void leavePlayer(Player player) {
        if (activePlayer != null && activePlayer.equals(player.getUUID())) {
            activePlayer = null;
            occupied = false;
            sync();
        }
    }

    private boolean owns(Player player) { return left > 0 && player.getUUID().equals(payer); }
    public int getHitsLeft() { return left; }

    public void triggerSmash(Player player, float power01) {
        if (cooldown > 12 || !player.getUUID().equals(activePlayer) || !Float.isFinite(power01)) return;
        if (!owns(player)) {
            if (!Plays.spend(player)) return;
            left = HITS;
            payer = player.getUUID();
        }
        left--;
        float p = Mth.clamp(power01, 0.10f, 1.0f);
        lastScore = Math.round(120f + p * 879f);
        if (lastScore > highScore) highScore = lastScore;
        targetBarLevel = Mth.clamp(p * 10.0f, 1.0f, 10.0f);
        barLevel = 0f;
        swingAge = 0;
        cooldown = 42;
        swingId++;
        sync();
    }

    /** Молоток коснулся кнопки: звук, искры и огоньки — ровно в этот момент. */
    private void impact() {
        float p = Mth.clamp((lastScore - 120f) / 879f, 0.10f, 1.0f);
        anvilPress = 1.0f;
        shake = 0.45f + p * 0.55f;
        barLevel = 0.5f;
        if (lastScore >= 880) bell = prevBell = 1.0f;

        if (level instanceof ServerLevel sl) {
            Tickets.award(sl, worldPosition, activePlayer == null ? null : sl.getPlayerByUUID(activePlayer), "hammer", lastScore >= 990 ? 4 : lastScore >= 960 ? 3 : lastScore >= 880 ? 2 : 1, lastScore >= 997);
            double[] o = ArcSeat.turn(getBlockState().getValue(KingHammerBlock.FACING), 0, 0.45);
            double wx = worldPosition.getX() + 0.5 + o[0], wy = worldPosition.getY() + 0.40, wz = worldPosition.getZ() + 0.5 + o[1];
            sl.playSound(null, worldPosition, DanceArcadeMod.MOLE_BONK.get(), SoundSource.BLOCKS, 1.0f, 0.72f + p * 0.25f);
            sl.sendParticles(ParticleTypes.CRIT, wx, wy, wz, 10 + (int) (p * 12), 0.25, 0.20, 0.25, 0.14);
            if (lastScore >= 880) {
                sl.playSound(null, worldPosition, DanceArcadeMod.CLAW_WIN.get(), SoundSource.BLOCKS, 0.95f, 1.25f);
                sl.sendParticles(GOLD_SPARK, worldPosition.getX() + 0.5, worldPosition.getY() + 2.80, worldPosition.getZ() + 0.5, 22, 0.34, 0.30, 0.34, 0.05);
                sl.sendParticles(ParticleTypes.END_ROD, worldPosition.getX() + 0.5, worldPosition.getY() + 2.95, worldPosition.getZ() + 0.5, 10, 0.26, 0.24, 0.26, 0.04);
            } else {
                sl.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.75f, 0.90f + p * 0.45f);
            }
        }
        sync();
    }

    public int getLastScore() { return lastScore; }
    public int getHighScore() { return highScore; }
    public boolean isBusy() { return cooldown > 14; }
    public float getReady(float pt) { return Mth.lerp(pt, prevReady, ready); }
    public float getSmash(float pt) { return Mth.lerp(pt, prevSmash, smash); }
    public float getBellRing(float pt) { return Mth.lerp(pt, prevBell, bell); }
    public float getAnvilPress(float pt) { return Mth.lerp(pt, prevAnvilPress, anvilPress); }
    public float getBarLevel(float pt) { return Mth.lerp(pt, prevBarLevel, barLevel); }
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
        tag.putInt("CD", cooldown); tag.putInt("SwId", swingId);
        tag.putFloat("TgtBar", targetBarLevel);
        tag.putBoolean("Occ", occupied);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        left = tag.getInt("Left");
        payer = tag.hasUUID("Payer") ? tag.getUUID("Payer") : null;
        lastScore = tag.getInt("Last"); highScore = Math.max(750, tag.getInt("High"));
        cooldown = tag.getInt("CD"); targetBarLevel = tag.getFloat("TgtBar");
        int sw = tag.getInt("SwId");
        if (sw != swingId) {
            swingId = sw;
            if (cooldown > 36) {                                  // удар только что начался; при входе в мир старый удар не повторяем
                swingAge = 0;
                barLevel = 0f;
            }
        }
        occupied = level != null && tag.getBoolean("Occ");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
