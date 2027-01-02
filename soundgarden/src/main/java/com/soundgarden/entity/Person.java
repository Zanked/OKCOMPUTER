package com.soundgarden.entity;

import com.soundgarden.Soundgarden;
import com.soundgarden.Orchestra;
import com.soundgarden.Stage;
import com.soundgarden.item.InstrumentItem;
import com.soundgarden.music.Hit;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Музыкант или зритель. Музыкант играет то, что ему дали в руки; зритель идёт на звук. */
public class Person extends PathfinderMob {
    /** Ставит клиент: сейчас тяжёлый припев, зал слэмится. */
    public static boolean rocking;
    public static final int ROCK = 0, FAN = 1, ORCHESTRA = 2, IDLE = 0, WATCH = 1, APPLAUD = 2, ENCORE = 3, BRAVO = 4;
    /** Номера лиц. Оркестр — десять музыкантов и четыре оперных певца, чётные — дамы. Новые добавляются в конец: номера лежат в мирах. */
    private static final int ORCH = 20, STARS = 30, PUNKS = 34, MOSHERS = 44, LOOKS = 50;
    private static final int[][] FACES = {span(0, 8, PUNKS, MOSHERS), span(8, ORCH, MOSHERS, LOOKS), span(ORCH, PUNKS, 0, 0)};
    private static final java.util.Set<Integer> LADIES = java.util.Set.of(1, 4, 6, 8, 10, 11, 12, 14, 16, 18, 34, 36, 38, 40, 42, 44, 46, 48);

    private static int[] span(int a, int b, int c, int d) { return java.util.stream.IntStream.concat(java.util.stream.IntStream.range(a, b), java.util.stream.IntStream.range(c, d)).toArray(); }

    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Person.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ARTIST = SynchedEntityData.defineId(Person.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(Person.class, EntityDataSerializers.BYTE);

    /** Где человека поставили: сюда он возвращается. */
    private Vec3 home = Vec3.ZERO;
    private float homeYaw;
    private int stoodUp;
    /** Только у клиента: насколько он уже втянулся в танец и захлопал (0..1), плавно. */
    public float dance, danceO, clap, clapO, chant, chantO, bravo;
    /** Только у клиента: насколько разошёлся в слэме — чтобы вход и выход были плавными. */
    public float wild;
    /** Плавность движений — дело клиента: он хранит здесь свои пружины. */
    public Object joints;
    /** Только у клиента: едет по рукам, далеко от своего места. */
    public boolean far;

    public Person(EntityType<? extends Person> t, Level l) {
        super(t, l);
        setPersistenceRequired();
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0);
    }

