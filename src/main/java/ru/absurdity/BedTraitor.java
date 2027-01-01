package ru.absurdity;

import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/** Кровать отползает, когда на неё пытаются лечь. */
public final class BedTraitor {
    private BedTraitor() {}

    public static boolean tryEscape(ServerPlayerEntity player, BlockPos clicked) {
        ServerWorld world = Util.world(player);
        // Только ночью в обычном мире: в Нижнем мире кровать взрывается сама
        if (!world.getRegistryKey().equals(World.OVERWORLD) || !world.isNight() || player.isSneaking()) return false;
        BlockState state = world.getBlockState(clicked);
        if (!(state.getBlock() instanceof BedBlock) || state.get(BedBlock.OCCUPIED)) return false;
        if (!Config.enabled("bed_traitor") || Util.RANDOM.nextDouble() >= Config.get.bedEscapeChance) return false;

        Direction facing = state.get(HorizontalFacingBlock.FACING);
        BlockPos foot = state.get(BedBlock.PART) == BedPart.FOOT ? clicked : clicked.offset(facing.getOpposite());
        BlockPos head = foot.offset(facing);
        BlockState footState = world.getBlockState(foot);
        BlockState headState = world.getBlockState(head);
        if (!(footState.getBlock() instanceof BedBlock) || !(headState.getBlock() instanceof BedBlock)) return false;

        for (int distance = 4; distance >= 2; distance--) {
            for (Direction direction : Direction.Type.HORIZONTAL) {
                BlockPos newFoot = foot.offset(direction, distance);
                BlockPos newHead = newFoot.offset(facing);
                if (!fits(world, newFoot) || !fits(world, newHead)) continue;

                // Без обновления соседей при удалении, иначе половинки выпадут предметом
                int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
                world.setBlockState(head, Blocks.AIR.getDefaultState(), flags);
                world.setBlockState(foot, Blocks.AIR.getDefaultState(), flags);
                world.setBlockState(newFoot, footState, flags);
                world.setBlockState(newHead, headState, flags);

                Memory memory = Memory.of(world.getServer());
                int times = ++memory.player(player.getUuid()).bedBetrayals;
                memory.remember(player.getUuid(), "bed_traitor");
                Util.sound(player, SoundEvents.ENTITY_WITCH_CELEBRATE, newFoot.getX(), newFoot.getY(), newFoot.getZ(), 1.4f);
                Util.say(player, times == 1
                        ? "Кровать отодвинулась. Ей нужно личное пространство."
                        : "Кровать снова сбежала. Это уже " + times + "-й раз, она не передумает.", Formatting.LIGHT_PURPLE);
                return true;
            }
        }
        return false;
    }

    private static boolean fits(ServerWorld world, BlockPos pos) {
        return Util.isEmpty(world, pos)
                && world.getBlockState(pos.down()).isSideSolidFullSquare(world, pos.down(), Direction.UP);
    }
}
