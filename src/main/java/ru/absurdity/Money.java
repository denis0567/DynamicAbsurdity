package ru.absurdity;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/** Наличные в инвентаре: монеты и купюры по 10. */
public final class Money {
    public static Item COIN;
    public static Item BILL;

    private Money() {}

    public static int count(ServerPlayerEntity player) {
        return countItem(player, COIN) + countItem(player, BILL) * 10;
    }

    public static int countItem(ServerPlayerEntity player, Item item) {
        PlayerInventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isOf(item)) total += stack.getCount();
        }
        return total;
    }

    public static void removeItem(ServerPlayerEntity player, Item item, int amount) {
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size() && amount > 0; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isOf(item)) continue;
            int taken = Math.min(amount, stack.getCount());
            stack.decrement(taken);
            amount -= taken;
        }
    }

    public static void give(ServerPlayerEntity player, int amount) {
        for (int bills = amount / 10; bills > 0; bills -= 64) {
            player.getInventory().offerOrDrop(new ItemStack(BILL, Math.min(64, bills)));
        }
        if (amount % 10 > 0) player.getInventory().offerOrDrop(new ItemStack(COIN, amount % 10));
    }

    /** Забирает до amount монет и даёт сдачу. @return сколько реально забрано. */
    public static int take(ServerPlayerEntity player, int amount) {
        int total = count(player);
        int taken = Math.min(amount, total);
        if (taken <= 0) return 0;
        int coins = countItem(player, COIN);
        if (coins >= taken) {
            removeItem(player, COIN, taken);
        } else {
            int rest = taken - coins;
            int bills = (rest + 9) / 10;
            removeItem(player, COIN, coins);
            removeItem(player, BILL, bills);
            give(player, bills * 10 - rest);
        }
        return taken;
    }
}
