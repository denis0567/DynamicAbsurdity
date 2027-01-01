package ru.absurdity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

/** Свинья из налоговой требует морковь. */
public class TaxPig extends Scene {
    private MobEntity pig;
    private boolean paid;

    private TaxPig(ServerPlayerEntity player) {
        super(player);
    }

    public static boolean start(ServerPlayerEntity player) {
        BlockPos spot = Util.spotNear(player, 7);
        if (spot == null) return false;
        TaxPig scene = new TaxPig(player);
        scene.pig = Util.spawnActor(scene.world, EntityType.PIG, spot, "Инспектор Пятачкова");
        if (scene.pig == null) return false;
        scene.pig.setInvulnerable(true);
        scene.actors.add(scene.pig);
        Engine.start(player.getUuid(), scene);
        int refused = Memory.of(scene.world.getServer()).player(player.getUuid()).pigsRefused;
        Util.say(player, refused == 0
                ? "Инспектор Пятачкова: «Налог на хождение. Одна морковь»."
                : "Инспектор Пятачкова: «За вами долг. Морковь, и без фокусов».", Formatting.LIGHT_PURPLE);
        return true;
    }

    @Override
    protected boolean update(ServerPlayerEntity player) {
        if (paid) return false;
        if (age > 20 * 90) {
            Memory memory = Memory.of(world.getServer());
            memory.player(player.getUuid()).pigsRefused++;
            memory.markDirty();
            Util.say(player, "Инспектор Пятачкова: «Хорошо. Я это запомню».", Formatting.DARK_PURPLE);
            return false;
        }
        if (age % 10 == 0) pig.getNavigation().startMovingTo(player, 1.2);
        return pig.isAlive();
    }

    @Override
    public boolean interact(ServerPlayerEntity player, Entity target) {
        if (target != pig) return false;
        ItemStack stack = player.getMainHandStack();
        if (!stack.isOf(Items.CARROT)) {
            Util.say(player, "Инспектор Пятачкова смотрит на это без интереса. Ей нужна морковь.", Formatting.GRAY);
            return true;
        }
        stack.decrement(1);
        paid = true;
        Memory memory = Memory.of(world.getServer());
        memory.player(player.getUuid()).pigsRefused = 0;
        memory.markDirty();
        player.giveItemStack(new ItemStack(Items.EMERALD));
        Util.say(player, "Инспектор Пятачкова: «Оплачено. Вот вам кэшбэк».", Formatting.GREEN);
        return true;
    }
}
