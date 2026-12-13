package com.retrotech.client;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.delivery.Order;
import com.retrotech.net.ModNetwork.OrderView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Заказы игрока на клиенте (присылает сервер). Обратный отсчёт считается локально между пакетами. */
public final class ClientOrders {
    private static List<OrderView> orders = List.of();
    private static long receivedAt = System.nanoTime();

    public static void update(List<OrderView> fresh) {
        List<OrderView> old = orders;
        orders = List.copyOf(fresh);
        receivedAt = System.nanoTime();
        if (!(Minecraft.getInstance().screen instanceof OsScreen os)) return;
        for (OrderView v : fresh) {
            OrderView was = find(old, v.id());
            if (was == null || was.status() == v.status()) continue;
            String cat = OsDraw.tr("courier.retrotech.name." + v.name());
            String key = switch (v.status()) {
                case Order.EN_ROUTE -> "os.retrotech.order.n.route";
                case Order.ARRIVED -> "os.retrotech.order.n.here";
                case Order.DELIVERED -> "os.retrotech.order.n.done";
                case Order.LEFT -> "os.retrotech.order.n.left";
                default -> null;
            };
            if (key != null) os.notifyShop(v.shop(), OsDraw.tr(key + ".t", cat), OsDraw.tr(key, cat));
        }
    }

    private static OrderView find(List<OrderView> list, int id) {
        for (OrderView v : list) if (v.id() == id) return v;
        return null;
    }

    public static List<OrderView> forShop(int shop) {
        List<OrderView> out = new ArrayList<>();
        for (int i = orders.size() - 1; i >= 0; i--) if (orders.get(i).shop() == shop) out.add(orders.get(i));
        return out;
    }

    public static int active(int shop) {
        int n = 0;
        for (OrderView v : orders) if (v.shop() == shop && v.status() < Order.DELIVERED) n++;
        return n;
    }

    /** Сколько секунд осталось сборке с учётом времени, прошедшего с последнего пакета. */
    public static float secondsLeft(OrderView v) {
        if (v.status() != Order.PREPARING) return 0;
        return Math.max(0, v.secondsLeft() - (System.nanoTime() - receivedAt) / 1e9F);
    }

    private ClientOrders() {}
}
