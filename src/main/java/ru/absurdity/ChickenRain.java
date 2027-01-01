package ru.absurdity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

public class ChickenRain extends Scene {
    private ChickenRain(ServerPlayerEntity player) {
        super(player);
    }

    public static boolean start(ServerPlayerEntity player) {
        // Только под открытым небом
        if (!Util.world(player).isSkyVisible(player.getBlockPos())) return false;
        Engine.start(player.getUuid(), new ChickenRain(player));
        Util.say(player, "Прогноз погоды: местами куры.", Formatting.YELLOW);
        return true;
    }

    @Override
    protected boolean update(ServerPlayerEntity player) {
        if (age <= 20 * 8 && age % 8 == 0) {
            BlockPos pos = player.getBlockPos().add(Util.RANDOM.nextInt(13) - 6, 12, Util.RANDOM.nextInt(13) - 6);
            if (Util.isEmpty(world, pos)) {
                MobEntity chicken = Util.spawnActor(world, EntityType.CHICKEN, pos, null);
                if (chicken != null) actors.add(chicken);
            }
        }
        return age < 20 * 40;
    }
}
