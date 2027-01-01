package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/** Животные, которых слишком часто били, объединяются. */
public class Mafia extends Scene {
    private MobEntity boss;
    private boolean paid;

    private Mafia(ServerPlayerEntity player) {
        super(player);
    }

    public static void animalKilled(ServerPlayerEntity player) {
        Memory memory = Memory.of(Util.world(player).getServer());
        Memory.Player data = memory.player(player.getUuid());
        data.animalKills++;
        data.totalAnimalKills++;
        memory.markDirty();
        if (Config.enabled("animal_mafia") && data.animalKills == Math.max(1, Config.get.mafiaKillThreshold / 2)) {
            Util.say(player, "Одна из овец долго смотрит на тебя и что-то записывает.", Formatting.GRAY);
        }
    }

    public static boolean ready(ServerPlayerEntity player) {
        return Config.enabled("animal_mafia")
                && Memory.of(Util.world(player).getServer()).player(player.getUuid()).animalKills
                >= Config.get.mafiaKillThreshold;
    }

    public static boolean start(ServerPlayerEntity player) {
        Mafia mafia = new Mafia(player);
        List<EntityType<? extends MobEntity>> crew = List.of(EntityType.COW, EntityType.SHEEP, EntityType.CHICKEN, EntityType.PIG);
        BlockPos spot = Util.spotNear(player, 9);
        if (spot == null) return false;
        mafia.boss = Util.spawnActor(mafia.world, EntityType.PIG, spot, "Дон Хрюндель");
        if (mafia.boss == null) return false;
        mafia.actors.add(mafia.boss);
        for (EntityType<? extends MobEntity> type : crew) {
            BlockPos pos = Util.spotNear(player, 8);
            if (pos == null) continue;
            MobEntity mob = Util.spawnActor(mafia.world, type, pos, Util.pick("Боец", "Бухгалтер", "Решала", "Племянник Дона"));
            if (mob != null) mafia.actors.add(mob);
        }
        Memory memory = Memory.of(mafia.world.getServer());
        memory.player(player.getUuid()).animalKills = 0;
        memory.markDirty();
        Engine.start(player.getUuid(), mafia);
        Util.say(player, "Дон Хрюндель: «Ты обидел мою семью. Принеси пшеницу, или поговорим по-другому».", Formatting.RED);
        return true;
    }

    @Override
    protected boolean update(ServerPlayerEntity player) {
        if (paid) return false;
        if (!boss.isAlive()) {
            Util.say(player, "Дон пал. Семья расходится. Пока что.", Formatting.GOLD);
            return false;
        }
        if (age > 20 * 120) {
            Util.say(player, "Мафии пора на ужин. Но они запомнили твой адрес.", Formatting.GRAY);
            return false;
        }
        for (Entity actor : actors) {
            if (!(actor instanceof MobEntity mob) || !mob.isAlive()) continue;
            if (age % 10 == 0) mob.getNavigation().startMovingTo(player, 1.35);
            // Кусаются, но насмерть не загрызают
            if (age % 30 == 0 && mob.squaredDistanceTo(player) < 3.0 && player.getHealth() > 5.0f) {
                player.damage(world, world.getDamageSources().mobAttack(mob), 1.0f);
            }
        }
        return true;
    }

    @Override
    public boolean interact(ServerPlayerEntity player, Entity target) {
        if (target != boss) return false;
        ItemStack stack = player.getMainHandStack();
        if (!stack.isOf(Items.WHEAT)) {
            Util.say(player, "Дон Хрюндель: «Я сказал, пшеницу».", Formatting.RED);
            return true;
        }
        stack.decrement(1);
        Util.sound(player, SoundEvents.ENTITY_PLAYER_LEVELUP, player.getX(), player.getY(), player.getZ(), 0.8f);
        Util.say(player, "Дон Хрюндель: «Уважаю. Живи».", Formatting.GOLD);
        paid = true; // сцена завершится на следующем тике
        return true;
    }
}
