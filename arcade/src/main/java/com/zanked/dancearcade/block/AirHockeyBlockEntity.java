package com.zanked.dancearcade.block;

import net.minecraft.network.FriendlyByteBuf;
import com.zanked.dancearcade.network.LivePayload;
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

public class AirHockeyBlockEntity extends BlockEntity implements LivePayload.Live {
    private byte[] lastLive = new byte[0];
    public static final float RINK_HALF_X = 0.355f;
    public static final float RINK_HALF_Z = 0.595f;
    public static final float GOAL_HALF_W = 0.140f;
    public static final float PUCK_RADIUS = 0.054f;
    public static final float MALLET_RADIUS = 0.082f;
    public static final int WIN_SCORE = 7;

    private static final DustParticleOptions PINK_SPARK = new DustParticleOptions(new Vector3f(1.00f, 0.34f, 0.88f), 0.85f);
    private static final DustParticleOptions CYAN_SPARK = new DustParticleOptions(new Vector3f(0.18f, 0.88f, 1.00f), 0.85f);
    private static final DustParticleOptions GOLD_SPARK = new DustParticleOptions(new Vector3f(1.00f, 0.90f, 0.22f), 0.90f);

    // Live puck & mallets in unscaled table space (front P1 = +Z, far P2 = -Z)
    private float puckX = 0f, puckZ = 0f;
    private float prevPuckX = 0f, prevPuckZ = 0f;
    private float puckVx = 0f, puckVz = 0f;

    private float p1X = 0f, p1Z = 0.42f;
    private float prevP1X = 0f, prevP1Z = 0.42f;
    private float p1TargetX = 0f, p1TargetZ = 0.42f;

    private float p2X = 0f, p2Z = -0.42f;
    private float prevP2X = 0f, prevP2Z = -0.42f;
    private float p2TargetX = 0f, p2TargetZ = -0.42f;

    private int score1 = 0;
    private int score2 = 0;
    private int winner = 0; // 0=playing, 1=P1 won, 2=P2/Bot won
    private int serveTimer = 0;
    private int goalFlash = 0;
    private int hitSoundCooldown = 0;

    private boolean clientInit = false;
    private float netPuckX = 0f, netPuckZ = 0f, netPuckVx = 0f, netPuckVz = 0f;
    private float netP1X = 0f, netP1Z = 0.42f, netP2X = 0f, netP2Z = -0.42f;

    @Nullable private UUID player1 = null;
    @Nullable private UUID player2 = null;
    /** Кто заплатил за этот матч: билеты только им. */
    private boolean paid1 = false, paid2 = false;
    private long over = Long.MIN_VALUE / 2;

