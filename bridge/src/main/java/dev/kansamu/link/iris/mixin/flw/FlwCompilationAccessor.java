// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.compile.core.Compilation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Compilation.class)
public interface FlwCompilationAccessor {

    @Accessor
    StringBuilder getGeneratedSource();

    @Accessor
    StringBuilder getFullSource();

    @Invoker(value = "dumpSource")
    static void invokeDumpSource(String source, String fileName)
    {

    }
}
