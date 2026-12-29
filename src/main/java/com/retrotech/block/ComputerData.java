package com.retrotech.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Что компьютер помнит о себе, пока его несут в руках: номер, обои и кто на нём входил. */
public record ComputerData(int number, int wallpaper, List<User> users) {
    public record User(UUID id, String name) {
        static final Codec<User> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(User::id), Codec.STRING.fieldOf("name").forGetter(User::name)).apply(i, User::new));
        static final StreamCodec<RegistryFriendlyByteBuf, User> STREAM = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, User::id, ByteBufCodecs.STRING_UTF8, User::name, User::new);
    }

    public ComputerData {
        users = List.copyOf(users);
    }

    public static final Codec<ComputerData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("number").forGetter(ComputerData::number), Codec.INT.optionalFieldOf("wallpaper", 0).forGetter(ComputerData::wallpaper),
            User.CODEC.listOf().optionalFieldOf("users", List.of()).forGetter(ComputerData::users)).apply(i, ComputerData::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ComputerData> STREAM = StreamCodec.composite(
            ByteBufCodecs.INT, ComputerData::number, ByteBufCodecs.VAR_INT, ComputerData::wallpaper,
            User.STREAM.apply(ByteBufCodecs.list()), ComputerData::users, ComputerData::new);
}
