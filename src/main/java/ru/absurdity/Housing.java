package ru.absurdity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Готовый домик 5x5. Ставится только в пустой воздух на ровной земле. */
public final class Housing {
    public static final int PRICE = 500;
    public static final int TAXI = 15;

    private Housing() {}

    /** Все блоки дома по порядку установки. front смотрит от игрока внутрь дома. */
    private static Map<BlockPos, BlockState> blueprint(BlockPos door, Direction front) {
        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        Direction side = front.rotateYClockwise();
        for (int depth = 0; depth < 5; depth++) {
            for (int across = -2; across <= 2; across++) {
                BlockPos floor = door.offset(front, depth).offset(side, across);
                boolean edge = depth == 0 || depth == 4 || Math.abs(across) == 2;
                boolean corner = (depth == 0 || depth == 4) && Math.abs(across) == 2;
                plan.put(floor, Blocks.SPRUCE_PLANKS.getDefaultState());
                if (edge) {
                    for (int y = 1; y <= 3; y++) {
                        boolean window = y == 2 && !corner && (across == 0 && depth == 4 || depth == 2);
                        if (depth == 0 && across == 0 && y <= 2) continue; // дверной проём
                        Block block = corner ? Blocks.OAK_LOG : window ? Blocks.GLASS : Blocks.OAK_PLANKS;
                        plan.put(floor.up(y), block.getDefaultState());
                    }
                }
                plan.put(floor.up(4), Blocks.SPRUCE_PLANKS.getDefaultState());
            }
        }
        BlockState doorState = Blocks.OAK_DOOR.getDefaultState().with(DoorBlock.FACING, front);
        plan.put(door.up(1), doorState.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        plan.put(door.up(2), doorState.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        plan.put(door.offset(front, 3).offset(side, -1).up(), Blocks.CRAFTING_TABLE.getDefaultState());
        plan.put(door.offset(front, 3).offset(side, 1).up(), Blocks.LANTERN.getDefaultState());
        return plan;
    }

    private static boolean fail(ServerPlayerEntity player, String text) {
        Util.say(player, text, Formatting.GRAY);
        return false;
    }

    public static boolean buy(ServerPlayerEntity player) {
        if (!Phone.check(player)) return false;
        ServerWorld world = Util.world(player);
        Memory memory = Memory.of(world.getServer());
        Memory.Player data = memory.player(player.getUuid());
        if (data.house) return fail(player, "Дом у тебя уже есть.");
        if (!world.getRegistryKey().equals(World.OVERWORLD)) return fail(player, "Здесь не строят.");
        if (data.account < PRICE) return fail(player, "Дом стоит " + PRICE + " монет на счёте.");

        Direction front = player.getHorizontalFacing();
        BlockPos door = player.getBlockPos().offset(front, 2);
        Map<BlockPos, BlockState> plan = blueprint(door, front);
        Direction side = front.rotateYClockwise();
        for (int depth = 0; depth < 5; depth++) {
            for (int across = -2; across <= 2; across++) {
                BlockPos floor = door.offset(front, depth).offset(side, across);
                if (!world.getBlockState(floor.down()).isSideSolidFullSquare(world, floor.down(), Direction.UP)) {
                    return fail(player, "Нужна ровная земля 5×5 перед тобой.");
                }
                for (int y = 0; y <= 4; y++) {
                    if (!Util.isEmpty(world, floor.up(y))) {
                        return fail(player, "Место занято. Чужое мы не сносим: расчисти 5×5 перед собой.");
                    }
                }
            }
        }
        data.account -= PRICE;
        data.house = true;
        data.houseX = door.getX();
        data.houseY = door.getY();
        data.houseZ = door.getZ();
        data.houseFacing = front.asString();
        memory.markDirty();
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        plan.forEach((pos, state) -> world.setBlockState(pos, state, flags));
        Phone.sms(player, "Риелтор", "дом ваш. привидения в стоимость не входят, это бонус");
        Phone.send(player, false);
        return true;
    }

    /** Продажа за полцены. Убирается только то, что осталось от проданного дома. */
    public static boolean sell(ServerPlayerEntity player) {
        if (!Phone.check(player)) return false;
        ServerWorld world = Util.world(player);
        Memory memory = Memory.of(world.getServer());
        Memory.Player data = memory.player(player.getUuid());
        if (!data.house) return fail(player, "Продавать нечего.");
        BlockPos door = new BlockPos(data.houseX, data.houseY, data.houseZ);
        if (!world.getRegistryKey().equals(World.OVERWORLD) || !player.getBlockPos().isWithinDistance(door, 24)) {
            return fail(player, "Подойди к дому: " + data.houseX + " " + data.houseY + " " + data.houseZ);
        }
        Direction front = Direction.byId(data.houseFacing);
        if (front == null) return fail(player, "Документы на дом испорчены.");
        Map<BlockPos, BlockState> plan = blueprint(door, front);
        long intact = plan.entrySet().stream()
                .filter(e -> world.getBlockState(e.getKey()).isOf(e.getValue().getBlock())).count();
        // Иначе можно разобрать дом на доски и всё равно получить деньги
        if (intact < plan.size() * 8 / 10) return fail(player, "Дом слишком разобран, никто не купит.");
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        plan.forEach((pos, state) -> {
            if (world.getBlockState(pos).isOf(state.getBlock())) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), flags);
            }
        });
        data.house = false;
        data.account += PRICE / 2;
        memory.markDirty();
        Phone.sms(player, "Риелтор", "дом продан, " + PRICE / 2 + " на счёте. деньги не пахнут, дом пах");
        Phone.send(player, false);
        return true;
    }

    public static boolean taxi(ServerPlayerEntity player) {
        if (!Phone.check(player)) return false;
        Memory memory = Memory.of(Util.world(player).getServer());
        Memory.Player data = memory.player(player.getUuid());
        if (!data.house) return fail(player, "Таксисту некуда ехать: дома нет.");
        if (data.wanted > 0 || Engine.busy(player)) return fail(player, "Таксист видит, что у тебя проблемы, и уехал.");
        Direction front = Direction.byId(data.houseFacing);
        if (front == null) return fail(player, "Таксист не понял адрес.");
        if (data.account < TAXI) return fail(player, "Такси стоит " + TAXI + " монет на счёте.");
        ServerWorld home = Util.world(player).getServer().getOverworld();
        BlockPos inside = new BlockPos(data.houseX, data.houseY + 1, data.houseZ).offset(front, 2);
        // Чтобы не замуровать игрока, если внутри что-то построили
        if (!Util.isEmpty(home, inside) || !Util.isEmpty(home, inside.up())) {
            return fail(player, "Внутри дома завалено, такси не поедет.");
        }
        data.account -= TAXI;
        memory.markDirty();
        player.stopRiding();
        player.teleport(home, inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5, Set.of(),
                player.getYaw(), 0, true);
        Util.say(player, "Таксист: «С вас пять звёзд».", Formatting.YELLOW);
        return true;
    }
}
