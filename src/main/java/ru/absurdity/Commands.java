package ru.absurdity;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class Commands {
    private Commands() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("absurd")
                // Ответ в суде доступен всем игрокам
                .then(literal("plead").then(argument("answer", IntegerArgumentType.integer(1, 3))
                        .executes(context -> Jail.plead(context.getSource().getPlayerOrThrow(),
                                IntegerArgumentType.getInteger(context, "answer")) ? 1 : 0)))
                .then(literal("loan").then(argument("amount", IntegerArgumentType.integer(1))
                        .executes(context -> Boss.loan(context.getSource().getPlayerOrThrow(),
                                IntegerArgumentType.getInteger(context, "amount")) ? 1 : 0)))
                .then(literal("repay").executes(context -> Boss.repay(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(literal("job").executes(context -> Boss.job(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(literal("bribe").executes(context -> Wanted.bribe(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(literal("wallet").executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                    Memory.Player data = Memory.of(context.getSource().getServer()).player(player.getUuid());
                    String text = "Наличные: " + Money.count(player) + ", долг: " + data.debt
                            + ", розыск: " + data.wanted + ", репутация: " + data.reputation;
                    context.getSource().sendFeedback(() -> Text.literal(text), false);
                    return 1;
                }))
                .then(literal("fx")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .then(argument("effect", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    Fx.NAMES.forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(context -> {
                                    String effect = StringArgumentType.getString(context, "effect");
                                    if (!Fx.NAMES.contains(effect)) return 0;
                                    return Fx.send(context.getSource().getPlayerOrThrow(), effect, 20) ? 1 : 0;
                                })))
                .then(literal("answer").executes(context -> Phone.answer(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                .then(literal("phone")
                        .then(literal("refresh").executes(context -> {
                            ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                            if (Phone.has(player)) Phone.send(player, false);
                            return 1;
                        }))
                        .then(literal("deposit").then(argument("amount", IntegerArgumentType.integer(1))
                                .executes(context -> Phone.deposit(context.getSource().getPlayerOrThrow(),
                                        IntegerArgumentType.getInteger(context, "amount")) ? 1 : 0)))
                        .then(literal("withdraw").then(argument("amount", IntegerArgumentType.integer(1))
                                .executes(context -> Phone.withdraw(context.getSource().getPlayerOrThrow(),
                                        IntegerArgumentType.getInteger(context, "amount")) ? 1 : 0)))
                        .then(literal("transfer").then(argument("name", StringArgumentType.word())
                                .then(argument("amount", IntegerArgumentType.integer(1))
                                        .executes(context -> Phone.transfer(context.getSource().getPlayerOrThrow(),
                                                StringArgumentType.getString(context, "name"),
                                                IntegerArgumentType.getInteger(context, "amount")) ? 1 : 0))))
                        .then(literal("repay").executes(context ->
                                Phone.repay(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                        .then(literal("post").then(argument("text", StringArgumentType.greedyString())
                                .executes(context -> Phone.post(context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "text")) ? 1 : 0)))
                        .then(literal("order").then(argument("number", IntegerArgumentType.integer(0, 3))
                                .executes(context -> Phone.order(context.getSource().getPlayerOrThrow(),
                                        IntegerArgumentType.getInteger(context, "number")) ? 1 : 0)))
                        .then(literal("call").then(argument("name", StringArgumentType.word())
                                .executes(context -> Phone.call(context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "name")) ? 1 : 0)))
                        .then(literal("biz").then(argument("action", StringArgumentType.word())
                                .executes(context -> Business.act(context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "action")) ? 1 : 0)))
                        .then(literal("house")
                                .then(literal("buy").executes(context ->
                                        Housing.buy(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                                .then(literal("sell").executes(context ->
                                        Housing.sell(context.getSource().getPlayerOrThrow()) ? 1 : 0))
                                .then(literal("taxi").executes(context ->
                                        Housing.taxi(context.getSource().getPlayerOrThrow()) ? 1 : 0)))
                        .then(literal("photo").executes(context ->
                                Phone.photo(context.getSource().getPlayerOrThrow()) ? 1 : 0)))
                .then(literal("trigger")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .then(argument("event", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    Engine.EVENT_IDS.forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(context -> trigger(context.getSource(),
                                        context.getSource().getPlayerOrThrow(),
                                        StringArgumentType.getString(context, "event")))
                                .then(argument("player", EntityArgumentType.player())
                                        .executes(context -> trigger(context.getSource(),
                                                EntityArgumentType.getPlayer(context, "player"),
                                                StringArgumentType.getString(context, "event"))))))
                .then(literal("status")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .executes(context -> status(context.getSource(), context.getSource().getPlayerOrThrow())))
                .then(literal("calm")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .executes(context -> {
                            ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                            Engine.stop(player);
                            Jail.release(player);
                            return 1;
                        }))
                .then(literal("reload")
                        .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
                        .executes(context -> {
                            Config.load();
                            context.getSource().sendFeedback(() -> Text.literal("Конфиг перечитан."), false);
                            return 1;
                        })));
    }

    private static int trigger(ServerCommandSource source, ServerPlayerEntity player, String event) {
        if (event.equals("bed_traitor")) {
            source.sendError(Text.literal("Кровать срабатывает сама: кликни по ней ночью."));
            return 0;
        }
        if (Jail.isJailed(player)) {
            source.sendError(Text.literal("Игрок под судом. Сначала /absurd calm."));
            return 0;
        }
        Engine.stop(player);
        if (!Engine.trigger(player, event)) {
            source.sendError(Text.literal("Не запустилось: неизвестное событие или не подходит обстановка."));
            return 0;
        }
        return 1;
    }

    private static int status(ServerCommandSource source, ServerPlayerEntity player) {
        Memory.Player data = Memory.of(source.getServer()).player(player.getUuid());
        String text = "До случайного события: " + Engine.secondsToNext(player) + " с"
                + "\nЖивотных на счету мафии: " + data.animalKills + "/" + Config.get.mafiaKillThreshold
                + "\nГолемов: " + data.golemKills + ", арестов: " + data.arrests
                + ", побегов кровати: " + data.bedBetrayals
                + "\nИстория: " + String.join(", ", data.history);
        source.sendFeedback(() -> Text.literal(text), false);
        return 1;
    }
}
