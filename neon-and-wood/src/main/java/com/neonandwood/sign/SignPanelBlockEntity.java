package com.neonandwood.sign;

import com.neonandwood.NeonAndWood;
import com.neonandwood.studio.Design;
import com.neonandwood.studio.SignCode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * Какая это клетка вывески (cx, cy) и где главная (mx, my). Клетки считаются от левого верхнего угла для смотрящего.
 * Дизайн — только в главной клетке. Не тикает и сам ничего не рисует.
 */
public class SignPanelBlockEntity extends BlockEntity {
    /** Для модели: дизайн и клетка. */
    public record Part(Design design, int cx, int cy) {}
    public static final ModelProperty<Part> PART = new ModelProperty<>();

    private int cx, cy, mx, my;
    private Design design;
    private boolean manual, leaving;

    public SignPanelBlockEntity(BlockPos pos, BlockState state) {
        super(NeonAndWood.SIGN_PANEL_BE.get(), pos, state);
    }

    void setup(int cx, int cy, int mx, int my, Design design) {
        this.cx = cx;
        this.cy = cy;
        this.mx = mx;
        this.my = my;
        this.design = cx == mx && cy == my ? design : null;
        setChanged();
    }

    public Direction facing() {
        return getBlockState().getValue(SignPanelBlock.FACING);
    }

    /** Место клетки (x, y) этой вывески. */
    public BlockPos cell(int x, int y) {
        return worldPosition.relative(facing().getCounterClockWise(), x - cx).above(cy - y);
    }

    public BlockPos mainPos() {
        return cell(mx, my);
    }

    /** Главная клетка или null, если её участок мира не загружен. */
    public SignPanelBlockEntity main() {
        if (cx == mx && cy == my) return this;
        if (level == null || !level.isLoaded(mainPos())) return null;
        return level.getBlockEntity(mainPos()) instanceof SignPanelBlockEntity m && m.design != null && m.facing() == facing() ? m : null;
    }

    public Design design() {
        SignPanelBlockEntity m = main();
        return m == null || m.design == null ? SignCode.EMPTY : m.design;
    }

    boolean manual() {
        return manual;
    }

    void setManual(boolean m) {
        if (manual == m) return;
        manual = m;
        setChanged();
    }

    boolean leaving() {
        return leaving;
    }

    void leave() {
        leaving = true;
    }

    // ------------------------------------------------------------------ сохранение и отправка
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putByteArray("cell", new byte[] {(byte) cx, (byte) cy, (byte) mx, (byte) my});
        if (design != null) tag.putByteArray("design", SignCode.encode(design));
        if (manual) tag.putBoolean("manual", true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        byte[] c = tag.getByteArray("cell");
        if (c.length == 4) {
            cx = c[0];
            cy = c[1];
            mx = c[2];
            my = c[3];
        }
        design = tag.contains("design") ? SignCode.decodeOrEmpty(tag.getByteArray("design")) : null;
        manual = tag.getBoolean("manual");
        refresh();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ------------------------------------------------------------------ клиент
    @Override
    public void onLoad() {
        super.onLoad();
        refresh();
    }

    /** На клиенте: перерисовать себя, а если пришла главная клетка — все клетки вывески (они ждали дизайн). */
    private void refresh() {
        if (level == null || !level.isClientSide) return;
        redraw();
        if (design == null) return;
        for (int y = 0; y < design.h(); y++) for (int x = 0; x < design.w(); x++) {
            BlockPos p = cell(x, y);
            if ((x != cx || y != cy) && level.isLoaded(p) && level.getBlockEntity(p) instanceof SignPanelBlockEntity o && o.mainPos().equals(worldPosition)) o.redraw();
        }
    }

    private void redraw() {
        requestModelDataUpdate();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
    }

    @Override
    public ModelData getModelData() {
        SignPanelBlockEntity m = main();
        return m == null || m.design == null ? ModelData.EMPTY : ModelData.of(PART, new Part(m.design, cx, cy));
    }
}