    public AirHockeyBlockEntity(BlockPos pos, BlockState state) {
        super(DanceArcadeMod.AIR_HOCKEY_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, AirHockeyBlockEntity be) {
        be.prevPuckX = be.puckX;
        be.prevPuckZ = be.puckZ;
        be.prevP1X = be.p1X;
        be.prevP1Z = be.p1Z;
        be.prevP2X = be.p2X;
        be.prevP2Z = be.p2Z;

        if (be.goalFlash > 0) be.goalFlash--;
        if (be.hitSoundCooldown > 0) be.hitSoundCooldown--;

        if (level.isClientSide) {
            if (be.clientInit) {
                float predX = be.puckX + be.netPuckVx * 0.96f;
                float predZ = be.puckZ + be.netPuckVz * 0.96f;
                be.puckX = Mth.clamp(predX + (be.netPuckX - predX) * 0.50f, -(RINK_HALF_X - PUCK_RADIUS), RINK_HALF_X - PUCK_RADIUS);
                be.puckZ = Mth.clamp(predZ + (be.netPuckZ - predZ) * 0.50f, -(RINK_HALF_Z - PUCK_RADIUS), RINK_HALF_Z - PUCK_RADIUS);
                be.p1X += (be.netP1X - be.p1X) * 0.58f;
                be.p1Z += (be.netP1Z - be.p1Z) * 0.58f;
                be.p2X += (be.netP2X - be.p2X) * 0.58f;
                be.p2Z += (be.netP2Z - be.p2Z) * 0.58f;
            }
            return;
        }

        // Prune disconnected / far players
        if (be.player1 != null && !isPlayerNearby(level, pos, be.player1)) be.player1 = null;
        if (be.player2 != null && !isPlayerNearby(level, pos, be.player2)) be.player2 = null;

        boolean active = (be.player1 != null || be.player2 != null);
        if (!active) {
            // Gently return puck & mallets to clean resting pose when nobody is playing
            be.puckX *= 0.85f; be.puckZ *= 0.85f; be.puckVx = 0f; be.puckVz = 0f;
            be.p1X += (0f - be.p1X) * 0.2f; be.p1Z += (0.42f - be.p1Z) * 0.2f;
            be.p2X += (0f - be.p2X) * 0.2f; be.p2Z += (-0.42f - be.p2Z) * 0.2f;
            return;
        }

        if (be.winner != 0) {
            be.puckVx *= 0.85f;
            be.puckVz *= 0.85f;
            be.puckX += be.puckVx;
            be.puckZ += be.puckVz;
            if (Math.abs(be.puckVx) + Math.abs(be.puckVz) < 1e-4f) be.puckVx = be.puckVz = 0f;
            be.live();
            return;
        }

        // Update AI Bot if side 2 is empty (or side 1 if only P2 is seated)
        if (be.player2 == null) {
            be.updateBotTarget(false);
        }
        if (be.player1 == null) {
            be.updateBotTarget(true);
        }

        // Smoothly move mallets toward their targets and compute mallet velocities for crisp smashes
        float oldP1X = be.p1X, oldP1Z = be.p1Z;
        float oldP2X = be.p2X, oldP2Z = be.p2Z;

        float p1Speed = (be.player1 != null) ? 0.62f : 0.26f;
        float p2Speed = (be.player2 != null) ? 0.62f : 0.26f;

        be.p1X = clampMalletX(be.p1X + (be.p1TargetX - be.p1X) * p1Speed);
        be.p1Z = clampMalletZ(be.p1Z + (be.p1TargetZ - be.p1Z) * p1Speed, true);
        be.p2X = clampMalletX(be.p2X + (be.p2TargetX - be.p2X) * p2Speed);
        be.p2Z = clampMalletZ(be.p2Z + (be.p2TargetZ - be.p2Z) * p2Speed, false);

        float v1x = be.p1X - oldP1X, v1z = be.p1Z - oldP1Z;
        float v2x = be.p2X - oldP2X, v2z = be.p2Z - oldP2Z;

        if (be.serveTimer > 0) {
            be.serveTimer--;
            be.live();
            return;
        }

        // 4-substep 80Hz arcade air-hockey physics (zero tunneling!)
        final int SUBSTEPS = 4;
        float dt = 1.0f / SUBSTEPS;
        boolean scored = false;

        for (int s = 0; s < SUBSTEPS; s++) {
            be.puckX += be.puckVx * dt;
            be.puckZ += be.puckVz * dt;

            // Side wall bounces (+/- X)
            float maxX = RINK_HALF_X - PUCK_RADIUS;
            if (be.puckX > maxX) {
                be.puckX = maxX;
                be.puckVx = -Math.abs(be.puckVx) * 0.94f;
                be.playWallSound(level, pos);
            } else if (be.puckX < -maxX) {
                be.puckX = -maxX;
                be.puckVx = Math.abs(be.puckVx) * 0.94f;
                be.playWallSound(level, pos);
            }

            // End wall bounces & Goal detection (+/- Z)
            float maxZ = RINK_HALF_Z - PUCK_RADIUS;
            boolean inGoalMouth = Math.abs(be.puckX) < (GOAL_HALF_W - PUCK_RADIUS * 0.35f);
            if (be.puckZ > maxZ) {
                if (inGoalMouth) {
                    if (be.puckZ > RINK_HALF_Z + 0.01f) {
                        be.onGoalScored(level, pos, 2); // Puck entered P1's goal -> Point for P2/Bot!
                        scored = true;
                        break;
                    }
                } else {
                    be.puckZ = maxZ;
                    be.puckVz = -Math.abs(be.puckVz) * 0.94f;
                    be.playWallSound(level, pos);
                }
            } else if (be.puckZ < -maxZ) {
                if (inGoalMouth) {
                    if (be.puckZ < -RINK_HALF_Z - 0.01f) {
                        be.onGoalScored(level, pos, 1); // Puck entered P2's goal -> Point for P1!
                        scored = true;
                        break;
                    }
                } else {
                    be.puckZ = -maxZ;
                    be.puckVz = Math.abs(be.puckVz) * 0.94f;
                    be.playWallSound(level, pos);
                }
            }

            // Mallet collisions (interpolated positions across substeps)
            float frac = (s + 1) * dt;
            float m1x = Mth.lerp(frac, oldP1X, be.p1X);
            float m1z = Mth.lerp(frac, oldP1Z, be.p1Z);
            float m2x = Mth.lerp(frac, oldP2X, be.p2X);
            float m2z = Mth.lerp(frac, oldP2Z, be.p2Z);

            be.collideMallet(level, pos, m1x, m1z, v1x, v1z, true);
            be.collideMallet(level, pos, m2x, m2z, v2x, v2z, false);
        }

        if (!scored) {
            // Very low ice air-cushion friction + speed cap so rallies feel fast & fun!
            be.puckVx *= 0.992f;
            be.puckVz *= 0.992f;
            float spd = (float) Math.hypot(be.puckVx, be.puckVz);
            float maxSpd = 0.21f;
            if (spd > maxSpd) {
                be.puckVx = (be.puckVx / spd) * maxSpd;
                be.puckVz = (be.puckVz / spd) * maxSpd;
            }
            // Prevent dead-center stall if puck barely moves near corners
            if (spd < 0.002f && Math.abs(be.puckZ) > 0.50f && Math.abs(be.puckX) > 0.25f) {
                be.puckVx -= Math.signum(be.puckX) * 0.012f;
                be.puckVz -= Math.signum(be.puckZ) * 0.012f;
            }
        }

        be.live();
    }

    private void updateBotTarget(boolean isSide1) {
        float dir = isSide1 ? 1.0f : -1.0f;
        float homeZ = dir * 0.43f;
        boolean puckOnMyHalf = isSide1 ? (puckZ > -0.02f) : (puckZ < 0.02f);

        if (puckOnMyHalf && serveTimer == 0) {
            // Strike aggressively toward the puck, keeping slight defensive positioning behind it!
            float targetX = Mth.clamp(puckX, -0.26f, 0.26f);
            float behind = dir * 0.03f;
            boolean puckBehindBot = isSide1 ? (puckZ > p1Z + 0.02f) : (puckZ < p2Z - 0.02f);
            float targetZ;
            if (puckBehindBot) {
                // Step aside slightly so bot never own-goals!
                targetX = puckX + (puckX > 0 ? -0.14f : 0.14f);
                targetZ = dir * 0.49f;
            } else {
                targetZ = puckZ + behind;
            }
            if (isSide1) { p1TargetX = clampMalletX(targetX); p1TargetZ = clampMalletZ(targetZ, true); }
            else         { p2TargetX = clampMalletX(targetX); p2TargetZ = clampMalletZ(targetZ, false); }
        } else {
            // Smooth goalie tracking while puck is on opponent's half
            float trackX = Mth.clamp(puckX * 0.65f, -0.17f, 0.17f);
            if (isSide1) { p1TargetX = trackX; p1TargetZ = homeZ; }
            else         { p2TargetX = trackX; p2TargetZ = homeZ; }
        }
    }

    private void collideMallet(Level level, BlockPos pos, float mx, float mz, float mvx, float mvz, boolean isP1) {
        float dx = puckX - mx;
        float dz = puckZ - mz;
        float minDist = PUCK_RADIUS + MALLET_RADIUS;
        float distSq = dx * dx + dz * dz;
        if (distSq >= minDist * minDist || distSq < 1e-8f) return;

        float dist = (float) Math.sqrt(distSq);
        float nx = dx / dist;
        float nz = dz / dist;

        // Separate puck cleanly outside mallet radius
        float overlap = minDist - dist + 0.002f;
        puckX = Mth.clamp(puckX + nx * overlap, -(RINK_HALF_X - PUCK_RADIUS), RINK_HALF_X - PUCK_RADIUS);
        puckZ = Mth.clamp(puckZ + nz * overlap, -(RINK_HALF_Z - PUCK_RADIUS), RINK_HALF_Z - PUCK_RADIUS);

        // Relative velocity reflection + energetic paddle smash!
        float rvx = puckVx - mvx;
        float rvz = puckVz - mvz;
        float relNormal = rvx * nx + rvz * nz;
        if (relNormal < 0f) {
            float restitution = 0.88f;
            puckVx -= (1.0f + restitution) * relNormal * nx;
            puckVz -= (1.0f + restitution) * relNormal * nz;
        }
        // Transfer mallet swing speed directly into puck
        puckVx += mvx * 0.72f;
        puckVz += mvz * 0.72f;

        // Ensure minimum crisp pop off paddle so puck never glues to mallet
        float newSpd = (float) Math.hypot(puckVx, puckVz);
        if (newSpd < 0.065f) {
            puckVx = nx * 0.075f;
            puckVz = nz * 0.075f;
        }

        if (hitSoundCooldown <= 0) {
            hitSoundCooldown = 2;
            float pitch = 0.92f + Math.min(newSpd * 3.0f, 0.35f);
            level.playSound(null, pos, DanceArcadeMod.HOCKEY_HIT.get(), SoundSource.BLOCKS, 0.85f, pitch);
            if (level instanceof ServerLevel sl && newSpd > 0.08f) {
                sl.sendParticles(isP1 ? PINK_SPARK : CYAN_SPARK, pos.getX() + 0.5, pos.getY() + 0.92, pos.getZ() + 0.5, 4, 0.18, 0.04, 0.25, 0.03);
            }
        }
    }

    private void playWallSound(Level level, BlockPos pos) {
        if (hitSoundCooldown <= 0) {
            hitSoundCooldown = 2;
            level.playSound(null, pos, DanceArcadeMod.HOCKEY_WALL.get(), SoundSource.BLOCKS, 0.65f, 0.95f + level.random.nextFloat() * 0.15f);
        }
    }

    private void onGoalScored(Level level, BlockPos pos, int scorer) {
        if (scorer == 1) score1++;
        else score2++;
        goalFlash = 16;

        puckX = prevPuckX = 0f;
        // Serve puck slightly toward the player who was scored on!
        puckZ = (scorer == 1) ? -0.18f : 0.18f;
        puckVx = 0f;
        puckVz = 0f;
        serveTimer = 18;

        if (score1 >= WIN_SCORE) {
            winner = 1;
        } else if (score2 >= WIN_SCORE) {
            winner = 2;
        }

        if (winner != 0) {
            UUID w = winner == 1 ? player1 : player2, l = winner == 1 ? player2 : player1;
            int low = Math.min(score1, score2);
            if (w != null && (winner == 1 ? paid1 : paid2)) Tickets.award(level, pos, level.getPlayerByUUID(w), "hockey", 5 + WIN_SCORE - low, low == 0);
            if (l != null && (winner == 1 ? paid2 : paid1)) Tickets.award(level, pos, level.getPlayerByUUID(l), "hockey", low / 2, false);
            paid1 = paid2 = false;
            over = level.getGameTime();
        }

        if (level instanceof ServerLevel sl) {
            sl.playSound(null, pos, DanceArcadeMod.HOCKEY_GOAL.get(), SoundSource.BLOCKS, 1.0f, winner != 0 ? 1.15f : 1.0f);
            DustParticleOptions dust = (scorer == 1) ? PINK_SPARK : CYAN_SPARK;
            sl.sendParticles(dust, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 16, 0.32, 0.18, 0.45, 0.04);
            sl.sendParticles(GOLD_SPARK, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 10, 0.28, 0.20, 0.38, 0.04);
            if (winner != 0) {
                sl.sendParticles(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5, 10, 0.35, 0.25, 0.40, 0.03);
            }
        }
        sync();
    }

    public int joinPlayer(Player player) {
        UUID id = player.getUUID();
        if (id.equals(player1)) return 1;
        if (id.equals(player2)) return 2;

        if (player1 != null && player2 != null || !Plays.spend(player)) return 0;
        if (player1 == null) {
            player1 = id;
            paid1 = true;
            if (player2 == null) resetBoard(true);
            else if (winner != 0) {
                charge();
                resetBoard(true);
            }
            sync();
            return 1;
        }
        if (player2 == null) {
            player2 = id;
            paid2 = true;
            charge();
            resetBoard(true); // Start fresh 1v1 match when a friend joins!
            sync();
            return 2;
        }
        return 0; // Table already has 2 players
    }

    public void leavePlayer(Player player) {
        UUID id = player.getUUID();
        boolean changed = false;
        if (id.equals(player1)) { player1 = null; changed = true; }
        if (id.equals(player2)) { player2 = null; changed = true; }
        if (changed) {
            if (player1 == null && player2 == null) {
                resetBoard(false);
            }
            sync();
        }
    }

    public void setPlayerTarget(Player player, float lx, float lz) {
        UUID id = player.getUUID();
        if (id.equals(player1)) {
            p1TargetX = clampMalletX(lx);
            p1TargetZ = clampMalletZ(lz, true);
        } else if (id.equals(player2)) {
            p2TargetX = clampMalletX(lx);
            p2TargetZ = clampMalletZ(lz, false);
        }
    }

    /** Новый матч: игру списываем и у соперника; если нечем — он доиграет, но без билетов. */
    private void charge() {
        if (level == null) return;
        Player a = player1 == null ? null : level.getPlayerByUUID(player1), b = player2 == null ? null : level.getPlayerByUUID(player2);
        if (a != null && !paid1) paid1 = Plays.spend(a);
        if (b != null && !paid2) paid2 = Plays.spend(b);
    }

    public void restartMatch(Player player) {
        UUID id = player.getUUID();
        if (!id.equals(player1) && !id.equals(player2)) return;
        if (winner == 0 || level == null || level.getGameTime() - over < Plays.PAUSE || !Plays.spend(player)) return;
        if (id.equals(player1)) paid1 = true;
        else paid2 = true;
        charge();
        resetBoard(true);
        if (level != null) {
            level.playSound(null, worldPosition, DanceArcadeMod.HIT_PERFECT.get(), SoundSource.BLOCKS, 0.75f, 1.15f);
        }
        sync();
    }

    private void resetBoard(boolean kickServe) {
        score1 = 0;
        score2 = 0;
        winner = 0;
        goalFlash = 0;
        puckX = 0f;
        puckZ = 0f;
        puckVx = 0f;
        puckVz = kickServe ? 0.045f : 0f;
        serveTimer = kickServe ? 10 : 0;
        p1X = p1TargetX = 0f; p1Z = p1TargetZ = 0.42f;
        p2X = p2TargetX = 0f; p2Z = p2TargetZ = -0.42f;
    }

    public static float clampMalletX(float x) {
        float lim = RINK_HALF_X - MALLET_RADIUS - 0.005f;
        return Mth.clamp(x, -lim, lim);
    }

    public static float clampMalletZ(float z, boolean isSide1) {
        float minMid = MALLET_RADIUS + 0.015f;
        float maxEnd = RINK_HALF_Z - MALLET_RADIUS - 0.010f;
        return isSide1 ? Mth.clamp(z, minMid, maxEnd) : Mth.clamp(z, -maxEnd, -minMid);
    }

    private static boolean isPlayerNearby(Level level, BlockPos pos, UUID id) {
        Player p = level.getPlayerByUUID(id);
        return p != null && !p.isRemoved() && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    public float getPuckX(float pt) { return Mth.lerp(pt, prevPuckX, puckX); }
    public float getPuckZ(float pt) { return Mth.lerp(pt, prevPuckZ, puckZ); }
    public float getP1X(float pt) { return Mth.lerp(pt, prevP1X, p1X); }
    public float getP1Z(float pt) { return Mth.lerp(pt, prevP1Z, p1Z); }
    public float getP2X(float pt) { return Mth.lerp(pt, prevP2X, p2X); }
    public float getP2Z(float pt) { return Mth.lerp(pt, prevP2Z, p2Z); }
    public int getScore1() { return score1; }
    public int getScore2() { return score2; }
    public int getWinner() { return winner; }
    public int getGoalFlash() { return goalFlash; }
    public boolean isPvp() { return player1 != null && player2 != null; }

    private void live() { lastLive = LivePayload.send(this, lastLive); }

    @Override
    public void writeLive(FriendlyByteBuf o) {
        o.writeFloat(puckX).writeFloat(puckZ).writeFloat(puckVx).writeFloat(puckVz);
        o.writeFloat(p1X).writeFloat(p1Z).writeFloat(p2X).writeFloat(p2Z);
    }

    @Override
    public void readLive(FriendlyByteBuf in) {
        net(in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
    }

    /** Новое положение с сервера: рисуем плавно, а при скачке (гол, начало матча) — сразу на месте. */
    private void net(float px, float pz, float pvx, float pvz, float x1, float z1, float x2, float z2) {
        netPuckX = px; netPuckZ = pz; netPuckVx = pvx; netPuckVz = pvz;
        netP1X = x1; netP1Z = z1; netP2X = x2; netP2Z = z2;
        float jump = (float) Math.hypot(px - puckX, pz - puckZ);
        if (!clientInit || jump > 0.35f) {
            puckX = prevPuckX = px; puckZ = prevPuckZ = pz;
            if (!clientInit) {
                p1X = prevP1X = x1; p1Z = prevP1Z = z1;
                p2X = prevP2X = x2; p2Z = prevP2Z = z2;
            }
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
        tag.putFloat("PX", puckX); tag.putFloat("PZ", puckZ);
        tag.putFloat("PVX", puckVx); tag.putFloat("PVZ", puckVz);
        tag.putFloat("P1X", p1X);  tag.putFloat("P1Z", p1Z);
        tag.putFloat("P2X", p2X);  tag.putFloat("P2Z", p2Z);
        tag.putInt("S1", score1);  tag.putInt("S2", score2);
        tag.putInt("Win", winner); tag.putInt("Flash", goalFlash);
        if (player1 != null) tag.putUUID("P1", player1);
        if (player2 != null) tag.putUUID("P2", player2);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        float px = tag.getFloat("PX"), pz = tag.getFloat("PZ");
        float pvx = tag.getFloat("PVX"), pvz = tag.getFloat("PVZ");
        float x1 = tag.getFloat("P1X"), z1 = tag.getFloat("P1Z");
        float x2 = tag.getFloat("P2X"), z2 = tag.getFloat("P2Z");
        if (level != null && level.isClientSide) {
            net(px, pz, pvx, pvz, x1, z1, x2, z2);
        } else {
            puckX = prevPuckX = px; puckZ = prevPuckZ = pz;
            puckVx = pvx; puckVz = pvz;
            p1X = prevP1X = x1; p1Z = prevP1Z = z1;
            p2X = prevP2X = x2; p2Z = prevP2Z = z2;
        }
        score1 = tag.getInt("S1");  score2 = tag.getInt("S2");
        winner = tag.getInt("Win"); goalFlash = tag.getInt("Flash");
        player1 = tag.hasUUID("P1") ? tag.getUUID("P1") : null;
        player2 = tag.hasUUID("P2") ? tag.getUUID("P2") : null;
        if (level == null) {                                      // мир только загрузился: игра, прерванная выходом, не продолжается сама
            player1 = player2 = null;
            resetBoard(false);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
