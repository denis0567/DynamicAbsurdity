package ru.absurdity;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Содержимое экрана телефона. open=true — открыть, иначе только обновить. */
public record PhonePayload(String json, boolean open) implements CustomPayload {
    public static final CustomPayload.Id<PhonePayload> ID =
            new CustomPayload.Id<>(Identifier.of("dynamic_absurdity", "phone"));
    public static final PacketCodec<RegistryByteBuf, PhonePayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, PhonePayload::json,
            PacketCodecs.BOOLEAN, PhonePayload::open,
            PhonePayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
