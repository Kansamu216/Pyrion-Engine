// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.create;

import dev.engine_room.flywheel.api.backend.BackendManager;
import net.createmod.ponder.NeoForgePonderClient;
import net.createmod.ponder.PonderClient;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.kansamu.link.iris.backend.PyrionBackend;

@Mixin(value = NeoForgePonderClient.ClientEvents.class, remap = false)
public class MixinNeoForgePonderClient {

    @Inject(method = "onRenderWorld(Lnet/neoforged/neoforge/client/event/RenderLevelStageEvent;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void pyrion$OnRenderWorld(RenderLevelStageEvent event, CallbackInfo ci)
    {
        if (BackendManager.currentBackend() == PyrionBackend.INSTANCING) {
            if(event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)
            {
                PonderClient.onRenderWorld(event.getPoseStack());
                ci.cancel();
            }else if(event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES){
                ci.cancel();
            }
        }
    }
}
