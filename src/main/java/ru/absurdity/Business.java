package ru.absurdity;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.WallSignBlock;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.ai.brain.WalkTarget;
import net.minecraft.entity.passive.VillagerEntity;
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
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Свой бизнес: постройка у деревни, покупатели-жители, товар, работники и расходы. */
public final class Business {
    public static final String[] NAMES = {"Продуктовый", "Странные товары", "Бар", "Подпольный магазин"};
    public static final int[] PRICES = {150, 250, 400, 600};
    /** Пачка из PACK единиц товара. */
    public static final int[] STOCK_PRICES = {30, 50, 60, 100};
    public static final int PACK = 20;
    public static final int[] RENT = {10, 15, 20, 30};
    public static final int WAGE = 25;
    public static final int MAX_STAFF = 2;
    public static final String[] PRICE_NAMES = {"дешёвые", "обычные", "дорогие"};
    private static final int[] UNIT = {3, 5, 6, 10};
    private static final int[] BUY_CHANCE = {100, 85, 50};
    private static final int[] OLD_PRICES = {120, 300, 600};
    private static final int DAY = 24000;
    private static final int MAX_LEVEL = 3;
    private static final String STAFF_TAG = "absurd_staff";

    private static final String[][] SIGNS = {
            {"Продуктовый", "магазин"}, {"Странные", "товары"}, {"Бар", "«У крипера»"}, {"Обычный", "не магазин"}};

    /** Житель, который сейчас идёт за покупкой. */
    private static class Visit {
        UUID owner;
        int age;
    }

    private static final Map<UUID, Visit> VISITS = new HashMap<>();

    private Business() {}

    static boolean visiting(UUID villager) {
        return VISITS.containsKey(villager);
    }

    public static void clear() {
        VISITS.clear();
    }

    private static Memory memory(ServerPlayerEntity player) {
        return Memory.of(Util.world(player).getServer());
    }

    public static int upgradePrice(int type, int level) {
        return PRICES[type] / 2 * level;
    }

    public static int repairPrice(int type) {
        return PRICES[type] / 8;
    }

    public static int capacity(int level) {
        return 40 * level;
    }

    private static int unitPrice(Memory.Player data) {
        int base = UNIT[data.bizType];
        return data.bizPrice == 0 ? Math.max(1, base * 3 / 4) : data.bizPrice == 2 ? base * 3 / 2 : base;
    }

    private static boolean fail(ServerPlayerEntity player, String text) {
        Util.say(player, text, Formatting.GRAY);
        return false;
    }

    private static boolean pay(Memory.Player data, ServerPlayerEntity player, int price) {
        if (data.account < price) return fail(player, "На счёте не хватает " + (price - data.account) + " монет.");
        data.account -= price;
        return true;
    }

    /** Бизнес из версии 0.5 не имел здания: возвращаем деньги. */
    public static void migrate(Memory memory, Memory.Player data) {
        if (data.bizType < 0 || data.bizPlaced) return;
        data.account += OLD_PRICES[Math.min(data.bizType, 2)] + data.bizTill;
        data.bizType = -1;
        data.bizTill = 0;
        data.bizBroken = false;
        memory.markDirty();
    }

    // ---------- здание ----------

    /** front смотрит от покупателя внутрь лавки. */
    private static BlockPos at(BlockPos origin, Direction front, int depth, int across, int y) {
        return origin.offset(front, depth).offset(front.rotateYClockwise(), across).up(y);
    }

