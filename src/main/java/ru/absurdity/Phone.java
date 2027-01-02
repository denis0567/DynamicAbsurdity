package ru.absurdity;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Смартфон: сообщения, банк, доска, доставка, звонки. */
public final class Phone {
    public static Item ITEM;

    private static final Gson GSON = new Gson();
    private static final String[] GOODS = {"star_dust", "moon_salt", "rainbow_flour", "doubt_dust"};
    private static final int[] PRICES = {10, 18, 9, 11};

    private static class Delivery {
        UUID player;
        String goods;
        int left;
    }

    private static final List<Delivery> DELIVERIES = new ArrayList<>();
    /** Кто сейчас может ответить на странный звонок и сколько тиков осталось. */
    private static final Map<UUID, Integer> RINGING = new HashMap<>();
    private static final Map<UUID, Integer> LAST_CALL = new HashMap<>();

    private Phone() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(PhonePayload.ID, PhonePayload.CODEC);
    }

    private static Memory memory(ServerPlayerEntity player) {
        return Memory.of(Util.world(player).getServer());
    }

    public static boolean has(ServerPlayerEntity player) {
        return Money.countItem(player, ITEM) > 0;
    }

    private static void ring(ServerPlayerEntity player, float pitch) {
        Util.sound(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, player.getX(), player.getY(), player.getZ(), pitch);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    /** Сообщение от персонажа или игрока: в чат и во входящие. */
    public static void sms(ServerPlayerEntity player, String from, String text) {
        Memory memory = memory(player);
        List<String> inbox = memory.player(player.getUuid()).inbox;
        inbox.add(cut(from + ": " + text, 140));
        while (inbox.size() > 12) inbox.remove(0);
        memory.markDirty();
        Util.say(player, "СМС от «" + from + "»: " + text, Formatting.YELLOW);
        if (has(player)) ring(player, 1.8f);
    }

    public static void send(ServerPlayerEntity player, boolean open) {
        if (!ServerPlayNetworking.canSend(player, PhonePayload.ID)) return;
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        Business.migrate(memory, data);
        PhoneData screen = new PhoneData();
        screen.cash = Money.count(player);
        screen.account = data.account;
        screen.debt = data.debt;
        screen.wanted = data.wanted;
        screen.reputation = data.reputation;
        screen.job = Boss.jobText(data.job);
        screen.bizType = data.bizType;
        screen.bizLevel = data.bizLevel;
        screen.bizTill = data.bizTill;
        screen.bizBroken = data.bizBroken;
        screen.bizX = data.bizX;
        screen.bizY = data.bizY;
        screen.bizZ = data.bizZ;
        screen.bizStock = data.bizStock;
        screen.bizPrice = data.bizPrice;
        screen.bizStaff = data.bizStaff.size();
        screen.bizSales = data.bizSales;
        screen.bizRevenue = data.bizRevenue;
        screen.bizLastRevenue = data.bizLastRevenue;
        screen.bizLastCosts = data.bizLastCosts;
        screen.house = data.house;
        screen.houseX = data.houseX;
        screen.houseY = data.houseY;
        screen.houseZ = data.houseZ;
        screen.messages.addAll(data.inbox);
        screen.board.addAll(memory.board());
        for (ServerPlayerEntity other : Util.world(player).getServer().getPlayerManager().getPlayerList()) {
            if (other != player && screen.players.size() < 8) screen.players.add(other.getName().getString());
        }
        ServerPlayNetworking.send(player, new PhonePayload(GSON.toJson(screen), open));
    }

    static boolean check(ServerPlayerEntity player) {
        if (Jail.isJailed(player)) {
            Util.say(player, "Телефон изъят до конца суда.", Formatting.GRAY);
            return false;
        }
        if (!has(player)) {
            Util.say(player, "Нужен смартфон в инвентаре.", Formatting.GRAY);
            return false;
        }
        return true;
    }

    public static boolean deposit(ServerPlayerEntity player, int amount) {
        if (!check(player)) return false;
        Memory memory = memory(player);
        int taken = Money.take(player, amount);
        memory.player(player.getUuid()).account += taken;
        memory.markDirty();
        send(player, false);
        return taken > 0;
    }

    public static boolean withdraw(ServerPlayerEntity player, int amount) {
        if (!check(player)) return false;
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        int taken = Math.min(amount, data.account);
        if (taken <= 0) return false;
        data.account -= taken;
        memory.markDirty();
        Money.give(player, taken);
        send(player, false);
        return true;
    }

    public static boolean transfer(ServerPlayerEntity player, String name, int amount) {
        if (!check(player)) return false;
        ServerPlayerEntity other = Util.world(player).getServer().getPlayerManager().getPlayer(name);
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (other == null || other == player || amount <= 0 || data.account < amount) {
            Util.say(player, "Перевод не прошёл: проверь имя и баланс.", Formatting.GRAY);
            return false;
        }
        data.account -= amount;
        memory.player(other.getUuid()).account += amount;
        memory.markDirty();
        sms(other, "Банк", "перевод " + amount + " монет от " + player.getName().getString());
        Util.say(player, "Переведено " + amount + " монет.", Formatting.GREEN);
        send(player, false);
        return true;
    }

    public static boolean repay(ServerPlayerEntity player) {
        if (!check(player)) return false;
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        int paid = Math.min(data.debt, data.account);
        if (paid <= 0) {
            Util.say(player, data.debt == 0 ? "Долгов нет." : "На счёте пусто.", Formatting.GRAY);
            return false;
        }
        data.account -= paid;
        data.debt -= paid;
        if (data.debt == 0) data.reputation++;
        memory.markDirty();
        sms(player, "Толик", data.debt == 0 ? "всё получил, красавчик" : "получил " + paid + ", остаток " + data.debt);
        send(player, false);
        return true;
    }

    public static boolean post(ServerPlayerEntity player, String text) {
        if (!check(player)) return false;
        addPost(memory(player), player.getName().getString() + ": " + cut(text, 60));
        send(player, false);
        return true;
    }

    private static void addPost(Memory memory, String post) {
        List<String> board = memory.board();
        board.add(post);
        while (board.size() > 12) board.remove(0);
        memory.markDirty();
    }

    public static boolean order(ServerPlayerEntity player, int number) {
        if (!check(player) || number < 0 || number >= GOODS.length) return false;
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        if (data.account < PRICES[number]) {
            Util.say(player, "На счёте не хватает " + (PRICES[number] - data.account) + " монет.", Formatting.GRAY);
            return false;
        }
        data.account -= PRICES[number];
        memory.markDirty();
        Delivery delivery = new Delivery();
        delivery.player = player.getUuid();
        delivery.goods = GOODS[number];
        delivery.left = 20 * 30;
        DELIVERIES.add(delivery);
        sms(player, "Гена", "заказ принят, курьер бежит. полминуты");
        send(player, false);
        return true;
    }

    public static boolean call(ServerPlayerEntity player, String name) {
        if (!check(player)) return false;
        ServerPlayerEntity other = Util.world(player).getServer().getPlayerManager().getPlayer(name);
        int now = Util.world(player).getServer().getTicks();
        if (other == null || other == player || now - LAST_CALL.getOrDefault(player.getUuid(), -600) < 200) {
            Util.say(player, "Абонент недоступен. Или ты звонишь слишком часто.", Formatting.GRAY);
            return false;
        }
        LAST_CALL.put(player.getUuid(), now);
        sms(other, player.getName().getString(), "звоню тебе! отзовись");
        ring(other, 1.2f);
        Util.say(player, "Гудки пошли...", Formatting.GRAY);
        return true;
    }

    /** Снимок: на мгновение появляется то, что увидит только камера. */
    public static boolean photo(ServerPlayerEntity player) {
        if (!check(player)) return false;
        return Illusions.photoGuest(player);
    }

    public static boolean strangeCall(ServerPlayerEntity player) {
        if (!has(player)) return false;
        RINGING.put(player.getUuid(), 20 * 20);
        ring(player, 0.7f);
        player.sendMessage(Text.literal("Входящий звонок: " + Util.pick("Неизвестный номер", "Мама?",
                        "Номер из одних нулей", "Ты сам") + "  [Ответить]")
                .styled(style -> style.withColor(Formatting.GREEN)
                        .withClickEvent(new ClickEvent.RunCommand("/absurd answer"))), false);
        return true;
    }

    public static boolean answer(ServerPlayerEntity player) {
        if (RINGING.remove(player.getUuid()) == null) {
            Util.say(player, "Гудки.", Formatting.GRAY);
            return false;
        }
        Util.say(player, Util.pick("«...вы забыли выключить корову».",
                "«Это из деревни. Вы нам должны дверь».",
                "*тяжёлое дыхание* «извините, бежал»",
                "«Не копай сегодня вниз. И вверх. Вообще не копай».",
                "Твой собственный голос: «не бери трубку»."), Formatting.ITALIC);
        if (Util.RANDOM.nextInt(3) == 0) Fx.send(player, Fx.random(), 6);
        return true;
    }

    public static void tick(MinecraftServer server) {
        RINGING.entrySet().removeIf(entry -> {
            entry.setValue(entry.getValue() - 1);
            return entry.getValue() <= 0;
        });
        for (Iterator<Delivery> it = DELIVERIES.iterator(); it.hasNext(); ) {
            Delivery d = it.next();
            if (d.left > 0) d.left--;
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(d.player);
            // Ждём, пока игрок вернётся, чтобы оплаченный товар не пропал
            if (d.left > 0 || player == null || !player.isAlive() || Jail.isJailed(player)) continue;
            player.getInventory().offerOrDrop(new ItemStack(Powders.byName(d.goods)));
            sms(player, "Курьер", "доставлено. чаевые не обязательны, но я запомню");
            it.remove();
        }
        if (server.getTicks() % 12000 == 0) {
            addPost(Memory.of(server), Util.pick("Житель: продам дверь. без дома",
                    "Гена: скидок нет и не будет", "Корова: ищу того, кто знает",
                    "Толик: напоминаю всем. просто напоминаю", "Аноним: кто забрал мою лужу?"));
        }
    }

    /** При остановке сервера возвращаем деньги за недоставленное. */
    public static void stop(MinecraftServer server) {
        Memory memory = Memory.of(server);
        for (Delivery d : DELIVERIES) {
            for (int i = 0; i < GOODS.length; i++) {
                if (GOODS[i].equals(d.goods)) memory.player(d.player).account += PRICES[i];
            }
        }
        if (!DELIVERIES.isEmpty()) memory.markDirty();
        DELIVERIES.clear();
        RINGING.clear();
        LAST_CALL.clear();
    }
}
