package ru.absurdity.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.Identifier;
import ru.absurdity.mixin.client.GameRendererAccessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Состояние искажений на этом клиенте. */
public final class ScreenFx {
    private static final String NAMESPACE = "dynamic_absurdity";
    private static int level = 2;
    private static String effect = "";
    private static int left;
    private static int age;
    private static int photoIn;

    private ScreenFx() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("dynamic_absurdity_fx.txt");
    }

    public static void load() {
        try {
            if (Files.exists(file())) {
                level = Math.max(0, Math.min(2, Integer.parseInt(Files.readString(file()).trim())));
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("[Absurdity] Не прочитана настройка искажений: " + e);
        }
    }

    public static int level() {
        return level;
    }

    public static void setLevel(int value) {
        level = value;
        try {
            Files.writeString(file(), Integer.toString(value));
        } catch (IOException e) {
            System.err.println("[Absurdity] Не сохранена настройка искажений: " + e);
        }
    }

    public static void start(String name, int ticks) {
        effect = name;
        left = ticks;
        age = 0;
    }

    public static void stop() {
        left = 0;
    }

    /** Снимок через полсекунды: экран телефона уже закрыт, гость уже появился. */
    public static void takePhoto() {
        photoIn = 12;
    }

    public static void tick(MinecraftClient client) {
        if (client.isPaused()) return;
        if (photoIn > 0 && --photoIn == 0) {
            ScreenshotRecorder.saveScreenshot(client.runDirectory, client.getFramebuffer(), message -> client.execute(() -> {
                if (client.player != null) client.player.sendMessage(message, false);
            }));
        }
        if (left > 0) {
            left--;
            age++;
        }
        Identifier current = client.gameRenderer.getPostProcessorId();
        boolean ours = current != null && current.getNamespace().equals(NAMESPACE);
        if (left > 0 && level > 0 && client.world != null) {
            Identifier wanted = Identifier.of(NAMESPACE, level == 1 ? effect + "_weak" : effect);
            if (!wanted.equals(current)) {
                ((GameRendererAccessor) client.gameRenderer).absurd$setPostProcessor(wanted);
            }
        } else if (ours) {
            client.gameRenderer.clearPostProcessor();
        }
    }

    /** 0..1: плавное появление и затухание, с учётом настройки. */
    public static float strength() {
        if (left <= 0 || level == 0) return 0;
        float fade = Math.min(1f, Math.min(age, left) / 40f);
        return fade * (level == 1 ? 0.45f : 1f);
    }

    public static float time() {
        return age / 20f;
    }
}
