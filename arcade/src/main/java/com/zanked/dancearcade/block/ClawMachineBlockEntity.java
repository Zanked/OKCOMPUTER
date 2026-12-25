package com.zanked.dancearcade.block;

import net.minecraft.network.FriendlyByteBuf;
import com.zanked.dancearcade.network.LivePayload;
import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.Tickets;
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

import java.util.Random;
import java.util.UUID;

public class ClawMachineBlockEntity extends BlockEntity implements LivePayload.Live {
    private byte[] lastLive = new byte[0];
    public static final int PRIZE_COUNT = 8;
    public static final int PLUSH_VARIANTS = 9; // 0..7 regular square animals, 8 = Rare Jackpot Golden Star Cat!
    public static final int JACKPOT_VARIANT = 8;

    public static final float MIN_X = -0.35f, MAX_X = 0.35f;
    public static final float MIN_Z = -0.22f, MAX_Z = 0.22f;
    public static final float CHUTE_X = -0.32f, CHUTE_Z = 0.21f;

    // 8 spacious, math-verified ZERO-overlap pit slots: {x, z, yawDeg}
    public static final float[][] PIT_SLOTS = {
            {-0.30f, -0.21f,  14f}, // 0: Back-Left
            { 0.00f, -0.21f,  -8f}, // 1: Back-Center
            { 0.30f, -0.21f, -16f}, // 2: Back-Right
            {-0.31f,  0.00f,  18f}, // 3: Mid-Left (strictly behind chute)
            { 0.00f,  0.00f,   6f}, // 4: Center (Prime Showcase / Jackpot Spot!)
            { 0.31f,  0.00f, -12f}, // 5: Mid-Right
            { 0.01f,  0.21f,  -6f}, // 6: Front-Center
            { 0.30f,  0.21f,  14f}  // 7: Front-Right
    };

