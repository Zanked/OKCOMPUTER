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

public class DuckPartyBlockEntity extends BlockEntity {
    public static final int DUCK_COUNT = 6; // 3 on back rail, 3 on front rail!
    public static final int ROUND_TICKS = 600;
    public static final float[] RAIL_Z = {-0.24f, -0.24f, -0.24f, 0.08f, 0.08f, 0.08f};
    private static final float[] RAIL_SPEED = {0.022f, 0.022f, 0.022f, -0.026f, -0.026f, -0.026f};
    private static final Random RNG = new Random();
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.88f, 0.30f), 0.90f);

    // Duck types: 0=yellow (+100), 1=golden (+300), 2=grumpy bomb (-150)
    private final int[] duckType = {0, 1, 0, 0, 2, 0};
    private final int[] shownType = {0, 1, 0, 0, 2, 0};             // сбитая утка падает такой, какой была
    private final int[] knockTimer = new int[DUCK_COUNT];
    private final float[] duckFlip = new float[DUCK_COUNT];
    private final float[] prevDuckFlip = new float[DUCK_COUNT];
    private float railPhase = 0f, prevRailPhase = 0f;
    private float btnBounce = 0f, prevBtnBounce = 0f;

    private boolean playing = false;
    private boolean finished = false;
    private int timeLeft = 0;
    private int score = 0;
    private int bestScore = 0;
    private int combo = 0;
    @Nullable private UUID activePlayer = null;
    /** Когда кончился прошлый раунд. */
    private long over = Long.MIN_VALUE / 2;

    public DuckPartyBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.DUCK_PARTY_BE.get(), pos, state);
    }

    public float getDuckCos(int i, float pt) { return getDuckX(i, pt) / 0.34f; }
    public float getDuckSin(int i, float pt) { return (getDuckZ(i, pt) + 0.07f) / 0.17f; }

    public float getDuckX(int i, float pt) {
        float ph = Mth.lerp(pt, prevRailPhase, railPhase);
        float angle = (float) (i * (Math.PI * 2.0 / DUCK_COUNT)) + ph * 0.055f;
        return Mth.cos(angle) * 0.34f;
    }

    public float getDuckZ(int i, float pt) {
        float ph = Mth.lerp(pt, prevRailPhase, railPhase);
        float angle = (float) (i * (Math.PI * 2.0 / DUCK_COUNT)) + ph * 0.055f;
        return -0.07f + Mth.sin(angle) * 0.17f;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, DuckPartyBlockEntity be) {
        be.prevRailPhase = be.railPhase;
        be.prevBtnBounce = be.btnBounce;
        be.railPhase += be.playing ? 1.35f : 0.55f;
        be.btnBounce *= 0.65f;
        if (be.btnBounce < 0.005f) be.btnBounce = 0f;

        for (int i = 0; i < DUCK_COUNT; i++) {
            be.prevDuckFlip[i] = be.duckFlip[i];
            float target = (be.knockTimer[i] > 0) ? 1.0f : 0.0f;
            be.duckFlip[i] += (target - be.duckFlip[i]) * 0.42f;
            if (be.knockTimer[i] > 0) be.knockTimer[i]--;
            if (be.knockTimer[i] == 0) be.shownType[i] = be.duckType[i];
        }

        if (level.isClientSide) return;

        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p == null || p.isRemoved() || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                be.activePlayer = null;
                be.playing = false;
                be.sync();
            }
        }

        if (be.playing) {
            be.timeLeft--;
            if (be.timeLeft <= 0) {
                be.playing = false;
                be.finished = true;
                if (be.score > be.bestScore) be.bestScore = be.score;
                be.over = level.getGameTime();
                Tickets.award(level, pos, be.activePlayer == null ? null : level.getPlayerByUUID(be.activePlayer), "ducks", Tickets.forScore(be.score, 20000), be.score >= 20000);
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, pos, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.95f, 1.25f);
                    sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 1.35, pos.getZ() + 0.5, 8, 0.35, 0.25, 0.35, 0.03);
                }
                be.sync();
            } else if (be.timeLeft % 20 == 0) {
                be.sync();
            }
        }
    }

    public boolean joinPlayer(Player player) {
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) {
            if (level != null) {
                Player ex = level.getPlayerByUUID(activePlayer);
                if (ex != null && !ex.isRemoved() && ex.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= 49.0) {
                    return false;
                }
            }
        }
        if (!playing) {
            if (!Plays.spend(player)) return false;
            startRound();
        }
        activePlayer = player.getUUID();
        sync();
        return true;
    }

    public void leavePlayer(Player player) {
        if (activePlayer != null && activePlayer.equals(player.getUUID())) {
            activePlayer = null;
            playing = false;
            sync();
        }
    }

    public boolean isSeated(Player player) { return player.getUUID().equals(activePlayer); }

    /** Ещё раунд за одну игру с карточки. */
    public void again(Player player) {
        if (playing || !isSeated(player) || level == null || level.getGameTime() - over < Plays.PAUSE) return;
        if (Plays.spend(player)) startRound();
    }

    public void startRound() {
        playing = true;
        finished = false;
        timeLeft = ROUND_TICKS;
        score = 0;
        combo = 0;
        for (int i = 0; i < DUCK_COUNT; i++) {
            knockTimer[i] = 0;
            duckType[i] = rollType();
        }
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.75f, 1.1f);
        }
        sync();
    }

    private int rollType() {
        int r = RNG.nextInt(10);
        if (r == 0 || r == 1) return 1; // Golden +300
        if (r == 2) return 2;           // Bomb -150
        return 0;                       // Yellow +100
    }

    public void shootAt(Player player, float lx, float lz) {
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) return;
        if (!playing) { again(player); return; }
        btnBounce = 1.0f;

        int hitIdx = -1;
        float bestD = 0.21f; // Generous fun hit radius!
        for (int i = 0; i < DUCK_COUNT; i++) {
            if (knockTimer[i] > 0) continue;
            float dx = lx - getDuckX(i, 1.0f);
            float dz = lz - getDuckZ(i, 1.0f);
            float d = (float) Math.hypot(dx, dz);
            if (d < bestD) { bestD = d; hitIdx = i; }
        }

        double wx = worldPosition.getX() + 0.5, wy = worldPosition.getY() + 1.00, wz = worldPosition.getZ() + 0.5;
        if (hitIdx >= 0) {
            int t = duckType[hitIdx];
            knockTimer[hitIdx] = 28;
            duckType[hitIdx] = rollType();
            if (t == 2) {
                combo = 0;
                score = Math.max(0, score - 150);
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, worldPosition, DanceArcadeMod.MOLE_BOMB.get(), SoundSource.BLOCKS, 0.85f, 1.0f);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, wx, wy, wz, 8, 0.28, 0.14, 0.28, 0.03);
                }
            } else {
                combo++;
                score += (t == 1 ? 300 : 100) + combo * 15;
                if (score > bestScore) bestScore = score;
                if (level instanceof ServerLevel sl) {
                    float pitch = (t == 1 ? 1.28f : 1.02f) + Math.min(combo, 10) * 0.02f;
                    sl.playSound(null, worldPosition, DanceArcadeMod.MOLE_BONK.get(), SoundSource.BLOCKS, 0.85f, pitch);
                    sl.sendParticles(ParticleTypes.SPLASH, wx, wy, wz, 10, 0.30, 0.14, 0.25, 0.06);
                    if (t == 1) sl.sendParticles(GOLD_SPARK, wx, wy + 0.10, wz, 12, 0.28, 0.18, 0.28, 0.04);
                }
            }
        } else if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.WATER_GAME_JET.get(), SoundSource.BLOCKS, 0.55f, 1.15f);
        }
        sync();
    }

    public boolean isPlaying() { return playing; }
    public boolean isFinished() { return finished; }
    public int getTimeLeftSeconds() { return (timeLeft + 19) / 20; }
    public int getScore() { return score; }
    public int getBestScore() { return bestScore; }
    public int getCombo() { return combo; }
    public int getDuckType(int i) { return (i >= 0 && i < DUCK_COUNT) ? shownType[i] : 0; }
    public boolean isKnocked(int i) { return knockTimer[i] > 0; }
    public float getDuckFlip(int i, float pt) { return Mth.lerp(pt, prevDuckFlip[i], duckFlip[i]); }
    public float getBtnBounce(float pt) { return Mth.lerp(pt, prevBtnBounce, btnBounce); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putBoolean("Play", playing); tag.putBoolean("Fin", finished);
        tag.putInt("Time", timeLeft); tag.putInt("Sc", score); tag.putInt("Best", bestScore); tag.putInt("Cmb", combo);
        tag.putFloat("Ph", railPhase); tag.putFloat("Btn", btnBounce);
        tag.putIntArray("Types", duckType); tag.putIntArray("Knock", knockTimer);
        if (activePlayer != null) tag.putUUID("Act", activePlayer);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        playing = tag.getBoolean("Play"); finished = tag.getBoolean("Fin");
        timeLeft = tag.getInt("Time"); score = tag.getInt("Sc"); bestScore = tag.getInt("Best"); combo = tag.getInt("Cmb");
        if (tag.getFloat("Btn") > btnBounce) btnBounce = tag.getFloat("Btn");
        // Keep client railPhase silky continuous (only snap if far off!)
        float srvPh = tag.getFloat("Ph");
        if (Math.abs(srvPh - railPhase) > 12.0f) railPhase = prevRailPhase = srvPh;
        int[] ts = tag.getIntArray("Types"); if (ts.length == DUCK_COUNT) System.arraycopy(ts, 0, duckType, 0, DUCK_COUNT);
        int[] ks = tag.getIntArray("Knock"); if (ks.length == DUCK_COUNT) System.arraycopy(ks, 0, knockTimer, 0, DUCK_COUNT);
        activePlayer = tag.hasUUID("Act") ? tag.getUUID("Act") : null;
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            playing = finished = false;
            activePlayer = null;
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
