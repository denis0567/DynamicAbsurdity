package ru.absurdity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Голем-пристав идёт арестовывать. Можно убежать. */
public class GolemChase extends Scene {
    private MobEntity golem;

    private GolemChase(ServerPlayerEntity player) {
        super(player);
    }

    public static boolean start(ServerPlayerEntity player) {
        if (!Util.world(player).getRegistryKey().equals(World.OVERWORLD)) return false;
        BlockPos spot = Util.spotNear(player, 14);
        if (spot == null) return false;
        GolemChase chase = new GolemChase(player);
        chase.golem = Util.spawnActor(chase.world, EntityType.IRON_GOLEM, spot, "Судебный пристав");
        if (chase.golem == null) return false;
        chase.golem.setInvulnerable(true);
        chase.actors.add(chase.golem);
        Engine.start(player.getUuid(), chase);
        Util.sound(player, SoundEvents.BLOCK_ANVIL_LAND, spot.getX(), spot.getY(), spot.getZ(), 0.6f);
        Util.say(player, "Голем-пристав: «Гражданин! Пройдёмте».", Formatting.RED);
        return true;
    }

    @Override
    protected boolean update(ServerPlayerEntity player) {
        if (!golem.isAlive()) return false;
        double distance = golem.squaredDistanceTo(player);
        if (distance > 48 * 48 || age > 20 * 90) {
            Util.say(player, "Пристав устал и ушёл оформлять бумаги. Ты в бегах.", Formatting.GRAY);
            return false;
        }
        if (age % 10 == 0) golem.getNavigation().startMovingTo(player, 1.25);
        if (distance < 6.0) {
            if (!Jail.arrest(player)) {
                Util.say(player, "Пристав посмотрел на небо, не нашёл свободной камеры и ушёл.", Formatting.GRAY);
            }
            return false;
        }
        return true;
    }
}
