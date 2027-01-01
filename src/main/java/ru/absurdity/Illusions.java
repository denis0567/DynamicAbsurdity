package ru.absurdity;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** Обманки: их видит только жертва. */
public final class Illusions {
    public static final String TAG = "absurd_phantom";

    private static class Phantom {
        UUID viewer;
        MobEntity mob;
        int left;
    }

    private static class FakeBlock {
        UUID viewer;
        ServerWorld world;
        BlockPos pos;
        int left;
    }

    private static final List<Phantom> PHANTOMS = new ArrayList<>();
    private static final List<FakeBlock> BLOCKS = new ArrayList<>();

    private Illusions() {}

    public static boolean owns(Entity entity) {
        return PHANTOMS.stream().anyMatch(p -> p.mob == entity);
    }

    public static boolean hiddenFrom(Entity entity, ServerPlayerEntity viewer) {
        if (!entity.getCommandTags().contains(TAG)) return false;
        return PHANTOMS.stream().noneMatch(p -> p.mob == entity && p.viewer.equals(viewer.getUuid()));
    }

    public static boolean phantoms(ServerPlayerEntity player) {
        ServerWorld world = Util.world(player);
        List<EntityType<? extends MobEntity>> types = List.of(EntityType.CREEPER, EntityType.ENDERMAN, EntityType.WITCH);
        EntityType<? extends MobEntity> type = types.get(Util.RANDOM.nextInt(types.size()));
        boolean any = false;
        for (int i = 0; i < 3; i++) {
            BlockPos spot = Util.spotNear(player, 7 + i);
            if (spot == null) continue;
            MobEntity mob = type.create(world, net.minecraft.entity.SpawnReason.EVENT);
            if (mob == null) continue;
            mob.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
            mob.addCommandTag(TAG);
            mob.setAiDisabled(true);
            mob.setSilent(true);
            mob.setInvulnerable(true);
            Phantom phantom = new Phantom();
            phantom.viewer = player.getUuid();
            phantom.mob = mob;
            phantom.left = 20 * 8;
            // В список до спавна, чтобы проверка видимости уже знала хозяина
            PHANTOMS.add(phantom);
            if (world.spawnEntity(mob)) any = true;
            else PHANTOMS.remove(phantom);
        }
        return any;
    }

    /** Стоит перед игроком две секунды, чтобы попасть на снимок. */
    public static boolean photoGuest(ServerPlayerEntity player) {
        ServerWorld world = Util.world(player);
        if (Util.RANDOM.nextInt(3) == 0) return true; // обычный снимок, без сюрпризов
        var look = player.getRotationVector();
        BlockPos spot = null;
        for (int distance = 6; distance >= 5 && spot == null; distance--) {
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos pos = BlockPos.ofFloored(player.getX() + look.x * distance, player.getY() + dy,
                        player.getZ() + look.z * distance);
                if (Util.isStandable(world, pos)) {
                    spot = pos;
                    break;
                }
            }
        }
        if (spot == null) return true;
        MobEntity mob = (Util.RANDOM.nextBoolean() ? EntityType.ENDERMAN : EntityType.VILLAGER)
                .create(world, net.minecraft.entity.SpawnReason.EVENT);
        if (mob == null) return true;
        mob.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYaw() + 180, 0);
        mob.addCommandTag(TAG);
        mob.setAiDisabled(true);
        mob.setSilent(true);
        mob.setInvulnerable(true);
        Phantom phantom = new Phantom();
        phantom.viewer = player.getUuid();
        phantom.mob = mob;
        phantom.left = 40;
        PHANTOMS.add(phantom);
        if (!world.spawnEntity(mob)) PHANTOMS.remove(phantom);
        return true;
    }

    public static boolean fakeOre(ServerPlayerEntity player) {
        ServerWorld world = Util.world(player);
        BlockPos origin = player.getBlockPos();
        List<BlockPos> stones = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(origin.add(-6, -2, -6), origin.add(6, 3, 6))) {
            if (world.getBlockState(pos).isOf(Blocks.STONE) && world.getBlockState(pos.up()).isAir()) {
                stones.add(pos.toImmutable());
            }
        }
        if (stones.isEmpty()) return false;
        for (int i = 0; i < 4 && !stones.isEmpty(); i++) {
            FakeBlock fake = new FakeBlock();
            fake.viewer = player.getUuid();
            fake.world = world;
            fake.pos = stones.remove(Util.RANDOM.nextInt(stones.size()));
            fake.left = 20 * 15;
            BLOCKS.add(fake);
            player.networkHandler.sendPacket(new BlockUpdateS2CPacket(fake.pos, Blocks.DIAMOND_ORE.getDefaultState()));
        }
        return true;
    }

    public static void tick(MinecraftServer server) {
        for (Iterator<Phantom> it = PHANTOMS.iterator(); it.hasNext(); ) {
            Phantom p = it.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(p.viewer);
            if (--p.left <= 0 || player == null || p.mob.isRemoved() || player.squaredDistanceTo(p.mob) < 16) {
                p.mob.discard();
                it.remove();
            }
        }
        for (Iterator<FakeBlock> it = BLOCKS.iterator(); it.hasNext(); ) {
            FakeBlock b = it.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(b.viewer);
            if (--b.left > 0 && player != null) continue;
            if (player != null && Util.world(player) == b.world) {
                player.networkHandler.sendPacket(new BlockUpdateS2CPacket(b.pos, b.world.getBlockState(b.pos)));
            }
            it.remove();
        }
    }

    public static void clear() {
        PHANTOMS.forEach(p -> p.mob.discard());
        PHANTOMS.clear();
        BLOCKS.clear();
    }
}
