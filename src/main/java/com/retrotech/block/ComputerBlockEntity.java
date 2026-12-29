package com.retrotech.block;

import com.retrotech.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Хранит выбранные обои (их видят все игроки на мониторе в мире), диск в дисководе, свой номер (по нему у каждого игрока
 * своя раскладка стола на этом компьютере) и тех, кто уже входил. Обои, номер и список остаются в предмете, если компьютер сломать.
 */
public class ComputerBlockEntity extends BlockEntity {
    public static final int WALLPAPERS = 12;
    private int wallpaper;
    private ItemStack disc = ItemStack.EMPTY;
    public static final int USERS = 8;
    private int number;
    private java.util.List<ComputerData.User> users = java.util.List.of();
    /** Клиент: когда в щели появился диск (System.nanoTime) — для анимации. */
    public long discAt;

    public ComputerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.COMPUTER.get(), pos, state);
    }

    public int wallpaper() {
        return wallpaper;
    }

    public void setWallpaper(int index) {
        int v = Math.floorMod(index, WALLPAPERS);
        if (v == wallpaper) return;
        wallpaper = v;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Клиентская копия меняется сразу, чтобы выбор обоев не ждал ответа сервера. */
    public void setWallpaperClient(int index) {
        wallpaper = Math.floorMod(index, WALLPAPERS);
    }

    /** Номер компьютера; 0 — за ним ещё никто не сидел. */
    public int number() {
        return number;
    }

    /** Кто входил на этом компьютере: первый — хозяин. */
    public java.util.List<ComputerData.User> users() {
        return users;
    }

    public boolean knows(java.util.UUID id) {
        for (ComputerData.User u : users) if (u.id().equals(id)) return true;
        return false;
    }

    /** Игрок вошёл в свой аккаунт (in) или вышел из него (сервер). */
    public void login(com.mojang.authlib.GameProfile who, boolean in) {
        java.util.List<ComputerData.User> l = new java.util.ArrayList<>(users);
        ComputerData.User me = new ComputerData.User(who.getId(), who.getName());
        int at = -1;
        for (int i = 0; i < l.size(); i++) if (l.get(i).id().equals(me.id())) at = i;
        if (in && at >= 0) l.set(at, me);
        else if (in) {
            if (l.size() >= USERS) l.remove(1);                          // хозяин остаётся, забываем самого давнего гостя
            l.add(me);
        } else if (at >= 0) l.remove(at);
        boolean fresh = number == 0;
        if (fresh) do number = java.util.concurrent.ThreadLocalRandom.current().nextInt(); while (number == 0);
        if (!fresh && l.equals(users)) return;
        users = java.util.List.copyOf(l);
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Диск в дисководе (пустой стек — нет). Менять — только через {@link #setDisc}. */
    public ItemStack disc() {
        return disc;
    }

    public void setDisc(ItemStack stack) {
        disc = stack.isEmpty() ? ItemStack.EMPTY : stack;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Wallpaper", wallpaper);
        if (!disc.isEmpty()) tag.put("Disc", disc.save(registries));
        if (number != 0) tag.putInt("Number", number);
        if (!users.isEmpty()) {
            net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
            for (ComputerData.User u : users) {
                CompoundTag t = new CompoundTag();
                t.putUUID("Id", u.id());
                t.putString("Name", u.name());
                l.add(t);
            }
            tag.put("Users", l);
        }
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder b) {
        super.collectImplicitComponents(b);
        if (number != 0 || wallpaper != 0) b.set(com.retrotech.registry.ModComponents.COMPUTER.get(), new ComputerData(number, wallpaper, users));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput in) {
        super.applyImplicitComponents(in);
        ComputerData d = in.get(com.retrotech.registry.ModComponents.COMPUTER.get());
        if (d == null) return;
        number = d.number();
        wallpaper = Math.floorMod(d.wallpaper(), WALLPAPERS);
        users = d.users().size() > USERS ? java.util.List.copyOf(d.users().subList(0, USERS)) : d.users();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wallpaper = Math.floorMod(tag.getInt("Wallpaper"), WALLPAPERS);
        boolean had = !disc.isEmpty();
        disc = tag.contains("Disc") ? ItemStack.parseOptional(registries, tag.getCompound("Disc")) : ItemStack.EMPTY;
        if (!had && !disc.isEmpty()) discAt = System.nanoTime();
        number = tag.getInt("Number");
        java.util.List<ComputerData.User> l = new java.util.ArrayList<>();
        net.minecraft.nbt.ListTag t = tag.getList("Users", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < t.size() && i < USERS; i++) if (t.getCompound(i).hasUUID("Id")) l.add(new ComputerData.User(t.getCompound(i).getUUID("Id"), t.getCompound(i).getString("Name")));
        users = java.util.List.copyOf(l);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
