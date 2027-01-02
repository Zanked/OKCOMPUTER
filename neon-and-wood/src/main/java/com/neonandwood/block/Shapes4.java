package com.neonandwood.block;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Хитбокс, заданный для facing=north, — для всех четырёх сторон (поворот как y в blockstate). */
public final class Shapes4 {
    public static Map<Direction, VoxelShape> of(VoxelShape north) {
        Map<Direction, VoxelShape> m = new EnumMap<>(Direction.class);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int times = Math.floorMod(d.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);
            VoxelShape[] buf = {north, Shapes.empty()};
            for (int i = 0; i < times; i++) {
                buf[0].forAllBoxes((x1, y1, z1, x2, y2, z2) -> buf[1] = Shapes.or(buf[1], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
                buf[0] = buf[1];
                buf[1] = Shapes.empty();
            }
            m.put(d, buf[0]);
        }
        return m;
    }

    private Shapes4() {}
}
