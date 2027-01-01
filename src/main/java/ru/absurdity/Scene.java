package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Событие, которое длится во времени. */
public abstract class Scene {
    public final UUID playerId;
    protected final ServerWorld world;
    protected final List<Entity> actors = new ArrayList<>();
    protected int age;

    protected Scene(ServerPlayerEntity player) {
        this.playerId = player.getUuid();
        this.world = Util.world(player);
    }

    /** @return false, когда сцена закончилась. */
    public final boolean tick(MinecraftServer server) {
        ServerPlayerEntity player = server.getPlayerManager().getPlayer(playerId);
        if (player == null || !player.isAlive() || Util.world(player) != world) return false;
        age++;
        return update(player);
    }

    protected abstract boolean update(ServerPlayerEntity player);

    public boolean interact(ServerPlayerEntity player, Entity target) {
        return false;
    }

    public void cleanup() {
        for (Entity actor : actors) {
            if (actor.isAlive()) actor.discard();
        }
        actors.clear();
    }
}
