package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Режиссёр: решает, когда и что случится с каждым игроком. */
public final class Engine {
    public static final List<String> EVENT_IDS = List.of(
            "bed_traitor", "animal_mafia", "golem_trial", "chicken_rain", "fake_creeper",
            "whisper", "fake_join", "talking_item", "tax_pig", "phantoms", "fake_ore", "screen_glitch",
            "collectors", "hunters", "dealer", "tolik", "village_npcs", "phone_call", "business",
            "dependent_village", "secret_shop");
    /** События, которые режиссёр запускает сам по таймеру. */
    private static final List<String> RANDOM_EVENTS = List.of(
            "chicken_rain", "fake_creeper", "whisper", "fake_join", "talking_item", "tax_pig",
            "phantoms", "fake_ore", "screen_glitch", "phone_call");

    private static final Map<UUID, Scene> SCENES = new HashMap<>();
    private static final Map<UUID, Long> NEXT_EVENT = new HashMap<>();
    private static final Map<UUID, Long> GOLEM_REVENGE = new HashMap<>();
    private static final List<Entity> LOADED_ACTORS = new ArrayList<>();
    private static long ticks;

    private Engine() {}

    public static void reset() {
        SCENES.clear();
        NEXT_EVENT.clear();
        GOLEM_REVENGE.clear();
        LOADED_ACTORS.clear();
        ticks = 0;
    }

    public static void actorLoaded(Entity entity) {
        if (entity.getCommandTags().contains(Util.TAG) || entity.getCommandTags().contains(Sofa.TAG)
                || entity.getCommandTags().contains(Npcs.TAG) || entity.getCommandTags().contains(Illusions.TAG)) {
            LOADED_ACTORS.add(entity);
        }
    }

    private static void discardOrphans() {
        for (Entity entity : LOADED_ACTORS) {
            if (SCENES.values().stream().noneMatch(scene -> scene.actors.contains(entity)) 
                    && !Sofa.owns(entity) && !Npcs.owns(entity) && !Illusions.owns(entity)) entity.discard();
        }
        LOADED_ACTORS.clear();
    }

    public static void stopAll(MinecraftServer server) {
        SCENES.values().forEach(Scene::cleanup);
        SCENES.clear();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) Jail.release(player);
    }

    public static boolean busy(ServerPlayerEntity player) {
        return SCENES.containsKey(player.getUuid()) || Jail.isJailed(player);
    }

    public static void start(UUID id, Scene scene) {
        Scene old = SCENES.put(id, scene);
        if (old != null) old.cleanup();
    }

    public static void stop(ServerPlayerEntity player) {
        Scene scene = SCENES.remove(player.getUuid());
        if (scene != null) scene.cleanup();
    }

    public static boolean interact(ServerPlayerEntity player, Entity target) {
        Scene scene = SCENES.get(player.getUuid());
        return scene != null && scene.interact(player, target);
    }

    public static void golemKilled(ServerPlayerEntity player) {
        Memory memory = Memory.of(Util.world(player).getServer());
        memory.player(player.getUuid()).golemKills++;
        memory.markDirty();
        if (!Config.enabled("golem_trial")) return;
        GOLEM_REVENGE.put(player.getUuid(), ticks + 20 * (30 + Util.RANDOM.nextInt(60)));
        Util.say(player, "Где-то очень далеко лязгнуло железо. Кто-то это видел.", net.minecraft.util.Formatting.GRAY);
    }

    public static void tick(MinecraftServer server) {
        ticks++;
        discardOrphans();

        List<Scene> finished = new ArrayList<>();
        // Копия: сцена может изменить набор сцен во время своего тика
        for (Scene scene : new ArrayList<>(SCENES.values())) {
            if (!scene.tick(server)) finished.add(scene);
        }
        for (Scene scene : finished) {
            scene.cleanup();
            SCENES.remove(scene.playerId, scene);
        }

        Jail.tick(server);

        if (ticks % 20 != 0) return;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (player.isSpectator() || !player.isAlive() || busy(player)) continue;
            UUID id = player.getUuid();

            Long revenge = GOLEM_REVENGE.get(id);
            if (revenge != null && ticks >= revenge) {
                if (trigger(player, "golem_trial")) GOLEM_REVENGE.remove(id);
                else GOLEM_REVENGE.put(id, ticks + 200);
                continue;
            }
            if (Mafia.ready(player) && trigger(player, "animal_mafia")) continue;

            Long next = NEXT_EVENT.get(id);
            if (next == null) {
                schedule(id);
            } else if (ticks >= next) {
                triggerRandom(player);
                schedule(id);
            }
        }
    }

    private static void schedule(UUID id) {
        double min = Math.max(0.2, Config.get.minMinutesBetweenEvents);
        double max = Math.max(min, Config.get.maxMinutesBetweenEvents);
        double minutes = min + Util.RANDOM.nextDouble() * (max - min);
        NEXT_EVENT.put(id, ticks + (long) (minutes * 60 * 20));
    }

    private static void triggerRandom(ServerPlayerEntity player) {
        List<String> history = Memory.of(Util.world(player).getServer()).player(player.getUuid()).history;
        String last = history.isEmpty() ? "" : history.get(history.size() - 1);
        List<String> pool = new ArrayList<>(RANDOM_EVENTS);
        pool.removeIf(event -> !Config.enabled(event) || event.equals(last));
        // Если событие не подошло по обстановке, пробуем следующее
        while (!pool.isEmpty()) {
            if (trigger(player, pool.remove(Util.RANDOM.nextInt(pool.size())))) return;
        }
    }

    /** @return true, если событие реально началось. */
    public static boolean trigger(ServerPlayerEntity player, String event) {
        boolean started = switch (event) {
            case "animal_mafia" -> Mafia.start(player);
            case "golem_trial" -> GolemChase.start(player);
            case "chicken_rain" -> Pranks.chickenRain(player);
            case "fake_creeper" -> Pranks.fakeCreeper(player);
            case "whisper" -> Pranks.whisper(player);
            case "fake_join" -> Pranks.fakeJoin(player);
            case "talking_item" -> Pranks.talkingItem(player);
            case "tax_pig" -> TaxPig.start(player);
            case "phantoms" -> Illusions.phantoms(player);
            case "fake_ore" -> Illusions.fakeOre(player);
            case "screen_glitch" -> Fx.send(player, Fx.random(), 10);
            case "dependent_village" -> Village.makeDependent(player);
            case "secret_shop" -> Village.forceShop(player);
            case "business" -> Business.customer(player);
            case "phone_call" -> Phone.strangeCall(player);
            case "collectors" -> Chasers.start(player, false);
            case "hunters" -> Chasers.start(player, true);
            case "dealer" -> Npcs.spawn(player, false);
            case "tolik" -> Npcs.spawn(player, true);
            default -> false;
        };
        if (started) Memory.of(Util.world(player).getServer()).remember(player.getUuid(), event);
        return started;
    }

    public static long secondsToNext(ServerPlayerEntity player) {
        Long next = NEXT_EVENT.get(player.getUuid());
        return next == null ? -1 : Math.max(0, (next - ticks) / 20);
    }
}
