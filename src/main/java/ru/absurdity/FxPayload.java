package ru.absurdity;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Сервер просит клиента исказить картинку. */
public record FxPayload(String effect, int ticks) implements CustomPayload {
    public static final CustomPayload.Id<FxPayload> ID =
            new CustomPayload.Id<>(Identifier.of("dynamic_absurdity", "fx"));
    public static final PacketCodec<RegistryByteBuf, FxPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.STRING, FxPayload::effect,
            PacketCodecs.VAR_INT, FxPayload::ticks,
            FxPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
