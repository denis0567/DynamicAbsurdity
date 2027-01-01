package ru.absurdity;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

public final class Fx {
    public static final List<String> NAMES = List.of("waves", "rainbow", "double", "gray");

    private Fx() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(FxPayload.ID, FxPayload.CODEC);
    }

    public static boolean send(ServerPlayerEntity player, String effect, int seconds) {
        if (!ServerPlayNetworking.canSend(player, FxPayload.ID)) return false;
        ServerPlayNetworking.send(player, new FxPayload(effect, seconds * 20));
        return true;
    }

    public static String random() {
        return NAMES.get(Util.RANDOM.nextInt(NAMES.size()));
    }
}
