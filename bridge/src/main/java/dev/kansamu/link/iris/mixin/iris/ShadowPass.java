// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.iris;

import dev.engine_room.flywheel.api.backend.BackendManager;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.impl.event.RenderContextImpl;
import dev.kansamu.link.iris.backend.BridgeFrameContract;
import dev.kansamu.link.iris.backend.PyrionBackend;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ShadowRenderer.class, remap=false)
abstract class ShadowPass {
    @Shadow @Final private boolean shouldRenderBlockEntities;
    @Shadow @Final private boolean shouldRenderLightBlockEntities;
    @Shadow @Final private RenderBuffers buffers;

    @Inject(method="renderShadows", at=@At(value="INVOKE_STRING",
        target="Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args="ldc=draw entities"))
    private void pyrion$renderMachines(LevelRendererAccessor renderer, Camera camera, CallbackInfo ci) {
        if ((!shouldRenderBlockEntities && !shouldRenderLightBlockEntities)
                || BackendManager.currentBackend()!=PyrionBackend.INSTANCING) return;
        var world = renderer.getLevel();
        var visuals = VisualizationManager.get(world);
        if (visuals == null) return;
        float time = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        BridgeFrameContract.prepareShadow(camera, time);
        var view = RenderContextImpl.create((LevelRenderer)renderer, world, buffers, ShadowRenderer.MODELVIEW,
                ShadowRenderer.PROJECTION, camera, time);
        visuals.renderDispatcher().afterEntities(view);
    }
}
