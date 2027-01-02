package com.retrotech.client.cars;

import static com.retrotech.client.os.OsDraw.tr;

import com.mojang.logging.LogUtils;
import com.retrotech.cars.CarNet;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.phone.Phone;
import com.retrotech.client.phone.PhoneScreen;
import com.retrotech.money.Dollars;
import com.retrotech.shop.Catalog;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Автосалон на стороне игрока: список машин, их вид и выбор места берём у мода «Гараж», заказ отправляем своему серверу. */
public final class CarLink {
    /** Значок приложения и символ для стеклянного вида. */
    public static final Sprite ICON = new Sprite(0, 0, 28, 28, OsDraw.tex("cars"), 64), GLYPH = new Sprite(32, 0, 28, 28, OsDraw.tex("cars"), 64);
    /** Фирменный цвет. */
    public static final int COLOR = 0xFF2AA198;

    public record Car(String id, int cents, int emeralds, int seats, int kmh, int trunk, boolean bike, boolean rough, int paint, int[] paints, int[] bodies) {
        public int price() {
            return Dollars.on() ? cents : emeralds;
        }

        public String name() {
            return text(NAME, id);
        }

        public String about() {
            return text(ABOUT, id);
        }

        /** Номер этой краски в списке; нет такой (старая машина) — первая. */
        public int index(int color) {
            for (int i = 0; i < paints.length; i++) if (paints[i] == color) return i;
            return 0;
        }
    }

    /** Машина рядом с игроком. */
    public record Near(UUID uuid, String id, int paint, int far) {}

    private static final int NAME = 0, ABOUT = 1;
    private static Boolean on;
    private static Method catalog, name, about, color, icon, draw, near, place;
    private static List<Car> cars = List.of();
    private static int paintCents, paintEmeralds;
    private static String[] order;
    private static int orderPaint;
    private static long orderAt, nearAt;
    private static List<Near> around = List.of();
    /** Ответ сервера и когда он пришёл — для надписи в приложении. */
    private static String code = "";
    private static long codeAt;

    public static boolean on() {
        if (on == null) on = CarNet.on() && link();
        return on;
    }

    private static boolean link() {
        try {
            Class<?> c = com.retrotech.Neighbours.type(com.retrotech.Neighbours.GARAGE, "client.ShowroomView");
            catalog = c.getMethod("catalog");
            name = c.getMethod("name", String.class);
            about = c.getMethod("about", String.class);
            color = c.getMethod("color", String.class, int.class);
            icon = c.getMethod("icon", String.class, int.class);
            draw = c.getMethod("draw", GuiGraphics.class, String.class, int.class, float.class, float.class, float.class, float.class, float.class, float.class);
            near = c.getMethod("near");
            place = c.getMethod("place", String.class, int.class, Consumer.class, Runnable.class);
            CompoundTag t = (CompoundTag) catalog.invoke(null);
            List<Car> l = new ArrayList<>();
            for (Tag e : t.getList("cars", Tag.TAG_COMPOUND)) {
                CompoundTag k = (CompoundTag) e;
                l.add(new Car(k.getString("id"), k.getInt("cents"), k.getInt("emeralds"), k.getInt("seats"), k.getInt("kmh"), k.getInt("trunk"), k.getBoolean("bike"), k.getBoolean("rough"),
                        k.getInt("paint"), k.getIntArray("paints"), k.getIntArray("bodies")));
            }
            cars = List.copyOf(l);
            paintCents = t.getInt("cents");
            paintEmeralds = t.getInt("emeralds");
            return !cars.isEmpty();
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("OK COMPUTER: no showroom in this version of the garage mod", e);
            return false;
        }
    }

    private static Object call(Method m, Object... args) {
        try {
            return m.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            LogUtils.getLogger().warn("OK COMPUTER: garage link", e);
            return null;
        }
    }

