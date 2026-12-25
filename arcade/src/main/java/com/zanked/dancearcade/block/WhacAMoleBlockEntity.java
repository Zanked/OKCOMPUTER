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

import java.util.Random;
import java.util.UUID;

public class WhacAMoleBlockEntity extends BlockEntity {
    public static final int HOLE_COUNT = 7;
    public static final int ROUND_TICKS = 600; // 30 seconds
    private static final Random RNG = new Random();
    private static final DustParticleOptions GOLD_DUST = new DustParticleOptions(new Vector3f(1.0f, 0.85f, 0.22f), 0.95f);

    // Mole types: 0=none, 1=orange hamster (+100), 2=golden hamster (+300), 3=bomb mole (-150)
    private final int[] moleType = new int[HOLE_COUNT];
    private final int[] lastVisibleType = new int[HOLE_COUNT]; // Remembered while ducking down so visuals & coyote-hits stay crisp!
    private final int[] moleTimer = new int[HOLE_COUNT];
    private final int[] coyoteTicks = new int[HOLE_COUNT]; // 4-tick fair hit window right as a mole ducks!
    private final float[] moleAnim = new float[HOLE_COUNT];
    private final float[] prevMoleAnim = new float[HOLE_COUNT];
    private final float[] bonkSquish = new float[HOLE_COUNT];
    private final float[] prevBonkSquish = new float[HOLE_COUNT];

    private boolean playing = false;
    private boolean finished = false;
    private int timeLeft = 0;
    private int spawnCooldown = 4;
    private int score = 0;
    private int combo = 0;
    private int bestScore = 0;

    @Nullable
    private UUID activePlayer = null;
    private int hoverHole = 3;
    private float hammerStrike = 0.0f;
    private float prevHammerStrike = 0.0f;
    private float cabinetShake = 0.0f;
    private float prevCabinetShake = 0.0f;
    private int lastWhackId = 0;

