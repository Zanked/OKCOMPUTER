package com.mycloset.block;

import com.mycloset.MyCloset;
import com.mycloset.client.ClientHooks;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Shops;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * Что висит. Рядом с прилавком пустые места сами заняты товаром, дома висит только своё.
 * Издалека вещи запечены в блок и ничего не стоят; оживает вешалка, только когда игрок подошёл.
 */
public final class RackBlockEntity extends BlockEntity {
    public static final int HANGERS = 6, SLOTS = 9;
    /** Вещи для запечённой модели; пусто — вешалка живая и рисуется каждый кадр. */
    public static final ModelProperty<int[]> VIEW = new ModelProperty<>();

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    /** Докуда долистали товар колёсиком. */
    private int page;
    // ---- только на клиенте
    /** Наряды едут по штанге после прокрутки: ±1 → 0. */
    public float slide;
    public boolean awake;
    /** Сколько тактов ещё рисовать живьём, пока блок запекается заново. */
    public int linger;
    public final float[] out = new float[SLOTS], swing = new float[SLOTS];
    public long drawn;
    private int[] baked = new int[0];
    private boolean fresh = true;

    public RackBlockEntity(BlockPos pos, BlockState s) { super(MyCloset.RACK_BE.get(), pos, s); }

    public ItemStack own(int slot) { return items.get(slot); }

    public void put(int slot, ItemStack s) {
        items.set(slot, s);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    void drop() { if (level != null) Containers.dropContents(level, worldPosition, items); }

    public boolean shop() { return level != null && Shops.near(level, worldPosition) != null; }

    /** Номер вещи на этом месте или -1. */
    public int view(int slot) {
        int i = Cloth.index(items.get(slot));
        if (i >= 0 || !shop()) return i;
        int here = Math.floorDiv(worldPosition.getX(), 2) + worldPosition.getZ() * 3, from = Math.floorMod(here + page * 2, Cloth.SETS.length);
        if (slot == 4 || slot == 5) return Cloth.bag(here + page + (slot - 4) * 5).index();     // два наряда и два рюкзака
        return slot < HANGERS ? new Cloth((from + slot / 2) % Cloth.SETS.length, slot % 2 == 0 ? Cloth.TOP : Cloth.BOTTOM).index() : new Cloth((from + slot - HANGERS) % Cloth.SETS.length, Cloth.HEAD).index();
    }

    public void scroll(int by) {
        page = Math.floorMod(page + by, Cloth.SETS.length * Cloth.BAGS.length);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private int[] all() {
        int[] v = new int[SLOTS];
        for (int i = 0; i < SLOTS; i++) v[i] = view(i);
        return v;
    }

    public void clientTick() {
        double d = ClientHooks.eye().distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5);
        if (linger > 0) linger--;
        boolean was = awake;
        if (awake ? d > 8 * 8 : d < 6 * 6) awake = !awake;
        if (fresh) {                                                         // блок мог запечься раньше, чем появились данные о вещах
            fresh = false;
            rebake();
        }
        if (was != awake) {
            if (!awake) {
                linger = 8;
                Arrays.fill(out, 0);
                Arrays.fill(swing, 0);
            }
            rebake();
        } else if (!awake && level.getGameTime() % 20 == (worldPosition.hashCode() & 15) && !Arrays.equals(baked, all())) rebake();   // рядом поставили или убрали прилавок
    }

    private void rebake() {
        baked = all();
        requestModelDataUpdate();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
    }

    @Override public ModelData getModelData() { return ModelData.of(VIEW, awake ? new int[0] : baked.length == 0 ? baked = all() : baked); }

    // ---------------------------------------------------------------- сохранение
    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        int was = page;
        page = t.getInt("Page");
        if (level != null && level.isClientSide && page != was) {
            slide = page > was == Math.abs(page - was) < 9 ? 1 : -1;
            Arrays.fill(swing, 0.7F);
        }
        items.clear();
        ContainerHelper.loadAllItems(t, items, r);
        if (level != null && level.isClientSide) rebake();
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        ContainerHelper.saveAllItems(t, items, r);
        if (page != 0) t.putInt("Page", page);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveCustomOnly(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
