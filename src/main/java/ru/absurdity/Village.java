package ru.absurdity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.village.TradeOfferList;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Деревни: зависимые (грязь, бездельники, ссоры) и тайные лавки в подвалах обычных домиков. */
public final class Village {
    /** Сохраняется вместе с миром. */
    public static class Record {
        public int x, y, z;
        public boolean dependent;
        public boolean littered;
        public boolean wantsShop;
        public int tries;
        public boolean shop;
        public int shopX, shopY, shopZ;
        public int shopKind;
        public String owner = "";
        public long restockDay;
        public Set<String> hinted = new HashSet<>();
        public Set<String> found = new HashSet<>();
    }

    private static final String OWNER_TAG = "absurd_secret";
    private static final String[] VILLAGES = {"Грязные Пруды", "Нижние Долги", "Кривой Угол", "Мутные Выселки"};
    private static final String[] OWNERS = {"Тётя Люся", "Антиквар Аркадий", "Профессор Шпрот"};
    private static final String[][] FIGHTS = {
            {"Это мой куст!", "Был твой!"},
            {"Ты должен мне полморковки.", "Это была четверть!"},
            {"Кто вылил суп в колодец?", "Теперь это суповой колодец."},
            {"Хватит храпеть у меня под окном!", "Это не окно, это моя кровать."}};

    private static class Fight {
        UUID first, second;
        String[] lines;
        BlockPos village;
        int left = 300;
    }

    private static final Map<UUID, Integer> LOAFERS = new HashMap<>();
    private static final Map<UUID, Integer> TOLIK_COOLDOWN = new HashMap<>();
    private static final Set<UUID> INSIDE = new HashSet<>();
    private static Fight fight;

    private Village() {}

    public static void clear() {
        LOAFERS.clear();
        TOLIK_COOLDOWN.clear();
        INSIDE.clear();
        fight = null;
    }

    private static List<VillagerEntity> villagers(ServerWorld world, BlockPos center, int radius) {
        return world.getEntitiesByClass(VillagerEntity.class, new Box(center).expand(radius, 16, radius),
                v -> v.isAlive() && !v.isBaby() && !v.getCommandTags().contains("absurd_staff"));
    }

    private static BlockPos center(Record record) {
        return new BlockPos(record.x, record.y, record.z);
    }

    /** Деревня возле игрока: известная или только что замеченная. */
    private static Record find(ServerPlayerEntity player, Memory memory, int minimum) {
        BlockPos pos = player.getBlockPos();
        for (Record record : memory.villages()) {
            long dx = record.x - pos.getX();
            long dz = record.z - pos.getZ();
            if (dx * dx + dz * dz < 96 * 96) return record;
        }
        List<VillagerEntity> near = villagers(Util.world(player), pos, 48);
        if (near.size() < minimum) return null;
        Record record = new Record();
        record.x = (int) near.stream().mapToDouble(Entity::getX).average().orElse(pos.getX());
        record.y = (int) near.stream().mapToDouble(Entity::getY).average().orElse(pos.getY());
        record.z = (int) near.stream().mapToDouble(Entity::getZ).average().orElse(pos.getZ());
        record.dependent = Config.enabled("dependent_village") && Util.RANDOM.nextInt(100) < 30;
        record.wantsShop = record.dependent || Util.RANDOM.nextInt(100) < 50;
        record.shopKind = Util.RANDOM.nextInt(OWNERS.length);
        memory.villages().add(record);
        memory.markDirty();
        return record;
    }

    public static boolean makeDependent(ServerPlayerEntity player) {
        if (!Util.world(player).getRegistryKey().equals(World.OVERWORLD)) return false;
        Memory memory = Memory.of(Util.world(player).getServer());
        Record record = find(player, memory, 2);
        if (record == null) return false;
        record.dependent = true;
        record.littered = false;
        INSIDE.remove(player.getUuid());
        memory.markDirty();
        return true;
    }

