package ru.absurdity.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.absurdity.client.ScreenFx;

/** Покачивание камеры и «дыхание» угла обзора. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"))
    private void absurd$sway(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        float strength = ScreenFx.strength();
        if (strength > 0) {
            float angle = (float) Math.sin(ScreenFx.time() * 1.1) * 4f * strength;
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(angle));
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void absurd$pulse(Camera camera, float tickProgress, boolean changingFov,
                              CallbackInfoReturnable<Float> cir) {
        float strength = ScreenFx.strength();
        if (changingFov && strength > 0) {
            float factor = 1f + (float) Math.sin(ScreenFx.time() * 1.4) * 0.06f * strength;
            cir.setReturnValue(cir.getReturnValueF() * factor);
        }
    }
}
