package ru.absurdity;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

/** Короткие персональные розыгрыши: их видит и слышит только жертва. */
public final class Pranks {
    private Pranks() {}

    public static boolean chickenRain(ServerPlayerEntity player) {
        return ChickenRain.start(player);
    }

    public static boolean fakeCreeper(ServerPlayerEntity player) {
        Vec3d look = player.getRotationVector();
        Util.sound(player, SoundEvents.ENTITY_CREEPER_PRIMED,
                player.getX() - look.x * 2, player.getY(), player.getZ() - look.z * 2, 1.0f);
        return true;
    }

    public static boolean whisper(ServerPlayerEntity player) {
        Memory.Player data = Memory.of(Util.world(player).getServer()).player(player.getUuid());
        String text;
        if (data.golemKills > 0 && Util.RANDOM.nextBoolean()) {
            text = "мы помним голема";
        } else if (data.totalAnimalKills > 0 && Util.RANDOM.nextBoolean()) {
            text = "их было " + data.totalAnimalKills + ". у всех были имена";
        } else if (data.bedBetrayals > 0 && Util.RANDOM.nextBoolean()) {
            text = "кровать просила передать, что дело в тебе";
        } else {
            text = Util.pick("ты выключил печку?", "не оборачивайся. шутка. обернись",
                    "под тобой что-то есть. это земля", "кто-то переставил твой сундук. или нет");
        }
        player.sendMessage(Text.literal("??? шепчет вам: " + text).formatted(Formatting.GRAY, Formatting.ITALIC), false);
        Util.sound(player, SoundEvents.ENTITY_ENDERMAN_STARE, player.getX(), player.getY(), player.getZ(), 0.5f);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 60, 0));
        return true;
    }

    public static boolean fakeJoin(ServerPlayerEntity player) {
        String name = Util.pick("Herobrine", "Твоя_Совесть", "Налоговая", "Голем_Олег");
        Util.say(player, name + " присоединился к игре", Formatting.YELLOW);
        Util.say(player, "<" + name + "> " + Util.pick("я за тобой", "красивый дом. был", "не та деревня, извините"),
                Formatting.WHITE);
        return true;
    }

    public static boolean talkingItem(ServerPlayerEntity player) {
        ItemStack stack = player.getMainHandStack();
        if (stack.isEmpty()) return false;
        String phrase = Util.pick("«Положи меня. Я устал».", "«У меня тоже есть чувства».",
                "«Ты держишь меня вверх ногами».", "«В сундуке мне было лучше».");
        player.sendMessage(Text.literal("").append(stack.getName()).append(": " + phrase).formatted(Formatting.AQUA), false);
        Util.sound(player, SoundEvents.ENTITY_VILLAGER_NO, player.getX(), player.getY(), player.getZ(), 1.6f);
        return true;
    }
}
