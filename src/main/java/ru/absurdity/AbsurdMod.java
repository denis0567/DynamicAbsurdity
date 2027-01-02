package ru.absurdity;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

public class AbsurdMod implements ModInitializer {
    @Override
    public void onInitialize() {
        Config.load();
        Powders.register();
        Fx.register();
        Phone.register();
        NpcEntity.register();
        FabricDefaultAttributeRegistry.register(NpcEntity.DEALER, MobEntity.createMobAttributes());
        FabricDefaultAttributeRegistry.register(NpcEntity.BOSS, MobEntity.createMobAttributes());

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Engine.tick(server);
            Powders.tick(server);
            Sofa.tick(server);
            Illusions.tick(server);
            Npcs.tick(server);
            Boss.tick(server);
            Wanted.tick(server);
            Phone.tick(server);
            Business.tick(server);
            Village.tick(server);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Engine.reset();
            Powders.clear();
            Sofa.clear();
            Illusions.clear();
            Npcs.clear();
            Wanted.clear();
            Business.clear();
            Village.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Engine.stopAll(server);
            Phone.stop(server);
            Sofa.clear();
            Powders.clear();
            Illusions.clear();
            Npcs.clear();
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> Engine.actorLoaded(entity));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Jail.onJoin(handler.player);
            // Первый вход: выдаём смартфон
            Memory memory = Memory.of(server);
            Memory.Player data = memory.player(handler.player.getUuid());
            if (!data.phoneGiven) {
                data.phoneGiven = true;
                memory.markDirty();
                handler.player.getInventory().offerOrDrop(new ItemStack(Phone.ITEM));
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(source.getAttacker() instanceof ServerPlayerEntity player)) return;
            // Актёры сцен не считаются за обычных животных и големов
            if (entity.getCommandTags().contains(Util.TAG)) return;
            if (entity instanceof HostileEntity && Util.RANDOM.nextFloat() < 0.35f) {
                Money.give(player, 1 + Util.RANDOM.nextInt(3));
            }
            if (entity instanceof VillagerEntity || entity instanceof WanderingTraderEntity) Wanted.crime(player);
            else if (entity instanceof IronGolemEntity) Engine.golemKilled(player);
            else if (entity instanceof AnimalEntity) Mafia.animalKilled(player);
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayerEntity player && Jail.isJailed(player)));

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp) || sp.isSpectator()) {
                return ActionResult.PASS;
            }
            return BedTraitor.tryEscape(sp, hit.getBlockPos()) ? ActionResult.SUCCESS : ActionResult.PASS;
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp) || sp.isSpectator()) {
                return ActionResult.PASS;
            }
            return Npcs.interact(sp, entity) || Engine.interact(sp, entity) ? ActionResult.SUCCESS : ActionResult.PASS;
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> Commands.register(dispatcher));
    }
}
