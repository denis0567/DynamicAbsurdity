package ru.absurdity;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Камера в небе и абсурдный суд из трёх вопросов. */
public final class Jail {
    private static final String[][] QUESTIONS = {
            {"Где вы были, когда голем умер?", "Рядом с големом", "Нигде", "Я и есть голем"},
            {"Признаёте ли вы, что кирпич тоже человек?", "Признаю", "Только по четвергам", "Требую адвоката-кирпича"},
            {"Ваше последнее слово?", "Картошка", "Я больше так не буду", "Буду"},
    };

    private static class Trial {
        int question;
        int age;
    }

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();

    private Jail() {}

    public static boolean isJailed(ServerPlayerEntity player) {
        return TRIALS.containsKey(player.getUuid());
    }

    public static boolean arrest(ServerPlayerEntity player) {
        ServerWorld world = Util.world(player);
        BlockPos center = new BlockPos(player.getBlockPos().getX(), world.getTopYInclusive() - 20, player.getBlockPos().getZ());
        // Строим только в пустом воздухе, чтобы не задеть чужие постройки
        for (BlockPos pos : BlockPos.iterate(center.add(-2, -1, -2), center.add(2, 3, 2))) {
            if (!Util.isEmpty(world, pos)) return false;
        }

        Memory memory = Memory.of(world.getServer());
        Memory.Player data = memory.player(player.getUuid());
        Memory.JailRecord record = new Memory.JailRecord();
        record.x = player.getX();
        record.y = player.getY();
        record.z = player.getZ();
        record.cellX = center.getX();
        record.cellY = center.getY();
        record.cellZ = center.getZ();
        data.jail = record;
        data.arrests++;
        memory.markDirty();

        build(world, center, true);
        player.stopRiding();
        player.teleport(world, center.getX() + 0.5, center.getY(), center.getZ() + 0.5, Set.of(), 0, 0, true);
        TRIALS.put(player.getUuid(), new Trial());
        Util.say(player, "Вы арестованы по статье 14: «Неуважение к железу».", Formatting.RED);
        ask(player, 0);
        return true;
    }

    private static void build(ServerWorld world, BlockPos center, boolean place) {
        for (int x = -2; x <= 2; x++) {
            for (int y = -1; y <= 3; y++) {
                for (int z = -2; z <= 2; z++) {
                    boolean shell = Math.abs(x) == 2 || Math.abs(z) == 2 || y == -1 || y == 3;
                    if (!shell) continue;
                    BlockPos pos = center.add(x, y, z);
                    boolean window = z == 2 && Math.abs(x) < 2 && y >= 0 && y < 3;
                    Block block = window ? Blocks.BARRIER : Blocks.BEDROCK;
                    if (place) {
                        world.setBlockState(pos, block.getDefaultState());
                    } else if (world.getBlockState(pos).isOf(block)) {
                        world.setBlockState(pos, Blocks.AIR.getDefaultState());
                    }
                }
            }
        }
    }

    private static void ask(ServerPlayerEntity player, int index) {
        String[] question = QUESTIONS[index];
        Util.say(player, "Судья: «" + question[0] + "»", Formatting.GOLD);
        for (int i = 1; i < question.length; i++) {
            String command = "/absurd plead " + i;
            MutableText line = Text.literal("  [" + i + "] " + question[i])
                    .styled(style -> style.withColor(Formatting.AQUA).withClickEvent(new ClickEvent.RunCommand(command)));
            player.sendMessage(line, false);
        }
    }

    public static boolean plead(ServerPlayerEntity player, int answer) {
        Trial trial = TRIALS.get(player.getUuid());
        if (trial == null) return false;
        Util.say(player, Util.pick("Судья записал это на лопухе.", "Присяжные-куры возмущены.",
                "В зале кто-то заплакал. Это судья.", "Прокурор требует ещё одну картошку."), Formatting.GRAY);
        trial.question++;
        if (trial.question < QUESTIONS.length) {
            ask(player, trial.question);
        } else {
            Util.say(player, "Приговор: виновен. Наказание: идти домой и подумать.", Formatting.GOLD);
            Memory memory = Memory.of(Util.world(player).getServer());
            memory.player(player.getUuid()).wanted = 0;
            memory.markDirty();
            release(player);
            player.giveItemStack(new ItemStack(Items.POTATO));
        }
        return true;
    }

    public static void release(ServerPlayerEntity player) {
        TRIALS.remove(player.getUuid());
        ServerWorld world = Util.world(player).getServer().getOverworld();
        Memory memory = Memory.of(world.getServer());
        Memory.Player data = memory.player(player.getUuid());
        Memory.JailRecord record = data.jail;
        if (record == null) return;
        // Мёртвого не телепортируем: он возродится обычным образом
        if (player.isAlive()) {
            player.teleport(world, record.x, record.y, record.z, Set.of(), player.getYaw(), player.getPitch(), true);
            player.fallDistance = 0;
        }
        build(world, new BlockPos(record.cellX, record.cellY, record.cellZ), false);
        data.jail = null;
        memory.markDirty();
    }

    /** Если игрок вышел или сервер упал во время суда, выпускаем при входе. */
    public static void onJoin(ServerPlayerEntity player) {
        TRIALS.remove(player.getUuid());
        release(player);
    }

    public static void tick(MinecraftServer server) {
        for (UUID id : TRIALS.keySet().toArray(new UUID[0])) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player == null) continue;
            Trial trial = TRIALS.get(id);
            Memory.JailRecord record = Memory.of(server).player(id).jail;
            if (record == null) {
                TRIALS.remove(id);
                continue;
            }
            if (!player.isAlive()) {
                release(player);
            } else if (++trial.age > 20 * 180) {
                Util.say(player, "Судья ушёл на обед. Вас выпустили по забывчивости.", Formatting.GRAY);
                release(player);
            } else if (trial.age % 20 == 0 && (Util.world(player) != server.getOverworld()
                    || player.squaredDistanceTo(record.cellX + 0.5, record.cellY, record.cellZ + 0.5) > 36)) {
                Util.say(player, "Побег не засчитан.", Formatting.RED);
                player.teleport(server.getOverworld(), record.cellX + 0.5, record.cellY, record.cellZ + 0.5,
                        Set.of(), 0, 0, true);
            }
        }
    }
}
