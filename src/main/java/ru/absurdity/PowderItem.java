package ru.absurdity;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

/** Волшебный порошок: срабатывает по правой кнопке. */
public class PowderItem extends Item {
    private final Powders.Kind kind;

    public PowderItem(Settings settings, Powders.Kind kind) {
        super(settings);
        this.kind = kind;
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof ServerPlayerEntity player) {
            ItemStack stack = player.getStackInHand(hand);
            // Во время суда порошки не работают
            if (Jail.isJailed(player)) return ActionResult.FAIL;
            Powders.activate(player, kind);
            stack.decrementUnlessCreative(1, player);
        }
        return ActionResult.SUCCESS;
    }
}
