package ru.absurdity;

import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Всё, что мир помнит об игроках. Сохраняется вместе с миром. */
public class Memory extends PersistentState {
    private static final Gson GSON = new Gson();

    public static class Player {
        public int animalKills;
        public int totalAnimalKills;
        public int golemKills;
        public int bedBetrayals;
        public int arrests;
        public int pigsRefused;
        public int debt;
        public long due;
        public boolean reminded;
        public int job = -1;
        public int wanted;
        public int reputation;
        public List<String> history = new ArrayList<>();
        public JailRecord jail;
    }

    public static class JailRecord {
        public double x, y, z;
        public int cellX, cellY, cellZ;
    }

    private static class Data {
        Map<String, Player> players = new HashMap<>();
    }

    private final Data data;

    private Memory(Data data) {
        this.data = data;
    }

    private static Memory fromJson(String json) {
        Data data = null;
        try {
            data = GSON.fromJson(json, Data.class);
        } catch (RuntimeException e) {
            System.err.println("[Absurdity] Повреждённые данные, начинаю заново: " + e);
        }
        if (data == null || data.players == null) data = new Data();
        return new Memory(data);
    }

    private static final Codec<Memory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("json", "{}").forGetter((Memory m) -> GSON.toJson(m.data))
    ).apply(instance, Memory::fromJson));

    private static final PersistentStateType<Memory> TYPE = new PersistentStateType<>(
            "dynamic_absurdity", () -> new Memory(new Data()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    public static Memory of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    /** После любого изменения вызывай markDirty(). */
    public Player player(UUID id) {
        return data.players.computeIfAbsent(id.toString(), k -> new Player());
    }

    public void remember(UUID id, String event) {
        List<String> history = player(id).history;
        history.add(event);
        while (history.size() > 10) history.remove(0);
        markDirty();
    }
}
