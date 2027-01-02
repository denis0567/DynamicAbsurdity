package ru.absurdity;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;

/** Свой бизнес: доход копится в кассе, а проблемы приходят сами. */
public final class Business {
    public static final String[] NAMES = {"Куриная ферма", "Лавка «Всё по две»", "Подпольная мастерская"};
    public static final int[] PRICES = {120, 300, 600};
    private static final int[] INCOME = {8, 18, 35};
    private static final int PERIOD = 6000; // 5 минут
    private static final int MAX_LEVEL = 3;

    private Business() {}

    private static Memory memory(ServerPlayerEntity player) {
        return Memory.of(Util.world(player).getServer());
    }

    public static int upgradePrice(int type, int level) {
        return PRICES[type] / 2 * level;
    }

    public static int repairPrice(int type) {
        return PRICES[type] / 8;
    }

    private static boolean pay(Memory.Player data, ServerPlayerEntity player, int price) {
        if (data.account < price) {
            Util.say(player, "На счёте не хватает " + (price - data.account) + " монет.", Formatting.GRAY);
            return false;
        }
        data.account -= price;
        return true;
    }

    /** action: buy0..buy2, collect, upgrade, repair, sell. Всё оплачивается со счёта. */
    public static boolean act(ServerPlayerEntity player, String action) {
        if (!Phone.check(player)) return false;
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        boolean done = false;
        if (action.startsWith("buy")) {
            int type = action.charAt(action.length() - 1) - '0';
            if (data.bizType < 0 && type >= 0 && type < NAMES.length && pay(data, player, PRICES[type])) {
                data.bizType = type;
                data.bizLevel = 1;
                data.bizTill = 0;
                data.bizBroken = false;
                Phone.sms(player, "Налоговая", "поздравляем с открытием. мы уже смотрим");
                done = true;
            }
        } else if (data.bizType >= 0) {
            switch (action) {
                case "collect" -> {
                    done = data.bizTill > 0;
                    data.account += data.bizTill;
                    data.bizTill = 0;
                }
                case "upgrade" -> {
                    if (data.bizLevel < MAX_LEVEL && pay(data, player, upgradePrice(data.bizType, data.bizLevel))) {
                        data.bizLevel++;
                        done = true;
                    }
                }
                case "repair" -> {
                    if (data.bizBroken && pay(data, player, repairPrice(data.bizType))) {
                        data.bizBroken = false;
                        done = true;
                    }
                }
                case "sell" -> {
                    data.account += PRICES[data.bizType] / 2 + data.bizTill;
                    data.bizType = -1;
                    data.bizTill = 0;
                    done = true;
                }
                default -> { }
            }
        }
        if (done) memory.markDirty();
        Phone.send(player, false);
        return done;
    }

    /** Один расчётный период. */
    public static boolean payout(ServerPlayerEntity player) {
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (data.bizType < 0 || data.bizBroken) return false;
        int income = INCOME[data.bizType] * data.bizLevel;
        // Касса не бесконечная: без сбора доход пропадает
        data.bizTill = Math.min(data.bizTill + income, INCOME[data.bizType] * data.bizLevel * 10);
        int roll = Util.RANDOM.nextInt(100);
        if (roll < 8) {
            data.bizBroken = true;
            Phone.sms(player, "Работник", Util.pick("всё сломалось. я ничего не трогал",
                    "куры объявили забастовку", "станок ушёл. в прямом смысле"));
        } else if (roll < 14) {
            int fine = Math.min(data.bizTill, income * 2);
            data.bizTill -= fine;
            Phone.sms(player, "Проверка", "нарушение: слишком весело. штраф " + fine);
        } else if (roll < 20) {
            data.bizTill += income;
            Phone.sms(player, "Работник", "приходил странный клиент. заплатил вдвое и ушёл сквозь стену");
        }
        memory.markDirty();
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTicks() % PERIOD != 0 || !Config.enabled("business")) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!player.isSpectator()) payout(player);
        }
    }
}
