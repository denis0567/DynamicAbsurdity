package ru.absurdity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/** Гена и Толик: стоят на месте, смотрят на игрока. Торговое окно досталось от торговца. */
public class NpcEntity extends WanderingTraderEntity {
    public static EntityType<NpcEntity> DEALER;
    public static EntityType<NpcEntity> BOSS;

    public NpcEntity(EntityType<? extends NpcEntity> type, World world) {
        super(type, world);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new LookAtEntityGoal(this, PlayerEntity.class, 10.0f));
    }

    public static void register() {
        DEALER = type("dealer");
        BOSS = type("boss");
    }

    private static EntityType<NpcEntity> type(String name) {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE,
                Identifier.of("dynamic_absurdity", name));
        EntityType<NpcEntity> type = EntityType.Builder.<NpcEntity>create(NpcEntity::new, SpawnGroup.MISC)
                .dimensions(0.6f, 1.95f)
                .maxTrackingRange(10)
                .build(key);
        return Registry.register(Registries.ENTITY_TYPE, key, type);
    }
}
