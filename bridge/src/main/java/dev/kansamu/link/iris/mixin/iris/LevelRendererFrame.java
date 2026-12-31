package dev.kansamu.link.iris.mixin.iris;

import dev.kansamu.link.iris.backend.BridgeFrameContract;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererFrame {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void pyrion$prepareFrame(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera,
                                     GameRenderer gameRenderer, LightTexture lightTexture,
                                     Matrix4f modelMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        BridgeFrameContract.prepareMain(camera, deltaTracker.getGameTimeDeltaPartialTick(false));
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void pyrion$finishFrame(CallbackInfo ci) {
        BridgeFrameContract.finishFrame();
    }
}
