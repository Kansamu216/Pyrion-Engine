// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.compile.PipelineCompiler;
import dev.engine_room.flywheel.backend.compile.component.UberShaderComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = PipelineCompiler.class, remap = false)
public interface PipelineCompilerAccessor {

    @Accessor(value = "FOG")
    public static UberShaderComponent GetFOG(){
        throw new AssertionError();
    }

    @Accessor(value = "CUTOUT")
    public static UberShaderComponent GetCUTOUT(){
        throw new AssertionError();
    }
}
