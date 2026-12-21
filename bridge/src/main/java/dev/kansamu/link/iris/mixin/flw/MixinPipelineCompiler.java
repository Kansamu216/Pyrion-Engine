// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.compile.PipelineCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.kansamu.link.iris.backend.IrisPipelineCompiler;

@Mixin(value = PipelineCompiler.class, remap = false)
public class MixinPipelineCompiler {

    @Inject(method = "deleteAll", at = @At("TAIL"))
    private static void pyrion$deleteAll(CallbackInfo ci) {
        IrisPipelineCompiler.deleteAll();
    }
}
