package ru.absurdity;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.network.packet.s2c.play.PlaySoundS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.Random;

public final class Util {
    /** Метка временных актёров: после сцены они исчезают. */
    public static final String TAG = "absurd_actor";
    public static final Random RANDOM = new Random();

    private Util() {}

    public static ServerWorld world(ServerPlayerEntity player) {
        return (ServerWorld) player.getEntityWorld();
    }

    public static String pick(String... options) {
        return options[RANDOM.nextInt(options.length)];
    }

    public static void say(ServerPlayerEntity player, String text, Formatting color) {
        player.sendMessage(Text.literal(text).formatted(color), false);
    }

    public static void actionBar(ServerPlayerEntity player, String text) {
        player.sendMessage(Text.literal(text).formatted(Formatting.YELLOW), true);
    }

    /** Звук слышит только этот игрок. */
    public static void sound(ServerPlayerEntity player, SoundEvent sound, double x, double y, double z, float pitch) {
        player.networkHandler.sendPacket(new PlaySoundS2CPacket(Registries.SOUND_EVENT.getEntry(sound),
                SoundCategory.MASTER, x, y, z, 1.0f, pitch, RANDOM.nextLong()));
    }

    /** Свободное место на земле примерно в distance блоках от игрока, иначе null. */
    public static BlockPos spotNear(ServerPlayerEntity player, int distance) {
        ServerWorld world = world(player);
        BlockPos origin = player.getBlockPos();
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            int x = origin.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = origin.getZ() + (int) Math.round(Math.sin(angle) * distance);
            for (int dy = 4; dy >= -4; dy--) {
                BlockPos pos = new BlockPos(x, origin.getY() + dy, z);
                if (isStandable(world, pos)) return pos;
            }
        }
        return null;
    }

    public static boolean isStandable(ServerWorld world, BlockPos pos) {
        return isEmpty(world, pos) && isEmpty(world, pos.up()) && isEmpty(world, pos.up(2))
                && world.getBlockState(pos.down()).isSideSolidFullSquare(world, pos.down(), Direction.UP);
    }

    public static boolean isEmpty(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isAir() && state.getFluidState().isEmpty();
    }

    public static <T extends MobEntity> T spawnActor(ServerWorld world, EntityType<T> type, BlockPos pos, String name) {
        T mob = type.create(world, SpawnReason.EVENT);
        if (mob == null) return null;
        mob.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, RANDOM.nextFloat() * 360, 0);
        mob.addCommandTag(TAG);
        mob.setPersistent();
        if (name != null) {
            mob.setCustomName(Text.literal(name));
            mob.setCustomNameVisible(true);
        }
        return world.spawnEntity(mob) ? mob : null;
    }
}
