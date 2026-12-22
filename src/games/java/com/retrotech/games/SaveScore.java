package com.retrotech.games;

import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.net.ModNetwork;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Игра окончена: записать результат на диск, который лежит в дисководе этого компьютера. */
public record SaveScore(BlockPos pos, int coins, int shift) implements CustomPacketPayload {
    public static final Type<SaveScore> TYPE = new Type<>(RetroGames.id("save_score"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScore> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SaveScore::pos, ByteBufCodecs.VAR_INT, SaveScore::coins, ByteBufCodecs.VAR_INT, SaveScore::shift, SaveScore::new);
    /** Когда игрок последний раз записывал результат: чаще раза в пару секунд забеги не кончаются. */
    private static final Map<net.minecraft.server.MinecraftServer, Map<UUID, Long>> LAST = new WeakHashMap<>();

    static void register(PayloadRegistrar r) {
        r.playToServer(TYPE, CODEC, (p, ctx) -> ctx.enqueueWork(() -> p.save(ctx)));
    }

    /** Больше этого за столько уровней не набрать (заведомо с запасом): явную подделку на диск не пишем. */
    static int limit(String game, int level) {
        if (game.equals(RetroGames.PINBALL)) return 999_999_999;               // в пинболе потолка нет: один шарик может прыгать часами
        return level * switch (game) {
            case RetroGames.LIDS -> 9 * 30 + 2 * 30 + 60 + 25 + 40 * 5;          // девять пар, золото, время, память, воришка
            case RetroGames.COURIER -> 250;                                     // уровень здесь — метры; турбо с рыбками и x10
            case RetroGames.BOMBERS -> 1600;                                    // уровень — раунды: победа, подорванные, рыбки и краска
            case RetroGames.RACE -> 4000;                                       // уровень — место на финише: очки кубка и рыбки
            case RetroGames.GRANNY -> 5 * 15 + 5 * 10 + 20;                      // слои, запас попыток, серия
            case RetroGames.TOWER -> 6000;                                      // уровень — метры; упавшие котики счёт не отнимают
            default -> 10 * 60 + 60 + 25;
        };
    }

    private void save(IPayloadContext ctx) {
        if (coins <= 0 || shift <= 0 || shift > 200_000 || ModNetwork.nearComputer(ctx, pos) == null) return;
        if (!(ctx.player().level().getBlockEntity(pos) instanceof ComputerBlockEntity be)) return;
        ItemStack disc = be.disc();
        if (!(disc.getItem() instanceof DiscItem item) || coins > limit(item.program(disc), shift)) return;
        Map<UUID, Long> last = LAST.computeIfAbsent(ctx.player().getServer(), s -> new java.util.HashMap<>());
        long now = ctx.player().level().getGameTime();
        Long was = last.put(ctx.player().getUUID(), now);
        if (was != null && now >= was && now - was < 40) return;
        Scores before = Scores.of(disc), after = before.with(new Scores.Entry(ctx.player().getGameProfile().getName(), coins, shift));
        if (after.equals(before)) return;
        ItemStack copy = disc.copy();
        copy.set(RetroGames.SCORES.get(), after);
        be.setDisc(copy);
    }

    @Override
    public Type<SaveScore> type() {
        return TYPE;
    }
}