    public WhacAMoleBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.WHAC_BE.get(), pos, state);
        for (int i = 0; i < HOLE_COUNT; i++) lastVisibleType[i] = 1;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WhacAMoleBlockEntity be) {
        be.prevHammerStrike = be.hammerStrike;
        be.prevCabinetShake = be.cabinetShake;

        be.hammerStrike *= 0.68f;
        if (be.hammerStrike < 0.008f) be.hammerStrike = 0.0f;
        be.cabinetShake *= 0.80f;
        if (be.cabinetShake < 0.008f) be.cabinetShake = 0.0f;

        // Smooth pop-up & bonk-squish interpolation on both client & server
        for (int i = 0; i < HOLE_COUNT; i++) {
            be.prevMoleAnim[i] = be.moleAnim[i];
            be.prevBonkSquish[i] = be.bonkSquish[i];
            if (be.coyoteTicks[i] > 0) be.coyoteTicks[i]--;

            float target;
            if (!be.playing) {
                if (be.finished) {
                    target = 0.0f;
                } else {
                    float wave = Mth.sin((level.getGameTime() * 0.055f) + i * 1.05f);
                    target = wave > 0.35f ? 0.68f : 0.0f;
                }
            } else {
                target = (be.moleType[i] > 0) ? 1.0f : 0.0f;
            }
            float spd = (target > be.moleAnim[i]) ? 0.44f : 0.36f;
            be.moleAnim[i] += (target - be.moleAnim[i]) * spd;

            be.bonkSquish[i] *= 0.74f;
            if (be.bonkSquish[i] < 0.005f) be.bonkSquish[i] = 0.0f;
        }

        if (level.isClientSide || !be.playing) return;

        // Validate active player still nearby
        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p == null || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 49.0) {
                be.stopGame(false);
                return;
            }
        }

        be.timeLeft--;
        boolean dirty = false;

        // Countdown active moles
        for (int i = 0; i < HOLE_COUNT; i++) {
            if (be.moleType[i] > 0) {
                be.moleTimer[i]--;
                if (be.moleTimer[i] <= 0) {
                    int prev = be.moleType[i];
                    be.moleType[i] = 0;
                    be.coyoteTicks[i] = (prev == 1 || prev == 2) ? 4 : 0;
                    if (prev != 3 && be.combo > 0) {
                        be.combo = 0;
                    }
                    dirty = true;
                }
            }
        }

        // Responsive escalating spawn loop
        float progress = 1.0f - (be.timeLeft / (float) ROUND_TICKS);
        if (--be.spawnCooldown <= 0) {
            int activeCount = 0;
            for (int t : be.moleType) if (t > 0) activeCount++;
            int maxSimultaneous = progress > 0.55f ? 3 : 2;
            if (activeCount < maxSimultaneous) {
                int hole = be.pickFreeHole();
                if (hole != -1) {
                    float roll = RNG.nextFloat();
                    int type = (roll < 0.18f) ? 2 : (roll < 0.30f ? 3 : 1);
                    be.moleType[hole] = type;
                    be.lastVisibleType[hole] = type;
                    be.coyoteTicks[hole] = 0;
                    be.moleTimer[hole] = Math.max(18, (int) Mth.lerp(progress, 36, 19));
                    level.playSound(null, pos, DanceArcadeMod.MOLE_POP.get(), SoundSource.BLOCKS, 0.48f, type == 2 ? 1.35f : 1.0f);
                    dirty = true;
                }
            }
            be.spawnCooldown = Math.max(7, (int) Mth.lerp(progress, 16, 8));
        }

        if (be.timeLeft <= 0) {
            be.stopGame(true);
            return;
        }

        if (dirty || be.timeLeft % 20 == 0) {
            be.sync();
        }
    }

    private int pickFreeHole() {
        for (int tries = 0; tries < 12; tries++) {
            int idx = RNG.nextInt(HOLE_COUNT);
            if (moleType[idx] == 0 && moleAnim[idx] < 0.15f) return idx;
        }
        for (int i = 0; i < HOLE_COUNT; i++) {
            if (moleType[i] == 0) return i;
        }
        return -1;
    }

    /** Когда кончился прошлый раунд. */
    private long over = Long.MIN_VALUE / 2;

    /** Ещё раунд за одну игру с карточки. */
    public void again(Player player) {
        if (playing || !isActivePlayer(player.getUUID()) || level == null || level.getGameTime() - over < Plays.PAUSE) return;
        if (Plays.spend(player)) startGame(player);
    }

    public void startGame(Player player) {
        for (int i = 0; i < HOLE_COUNT; i++) {
            moleType[i] = 0;
            moleTimer[i] = 0;
            coyoteTicks[i] = 0;
            bonkSquish[i] = 0f;
            lastVisibleType[i] = 1;
        }
        this.playing = true;
        this.finished = false;
        this.timeLeft = ROUND_TICKS;
        this.spawnCooldown = 3; // First hamster pops up immediately!
        this.score = 0;
        this.combo = 0;
        this.hoverHole = 3;
        this.activePlayer = player.getUUID();
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.8f, 1.15f);
        }
        sync();
    }

    public void stopIfPlayer(Player player) {
        if (activePlayer != null && activePlayer.equals(player.getUUID())) {
            stopGame(false);
        }
    }

    public void stopGame(boolean completedRound) {
        this.playing = false;
        this.finished = completedRound;
        for (int i = 0; i < HOLE_COUNT; i++) {
            moleType[i] = 0;
            moleTimer[i] = 0;
            coyoteTicks[i] = 0;
        }
        if (score > bestScore) bestScore = score;

        if (completedRound && level instanceof ServerLevel sl) {
            over = sl.getGameTime();
            Tickets.award(sl, worldPosition, activePlayer == null ? null : sl.getPlayerByUUID(activePlayer), "mole", Tickets.forScore(score, 15000), score >= 15000);
            sl.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 1.0f, 1.3f);
            sl.sendParticles(ParticleTypes.HEART, worldPosition.getX() + 0.5, worldPosition.getY() + 1.25, worldPosition.getZ() + 0.5, 10, 0.35, 0.25, 0.35, 0.03);
        }
        if (!completedRound) {
            this.activePlayer = null;
        }
        sync();
    }

    public void setHoverHole(Player player, int hole) {
        if (hole < 0 || hole >= HOLE_COUNT) return;
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) return;
        if (this.hoverHole != hole) {
            this.hoverHole = hole;
            sync();
        }
    }

    public void whackHole(Player player, int hole) {
        if (!playing) {
            again(player);
            return;
        }
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) return;
        if (hole < 0 || hole >= HOLE_COUNT) return;

        this.hoverHole = hole;
        this.hammerStrike = 1.0f;
        this.lastWhackId++;

        int type = moleType[hole];
        // Fair 4-tick coyote grace window if the mole just started ducking!
        if (type == 0 && coyoteTicks[hole] > 0) {
            type = lastVisibleType[hole];
            coyoteTicks[hole] = 0;
        }

        double px = worldPosition.getX() + 0.5;
        double py = worldPosition.getY() + 0.85;
        double pz = worldPosition.getZ() + 0.5;

        if (type == 1 || type == 2) {
            moleType[hole] = 0;
            moleTimer[hole] = 0;
            coyoteTicks[hole] = 0;
            bonkSquish[hole] = 1.0f;
            combo++;
            int pts = (type == 2) ? (300 + combo * 25) : (100 + combo * 15);
            score += pts;
            if (score > bestScore) bestScore = score;

            if (level instanceof ServerLevel sl) {
                float pitch = (type == 2 ? 1.25f : 0.95f) + Math.min(combo, 12) * 0.025f;
                sl.playSound(null, worldPosition, DanceArcadeMod.MOLE_BONK.get(), SoundSource.BLOCKS, 0.95f, pitch);
                sl.sendParticles(ParticleTypes.CRIT, px, py, pz, 9, 0.25, 0.14, 0.25, 0.12);
                if (type == 2) {
                    sl.sendParticles(GOLD_DUST, px, py + 0.10, pz, 12, 0.28, 0.18, 0.28, 0.03);
                    sl.sendParticles(ParticleTypes.HEART, px, py + 0.22, pz, 4, 0.20, 0.15, 0.20, 0.02);
                }
            }
        } else if (type == 3) {
            moleType[hole] = 0;
            moleTimer[hole] = 0;
            coyoteTicks[hole] = 0;
            bonkSquish[hole] = 1.0f;
            combo = 0;
            score = Math.max(0, score - 150);
            cabinetShake = 1.0f;
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.MOLE_BOMB.get(), SoundSource.BLOCKS, 0.95f, 1.0f);
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, px, py + 0.08, pz, 10, 0.25, 0.15, 0.25, 0.04);
                sl.sendParticles(ParticleTypes.FLAME, px, py + 0.08, pz, 6, 0.18, 0.12, 0.18, 0.04);
            }
        } else {
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.HAMMER_SQUEAK.get(), SoundSource.BLOCKS, 0.55f, 0.85f + RNG.nextFloat() * 0.18f);
            }
        }
        sync();
    }

    public boolean isPlaying() { return playing; }
    public boolean isFinished() { return finished; }
    public boolean isActivePlayer(UUID id) { return activePlayer == null || activePlayer.equals(id); }
    public int getTimeLeftSeconds() { return (timeLeft + 19) / 20; }
    public int getScore() { return score; }
    public int getCombo() { return combo; }
    public int getBestScore() { return bestScore; }
    public int getHoverHole() { return hoverHole; }
    public int getMoleType(int i) { return (i >= 0 && i < HOLE_COUNT) ? moleType[i] : 0; }
    public int getVisibleMoleType(int i) {
        if (i < 0 || i >= HOLE_COUNT) return 1;
        return moleType[i] > 0 ? moleType[i] : lastVisibleType[i];
    }
    public float getMoleAnim(int i, float pt) { return Mth.lerp(pt, prevMoleAnim[i], moleAnim[i]); }
    public float getBonkSquish(int i, float pt) { return Mth.lerp(pt, prevBonkSquish[i], bonkSquish[i]); }
    public float getHammerStrike(float pt) { return Mth.lerp(pt, prevHammerStrike, hammerStrike); }
    public float getCabinetShake(float pt) { return Mth.lerp(pt, prevCabinetShake, cabinetShake); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Playing", playing);
        tag.putBoolean("Finished", finished);
        tag.putInt("TimeLeft", timeLeft);
        tag.putInt("Score", score);
        tag.putInt("Combo", combo);
        tag.putInt("BestScore", bestScore);
        tag.putInt("HoverHole", hoverHole);
        tag.putInt("WhackId", lastWhackId);
        tag.putFloat("Shake", cabinetShake);
        tag.putIntArray("MoleTypes", moleType);
        if (activePlayer != null) tag.putUUID("ActivePlayer", activePlayer);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        playing = tag.getBoolean("Playing");
        finished = tag.getBoolean("Finished");
        timeLeft = tag.getInt("TimeLeft");
        score = tag.getInt("Score");
        combo = tag.getInt("Combo");
        bestScore = tag.getInt("BestScore");
        hoverHole = Mth.clamp(tag.getInt("HoverHole"), 0, HOLE_COUNT - 1);
        int whackId = tag.getInt("WhackId");
        if (whackId != this.lastWhackId) {
            this.lastWhackId = whackId;
            this.hammerStrike = 1.0f;
            if (hoverHole >= 0 && hoverHole < HOLE_COUNT) this.bonkSquish[hoverHole] = 1.0f;
        }
        if (tag.getFloat("Shake") > this.cabinetShake) this.cabinetShake = tag.getFloat("Shake");
        int[] types = tag.getIntArray("MoleTypes");
        if (types.length == HOLE_COUNT) {
            for (int i = 0; i < HOLE_COUNT; i++) {
                moleType[i] = types[i];
                if (types[i] > 0) lastVisibleType[i] = types[i];
            }
        }
        activePlayer = tag.hasUUID("ActivePlayer") ? tag.getUUID("ActivePlayer") : null;
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            playing = finished = false;
            activePlayer = null;
            java.util.Arrays.fill(moleType, 0);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