    private static Map<BlockPos, BlockState> blueprint(int type, BlockPos origin, Direction front) {
        Block[] wall = {Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.DEEPSLATE_BRICKS};
        Block[] counter = {Blocks.STRIPPED_OAK_LOG, Blocks.STRIPPED_BIRCH_LOG, Blocks.STRIPPED_SPRUCE_LOG,
                Blocks.POLISHED_DEEPSLATE};
        Block[] roofA = {Blocks.GREEN_WOOL, Blocks.PURPLE_WOOL, Blocks.RED_WOOL, Blocks.BLACK_WOOL};
        Block[] roofB = {Blocks.WHITE_WOOL, Blocks.YELLOW_WOOL, Blocks.BROWN_WOOL, Blocks.GRAY_WOOL};
        Block[][] goods = {
                {Blocks.HAY_BLOCK, Blocks.PUMPKIN, Blocks.MELON},
                {Blocks.AMETHYST_BLOCK, Blocks.SPONGE, Blocks.SLIME_BLOCK},
                {Blocks.BOOKSHELF, Blocks.NOTE_BLOCK, Blocks.HONEYCOMB_BLOCK},
                {Blocks.CRYING_OBSIDIAN, Blocks.COBWEB, Blocks.MOSS_BLOCK}};

        Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
        for (int depth = 0; depth < 5; depth++) {
            for (int across = -3; across <= 3; across++) {
                boolean post = (depth == 0 || depth == 4) && Math.abs(across) == 3;
                boolean side = depth > 0 && Math.abs(across) == 3;
                boolean back = depth == 4;
                // Слева сзади проход для хозяина
                boolean gap = depth == 3 && across == -3;
                for (int y = 0; y <= 2; y++) {
                    if (post) plan.put(at(origin, front, depth, across, y), Blocks.OAK_LOG.getDefaultState());
                    else if ((back || side) && !(gap && y < 2)) {
                        plan.put(at(origin, front, depth, across, y), wall[type].getDefaultState());
                    }
                }
                Block roof = (across & 1) == 0 ? roofA[type] : roofB[type];
                plan.put(at(origin, front, depth, across, 3), roof.getDefaultState());
            }
        }
        for (int across = -2; across <= 2; across++) {
            plan.put(at(origin, front, 1, across, 0), counter[type].getDefaultState());
        }
        for (int i = 0; i < 3; i++) {
            plan.put(at(origin, front, 3, i, 0), goods[type][i].getDefaultState());
        }
        plan.put(at(origin, front, 1, -2, 1), Blocks.LANTERN.getDefaultState());
        // Вывеска висит на прилавке, поэтому ставится после него
        plan.put(at(origin, front, 0, 2, 0),
                Blocks.OAK_WALL_SIGN.getDefaultState().with(WallSignBlock.FACING, front.getOpposite()));
        return plan;
    }

    private static boolean isFree(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getFluidState().isEmpty() && (state.isAir() || state.isReplaceable());
    }

    private static List<VillagerEntity> villagers(ServerWorld world, BlockPos center) {
        return world.getEntitiesByClass(VillagerEntity.class, new Box(center).expand(48, 16, 48),
                v -> v.isAlive() && !v.isBaby() && !v.getCommandTags().contains(STAFF_TAG));
    }

    private static boolean build(ServerPlayerEntity player, Memory.Player data, int type) {
        ServerWorld world = Util.world(player);
        if (!world.getRegistryKey().equals(World.OVERWORLD)) return fail(player, "Здесь не торгуют.");
        if (villagers(world, player.getBlockPos()).size() < 2) {
            return fail(player, "Открыть дело можно только у деревни: нужны хотя бы два взрослых жителя рядом.");
        }
        if (data.account < PRICES[type]) return fail(player, "Открытие стоит " + PRICES[type] + " монет на счёте.");

        Direction front = player.getHorizontalFacing();
        BlockPos origin = player.getBlockPos().offset(front, 2);
        for (int depth = 0; depth < 5; depth++) {
            for (int across = -3; across <= 3; across++) {
                BlockPos ground = at(origin, front, depth, across, -1);
                if (!world.getBlockState(ground).isSideSolidFullSquare(world, ground, Direction.UP)) {
                    return fail(player, "Нужна ровная площадка 7×5 перед тобой (не на тропинке и не на грядке).");
                }
                for (int y = 0; y <= 3; y++) {
                    if (!isFree(world, at(origin, front, depth, across, y))) {
                        return fail(player, "Место занято. Чужое не сносим: нужно пустое место 7×5.");
                    }
                }
            }
        }

        data.account -= PRICES[type];
        data.bizType = type;
        data.bizLevel = 1;
        data.bizTill = 0;
        data.bizBroken = false;
        data.bizPlaced = true;
        data.bizX = origin.getX();
        data.bizY = origin.getY();
        data.bizZ = origin.getZ();
        data.bizFacing = front.asString();
        data.bizStock = PACK;
        data.bizPrice = 1;
        data.bizStaff.clear();
        data.bizDayTicks = 0;
        data.bizSales = 0;
        data.bizRevenue = 0;
        data.bizLastRevenue = 0;
        data.bizLastCosts = 0;

        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        Map<BlockPos, BlockState> plan = blueprint(type, origin, front);
        // Убираем траву и снег внутри постройки
        for (int depth = 0; depth < 5; depth++) {
            for (int across = -3; across <= 3; across++) {
                for (int y = 0; y <= 2; y++) {
                    BlockPos pos = at(origin, front, depth, across, y);
                    if (!plan.containsKey(pos) && !world.getBlockState(pos).isAir()) {
                        world.setBlockState(pos, Blocks.AIR.getDefaultState(), flags);
                    }
                }
            }
        }
        plan.forEach((pos, state) -> world.setBlockState(pos, state, flags));
        if (world.getBlockEntity(at(origin, front, 0, 2, 0)) instanceof SignBlockEntity sign) {
            SignText text = sign.getFrontText()
                    .withMessage(1, Text.literal(SIGNS[type][0]))
                    .withMessage(2, Text.literal(SIGNS[type][1]));
            sign.setText(text, true);
        }
        Phone.sms(player, "Налоговая", "поздравляем с открытием. мы уже смотрим");
        Util.say(player, "Жители будут приходить к прилавку. Встань за него, чтобы продавать, или найми работника.",
                Formatting.GREEN);
        return true;
    }

