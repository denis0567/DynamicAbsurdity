package ru.absurdity.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.absurdity.Sofa;

/** Не отправляет диван клиентам тех, кому его видеть не положено. */
@Mixin(Entity.class)
public class EntityVisibilityMixin {
    @Inject(method = "canBeSpectated", at = @At("HEAD"), cancellable = true)
    private void absurd$hide(ServerPlayerEntity viewer, CallbackInfoReturnable<Boolean> cir) {
        if (Sofa.hiddenFrom((Entity) (Object) this, viewer)) cir.setReturnValue(false);
    }
}
