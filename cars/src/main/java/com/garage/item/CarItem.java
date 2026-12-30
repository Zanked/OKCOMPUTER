package com.garage.item;

import com.garage.Garage;
import com.garage.Kind;
import com.garage.entity.CarEntity;
import com.garage.entity.CarSolid;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Машина в руке: ставится на землю носом туда же, куда смотрит игрок. */
public final class CarItem extends Item {
    public final Kind kind;

    public CarItem(Properties p, Kind kind) {
        super(p);
        this.kind = kind;
    }

    public static ItemStack of(Kind kind, int paint) {
        ItemStack s = new ItemStack(Garage.CAR_ITEMS.get(kind).get());
        if (paint != kind.paint) s.set(Garage.PAINT.get(), paint);
        return s;
    }

    /** Та же машина с тем, что осталось в баке. */
    public static ItemStack of(Kind kind, int paint, float tank) {
        ItemStack s = of(kind, paint);
        if (kind.tank() > 0 && tank < 0.995F) s.set(Garage.FUEL.get(), Mth.clamp(tank, 0, 1));
        return s;
    }

    public static int paint(ItemStack s) {
        Kind k = s.getItem() instanceof CarItem c ? c.kind : Kind.SHMEL;
        return Paint.clamp(k, s.getOrDefault(Garage.PAINT.get(), k.paint));
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Level level = c.getLevel();
        Player p = c.getPlayer();
        Vec3 at = c.getClickedFace() == net.minecraft.core.Direction.UP ? c.getClickLocation() : Vec3.atBottomCenterOf(c.getClickedPos().relative(c.getClickedFace()));
        float yaw = p == null ? 0 : p.getYRot();
        CarEntity car = new CarEntity(kind.type(), level);
        car.place(at.x, at.y + 0.02, at.z, yaw);
        car.paint(paint(c.getItemInHand()));
        car.litres(kind.tank() * c.getItemInHand().getOrDefault(Garage.FUEL.get(), 1F));
        if (CarSolid.blocked(car, at.x, at.y + 0.02, at.z, yaw) || CarSolid.touches(car) != null) {
            if (p != null && level.isClientSide) p.displayClientMessage(Component.translatable(kind.bike == null ? "msg.garage.no_room" : "msg.garage.no_room_bike"), true);
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            level.addFreshEntity(car);
            level.gameEvent(p, GameEvent.ENTITY_PLACE, at);
            level.playSound(null, at.x, at.y, at.z, kind.bike == null ? Garage.DOOR_CLOSE.get() : net.minecraft.sounds.SoundEvents.CHAIN_PLACE, net.minecraft.sounds.SoundSource.NEUTRAL, 0.8F, 1F);
            c.getItemInHand().consume(1, p);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable((kind == Kind.SHMEL ? "color.garage." : "color.garage.plain.") + Paint.name(paint(stack))).withColor(0xFF000000 | mixed(Paint.body(kind, paint(stack)))));
        for (int i = 1; i <= (kind == Kind.MOTO ? 2 : 3); i++) out.add(Component.translatable("item.garage." + (kind.bike == null && (kind.rear == null || i < 3) ? "shmel" : kind.id) + ".tip" + i).withStyle(ChatFormatting.GRAY));
    }

    /** Тёмная краска в подсказке не читается: чуть осветляем. */
    private static int mixed(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return Math.max(r, Math.max(g, b)) > 130 ? c : (r + 255) / 2 << 16 | (g + 255) / 2 << 8 | (b + 255) / 2;
    }
}
