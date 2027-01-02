package ru.absurdity;

import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Займы, поручения и напоминания от Дяди Толика. */
public final class Boss {
    private static final long TERM = 48000; // два игровых дня

    private record Job(Item item, String what, int amount, int pay) {}

    private static final Job[] JOBS = {
            new Job(Items.IRON_INGOT, "железных слитков", 16, 40),
            new Job(Items.WHEAT, "пшеницы", 32, 25),
            new Job(Items.GUNPOWDER, "пороха", 8, 30),
            new Job(Items.LEATHER, "кожи", 10, 35),
    };

    private Boss() {}

    private static Memory memory(ServerPlayerEntity player) {
        return Memory.of(Util.world(player).getServer());
    }

    private static long now(MinecraftServer server) {
        return server.getOverworld().getTime();
    }

    public static void talk(ServerPlayerEntity player) {
        Memory.Player data = memory(player).player(player.getUuid());
        Util.say(player, data.debt > 0
                ? "Дядя Толик: «За тобой " + data.debt + ". Я не тороплю. Пока»."
                : "Дядя Толик: «Деньги нужны? Или работа?»", Formatting.GOLD);
        if (data.debt > 0) button(player, "Вернуть долг", "/absurd repay");
        else {
            button(player, "Занять 50 (вернуть 60)", "/absurd loan 50");
            button(player, "Занять 150 (вернуть 180)", "/absurd loan 150");
        }
        if (data.job < 0) button(player, "Взять поручение", "/absurd job");
        else button(player, "Сдать поручение: " + JOBS[data.job].amount + " " + JOBS[data.job].what, "/absurd job");
    }

    private static void button(ServerPlayerEntity player, String label, String command) {
        MutableText line = Text.literal("  [" + label + "]")
                .styled(style -> style.withColor(Formatting.AQUA).withClickEvent(new ClickEvent.RunCommand(command)));
        player.sendMessage(line, false);
    }

    public static boolean loan(ServerPlayerEntity player, int amount) {
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (!Npcs.nearBoss(player) || data.debt > 0 || (amount != 50 && amount != 150)) {
            Util.say(player, "Займ берут лично у Толика, и только без старых долгов.", Formatting.GRAY);
            return false;
        }
        data.debt = amount + amount / 5;
        data.due = now(Util.world(player).getServer()) + TERM;
        data.reminded = false;
        memory.markDirty();
        Money.give(player, amount);
        Util.say(player, "Дядя Толик: «Держи. Через два дня вернёшь " + data.debt + "».", Formatting.GOLD);
        return true;
    }

    public static boolean repay(ServerPlayerEntity player) {
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (data.debt <= 0) {
            Util.say(player, "Долгов нет. Живи спокойно.", Formatting.GREEN);
            return false;
        }
        int paid = Money.take(player, data.debt);
        data.debt -= paid;
        if (data.debt == 0) data.reputation++;
        memory.markDirty();
        Util.say(player, data.debt == 0 ? "Дядя Толик: «Приятно иметь дело»."
                : "Внесено " + paid + ", осталось " + data.debt + ".", Formatting.GOLD);
        return true;
    }

    public static String jobText(int job) {
        if (job < 0 || job >= JOBS.length) return "";
        return "Принести " + JOBS[job].amount + " " + JOBS[job].what + ", оплата " + JOBS[job].pay;
    }

    public static boolean job(ServerPlayerEntity player) {
        if (!Npcs.nearBoss(player)) {
            Util.say(player, "Поручения выдаёт и принимает Толик лично.", Formatting.GRAY);
            return false;
        }
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (data.job < 0) {
            data.job = Util.RANDOM.nextInt(JOBS.length);
            Job job = JOBS[data.job];
            Util.say(player, "Дядя Толик: «Принеси " + job.amount + " " + job.what + ". Плачу " + job.pay + "».",
                    Formatting.GOLD);
        } else {
            Job job = JOBS[data.job];
            if (Money.countItem(player, job.item) < job.amount) {
                Util.say(player, "Дядя Толик: «Мало. Я умею считать»." , Formatting.RED);
                return false;
            }
            Money.removeItem(player, job.item, job.amount);
            Money.give(player, job.pay);
            data.job = -1;
            data.reputation++;
            Util.say(player, "Дядя Толик: «Красиво сработано».", Formatting.GREEN);
        }
        memory.markDirty();
        if (Phone.has(player)) Phone.send(player, false);
        return true;
    }

    /** Напоминания и коллекторы. */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % 100 != 0) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            Memory memory = Memory.of(server);
            Memory.Player data = memory.player(player.getUuid());
            if (data.debt <= 0) continue;
            long left = data.due - now(server);
            if (!data.reminded && left > 0 && left < TERM / 2) {
                data.reminded = true;
                memory.markDirty();
                Phone.sms(player, "Толик", "половина срока прошла. долг " + data.debt);
            } else if (left <= 0 && !Engine.busy(player) && !player.isSpectator() && !player.isCreative()
                    && Config.enabled("collectors")) {
                Engine.trigger(player, "collectors");
            }
        }
    }

    /** Коллекторы ушли, не добрав: следующий визит через день и с процентами. */
    public static void postpone(ServerPlayerEntity player) {
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (data.debt > 0) {
            data.debt += Math.max(1, data.debt / 10);
            data.due = now(Util.world(player).getServer()) + TERM / 2;
            data.reminded = true;
            data.reputation--;
            memory.markDirty();
            Phone.sms(player, "Толик", "теперь ты должен " + data.debt + ". завтра зайдём");
        }
    }
}
