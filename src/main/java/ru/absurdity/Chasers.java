package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Коллекторы (за долг) и охотники (за розыск). Их можно побить или убежать. */
public class Chasers extends Scene {
    private final boolean hunters;

    private Chasers(ServerPlayerEntity player, boolean hunters) {
        super(player);
        this.hunters = hunters;
    }

    public static boolean start(ServerPlayerEntity player, boolean hunters) {
        Memory.Player data = Memory.of(Util.world(player).getServer()).player(player.getUuid());
        if (hunters ? data.wanted <= 0 : data.debt <= 0) return false;
        Chasers scene = new Chasers(player, hunters);
        int count = hunters ? data.wanted : 2;
        for (int i = 0; i < count; i++) {
            BlockPos spot = Util.spotNear(player, 12 + i);
            if (spot == null) continue;
            MobEntity mob = Util.spawnActor(scene.world, EntityType.PILLAGER, spot, hunters ? "Охотник" : "Коллектор");
            if (mob != null) scene.actors.add(mob);
        }
        if (scene.actors.isEmpty()) return false;
        Engine.start(player.getUuid(), scene);
        Util.say(player, hunters ? "Охотник: «Вон он! Тот самый!»" : "Коллектор: «Мы от Толика».", Formatting.RED);
        return true;
    }

    @Override
    protected boolean update(ServerPlayerEntity player) {
        boolean alive = false;
        for (Entity actor : actors) {
            if (!(actor instanceof MobEntity mob) || !mob.isAlive()) continue;
            alive = true;
            if (age % 10 == 0) mob.getNavigation().startMovingTo(player, 1.15);
            if (age > 20 && mob.squaredDistanceTo(player) < 5.0) {
                catchPlayer(player);
                return false;
            }
        }
        if (!alive || age > 20 * 90) {
            Util.say(player, alive ? "Погоня отстала." : "Преследователи кончились. Проблема осталась.", Formatting.GRAY);
            if (!hunters) Boss.postpone(player);
            return false;
        }
        return true;
    }

    private void catchPlayer(ServerPlayerEntity player) {
        Memory memory = Memory.of(world.getServer());
        Memory.Player data = memory.player(player.getUuid());
        if (!hunters) {
            int paid = Money.take(player, data.debt);
            data.debt -= paid;
            memory.markDirty();
            Util.say(player, "Коллектор забрал " + paid + " монет.", Formatting.RED);
            Boss.postpone(player);
            return;
        }
        int fine = data.wanted * 20;
        if (Money.count(player) >= fine) {
            Money.take(player, fine);
            data.wanted = 0;
            memory.markDirty();
            Util.say(player, "Охотник взял " + fine + " монет и забыл твоё лицо.", Formatting.GOLD);
        } else if (!world.getRegistryKey().equals(World.OVERWORLD) || !Jail.arrest(player)) {
            Util.say(player, "Охотники долго спорили, чья это добыча, и разошлись.", Formatting.GRAY);
        }
    }
}