    private static Direction facing(Memory.Player data) {
        Direction front = Direction.byId(data.bizFacing);
        return front == null ? Direction.NORTH : front;
    }

    private static BlockPos origin(Memory.Player data) {
        return new BlockPos(data.bizX, data.bizY, data.bizZ);
    }

    /** Здание уцелело хотя бы на 70%. */
    private static boolean intact(ServerWorld world, Memory.Player data) {
        Map<BlockPos, BlockState> plan = blueprint(data.bizType, origin(data), facing(data));
        long standing = plan.entrySet().stream()
                .filter(e -> world.getBlockState(e.getKey()).isOf(e.getValue().getBlock())).count();
        return standing * 10 >= plan.size() * 7L;
    }

    private static boolean near(ServerPlayerEntity player, Memory.Player data) {
        return Util.world(player).getRegistryKey().equals(World.OVERWORLD)
                && player.getBlockPos().isWithinDistance(origin(data), 24);
    }

    // ---------- действия из телефона ----------

    /** action: buy0..buy3, restock, price, hire, fire, upgrade, repair, collect, sell. Оплата со счёта. */
    public static boolean act(ServerPlayerEntity player, String action) {
        if (!Phone.check(player)) return false;
        Memory memory = memory(player);
        Memory.Player data = memory.player(player.getUuid());
        migrate(memory, data);
        boolean done = false;
        if (action.startsWith("buy")) {
            int type = action.charAt(action.length() - 1) - '0';
            if (data.bizType < 0 && type >= 0 && type < NAMES.length) done = build(player, data, type);
        } else if (data.bizType >= 0) {
            switch (action) {
                case "collect" -> {
                    done = data.bizTill > 0;
                    data.account += data.bizTill;
                    data.bizTill = 0;
                }
                case "restock" -> {
                    if (data.bizStock + PACK > capacity(data.bizLevel)) fail(player, "Склад полон.");
                    else if (pay(data, player, STOCK_PRICES[data.bizType])) {
                        data.bizStock += PACK;
                        done = true;
                    }
                }
                case "price" -> {
                    data.bizPrice = (data.bizPrice + 1) % 3;
                    done = true;
                }
                case "hire" -> done = hire(player, data);
                case "fire" -> done = fire(player, data);
                case "upgrade" -> {
                    if (data.bizLevel < MAX_LEVEL && pay(data, player, upgradePrice(data.bizType, data.bizLevel))) {
                        data.bizLevel++;
                        done = true;
                    }
                }
                case "repair" -> {
                    if (data.bizBroken && pay(data, player, repairPrice(data.bizType))) {
                        data.bizBroken = false;
                        done = true;
                    }
                }
                case "sell" -> done = sell(player, data);
                default -> { }
            }
        }
        if (done) memory.markDirty();
        Phone.send(player, false);
        return done;
    }

    private static boolean hire(ServerPlayerEntity player, Memory.Player data) {
        if (data.bizStaff.size() >= MAX_STAFF) return fail(player, "Больше работников не поместится.");
        if (!near(player, data)) return fail(player, "Нанимать надо на месте, подойди к своей лавке.");
        ServerWorld world = Util.world(player);
        int across = data.bizStaff.isEmpty() ? -1 : 1;
        // Если один уволен, второе место может быть занято
        for (String id : data.bizStaff) {
            Entity other = world.getEntity(UUID.fromString(id));
            if (other != null && other.getBlockPos().equals(at(origin(data), facing(data), 2, across, 0))) {
                across = -across;
            }
        }
        BlockPos spot = at(origin(data), facing(data), 2, across, 0);
        VillagerEntity worker = EntityType.VILLAGER.create(world, SpawnReason.EVENT);
        if (worker == null) return false;
        float yaw = facing(data).getOpposite().getPositiveHorizontalDegrees();
        worker.refreshPositionAndAngles(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, yaw, 0);
        String name = Util.pick("Продавец Вася", "Продавщица Зина", "Кассир Эдик", "Бармен Семён", "Стажёр Жора");
        worker.setCustomName(Text.literal(name));
        worker.setCustomNameVisible(true);
        worker.addCommandTag(STAFF_TAG);
        worker.setAiDisabled(true);
        worker.setInvulnerable(true);
        worker.setPersistent();
        if (!world.spawnEntity(worker)) return false;
        data.bizStaff.add(worker.getUuidAsString());
        Phone.sms(player, name, "вышел на смену. зарплата " + WAGE + " в день, перекуры не в счёт");
        return true;
    }

