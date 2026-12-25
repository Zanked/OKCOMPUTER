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

/**
 * Upgraded Sneaky Cat Slap Arcade:
 * - Catch Salmon (+100), Sky Tuna (+150), Golden Koi (+350) with Combo Multiplier!
 * - DON'T touch Spicy Chili Peppers (type 3): let the thief cat swipe them -> CAT STUNNED 3.5s + +200 TRAP BONUS!
 * - PAW PARRY: Click the thief cat's paw right as it lunges for +250 PARRY BONUS!
 */
public class CatSlapBlockEntity extends BlockEntity {
    public static final int FISH_COUNT = 3;
    public static final int ROUND_TICKS = 600;
    private static final Random RNG = new Random();
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.88f, 0.30f), 0.90f);

    private final int[] fishType = {0, 1, 2}; // 0=salmon, 1=tuna, 2=golden koi, 3=SPICY CHILI TRAP!
    private final int[] respawnTimer = new int[FISH_COUNT];
    private float beltPhase = 0f, prevBeltPhase = 0f;

    private float catPeek = 0.35f, prevCatPeek = 0.35f;
    private float pawLunge = 0f, prevPawLunge = 0f;
    private float pawX = 0f, prevPawX = 0f;
    private int catCooldown = 28;
    private int catStunTicks = 0; // Dizzy cat stunned by spicy chili!
    private int swipeId = 0;
    private int eventBanner = 0;  // 0=none, 1=PAW PARRY!, 2=CHILI TRAP!, 3=OUCH SPICY!
    private int eventTimer = 0;

    private boolean playing = false, finished = false;
    private int timeLeft = 0, score = 0, bestScore = 0, combo = 0, stolenCount = 0;
    @Nullable private UUID activePlayer = null;
    /** Когда кончился прошлый раунд. */
    private long over = Long.MIN_VALUE / 2;

    public CatSlapBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.CAT_SLAP_BE.get(), pos, state);
    }

    public float getFishX(int i, float pt) {
        float ph = Mth.lerp(pt, prevBeltPhase, beltPhase);
        float u = ((i / (float) FISH_COUNT) + ph * 0.014f) % 1.0f;
        if (u < 0f) u += 1.0f;
        return Mth.lerp(u, -0.40f, 0.40f);
    }

    /** На сколько блоков уехала лента. */
    public float getBeltShift(float pt) { return Mth.lerp(pt, prevBeltPhase, beltPhase) * 0.014f * 0.80f; }

    public static void tick(Level level, BlockPos pos, BlockState state, CatSlapBlockEntity be) {
        be.prevBeltPhase = be.beltPhase;
        be.prevCatPeek = be.catPeek;
        be.prevPawLunge = be.pawLunge;
        be.prevPawX = be.pawX;

        float speedBoost = be.playing ? (1.20f + Math.min(be.combo, 12) * 0.035f) : 0.45f;
        be.beltPhase += speedBoost;
        be.pawLunge *= 0.76f;
        if (be.pawLunge < 0.005f) be.pawLunge = 0f;
        if (be.catStunTicks > 0) be.catStunTicks--;
        if (be.eventTimer > 0) be.eventTimer--;

        float targetPeek = be.playing ? (be.catStunTicks > 0 ? 0.90f : (be.pawLunge > 0.1f ? 1.0f : 0.68f)) : 0.35f;
        be.catPeek += (targetPeek - be.catPeek) * 0.25f;

        for (int i = 0; i < FISH_COUNT; i++) if (be.respawnTimer[i] > 0) be.respawnTimer[i]--;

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
            if (be.catStunTicks == 0 && --be.catCooldown <= 0) {
                for (int i = 0; i < FISH_COUNT; i++) {
                    if (be.respawnTimer[i] > 0) continue;
                    float fx = be.getFishX(i, 1.0f);
                    if (Math.abs(fx) < 0.22f) {
                        int ft = be.fishType[i];
                        be.respawnTimer[i] = 30;
                        be.fishType[i] = be.rollFish();
                        be.pawX = fx;
                        be.pawLunge = 1.0f;
                        be.swipeId++;
                        if (ft == 3) {
                            // HILARIOUS CHILI TRAP! Cat swiped the spicy pepper -> stunned 3.5 seconds + +200 BONUS!
                            be.catStunTicks = 70;
                            be.score += 200;
                            if (be.score > be.bestScore) be.bestScore = be.score;
                            be.eventBanner = 2; be.eventTimer = 40;
                            if (level instanceof ServerLevel sl) {
                                sl.playSound(null, pos, DanceArcadeMod.MOLE_BOMB.get(), SoundSource.BLOCKS, 0.80f, 1.38f);
                                sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.40, pos.getZ() + 0.5, 12, 0.24, 0.16, 0.22, 0.04);
                                sl.sendParticles(GOLD_SPARK, pos.getX() + 0.5, pos.getY() + 1.35, pos.getZ() + 0.5, 10, 0.24, 0.16, 0.22, 0.04);
                            }
                        } else {
                            be.stolenCount++;
                            be.combo = 0;
                            be.catCooldown = Math.max(22, 38 - Math.min(be.score / 250, 12)) + RNG.nextInt(16);
                            if (level instanceof ServerLevel sl) {
                                sl.playSound(null, pos, DanceArcadeMod.PLUSH_SQUEAK.get(), SoundSource.BLOCKS, 0.85f, 1.28f);
                                sl.sendParticles(ParticleTypes.ANGRY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.40, pos.getZ() + 0.5, 2, 0.22, 0.14, 0.22, 0.02);
                            }
                        }
                        be.sync();
                        break;
                    }
                }
            }
            if (be.timeLeft <= 0) {
                be.playing = false; be.finished = true;
                if (be.score > be.bestScore) be.bestScore = be.score;
                be.over = level.getGameTime();
                Tickets.award(level, pos, be.activePlayer == null ? null : level.getPlayerByUUID(be.activePlayer), "cat", Tickets.forScore(be.score, 18000), be.score >= 18000);
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, pos, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.92f, 1.2f);
                    sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 1.30, pos.getZ() + 0.5, 8, 0.30, 0.24, 0.30, 0.03);
                }
                be.sync();
            } else if (be.timeLeft % 20 == 0) {
                be.sync();
            }
        }
    }

    private int rollFish() {
        int r = RNG.nextInt(10);
        if (r == 0 || r == 1) return 2; // Golden Koi
        if (r == 2 || r == 3) return 3; // Spicy Chili Trap!
        return (r % 2);                 // Salmon / Tuna
    }

    public boolean joinPlayer(Player player) {
        if (!ArcSeat.free(level, worldPosition, activePlayer, player)) return false;
        if (!playing) {
            if (!Plays.spend(player)) return false;
            startRound();
        }
        activePlayer = player.getUUID();
        sync();
        return true;
    }
    public boolean isSeated(Player player) { return player.getUUID().equals(activePlayer); }
    public void leavePlayer(Player player) {
        if (activePlayer != null && activePlayer.equals(player.getUUID())) { activePlayer = null; playing = false; sync(); }
    }

    /** Ещё раунд за одну игру с карточки. */
    public void again(Player player) {
        if (playing || !isSeated(player) || level == null || level.getGameTime() - over < Plays.PAUSE) return;
        if (Plays.spend(player)) startRound();
    }

    public void startRound() {
        playing = true; finished = false;
        timeLeft = ROUND_TICKS; score = 0; combo = 0; stolenCount = 0; catCooldown = 34; catStunTicks = 0; eventTimer = 0;
        for (int i = 0; i < FISH_COUNT; i++) { respawnTimer[i] = 0; fishType[i] = (i == 2) ? 3 : i; }
        if (level != null) level.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.72f, 1.1f);
        sync();
    }

    public void grabAt(Player player, float lx) {
        if (!isSeated(player)) return;
        if (!playing) { again(player); return; }
        double wx = worldPosition.getX() + 0.5, wy = worldPosition.getY() + 0.88, wz = worldPosition.getZ() + 0.5;

        // PAW PARRY! If cat paw is currently lunging and player clicks near it -> +250 PARRY & STUN!
        if (pawLunge > 0.28f && catStunTicks == 0 && Math.abs(lx - pawX) < 0.22f) {
            catStunTicks = 50;
            pawLunge = 0f;
            combo++;
            score += 250 + combo * 20;
            if (score > bestScore) bestScore = score;
            eventBanner = 1; eventTimer = 36;
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.MOLE_BONK.get(), SoundSource.BLOCKS, 0.90f, 1.32f);
                sl.sendParticles(GOLD_SPARK, wx, wy + 0.15, wz, 14, 0.26, 0.16, 0.22, 0.04);
            }
            sync();
            return;
        }

        int best = -1;
        float bestD = 0.22f;
        for (int i = 0; i < FISH_COUNT; i++) {
            if (respawnTimer[i] > 0) continue;
            float d = Math.abs(lx - getFishX(i, 1.0f));
            if (d < bestD) { bestD = d; best = i; }
        }
        if (best >= 0) {
            int ft = fishType[best];
            respawnTimer[best] = 24;
            fishType[best] = rollFish();
            if (ft == 3) {
                // Ouch! Touched the spicy chili pepper!
                combo = 0;
                score = Math.max(0, score - 100);
                eventBanner = 3; eventTimer = 32;
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, worldPosition, DanceArcadeMod.HIT_MISS.get(), SoundSource.BLOCKS, 0.80f, 0.85f);
                    sl.sendParticles(ParticleTypes.FLAME, wx, wy, wz, 8, 0.22, 0.14, 0.18, 0.03);
                }
            } else {
                combo++;
                int mult = Math.min(3, 1 + combo / 4);
                score += ((ft == 2) ? 350 : (ft == 1 ? 150 : 100)) * mult;
                if (score > bestScore) bestScore = score;
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.85f, (ft == 2 ? 1.36f : 1.05f) + Math.min(combo, 10) * 0.02f);
                    sl.sendParticles(ParticleTypes.SPLASH, wx, wy, wz, 8, 0.26, 0.14, 0.18, 0.05);
                    if (ft == 2) sl.sendParticles(GOLD_SPARK, wx, wy + 0.12, wz, 14, 0.28, 0.18, 0.24, 0.04);
                }
            }
        } else {
            pawX = Mth.clamp(lx, -0.24f, 0.24f);
            pawLunge = 0.80f;
            swipeId++;
            if (level instanceof ServerLevel sl) sl.playSound(null, worldPosition, DanceArcadeMod.PLUSH_SQUEAK.get(), SoundSource.BLOCKS, 0.72f, 0.92f);
        }
        sync();
    }

    public boolean isPlaying() { return playing; }
    public boolean isFinished() { return finished; }
    public int getTimeLeftSeconds() { return (timeLeft + 19) / 20; }
    public int getScore() { return score; }
    public int getBestScore() { return bestScore; }
    public int getCombo() { return combo; }
    public int getStolenCount() { return stolenCount; }
    public boolean isCatStunned() { return catStunTicks > 0; }
    public int getEventBanner() { return eventTimer > 0 ? eventBanner : 0; }
    public int getFishType(int i) { return (i >= 0 && i < FISH_COUNT) ? fishType[i] : 0; }
    public boolean isFishVisible(int i) { return i >= 0 && i < FISH_COUNT && respawnTimer[i] <= 0; }
    public float getCatPeek(float pt) { return Mth.lerp(pt, prevCatPeek, catPeek); }
    public float getPawLunge(float pt) { return Mth.lerp(pt, prevPawLunge, pawLunge); }
    public float getPawX(float pt) { return Mth.lerp(pt, prevPawX, pawX); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putBoolean("Play", playing); tag.putBoolean("Fin", finished);
        tag.putInt("Time", timeLeft); tag.putInt("Sc", score); tag.putInt("Best", bestScore);
        tag.putInt("Cmb", combo); tag.putInt("Stl", stolenCount); tag.putInt("Stun", catStunTicks);
        tag.putInt("Ev", eventBanner); tag.putInt("EvT", eventTimer);
        tag.putFloat("BP", beltPhase); tag.putFloat("PX", pawX); tag.putInt("SwId", swipeId);
        tag.putIntArray("FT", fishType); tag.putIntArray("RT", respawnTimer);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        playing = tag.getBoolean("Play"); finished = tag.getBoolean("Fin");
        timeLeft = tag.getInt("Time"); score = tag.getInt("Sc"); bestScore = tag.getInt("Best");
        combo = tag.getInt("Cmb"); stolenCount = tag.getInt("Stl"); catStunTicks = tag.getInt("Stun");
        eventBanner = tag.getInt("Ev"); eventTimer = tag.getInt("EvT");
        float bp = tag.getFloat("BP");
        if (Math.abs(bp - beltPhase) > 12f) beltPhase = prevBeltPhase = bp;
        pawX = tag.getFloat("PX");
        int sw = tag.getInt("SwId");
        if (sw != swipeId) { swipeId = sw; pawLunge = 1.0f; }
        int[] ft = tag.getIntArray("FT"); if (ft.length == FISH_COUNT) System.arraycopy(ft, 0, fishType, 0, FISH_COUNT);
        int[] rt = tag.getIntArray("RT"); if (rt.length == FISH_COUNT) System.arraycopy(rt, 0, respawnTimer, 0, FISH_COUNT);
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            playing = finished = false;
            catStunTicks = 0;
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
