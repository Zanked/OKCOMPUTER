package com.zanked.dancearcade.block;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.Tickets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class DinoDentistBlockEntity extends BlockEntity {
    public static final int TOOTH_COUNT = 11;
    private static final Random RNG = new Random();

    private final boolean[] pressed = new boolean[TOOTH_COUNT];
    private final float[] toothAnim = new float[TOOTH_COUNT];
    private final float[] prevToothAnim = new float[TOOTH_COUNT];
    private int soreTooth = RNG.nextInt(TOOTH_COUNT);
    private boolean snapped = false;
    private boolean won = false;
    private int hoveredTooth = 5;

    // Anti-double-press server cooldown!
    private int actionCooldown = 0;

    // Multiplayer turn queue
    private final List<UUID> playerQueue = new ArrayList<>();
    private final Map<UUID, String> playerNames = new HashMap<>();
    private int turnIndex = 0;
    /** Кто уже заплатил за эту партию. */
    private final java.util.Set<UUID> paid = new java.util.HashSet<>();

    @Nullable
    private UUID turnPlayerUUID = null;
    private String turnPlayerName = "";
    private String bittenPlayerName = "";
    private int syncedPlayerCount = 0;

    // Spring-physics animations
    private float jawOpen = 1.0f;
    private float prevJawOpen = 1.0f;
    private float jawVel = 0.0f;

    private float biteShake = 0.0f;
    private float prevBiteShake = 0.0f;

    private float winBounce = 0.0f;
    private float prevWinBounce = 0.0f;

    private float pressSquish = 0.0f;
    private float prevPressSquish = 0.0f;

    private int resetWaveTick = 0;

    /** Только на клиенте: дино далеко и замер, его целиком рисует чанк. Сначала так, а вблизи он оживает. */
    private boolean still = true;
    private long stillSince = Long.MIN_VALUE / 2;
    private int cleanupTick = 0;

    public DinoDentistBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.DINO_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, DinoDentistBlockEntity be) {
        be.prevJawOpen = be.jawOpen;
        be.prevBiteShake = be.biteShake;
        be.prevWinBounce = be.winBounce;
        be.prevPressSquish = be.pressSquish;

        if (be.resetWaveTick > 0) be.resetWaveTick--;
        if (be.actionCooldown > 0) be.actionCooldown--;

        if (!level.isClientSide && ++be.cleanupTick >= 20) {
            be.cleanupTick = 0;
            be.prunePlayers();
        }

        for (int i = 0; i < TOOTH_COUNT; i++) {
            be.prevToothAnim[i] = be.toothAnim[i];
            float target = be.pressed[i] ? 1.0f : 0.0f;
            float speed = (target < be.toothAnim[i] && be.resetWaveTick > i) ? 0.05f : 0.42f;
            be.toothAnim[i] += (target - be.toothAnim[i]) * speed;
        }

        if (be.snapped) {
            if (be.jawOpen > 0.0f || be.jawVel != 0.0f) {
                be.jawVel += 0.25f;
                be.jawOpen -= be.jawVel;
                if (be.jawOpen <= 0.0f) {
                    be.jawOpen = 0.0f;
                    if (Math.abs(be.jawVel) > 0.08f) be.jawVel = -be.jawVel * 0.36f;
                    else be.jawVel = 0.0f;
                }
            }
            be.biteShake *= 0.87f;
            if (be.biteShake < 0.008f) be.biteShake = 0.0f;
        } else {
            float diff = 1.0f - be.jawOpen;
            be.jawVel = (be.jawVel + diff * 0.18f) * 0.72f;
            be.jawOpen = Mth.clamp(be.jawOpen + be.jawVel, 0.0f, 1.15f);
            be.biteShake = 0.0f;
        }

        float targetWin = be.won ? 1.0f : 0.0f;
        be.winBounce += (targetWin - be.winBounce) * 0.15f;

        be.pressSquish *= 0.72f;
        if (be.pressSquish < 0.005f) be.pressSquish = 0.0f;
    }

    private void prunePlayers() {
        if (level == null || playerQueue.isEmpty()) return;
        boolean changed = false;
        var it = playerQueue.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Player p = level.getPlayerByUUID(id);
            if (p == null || p.isRemoved() || p.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) > 49.0) {
                it.remove();
                playerNames.remove(id);
                changed = true;
            }
        }
        if (changed) {
            refreshTurnFields();
            sync();
        }
    }

    public boolean joinPlayer(Player player) {
        UUID id = player.getUUID();
        if (!paid.contains(id) && !Plays.ready(player)) return false;
        if (!playerQueue.contains(id)) playerQueue.add(id);
        playerNames.put(id, player.getGameProfile().getName());
        refreshTurnFields();
        ensureValidHoveredTooth();
        sync();
        return true;
    }

    public void leavePlayer(Player player) {
        UUID id = player.getUUID();
        int idx = playerQueue.indexOf(id);
        if (idx != -1) {
            playerQueue.remove(idx);
            playerNames.remove(id);
            if (idx < turnIndex) turnIndex--;
            refreshTurnFields();
            sync();
        }
    }

    public void setHoveredTooth(Player player, int toothIndex) {
        if (snapped || won) return;
        if (toothIndex < 0 || toothIndex >= TOOTH_COUNT || pressed[toothIndex]) return;
        if (!isPlayersTurn(player.getUUID())) return;
        if (this.hoveredTooth != toothIndex) {
            this.hoveredTooth = toothIndex;
            sync();
        }
    }

    public void pressTooth(Player player, int toothIndex) {
        if (actionCooldown > 0) return;

        if (snapped || won) {
            resetGame(player);
            return;
        }
        if (!playerQueue.contains(player.getUUID()) && !joinPlayer(player)) return;
        if (!isPlayersTurn(player.getUUID())) {
            return;
        }
        if (toothIndex < 0 || toothIndex >= TOOTH_COUNT || pressed[toothIndex]) {
            ensureValidHoveredTooth();
            sync();
            return;
        }

        if (!paid.contains(player.getUUID())) {                     // за партию каждый платит один раз, при первом своём зубе
            if (!Plays.spend(player)) {
                if (playerQueue.size() > 1) {                       // платить нечем — ход дальше, чтобы другие не ждали
                    turnIndex = (turnIndex + 1) % playerQueue.size();
                    refreshTurnFields();
                    sync();
                }
                return;
            }
            paid.add(player.getUUID());
        }
        pressed[toothIndex] = true;
        pressSquish = 1.0f;

        if (toothIndex == soreTooth) {
            snapped = true;
            jawVel = 0.17f;
            biteShake = 1.0f;
            actionCooldown = 14; // Prevent accidental instant restart on chomp!
            bittenPlayerName = player.getGameProfile().getName();
            Tickets.award(level, worldPosition, player, "dino", (countPressed() - 1) / 2, false);   // утешительные: чем дальше дошёл, тем больше
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.DINO_CHOMP.get(), SoundSource.BLOCKS, 1.0f, 1.0f);
                sl.sendParticles(ParticleTypes.CRIT, worldPosition.getX() + 0.5, worldPosition.getY() + 0.28, worldPosition.getZ() + 0.5, 14, 0.16, 0.12, 0.16, 0.12);
                sl.sendParticles(ParticleTypes.POOF, worldPosition.getX() + 0.5, worldPosition.getY() + 0.22, worldPosition.getZ() + 0.5, 5, 0.12, 0.08, 0.12, 0.03);
                if (player.getHealth() > 2.0f) {
                    player.hurt(level.damageSources().generic(), 1.0f);
                }
            }
        } else {
            actionCooldown = 6; // Strictly 1 tooth per click!
            int safePressed = countPressed();
            if (level instanceof ServerLevel sl) {
                sl.playSound(null, worldPosition, DanceArcadeMod.DINO_CLICK.get(), SoundSource.BLOCKS, 0.85f, 0.90f + safePressed * 0.05f);
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, worldPosition.getX() + 0.5, worldPosition.getY() + 0.28, worldPosition.getZ() + 0.5, 4, 0.14, 0.10, 0.14, 0.02);
            }
            if (safePressed >= TOOTH_COUNT - 1) {
                won = true;
                Tickets.award(level, worldPosition, player, "dino", Tickets.MAX, true);
                actionCooldown = 14;
                if (level instanceof ServerLevel sl) {
                    sl.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 1.0f, 1.2f);
                    sl.sendParticles(ParticleTypes.HEART, worldPosition.getX() + 0.5, worldPosition.getY() + 0.42, worldPosition.getZ() + 0.5, 8, 0.20, 0.16, 0.20, 0.02);
                }
            } else {
                if (playerQueue.size() > 1) {
                    turnIndex = (turnIndex + 1) % playerQueue.size();
                    refreshTurnFields();
                }
                ensureValidHoveredTooth();
            }
        }
        sync();
    }

    public void resetGame(Player player) {
        if (actionCooldown > 0) return;
        actionCooldown = 8;
        if (snapped || won) paid.clear();
        for (int i = 0; i < TOOTH_COUNT; i++) pressed[i] = false;
        soreTooth = RNG.nextInt(TOOTH_COUNT);
        snapped = false;
        won = false;
        bittenPlayerName = "";
        hoveredTooth = 5;
        resetWaveTick = TOOTH_COUNT + 6;
        if (playerQueue.size() > 1) {
            turnIndex = (turnIndex + 1) % playerQueue.size();
        }
        refreshTurnFields();
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.DINO_CLICK.get(), SoundSource.BLOCKS, 0.75f, 0.72f);
        }
        sync();
    }

    private void refreshTurnFields() {
        syncedPlayerCount = playerQueue.size();
        if (playerQueue.isEmpty()) {
            turnIndex = 0;
            turnPlayerUUID = null;
            turnPlayerName = "";
        } else {
            turnIndex = Math.floorMod(turnIndex, playerQueue.size());
            turnPlayerUUID = playerQueue.get(turnIndex);
            turnPlayerName = playerNames.getOrDefault(turnPlayerUUID, "Player");
        }
    }

    private void ensureValidHoveredTooth() {
        if (hoveredTooth >= 0 && hoveredTooth < TOOTH_COUNT && !pressed[hoveredTooth]) return;
        for (int offset = 1; offset < TOOTH_COUNT; offset++) {
            int r = (hoveredTooth + offset) % TOOTH_COUNT;
            if (!pressed[r]) { hoveredTooth = r; return; }
        }
    }

    public boolean isPlayersTurn(UUID id) {
        return turnPlayerUUID == null || turnPlayerUUID.equals(id);
    }

    public int countPressed() {
        int c = 0;
        for (boolean b : pressed) if (b) c++;
        return c;
    }

    public boolean isToothPressed(int i) { return i >= 0 && i < TOOTH_COUNT && pressed[i]; }
    public int getHoveredTooth() { return hoveredTooth; }
    public int getSyncedPlayerCount() { return syncedPlayerCount; }
    @Nullable public UUID getTurnPlayerUUID() { return turnPlayerUUID; }
    public String getTurnPlayerName() { return turnPlayerName; }
    public String getBittenPlayerName() { return bittenPlayerName; }

    /** Никто не играет, и всё уже встало на места. */
    public boolean isCalm() {
        if (snapped || won || syncedPlayerCount > 0 || resetWaveTick > 0 || winBounce > 0.02f || Math.abs(jawOpen - 1f) > 0.01f || Math.abs(jawVel) > 0.01f) return false;
        for (int i = 0; i < TOOTH_COUNT; i++) if (pressed[i] || toothAnim[i] > 0.01f) return false;
        return true;
    }

    public boolean isStill() { return still; }

    /** Замер и чанк уже наверняка перерисован. */
    public boolean isStillLong() { return still && level != null && level.getGameTime() - stillSince > 30; }

    public void setStill(boolean v) {
        if (v == still || level == null) return;
        still = v;
        stillSince = level.getGameTime();
        requestModelDataUpdate();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
    }

    @Override
    public net.neoforged.neoforge.client.model.data.ModelData getModelData() {
        return net.neoforged.neoforge.client.model.data.ModelData.of(ArcColor.STILL, still);
    }

    public float getJawOpen(float pt) { return Mth.lerp(pt, prevJawOpen, jawOpen); }
    public float getToothAnim(int i, float pt) { return Mth.lerp(pt, prevToothAnim[i], toothAnim[i]); }
    public float getBiteShake(float pt) { return Mth.lerp(pt, prevBiteShake, biteShake); }
    public float getWinBounce(float pt) { return Mth.lerp(pt, prevWinBounce, winBounce); }
    public float getPressSquish(float pt) { return Mth.lerp(pt, prevPressSquish, pressSquish); }
    public float getSuspenseLevel() { return countPressed() / (float) (TOOTH_COUNT - 1); }
    public boolean isSnapped() { return snapped; }
    public boolean isWon() { return won; }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("SoreTooth", soreTooth);
        tag.putBoolean("Snapped", snapped);
        tag.putBoolean("Won", won);
        tag.putInt("HoveredTooth", hoveredTooth);
        tag.putFloat("PressSquish", pressSquish);
        tag.putInt("ResetWave", resetWaveTick);
        tag.putInt("PlayerCount", syncedPlayerCount);
        tag.putString("TurnName", turnPlayerName);
        tag.putString("BittenName", bittenPlayerName);
        if (turnPlayerUUID != null) tag.putUUID("TurnUUID", turnPlayerUUID);
        int mask = 0;
        for (int i = 0; i < TOOTH_COUNT; i++) if (pressed[i]) mask |= (1 << i);
        tag.putInt("PressedMask", mask);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        boolean wasSnapped = this.snapped;
        soreTooth = tag.getInt("SoreTooth");
        snapped = tag.getBoolean("Snapped");
        won = tag.getBoolean("Won");
        hoveredTooth = Mth.clamp(tag.getInt("HoveredTooth"), 0, TOOTH_COUNT - 1);
        syncedPlayerCount = tag.getInt("PlayerCount");
        turnPlayerName = tag.getString("TurnName");
        bittenPlayerName = tag.getString("BittenName");
        turnPlayerUUID = tag.hasUUID("TurnUUID") ? tag.getUUID("TurnUUID") : null;

        if (tag.getFloat("PressSquish") > this.pressSquish) this.pressSquish = tag.getFloat("PressSquish");
        if (snapped && !wasSnapped) {
            this.biteShake = 1.0f;
            this.jawVel = 0.17f;
        }
        if (tag.getInt("ResetWave") > this.resetWaveTick) this.resetWaveTick = tag.getInt("ResetWave");
        int mask = tag.getInt("PressedMask");
        for (int i = 0; i < TOOTH_COUNT; i++) {
            pressed[i] = (mask & (1 << i)) != 0;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.remove("SoreTooth");                                   // больной зуб — секрет: игрокам его не рассказываем
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