    public static boolean forceShop(ServerPlayerEntity player) {
        if (!Util.world(player).getRegistryKey().equals(World.OVERWORLD)) return false;
        Memory memory = Memory.of(Util.world(player).getServer());
        Record record = find(player, memory, 2);
        if (record == null) return false;
        for (int i = 0; i < 200 && !record.shop; i++) tryBuild(Util.world(player), memory, record);
        if (!record.shop) {
            Util.say(player, "Не нашлось ровного нетронутого места для домика.", Formatting.GRAY);
            return false;
        }
        Util.say(player, "Тайная лавка: " + record.shopX + " " + record.shopY + " " + record.shopZ,
                Formatting.GRAY);
        return true;
    }

    // ---------- тайная лавка ----------

    private static BlockPos at(BlockPos origin, Direction front, int depth, int across, int y) {
        return origin.offset(front, depth).offset(front.rotateYClockwise(), across).up(y);
    }

    private static boolean natural(BlockState state) {
        Block[] blocks = {Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.ROOTED_DIRT,
                Blocks.STONE, Blocks.ANDESITE, Blocks.GRANITE, Blocks.DIORITE, Blocks.DEEPSLATE, Blocks.TUFF,
                Blocks.GRAVEL, Blocks.SAND, Blocks.SANDSTONE, Blocks.CLAY, Blocks.CALCITE, Blocks.COAL_ORE,
                Blocks.IRON_ORE, Blocks.COPPER_ORE};
        for (Block block : blocks) {
            if (state.isOf(block)) return true;
        }
        return false;
    }

    /** Снаружи только пустота и трава, под домом только природная земля. Чужое не трогаем. */
    private static boolean suitable(ServerWorld world, BlockPos origin, Direction front) {
        for (int depth = -1; depth <= 5; depth++) {
            for (int across = -3; across <= 3; across++) {
                boolean footprint = depth >= 0 && depth <= 4 && Math.abs(across) <= 2;
                for (int y = 0; y <= 4; y++) {
                    BlockPos pos = at(origin, front, depth, across, y);
                    if (!world.isPosLoaded(pos)) return false;
                    BlockState state = world.getBlockState(pos);
                    if (!state.getFluidState().isEmpty() || !(state.isAir() || state.isReplaceable())) return false;
                }
                if (!footprint) continue;
                for (int y = -6; y <= -1; y++) {
                    if (!natural(world.getBlockState(at(origin, front, depth, across, y)))) return false;
                }
            }
        }
        return world.getPlayers().stream().noneMatch(p -> p.getBlockPos().isWithinDistance(origin, 8));
    }

