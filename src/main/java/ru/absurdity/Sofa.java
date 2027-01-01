package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Formatting;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.BlockPos;
import ru.absurdity.mixin.DisplayEntityAccessor;
import ru.absurdity.mixin.ItemDisplayAccessor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Старый летающий диван. Управление: WASD, пробел вверх, клавиша бега вниз, Shift слезть. */
public final class Sofa {
    public static final String TAG = "absurd_sofa";
    private static final Map<UUID, DisplayEntity.ItemDisplayEntity> SOFAS = new HashMap<>();

    private Sofa() {}

    public static boolean owns(Entity entity) {
        return SOFAS.containsValue(entity);
    }

    public static boolean hiddenFrom(Entity entity, ServerPlayerEntity viewer) {
        return entity.getCommandTags().contains(TAG) && !Powders.hasMoon(viewer.getUuid());
    }

    public static void summon(ServerPlayerEntity player) {
        ServerWorld world = Util.world(player);
        DisplayEntity.ItemDisplayEntity sofa = SOFAS.get(player.getUuid());
        if (sofa != null && (sofa.isRemoved() || sofa.getEntityWorld() != world
                || sofa.squaredDistanceTo(player) > 16 * 16)) {
            sofa.discard();
            sofa = null;
        }
        if (sofa == null) {
            sofa = EntityType.ITEM_DISPLAY.create(world, SpawnReason.EVENT);
            if (sofa == null) return;
            sofa.setPosition(player.getX(), player.getY() + 0.3, player.getZ());
            sofa.setYaw(player.getYaw());
            sofa.addCommandTag(TAG);
            ((ItemDisplayAccessor) sofa).absurd$setItemStack(new ItemStack(Powders.SOFA_ITEM));
            ((DisplayEntityAccessor) sofa).absurd$setTeleportDuration(2);
            SOFAS.put(player.getUuid(), sofa);
            if (!world.spawnEntity(sofa)) {
                SOFAS.remove(player.getUuid());
                return;
            }
        }
        player.startRiding(sofa, true, true);
        Util.say(player, "Диван: WASD, пробел вверх, клавиша бега вниз, Shift слезть.", Formatting.GRAY);
    }

    public static void clear() {
        SOFAS.values().forEach(Entity::discard);
        SOFAS.clear();
    }

    public static void tick(MinecraftServer server) {
        for (UUID id : SOFAS.keySet().toArray(new UUID[0])) {
            DisplayEntity.ItemDisplayEntity sofa = SOFAS.get(id);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            boolean gone = player == null || !player.isAlive() || sofa.isRemoved()
                    || sofa.getEntityWorld() != player.getEntityWorld() || !Powders.hasMoon(id);
            if (gone) {
                if (player != null && player.getVehicle() == sofa) {
                    player.stopRiding();
                    land(player);
                    Util.say(player, "Диван растворился. Лунная соль выветрилась.", Formatting.GRAY);
                }
                sofa.discard();
                SOFAS.remove(id);
            } else if (player.getVehicle() == sofa) {
                drive(player, sofa);
            }
        }
    }

    /** Мягкая посадка после дивана. */
    private static void land(ServerPlayerEntity player) {
        player.fallDistance = 0;
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 15, 0));
    }

    private static void drive(ServerPlayerEntity player, DisplayEntity.ItemDisplayEntity sofa) {
        PlayerInput input = player.getPlayerInput();
        double forward = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
        double side = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
        double up = (input.jump() ? 1 : 0) - (input.sprint() ? 1 : 0);
        double yaw = Math.toRadians(player.getYaw());
        double speed = 0.45;
        double x = sofa.getX() + (-Math.sin(yaw) * forward + Math.cos(yaw) * side) * speed;
        double y = sofa.getY() + up * 0.3;
        double z = sofa.getZ() + (Math.cos(yaw) * forward + Math.sin(yaw) * side) * speed;
        sofa.setYaw(player.getYaw());
        ServerWorld world = Util.world(player);
        // Сквозь стены не летаем: под сиденьем и над головой должно быть свободно
        if (passable(world, BlockPos.ofFloored(x, y, z)) && passable(world, BlockPos.ofFloored(x, y + 1.2, z))) {
            sofa.setPosition(x, y, z);
        }
        player.fallDistance = 0;
    }

    private static boolean passable(ServerWorld world, BlockPos pos) {
        return world.isInBuildLimit(pos) && world.getBlockState(pos).getCollisionShape(world, pos).isEmpty();
    }
}