    public static AttributeSupplier.Builder attributes() { return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOK, 0);
        b.define(ARTIST, false);
        b.define(MOOD, (byte) 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Perform());
        goalSelector.addGoal(2, new Watch());
        goalSelector.addGoal(3, new Home());
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6, 0.03F) {
            @Override public boolean canUse() { return !artist() && super.canUse(); }
        });
    }

    // ---------------------------------------------------------------- кто это
    public boolean artist() { return entityData.get(ARTIST); }
    public int mood() { return entityData.get(MOOD); }
    private void mood(int m) { if (mood() != m) entityData.set(MOOD, (byte) m); }
    public int look() { return Mth.clamp(entityData.get(LOOK), 0, LOOKS - 1); }
    private int group() { int l = look(); return l < 8 || l >= PUNKS && l < MOSHERS ? ROCK : l < ORCH || l >= MOSHERS ? FAN : ORCHESTRA; }
    /** Одет для оркестра: играет сидя на стуле. */
    public boolean formal() { return group() == ORCHESTRA; }
    /** Каким голосом поёт. */
    public boolean lady() { return formal() ? look() % 2 == 0 : LADIES.contains(look()); }
    public String lookName() { 
        int l = look();
        return l < 8 ? "rock" + l : l < ORCH ? "fan" + (l - 8) : l < STARS ? "orch" + (l - ORCH) : l < PUNKS ? "star" + (l - STARS) : l < MOSHERS ? "punk" + (l - PUNKS) : "mosh" + (l - MOSHERS);
    }
    public boolean hasSticks() { return getMainHandItem().is(Soundgarden.DRUMSTICKS.get()); }

    /** На чём играет сейчас: что в руках или за чем сидит. -1 — ни на чём. */
    public int playing() {
        if (!artist()) return -1;
        if (getVehicle() instanceof Furniture f) return f instanceof DrumKit && !hasSticks() ? -1 : f.inst();
        return InstrumentItem.kind(getMainHandItem());
    }

    public void arrive(int who, float yaw) {
        entityData.set(ARTIST, who != FAN);
        entityData.set(LOOK, fresh(who == ORCHESTRA ? span(ORCH, STARS, 0, 0) : FACES[who]));
        home(position(), yaw);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    /** Лицо, которого рядом ещё нет (или которых меньше всего): в толпе не должно быть близнецов. */
    private int fresh(int... of) {
        int n = of.length;
        int[] used = new int[n];
        for (Person p : level().getEntitiesOfClass(Person.class, getBoundingBox().inflate(40), q -> q != this)) for (int k = 0; k < n; k++) if (of[k] == p.look()) used[k]++;
        int min = java.util.Arrays.stream(used).min().orElse(0), i = random.nextInt(n);
        while (used[i] > min) i = (i + 1) % n;
        return of[i];
    }

    private void home(Vec3 v, float yaw) {
        home = v;
        homeYaw = Mth.wrapDegrees(yaw);
    }

    public void standUp() {
        stoodUp = 200;
        stopRiding();
        home(position(), homeYaw);
    }

    // ---------------------------------------------------------------- руками
    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack s = p.getItemInHand(hand), mine = getMainHandItem();
        boolean tool = InstrumentItem.kind(s) >= 0 || s.is(Soundgarden.DRUMSTICKS.get());
        if (!tool && !s.isEmpty()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (tool) {
            ItemStack give = s.copyWithCount(1);
            if (ItemStack.isSameItemSameComponents(give, mine)) return InteractionResult.CONSUME;
            s.consume(1, p);
            back(p, mine);
            if (isPassenger()) stopRiding();
            setItemSlot(EquipmentSlot.MAINHAND, give);
            setGuaranteedDrop(EquipmentSlot.MAINHAND);
            stoodUp = 0;
            if (InstrumentItem.kind(give) == Hit.OPERA && look() >= ORCH && look() < STARS) entityData.set(LOOK, fresh(STARS + look() % 2, STARS + 2 + look() % 2));   // вышла на сцену — в концертном платье
            entityData.set(ARTIST, true);
            mood(IDLE);
            home(position(), getYRot());
            playSound(SoundEvents.ITEM_PICKUP, 0.6F, 0.9F);
            if (give.is(Soundgarden.DRUMSTICKS.get()) && place() == null) p.displayClientMessage(Component.translatable("msg.soundgarden.no_kit"), true);
        } else if (p.isSecondaryUseActive() && !mine.isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            if (isPassenger()) stopRiding();
            back(p, mine);
        } else {
            int[] of = FACES[group()];
            int at = 0;
            while (at < of.length - 1 && of[at] != look()) at++;
            entityData.set(LOOK, of[(at + 1) % of.length]);
            playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.6F, 1.1F);
        }
        return InteractionResult.CONSUME;
    }

    private void back(Player p, ItemStack s) {
        if (!s.isEmpty() && !(p.hasInfiniteMaterials() && p.getInventory().contains(s)) && !p.getInventory().add(s.copy())) p.drop(s.copy(), false);
    }

    /** Людей здесь не бьют. Присел и ударил — попрощался: человек уходит и оставляет инструмент. */
    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(src, amount);
        if (level().isClientSide || isRemoved()) return false;
        if (src.getEntity() instanceof Player p && src.getDirectEntity() == p && p.isSecondaryUseActive() && p.mayBuild()) {
            if (!p.hasInfiniteMaterials()) {
                spawnAtLocation(getMainHandItem());
                spawnAtLocation(pass());
            }
            ((ServerLevel) level()).sendParticles(ParticleTypes.POOF, getX(), getY() + 0.9, getZ(), 14, 0.25, 0.5, 0.25, 0.02);
            playSound(SoundEvents.ITEM_PICKUP, 0.5F, 0.6F);
            discard();
        }
        return false;
    }

    // ---------------------------------------------------------------- поведение
    private net.minecraft.world.item.Item pass() { return (group() == ROCK ? Soundgarden.PASS : group() == FAN || !Orchestra.here ? Soundgarden.TICKET : Orchestra.INVITE).get(); }

    /** Ближайшее свободное место: с палочками — за барабаны, с пустыми руками — за рояль, арфу или литавры. */
    private Furniture place() {
        boolean sticks = hasSticks();
        if (!sticks && !getMainHandItem().isEmpty()) return null;
        List<Furniture> l = level().getEntitiesOfClass(Furniture.class, getBoundingBox().inflate(14, 4, 14), k -> k.getPassengers().isEmpty() && k instanceof DrumKit == sticks);
        return l.stream().min(Comparator.comparingDouble(k -> k.distanceToSqr(this))).orElse(null);
    }

    /** Музыкант стоит на своём месте; с палочками идёт за установку, с дирижёрской — к пульту. */
    private final class Perform extends Goal {
        private Furniture to;
        /** Пульт, за которым стоит дирижёр. */
        private com.soundgarden.block.DeskBlockEntity desk;
        private int wait;

        Perform() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { return artist(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void tick() {
            if (stoodUp > 0) stoodUp--;
            if (getVehicle() instanceof Furniture f) {
                if (f instanceof DrumKit != hasSticks() || !(f instanceof DrumKit) && !getMainHandItem().isEmpty()) stopRiding();
                return;
            }
            Vec3 home = Person.this.home;
            float homeYaw = Person.this.homeYaw;
            if (desk != null && !desk.isRemoved()) {
                net.minecraft.core.Direction d = desk.getBlockState().getValue(com.soundgarden.block.PodiumBlock.FACING);
                home = Vec3.atBottomCenterOf(desk.getBlockPos()).add(d.getStepX() * 1.05, 0, d.getStepZ() * 1.05);
                homeYaw = d.getOpposite().toYRot();
            }
            if (--wait <= 0) {
                wait = 15 + random.nextInt(10);
                to = stoodUp <= 0 ? place() : null;
                desk = InstrumentItem.kind(getMainHandItem()) == Hit.BATON ? Stage.desk((ServerLevel) level(), position(), false, true) : null;
                if (to != null) {
                    if (distanceToSqr(to) < Mth.square(2.5 + to.getBbWidth() * 0.4)) {
                        getNavigation().stop();
                        if (startRiding(to)) to = null;
                        return;
                    }
                    getNavigation().moveTo(to, 1);
                } else if (position().distanceToSqr(home) > 1.2) getNavigation().moveTo(home.x, home.y, home.z, 1);
            }
            if (getNavigation().isDone() && position().distanceToSqr(home) <= 1.6) {
                setYRot(Mth.approachDegrees(getYRot(), homeYaw, 12));
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
                setXRot(0);
            }
        }
    }

    /** Зритель: услышал концерт — встал в полукруг, смотрит и пляшет; кончилось — хлопает. */
    private final class Watch extends Goal {
        private Stage.Focus f;
        private Vec3 spot;
        private int wait, clapping, stuck, seen, chanting;

        /** Сколько людей стояло рядом, когда музыка кончилась, и какая она была. */
        private int crowd;
        private boolean classic;

        Watch() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override
        public boolean canUse() {
            if (artist() || (tickCount + getId()) % 10 != 0) return false;
            f = Stage.focus((ServerLevel) level(), position(), 28);
            return f != null;
        }

        @Override public boolean canContinueToUse() { return !artist() && (f != null || clapping > 0 || chanting > 0); }
        @Override public boolean requiresUpdateEveryTick() { return true; }

        @Override
        public void start() {
            wait = random.nextInt(15);
            stuck = clapping = seen = chanting = 0;
            spot = null;
        }

        @Override
        public void stop() {
            if (f != null) f.leave(getUUID());
            f = null;
            mood(IDLE);
            getNavigation().stop();
            home(position(), getYRot());
        }

        @Override
        public void tick() {
            if (f != null) seen++;
            else if (clapping > 12 && seen >= 500 && Stage.chanting((ServerLevel) level(), position())) clapping = 2 + random.nextInt(10);
            if (clapping > 0 && --clapping == 0 && f == null) {
                if (seen >= 500 && crowd >= 3) {                           // концерт был настоящий — «ещё!»
                    chanting = (classic ? 48 : 78) + random.nextInt(12);
                    mood(classic ? BRAVO : ENCORE);
                    Stage.chant((ServerLevel) level(), position(), crowd, classic);
                }
                seen = 0;
                return;
            }
            if (chanting > 0 && --chanting == 0 && f == null) return;
            if (--wait <= 0 && clapping == 0) {
                wait = 10 + random.nextInt(6);
                Stage.Focus now = Stage.focus((ServerLevel) level(), position(), 34);
                if (now != f) {
                    if (f != null) {
                        f.leave(getUUID());
                        if (now == null) {                                 // доиграли
                            crowd = f.size() + 1;
                            classic = f.classic;
                            Stage.applaud((ServerLevel) level(), position(), crowd);
                            clapping = 90 + random.nextInt(40);
                            mood(APPLAUD);
                            lookAt(f.center);
                        }
                    }
                    f = now;
                    chanting = 0;
                    spot = null;
                    stuck = 0;
                }
                if (f != null) walk();
            }
            if (f != null) lookAt(f.center);
        }

        private void walk() {
            mood(f.resting ? APPLAUD : WATCH);
            if (spot == null) {
                int seat = f.seat(getUUID());
                for (int i = 0; i < 6 && spot == null; i++) {
                    spot = ground(f.spot(seat, getUUID()));
                    if (spot == null) seat = f.nextSeat(getUUID());
                }
                if (spot == null) spot = position();
            }
            double d = position().distanceToSqr(spot);
            if (d > 0.8 && stuck < 8) {
                if (getNavigation().isDone()) {
                    stuck++;
                    getNavigation().moveTo(spot.x, spot.y, spot.z, d > 60 ? 1.35 : 1.05);
                }
            } else if (d <= 0.8) stuck = Math.min(stuck, 6);
        }

        private void lookAt(Vec3 c) { getLookControl().setLookAt(c.x, c.y + 1.4, c.z, 20, 20); }

        /** Пол рядом с этой высотой, где можно стоять. */
        private Vec3 ground(Vec3 v) {
            Level l = level();
            for (int dy : new int[]{0, -1, 1, -2, 2, -3, -4}) {
                BlockPos p = BlockPos.containing(v.x, v.y + dy + 0.1, v.z);
                if (!l.isLoaded(p)) return null;
                if (l.getBlockState(p.below()).isFaceSturdy(l, p.below(), net.minecraft.core.Direction.UP) && l.getBlockState(p).getCollisionShape(l, p).isEmpty() && l.getBlockState(p.above()).getCollisionShape(l, p.above()).isEmpty() && l.getFluidState(p).isEmpty()) return new Vec3(v.x, p.getY(), v.z);
            }
            return null;
        }
    }

    /** Без концерта зритель изредка прохаживается рядом со своим местом. */
    private final class Home extends Goal {
        Home() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Override public boolean canUse() { return !artist() && random.nextInt(reducedTickDelay(260)) == 0; }
        @Override public boolean canContinueToUse() { return !getNavigation().isDone(); }

        @Override
        public void start() {
            double a = random.nextDouble() * Math.PI * 2, r = random.nextDouble() * 5;
            getNavigation().moveTo(home.x + Math.cos(a) * r, home.y, home.z + Math.sin(a) * r, 0.85);
        }
    }

    // ---------------------------------------------------------------- прочее
    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        danceO = dance;
        clapO = clap;
        dance += ((mood() == WATCH ? 1 : 0) - dance) * 0.12F;
        clap += ((mood() == APPLAUD || mood() == BRAVO ? 1 : 0) - clap) * 0.2F;
        wild += ((rocking ? 1 : 0) - wild) * 0.08F;
        chantO = chant;
        chant += ((mood() == ENCORE ? 1 : 0) - chant) * 0.25F;
        bravo += ((mood() == BRAVO ? 1 : 0) - bravo) * 0.25F;
    }

    /** Зритель на концерте может ехать по рукам далеко от своего места: рисовать его надо и тогда. */
    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { return far ? getBoundingBox().inflate(7, 2.5, 7) : wild > 0.01F && dance > 0.01F && !artist() ? getBoundingBox().inflate(1.8, 0.3, 1.8) : super.getBoundingBoxForCulling(); }

    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    /** Того, кто держит инструмент, толпа не сталкивает ни с места, ни с педали: посторонится она сама. */
    @Override public void push(net.minecraft.world.entity.Entity e) {
        net.minecraft.world.phys.Vec3 v = e.getDeltaMovement();
        super.push(e);
        if (plays(e)) e.setDeltaMovement(v);
    }

    @Override protected void doPush(net.minecraft.world.entity.Entity e) {
        net.minecraft.world.phys.Vec3 v = e.getDeltaMovement();
        super.doPush(e);
        if (plays(e)) e.setDeltaMovement(v);
    }

    private static boolean plays(net.minecraft.world.entity.Entity e) { return e instanceof net.minecraft.world.entity.player.Player p && com.soundgarden.item.InstrumentItem.kind(p.getMainHandItem()) >= 0; }

    @Override public boolean isPushable() { return !artist() && super.isPushable(); }
    @Override protected boolean canRide(Entity e) { return e instanceof Furniture; }
    @Override public boolean isPersistenceRequired() { return true; }
    @Override public ItemStack getPickResult() { return new ItemStack(pass()); }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("look", look());
        t.putBoolean("artist", artist());
        t.putDouble("homeX", home.x);
        t.putDouble("homeY", home.y);
        t.putDouble("homeZ", home.z);
        t.putFloat("homeYaw", homeYaw);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        entityData.set(LOOK, t.getInt("look"));
        entityData.set(ARTIST, t.getBoolean("artist"));
        home = t.contains("homeX") ? new Vec3(t.getDouble("homeX"), t.getDouble("homeY"), t.getDouble("homeZ")) : position();
        homeYaw = t.getFloat("homeYaw");
    }
}
