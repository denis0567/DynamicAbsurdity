package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Подпольный торговец и авторитет: появляются возле деревень. */
public final class Npcs {
    public static final String TAG = "absurd_npc";

    private static class Npc {
        WanderingTraderEntity entity;
        boolean boss;
        int left;
    }

    private static final List<Npc> LIST = new ArrayList<>();
    private static final Map<UUID, Integer> COOLDOWN = new HashMap<>();
    private static int ticks;

    private Npcs() {}

    public static boolean owns(Entity entity) {
        return LIST.stream().anyMatch(n -> n.entity == entity);
    }

    public static boolean spawn(ServerPlayerEntity player, boolean boss) {
        BlockPos spot = Util.spotNear(player, 5);
        if (spot == null) return false;
        WanderingTraderEntity entity = EntityType.WANDERING_TRADER.create(Util.world(player),
                net.minecraft.entity.SpawnReason.EVENT);
        if (entity == null) return false;
        entity.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
        entity.addCommandTag(TAG);
        entity.setPersistent();
        entity.setInvulnerable(true);
        entity.setCustomName(net.minecraft.text.Text.literal(boss ? "Дядя Толик" : "Гена из подвала"));
        entity.setCustomNameVisible(true);
        if (!boss) stock(entity, Memory.of(Util.world(player).getServer()).player(player.getUuid()).wanted);

        Npc npc = new Npc();
        npc.entity = entity;
        npc.boss = boss;
        npc.left = 20 * 60 * 8;
        LIST.add(npc);
        if (!Util.world(player).spawnEntity(entity)) {
            LIST.remove(npc);
            return false;
        }
        Util.sound(player, SoundEvents.ENTITY_VILLAGER_NO, spot.getX(), spot.getY(), spot.getZ(), 0.6f);
        Util.say(player, boss
                ? "Дядя Толик: «Слышь, подойди. Дело есть»."
                : "Гена из подвала: «Пс. Товар есть. Свежий, почти не краденый».", Formatting.GOLD);
        return true;
    }

    /** Чем выше розыск, тем дороже. */
    private static void stock(WanderingTraderEntity trader, int wanted) {
        TradeOfferList offers = trader.getOffers();
        offers.clear();
        int extra = wanted * 3;
        sell(offers, 8 + extra, new ItemStack(Powders.byName("star_dust")));
        sell(offers, 14 + extra, new ItemStack(Powders.byName("moon_salt")));
        sell(offers, 7 + extra, new ItemStack(Powders.byName("rainbow_flour")));
        sell(offers, 9 + extra, new ItemStack(Powders.byName("doubt_dust")));
        sell(offers, 25 + extra, new ItemStack(Items.ENDER_PEARL, 4));
        sell(offers, 60 + extra, new ItemStack(Items.TOTEM_OF_UNDYING));
        buy(offers, Items.WHEAT, 16, 5);
        buy(offers, Items.CARROT, 16, 5);
        buy(offers, Items.IRON_INGOT, 4, 6);
        buy(offers, Items.EMERALD, 1, 4);
    }

    private static void sell(TradeOfferList offers, int price, ItemStack goods) {
        Item currency = price > 30 ? Money.BILL : Money.COIN;
        int amount = price > 30 ? (price + 9) / 10 : price;
        offers.add(new TradeOffer(new TradedItem(currency, amount), goods, 8, 1, 0.0f));
    }

    private static void buy(TradeOfferList offers, Item item, int amount, int coins) {
        offers.add(new TradeOffer(new TradedItem(item, amount), new ItemStack(Money.COIN, coins), 12, 1, 0.0f));
    }

    /** ПКМ по Толику открывает разговор. Торговля с Геной остаётся обычной. */
    public static boolean interact(ServerPlayerEntity player, Entity target) {
        for (Npc npc : LIST) {
            if (npc.entity == target && npc.boss) {
                Boss.talk(player);
                return true;
            }
        }
        return false;
    }

    public static boolean nearBoss(ServerPlayerEntity player) {
        return LIST.stream().anyMatch(n -> n.boss && n.entity.getEntityWorld() == player.getEntityWorld()
                && n.entity.squaredDistanceTo(player) < 64);
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        for (Iterator<Npc> it = LIST.iterator(); it.hasNext(); ) {
            Npc npc = it.next();
            if (--npc.left <= 0 || npc.entity.isRemoved()) {
                npc.entity.discard();
                it.remove();
            }
        }
        if (ticks % 600 != 0 || !Config.enabled("village_npcs")) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (player.isSpectator() || Jail.isJailed(player) || COOLDOWN.getOrDefault(player.getUuid(), 0) > ticks) {
                continue;
            }
            boolean village = !Util.world(player).getEntitiesByClass(VillagerEntity.class,
                    player.getBoundingBox().expand(24), v -> true).isEmpty();
            if (village && Util.RANDOM.nextFloat() < 0.3f && spawn(player, Util.RANDOM.nextFloat() < 0.35f)) {
                COOLDOWN.put(player.getUuid(), ticks + 20 * 60 * 10);
            }
        }
    }

    public static void clear() {
        LIST.forEach(n -> n.entity.discard());
        LIST.clear();
        COOLDOWN.clear();
        ticks = 0;
    }
}
