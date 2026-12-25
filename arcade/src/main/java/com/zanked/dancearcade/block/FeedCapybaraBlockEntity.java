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
 * Upgraded Feed the Capybara Arcade:
 * - Capybara shows a Craving (0=Tangerine, 1=Watermelon, 2=Donut): press SPACE to switch snack for 2x YUMMY BONUS!
 * - Every 4th streak spawns a glowing Golden Yuzu (type 3) worth 3x points!
 * - Jaw rhythm speeds up smoothly as your streak climbs!
 */
public class FeedCapybaraBlockEntity extends BlockEntity {
    public static final int ROUND_TICKS = 600;
    private static final Random RNG = new Random();
    private static final DustParticleOptions TANG_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.62f, 0.20f), 0.90f);
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.0f, 0.90f, 0.30f), 0.95f);

    private float jawPhase = 0f, prevJawPhase = 0f;
    private float jawOpen = 0f, prevJawOpen = 0f;
    private float happyBounce = 0f, prevHappyBounce = 0f;

    private int foodState = 0; // 0=ready, 1=eaten arc, 2=bounced off closed snout!
    private int thrownType = 0;                                    // что летит сейчас (следующее угощение уже выбрано)
    private int foodType = 0;  // 0=tangerine, 1=watermelon, 2=donut, 3=GOLDEN YUZU!
    private int craving = 0;   // 0..2 capybara's current craving!
    private int foodTick = 0;
    private int tossId = 0;
    private float foodProg = 0f, prevFoodProg = 0f;

    private boolean playing = false, finished = false;
    private int timeLeft = 0, score = 0, bestScore = 0, streak = 0;
    @Nullable private UUID activePlayer = null;
    /** Когда кончился прошлый раунд. */
    private long over = Long.MIN_VALUE / 2;

    public FeedCapybaraBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.FEED_CAPYBARA_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, FeedCapybaraBlockEntity be) {
        be.prevJawPhase = be.jawPhase;
        be.prevJawOpen = be.jawOpen;
        be.prevHappyBounce = be.happyBounce;
        be.prevFoodProg = be.foodProg;

        float jawSpd = be.playing ? (0.13f + Math.min(be.streak, 12) * 0.008f) : 0.06f;
        be.jawPhase += jawSpd;
        float wave = Mth.sin(be.jawPhase);
        float targetJaw = (wave > -0.10f) ? Mth.clamp((wave + 0.10f) / 0.90f, 0f, 1f) : 0f;
        if (be.happyBounce > 0.15f) targetJaw = 0.35f + 0.35f * Math.abs(Mth.sin(be.happyBounce * 14f));
        be.jawOpen += (targetJaw - be.jawOpen) * 0.38f;
        be.happyBounce *= 0.84f;
        if (be.happyBounce < 0.005f) be.happyBounce = 0f;

        if (be.foodState != 0) {
            be.foodTick++;
            be.foodProg = Mth.clamp(be.foodTick / 10.0f, 0f, 1.0f);
            if (be.foodTick >= 10) { be.foodState = 0; be.foodTick = 0; be.foodProg = 0f; }
        }

        if (level.isClientSide) return;
        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p == null || p.isRemoved() || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                be.activePlayer = null; be.playing = false; be.sync();
            }
        }
        if (be.playing) {
            be.timeLeft--;
            if (be.timeLeft <= 0) {
                be.playing = false; be.finished = true;
                if (be.score > be.bestScore) be.bestScore = be.score;
                be.over = level.getGameTime();
                Tickets.award(level, pos, be.activePlayer == null ? null : level.getPlayerByUUID(be.activePlayer), "capy", Tickets.forScore(be.score, 9000), be.score >= 9000);
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, pos, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.92f, 1.25f);
                    sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 1.45, pos.getZ() + 0.5, 10, 0.32, 0.24, 0.32, 0.03);
                }
                be.sync();
            } else if (be.timeLeft % 20 == 0) {
                be.sync();
            }
        }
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
        timeLeft = ROUND_TICKS; score = 0; streak = 0;
        foodState = 0; foodType = 0; craving = RNG.nextInt(3);
        if (level != null) level.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.72f, 1.1f);
        sync();
    }

    public void cycleSnack(Player player) {
        if (!isSeated(player) || !playing || foodState != 0 || foodType == 3) return;
        foodType = (foodType + 1) % 3;
        if (level != null) level.playSound(null, worldPosition, DanceArcadeMod.TAMA_BEEP.get(), SoundSource.BLOCKS, 0.55f, 1.25f);
        sync();
    }

    public void tossFood(Player player) {
        if (!isSeated(player)) return;
        if (!playing) { again(player); return; }
        if (foodState != 0) return;

        boolean mouthIsOpen = (jawOpen >= 0.30f);
        foodState = mouthIsOpen ? 1 : 2;
        foodTick = 0; foodProg = 0f; tossId++;
        int thrown = foodType;
        thrownType = thrown;

        double wx = worldPosition.getX() + 0.5, wy = worldPosition.getY() + 1.22, wz = worldPosition.getZ() + 0.5;
        if (mouthIsOpen) {
            streak++;
            boolean isGolden = (thrown == 3);
            boolean matchedCraving = (thrown == craving);
            int basePts = isGolden ? 450 : (matchedCraving ? 250 : 100);
            score += basePts + streak * 15;
            if (score > bestScore) bestScore = score;
            happyBounce = 1.0f;
            craving = RNG.nextInt(3);
            foodType = (streak % 4 == 3) ? 3 : RNG.nextInt(3); // Every 4th snack -> Golden Yuzu!
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.DINO_CHOMP.get(), SoundSource.BLOCKS, 0.75f, (isGolden ? 1.38f : 1.12f) + Math.min(streak, 10) * 0.02f);
                sl.sendParticles(isGolden ? GOLD_SPARK : TANG_SPARK, wx, wy, wz, isGolden ? 16 : 8, 0.24, 0.16, 0.24, 0.04);
                sl.sendParticles(ParticleTypes.HEART, wx, wy + 0.35, wz, (isGolden || matchedCraving) ? 2 : 1, 0.22, 0.14, 0.22, 0.02);
            }
        } else {
            streak = 0;
            foodType = RNG.nextInt(3);
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.HAMMER_SQUEAK.get(), SoundSource.BLOCKS, 0.85f, 1.18f);
                sl.sendParticles(ParticleTypes.CRIT, wx, wy, wz, 6, 0.20, 0.14, 0.20, 0.08);
            }
        }
        sync();
    }

    public boolean isPlaying() { return playing; }
    public boolean isFinished() { return finished; }
    public int getTimeLeftSeconds() { return (timeLeft + 19) / 20; }
    public int getScore() { return score; }
    public int getBestScore() { return bestScore; }
    public int getStreak() { return streak; }
    public int getCraving() { return craving; }
    public float getJawOpen(float pt) { return Mth.lerp(pt, prevJawOpen, jawOpen); }
    public float getHappyBounce(float pt) { return Mth.lerp(pt, prevHappyBounce, happyBounce); }
    public int getFoodState() { return foodState; }
    public int getFoodType() { return foodType; }
    public int getThrownType() { return thrownType; }
    public float getFoodProg(float pt) { return Mth.lerp(pt, prevFoodProg, foodProg); }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putBoolean("Play", playing); tag.putBoolean("Fin", finished);
        tag.putInt("Time", timeLeft); tag.putInt("Sc", score); tag.putInt("Best", bestScore); tag.putInt("Str", streak);
        tag.putFloat("JP", jawPhase); tag.putInt("FS", foodState); tag.putInt("FT", foodType); tag.putInt("FTh", thrownType); tag.putInt("Crav", craving); tag.putInt("TId", tossId);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        playing = tag.getBoolean("Play"); finished = tag.getBoolean("Fin");
        timeLeft = tag.getInt("Time"); score = tag.getInt("Sc"); bestScore = tag.getInt("Best"); streak = tag.getInt("Str");
        float jp = tag.getFloat("JP");
        if (Math.abs(jp - jawPhase) > 1.2f) jawPhase = prevJawPhase = jp;
        foodType = tag.getInt("FT"); craving = tag.getInt("Crav");
        int tid = tag.getInt("TId");
        if (tid != tossId) {
            tossId = tid; foodState = tag.getInt("FS"); thrownType = tag.getInt("FTh");
            foodTick = 0; foodProg = prevFoodProg = 0f;
            if (foodState == 1) happyBounce = 1.0f;
        }
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            playing = finished = false;
            foodState = 0;
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
