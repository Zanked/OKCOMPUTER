package com.zanked.dancearcade.block;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Tickets;
import com.zanked.dancearcade.game.SongRegistry;
import com.zanked.dancearcade.network.DanceAudioPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class ArcadeMachineBlockEntity extends BlockEntity {
    /** Середина помоста: расстояние от середины блока и высота. */
    private static final double PAD = 0.68, PAD_Y = 0.176;
    private static final DustParticleOptions[] LANE_DUST = {
            new DustParticleOptions(new Vector3f(0.92f, 0.28f, 1.00f), 1.0f),
            new DustParticleOptions(new Vector3f(0.22f, 0.68f, 1.00f), 1.0f),
            new DustParticleOptions(new Vector3f(0.24f, 0.94f, 0.80f), 1.0f),
            new DustParticleOptions(new Vector3f(1.00f, 0.34f, 0.68f), 1.0f),
    };

    private boolean playing = false;
    private int songIndex = 0;
    private long playTicks = 0;
    private int score = 0;
    private int combo = 0;
    private int maxCombo = 0;
    private int lastJudgment = 0;
    private int judgmentTimer = 0;
    private final int[] padGlowTicks = new int[4];
    @Nullable
    private UUID activePlayer = null;
    private int lastHitLane = -1;
    private int dancePoseTimer = 0;
    private final Set<Integer> hitNoteIndices = new HashSet<>();

    public ArcadeMachineBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.ARCADE_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ArcadeMachineBlockEntity be) {
        for (int i = 0; i < 4; i++) if (be.padGlowTicks[i] > 0) be.padGlowTicks[i]--;
        if (be.judgmentTimer > 0) be.judgmentTimer--;
        if (be.dancePoseTimer > 0) be.dancePoseTimer--;
        if (!be.playing) return;

        be.playTicks++;
        SongRegistry.Song song = SongRegistry.get(be.songIndex);
        float currentBeat = be.getCurrentBeat();

        if (level instanceof ServerLevel sl && be.playTicks % 16 == 0) {
            Direction facing = state.getValue(ArcadeMachineBlock.FACING);
            double px = pos.getX() + 0.5 + facing.getStepX() * 0.20;
            double pz = pos.getZ() + 0.5 + facing.getStepZ() * 0.20;
            sl.sendParticles(ParticleTypes.NOTE, px, pos.getY() + 2.45, pz, 1, 0.55, 0.14, 0.55, 1.0);
        }

        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p != null && p.isAlive()) {
                Direction facing = state.getValue(ArcadeMachineBlock.FACING);
                double padX = pos.getX() + 0.5 + facing.getStepX() * PAD;
                double padY = pos.getY() + PAD_Y;
                double padZ = pos.getZ() + 0.5 + facing.getStepZ() * PAD;
                p.setDeltaMovement(Vec3.ZERO);
                if (p.distanceToSqr(padX, padY, padZ) > 0.02) p.setPos(padX, padY, padZ);
            } else if (!level.isClientSide) {
                be.stopGame(null);
                return;
            }
        }

        if (!level.isClientSide) {
            for (int i = 0; i < song.notes().size(); i++) {
                if (be.hitNoteIndices.contains(i)) continue;
                SongRegistry.Note note = song.notes().get(i);
                // Very fair, comfortable miss window (0.90 beats past receptor!)
                if (currentBeat - note.beat() > 0.90f) {
                    be.hitNoteIndices.add(i);
                    be.combo = 0;
                    be.lastJudgment = 4;
                    be.judgmentTimer = 20;
                    level.playSound(null, pos, DanceArcadeMod.HIT_MISS.get(), SoundSource.BLOCKS, 0.38f, 1.0f);
                    be.sync();
                }
            }
            if (currentBeat >= song.totalBeats()) {
                Player p = be.activePlayer != null ? level.getPlayerByUUID(be.activePlayer) : null;
                // какая доля лучшего возможного счёта набрана: у песен разное число нот
                int n = song.notes().size();
                float share = be.score / (n * 1000f + 12.5f * n * (n + 1));
                Tickets.award(level, pos, p, "dance", be.score <= 0 ? 0 : Math.max(1, Math.round(35f * (float) Math.pow(share, 1.3))), share >= 0.9f);
                be.stopGame(p);
            }
        }
    }

    private void spawnHitParticles(int lane, int judgment) {
        if (!(level instanceof ServerLevel sl)) return;
        Direction facing = getBlockState().getValue(ArcadeMachineBlock.FACING);
        double px = worldPosition.getX() + 0.5 + facing.getStepX() * PAD;
        double py = worldPosition.getY() + 0.22;
        double pz = worldPosition.getZ() + 0.5 + facing.getStepZ() * PAD;

        sl.sendParticles(LANE_DUST[lane], px, py, pz, 7, 0.30, 0.06, 0.30, 0.03);
        if (judgment == 1) sl.sendParticles(ParticleTypes.END_ROD, px, py + 0.30, pz, 3, 0.28, 0.22, 0.28, 0.02);
        if (combo >= 5 && combo % 5 == 0) sl.sendParticles(ParticleTypes.HEART, px, py + 1.5, pz, 4, 0.35, 0.25, 0.35, 0.02);
    }

    public void cycleSong(Player player) {
        if (playing) return;
        songIndex = (songIndex + 1) % SongRegistry.SONGS.size();
        SongRegistry.Song s = SongRegistry.get(songIndex);
        player.displayClientMessage(Component.translatable("message.dancearcade.song_switch", s.name(), s.bpm()), true);
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.TAMA_BEEP.get(), SoundSource.BLOCKS, 0.65f, 1.15f);
        }
        sync();
    }

    public void togglePlay(Player player) {
        if (playing) stopGame(player);
        else startGame(player);
    }

    public void startGame(Player player) {
        this.playing = true;
        this.playTicks = 0;
        this.score = 0;
        this.combo = 0;
        this.maxCombo = 0;
        this.lastJudgment = 0;
        this.judgmentTimer = 0;
        this.activePlayer = player.getUUID();
        this.hitNoteIndices.clear();

        if (level != null) {
            Direction facing = getBlockState().getValue(ArcadeMachineBlock.FACING);
            double padX = worldPosition.getX() + 0.5 + facing.getStepX() * PAD;
            double padZ = worldPosition.getZ() + 0.5 + facing.getStepZ() * PAD;
            float yaw = facing.getOpposite().toYRot();
            player.teleportTo(padX, worldPosition.getY() + PAD_Y, padZ);
            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setXRot(0f);
            player.setDeltaMovement(Vec3.ZERO);

            SongRegistry.Song s = SongRegistry.get(songIndex);
            player.displayClientMessage(Component.translatable("message.dancearcade.start", s.name(), s.bpm()), true);
            if (level instanceof ServerLevel sl) {
                PacketDistributor.sendToPlayersNear(sl, null, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, 48.0,
                        new DanceAudioPayload(worldPosition, songIndex, true));
            }
        }
        sync();
    }

    public void stopGame(@Nullable Player player) {
        boolean wasPlaying = this.playing;
        this.playing = false;
        this.activePlayer = null;
        if (level instanceof ServerLevel sl) {
            PacketDistributor.sendToPlayersNear(sl, null, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, 64.0,
                    new DanceAudioPayload(worldPosition, songIndex, false));
        }
        if (wasPlaying && player != null) {
            player.displayClientMessage(Component.translatable("message.dancearcade.stop", score, maxCombo), true);
        }
        sync();
    }

    public void handleLanePress(Player player, int lane) {
        if (lane == -1) {
            if (playing && (activePlayer == null || activePlayer.equals(player.getUUID()))) {
                stopGame(player);
            }
            return;
        }
        if (!playing || lane < 0 || lane > 3) return;
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) return;

        padGlowTicks[lane] = 10;
        lastHitLane = lane;
        dancePoseTimer = 18;

        SongRegistry.Song song = SongRegistry.get(songIndex);
        float currentBeat = getCurrentBeat();
        int bestIdx = -1;
        float bestDiff = 999f;

        for (int i = 0; i < song.notes().size(); i++) {
            if (hitNoteIndices.contains(i)) continue;
            SongRegistry.Note n = song.notes().get(i);
            if (n.lane() != lane) continue;
            float diff = Math.abs(n.beat() - currentBeat);
            if (diff < bestDiff) { bestDiff = diff; bestIdx = i; }
        }

        // Super fair, responsive, fun rhythm timing windows!
        if (bestIdx != -1 && bestDiff <= 0.85f) {
            hitNoteIndices.add(bestIdx);
            combo++;
            if (combo > maxCombo) maxCombo = combo;
            if (bestDiff <= 0.36f)      { score += 1000 + combo * 25; lastJudgment = 1; }
            else if (bestDiff <= 0.60f) { score += 700 + combo * 15;  lastJudgment = 2; }
            else                        { score += 400;               lastJudgment = 3; }
            judgmentTimer = 20;
            spawnHitParticles(lane, lastJudgment);
            if (level != null) {
                level.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.55f, 1.0f + Math.min(combo, 20) * 0.015f);
            }
        }
        sync();
    }

    public float getCurrentBeat() {
        SongRegistry.Song song = SongRegistry.get(songIndex);
        return (playTicks / 20.0f) * (song.bpm() / 60.0f);
    }

    public boolean isPlaying() { return playing; }
    public int getSongIndex() { return songIndex; }
    public int getScore() { return score; }
    public int getCombo() { return combo; }
    public int getMaxCombo() { return maxCombo; }
    public int getLastJudgment() { return lastJudgment; }
    public int getJudgmentTimer() { return judgmentTimer; }
    public int getPadGlow(int lane) { return padGlowTicks[lane]; }
    public int getLastHitLane() { return lastHitLane; }
    public int getDancePoseTimer() { return dancePoseTimer; }
    @Nullable public UUID getActivePlayer() { return activePlayer; }

    public void triggerLocalPadGlow(int lane) {
        if (lane >= 0 && lane < 4) { padGlowTicks[lane] = 10; lastHitLane = lane; dancePoseTimer = 18; }
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Playing", playing);
        tag.putInt("SongIndex", songIndex);
        tag.putLong("PlayTicks", playTicks);
        tag.putInt("Score", score);
        tag.putInt("Combo", combo);
        tag.putInt("MaxCombo", maxCombo);
        tag.putInt("LastJudgment", lastJudgment);
        tag.putInt("JudgmentTimer", judgmentTimer);
        tag.putInt("LastHitLane", lastHitLane);
        tag.putInt("DancePoseTimer", dancePoseTimer);
        tag.putIntArray("PadGlow", padGlowTicks);
        if (activePlayer != null) tag.putUUID("ActivePlayer", activePlayer);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        playing = tag.getBoolean("Playing");
        songIndex = tag.getInt("SongIndex");
        playTicks = tag.getLong("PlayTicks");
        score = tag.getInt("Score");
        combo = tag.getInt("Combo");
        maxCombo = tag.getInt("MaxCombo");
        lastJudgment = tag.getInt("LastJudgment");
        judgmentTimer = tag.getInt("JudgmentTimer");
        lastHitLane = tag.getInt("LastHitLane");
        dancePoseTimer = tag.getInt("DancePoseTimer");
        int[] glows = tag.getIntArray("PadGlow");
        if (glows.length == 4) System.arraycopy(glows, 0, padGlowTicks, 0, 4);
        activePlayer = tag.hasUUID("ActivePlayer") ? tag.getUUID("ActivePlayer") : null;
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            playing = false;
            activePlayer = null;
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
