package com.garage.entity;

import com.garage.Garage;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;

/** Багажник: три ряда по девять, как обычный сундук. */
public final class TrunkMenu extends ChestMenu {
    public TrunkMenu(int id, Inventory inv) { this(id, inv, new SimpleContainer(27)); }
    public TrunkMenu(int id, Inventory inv, Container c) { super(Garage.TRUNK.get(), id, inv, c, 3); }
}