    private static String text(int what, String id) {
        return call(what == NAME ? name : about, id) instanceof String s ? s : id;
    }

    // ------------------------------------------------------------------ что показать
    public static List<Car> cars() {
        return on() ? cars : List.of();
    }

    public static Car car(String id) {
        for (Car c : cars()) if (c.id.equals(id)) return c;
        return null;
    }

    public static String colorName(String id, int paint) {
        return call(color, id, paint) instanceof String s ? s : "";
    }

    public static ItemStack icon(String id, int paint) {
        return call(icon, id, paint) instanceof ItemStack s ? s : ItemStack.EMPTY;
    }

    /** Машина в 3D: середина в (x, y), места w на h. */
    public static void draw(GuiGraphics g, String id, int paint, float x, float y, float w, float h, float yaw, float tilt) {
        OsDraw.sync(g);
        call(draw, g, id, paint, x, y, w, h, yaw, tilt);
        OsDraw.blend();
    }

    /** Машины рядом; список обновляется дважды в секунду. */
    public static List<Near> near() {
        long now = System.nanoTime();
        if (now - nearAt < 500_000_000L) return around;
        nearAt = now;
        List<Near> l = new ArrayList<>();
        if (on() && call(near) instanceof ListTag t) for (Tag e : t) {
            CompoundTag k = (CompoundTag) e;
            if (car(k.getString("id")) != null) l.add(new Near(k.getUUID("uuid"), k.getString("id"), k.getInt("paint"), k.getInt("far")));
        }
        return around = l;
    }

    // ------------------------------------------------------------------ деньги
    public static int paintPrice() {
        return Dollars.on() ? paintCents : paintEmeralds;
    }

    public static int currency() {
        return Dollars.on() ? Catalog.DOLLARS : Catalog.EMERALD;
    }

    public static boolean free() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isCreative();
    }

    public static long have() {
        var p = Minecraft.getInstance().player;
        return ClientApps.bank().balance() + (Dollars.on() || p == null ? 0 : p.getInventory().countItem(Items.EMERALD));
    }

    public static boolean enough(int price) {
        return free() || have() >= price;
    }

    // ------------------------------------------------------------------ заказ
    /** Купить: телефон или компьютер закрывается, и игрок показывает, куда приехать. Деньги — только когда место выбрано. */
    public static void order(Car c, int paint) {
        order = new String[] {c.id};
        orderPaint = paint;
        orderAt = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PhoneScreen) Phone.close();
        else if (mc.screen != null) mc.screen.onClose();
    }

    public static void repaint(UUID car, int paint) {
        PacketDistributor.sendToServer(new CarNet.Paint(car, paint));
    }

    public static void tick() {
        if (order == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || System.nanoTime() - orderAt > 6_000_000_000L) {
            order = null;
            return;
        }
        if (mc.screen != null) return;
        String id = order[0];
        int paint = orderPaint;
        order = null;
        call(place, id, paint, (Consumer<double[]>) q -> PacketDistributor.sendToServer(new CarNet.Order(id, paint, q[0], q[1], q[2], (float) q[3])), (Runnable) () -> say(tr("os.retrotech.cars.cancelled")));
    }

    /** Ответ сервера. */
    public static void result(String s) {
        code = s;
        codeAt = System.nanoTime();
        if (Minecraft.getInstance().screen == null) say(message());
    }

    private static String message() {
        return tr("os.retrotech.cars.r." + switch (code) {
            case "coming", "painted", "poor", "far", "same", "ground", "water", "car" -> code;
            default -> "room";
        });
    }

    /** Свежий ответ для надписи в приложении (один раз) или null. */
    public static String news() {
        if (codeAt == 0 || System.nanoTime() - codeAt > 1_500_000_000L) return null;
        codeAt = 0;
        return message();
    }

    private static void say(String s) {
        Minecraft.getInstance().gui.setOverlayMessage(Component.literal(s), false);
    }

    private CarLink() {}
}
