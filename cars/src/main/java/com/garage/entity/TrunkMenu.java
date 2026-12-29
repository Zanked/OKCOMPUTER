package com.garage.entity;

import com.garage.Garage;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;

/** Багажник — три ряда по девять, как обычный сундук; корзинка велосипеда — один ряд. */
public final class TrunkMenu extends ChestMenu {
    private TrunkMenu(MenuType<?> type, int id, Inventory inv, Container c, int rows) { super(type, id, inv, c, rows); }
    public TrunkMenu(int id, Inventory inv) { this(id, inv, new SimpleContainer(27)); }
    public TrunkMenu(int id, Inventory inv, Container c) { this(Garage.TRUNK.get(), id, inv, c, 3); }
    public static TrunkMenu basket(int id, Inventory inv) { return basket(id, inv, new SimpleContainer(9)); }
    public static TrunkMenu basket(int id, Inventory inv, Container c) { return new TrunkMenu(Garage.BASKET.get(), id, inv, c, 1); }
}
