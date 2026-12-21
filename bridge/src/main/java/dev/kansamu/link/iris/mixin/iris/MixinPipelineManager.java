// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.iris;

import net.irisshaders.iris.pipeline.PipelineManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.kansamu.link.iris.backend.IrisPipelineCompiler;

@Mixin(value = PipelineManager.class)
public class MixinPipelineManager {

    @Inject(method = "destroyPipeline", at = @At("TAIL"), remap = false)
    public void pyrion$destroyPipeline(CallbackInfo ci) {
        IrisPipelineCompiler.deleteAll();
    }
}
