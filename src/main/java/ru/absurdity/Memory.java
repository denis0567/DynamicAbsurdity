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
        public int account;
        public int bizType = -1;
        public int bizLevel;
        public int bizTill;
        public boolean bizBroken;
        public boolean bizPlaced;
        public int bizX, bizY, bizZ;
        public String bizFacing = "north";
        public int bizStock;
        public int bizPrice = 1;
        public List<String> bizStaff = new ArrayList<>();
        public int bizDayTicks;
        public int bizSales;
        public int bizRevenue;
        public int bizLastRevenue;
        public int bizLastCosts;
        public boolean house;
        public int houseX, houseY, houseZ;
        public String houseFacing = "north";
        public boolean phoneGiven;
        public List<String> inbox = new ArrayList<>();
        public List<String> history = new ArrayList<>();
        public JailRecord jail;
    }

    public static class JailRecord {
        public double x, y, z;
        public int cellX, cellY, cellZ;
    }

    private static class Data {
        Map<String, Player> players = new HashMap<>();
        List<String> board = new ArrayList<>();
        List<Village.Record> villages = new ArrayList<>();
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

    /** Строка в NBT не длиннее 65535 байт, поэтому режем на части. "json" читается из старых миров. */
    private static final Codec<Memory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("json", "{}").forGetter((Memory m) -> "{}"),
            Codec.STRING.listOf().optionalFieldOf("parts", List.of()).forGetter((Memory m) -> m.parts())
    ).apply(instance, (old, parts) -> fromJson(parts.isEmpty() ? old : String.join("", parts))));

    private List<String> parts() {
        String json = GSON.toJson(data);
        List<String> result = new ArrayList<>();
        for (int i = 0; i < json.length(); i += 16000) {
            result.add(json.substring(i, Math.min(json.length(), i + 16000)));
        }
        return result;
    }

    private static final PersistentStateType<Memory> TYPE = new PersistentStateType<>(
            "dynamic_absurdity", () -> new Memory(new Data()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    public static Memory of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    public List<String> board() {
        if (data.board == null) data.board = new ArrayList<>();
        return data.board;
    }

    public List<Village.Record> villages() {
        if (data.villages == null) data.villages = new ArrayList<>();
        return data.villages;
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