    private static boolean fire(ServerPlayerEntity player, Memory.Player data) {
        if (data.bizStaff.isEmpty()) return fail(player, "Увольнять некого.");
        if (!near(player, data)) return fail(player, "Увольняют лично. Подойди к лавке.");
        dismiss(Util.world(player), data.bizStaff.remove(data.bizStaff.size() - 1));
        Util.say(player, "«Я и сам хотел уйти».", Formatting.YELLOW);
        return true;
    }

    private static void dismiss(ServerWorld world, String id) {
        Entity worker = world.getEntity(UUID.fromString(id));
        if (worker != null) worker.discard();
    }

    private static boolean sell(ServerPlayerEntity player, Memory.Player data) {
        if (!near(player, data)) {
            return fail(player, "Подойди к лавке: " + data.bizX + " " + data.bizY + " " + data.bizZ);
        }
        ServerWorld world = Util.world(player);
        // Разобранную лавку можно закрыть, но денег за неё не дадут
        int value = intact(world, data) ? PRICES[data.bizType] / 2 : 0;
        int flags = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        blueprint(data.bizType, origin(data), facing(data)).entrySet().stream()
                .sorted((a, b) -> Boolean.compare(b.getValue().getBlock() instanceof WallSignBlock,
                        a.getValue().getBlock() instanceof WallSignBlock))
                .forEach(e -> {
                    if (world.getBlockState(e.getKey()).isOf(e.getValue().getBlock())) {
                        world.setBlockState(e.getKey(), Blocks.AIR.getDefaultState(), flags);
                    }
                });
        data.bizStaff.forEach(id -> dismiss(world, id));
        data.bizStaff.clear();
        data.account += value + data.bizTill;
        data.bizType = -1;
        data.bizTill = 0;
        data.bizStock = 0;
        data.bizPlaced = false;
        Util.say(player, "Лавка закрыта. Получено за здание: " + value + ".", Formatting.YELLOW);
        return true;
    }

    // ---------- покупатели ----------

    /** Отправить к лавке ближайшего свободного жителя. */
    public static boolean customer(ServerPlayerEntity player) {
        Memory.Player data = memory(player).player(player.getUuid());
        if (data.bizType < 0 || !data.bizPlaced || data.bizBroken) return false;
        ServerWorld world = Util.world(player).getServer().getOverworld();
        BlockPos spot = at(origin(data), facing(data), 0, 0, 0);
        if (!world.isPosLoaded(spot) || !intact(world, data)) return false;
        List<VillagerEntity> free = villagers(world, spot).stream()
                .filter(v -> !v.isSleeping() && !VISITS.containsKey(v.getUuid())).toList();
        if (free.isEmpty()) return false;
        Visit visit = new Visit();
        visit.owner = player.getUuid();
        VISITS.put(free.get(Util.RANDOM.nextInt(free.size())).getUuid(), visit);
        return true;
    }

    private static void particles(ServerWorld world, Entity at, boolean happy) {
        world.spawnParticles(happy ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.ANGRY_VILLAGER,
                at.getX(), at.getY() + 2, at.getZ(), 6, 0.3, 0.3, 0.3, 0);
    }

