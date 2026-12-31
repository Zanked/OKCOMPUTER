package com.zhiteli.entity;

import com.zhiteli.Zhiteli;
import com.zhiteli.look.Look;
import com.zhiteli.look.Parts;
import com.zhiteli.net.Net;
import com.zhiteli.talk.Act;
import com.zhiteli.talk.Bio;
import com.zhiteli.talk.Journal;
import com.zhiteli.talk.Rule;
import com.zhiteli.talk.Talks;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Житель. Своя короткая жизнь вместо обычной «мобовой»: ни поиска целей, ни эффектов, ни давки — поэтому стоящий житель
 * почти ничего не стоит, а идущий просто переставляется по готовой дороге. Весь ум — в Mind.
 */
public final class Resident extends LivingEntity {
    public static final int NAME = 1, BLINK = 2, WATCH = 4, SOFT = 8, HIDDEN = 16, QUEST = 32, MOVING = 64;
    private static final EntityDataAccessor<CompoundTag> LOOK = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<String> TITLE = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.STRING), JOB = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Byte> FLAGS = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.BYTE), ANIM = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.BYTE),
            FACE = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.BYTE), GAIT = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(Resident.class, EntityDataSerializers.FLOAT);

    private final ItemStack[] worn = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    public Bio bio = new Bio();
    public final Mind mind = new Mind(this);
    /** Разобранная внешность, чтобы не читать её каждый кадр. */
    private Look look;
    /** Что рисует клиент: плавные переходы движений, взгляд, облачко со словами. */
    public final Show show = new Show();

    public static final class Show {
        public Anim from = Anim.STAND, to = Anim.STAND;
        /** Когда началось нынешнее движение, такты. */
        public float since = -100;
        public float headYaw, headPitch, headYawO, headPitchO;
        public String bubble = "";
        public int bubbleEnd, bubbleStart;
        /** Житель из окна: стоит на месте и смотрит, куда скажут. */
        public boolean doll;
        public boolean mark;
    }

    public Resident(EntityType<? extends Resident> t, Level lv) {
        super(t, lv);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOK, new CompoundTag());
        b.define(TITLE, "");
        b.define(JOB, "");
        b.define(FLAGS, (byte) (NAME | BLINK | WATCH | SOFT));
        b.define(ANIM, (byte) 0);
        b.define(FACE, (byte) 0);
        b.define(GAIT, (byte) 1);
        b.define(SIZE, 1F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> k) {
        super.onSyncedDataUpdated(k);
        if (LOOK.equals(k)) look = null;
        if (SIZE.equals(k)) refreshDimensions();
        if (ANIM.equals(k) && show != null) {
            show.from = show.to;
            show.to = anim();
            show.since = tickCount;
        }
    }

    // ---------------------------------------------------------------- что видно всем
    public Look look() {
        if (look == null) look = Look.load(entityData.get(LOOK));
        return look;
    }

    public void setLook(Look k) {
        entityData.set(LOOK, k.save());
        look = null;
    }
    public String title() { return entityData.get(TITLE); }
    public String job() { return entityData.get(JOB); }
    public void setTitle(String s) { entityData.set(TITLE, s); }
    public boolean flag(int f) { return (entityData.get(FLAGS) & f) != 0; }
    public void flag(int f, boolean on) {
        byte b = entityData.get(FLAGS);
        entityData.set(FLAGS, (byte) (on ? b | f : b & ~f));
    }
    public Anim anim() { return Anim.of(entityData.get(ANIM)); }
    public void setAnim(Anim a) { entityData.set(ANIM, (byte) a.ordinal()); }
    public int face() { return entityData.get(FACE); }
    public void setFace(String s) { entityData.set(FACE, (byte) Math.max(0, Parts.FACES.indexOf(s))); }
    public int gait() { return entityData.get(GAIT); }
    public void setGait(int g) { entityData.set(GAIT, (byte) g); }

    /** Разложить страницу альбома по тому, что видят игроки. */
    public void show(Bio b) {
        bio = b;
        setLook(b.look);
        entityData.set(TITLE, b.name);
        entityData.set(JOB, b.job);
        flag(NAME, b.showName);
        flag(BLINK, b.blink);
        flag(WATCH, b.watch);
        flag(SOFT, b.soft);
        flag(QUEST, !b.quests.isEmpty());
        entityData.set(SIZE, b.size);
        setFace(b.face);
        wear(EquipmentSlot.MAINHAND, b.main);
        wear(EquipmentSlot.OFFHAND, b.off);
        wear(EquipmentSlot.HEAD, b.head);
        if (level() instanceof ServerLevel s) s.getChunkSource().broadcast(this, new ClientboundSetEquipmentPacket(getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, b.main.copy()), Pair.of(EquipmentSlot.OFFHAND, b.off.copy()), Pair.of(EquipmentSlot.HEAD, b.head.copy()))));
    }

    private static int slot(EquipmentSlot s) { return s == EquipmentSlot.MAINHAND ? 0 : s == EquipmentSlot.OFFHAND ? 1 : s == EquipmentSlot.HEAD ? 2 : -1; }
    private void wear(EquipmentSlot s, ItemStack i) { worn[slot(s)] = i.copy(); }
    @Override public ItemStack getItemBySlot(EquipmentSlot s) { return slot(s) < 0 || worn == null ? ItemStack.EMPTY : worn[slot(s)]; }
    @Override public void setItemSlot(EquipmentSlot s, ItemStack i) { if (slot(s) >= 0) worn[slot(s)] = i; }
    @Override public Iterable<ItemStack> getArmorSlots() { return List.of(); }
    @Override public HumanoidArm getMainArm() { return HumanoidArm.RIGHT; }

    // ---------------------------------------------------------------- размеры и касания
    @Override public float getScale() { return entityData == null ? 1 : entityData.get(SIZE); }
    @Override public EntityDimensions getDefaultDimensions(Pose p) { return getType().getDimensions(); }
    @Override public boolean isPushable() { return flag(SOFT) && !flag(HIDDEN); }
    @Override public boolean isPickable() { return !flag(HIDDEN) && !isRemoved(); }
    /** Жителя не сдвинуть, но сквозь него не проходят: отодвигается тот, кто толкает. */
    @Override
    public void push(Entity e) {
        if (e.noPhysics || e instanceof Resident) return;
        double x = e.getX() - getX(), z = e.getZ() - getZ(), d = Math.sqrt(x * x + z * z);
        if (d > 0.01) e.push(x / d * 0.06, 0, z / d * 0.06);
    }
    @Override public void push(double x, double y, double z) {}
    @Override public void knockback(double s, double x, double z) {}
    @Override protected void pushEntities() {}
    @Override public boolean isAffectedByPotions() { return false; }
    @Override public boolean canBeAffected(MobEffectInstance e) { return false; }
    @Override public boolean canBeSeenAsEnemy() { return false; }
    @Override public boolean attackable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBreatheUnderwater() { return true; }
    @Override public boolean ignoreExplosion(net.minecraft.world.level.Explosion e) { return true; }
    @Override public boolean isInvulnerableTo(DamageSource s) { return !s.is(DamageTypeTags.BYPASSES_INVULNERABILITY); }
    @Override public boolean isInvisible() { return flag(HIDDEN) || super.isInvisible(); }

    @Override
    public boolean hurt(DamageSource s, float n) {
        if (level().isClientSide || !s.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || s.getEntity() instanceof Player) return false;
        discard();
        return true;
    }

    @Override
    public boolean skipAttackInteraction(Entity e) {
        if (e instanceof ServerPlayer p) mind.on(Rule.When.HIT, p, 0);
        return true;
    }

    @Override public ItemStack getPickResult() { return new ItemStack(Zhiteli.ALBUM.get()); }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (p instanceof ServerPlayer s) {
            if (s.getMainHandItem().is(Zhiteli.ALBUM.get()) && Zhiteli.edits(s)) Net.edit(s, this);
            else Talks.click(s, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ---------------------------------------------------------------- такт
    @Override
    public void tick() {
        yBodyRotO = yBodyRot;
        yHeadRotO = yHeadRot;
        if (level().isClientSide) glide();
        else mind.tick((ServerLevel) level());
        firstTick = false;
    }

    /** У игрока: плавно едет туда, где житель на сервере, переставляет ноги и смотрит на того, кто рядом. */
    private void glide() {
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
            lerpSteps--;
        }
        float moved = (float) Math.hypot(getX() - xo, getZ() - zo);
        walkAnimation.update(Math.min(1, moved * 4 / getScale()), 0.4F);
        yBodyRot = getYRot();
        show.headYawO = show.headYaw;
        show.headPitchO = show.headPitch;
        if (show.doll) return;
        Zhiteli.CLIENT.gaze(this);
        yHeadRot = yBodyRot + show.headYaw;
    }

    @Override public void lerpHeadTo(float yaw, int steps) {}
    @Override public boolean shouldBeSaved() { return super.shouldBeSaved(); }

    public Vec3 mouth() { return position().add(0, 1.5 * getScale(), 0); }

    // ---------------------------------------------------------------- сохранение
    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.put("Bio", bio.save(registryAccess()));
        mind.save(t);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        show(Bio.load(t.getCompound("Bio"), registryAccess()));
        mind.load(t);
        setNoGravity(true);
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel s) Journal.get(s.getServer()).seen(this);
    }

    @Override
    public void remove(RemovalReason r) {
        if (!level().isClientSide && r.shouldDestroy()) {
            Journal.get(((ServerLevel) level()).getServer()).gone(getUUID());
            Talks.gone(this);
        }
        super.remove(r);
    }

    /** Повернуться не резче, чем на step градусов. */
    boolean turn(float want, float step) {
        float d = Mth.wrapDegrees(want - getYRot());
        setYRot(getYRot() + Mth.clamp(d, -step, step));
        yBodyRot = getYRot();
        return Math.abs(d) <= step + 0.5F;
    }
}
