package ru.absurdity.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.text.Text;
import ru.absurdity.FxPayload;

public class AbsurdClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ScreenFx.load();
        ClientPlayNetworking.registerGlobalReceiver(FxPayload.ID, (payload, context) ->
                context.client().execute(() -> ScreenFx.start(payload.effect(), payload.ticks())));
        ClientTickEvents.END_CLIENT_TICK.register(ScreenFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ScreenFx::stop));

        // /absurdfx off|weak|normal — сила искажений лично для тебя
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var root = ClientCommandManager.literal("absurdfx");
            String[] levels = {"off", "weak", "normal"};
            for (int i = 0; i < levels.length; i++) {
                int level = i;
                root.then(ClientCommandManager.literal(levels[i]).executes(context -> {
                    ScreenFx.setLevel(level);
                    context.getSource().sendFeedback(Text.literal("Искажения: " + levels[level]));
                    return 1;
                }));
            }
            dispatcher.register(root);
        });
    }
}