    private static void walk(MinecraftServer server) {
        ServerWorld world = server.getOverworld();
        for (Iterator<Map.Entry<UUID, Visit>> it = VISITS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Visit> entry = it.next();
            Visit visit = entry.getValue();
            ServerPlayerEntity owner = server.getPlayerManager().getPlayer(visit.owner);
            if (owner == null || !(world.getEntity(entry.getKey()) instanceof VillagerEntity villager)) {
                it.remove();
                continue;
            }
            Memory memory = Memory.of(server);
            Memory.Player data = memory.player(visit.owner);
            visit.age += 10;
            if (data.bizType < 0 || data.bizBroken || visit.age > 20 * 45) {
                it.remove();
                continue;
            }
            BlockPos spot = at(origin(data), facing(data), 0, 0, 0);
            if (!villager.getBlockPos().isWithinDistance(spot, 2.5)) {
                villager.getBrain().remember(MemoryModuleType.WALK_TARGET, new WalkTarget(spot, 0.6f, 1));
                continue;
            }
            // Житель у прилавка: нужен продавец
            BlockPos seller = at(origin(data), facing(data), 2, 0, 0);
            boolean served = !data.bizStaff.isEmpty()
                    || Util.world(owner) == world && owner.getBlockPos().isWithinDistance(seller, 4);
            if (!served) {
                if (visit.age % 200 == 0) Util.actionBar(owner, "Покупатель ждёт у прилавка!");
                continue;
            }
            it.remove();
            if (data.bizStock <= 0) {
                particles(world, villager, false);
                Util.actionBar(owner, "В лавке кончился товар");
                continue;
            }
            boolean bought = Util.RANDOM.nextInt(100) < BUY_CHANCE[data.bizPrice];
            particles(world, villager, bought);
            world.playSound(null, villager.getBlockPos(),
                    bought ? SoundEvents.ENTITY_VILLAGER_YES : SoundEvents.ENTITY_VILLAGER_NO,
                    net.minecraft.sound.SoundCategory.NEUTRAL, 1.0f, 1.0f);
            if (bought) {
                sale(data);
                memory.markDirty();
                Util.actionBar(owner, "Продажа: +" + unitPrice(data) + " в кассу");
            }
        }
    }

    private static void sale(Memory.Player data) {
        int price = unitPrice(data);
        data.bizStock--;
        data.bizTill += price;
        data.bizSales++;
        data.bizRevenue += price;
    }

    // ---------- сутки ----------

    /** Конец игровых суток: аренда, зарплаты и неприятности. */
    private static void settle(ServerPlayerEntity player, Memory.Player data) {
        int costs = RENT[data.bizType] + WAGE * data.bizStaff.size();
        data.bizLastRevenue = data.bizRevenue;
        data.bizLastCosts = costs;
        data.bizRevenue = 0;
        data.bizSales = 0;
        data.bizDayTicks = 0;
        int fromTill = Math.min(costs, data.bizTill);
        data.bizTill -= fromTill;
        int left = costs - fromTill;
        if (data.account >= left) {
            data.account -= left;
            Phone.sms(player, "Бухгалтер", "за день: выручка " + data.bizLastRevenue + ", расходы " + costs);
        } else {
            data.account = 0;
            data.bizBroken = true;
            ServerWorld world = Util.world(player).getServer().getOverworld();
            data.bizStaff.forEach(id -> dismiss(world, id));
            data.bizStaff.clear();
            Phone.sms(player, "Арендодатель", "денег нет? лавка опечатана. оплати в телефоне");
            return;
        }
        int roll = Util.RANDOM.nextInt(100);
        int inspection = data.bizType == 3 ? 20 : 8;
        if (roll < inspection) {
            int fine = Math.min(data.account, RENT[data.bizType] * 2);
            data.account -= fine;
            Phone.sms(player, "Проверка", "нарушение: слишком весело. штраф " + fine);
        } else if (roll < inspection + 8) {
            data.bizBroken = true;
            Phone.sms(player, "Сосед", Util.pick("у тебя там всё сломалось. я ничего не трогал",
                    "товар объявил забастовку", "касса ушла. в прямом смысле. вернулась, но сломанная"));
        }
    }

    public static void tick(MinecraftServer server) {
        if (!Config.enabled("business")) return;
        if (server.getTicks() % 10 == 0) walk(server);
        if (server.getTicks() % 200 != 0) return;
        Memory memory = Memory.of(server);
        ServerWorld world = server.getOverworld();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            Memory.Player data = memory.player(player.getUuid());
            migrate(memory, data);
            if (data.bizType < 0 || player.isSpectator()) continue;
            data.bizDayTicks += 200;
            memory.markDirty();
            if (data.bizDayTicks >= DAY) settle(player, data);
            if (data.bizBroken) continue;
            if (world.isPosLoaded(origin(data))) {
                long coming = VISITS.values().stream().filter(v -> v.owner.equals(player.getUuid())).count();
                if (coming <= data.bizLevel && Util.RANDOM.nextInt(100) < 40 + 15 * data.bizLevel) customer(player);
            } else if (server.getTicks() % 1200 == 0) {
                // Хозяин далеко: работники торгуют сами, но медленнее
                for (int i = 0; i < data.bizStaff.size() && data.bizStock > 0; i++) sale(data);
            }
        }
    }
}