    private static final DustParticleOptions PINK_SPARK = new DustParticleOptions(new Vector3f(1.00f, 0.72f, 0.86f), 0.90f);
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.00f, 0.88f, 0.38f), 0.95f);
    private static final Random RNG = new Random();

    private int phase = 0;
    private int phaseTick = 0;

    private float clawX = 0f, prevClawX = 0f, targetX = 0f;
    private float clawZ = 0f, prevClawZ = 0f, targetZ = 0f;
    private float clawDrop = 0f, prevClawDrop = 0f;
    private float clawOpen = 0.28f, prevClawOpen = 0.28f;
    private float joyX = 0f, prevJoyX = 0f;
    private float joyZ = 0f, prevJoyZ = 0f;
    private float grabBtn = 0f, prevGrabBtn = 0f;

    private boolean clientInit = false;
    private float netClawX = 0f, netClawZ = 0f, netClawDrop = 0f, netClawOpen = 0.28f;
    private float netJoyX = 0f, netJoyZ = 0f;

    private final int[] slotPrizes = new int[PRIZE_COUNT];
    private int heldSlot = -1;
    private int heldPrizeType = -1;
    private boolean willSlip = false;
    private int prizeMask = (1 << PRIZE_COUNT) - 1;
    private int refillTimer = 0;
    private int refillsSinceJackpot = 0;
    private int sparkleTick = 0;

    private int lastResult = 0; // 0=none, 1=WIN, 2=SLIP, 3=MISS, 4=RARE JACKPOT WIN!
    private int resultTimer = 0;
    private int winsCount = 0;

    @Nullable
    private UUID activePlayer = null;

    public ClawMachineBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.CLAW_BE.get(), pos, state);
        initShowcase(true);
    }

    private void initShowcase(boolean forceJackpot) {
        int[] pool = {0, 1, 2, 3, 4, 5, 6, 7};
        for (int i = pool.length - 1; i > 0; i--) {
            int j = RNG.nextInt(i + 1);
            int tmp = pool[i]; pool[i] = pool[j]; pool[j] = tmp;
        }
        System.arraycopy(pool, 0, slotPrizes, 0, PRIZE_COUNT);

        boolean spawnJackpot = forceJackpot || refillsSinceJackpot >= 2 || RNG.nextFloat() < 0.28f;
        if (spawnJackpot) {
            int jpSlot = forceJackpot ? 4 : (RNG.nextBoolean() ? 4 : RNG.nextInt(PRIZE_COUNT));
            slotPrizes[jpSlot] = JACKPOT_VARIANT;
            refillsSinceJackpot = 0;
        } else {
            refillsSinceJackpot++;
        }
        prizeMask = (1 << PRIZE_COUNT) - 1;
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ClawMachineBlockEntity be) {
        be.prevClawX = be.clawX;
        be.prevClawZ = be.clawZ;
        be.prevClawDrop = be.clawDrop;
        be.prevClawOpen = be.clawOpen;
        be.prevJoyX = be.joyX;
        be.prevJoyZ = be.joyZ;
        be.prevGrabBtn = be.grabBtn;

        be.grabBtn *= 0.72f;
        if (be.grabBtn < 0.005f) be.grabBtn = 0f;
        if (be.resultTimer > 0) be.resultTimer--;

        if (level.isClientSide) {
            if (be.clientInit) {
                float chase = (be.phase == 0) ? 0.50f : 0.62f;
                be.clawX += (be.netClawX - be.clawX) * chase;
                be.clawZ += (be.netClawZ - be.clawZ) * chase;
                be.clawDrop += (be.netClawDrop - be.clawDrop) * 0.65f;
                be.clawOpen += (be.netClawOpen - be.clawOpen) * 0.62f;
                be.joyX += (be.netJoyX - be.joyX) * 0.55f;
                be.joyZ += (be.netJoyZ - be.joyZ) * 0.55f;
            }
            return;
        }

        if (level instanceof ServerLevel sl && ++be.sparkleTick >= 14) {
            be.sparkleTick = 0;
            int jpSlot = be.findJackpotSlot();
            if (jpSlot >= 0) {
                Direction f = state.getValue(ClawMachineBlock.FACING);
                float lx = PIT_SLOTS[jpSlot][0] * 1.25f;
                float lz = PIT_SLOTS[jpSlot][1] * 1.25f;
                double wx, wz;
                switch (f) {
                    case NORTH -> { wx = -lx; wz = -lz; }
                    case EAST  -> { wx =  lz; wz = -lx; }
                    case WEST  -> { wx = -lz; wz =  lx; }
                    default    -> { wx =  lx; wz =  lz; }
                }
                sl.sendParticles(GOLD_SPARK, pos.getX() + 0.5 + wx, pos.getY() + 1.22, pos.getZ() + 0.5 + wz, 2, 0.08, 0.06, 0.08, 0.01);
            }
        }

        if (be.activePlayer != null) {
            Player p = level.getPlayerByUUID(be.activePlayer);
            if (p == null || p.isRemoved() || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64.0) {
                be.activePlayer = null;
            }
        }

        int present = Integer.bitCount(be.prizeMask);
        if (be.phase == 0 && present <= 5) {
            if (++be.refillTimer >= 40) {
                be.refillTimer = 0;
                be.initShowcase(false);
                be.sync();
            }
        }

        boolean dirty = false;

        switch (be.phase) {
            case 0 -> {
                float dx = be.targetX - be.clawX;
                float dz = be.targetZ - be.clawZ;
                if (Math.abs(dx) > 0.001f || Math.abs(dz) > 0.001f) {
                    be.clawX = clampX(be.clawX + dx * 0.36f);
                    be.clawZ = clampZ(be.clawZ + dz * 0.36f);
                    be.joyX = Mth.clamp(dx * 4.5f, -1.0f, 1.0f);
                    be.joyZ = Mth.clamp(dz * 4.5f, -1.0f, 1.0f);
                    dirty = true;
                } else {
                    be.joyX *= 0.75f;
                    be.joyZ *= 0.75f;
                }
                be.clawDrop += (0.0f - be.clawDrop) * 0.35f;
                be.clawOpen += (0.28f - be.clawOpen) * 0.25f;
            }
            case 1 -> {
                be.phaseTick++;
                be.joyX *= 0.7f; be.joyZ *= 0.7f;
                be.clawOpen = Mth.clamp(be.clawOpen + 0.14f, 0f, 1.0f);
                be.clawDrop = Mth.clamp(be.phaseTick / 16.0f, 0f, 1.0f);
                if (be.phaseTick == 1 || be.phaseTick == 9) {
                    level.playSound(null, pos, DanceArcadeMod.CLAW_MOTOR.get(), SoundSource.BLOCKS, 0.55f, 0.95f);
                }
                if (be.phaseTick >= 16) {
                    be.phase = 2;
                    be.phaseTick = 0;
                    be.evaluateGrab(level, pos);
                }
                dirty = true;
            }
            case 2 -> {
                be.phaseTick++;
                be.clawOpen = Mth.clamp(be.clawOpen - 0.16f, 0.05f, 1.0f);
                if (be.phaseTick >= 8) {
                    be.phase = 3;
                    be.phaseTick = 0;
                    level.playSound(null, pos, DanceArcadeMod.CLAW_MOTOR.get(), SoundSource.BLOCKS, 0.55f, 1.12f);
                }
                dirty = true;
            }
            case 3 -> {
                be.phaseTick++;
                be.clawDrop = Mth.clamp(1.0f - (be.phaseTick / 16.0f), 0f, 1.0f);
                if (be.heldSlot >= 0 && be.willSlip && be.phaseTick == 9) {
                    be.prizeMask |= (1 << be.heldSlot);
                    be.heldSlot = -1;
                    be.heldPrizeType = -1;
                    be.willSlip = false;
                    be.lastResult = 2;
                    be.resultTimer = 45;
                    Tickets.award(level, pos, be.activePlayer == null ? null : level.getPlayerByUUID(be.activePlayer), "claw", 2, false);          // выскользнула — обидно, зато билеты
                    level.playSound(null, pos, DanceArcadeMod.HIT_MISS.get(), SoundSource.BLOCKS, 0.55f, 1.15f);
                }
                if (be.phaseTick >= 16) {
                    if (be.heldPrizeType >= 0) {
                        be.phase = 4;
                        be.phaseTick = 0;
                    } else {
                        if (be.lastResult != 2) {
                            be.lastResult = 3;
                            be.resultTimer = 35;
                        }
                        be.phase = 0;
                        be.phaseTick = 0;
                    }
                }
                dirty = true;
            }
            case 4 -> {
                be.phaseTick++;
                be.clawX += (CHUTE_X - be.clawX) * 0.24f;
                be.clawZ += (CHUTE_Z - be.clawZ) * 0.24f;
                if (be.phaseTick == 1 || be.phaseTick == 9) {
                    level.playSound(null, pos, DanceArcadeMod.CLAW_MOTOR.get(), SoundSource.BLOCKS, 0.45f, 1.05f);
                }
                if (be.phaseTick >= 16 || (Math.abs(be.clawX - CHUTE_X) < 0.015f && Math.abs(be.clawZ - CHUTE_Z) < 0.015f)) {
                    be.clawX = CHUTE_X;
                    be.clawZ = CHUTE_Z;
                    be.phase = 5;
                    be.phaseTick = 0;
                }
                dirty = true;
            }
            case 5 -> {
                be.phaseTick++;
                be.clawOpen = Mth.clamp(be.clawOpen + 0.16f, 0f, 1.0f);
                if (be.phaseTick == 4 && be.heldPrizeType >= 0) {
                    be.dispensePrize(level, pos, state, be.heldPrizeType);
                    be.heldSlot = -1;
                    be.heldPrizeType = -1;
                    be.setChanged();
                }
                if (be.phaseTick >= 10) {
                    be.targetX = be.clawX;
                    be.targetZ = be.clawZ;
                    be.phase = 0;
                    be.phaseTick = 0;
                }
                dirty = true;
            }
        }

        if (dirty) be.live();
    }

    private void evaluateGrab(Level level, BlockPos pos) {
        level.playSound(null, pos, DanceArcadeMod.CLAW_GRAB.get(), SoundSource.BLOCKS, 0.78f, 1.0f);
        int best = -1;
        float bestDist = 0.165f;
        for (int i = 0; i < PRIZE_COUNT; i++) {
            if ((prizeMask & (1 << i)) == 0) continue;
            float dx = clawX - PIT_SLOTS[i][0];
            float dz = clawZ - PIT_SLOTS[i][1];
            float d = (float) Math.hypot(dx, dz);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        if (best >= 0) {
            heldSlot = best;
            heldPrizeType = slotPrizes[best];
            prizeMask &= ~(1 << best);
            boolean isJackpot = (heldPrizeType == JACKPOT_VARIANT);
            float slipChance = isJackpot
                    ? ((bestDist < 0.075f) ? 0.22f : 0.45f)
                    : ((bestDist < 0.080f) ? 0.10f : 0.30f);
            willSlip = RNG.nextFloat() < slipChance;
        } else {
            heldSlot = -1;
            heldPrizeType = -1;
            willSlip = false;
        }
    }

    private void dispensePrize(Level level, BlockPos pos, BlockState state, int variant) {
        if (!(level instanceof ServerLevel sl)) return;
        ItemStack prize = createPlushStack(variant);
        boolean isJackpot = (variant == JACKPOT_VARIANT);
        winsCount++;
        lastResult = isJackpot ? 4 : 1;
        resultTimer = isJackpot ? 80 : 55;
        refillTimer = 0;

        Player p = (activePlayer != null) ? sl.getPlayerByUUID(activePlayer) : null;
        boolean added = false;
        if (p != null && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 36.0) {
            added = p.getInventory().add(prize);
        }
        if (!added) {
            Direction f = state.getValue(ClawMachineBlock.FACING);
            double dx = pos.getX() + 0.5 + f.getStepX() * 0.72;
            double dy = pos.getY() + 0.60;
            double dz = pos.getZ() + 0.5 + f.getStepZ() * 0.72;
            ItemEntity drop = new ItemEntity(sl, dx, dy, dz, prize);
            drop.setDeltaMovement(f.getStepX() * 0.09, 0.14, f.getStepZ() * 0.09);
            sl.addFreshEntity(drop);
        }

        sl.playSound(null, pos, DanceArcadeMod.CLAW_WIN.get(), SoundSource.BLOCKS, 0.95f, isJackpot ? 1.18f : 1.0f);
        if (isJackpot) {
            sl.playSound(null, pos, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.90f, 1.35f);
            sl.sendParticles(GOLD_SPARK, pos.getX() + 0.5, pos.getY() + 1.35, pos.getZ() + 0.5, 28, 0.38, 0.32, 0.38, 0.05);
            sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.45, pos.getZ() + 0.5, 14, 0.34, 0.28, 0.34, 0.04);
            sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 2.75, pos.getZ() + 0.5, 6, 0.30, 0.24, 0.30, 0.03);
        } else {
            sl.sendParticles(PINK_SPARK, pos.getX() + 0.5, pos.getY() + 1.25, pos.getZ() + 0.5, 14, 0.32, 0.25, 0.32, 0.04);
            sl.sendParticles(GOLD_SPARK, pos.getX() + 0.5, pos.getY() + 1.35, pos.getZ() + 0.5, 10, 0.28, 0.20, 0.28, 0.04);
            sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 2.75, pos.getZ() + 0.5, 3, 0.24, 0.18, 0.24, 0.02);
        }
    }

    private static ItemStack createPlushStack(int variant) {
        return switch (Math.floorMod(variant, PLUSH_VARIANTS)) {
            case 1 -> new ItemStack(DanceArcadeMod.PLUSH_CAT_WHITE.get());
            case 2 -> new ItemStack(DanceArcadeMod.PLUSH_CAT_PURPLE.get());
            case 3 -> new ItemStack(DanceArcadeMod.PLUSH_CHICK.get());
            case 4 -> new ItemStack(DanceArcadeMod.PLUSH_CAPYBARA.get());
            case 5 -> new ItemStack(DanceArcadeMod.PLUSH_BUNNY.get());
            case 6 -> new ItemStack(DanceArcadeMod.PLUSH_FROG.get());
            case 7 -> new ItemStack(DanceArcadeMod.PLUSH_PENGUIN.get());
            case 8 -> new ItemStack(DanceArcadeMod.PLUSH_STAR_CAT.get());
            default -> new ItemStack(DanceArcadeMod.PLUSH_CAT_BLUE.get());
        };
    }

    public int findJackpotSlot() {
        for (int i = 0; i < PRIZE_COUNT; i++) {
            if (isPrizeInPit(i) && slotPrizes[i] == JACKPOT_VARIANT) return i;
        }
        return -1;
    }

    public boolean joinPlayer(Player player) {
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) {
            if (level != null) {
                Player existing = level.getPlayerByUUID(activePlayer);
                if (existing != null && !existing.isRemoved()
                        && existing.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= 49.0) {
                    return false;
                }
            }
        }
        if (!Plays.ready(player)) return false;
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

    public void setClawTarget(Player player, float lx, float lz) {
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) return;
        if (phase != 0) return;
        targetX = clampX(lx);
        targetZ = clampZ(lz);
    }

    public void triggerDrop(Player player) {
        if (activePlayer != null && !activePlayer.equals(player.getUUID())) return;
        if (phase != 0 || !Plays.spend(player)) return;
        if (Math.hypot(targetX - clawX, targetZ - clawZ) < 0.16f) {
            clawX = prevClawX = targetX;
            clawZ = prevClawZ = targetZ;
        }
        phase = 1;
        phaseTick = 0;
        grabBtn = 1.0f;
        lastResult = 0;
        sync();
    }

    public void seedClientPos(float x, float z) {
        clawX = prevClawX = netClawX = clampX(x);
        clawZ = prevClawZ = netClawZ = clampZ(z);
    }

    public static float clampX(float x) { return Mth.clamp(x, MIN_X, MAX_X); }
    public static float clampZ(float z) { return Mth.clamp(z, MIN_Z, MAX_Z); }

    public int getPhase() { return phase; }
    public float getClawX(float pt) { return Mth.lerp(pt, prevClawX, clawX); }
    public float getClawZ(float pt) { return Mth.lerp(pt, prevClawZ, clawZ); }
    public float getClawDrop(float pt) { return Mth.lerp(pt, prevClawDrop, clawDrop); }
    public float getClawOpen(float pt) { return Mth.lerp(pt, prevClawOpen, clawOpen); }
    public float getJoyX(float pt) { return Mth.lerp(pt, prevJoyX, joyX); }
    public float getJoyZ(float pt) { return Mth.lerp(pt, prevJoyZ, joyZ); }
    public float getGrabBtn(float pt) { return Mth.lerp(pt, prevGrabBtn, grabBtn); }
    public int getHeldPrizeType() { return heldPrizeType; }
    public int getSlotPrizeType(int slot) { return (slot >= 0 && slot < PRIZE_COUNT) ? Math.floorMod(slotPrizes[slot], PLUSH_VARIANTS) : 0; }
    public boolean isPrizeInPit(int i) { return (prizeMask & (1 << i)) != 0; }
    public int getLastResult() { return resultTimer > 0 ? lastResult : 0; }
    public int getWinsCount() { return winsCount; }

    /** Движение — коротким сообщением; полное состояние уходит только при начале, конце и пополнении. */
    private void live() { lastLive = LivePayload.send(this, lastLive); }

    @Override
    public void writeLive(FriendlyByteBuf o) {
        o.writeByte(phase).writeFloat(clawX).writeFloat(clawZ).writeFloat(clawDrop).writeFloat(clawOpen).writeFloat(joyX).writeFloat(joyZ);
        o.writeByte(heldSlot).writeByte(heldPrizeType).writeByte(prizeMask).writeByte(resultTimer > 0 ? lastResult : 0).writeShort(winsCount);
    }

    @Override
    public void readLive(FriendlyByteBuf in) {
        phase = in.readByte();
        net(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
        heldSlot = in.readByte();
        heldPrizeType = in.readByte();
        prizeMask = in.readByte() & 255;
        int r = in.readByte();
        if (r != 0 && r != getLastResult()) {
            lastResult = r;
            resultTimer = r == 4 ? 80 : r == 1 ? 55 : 45;
        }
        winsCount = in.readShort();
    }

    private void net(float cx, float cz, float cd, float co, float jx, float jz) {
        netClawX = cx; netClawZ = cz;
        netClawDrop = cd; netClawOpen = co;
        netJoyX = jx; netJoyZ = jz;
        if (!clientInit) {
            clawX = prevClawX = cx; clawZ = prevClawZ = cz;
            clawDrop = prevClawDrop = cd; clawOpen = prevClawOpen = co;
            joyX = prevJoyX = jx; joyZ = prevJoyZ = jz;
            clientInit = true;
        }
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Phase", phase);
        tag.putFloat("CX", clawX); tag.putFloat("CZ", clawZ);
        tag.putFloat("CD", clawDrop); tag.putFloat("CO", clawOpen);
        tag.putFloat("JX", joyX); tag.putFloat("JZ", joyZ);
        tag.putFloat("GB", grabBtn);
        tag.putInt("HeldSlot", heldSlot);
        tag.putInt("HeldType", heldPrizeType);
        tag.putInt("Mask", prizeMask);
        tag.putIntArray("SlotPrizes", slotPrizes);
        tag.putInt("RefillsJP", refillsSinceJackpot);
        tag.putInt("Res", lastResult);
        tag.putInt("ResT", resultTimer);
        tag.putInt("Wins", winsCount);
        if (activePlayer != null) tag.putUUID("Active", activePlayer);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int newPhase = tag.getInt("Phase");
        float cx = tag.getFloat("CX"), cz = tag.getFloat("CZ");
        float cd = tag.getFloat("CD"), co = tag.getFloat("CO");
        float jx = tag.getFloat("JX"), jz = tag.getFloat("JZ");
        if (level != null && level.isClientSide) {
            net(cx, cz, cd, co, jx, jz);
        } else {
            clawX = prevClawX = cx; clawZ = prevClawZ = cz;
            clawDrop = prevClawDrop = cd; clawOpen = prevClawOpen = co;
            joyX = prevJoyX = jx; joyZ = prevJoyZ = jz;
        }
        phase = newPhase;
        if (tag.getFloat("GB") > this.grabBtn) this.grabBtn = tag.getFloat("GB");
        heldSlot = tag.contains("HeldSlot") ? tag.getInt("HeldSlot") : -1;
        heldPrizeType = tag.contains("HeldType") ? tag.getInt("HeldType") : -1;
        prizeMask = tag.contains("Mask") ? tag.getInt("Mask") : ((1 << PRIZE_COUNT) - 1);
        int[] saved = tag.getIntArray("SlotPrizes");
        if (saved.length == PRIZE_COUNT) {
            System.arraycopy(saved, 0, slotPrizes, 0, PRIZE_COUNT);
        }
        refillsSinceJackpot = tag.getInt("RefillsJP");
        lastResult = tag.getInt("Res");
        resultTimer = tag.getInt("ResT");
        winsCount = tag.getInt("Wins");
        activePlayer = tag.hasUUID("Active") ? tag.getUUID("Active") : null;
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            activePlayer = null;
            if (heldSlot >= 0 && heldSlot < PRIZE_COUNT) prizeMask |= 1 << heldSlot;   // игрушка, висевшая в клешне, не пропадает
            heldSlot = heldPrizeType = -1;
            willSlip = false;
            phase = phaseTick = resultTimer = 0;
            targetX = clawX;
            targetZ = clawZ;
            clawDrop = prevClawDrop = 0f;
            clawOpen = prevClawOpen = 0.28f;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
