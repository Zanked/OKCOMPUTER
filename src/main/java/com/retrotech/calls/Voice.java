package com.retrotech.calls;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Голос в звонке. Реализация есть, только если стоит Simple Voice Chat (её подключает {@link SvcPlugin}). */
public interface Voice {
    /** Соединить двоих в закрытый голосовой канал; false — у кого-то нет голосового чата. */
    boolean connect(UUID call, ServerPlayer a, ServerPlayer b);

    void disconnect(UUID call, ServerPlayer a, ServerPlayer b);

    /** Текущая реализация (null — голосового чата нет). */
    static Voice get() {
        return Holder.impl;
    }

    final class Holder {
        static volatile Voice impl;

        private Holder() {}
    }
}
