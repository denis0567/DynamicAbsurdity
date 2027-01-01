package ru.absurdity;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** config/dynamic_absurdity.json */
public class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config get = new Config();

    public double minMinutesBetweenEvents = 6;
    public double maxMinutesBetweenEvents = 14;
    public double bedEscapeChance = 0.25;
    public int mafiaKillThreshold = 8;
    public Map<String, Boolean> events = new LinkedHashMap<>();

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("dynamic_absurdity.json");
        Config loaded = null;
        boolean broken = false;
        try {
            if (Files.exists(path)) loaded = GSON.fromJson(Files.readString(path), Config.class);
        } catch (IOException | RuntimeException e) {
            broken = true;
            System.err.println("[Absurdity] Конфиг не читается, беру значения по умолчанию: " + e);
        }
        get = loaded != null ? loaded : new Config();
        if (get.events == null) get.events = new LinkedHashMap<>();
        for (String id : Engine.EVENT_IDS) get.events.putIfAbsent(id, true);
        // Сломанный файл не перезаписываем, чтобы не потерять настройки
        if (broken) return;
        try {
            Files.writeString(path, GSON.toJson(get));
        } catch (IOException e) {
            System.err.println("[Absurdity] Не удалось сохранить конфиг: " + e);
        }
    }

    public static boolean enabled(String id) {
        return get.events.getOrDefault(id, true);
    }
}
