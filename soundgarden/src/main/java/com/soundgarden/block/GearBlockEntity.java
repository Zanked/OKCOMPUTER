package com.soundgarden.block;

import com.soundgarden.Soundgarden;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Цвет прожектора, картинка панели или программа пульта; всё остальное у сценической техники — дело клиента. */
public class GearBlockEntity extends BlockEntity {
    /** Цвет луча: 0 — сам под песню, дальше краски мода. */
    public static final String[] COLORS = {"auto", "white", "cherry", "honey", "mint", "sky", "sakura", "plum"};
    /** Что показывает светодиодная стена. */
    public static final String[] PICTURES = {"auto", "bars", "wave", "tiles", "rain", "notes", "rays"};
    /** Световые программы пульта. */
    public static final String[] SHOWS = {"auto", "stars", "fan", "wave", "cross", "hall", "beat", "rainbow", "dusk", "dark"};
    private static final int WALL_LIMIT = 400;
    /** Нажали рукой: сработать сейчас (только у клиента). */
    public boolean fire;
    /** Ставит клиентская часть. */
    public static Consumer<GearBlockEntity> CLIENT_TICK = e -> {};
    private int color;
    /** Память клиента об этом приборе: куда повёрнут, чем занят. */
    public Object show;

    public GearBlockEntity(BlockPos p, BlockState s) { super(Soundgarden.GEAR_BE.get(), p, s); }

    public int color() { return color; }
    public int kind() { return getBlockState().getBlock() instanceof GearBlock g ? g.kind : -1; }
    /** Сколько у прибора вариантов; 0 — выбирать нечего. */
    public int options() {
        return switch (kind()) {
            case GearBlock.SPOT, GearBlock.LASER -> COLORS.length;
            case GearBlock.LED -> PICTURES.length;
            case GearBlock.CONSOLE -> SHOWS.length;
            default -> 0;
        };
    }

    public Component describe() {
        return switch (kind()) {
            case GearBlock.LED -> Component.translatable("gear.soundgarden.picture", Component.translatable("picture.soundgarden." + PICTURES[color]));
            case GearBlock.CONSOLE -> Component.translatable("gear.soundgarden.show", Component.translatable("show.soundgarden." + SHOWS[color]), color + 1, SHOWS.length);
            default -> Component.translatable("gear.soundgarden.color", Component.translatable("color.soundgarden." + COLORS[color]));
        };
    }

    void turn(int dir) {
        set(Math.floorMod(color + dir, options()));
        if (kind() != GearBlock.LED) return;
        // картинка одна на всю стену
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(java.util.List.of(worldPosition));
        java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>(seen);
        while (!next.isEmpty() && seen.size() < WALL_LIMIT) {
            BlockPos p = next.poll();
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos q = p.relative(d);
                if (!seen.contains(q) && level.isLoaded(q) && level.getBlockEntity(q) instanceof GearBlockEntity g && g.kind() == GearBlock.LED && g.getBlockState().getValue(GearBlock.FACING) == getBlockState().getValue(GearBlock.FACING)) {
                    seen.add(q);
                    next.add(q);
                    g.set(color);
                }
            }
        }
    }

    private void set(int to) {
        if (color == to) return;
        color = to;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putByte("color", (byte) color);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        color = Math.floorMod(t.getByte("color"), Math.max(1, options()));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