    private static void tryBuild(ServerWorld world, Memory memory, Record record) {
        double angle = Util.RANDOM.nextDouble() * Math.PI * 2;
        int distance = 6 + Util.RANDOM.nextInt(36);
        int x = record.x + (int) (Math.cos(angle) * distance);
        int z = record.z + (int) (Math.sin(angle) * distance);
        Direction front = new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}
                [Util.RANDOM.nextInt(4)];
        for (int dy = 8; dy >= -8; dy--) {
            BlockPos origin = new BlockPos(x, record.y + dy, z);
            if (!world.isPosLoaded(origin)) return;
            if (!natural(world.getBlockState(origin.down()))) continue;
            if (suitable(world, origin, front)) build(world, memory, record, origin, front);
            return;
        }
    }

    private static Map<BlockPos, BlockState> blueprint(BlockPos origin, Direction front, int kind) {
        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        for (int depth = 0; depth <= 4; depth++) {
            for (int across = -2; across <= 2; across++) {
                boolean edge = depth == 0 || depth == 4 || Math.abs(across) == 2;
                boolean corner = (depth == 0 || depth == 4) && Math.abs(across) == 2;
                // Подвал: пол, стены и потолок
                for (int y = -6; y <= -2; y++) {
                    boolean inner = !edge && y >= -5 && y <= -3;
                    plan.put(at(origin, front, depth, across, y), inner
                            ? Blocks.AIR.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState());
                }
                // Обычный с виду домик
                plan.put(at(origin, front, depth, across, -1), Blocks.SPRUCE_PLANKS.getDefaultState());
                for (int y = 0; y <= 2; y++) {
                    BlockState state = Blocks.AIR.getDefaultState();
                    if (corner) state = Blocks.OAK_LOG.getDefaultState();
                    else if (edge) {
                        boolean window = y == 1 && (depth == 2 || depth == 4 && across == 0);
                        state = (window ? Blocks.GLASS : Blocks.OAK_PLANKS).getDefaultState();
                    }
                    plan.put(at(origin, front, depth, across, y), state);
                }
                plan.put(at(origin, front, depth, across, 3), Blocks.SPRUCE_PLANKS.getDefaultState());
            }
        }
        BlockState door = Blocks.OAK_DOOR.getDefaultState().with(DoorBlock.FACING, front);
        plan.put(at(origin, front, 0, 0, 0), door.with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        plan.put(at(origin, front, 0, 0, 1), door.with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        plan.put(at(origin, front, 3, 1, 0), Blocks.CRAFTING_TABLE.getDefaultState());
        plan.put(at(origin, front, 1, 1, 0), Blocks.LANTERN.getDefaultState());

        // Люк в полу и лестница вниз
        Direction back = front.getOpposite();
        for (int y = -5; y <= -2; y++) {
            plan.put(at(origin, front, 3, -1, y), Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, back));
        }
        plan.put(at(origin, front, 3, -1, -1), Blocks.SPRUCE_TRAPDOOR.getDefaultState()
                .with(TrapdoorBlock.FACING, back).with(TrapdoorBlock.HALF, BlockHalf.TOP));

        Block[][] decor = {
                {Blocks.HAY_BLOCK, Blocks.MELON, Blocks.PUMPKIN},
                {Blocks.BOOKSHELF, Blocks.AMETHYST_BLOCK, Blocks.NOTE_BLOCK},
                {Blocks.BREWING_STAND, Blocks.CAULDRON, Blocks.BOOKSHELF}};
        for (int i = 0; i < 3; i++) {
            plan.put(at(origin, front, i + 1, 1, -5), decor[kind][i].getDefaultState());
        }
        plan.put(at(origin, front, 1, -1, -5), Blocks.LANTERN.getDefaultState());
        return plan;
    }

    private static void build(ServerWorld world, Memory memory, Record record, BlockPos origin, Direction front) {
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        blueprint(origin, front, record.shopKind).forEach((pos, state) -> world.setBlockState(pos, state, flags));

        NpcEntity owner = NpcEntity.DEALER.create(world, SpawnReason.EVENT);
        if (owner == null) return;
        BlockPos spot = at(origin, front, 2, 0, -5);
        owner.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
        owner.addCommandTag(OWNER_TAG);
        owner.setPersistent();
        owner.setInvulnerable(true);
        owner.setCustomName(Text.literal(OWNERS[record.shopKind]));
        stock(owner, record.shopKind);
        world.spawnEntity(owner);

        record.owner = owner.getUuidAsString();
        record.shop = true;
        record.shopX = origin.getX();
        record.shopY = origin.getY();
        record.shopZ = origin.getZ();
        record.restockDay = world.getTimeOfDay() / 24000;
        record.hinted.clear();
        memory.markDirty();
    }

    private static void stock(NpcEntity owner, int kind) {
        TradeOfferList offers = owner.getOffers();
        offers.clear();
        switch (kind) {
            case 0 -> {
                Npcs.sell(offers, 5, new ItemStack(Items.GOLDEN_CARROT, 8));
                Npcs.sell(offers, 6, new ItemStack(Items.CAKE));
                Npcs.sell(offers, 4, new ItemStack(Items.HONEY_BOTTLE, 3));
                Npcs.sell(offers, 40, new ItemStack(Items.GOLDEN_APPLE, 2));
                Npcs.buy(offers, Items.PUMPKIN, 8, 6);
                Npcs.buy(offers, Items.EGG, 8, 4);
            }
            case 1 -> {
                Npcs.sell(offers, 20, new ItemStack(Items.NAME_TAG));
                Npcs.sell(offers, 25, new ItemStack(Items.SADDLE));
                Npcs.sell(offers, 50, new ItemStack(Items.MUSIC_DISC_13));
                Npcs.sell(offers, 90, new ItemStack(Items.TOTEM_OF_UNDYING));
                Npcs.buy(offers, Items.GOLD_INGOT, 2, 7);
                Npcs.buy(offers, Items.AMETHYST_SHARD, 8, 5);
            }
            default -> {
                Npcs.sell(offers, 6, new ItemStack(Powders.byName("star_dust")));
                Npcs.sell(offers, 11, new ItemStack(Powders.byName("moon_salt")));
                Npcs.sell(offers, 5, new ItemStack(Powders.byName("rainbow_flour")));
                Npcs.sell(offers, 7, new ItemStack(Powders.byName("doubt_dust")));
                Npcs.sell(offers, 15, new ItemStack(Items.EXPERIENCE_BOTTLE, 8));
                Npcs.buy(offers, Items.SPIDER_EYE, 4, 5);
            }
        }
    }

    // ---------- жизнь деревни ----------

    private static void litter(ServerWorld world, Record record) {
        int placed = 0;
        for (int i = 0; i < 400 && placed < 30; i++) {
            int x = record.x + Util.RANDOM.nextInt(41) - 20;
            int z = record.z + Util.RANDOM.nextInt(41) - 20;
            for (int dy = 6; dy >= -6; dy--) {
                BlockPos pos = new BlockPos(x, record.y + dy, z);
                if (!world.isPosLoaded(pos)) break;
                BlockState ground = world.getBlockState(pos.down());
                // Только на природной земле под открытым небом: в дома не лезем
                if (Util.isEmpty(world, pos) && natural(ground) && world.isSkyVisible(pos)) {
                    Block trash = Util.RANDOM.nextBoolean() ? Blocks.BROWN_CARPET : Blocks.GRAY_CARPET;
                    world.setBlockState(pos, trash.getDefaultState());
                    placed++;
                    break;
                }
            }
        }
    }

    private static void particles(ServerWorld world, Entity at, boolean angry) {
        world.spawnParticles(angry ? ParticleTypes.ANGRY_VILLAGER : ParticleTypes.SMOKE,
                at.getX(), at.getY() + 2.1, at.getZ(), 3, 0.2, 0.2, 0.2, 0);
    }

    private static void live(ServerPlayerEntity player, Record record) {
        ServerWorld world = Util.world(player);
        List<VillagerEntity> people = new ArrayList<>(villagers(world, center(record), 40));
        people.removeIf(v -> v.isSleeping() || Business.visiting(v.getUuid()));
        if (people.isEmpty()) return;

        if (LOAFERS.size() < people.size() / 3) {
            LOAFERS.put(people.get(Util.RANDOM.nextInt(people.size())).getUuid(), 600);
        }
        if (Util.RANDOM.nextInt(100) < 12) {
            VillagerEntity lazy = people.get(Util.RANDOM.nextInt(people.size()));
            if (LOAFERS.containsKey(lazy.getUuid()) && lazy.squaredDistanceTo(player) < 100) {
                Util.actionBar(player, "Житель: «" + Util.pick("Работа не волк. Волк вон там.",
                        "Я не бездельничаю, я жду вдохновения.", "Займи две монеты. Или три.",
                        "Авторитет сказал не спешить.") + "»");
            }
        }
        if (fight == null && people.size() >= 2 && Util.RANDOM.nextInt(100) < 20) {
            VillagerEntity first = people.get(Util.RANDOM.nextInt(people.size()));
            for (VillagerEntity second : people) {
                if (second != first && second.squaredDistanceTo(first) < 256) {
                    fight = new Fight();
                    fight.first = first.getUuid();
                    fight.second = second.getUuid();
                    fight.lines = FIGHTS[Util.RANDOM.nextInt(FIGHTS.length)];
                    fight.village = center(record);
                    LOAFERS.remove(fight.first);
                    LOAFERS.remove(fight.second);
                    break;
                }
            }
        }
    }

    private static void animate(MinecraftServer server) {
        ServerWorld world = server.getOverworld();
        LOAFERS.entrySet().removeIf(entry -> {
            entry.setValue(entry.getValue() - 10);
            if (entry.getValue() <= 0 || !(world.getEntity(entry.getKey()) instanceof VillagerEntity lazy)) {
                return true;
            }
            lazy.getBrain().forget(MemoryModuleType.WALK_TARGET);
            lazy.getNavigation().stop();
            if (entry.getValue() % 60 == 0) particles(world, lazy, false);
            return false;
        });

        if (fight == null) return;
        fight.left -= 10;
        if (fight.left <= 0 || !(world.getEntity(fight.first) instanceof VillagerEntity a)
                || !(world.getEntity(fight.second) instanceof VillagerEntity b)) {
            fight = null;
            return;
        }
        if (a.squaredDistanceTo(b) > 6) {
            a.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(b.getBlockPos(), 0.7f, 1));
            b.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(a.getBlockPos(), 0.7f, 1));
            return;
        }
        if (fight.left % 40 != 0) return;
        particles(world, a, true);
        particles(world, b, true);
        int turn = fight.left / 40 % 2;
        VillagerEntity speaker = turn == 0 ? a : b;
        world.playSound(null, speaker.getBlockPos(), SoundEvents.ENTITY_VILLAGER_NO,
                net.minecraft.sound.SoundCategory.NEUTRAL, 1.0f, turn == 0 ? 0.8f : 1.3f);
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(speaker) < 256) {
                Util.actionBar(player, "«" + fight.lines[turn] + "»");
            }
        }
    }

    private static void visit(ServerPlayerEntity player, Memory memory, Record record, int now) {
        ServerWorld world = Util.world(player);
        String id = player.getUuidAsString();
        boolean near = player.getBlockPos().isWithinDistance(center(record), 48);

        if (record.wantsShop && !record.shop && record.tries < 600 && Config.enabled("secret_shop")) {
            for (int i = 0; i < 20 && !record.shop; i++) {
                record.tries++;
                tryBuild(world, memory, record);
            }
            memory.markDirty();
        }
        if (record.shop && near && record.hinted.add(id)) {
            Phone.sms(player, "Аноним", "в одном домике тут пол с люком. возле " + record.shopX + " "
                    + record.shopZ);
            memory.markDirty();
        }
        if (record.shop) {
            BlockPos cellar = new BlockPos(record.shopX, record.shopY - 5, record.shopZ);
            if (player.getBlockPos().isWithinDistance(cellar, 6) && player.getBlockY() <= record.shopY - 3
                    && record.found.add(id)) {
                memory.player(player.getUuid()).reputation++;
                memory.markDirty();
                Util.say(player, OWNERS[record.shopKind] + ": «Нашёл всё-таки. Только никому».", Formatting.GOLD);
            }
            long day = world.getTimeOfDay() / 24000;
            if (day != record.restockDay && !record.owner.isEmpty()
                    && world.getEntity(UUID.fromString(record.owner)) instanceof NpcEntity owner) {
                stock(owner, record.shopKind);
                record.restockDay = day;
                memory.markDirty();
            }
        }

        if (!record.dependent || !near || !Config.enabled("dependent_village")) {
            INSIDE.remove(player.getUuid());
            return;
        }
        if (!record.littered) {
            litter(world, record);
            record.littered = true;
            memory.markDirty();
        }
        if (INSIDE.add(player.getUuid())) {
            String name = VILLAGES[Math.floorMod(record.x * 31 + record.z, VILLAGES.length)];
            Util.say(player, "Деревня «" + name + "». Здесь все кому-то должны.", Formatting.GOLD);
            if (Config.enabled("tolik") && TOLIK_COOLDOWN.getOrDefault(player.getUuid(), 0) <= now
                    && Npcs.spawn(player, true)) {
                TOLIK_COOLDOWN.put(player.getUuid(), now + 20 * 60 * 10);
            }
        }
        live(player, record);
    }

    public static void tick(MinecraftServer server) {
        int now = server.getTicks();
        if (now % 10 == 0) animate(server);
        if (now % 100 != 0) return;
        Memory memory = Memory.of(server);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (player.isSpectator() || Jail.isJailed(player)
                    || !Util.world(player).getRegistryKey().equals(World.OVERWORLD)) continue;
            Record record = find(player, memory, 4);
            if (record != null) visit(player, memory, record, now);
        }
    }
}
