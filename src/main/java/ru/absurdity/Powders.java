package ru.absurdity;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public final class Powders {
    public enum Kind { STAR, MOON, RAINBOW, DOUBT, MIX }

    private static class Active {
        Kind kind;
        int left;
    }

    /** Один порошок за раз: новый заменяет старый. */
    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static final List<Item> ITEMS = new ArrayList<>();
    public static Item SOFA_ITEM;

    private Powders() {}

    public static void register() {
        powder("star_dust", Kind.STAR);
        powder("moon_salt", Kind.MOON);
        powder("rainbow_flour", Kind.RAINBOW);
        powder("doubt_dust", Kind.DOUBT);
        powder("strange_mix", Kind.MIX);
        SOFA_ITEM = item("flying_sofa", Item::new);
        Money.COIN = item("coin", Item::new);
        Money.BILL = item("bill", Item::new);
        Phone.ITEM = item("phone", PhoneItem::new);
        ITEMS.add(Phone.ITEM);
        ITEMS.add(Money.COIN);
        ITEMS.add(Money.BILL);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.INGREDIENTS).register(entries -> ITEMS.forEach(entries::add));
    }

    private static void powder(String name, Kind kind) {
        ITEMS.add(item(name, settings -> new PowderItem(settings, kind)));
    }

    private static Item item(String name, Function<Item.Settings, Item> factory) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, Identifier.of("dynamic_absurdity", name));
        return Registry.register(Registries.ITEM, key, factory.apply(new Item.Settings().registryKey(key)));
    }

    public static Item byName(String name) {
        return Registries.ITEM.get(Identifier.of("dynamic_absurdity", name));
    }

    public static boolean hasMoon(UUID id) {
        Active active = ACTIVE.get(id);
        return active != null && active.kind == Kind.MOON;
    }

    public static void activate(ServerPlayerEntity player, Kind kind) {
        if (kind == Kind.MIX) {
            kind = Kind.values()[Util.RANDOM.nextInt(4)];
            Util.say(player, "Смесь зашипела и что-то решила за вас.", Formatting.DARK_GREEN);
        }
        Active active = new Active();
        active.kind = kind;
        active.left = 20 * switch (kind) {
            case MOON -> 120;
            case STAR -> 45;
            default -> 30;
        };
        ACTIVE.put(player.getUuid(), active);
        Util.sound(player, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, player.getX(), player.getY(), player.getZ(), 1.2f);

        Fx.send(player, switch (kind) {
            case STAR -> "waves";
            case MOON -> "gray";
            case RAINBOW -> "rainbow";
            default -> "double";
        }, kind == Kind.MOON ? 15 : active.left / 20);
        if (kind == Kind.DOUBT) Illusions.phantoms(player);

        switch (kind) {
            case STAR -> {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, active.left, 0));
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, active.left, 2));
                Util.say(player, "Гравитация взяла отгул.", Formatting.GOLD);
            }
            case MOON -> {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, active.left, 0));
                Util.say(player, "Луна показывает то, чего нет.", Formatting.AQUA);
                Sofa.summon(player);
            }
            case RAINBOW -> Util.say(player, "Мир стал подозрительно дружелюбным.", Formatting.LIGHT_PURPLE);
            case DOUBT -> Util.say(player, "Ты точно это сделал?", Formatting.DARK_PURPLE);
            default -> { }
        }
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static void tick(MinecraftServer server) {
        for (UUID id : ACTIVE.keySet().toArray(new UUID[0])) {
            Active active = ACTIVE.get(id);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player == null || !player.isAlive() || --active.left <= 0) {
                ACTIVE.remove(id);
                continue;
            }
            if (active.left % 4 != 0) continue;
            double x = player.getX(), y = player.getY() + 1, z = player.getZ();
            switch (active.kind) {
                case STAR -> Util.world(player).spawnParticles(ParticleTypes.END_ROD, x, y - 0.8, z, 2, 0.2, 0.1, 0.2, 0.01);
                case RAINBOW -> {
                    Util.world(player).spawnParticles(ParticleTypes.NOTE, x, y + 1, z, 3, 0.8, 0.4, 0.8, 1.0);
                    if (active.left % 100 == 0) {
                        Util.say(player, Util.pick("Корова: «Отличная причёска».", "Трава: «Не топчи, мы знакомы».",
                                "Камень: «...» (очень выразительно)", "Курица: «Верни пять монет»."), Formatting.LIGHT_PURPLE);
                    }
                }
                case DOUBT -> {
                    if (active.left % 120 == 0) {
                        Util.sound(player, Util.RANDOM.nextBoolean() ? SoundEvents.ENTITY_CREEPER_PRIMED
                                : SoundEvents.ENTITY_ENDERMAN_STARE, x - 2, y, z - 2, 1.0f);
                    }
                    if (active.left == 60) {
                        player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0));
                        Pranks.whisper(player);
                    }
                }
                default -> { }
            }
        }
    }
}
