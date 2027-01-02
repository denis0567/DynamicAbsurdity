package ru.absurdity;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Розыск за убийство жителей и торговцев. */
public final class Wanted {
    private static final Map<UUID, Integer> NEXT = new HashMap<>();

    private Wanted() {}

    public static void crime(ServerPlayerEntity player) {
        Memory memory = Memory.of(Util.world(player).getServer());
        Memory.Player data = memory.player(player.getUuid());
        data.wanted = Math.min(3, data.wanted + 1);
        data.reputation -= 2;
        memory.markDirty();
        Util.say(player, "Кто-то всё видел. Розыск: " + "★".repeat(data.wanted), Formatting.RED);
    }

    public static boolean bribe(ServerPlayerEntity player) {
        Memory memory = Memory.of(Util.world(player).getServer());
        Memory.Player data = memory.player(player.getUuid());
        int price = data.wanted * 20;
        if (data.wanted == 0 || Money.count(player) < price) {
            Util.say(player, data.wanted == 0 ? "Тебя никто не ищет." : "Нужно " + price + " монет.", Formatting.GRAY);
            return false;
        }
        Money.take(player, price);
        data.wanted = 0;
        memory.markDirty();
        if (Phone.has(player)) Phone.send(player, false);
        Util.say(player, "Деньги приняты. Свидетели всё забыли.", Formatting.GREEN);
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (Memory.of(server).player(player.getUuid()).wanted <= 0) {
                NEXT.remove(player.getUuid());
                continue;
            }
            int at = NEXT.computeIfAbsent(player.getUuid(), id -> server.getTicks() + 20 * (120 + Util.RANDOM.nextInt(180)));
            if (server.getTicks() >= at && !Engine.busy(player) && !player.isSpectator() && !player.isCreative()
                    && Config.enabled("hunters") && Engine.trigger(player, "hunters")) {
                NEXT.remove(player.getUuid());
            }
        }
    }

    public static void clear() {
        NEXT.clear();
    }
}
